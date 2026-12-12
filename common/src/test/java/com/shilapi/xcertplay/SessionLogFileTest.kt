package com.shilapi.xcertplay

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionLogFileTest {
    @Test
    fun bufferedPreRedactedWritesFlushOnDemandAndRotateAcrossArchives() {
        val dir = Files.createTempDirectory("carplay-session-log").toFile()
        val file = File(dir, "diplay.log")
        val log = SessionLogFile(file)
        try {
            log.reset("session-1")
            log.appendPreRedacted("line-a", flushNow = false)
            log.appendPreRedacted("line-b", flushNow = false)
            log.flush()
            val text = file.readText()
            assertTrue(text.contains("session-1"))
            assertTrue(text.contains("line-a"))
            assertTrue(text.contains("line-b"))

            // Reset rotates current log to previous.log via rename.
            log.reset("session-2")
            val archived = File(dir, "previous.log")
            assertTrue(archived.isFile)
            assertTrue(archived.readText().contains("session-1"))
            assertTrue(file.readText().contains("session-2"))
            assertFalse(file.readText().contains("session-1"))

            // Trigger size-based rotation past MAX_BYTES.
            val chunk = "x".repeat(4096)
            repeat(140) { log.appendPreRedacted(chunk, flushNow = false) }
            log.flush()
            assertTrue(File(dir, "previous-2.log").isFile)
            assertTrue(file.length() < SessionLogFile.MAX_BYTES)
        } finally {
            log.close()
            dir.deleteRecursively()
        }
    }

    @Test
    fun appendStillRedactsSensitiveLines() {
        val dir = Files.createTempDirectory("carplay-session-log-redact").toFile()
        val file = File(dir, "diplay.log")
        val log = SessionLogFile(file)
        try {
            log.reset("header")
            log.append("safe peer=192.168.43.1")
            log.append("secret password=topsecret")
            val lines = file.readLines()
            assertEquals(2, lines.size)
            assertTrue(lines[1].contains("peer=[ip]"))
            assertFalse(lines.any { it.contains("topsecret") })
        } finally {
            log.close()
            dir.deleteRecursively()
        }
    }
}
