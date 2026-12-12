package com.shilapi.xcertplay.legacy

import com.shilapi.xcertplay.orchestration.CarPlayStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionProgressStepperTest {
    @Test
    fun mapsWirelessStatusesAcrossFourSteps() {
        val s0 = ConnectionProgressStepper.resolve(CarPlayStatus.StartingHotspot, false, false, 0)
        assertEquals(0, s0.activeIndex)
        assertFalse(s0.failed)

        val s1 = ConnectionProgressStepper.resolve(CarPlayStatus.ConnectingBluetooth, false, false, s0.activeIndex)
        assertEquals(1, s1.activeIndex)

        val s2 = ConnectionProgressStepper.resolve(CarPlayStatus.WirelessAuthenticated, false, false, s1.activeIndex)
        assertEquals(2, s2.activeIndex)

        val s3 = ConnectionProgressStepper.resolve(CarPlayStatus.RunningWireless, false, false, s2.activeIndex)
        assertEquals(3, s3.activeIndex)
        assertFalse(s3.completedAll)

        val done = ConnectionProgressStepper.resolve(CarPlayStatus.WirelessActive, true, true, s3.activeIndex)
        assertEquals(3, done.activeIndex)
        assertTrue(done.completedAll)
    }

    @Test
    fun failurePreservesLastReachedStep() {
        val failed = ConnectionProgressStepper.resolve(
            status = CarPlayStatus.Failed("timeout"),
            sessionActive = false,
            mainVideoActive = false,
            previousIndex = 2,
        )
        assertEquals(2, failed.activeIndex)
        assertTrue(failed.failed)
        assertFalse(failed.completedAll)
    }
}
