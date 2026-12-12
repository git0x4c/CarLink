package com.shilapi.xcertplay.media

import android.util.Log
import java.util.Locale

/** Five-second video counters that separate network/iPhone gaps from decoder throughput. */
internal class VideoStats(
    private val label: String = "",
    private val nanoTime: () -> Long = System::nanoTime,
) {
    private var windowStartNs = nanoTime()
    private var lastArrivalNs = 0L
    private var received = 0
    private var rendered = 0
    private var recoveries = 0
    private var bytes = 0L
    private var maxArrivalGapNs = 0L
    private var touchSamples = 0
    private var touchLatencySumNs = 0L
    private var maxTouchLatencyNs = 0L

    // Zero-allocation per-stage decode counters (emitted as PERF video.decode every 5 s).
    private var stageSamples = 0
    private var queueWaitSumNs = 0L
    private var queueWaitMaxNs = 0L
    private var codecInSumNs = 0L
    private var codecInMaxNs = 0L
    private var codecDrainSumNs = 0L
    private var codecDrainMaxNs = 0L

    @Synchronized fun onReceived(size: Int) {
        val now = nanoTime()
        val gap = now - lastArrivalNs
        if (lastArrivalNs != 0L && gap < IDLE_GAP_NS) maxArrivalGapNs = maxOf(maxArrivalGapNs, gap)
        lastArrivalNs = now
        // Touches only change the main screen; a second stream must not consume their samples.
        val touchLatency = if (label.isEmpty()) TouchLatencyProbe.onFrame(now) else -1L
        if (touchLatency >= 0) {
            touchSamples++
            touchLatencySumNs += touchLatency
            maxTouchLatencyNs = maxOf(maxTouchLatencyNs, touchLatency)
        }
        received++
        bytes += size
    }

    @Synchronized fun onDecodedInput(queueWaitNs: Long, codecInNs: Long, codecDrainNs: Long) {
        stageSamples++
        val q = queueWaitNs.coerceAtLeast(0L)
        val cIn = codecInNs.coerceAtLeast(0L)
        val cDrain = codecDrainNs.coerceAtLeast(0L)
        queueWaitSumNs += q
        if (q > queueWaitMaxNs) queueWaitMaxNs = q
        codecInSumNs += cIn
        if (cIn > codecInMaxNs) codecInMaxNs = cIn
        codecDrainSumNs += cDrain
        if (cDrain > codecDrainMaxNs) codecDrainMaxNs = cDrain
    }

    @Synchronized fun onRendered() { rendered++ }

    @Synchronized fun onRecovery() { recoveries++ }

    @Synchronized fun logIfDue(): String? {
        val now = nanoTime()
        val elapsedNs = now - windowStartNs
        if (elapsedNs < WINDOW_NS) return null
        val seconds = elapsedNs / 1e9
        if (received == 0 && touchSamples == 0) { windowStartNs = now; return null }
        val touchAvgMs = if (touchSamples == 0) -1 else touchLatencySumNs / touchSamples / 1_000_000
        val stageSuffix = if (stageSamples > 0) {
            val n = stageSamples.toLong()
            " | PERF video.decode n=$stageSamples " +
                "queueAvgUs=${queueWaitSumNs / n / 1000} queueMaxUs=${queueWaitMaxNs / 1000} " +
                "codecInAvgUs=${codecInSumNs / n / 1000} codecInMaxUs=${codecInMaxNs / 1000} " +
                "codecDrainAvgUs=${codecDrainSumNs / n / 1000} codecDrainMaxUs=${codecDrainMaxNs / 1000}"
        } else {
            ""
        }
        val line = String.format(
            Locale.US,
            "video stats%s rx=%.1ffps shown=%.1ffps maxGap=%dms kbps=%d recoveries=%d " +
                "touch2frame avg=%dms max=%dms n=%d touchSendMax=%dms%s",
            label,
            received / seconds,
            rendered / seconds,
            maxArrivalGapNs / 1_000_000,
            (bytes * 8 / 1000 / seconds).toLong(),
            recoveries,
            touchAvgMs,
            maxTouchLatencyNs / 1_000_000,
            touchSamples,
            TouchLatencyProbe.maxSendNs / 1_000_000,
            stageSuffix,
        )
        TouchLatencyProbe.maxSendNs = 0
        runCatching { Log.i(TAG, line) }
        windowStartNs = now
        received = 0; rendered = 0; recoveries = 0; bytes = 0; maxArrivalGapNs = 0
        touchSamples = 0; touchLatencySumNs = 0; maxTouchLatencyNs = 0
        stageSamples = 0
        queueWaitSumNs = 0; queueWaitMaxNs = 0
        codecInSumNs = 0; codecInMaxNs = 0
        codecDrainSumNs = 0; codecDrainMaxNs = 0
        return line
    }

    private companion object {
        const val TAG = "DiPlay-VideoStats"
        const val WINDOW_NS = 5_000_000_000L
        const val IDLE_GAP_NS = 2_000_000_000L // longer gaps are a static screen, not lag
    }
}
