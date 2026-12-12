package com.shilapi.xcertplay.orchestration

/**
 * Records first-occurrence milestone timings for one wireless bring-up attempt using the
 * `WIRELESS_TIMING <stage> start+<ms>ms` format understood by `scripts/perf/analyze.py`.
 */
internal class WirelessConnectProfiler(
    private val nanoTime: () -> Long = System::nanoTime,
) {
    private var startNs = 0L
    private val recorded = HashSet<String>(16)

    @Synchronized
    fun reset(nowNs: Long = nanoTime()) {
        startNs = nowNs
        recorded.clear()
    }

    @Synchronized
    fun mark(stage: String, nowNs: Long = nanoTime()): String? {
        if (startNs == 0L) startNs = nowNs
        if (!recorded.add(stage)) return null
        val elapsedMs = ((nowNs - startNs) / 1_000_000L).coerceAtLeast(0L)
        return "WIRELESS_TIMING $stage start+${elapsedMs}ms"
    }
}
