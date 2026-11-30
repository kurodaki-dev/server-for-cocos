package dev.kurodaki.serverforcocos.local

import android.content.Context
import android.util.Base64
import com.android.apksig.ApkSigner
import dev.kurodaki.serverforcocos.core.BuildJob
import dev.kurodaki.serverforcocos.core.JobState
import dev.kurodaki.serverforcocos.core.JobStore
import dev.kurodaki.serverforcocos.core.Notifications
import dev.kurodaki.serverforcocos.core.Problem
import dev.kurodaki.serverforcocos.core.Problems
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/** A file of the user's project, as sent by the Acode plugin (path relative to project root). */
class ProjectFile(val path: String, val base64: String)

/** Runs toolchain processes; remembers them so a build can be cancelled. */
class Proc {
    private val live = ConcurrentHashMap.newKeySet<Process>()
    data class Result(val code: Int, val output: String, val ms: Long)

    fun run(cmd: List<String>, cwd: File? = null, timeoutSec: Long = 900, stdin: String? = null, maxOut: Int = 400_000): Result {
        val t0 = System.currentTimeMillis()
        val pb = ProcessBuilder(cmd).redirectErrorStream(true)
        if (cwd != null) pb.directory(cwd)
        Kit.env(pb)
        val p = pb.start()
        live += p
        try {
            if (stdin != null) p.outputStream.use { it.write(stdin.toByteArray()) } else p.outputStream.close()
            val sb = StringBuilder()
            val reader = Thread {
                runCatching {
                    p.inputStream.bufferedReader().use { r ->
                        val buf = CharArray(8192)
                        while (true) {
                            val n = r.read(buf); if (n < 0) break
                            if (sb.length < maxOut) sb.append(buf, 0, minOf(n, maxOut - sb.length))
                        }
                    }
                }
            }.apply { start() }
            val done = p.waitFor(timeoutSec, TimeUnit.SECONDS)
            if (!done) { p.destroyForcibly(); reader.join(2000); return Result(-999, sb.toString() + "\n[killed: time limit of ${timeoutSec}s exceeded]", System.currentTimeMillis() - t0) }
            reader.join(5000)
            if (sb.length >= maxOut) sb.append("\n[output truncated]")
            return Result(p.exitValue(), sb.toString(), System.currentTimeMillis() - t0)
        } finally { live -= p }
    }

    fun killAll() { live.forEach { runCatching { it.destroyForcibly() } } }
}

/**
 * Builds Cocos2d-x games entirely on the phone:
 *   sources -> clang (incremental, parallel) -> lld -> libMyGame.so -> APK from template -> apksig -> install.
 */
