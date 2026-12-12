package com.shilapi.xcertplay.orchestration

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WirelessConnectProfilerTest {
    @Test
    fun recordsFirstOccurrencePerStageAndResetsCleanly() {
        var clockNs = 1_000_000_000L
        val profiler = WirelessConnectProfiler { clockNs }
        profiler.reset()

        clockNs += 120_000_000L
        assertEquals("WIRELESS_TIMING hotspot-ready start+120ms", profiler.mark("hotspot-ready"))
        clockNs += 50_000_000L
        assertNull(profiler.mark("hotspot-ready"))
        assertEquals("WIRELESS_TIMING bt-connected start+170ms", profiler.mark("bt-connected"))

        profiler.reset()
        clockNs += 35_000_000L
        assertEquals("WIRELESS_TIMING hotspot-ready start+35ms", profiler.mark("hotspot-ready"))
    }
}
