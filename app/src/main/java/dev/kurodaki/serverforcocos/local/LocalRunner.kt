package dev.kurodaki.serverforcocos.local

import android.content.Context
import dev.kurodaki.serverforcocos.core.Problems
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class SourceFile(val name: String, val code: String)

/** Compiles and runs console C++ programs on the phone (Run button in Acode). */
class LocalRunner(private val context: Context) {
    private val lock = Any()

    fun run(files: List<SourceFile>, stdin: String, std: String): JSONObject {
      synchronized(lock) {
        require(Kit.ready) { "The compiler is not installed yet (open Server for Cocos)." }
        require(std in setOf("c++11", "c++14", "c++17", "c++20", "gnu++17", "gnu++20")) { "Unsupported standard $std" }
        val dir = File(context.cacheDir, "run").apply { deleteRecursively(); mkdirs() }
        files.forEach { f ->
            require(!f.name.contains("/") && !f.name.contains("..")) { "Invalid file name ${f.name}" }
            File(dir, f.name).writeText(f.code)
        }
        val sources = files.map { it.name }.filter { Regex(".*\\.(cpp|cc|cxx|c)$", RegexOption.IGNORE_CASE).matches(it) }
        require(sources.isNotEmpty()) { "Nothing to compile" }
        val exe = File(dir, "a.out")
        val proc = Proc()
        val cmd = mutableListOf(Kit.clangxx.path, "--target=aarch64-none-linux-android24", "--sysroot=${Kit.sysroot.path}",
            "-std=$std", "-O2", "-fuse-ld=lld", "-fPIE", "-pie", "-fdiagnostics-color=never")
        cmd += sources
        cmd += listOf("-o", exe.path)
        Kit.results().optJSONObject("console")?.optJSONArray("extra")?.strings()?.forEach {
            cmd += it.replace("@SYSROOT@", Kit.sysroot.path).replace("@GCC@", File(Kit.sdk, "gcc").path)
        }
        val c = proc.run(cmd, cwd = dir, timeoutSec = 120)
        val compilerOutput = c.output.replace(dir.path + "/", "")
        if (c.code != 0 || !exe.exists()) {
            return JSONObject().put("ok", false).put("exitCode", c.code).put("stdout", "").put("stderr", "")
                .put("compilerOutput", compilerOutput).put("backend", "on-device clang").put("timeMs", c.ms)
                .put("problems", JSONArray(Problems.parse(compilerOutput).map { it.toJson() }))
        }
        exe.setExecutable(true, false)
        val r = proc.run(listOf(exe.path), cwd = dir, timeoutSec = 15, stdin = stdin, maxOut = 200_000)
        return JSONObject().put("ok", r.code == 0).put("exitCode", r.code).put("stdout", r.output).put("stderr", "")
            .put("compilerOutput", compilerOutput).put("backend", "on-device clang").put("timeMs", c.ms + r.ms)
            .put("problems", JSONArray(Problems.parse(compilerOutput).map { it.toJson() }))
      }
    }
}
