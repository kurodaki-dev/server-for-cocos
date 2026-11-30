package dev.kurodaki.serverforcocos

import dev.kurodaki.serverforcocos.core.Problems
import dev.kurodaki.serverforcocos.local.Tar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.tukaani.xz.XZInputStream
import java.io.File
import java.nio.file.Files

class TarTest {
    @Test
    fun extractsGnuTarXzWithLongNamesAndExecBits() {
        val src = Files.createTempDirectory("src").toFile()
        val deep = File(src, "a".repeat(60) + "/" + "b".repeat(60) + "/" + "c".repeat(40)).apply { mkdirs() }
        File(deep, "header_with_a_long_name.h").writeText("#pragma once\n")
        File(src, "bin").mkdirs()
        File(src, "bin/clang-21").apply { writeText("#!/bin/sh\necho hi\n"); setExecutable(true) }
        File(src, "big.bin").writeBytes(ByteArray(3_000_001) { (it % 251).toByte() })
        val archive = File(src.parentFile, "t-${System.nanoTime()}.tar.xz")
        val p = ProcessBuilder("sh", "-c", "tar -cf - -C '${src.path}' . | xz -1 > '${archive.path}'").inheritIO().start()
        assertEquals(0, p.waitFor())

        val out = Files.createTempDirectory("out").toFile()
        Tar.extract(XZInputStream(archive.inputStream().buffered()), out)

        assertEquals("#pragma once\n", File(out, deep.relativeTo(src).path + "/header_with_a_long_name.h").readText())
        assertTrue(File(out, "bin/clang-21").canExecute())
        assertTrue(File(out, "big.bin").readBytes().contentEquals(File(src, "big.bin").readBytes()))
    }

    @Test
    fun parsesClangAndLinkerErrors() {
        val log = """
            /data/user/0/x/files/projects/p/src/Classes/Player.cpp:12:5: error: use of undeclared identifier 'foo'
            /data/user/0/x/files/projects/p/src/Classes/ui/Hud.h:3:10: warning: unused variable 'x'
            ld.lld: error: undefined symbol: Player::jump()
        """.trimIndent()
        val p = Problems.parse(log, "/data/user/0/x/files/projects/p/src")
        assertEquals(3, p.size)
        assertEquals("Classes/Player.cpp", p[0].file); assertEquals(12, p[0].line); assertEquals("error", p[0].severity)
        assertEquals("Classes/ui/Hud.h", p[1].file); assertEquals("warning", p[1].severity)
        assertTrue(p[2].message.contains("Player::jump()"))
    }
}
