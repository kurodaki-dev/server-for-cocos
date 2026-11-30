package dev.kurodaki.serverforcocos.cloud

import android.content.Context
import android.util.Base64
import dev.kurodaki.serverforcocos.core.BuildJob
import dev.kurodaki.serverforcocos.core.JobState
import dev.kurodaki.serverforcocos.core.JobStore
import dev.kurodaki.serverforcocos.core.Notifications
import dev.kurodaki.serverforcocos.core.Prefs
import dev.kurodaki.serverforcocos.core.Problem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream

/** A file of the user's project, as sent by the Acode plugin (path relative to project root). */
class ProjectFile(val path: String, val base64: String)

/**
 * Orchestrates a cloud build:
 *  1. ensures the private build repo exists in the user's GitHub account
 *  2. commits the project + pipeline in a single commit (Git Data API)
 *  3. follows the GitHub Actions run step by step
 *  4. downloads the APK artifact, or the error log and parses compiler errors.
 */
class CloudBuilder(
    private val context: Context,
    private val prefs: Prefs,
    private val store: JobStore,
    private val scope: CoroutineScope,
) {
    private val running = ConcurrentHashMap<String, Job>()

    fun api(): GitHubApi {
        val t = prefs.value.githubToken
        require(t.isNotBlank()) { "GitHub is not connected. Open Server for Cocos > Settings and paste a token." }
        return GitHubApi(t)
    }

    /** Verifies the token and stores the login. Returns the login. */
    fun connect(token: String): String {
        val gh = GitHubApi(token.trim())
        val user = gh.get("/user")
        val login = user.getString("login")
        prefs.update { it.copy(githubToken = token.trim(), githubLogin = login) }
        return login
    }

    fun start(files: List<ProjectFile>, cocosJson: JSONObject, buildType: String?): BuildJob {
        require(files.any { it.path.startsWith("Classes/") }) { "No Classes/ folder in the project" }
        store.active()?.let { throw IllegalStateException("A build is already running (${it.appName}). Cancel it or wait.") }
        val type = (buildType ?: cocosJson.optString("buildType", "release")).ifBlank { "release" }
        val job = BuildJob(
            id = UUID.randomUUID().toString().substring(0, 8),
            appName = cocosJson.optString("name", "MyGame"),
            packageName = cocosJson.optString("package", "com.cocos.mygame"),
            buildType = type,
        )
        store.add(job)
        running[job.id] = scope.launch {
            try {
                run(job, files, cocosJson.put("buildType", type))
            } catch (e: CancellationException) {
                store.update(job) { state = JobState.CANCELLED; stage = "Cancelled"; finishedAt = System.currentTimeMillis() }
            } catch (e: Exception) {
                store.log(job, "ERROR: ${e.message}")
                store.update(job) {
                    state = JobState.FAILED; stage = "Failed"; error = e.message ?: e.toString()
                    finishedAt = System.currentTimeMillis()
                }
                Notifications.buildResult(context, job)
            } finally {
                running.remove(job.id)
            }
        }
        return job
    }

    fun cancel(id: String): Boolean {
        val job = store.get(id) ?: return false
        if (job.state.finished) return false
        running[id]?.cancel()
        if (job.runId > 0) scope.launch {
            runCatching { api().post("/repos/${repoPath()}/actions/runs/${job.runId}/cancel", JSONObject()) }
        }
        store.update(job) { state = JobState.CANCELLED; stage = "Cancelled"; finishedAt = System.currentTimeMillis() }
        return true
    }

    private fun repoPath() = "${prefs.value.githubLogin}/${prefs.value.buildRepo}"

    private fun asset(name: String) = context.assets.open(name).use { it.readBytes() }

    private suspend fun run(job: BuildJob, files: List<ProjectFile>, cocosJson: JSONObject) {
        val gh = api()
        if (prefs.value.githubLogin.isBlank()) connect(prefs.value.githubToken)
        val repo = repoPath()

        // 1. build repo
        stage(job, JobState.UPLOADING, 0.03f, "Preparing build repository")
        if (!gh.exists("/repos/$repo")) {
            store.log(job, "Creating private repository $repo")
            gh.post("/user/repos", JSONObject()
                .put("name", prefs.value.buildRepo).put("private", true).put("auto_init", true)
                .put("description", "Cloud builds for Cocos2d-x projects (managed by Server for Cocos)"))
            for (i in 0 until 10) { if (gh.exists("/repos/$repo/git/ref/heads/main")) break; delay(1500) }
        }

        // 2. upload blobs
        stage(job, JobState.UPLOADING, 0.06f, "Uploading ${files.size} project files")
        val sem = Semaphore(4)
        var uploaded = 0
        val blobEntries: List<JSONObject> = coroutineScope {
            files.map { f ->
                async {
                    sem.withPermit {
                        val sha = gh.post("/repos/$repo/git/blobs",
                            JSONObject().put("content", f.base64).put("encoding", "base64")).getString("sha")
                        synchronized(this@CloudBuilder) { uploaded++ }
                        store.update(job) { progress = 0.06f + 0.10f * uploaded / files.size }
                        JSONObject().put("path", "project/${f.path}").put("mode", "100644").put("type", "blob").put("sha", sha)
                    }
                }
            }.awaitAll()
        }
        val extra = listOf(
            Triple("project/cocos.json", cocosJson.toString(2).toByteArray(), "100644"),
            Triple(".sfc/build.sh", asset("build.sh"), "100755"),
            Triple(".github/workflows/cocos-build.yml", asset("cocos-build.yml"), "100644"),
            Triple("README.md", README.toByteArray(), "100644"),
        ).map { (path, bytes, mode) ->
            val sha = gh.post("/repos/$repo/git/blobs", JSONObject()
                .put("content", Base64.encodeToString(bytes, Base64.NO_WRAP)).put("encoding", "base64")).getString("sha")
            JSONObject().put("path", path).put("mode", mode).put("type", "blob").put("sha", sha)
        }

        // 3. commit (retry once if the ref moved, e.g. signing-key commit)
        var commitSha = ""
        for (attempt in 1..3) {
            val head = gh.get("/repos/$repo/git/ref/heads/main").getJSONObject("object").getString("sha")
            val headTree = gh.get("/repos/$repo/git/commits/$head").getJSONObject("tree").getString("sha")
            val keep = gh.get("/repos/$repo/git/trees/$headTree").getJSONArray("tree").let { t ->
                (0 until t.length()).map { t.getJSONObject(it) }.filter { it.getString("path") == "signing" }
            }
            val entries = JSONArray()
            (blobEntries.filter { it.getString("path") != "project/cocos.json" } + extra).forEach { entries.put(it) }
            keep.forEach { entries.put(JSONObject().put("path", "signing").put("mode", "040000").put("type", "tree").put("sha", it.getString("sha"))) }
            val tree = gh.post("/repos/$repo/git/trees", JSONObject().put("tree", entries)).getString("sha")
            commitSha = gh.post("/repos/$repo/git/commits", JSONObject()
                .put("message", "build ${job.id}: ${job.appName} (${job.buildType})")
                .put("tree", tree).put("parents", JSONArray().put(head))).getString("sha")
            try {
                gh.patch("/repos/$repo/git/refs/heads/main", JSONObject().put("sha", commitSha))
                break
            } catch (e: GitHubException) {
                if (attempt == 3 || e.code != 422) throw e
                store.log(job, "Branch moved, retrying commit…")
            }
        }
        store.update(job) { this.commitSha = commitSha }
        store.log(job, "Pushed commit ${commitSha.take(7)} to $repo")

        // 4. wait for the workflow run
        stage(job, JobState.WAITING, 0.18f, "Waiting for a GitHub Actions runner")
        var found: JSONObject? = null
        for (i in 0 until 60) {
            val runs = gh.get("/repos/$repo/actions/runs?head_sha=$commitSha&per_page=5").getJSONArray("workflow_runs")
            if (runs.length() > 0) { found = runs.getJSONObject(0); break }
            delay(4000)
        }
        val run: JSONObject = found ?: error("The workflow did not start. Check that Actions are enabled on $repo and that your token has the 'workflow' scope.")
        val runId = run.getLong("id")
        store.update(job) { this.runId = runId; runUrl = run.optString("html_url") }
        store.log(job, "Workflow run #${run.optInt("run_number")} started: ${run.optString("html_url")}")

        // 5. follow steps
        stage(job, JobState.BUILDING, 0.2f, "Build started")
        val seen = HashMap<String, String>()
        var conclusion = ""
        while (true) {
            val r = gh.get("/repos/$repo/actions/runs/$runId")
            runCatching {
                val jobs = gh.get("/repos/$repo/actions/runs/$runId/jobs").getJSONArray("jobs")
                if (jobs.length() > 0) {
                    val steps = jobs.getJSONObject(0).getJSONArray("steps")
                    var done = 0
                    var current = ""
                    for (s in 0 until steps.length()) {
                        val st = steps.getJSONObject(s)
                        val name = st.getString("name"); val status = st.getString("status")
                        val concl = st.optString("conclusion", "")
                        val key = "$status/$concl"
                        if (seen[name] != key) {
                            seen[name] = key
                            when {
                                status == "in_progress" -> store.log(job, "▶ $name")
                                status == "completed" && concl == "success" -> store.log(job, "✔ $name")
                                status == "completed" && concl == "failure" -> store.log(job, "✖ $name")
                                status == "completed" && concl == "skipped" -> Unit
                            }
                        }
                        if (status == "completed") done++
                        if (status == "in_progress") current = name
                    }
                    val p = 0.2f + 0.72f * done / steps.length().coerceAtLeast(1)
                    store.update(job) { progress = p; if (current.isNotEmpty()) stage = current }
                }
            }
            if (r.getString("status") == "completed") { conclusion = r.optString("conclusion"); break }
            delay(6000)
        }

        // 6. results
        val artifacts = gh.get("/repos/$repo/actions/runs/$runId/artifacts").getJSONArray("artifacts")
        val byName = (0 until artifacts.length()).associate { artifacts.getJSONObject(it).let { a -> a.getString("name") to a } }
        val tmp = File(context.cacheDir, "art-${job.id}.zip")
        if (conclusion == "success" && byName["apk"] != null) {
            stage(job, JobState.DOWNLOADING, 0.94f, "Downloading APK")
            gh.download(byName["apk"]!!.getString("archive_download_url"), tmp)
            val dir = File(context.filesDir, "apks").apply { mkdirs() }
            var apk: File? = null
            unzip(tmp) { name, bytes ->
                if (name.endsWith(".apk")) apk = File(dir, "${job.id}.apk").apply { writeBytes(bytes) }
            }
            tmp.delete()
            val out = apk ?: error("Artifact did not contain an APK")
            store.update(job) {
                apkPath = out.path; apkSize = out.length(); state = JobState.SUCCESS; progress = 1f
                stage = "APK ready"; finishedAt = System.currentTimeMillis()
            }
            store.log(job, "APK ready (${out.length() / 1024} KB)")
        } else {
            stage(job, JobState.DOWNLOADING, 0.95f, "Fetching error report")
            var errorsTxt = ""; var logTail = ""
            byName["build-log"]?.let { a ->
                gh.download(a.getString("archive_download_url"), tmp)
                unzip(tmp) { name, bytes ->
                    if (name.endsWith("errors.txt")) errorsTxt = String(bytes)
                    if (name.endsWith("build.log")) logTail = String(bytes).lines().takeLast(60).joinToString("\n")
                }
                tmp.delete()
            }
            val problems = parseProblems(errorsTxt.ifBlank { logTail })
            logTail.lines().filter { it.isNotBlank() }.takeLast(40).forEach { store.log(job, "│ $it") }
            store.update(job) {
                this.problems.clear(); this.problems.addAll(problems)
                state = if (conclusion == "cancelled") JobState.CANCELLED else JobState.FAILED
                stage = if (conclusion == "cancelled") "Cancelled" else "Failed"
                error = when {
                    problems.isNotEmpty() -> "${problems.count { it.severity != "warning" }} compile error(s)"
                    conclusion == "cancelled" -> "Cancelled"
                    else -> "Build failed ($conclusion). See the log."
                }
                finishedAt = System.currentTimeMillis()
            }
        }
        Notifications.buildResult(context, job)
    }

    private fun stage(job: BuildJob, s: JobState, p: Float, label: String) {
        store.update(job) { state = s; progress = p; stage = label }
        store.log(job, label)
    }

    private fun unzip(zip: File, onEntry: (String, ByteArray) -> Unit) {
        ZipInputStream(zip.inputStream()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (!e.isDirectory) onEntry(e.name, z.readBytes())
            }
        }
    }

    companion object {
        private val CLANG = Regex("""^(.*?\.(?:cpp|cc|c|h|hpp|cxx|inl)):(\d+):(?:(\d+):)?\s*(fatal error|error|warning):\s*(.*)$""")
        private val LINK = Regex("""undefined reference to [`'](.+)'""")

        /** Turns clang / linker output into Problems with paths relative to the project root. */
        fun parseProblems(text: String): List<Problem> {
            val out = LinkedHashSet<Problem>()
            text.lineSequence().forEach { raw ->
                val line = raw.substringAfter("C/C++: ").trim()
                CLANG.find(line)?.let { m ->
                    val path = m.groupValues[1].let { p ->
                        val i = p.indexOf("Classes/"); if (i >= 0) p.substring(i) else p.substringAfterLast("/cocos-work/")
                    }
                    out += Problem(path, m.groupValues[2].toInt(), m.groupValues[3].toIntOrNull() ?: 1,
                        if (m.groupValues[4] == "warning") "warning" else "error", m.groupValues[5])
                    return@forEach
                }
                LINK.find(line)?.let { m -> out += Problem("", 0, 0, "error", "Linker: undefined reference to ${m.groupValues[1]}") }
            }
            return out.take(200)
        }

        private const val README = """# Cocos2d-x cloud builds

This repository is managed automatically by **Server for Cocos**.
Every build commits your project to `project/` and GitHub Actions compiles it into an APK.

* `project/` - your Cocos2d-x sources (Classes/, Resources/, cocos.json)
* `.sfc/build.sh` - the build pipeline
* `signing/` - the key used to sign your APKs (keep it: updates need the same key)

Do not edit this repository by hand; your changes would be overwritten by the next build.
"""
    }
}
