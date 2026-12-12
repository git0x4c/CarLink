package com.shilapi.xcertplay.network

import org.junit.Assert.assertEquals
import org.junit.Test

class BonjourProbeBackoffTest {
    @Test
    fun probeRetryUsesShortProgressiveBackoffAndCapsAt1500Ms() {
        assertEquals(250L, CarPlayBonjourProtocol.probeRetryDelayMillis(0))
        assertEquals(500L, CarPlayBonjourProtocol.probeRetryDelayMillis(1))
        assertEquals(750L, CarPlayBonjourProtocol.probeRetryDelayMillis(2))
        assertEquals(1_000L, CarPlayBonjourProtocol.probeRetryDelayMillis(3))
        assertEquals(1_500L, CarPlayBonjourProtocol.probeRetryDelayMillis(4))
        assertEquals(1_500L, CarPlayBonjourProtocol.probeRetryDelayMillis(99))
    }
}
