package com.shilapi.xcertplay.media

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoStatsStageTest {
    @Test
    fun emitsDecodeStageAveragesAndMaxesEveryFiveSeconds() {
        var nowNs = 1_000_000_000L
        val stats = VideoStats(nanoTime = { nowNs })
        stats.onReceived(24_000)
        stats.onDecodedInput(queueWaitNs = 1_200_000L, codecInNs = 800_000L, codecDrainNs = 400_000L)
        stats.onRendered()
        nowNs += 2_000_000_000L
        assertNull(stats.logIfDue())

        stats.onReceived(36_000)
        stats.onDecodedInput(queueWaitNs = 2_800_000L, codecInNs = 1_200_000L, codecDrainNs = 600_000L)
        stats.onRendered()
        nowNs += 3_100_000_000L

        val line = stats.logIfDue()
        assertNotNull(line)
        assertTrue("expected video.decode perf tag in: $line", line!!.contains("PERF video.decode n=2"))
        assertTrue("expected queueAvgUs=2000 in: $line", line.contains("queueAvgUs=2000"))
        assertTrue("expected queueMaxUs=2800 in: $line", line.contains("queueMaxUs=2800"))
        assertTrue("expected codecInAvgUs=1000 in: $line", line.contains("codecInAvgUs=1000"))
        assertTrue("expected codecDrainMaxUs=600 in: $line", line.contains("codecDrainMaxUs=600"))
    }
}
