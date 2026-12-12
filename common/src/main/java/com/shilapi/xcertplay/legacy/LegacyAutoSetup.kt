package com.shilapi.xcertplay.legacy

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import com.shilapi.xcertplay.AirPlayPersistence
import com.shilapi.xcertplay.AutoConnectDiagnostics
import com.shilapi.xcertplay.DiPlayPreferences
import com.shilapi.xcertplay.compat.systemService
import com.shilapi.xcertplay.network.CarHotspotReadResult
import com.shilapi.xcertplay.network.CarHotspotTools
import com.shilapi.xcertplay.orchestration.ManualHotspotBand
import com.shilapi.xcertplay.orchestration.ManualHotspotValidation
import com.shilapi.xcertplay.orchestration.WirelessHotspotMode

/**
 * Zero-configuration helpers for legacy Android 4.3/4.4 head units:
 * - Auto-selects an unambiguous paired/connected iPhone when none is chosen yet.
 * - Silently reads and saves the car hotspot configuration when missing.
 * - Self-heals saved hotspot credentials if the head unit's AP SSID/passphrase changed.
 */
internal object LegacyAutoSetup {
    fun tryAutoSelectSingleIphone(context: Context): String? {
        if (DiPlayPreferences.phoneAddress(context) != null) return null
        val adapter = runCatching {
            context.systemService(BluetoothManager::class.java, "bluetooth")?.adapter
        }.getOrNull() ?: return null
        if (!runCatching { adapter.isEnabled }.getOrDefault(false)) return null
        val bonded = runCatching { adapter.bondedDevices.orEmpty() }.getOrDefault(emptySet())
        val iphones = bonded.filter { it.name?.contains("iPhone", ignoreCase = true) == true }
        val chosen = when {
            iphones.size == 1 -> iphones.single()
            iphones.size > 1 -> iphones.filter(::isDeviceConnected).singleOrNull()
            else -> null
        } ?: return null
        val address = chosen.address ?: return null
        val name = chosen.name ?: "iPhone"
        DiPlayPreferences.savePhone(context, address, name)
        AutoConnectDiagnostics.record(context, "auto-selected-iphone")
        return name
    }

    fun tryAutoReadHotspotProfile(context: Context): Boolean {
        if (AirPlayPersistence.loadWirelessHotspotMode(context) != WirelessHotspotMode.MANUAL) return false
        val profileError = ManualHotspotValidation.error(
            AirPlayPersistence.loadManualHotspotSsid(context),
            AirPlayPersistence.loadManualHotspotPassphrase(context),
        )
        if (profileError == null) return false
        return refreshHotspotProfile(context, reason = "auto-read-hotspot")
    }

    /** Re-reads the head unit's current AP configuration and updates prefs if it changed. */
    fun trySelfHealHotspotProfile(context: Context): Boolean {
        if (AirPlayPersistence.loadWirelessHotspotMode(context) != WirelessHotspotMode.MANUAL) return false
        return refreshHotspotProfile(context, reason = "self-heal-hotspot")
    }

    private fun refreshHotspotProfile(context: Context, reason: String): Boolean {
        val result = runCatching { CarHotspotTools.read(context.applicationContext) }.getOrNull()
        val cfg = (result as? CarHotspotReadResult.Available)?.configuration ?: return false
        val oldSsid = AirPlayPersistence.loadManualHotspotSsid(context)
        val oldPass = AirPlayPersistence.loadManualHotspotPassphrase(context)
        val oldSec = AirPlayPersistence.loadManualHotspotSecurity(context)
        val changed = oldSsid != cfg.ssid || oldPass != cfg.passphrase || oldSec != cfg.security
        if (!changed && oldSsid.isNotBlank()) return false
        AirPlayPersistence.saveManualHotspotProfile(
            context = context,
            ssid = cfg.ssid,
            passphrase = cfg.passphrase,
            security = cfg.security,
            band = cfg.band ?: ManualHotspotBand.AUTO,
            channel = cfg.channel ?: 0,
        )
        AutoConnectDiagnostics.record(context, reason)
        return true
    }

    /** Best-effort check whether the selected iPhone currently holds an active BT ACL link. */
    fun isSelectedPhoneConnected(context: Context): Boolean? {
        val selected = DiPlayPreferences.phoneAddress(context) ?: return null
        val adapter = runCatching {
            context.systemService(BluetoothManager::class.java, "bluetooth")?.adapter
        }.getOrNull() ?: return null
        if (!runCatching { adapter.isEnabled }.getOrDefault(false)) return false
        val device = runCatching {
            adapter.bondedDevices.orEmpty().firstOrNull { it.address.equals(selected, ignoreCase = true) }
        }.getOrNull() ?: return false
        return isDeviceConnectedOrNull(device)
    }

    internal fun isDeviceConnected(device: BluetoothDevice): Boolean =
        isDeviceConnectedOrNull(device) == true

    private fun isDeviceConnectedOrNull(device: BluetoothDevice): Boolean? = try {
        val method = BluetoothDevice::class.java.getMethod("isConnected")
        method.invoke(device) as? Boolean
    } catch (_: Throwable) {
        null
    }
}
