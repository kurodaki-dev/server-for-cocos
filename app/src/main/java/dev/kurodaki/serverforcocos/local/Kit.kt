package dev.kurodaki.serverforcocos.local

import android.content.Context
import android.system.Os
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import org.tukaani.xz.XZInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.util.concurrent.TimeUnit

data class KitStatus(
    val state: String = "missing",   // missing | installing | ready | error | unsupported
    val progress: Float = 0f,
    val stage: String = "",
    val error: String = "",
) {
    fun toJson(): JSONObject = JSONObject().put("state", state).put("progress", progress.toDouble())
        .put("stage", stage).put("error", error)
}

/**
 * The on-device build kit, shipped inside the APK (assets/buildkit) and unpacked once:
 *   tc/   clang + lld for ARM64 Android
 *   sdk/  Cocos2d-x 4.0 prebuilt + headers + NDK r21e sysroot + template APK + flags.json
 */
object Kit {
    private val _status = MutableStateFlow(KitStatus())
    val status: StateFlow<KitStatus> = _status

    lateinit var root: File
        private set
    val tc get() = File(root, "tc")
    val sdk get() = File(root, "sdk")
    val clangxx get() = File(tc, "bin/clang++")
    val sysroot get() = File(sdk, "sysroot")

    private var version = ""

    fun init(ctx: Context) {
        root = File(ctx.filesDir, "kit")
        version = runCatching { ctx.assets.open("buildkit/kit-version.txt").bufferedReader().readText().trim() }.getOrDefault("")
        _status.value = when {
            !supported() -> KitStatus("unsupported", error = "This phone is not ARM64 (arm64-v8a). Cocos builds need a 64-bit ARM CPU.")
            version.isEmpty() -> KitStatus("error", error = "This build of Server for Cocos does not contain the build kit.")
            File(root, ".version").takeIf { it.exists() }?.readText()?.trim() == version && clangxx.exists() -> KitStatus("ready", 1f, "Ready")
            else -> KitStatus("missing")
        }
    }

    fun supported() = android.os.Build.SUPPORTED_ABIS.contains("arm64-v8a")
    val ready get() = _status.value.state == "ready"

    fun flags(): JSONObject = JSONObject(File(sdk, "flags.json").readText())
    fun results(): JSONObject = runCatching { JSONObject(File(sdk, "results.json").readText()) }.getOrDefault(JSONObject())

    @Synchronized
    fun install(ctx: Context) {
        if (ready || _status.value.state == "installing" || _status.value.state == "unsupported") return
        try {
            _status.value = KitStatus("installing", 0f, "Removing old kit")
            root.deleteRecursively()
            root.mkdirs()
            val parts = listOf("toolchain-aarch64.tar.xz" to "tc", "cocos-sdk.tar.xz" to "sdk")
            val sizes = parts.map { (a, _) -> runCatching { ctx.assets.openFd("buildkit/$a").use { it.length } }.getOrDefault(1L) }
            val total = sizes.sum().toFloat()
            var done = 0L
            parts.forEachIndexed { i, (asset, dir) ->
                val base = done
                val label = if (dir == "tc") "Unpacking compiler" else "Unpacking Cocos2d-x engine"
                ctx.assets.open("buildkit/$asset").use { raw ->
                    val counting = CountingInputStream(BufferedInputStream(raw, 1 shl 16)) { n ->
                        _status.value = KitStatus("installing", (base + n) / total, label)
                    }
                    Tar.extract(XZInputStream(counting), File(root, dir))
                }
                done += sizes[i]
            }
            // the template results of the CI test live next to flags.json
            runCatching { ctx.assets.open("buildkit/results.json").use { File(sdk, "results.json").outputStream().use { o -> it.copyTo(o) } } }
            _status.value = KitStatus("installing", 0.99f, "Checking compiler")
            val p = ProcessBuilder(clangxx.path, "--version").redirectErrorStream(true).also { env(it) }.start()
            val out = p.inputStream.bufferedReader().readText()
            if (!p.waitFor(60, TimeUnit.SECONDS) || p.exitValue() != 0) error("clang does not start: ${out.take(400)}")
            File(root, ".version").writeText(version)
            _status.value = KitStatus("ready", 1f, out.lineSequence().firstOrNull()?.trim() ?: "Ready")
        } catch (e: Throwable) {
            _status.value = KitStatus("error", 0f, "Failed", e.message ?: e.toString())
        }
    }

    /** Environment for every process of the toolchain. */
    fun env(pb: ProcessBuilder) {
        val env = pb.environment()
        env["LD_LIBRARY_PATH"] = File(tc, "lib").path
        val tmp = File(root, "tmp").apply { mkdirs() }
        env["TMPDIR"] = tmp.path
        env["HOME"] = root.path
        env["PATH"] = File(tc, "bin").path + ":/system/bin"
    }

