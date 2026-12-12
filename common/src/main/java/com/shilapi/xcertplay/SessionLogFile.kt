package com.shilapi.xcertplay

import com.shilapi.xcertplay.compat.CharsetsCompat
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream

/** Bounded, private diagnostics. Each write is redacted before touching storage. */
internal class SessionLogFile(val file: File) : Closeable {
    private val lock = Any()
    private var closed = false
    private var output: BufferedOutputStream? = null
    private var currentBytes = 0L

    fun reset(header: String) = synchronized(lock) {
        if (closed) return@synchronized
        val safe = DiagnosticRedactor.redact(header)
        runCatching {
            closeStreamLocked()
            file.parentFile?.mkdirs()
            rotateLocked()
            openStreamLocked(append = false)
            if (safe != null) {
                writeLineLocked(safe)
            }
            output?.flush()
        }
        Unit
    }

    fun append(line: String) {
        val safe = DiagnosticRedactor.redact(line) ?: return
        appendPreRedacted(safe, flushNow = true)
    }

    /** Appends a line that has already passed [DiagnosticRedactor.redact]. */
    fun appendPreRedacted(safeLine: String, flushNow: Boolean = false) = synchronized(lock) {
        if (closed) return@synchronized
        runCatching {
            if (output == null) {
                file.parentFile?.mkdirs()
                openStreamLocked(append = true)
            }
            if (currentBytes > MAX_BYTES) {
                closeStreamLocked()
                rotateLocked()
                openStreamLocked(append = false)
            }
            writeLineLocked(safeLine)
            if (flushNow) output?.flush()
        }
        Unit
    }

    fun flush() = synchronized(lock) {
        if (closed) return@synchronized
        runCatching { output?.flush() }
        Unit
    }

    private fun openStreamLocked(append: Boolean) {
        currentBytes = if (append && file.exists()) file.length() else 0L
        output = BufferedOutputStream(FileOutputStream(file, append), BUFFER_BYTES)
    }

    private fun writeLineLocked(safeLine: String) {
        val stream = output ?: return
        val bytes = safeLine.toByteArray(CharsetsCompat.UTF_8)
        stream.write(bytes)
        stream.write('\n'.code)
        currentBytes += bytes.size + 1L
    }

    private fun closeStreamLocked() {
        val stream = output ?: return
        output = null
        runCatching { stream.flush() }
        runCatching { stream.close() }
    }

    private fun rotateLocked() {
        if (!file.exists() || file.length() == 0L) return
        val parent = file.parentFile ?: return
        for (index in ARCHIVE_NAMES.lastIndex downTo 1) {
            val source = File(parent, ARCHIVE_NAMES[index - 1])
            val destination = File(parent, ARCHIVE_NAMES[index])
            if (source.exists()) moveReplacing(source, destination)
        }
        moveReplacing(file, File(parent, ARCHIVE_NAMES.first()))
        currentBytes = 0L
    }

    private fun moveReplacing(source: File, destination: File) {
        if (destination.exists()) destination.delete()
        if (!source.renameTo(destination)) {
            source.copyTo(destination, overwrite = true)
            source.delete()
        }
    }

    override fun close() = synchronized(lock) {
        closed = true
        closeStreamLocked()
    }

    companion object {
        const val MAX_BYTES = 512 * 1024L
        private const val BUFFER_BYTES = 8 * 1024
        private val ARCHIVE_NAMES = listOf("previous.log") + (2..7).map { "previous-$it.log" }
        val REPORT_NAMES = ARCHIVE_NAMES.reversed() + "diplay.log"
    }
}
