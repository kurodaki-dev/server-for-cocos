package dev.kurodaki.serverforcocos.core

object Problems {
    private val CLANG = Regex("""^(.*?\.(?:cpp|cc|c|h|hpp|cxx|inl)):(\d+):(?:(\d+):)?\s*(fatal error|error|warning):\s*(.*)$""")
    private val LINK = Regex("""undefined (?:reference|symbol)[: ]+[`']?([^'\s]+)'?""")

    /** Turns clang / lld output into Problems; paths are made relative to [root] when possible. */
    fun parse(text: String, root: String? = null): List<Problem> {
        val out = LinkedHashSet<Problem>()
        text.lineSequence().forEach { raw ->
            val line = raw.trim()
            CLANG.find(line)?.let { m ->
                var path = m.groupValues[1]
                if (root != null && path.startsWith(root)) path = path.removePrefix(root).trimStart('/')
                val i = path.indexOf("Classes/")
                if (i > 0) path = path.substring(i)
                out += Problem(path, m.groupValues[2].toInt(), m.groupValues[3].toIntOrNull() ?: 1,
                    if (m.groupValues[4] == "warning") "warning" else "error", m.groupValues[5])
                return@forEach
            }
            LINK.find(line)?.let { m -> out += Problem("", 0, 0, "error", "Linker: undefined reference to ${m.groupValues[1]}") }
        }
        return out.take(300)
    }
}
