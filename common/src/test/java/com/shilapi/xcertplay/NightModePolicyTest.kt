package com.shilapi.xcertplay

import android.content.res.Configuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NightModePolicyTest {
    @Test
    fun autoTimeSwitchesAt1830And0630() {
        assertFalse(NightModePolicy.isScheduledNight(18, 29))
        assertTrue(NightModePolicy.isScheduledNight(18, 30))
        assertTrue(NightModePolicy.isScheduledNight(23, 59))
        assertTrue(NightModePolicy.isScheduledNight(0, 0))
        assertTrue(NightModePolicy.isScheduledNight(6, 29))
        assertFalse(NightModePolicy.isScheduledNight(6, 30))
        assertFalse(NightModePolicy.isScheduledNight(12, 0))
    }

    @Test
    fun resolveRespectsAllPolicies() {
        val systemLight = Configuration.UI_MODE_NIGHT_NO
        val systemDark = Configuration.UI_MODE_NIGHT_YES
        val systemUndefined = Configuration.UI_MODE_NIGHT_UNDEFINED

        assertEquals(true, NightModePolicy.resolve(NightModePolicy.ALWAYS_DARK, systemLight, 12, 0))
        assertEquals(false, NightModePolicy.resolve(NightModePolicy.ALWAYS_LIGHT, systemDark, 22, 0))
        assertEquals(true, NightModePolicy.resolve(NightModePolicy.FOLLOW_SYSTEM, systemDark, 12, 0))
        assertEquals(false, NightModePolicy.resolve(NightModePolicy.FOLLOW_SYSTEM, systemLight, 22, 0))
        assertNull(NightModePolicy.resolve(NightModePolicy.FOLLOW_SYSTEM, systemUndefined, 22, 0))
        assertEquals(true, NightModePolicy.resolve(NightModePolicy.AUTO_TIME, systemLight, 19, 0))
        assertEquals(false, NightModePolicy.resolve(NightModePolicy.AUTO_TIME, systemDark, 10, 0))
    }

    @Test
    fun unknownStorageKeyDefaultsToAutoTime() {
        assertEquals(NightModePolicy.AUTO_TIME, NightModePolicy.fromStorageKey(null))
        assertEquals(NightModePolicy.AUTO_TIME, NightModePolicy.fromStorageKey("bogus"))
        for (policy in NightModePolicy.values()) {
            assertEquals(policy, NightModePolicy.fromStorageKey(policy.storageKey))
        }
    }
}
