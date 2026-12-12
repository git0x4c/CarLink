package com.shilapi.xcertplay.legacy

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoConnectPauseTest {
    @Test fun manualDisconnectPausesAllAttempts() {
        assertFalse(AutoConnectPause.mayRetry(1_000L, 600_000L, 0L, 0, 5))
        assertTrue(AutoConnectPause.mayRetry(600_000L, 600_000L, 0L, 0, 5))
    }

    @Test fun attemptsAreSpacedByTheRetryInterval() {
        assertFalse(AutoConnectPause.mayRetry(10_000L, 0L, 5_000L, 1, 5))
        assertTrue(AutoConnectPause.mayRetry(35_000L, 0L, 5_000L, 1, 5))
    }

    @Test fun theAttemptBudgetIsBounded() {
        assertFalse(AutoConnectPause.mayRetry(999_999L, 0L, 0L, 5, 5))
    }

    @Test fun aClockThatMovedBackwardsDoesNotBlockForever() {
        assertTrue(AutoConnectPause.mayRetry(5_000L, 0L, 60_000L, 1, 5))
    }

    @Test fun twoTierUsesFastBackoffThenWatchTierGatedByBluetooth() {
        // Attempt 0 -> immediate
        assertTrue(AutoConnectPause.mayRetryTwoTier(1_000L, 0L, 0L, 0, phoneBluetoothOnline = false))
        // Attempt 1 -> needs 5s
        assertFalse(AutoConnectPause.mayRetryTwoTier(4_000L, 0L, 1_000L, 1, phoneBluetoothOnline = true))
        assertTrue(AutoConnectPause.mayRetryTwoTier(6_000L, 0L, 1_000L, 1, phoneBluetoothOnline = true))
        // Attempt 2 -> needs 10s
        assertFalse(AutoConnectPause.mayRetryTwoTier(15_000L, 0L, 6_000L, 2, phoneBluetoothOnline = true))
        assertTrue(AutoConnectPause.mayRetryTwoTier(16_000L, 0L, 6_000L, 2, phoneBluetoothOnline = true))
        // Attempt 3+ (watch tier) -> blocked if phone BT explicitly offline
        assertFalse(AutoConnectPause.mayRetryTwoTier(200_000L, 0L, 16_000L, 3, phoneBluetoothOnline = false))
        // Watch tier allows retry every 60s when phone BT is online or unknown
        assertFalse(AutoConnectPause.mayRetryTwoTier(75_000L, 0L, 16_000L, 3, phoneBluetoothOnline = true))
        assertTrue(AutoConnectPause.mayRetryTwoTier(76_000L, 0L, 16_000L, 3, phoneBluetoothOnline = true))
        assertTrue(AutoConnectPause.mayRetryTwoTier(76_000L, 0L, 16_000L, 5, phoneBluetoothOnline = null))
        // Manual pause always blocks
        assertFalse(AutoConnectPause.mayRetryTwoTier(76_000L, 90_000L, 0L, 0, phoneBluetoothOnline = true))
    }
}
