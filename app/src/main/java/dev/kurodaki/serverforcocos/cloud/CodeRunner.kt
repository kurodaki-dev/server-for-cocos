package dev.kurodaki.serverforcocos.cloud

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class SourceFile(val name: String, val code: String)

data class RunResult(
    val ok: Boolean,
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
    val compilerOutput: String,
    val backend: String,
    val timeMs: Long,
) {
    fun toJson() = JSONObject().put("ok", ok).put("exitCode", exitCode).put("stdout", stdout).put("stderr", stderr)
        .put("compilerOutput", compilerOutput).put("backend", backend).put("timeMs", timeMs)
        .put("problems", JSONArray(CloudBuilder.parseProblems(compilerOutput).map { it.toJson() }))
}

/**
 * Compiles and runs console C++ programs in a remote sandbox, so nothing has to be installed on the phone.
 * Primary backend: Wandbox. Fallback: Compiler Explorer (godbolt.org).
 */
object CodeRunner {
    private val json = "application/json; charset=utf-8".toMediaType()

    fun run(files: List<SourceFile>, stdin: String, std: String, compiler: String): RunResult {
        val errors = mutableListOf<String>()
        try { return wandbox(files, stdin, std, compiler) } catch (e: Exception) { errors += "Wandbox: ${e.message}" }
        try { return godbolt(files, stdin, std) } catch (e: Exception) { errors += "Compiler Explorer: ${e.message}" }
        throw IllegalStateException("No compiler backend reachable. Check your internet connection.\n" + errors.joinToString("\n"))
    }

    private fun post(url: String, body: JSONObject): JSONObject {
        val req = Request.Builder().url(url).header("Accept", "application/json").header("User-Agent", "ServerForCocos")
            .post(body.toString().toRequestBody(json)).build()
        GitHubApi.client.newCall(req).execute().use { r ->
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) error("HTTP ${r.code} ${text.take(200)}")
            return JSONObject(text)
        }
    }

    private fun wandbox(files: List<SourceFile>, stdin: String, std: String, compiler: String): RunResult {
        val t0 = System.currentTimeMillis()
        val main = files.first()
        val others = files.drop(1)
        val extraCpp = others.filter { it.name.endsWith(".cpp") || it.name.endsWith(".cc") }.joinToString("\n") { it.name }
        val body = JSONObject()
            .put("compiler", compiler.ifBlank { "gcc-head" })
            .put("code", main.code)
            .put("codes", JSONArray(others.map { JSONObject().put("file", it.name).put("code", it.code) }))
            .put("stdin", stdin)
            .put("options", "warning")
            .put("compiler-option-raw", "-std=$std\n-O2\n-pthread" + if (extraCpp.isNotEmpty()) "\n$extraCpp" else "")
            .put("save", false)
        val r = post("https://wandbox.org/api/compile.json", body)
        val status = r.optString("status", "-1").toIntOrNull() ?: -1
        val compilerOut = r.optString("compiler_message", r.optString("compiler_error", ""))
            .replace("prog.cc", main.name)
        return RunResult(
            ok = status == 0 && r.optString("signal").isEmpty(),
            exitCode = status,
            stdout = r.optString("program_output"),
            stderr = r.optString("program_error") + r.optString("signal").let { if (it.isNotEmpty()) "\n[signal] $it" else "" },
            compilerOutput = compilerOut,
            backend = "wandbox/${compiler.ifBlank { "gcc-head" }}",
            timeMs = System.currentTimeMillis() - t0,
        )
    }

    private fun godbolt(files: List<SourceFile>, stdin: String, std: String): RunResult {
        val t0 = System.currentTimeMillis()
        // Compiler Explorer compiles one translation unit: inline local headers, concatenate sources.
        val headers = files.filter { it.name.endsWith(".h") || it.name.endsWith(".hpp") }.associateBy { it.name }
        fun inlineHeaders(code: String, seen: MutableSet<String>): String = code.lines().joinToString("\n") { l ->
            val m = Regex("""^\s*#\s*include\s+"([^"]+)"""").find(l)
            val h = m?.groupValues?.get(1)?.let { headers[it] }
            if (h != null) { if (seen.add(h.name)) inlineHeaders(h.code, seen) else "" } else l
        }
        val seen = mutableSetOf<String>()
        val source = files.filterNot { headers.containsKey(it.name) }.joinToString("\n") { inlineHeaders(it.code, seen) }
        var last: Exception? = null
        for (id in listOf("g141", "g132", "clang1810")) {
            try {
                val body = JSONObject()
                    .put("source", source).put("lang", "c++").put("allowStoreCodeDebug", false)
                    .put("options", JSONObject()
                        .put("userArguments", "-std=$std -O2 -pthread")
                        .put("executeParameters", JSONObject().put("args", JSONArray()).put("stdin", stdin))
                        .put("compilerOptions", JSONObject().put("executorRequest", true))
                        .put("filters", JSONObject().put("execute", true)))
                val r = post("https://godbolt.org/api/compiler/$id/compile", body)
                fun lines(o: JSONObject?, k: String) = o?.optJSONArray(k)?.let { a ->
                    (0 until a.length()).joinToString("\n") { a.getJSONObject(it).optString("text") } } ?: ""
                val build = r.optJSONObject("buildResult")
                val code = r.optInt("code", -1)
                return RunResult(
                    ok = code == 0 && (build?.optInt("code", 0) ?: 0) == 0,
                    exitCode = code,
                    stdout = lines(r, "stdout"),
                    stderr = lines(r, "stderr"),
                    compilerOutput = lines(build, "stderr").replace("<source>", files.first().name),
                    backend = "godbolt/$id",
                    timeMs = System.currentTimeMillis() - t0,
                )
            } catch (e: Exception) { last = e }
        }
        throw last ?: IllegalStateException("Compiler Explorer failed")
    }
}