class LocalBuilder(
    private val context: Context,
    private val store: JobStore,
    private val scope: CoroutineScope,
) {
    private val running = ConcurrentHashMap<String, Pair<Job, Proc>>()

    fun start(files: List<ProjectFile>, cocos: JSONObject, buildType: String?): BuildJob {
        require(Kit.ready) { "The compiler is not installed yet (open Server for Cocos)." }
        require(files.any { it.path.startsWith("Classes/") }) { "No Classes/ folder in the project" }
        store.active()?.let { throw IllegalStateException("A build is already running (${it.appName}).") }
        val type = (buildType ?: cocos.optString("buildType", "release")).ifBlank { "release" }
        val job = BuildJob(
            id = UUID.randomUUID().toString().substring(0, 8),
            appName = cocos.optString("name", "MyGame"),
            packageName = cocos.optString("package", "com.cocos.mygame"),
            buildType = type,
        )
        store.add(job)
        val proc = Proc()
        val j = scope.launch {
            try {
                build(job, files, cocos, type, proc)
            } catch (e: CancellationException) {
                store.update(job) { state = JobState.CANCELLED; stage = "Cancelled"; finishedAt = System.currentTimeMillis() }
            } catch (e: Throwable) {
                store.log(job, "[err] ${e.message}")
                store.update(job) {
                    if (state != JobState.FAILED) { state = JobState.FAILED; stage = "Failed" }
                    if (error.isEmpty()) error = e.message ?: e.toString()
                    finishedAt = System.currentTimeMillis()
                }
                Notifications.buildResult(context, job)
            } finally {
                running.remove(job.id)
            }
        }
        running[job.id] = j to proc
        return job
    }

    fun cancel(id: String): Boolean {
        val r = running[id] ?: return false
        r.second.killAll(); r.first.cancel()
        return true
    }

    private fun validate(c: JSONObject) {
        require(Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$").matches(c.optString("package"))) {
            "Invalid package name '${c.optString("package")}' (example: com.studio.game)"
        }
    }

    private suspend fun build(job: BuildJob, files: List<ProjectFile>, cocos: JSONObject, type: String, proc: Proc) {
        validate(cocos)
        val t0 = System.currentTimeMillis()
        stage(job, JobState.PREPARING, 0.02f, "Syncing project files")
        val pdir = File(context.filesDir, "projects/${cocos.getString("package")}")
        val src = File(pdir, "src")
        syncFiles(src, files)

        val flags = Kit.flags()
        val results = Kit.results()
        val sdk = Kit.sdk.path
        fun sub(a: String) = a.replace("@COCOS@", sdk).replace("@SYSROOT@", Kit.sysroot.path)
            .replace("@GCC@", File(Kit.sdk, "gcc").path).replace("@PROJECT@", src.path)
        val compileFlags = flags.getJSONArray("compile").strings().map(::sub).toMutableList()
        // every folder in Classes is an include dir (same as the cloud pipeline)
        File(src, "Classes").walkTopDown().filter { it.isDirectory }.forEach { compileFlags += "-I${it.path}" }
        if (type == "debug") compileFlags += listOf("-UNDEBUG", "-DCOCOS2D_DEBUG=1")
        cocos.optString("cppFlags").takeIf { it.isNotBlank() }?.let { compileFlags += it.trim().split(Regex("\\s+")) }

        // ------------------------------------------------------------------ compile
        val objDir = File(pdir, "obj/$type").apply { mkdirs() }
        val sources = File(src, "Classes").walkTopDown()
            .filter { it.isFile && it.extension.lowercase() in setOf("cpp", "cc", "cxx", "c") }.toList() +
            File(Kit.sdk, "glue/main.cpp")
        val flagsHash = sha1(compileFlags.joinToString("\u0000").toByteArray())
        val work = sources.map { s ->
            val rel = s.path.removePrefix(src.path).removePrefix(Kit.sdk.path).trimStart('/')
            val base = File(objDir, rel.replace('/', '_'))
            CompileUnit(s, rel, File(base.path + ".o"), File(base.path + ".d"), File(base.path + ".hash"))
        }
        // remove objects of deleted sources
        val keep = work.flatMap { listOf(it.obj.name, it.dep.name, it.hash.name) }.toSet()
        objDir.listFiles()?.filter { it.name !in keep }?.forEach { it.delete() }

        val todo = work.filter { it.currentHash(flagsHash) != it.storedHash() || !it.obj.exists() }
        store.log(job, "[info] ${work.size} source files, ${todo.size} to compile (${work.size - todo.size} up to date)")
        stage(job, JobState.COMPILING, 0.05f, if (todo.isEmpty()) "Nothing to compile" else "Compiling ${todo.size} file(s)")
        val parallel = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
        val sem = Semaphore(parallel)
        var done = 0
        val outputs = coroutineScope {
            todo.map { u ->
                async {
                    sem.withPermit {
                        ensureActive()
                        val r = proc.run(listOf(Kit.clangxx.path) + compileFlags +
                            listOf("-MD", "-MF", u.dep.path, "-c", u.source.path, "-o", u.obj.path), cwd = src)
                        synchronized(this@LocalBuilder) { done++ }
                        store.update(job) { progress = 0.05f + 0.75f * done / todo.size; stage = "Compiling ($done/${todo.size})" }
                        if (r.code == 0) { u.hash.writeText(u.currentHash(flagsHash)); store.log(job, "[ok] ${u.rel} (${r.ms / 100 / 10.0}s)") }
                        else { u.hash.delete(); u.obj.delete(); store.log(job, "[err] ${u.rel}") }
                        if (r.output.isNotBlank()) r.output.lineSequence().filter { it.isNotBlank() }.take(80).forEach { store.log(job, "[out] $it") }
                        u to r
                    }
                }
            }.awaitAll()
        }
        val problems = outputs.flatMap { (_, r) -> Problems.parse(r.output, src.path) }
        if (outputs.any { it.second.code != 0 }) {
            fail(job, problems, "${problems.count { it.severity == "error" }.coerceAtLeast(1)} compile error(s)")
            return
        }

        // ------------------------------------------------------------------ link
        stage(job, JobState.LINKING, 0.82f, "Linking libMyGame.so")
        val so = File(pdir, "out/$type/libMyGame.so").apply { parentFile?.mkdirs(); delete() }
        val objs = work.map { it.obj.path }
        val link = mutableListOf(Kit.clangxx.path)
        flags.getJSONArray("link").strings().forEach { a ->
            when (a) {
                "@OBJECTS@" -> link += objs
                else -> link += sub(a).replace("@OUTPUT@", so.path)
            }
        }
        results.optJSONObject("link")?.optJSONArray("extra")?.strings()?.forEach { link += sub(it) }
        if (type == "release") link += "-Wl,-s"
        val lr = proc.run(link, cwd = src)
        if (lr.output.isNotBlank()) lr.output.lineSequence().filter { it.isNotBlank() }.take(120).forEach { store.log(job, "[out] $it") }
        if (lr.code != 0 || !so.exists()) {
            fail(job, Problems.parse(lr.output, src.path), "Link failed")
            return
        }
        store.log(job, "[ok] libMyGame.so (${so.length() / 1024} KB, ${lr.ms / 1000}s)")

        // ------------------------------------------------------------------ package + sign
        stage(job, JobState.PACKAGING, 0.9f, "Packaging APK")
        val unsigned = File(pdir, "out/$type/unsigned.apk")
        val opts = ApkAssembler.Options().apply {
            packageName = cocos.getString("package")
            label = cocos.optString("name", "MyGame")
            versionCode = cocos.optInt("versionCode", 1)
            versionName = cocos.optString("versionName", "1.0")
            orientation = cocos.optString("orientation", "landscape")
            debuggable = type == "debug"
            nativeLib = so
            assetsDir = File(src, "Resources")
            icon = File(src, "icon.png").takeIf { it.exists() }?.readBytes()
        }
        ApkAssembler.assemble(File(Kit.sdk, "template.apk"), unsigned, opts)
        stage(job, JobState.PACKAGING, 0.95f, "Signing APK")
        val cert = DevCert.loadOrCreate(File(context.filesDir, "signing"), "Server for Cocos")
        val apk = File(context.filesDir, "apks/${job.id}.apk").apply { parentFile?.mkdirs() }
        val signer = ApkSigner.SignerConfig.Builder("sfc", cert.key, listOf(cert.cert)).build()
        ApkSigner.Builder(listOf(signer))
            .setInputApk(unsigned).setOutputApk(apk)
            .setMinSdkVersion(21)
            .setV1SigningEnabled(true).setV2SigningEnabled(true).setV3SigningEnabled(false)
            .build().sign()
        unsigned.delete()
        store.update(job) {
            apkPath = apk.path; apkSize = apk.length(); state = JobState.SUCCESS; progress = 1f
            stage = "APK ready"; finishedAt = System.currentTimeMillis(); this.problems.clear(); this.problems.addAll(problems)
        }
        store.log(job, "[ok] APK ready (${apk.length() / 1024} KB) in ${(System.currentTimeMillis() - t0) / 1000}s")
        Notifications.buildResult(context, job)
    }

    private fun fail(job: BuildJob, problems: List<Problem>, message: String) {
        store.update(job) {
            this.problems.clear(); this.problems.addAll(problems)
            state = JobState.FAILED; stage = "Failed"; error = message; finishedAt = System.currentTimeMillis()
        }
        store.log(job, "[err] $message")
        Notifications.buildResult(context, job)
    }

    private fun stage(job: BuildJob, s: JobState, p: Float, label: String) {
        store.update(job) { state = s; progress = p; stage = label }
        store.log(job, "[step] $label")
    }

    /** Writes changed files only (keeps mtimes => incremental builds), deletes removed ones. */
    private fun syncFiles(src: File, files: List<ProjectFile>) {
        src.mkdirs()
        val wanted = HashSet<String>()
        for (f in files) {
            require(!f.path.contains("..")) { "Invalid path ${f.path}" }
            val out = File(src, f.path)
            wanted += out.path
            val bytes = Base64.decode(f.base64, Base64.DEFAULT)
            if (out.exists() && out.length() == bytes.size.toLong() && out.readBytes().contentEquals(bytes)) continue
            out.parentFile?.mkdirs()
            out.writeBytes(bytes)
        }
        listOf("Classes", "Resources").map { File(src, it) }.filter { it.exists() }.forEach { dir ->
            dir.walkBottomUp().forEach { f ->
                if (f.isFile && f.path !in wanted) f.delete()
                else if (f.isDirectory && f.listFiles().isNullOrEmpty() && f != dir) f.delete()
            }
        }
        listOf("icon.png", "CMakeLists.txt").map { File(src, it) }.filter { it.exists() && it.path !in wanted }.forEach { it.delete() }
    }

    private class CompileUnit(val source: File, val rel: String, val obj: File, val dep: File, val hash: File) {
        fun storedHash(): String = if (hash.exists()) hash.readText() else ""
        /** Hash of flags + source + every project header it included last time. */
        fun currentHash(flagsHash: String): String {
            val md = MessageDigest.getInstance("SHA-1")
            md.update(flagsHash.toByteArray()); md.update(source.readBytes())
            if (dep.exists()) {
                dep.readText().replace("\\\n", " ").split(Regex("\\s+")).drop(1)
                    .filter { it.isNotBlank() && !it.contains("/kit/sdk/") && !it.endsWith(":") }
                    .forEach { p -> val f = File(p); md.update(p.toByteArray()); if (f.exists()) md.update(f.readBytes()) else md.update(byteArrayOf(0)) }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }
    }

    companion object {
        fun sha1(b: ByteArray) = MessageDigest.getInstance("SHA-1").digest(b).joinToString("") { "%02x".format(it) }
    }
}

fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }
