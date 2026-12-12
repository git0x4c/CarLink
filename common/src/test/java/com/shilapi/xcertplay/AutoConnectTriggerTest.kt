package com.shilapi.xcertplay

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class AutoConnectTriggerTest {
    private val context get() = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        AutoConnectTriggerState.resetForTest()
        CarPlayBackgroundSession.clear()
        DiPlayPreferences.saveAutoConnect(context, true)
        DiPlayPreferences.saveManualDisconnectPausedUntil(context, 0L)
        AirPlayPersistence.saveSilentBackgroundConnect(context, false)
    }

    @After
    fun tearDown() {
        AutoConnectTriggerState.resetForTest()
        CarPlayBackgroundSession.clear()
    }

    @Test
    fun skipsWhenAutoConnectDisabled() {
        DiPlayPreferences.saveAutoConnect(context, false)
        var launched = false
        val ok = AutoConnectTriggerReceiver.handleWakeTrigger(
            context = context,
            source = "bt-acl-connected",
            nowWallMs = 100_000L,
            launchAction = { _, _ -> launched = true },
        )
        assertFalse(ok)
        assertFalse(launched)
    }

    @Test
    fun respectsManualDisconnectPauseUntilDeadline() {
        DiPlayPreferences.saveManualDisconnectPausedUntil(context, 200_000L)
        var launched = false
        assertFalse(
            AutoConnectTriggerReceiver.handleWakeTrigger(
                context = context,
                source = "bt-acl-connected",
                nowWallMs = 150_000L,
                launchAction = { _, _ -> launched = true },
            ),
        )
        assertFalse(launched)

        assertTrue(
            AutoConnectTriggerReceiver.handleWakeTrigger(
                context = context,
                source = "bt-acl-connected",
                nowWallMs = 200_000L,
                launchAction = { _, _ -> launched = true },
            ),
        )
        assertTrue(launched)
    }

    @Test
    fun debouncesRapidRepeatTriggersAndPropagatesSilentFlag() {
        AirPlayPersistence.saveSilentBackgroundConnect(context, true)
        val silentFlags = mutableListOf<Boolean>()
        assertTrue(
            AutoConnectTriggerReceiver.handleWakeTrigger(
                context = context,
                source = "bt-acl-connected",
                nowWallMs = 50_000L,
                launchAction = { _, silent -> silentFlags += silent },
            ),
        )
        assertFalse(
            AutoConnectTriggerReceiver.handleWakeTrigger(
                context = context,
                source = "screen-on",
                nowWallMs = 55_000L,
                launchAction = { _, silent -> silentFlags += silent },
            ),
        )
        assertTrue(
            AutoConnectTriggerReceiver.handleWakeTrigger(
                context = context,
                source = "screen-on",
                nowWallMs = 60_000L,
                launchAction = { _, silent -> silentFlags += silent },
            ),
        )
        assertEquals(listOf(true, true), silentFlags)
    }
}
