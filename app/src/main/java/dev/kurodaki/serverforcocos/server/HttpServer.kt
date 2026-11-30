package dev.kurodaki.serverforcocos.server

import dev.kurodaki.serverforcocos.BuildConfig
import dev.kurodaki.serverforcocos.SfcApp
import dev.kurodaki.serverforcocos.cloud.CodeRunner
import dev.kurodaki.serverforcocos.cloud.ProjectFile
import dev.kurodaki.serverforcocos.cloud.SourceFile
import fi.iki.elonen.NanoHTTPD
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream

/**
 * Local REST API used by the Acode plugin. Bound to 127.0.0.1 only: nothing is exposed to the network.
 *
 *  GET  /api/status                 server + GitHub status
 *  POST /api/run                    compile & run console C++ {files:[{name,code}], stdin, std}
 *  POST /api/build                  start a Cocos2d-x cloud build {cocos:{...}, files:[{path,data}]}
 *  GET  /api/jobs                   build history
 *  GET  /api/jobs/{id}?since=N      job detail + new log lines
 *  POST /api/jobs/{id}/cancel       cancel a build
 *  GET  /api/jobs/{id}/apk          download the APK
 *  POST /api/github/connect         {token} - connect GitHub from the plugin
 */
class HttpServer(port: Int) : NanoHTTPD("127.0.0.1", port) {
    private val app get() = SfcApp.instance

    override fun serve(session: IHTTPSession): Response {
        if (session.method == Method.OPTIONS) return cors(newFixedLengthResponse(Response.Status.NO_CONTENT, MIME_PLAINTEXT, ""))
        val resp = try {
            route(session)
        } catch (e: IllegalArgumentException) {
            err(Response.Status.BAD_REQUEST, e.message ?: "Bad request")
        } catch (e: IllegalStateException) {
            err(Response.Status.CONFLICT, e.message ?: "Conflict")
        } catch (e: Exception) {
            err(Response.Status.INTERNAL_ERROR, e.message ?: e.toString())
        }
        return cors(resp)
    }

    private fun route(s: IHTTPSession): Response {
        val path = s.uri.trimEnd('/')
        val parts = path.split('/').filter { it.isNotEmpty() }
        return when {
            path == "" || path == "/api" || path == "/api/status" -> ok(status())
            path == "/api/run" && s.method == Method.POST -> runCode(body(s))
            path == "/api/build" && s.method == Method.POST -> startBuild(body(s))
            path == "/api/jobs" -> ok(JSONObject().put("jobs", JSONArray(app.jobs.all().map { it.toJson() })))
            path == "/api/github/connect" && s.method == Method.POST -> {
                val login = app.builder.connect(body(s).getString("token"))
                ok(JSONObject().put("login", login))
            }
            parts.size >= 3 && parts[0] == "api" && parts[1] == "jobs" -> jobRoute(s, parts[2], parts.getOrNull(3))
            else -> err(Response.Status.NOT_FOUND, "Unknown endpoint ${s.uri}")
        }
    }

    private fun status(): JSONObject {
        val p = app.prefs.value
        return JSONObject()
            .put("ok", true).put("app", "Server for Cocos").put("version", BuildConfig.VERSION_NAME)
            .put("api", 1)
            .put("github", JSONObject().put("connected", p.githubToken.isNotBlank() && p.githubLogin.isNotBlank())
                .put("login", p.githubLogin).put("repo", p.buildRepo))
            .put("activeJob", app.jobs.active()?.toJson())
            .put("engine", "cocos2d-x 4.0").put("ndk", "r21e")
    }

    private fun runCode(b: JSONObject): Response {
        val arr = b.optJSONArray("files") ?: JSONArray().put(JSONObject().put("name", "main.cpp").put("code", b.getString("code")))
        val files = (0 until arr.length()).map { arr.getJSONObject(it).let { f -> SourceFile(f.getString("name"), f.getString("code")) } }
        require(files.isNotEmpty()) { "No source file" }
        require(files.sumOf { it.code.length } < 400_000) { "Source too large for the online runner" }
        val r = CodeRunner.run(files, b.optString("stdin"), b.optString("std", "c++17"), app.prefs.value.runCompiler)
        return ok(r.toJson())
    }

    private fun startBuild(b: JSONObject): Response {
        val cocos = b.optJSONObject("cocos") ?: JSONObject()
        val arr = b.getJSONArray("files")
        var total = 0L
        val files = (0 until arr.length()).map { i ->
            val f = arr.getJSONObject(i)
            val path = f.getString("path").replace('\\', '/').trimStart('/')
            require(!path.contains("..")) { "Invalid path $path" }
            val data = f.getString("data"); total += data.length
            ProjectFile(path, data)
        }
        require(total < 90L * 1024 * 1024) { "Project is too large (max ~65 MB)" }
        val job = app.builder.start(files, cocos, b.optString("buildType").ifBlank { null })
        return ok(job.toJson())
    }

    private fun jobRoute(s: IHTTPSession, id: String, action: String?): Response {
        val job = app.jobs.get(id) ?: return err(Response.Status.NOT_FOUND, "Unknown job $id")
        return when (action) {
            null -> {
                val since = s.parameters["since"]?.firstOrNull()?.toIntOrNull() ?: 0
                ok(job.toJson(includeLog = true, since = since))
            }
            "cancel" -> ok(JSONObject().put("cancelled", app.builder.cancel(id)))
            "apk" -> {
                val f = File(job.apkPath)
                if (job.apkPath.isEmpty() || !f.exists()) return err(Response.Status.NOT_FOUND, "No APK for this job")
                newFixedLengthResponse(Response.Status.OK, "application/vnd.android.package-archive", FileInputStream(f), f.length())
                    .apply { addHeader("Content-Disposition", "attachment; filename=\"${job.appName.replace(Regex("[^A-Za-z0-9_-]"), "_")}.apk\"") }
            }
            "delete" -> { app.jobs.delete(id); ok(JSONObject().put("deleted", true)) }
            else -> err(Response.Status.NOT_FOUND, "Unknown action $action")
        }
    }

    private fun body(s: IHTTPSession): JSONObject {
        val len = s.headers["content-length"]?.toLongOrNull() ?: 0
        require(len < 100L * 1024 * 1024) { "Request too large" }
        val map = HashMap<String, String>()
        s.parseBody(map)
        val raw = map["postData"] ?: map["content"]?.let { File(it).readText() } ?: ""
        require(raw.isNotBlank()) { "Empty request body" }
        return JSONObject(raw)
    }

    private fun ok(o: JSONObject): Response = newFixedLengthResponse(Response.Status.OK, "application/json", o.toString())
    private fun err(st: Response.Status, msg: String): Response =
        newFixedLengthResponse(st, "application/json", JSONObject().put("ok", false).put("error", msg).toString())

    private fun cors(r: Response): Response = r.apply {
        addHeader("Access-Control-Allow-Origin", "*")
        addHeader("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
        addHeader("Access-Control-Allow-Headers", "Content-Type")
        addHeader("Access-Control-Allow-Private-Network", "true")
        addHeader("Cache-Control", "no-store")
    }
}
