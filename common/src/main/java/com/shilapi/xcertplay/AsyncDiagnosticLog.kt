package com.shilapi.xcertplay

import java.text.SimpleDateFormat
import java.util.Date
import java.util.IdentityHashMap
import java.util.Locale

/** Queued entries retain only their exact file target and a redacted, bounded metadata string. */
internal object AsyncDiagnosticLog {
    private data class Entry(val target: SessionLogFile, val line: String)

    private val timeFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    }
    private val dirtyLock = Any()
    private val dirtyTargets = IdentityHashMap<SessionLogFile, Boolean>()

    private val writer = BoundedDiagnosticWriter<Entry>(
        maxPending = 128,
        onIdle = ::flushDirtyTargets,
    ) { entry ->
        entry.target.appendPreRedacted(entry.line, flushNow = false)
        synchronized(dirtyLock) { dirtyTargets[entry.target] = true }
    }

    fun append(target: SessionLogFile?, message: String, nowMillis: Long = System.currentTimeMillis()) {
        if (target == null) return
        val safe = DiagnosticRedactor.redact(message) ?: return
        appendPreRedacted(target, safe, nowMillis)
    }

    /** Enqueues a line that was already validated and redacted by [DiagnosticRedactor.redact]. */
    fun appendPreRedacted(target: SessionLogFile?, safeMessage: String, nowMillis: Long = System.currentTimeMillis()) {
        if (target == null) return
        val timestamp = formatTime(nowMillis)
        runCatching { writer.enqueue(Entry(target, "$timestamp  $safeMessage")) }
    }

    internal fun formatTime(nowMillis: Long): String =
        timeFormat.get()!!.format(Date(nowMillis))

    private fun flushDirtyTargets() {
        val targets = synchronized(dirtyLock) {
            if (dirtyTargets.isEmpty()) return
            val snapshot = dirtyTargets.keys.toList()
            dirtyTargets.clear()
            snapshot
        }
        for (target in targets) target.flush()
    }

    internal fun awaitIdle(timeoutMillis: Long): Boolean = writer.awaitIdle(timeoutMillis)
    internal val droppedCount: Long get() = writer.droppedCount
}
