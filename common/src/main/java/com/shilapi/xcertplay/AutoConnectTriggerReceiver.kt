package com.shilapi.xcertplay

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.shilapi.xcertplay.legacy.LegacyHomeActivity
import java.util.concurrent.atomic.AtomicInteger

/** Process-local wake signals shared between receivers, service, and LegacyHomeActivity. */
internal object AutoConnectTriggerState {
    val btWakeGeneration = AtomicInteger(0)
    @Volatile var lastKnownPhoneBtConnected: Boolean? = null
    @Volatile private var lastTriggerWallMs = 0L

    @Synchronized
    fun shouldDebounce(nowWallMs: Long, windowMs: Long = 8_000L): Boolean {
        val elapsed = nowWallMs - lastTriggerWallMs
        if (lastTriggerWallMs > 0L && elapsed in 0 until windowMs) return true
        lastTriggerWallMs = nowWallMs
        return false
    }

    internal fun resetForTest() {
        lastTriggerWallMs = 0L
        lastKnownPhoneBtConnected = null
    }
}

/**
 * Wakes wireless CarPlay automatically when the driver's iPhone connects over Bluetooth
 * (e.g. returning to the car after STR sleep or turning on iPhone Bluetooth after startup).
 */
class AutoConnectTriggerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != BluetoothDevice.ACTION_ACL_CONNECTED &&
            action != BluetoothDevice.ACTION_ACL_DISCONNECTED &&
            action != Intent.ACTION_SCREEN_ON
        ) {
            return
        }
        val app = context.applicationContext ?: context
        if (action == Intent.ACTION_SCREEN_ON) {
            handleWakeTrigger(app, source = "screen-on")
            return
        }

        @Suppress("DEPRECATION")
        val device = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE) ?: return
        val address = runCatching { device.address }.getOrNull() ?: return
        val name = runCatching { device.name }.getOrNull()
        val selectedAddress = DiPlayPreferences.phoneAddress(app)

        val matched = when {
            selectedAddress != null -> selectedAddress.equals(address, ignoreCase = true)
            name?.contains("iPhone", ignoreCase = true) == true -> {
                if (action == BluetoothDevice.ACTION_ACL_CONNECTED) {
                    DiPlayPreferences.savePhone(app, address, name)
                    AutoConnectDiagnostics.record(app, "auto-selected-on-acl")
                }
                true
            }
            else -> false
        }
        if (!matched) return

        if (action == BluetoothDevice.ACTION_ACL_DISCONNECTED) {
            AutoConnectTriggerState.lastKnownPhoneBtConnected = false
            AutoConnectDiagnostics.record(app, "bt-acl-disconnected")
            return
        }

        AutoConnectTriggerState.lastKnownPhoneBtConnected = true
        AutoConnectTriggerState.btWakeGeneration.incrementAndGet()
        handleWakeTrigger(app, source = "bt-acl-connected")
    }

    companion object {
        internal fun handleWakeTrigger(
            context: Context,
            source: String,
            nowWallMs: Long = System.currentTimeMillis(),
            launchAction: (Context, Boolean) -> Unit = ::dispatchAutoConnect,
        ): Boolean {
            if (!DiPlayPreferences.autoConnect(context)) return false
            if (CarPlayBackgroundSession.hasSession()) return false
            if (nowWallMs < DiPlayPreferences.manualDisconnectPausedUntil(context)) {
                AutoConnectDiagnostics.record(context, "trigger-paused", source)
                return false
            }
            if (AutoConnectTriggerState.shouldDebounce(nowWallMs)) return false
            AutoConnectDiagnostics.record(context, "trigger-wake", source)
            val silent = AirPlayPersistence.loadSilentBackgroundConnect(context)
            launchAction(context, silent)
            return true
        }

        private fun dispatchAutoConnect(context: Context, silent: Boolean) {
            if (silent) {
                DiPlaySessionService.startSilentConnect(context)
            } else {
                val launch = Intent(context, LegacyHomeActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP,
                    )
                }
                runCatching { context.startActivity(launch) }
            }
        }
    }
}
