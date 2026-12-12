package com.shilapi.xcertplay

import android.os.Debug
import android.os.Process
import java.io.Closeable
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Low-overhead Dalvik / process resource sampler for field logs (zero permissions, API 18 safe).
 *
 * Emits one `PERF sys ...` line every [intervalMillis] while a CarPlay session is active so real
 * head-unit logs can quantify CPU%, heap footprint, and GC counts before/after optimization.
 */
internal class LegacySystemMetrics(
    private val target: SessionLogFile?,
    private val intervalMillis: Long = DEFAULT_INTERVAL_MILLIS,
    private val readProcStat: () -> String? = ::readSelfProcStat,
    private val readGcCount: () -> Int = ::readGlobalGcCount,
    private val readHeapMb: () -> Pair<Long, Long> = ::readRuntimeHeapMb,
    private val coresProvider: () -> Int = { Runtime.getRuntime().availableProcessors().coerceAtLeast(1) },
    private val nanoTime: () -> Long = System::nanoTime,
) : Closeable {
    private val running = AtomicBoolean(false)
    @Volatile private var worker: Thread? = null
    private var lastTicks = -1L
    private var lastSampleNs = 0L
    private var lastGcCount = -1

    fun start() {
        if (target == null || !running.compareAndSet(false, true)) return
        // Capture baseline so the first periodic sample already reports meaningful deltas.
        lastTicks = readProcStat()?.let(::parseProcStatTicks) ?: -1L
        lastSampleNs = nanoTime()
        lastGcCount = readGcCount()
        worker = Thread(::loop, "carplay-sys-metrics").apply {
            isDaemon = true
            start()
        }
    }

    private fun loop() {
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }
        while (running.get()) {
            try {
                Thread.sleep(intervalMillis)
            } catch (_: InterruptedException) {
                return
            }
            if (!running.get()) return
            sampleLine()?.let { AsyncDiagnosticLog.appendPreRedacted(target, it) }
        }
    }

    @Synchronized
    internal fun sampleLine(): String? {
        val nowNs = nanoTime()
        val (usedMb, maxMb) = readHeapMb()
        val cores = coresProvider().coerceAtLeast(1)

        val currentGc = readGcCount()
        val gcDelta = if (currentGc >= 0 && lastGcCount >= 0) {
            (currentGc - lastGcCount).coerceAtLeast(0)
        } else {
            -1
        }
        if (currentGc >= 0) lastGcCount = currentGc

        val currentTicks = readProcStat()?.let(::parseProcStatTicks) ?: -1L
        val cpuPct = if (currentTicks >= 0L && lastTicks >= 0L && lastSampleNs > 0L) {
            val elapsedMs = (nowNs - lastSampleNs) / 1_000_000L
            computeCpuPercent(currentTicks - lastTicks, elapsedMs, cores)
        } else {
            -1.0
        }
        if (currentTicks >= 0L) lastTicks = currentTicks
        lastSampleNs = nowNs

        val cpuText = if (cpuPct >= 0.0) String.format(java.util.Locale.US, "%.1f", cpuPct) else "n/a"
        return "PERF sys heapUsedMb=$usedMb heapMaxMb=$maxMb gcDelta=$gcDelta appCpuPct=$cpuText cores=$cores"
    }

    override fun close() {
        if (!running.compareAndSet(true, false)) return
        worker?.interrupt()
        worker = null
    }

    companion object {
        const val DEFAULT_INTERVAL_MILLIS = 10_000L
        // Standard Linux USER_HZ on Android ARM kernels (sysconf(_SC_CLK_TCK) == 100).
        const val TICKS_PER_SECOND = 100L

        /**
         * Parses `utime + stime` (fields 14 and 15) from `/proc/self/stat`.
         * Locates the last `)` first so process names containing spaces or parentheses stay safe.
         */
        internal fun parseProcStatTicks(line: String): Long? {
            val closeParen = line.lastIndexOf(')')
            if (closeParen < 0 || closeParen + 2 >= line.length) return null
            // After ") ", field 3 (state) is index 0, so utime (field 14) is index 11 and stime (15) is 12.
            val fields = line.substring(closeParen + 2).trim().split(' ')
            if (fields.size <= 12) return null
            val utime = fields[11].toLongOrNull() ?: return null
            val stime = fields[12].toLongOrNull() ?: return null
            return utime + stime
        }

        internal fun computeCpuPercent(deltaTicks: Long, elapsedMs: Long, cores: Int): Double {
            if (deltaTicks < 0L || elapsedMs <= 0L || cores <= 0) return -1.0
            val cpuMs = deltaTicks.toDouble() * 1000.0 / TICKS_PER_SECOND
            return (cpuMs / (elapsedMs.toDouble() * cores.toDouble()) * 100.0).coerceIn(0.0, 100.0)
        }

        private fun readSelfProcStat(): String? = runCatching {
            File("/proc/self/stat").readText()
        }.getOrNull()

        @Suppress("DEPRECATION")
        private fun readGlobalGcCount(): Int = runCatching {
            Debug.getGlobalGcInvocationCount()
        }.getOrDefault(-1)

        private fun readRuntimeHeapMb(): Pair<Long, Long> {
            val rt = Runtime.getRuntime()
            val usedBytes = (rt.totalMemory() - rt.freeMemory()).coerceAtLeast(0L)
            val maxBytes = rt.maxMemory().coerceAtLeast(0L)
            return (usedBytes / (1024L * 1024L)) to (maxBytes / (1024L * 1024L))
        }
    }
}