    private class CountingInputStream(input: InputStream, val onProgress: (Long) -> Unit) : FilterInputStream(input) {
        private var count = 0L
        private var last = 0L
        override fun read(): Int = super.read().also { if (it >= 0) tick(1) }
        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) tick(it.toLong()) }
        private fun tick(n: Long) { count += n; if (count - last > 256 * 1024) { last = count; onProgress(count) } }
    }
}

/** Minimal tar reader (ustar + GNU long names + pax path), with symlinks and exec bits. */
object Tar {
    fun extract(input: InputStream, dest: File) {
        dest.mkdirs()
        val canonicalDest = dest.canonicalPath
        val header = ByteArray(512)
        var longName: String? = null
        var longLink: String? = null
        input.use { ins ->
            while (true) {
                if (!readFully(ins, header)) break
                if (header.all { it.toInt() == 0 }) break
                var name = cstr(header, 0, 100)
                val mode = octal(header, 100, 8).toInt()
                val size = octal(header, 124, 12)
                val type = header[156].toInt().toChar()
                var link = cstr(header, 157, 100)
                if (String(header, 257, 5, Charsets.US_ASCII) == "ustar") {
                    val prefix = cstr(header, 345, 155)
                    if (prefix.isNotEmpty()) name = "$prefix/$name"
                }
                if (type == 'L' || type == 'K' || type == 'x' || type == 'g') {
                    val data = ByteArray(size.toInt()); readFully(ins, data); skipPad(ins, size)
                    when (type) {
                        'L' -> longName = String(data, Charsets.UTF_8).trimEnd('\u0000')
                        'K' -> longLink = String(data, Charsets.UTF_8).trimEnd('\u0000')
                        'x' -> String(data, Charsets.UTF_8).lineSequence().forEach { rec ->
                            val kv = rec.substringAfter(' ', "")
                            if (kv.startsWith("path=")) longName = kv.removePrefix("path=")
                            if (kv.startsWith("linkpath=")) longLink = kv.removePrefix("linkpath=")
                        }
                    }
                    continue
                }
                longName?.let { name = it }; longName = null
                longLink?.let { link = it }; longLink = null
                name = name.removePrefix("./").trimEnd('/')
                if (name.isEmpty() || name == ".") { skip(ins, size); continue }
                val out = File(dest, name)
                require(out.canonicalPath.startsWith(canonicalDest)) { "bad path in archive: $name" }
                when (type) {
                    '5' -> out.mkdirs()
                    '2' -> {
                        out.parentFile?.mkdirs(); out.delete()
                        Os.symlink(link, out.path)
                    }
                    '1' -> {
                        out.parentFile?.mkdirs()
                        File(dest, link.removePrefix("./")).copyTo(out, overwrite = true)
                    }
                    else -> {
                        out.parentFile?.mkdirs()
                        out.outputStream().use { o ->
                            var left = size
                            val buf = ByteArray(1 shl 16)
                            while (left > 0) {
                                val n = ins.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                                if (n < 0) error("truncated archive")
                                o.write(buf, 0, n); left -= n
                            }
                        }
                        skipPad(ins, size)
                        if (mode and 0b001_000_000 != 0) out.setExecutable(true, false)
                    }
                }
            }
        }
    }

    private fun readFully(i: InputStream, b: ByteArray): Boolean {
        var off = 0
        while (off < b.size) { val n = i.read(b, off, b.size - off); if (n < 0) return off > 0 && error("truncated"); off += n }
        return true
    }
    private fun skip(i: InputStream, size: Long) { var left = size + pad(size); val buf = ByteArray(8192); while (left > 0) { val n = i.read(buf, 0, minOf(8192L, left).toInt()); if (n < 0) break; left -= n } }
    private fun skipPad(i: InputStream, size: Long) { val p = pad(size); if (p > 0) readFully(i, ByteArray(p.toInt())) }
    private fun pad(size: Long) = (512 - size % 512) % 512
    private fun cstr(b: ByteArray, off: Int, len: Int): String {
        var end = off; while (end < off + len && b[end].toInt() != 0) end++
        return String(b, off, end - off, Charsets.UTF_8)
    }
    private fun octal(b: ByteArray, off: Int, len: Int): Long {
        if (b[off].toInt() and 0x80 != 0) { // base-256 (GNU, large files)
            var v = 0L; for (i in off + 1 until off + len) v = (v shl 8) or (b[i].toLong() and 0xff); return v
        }
        val s = cstr(b, off, len).trim().trim('\u0000')
        return if (s.isEmpty()) 0 else s.toLong(8)
    }
}
