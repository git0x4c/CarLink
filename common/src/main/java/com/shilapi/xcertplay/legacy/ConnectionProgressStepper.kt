package com.shilapi.xcertplay.legacy

import com.shilapi.xcertplay.orchestration.CarPlayStatus

/**
 * Maps raw [CarPlayStatus] callbacks to a 4-stage driver-friendly progress indicator:
 * 0 = Hotspot/USB ready -> 1 = Bluetooth handshake -> 2 = CarPlay auth -> 3 = Starting video.
 */
internal object ConnectionProgressStepper {
    data class StepState(
        val activeIndex: Int,
        val failed: Boolean,
        val completedAll: Boolean,
    )

    val LABELS_ZH = arrayOf("热点就绪", "蓝牙握手", "CarPlay 认证", "启动画面")
    val LABELS_EN = arrayOf("Hotspot", "Bluetooth", "CarPlay Auth", "Video")

    fun resolve(
        status: CarPlayStatus?,
        sessionActive: Boolean,
        mainVideoActive: Boolean,
        previousIndex: Int = 0,
    ): StepState {
        if (mainVideoActive) {
            return StepState(activeIndex = 3, failed = false, completedAll = true)
        }
        if (sessionActive) {
            return StepState(activeIndex = 3, failed = false, completedAll = false)
        }
        val clampedPrev = previousIndex.coerceIn(0, 3)
        if (status == null) {
            return StepState(activeIndex = clampedPrev, failed = false, completedAll = false)
        }
        if (status is CarPlayStatus.Failed) {
            return StepState(activeIndex = clampedPrev, failed = true, completedAll = false)
        }
        val idx = when (status) {
            CarPlayStatus.DiscoveringMfi,
            CarPlayStatus.WaitingForMfi,
            CarPlayStatus.RequestingMfiPermission,
            CarPlayStatus.MfiReady,
            CarPlayStatus.StartingHotspot,
            CarPlayStatus.DiscoveringIphone,
            CarPlayStatus.WaitingForIphone,
            CarPlayStatus.RequestingIphonePermission,
            CarPlayStatus.WaitingForReenumeration,
            CarPlayStatus.SelectingConfiguration,
            CarPlayStatus.OpeningDataPaths,
            -> 0

            is CarPlayStatus.HotspotReady,
            CarPlayStatus.WaitingForPairedIphone,
            CarPlayStatus.ConnectingBluetooth,
            CarPlayStatus.BluetoothReady,
            CarPlayStatus.Pairing,
            -> 1

            CarPlayStatus.WirelessIdentified,
            CarPlayStatus.WirelessAuthenticated,
            CarPlayStatus.WaitingForWifiJoin,
            CarPlayStatus.ConnectingControl,
            CarPlayStatus.AttachingNetwork,
            -> 2

            CarPlayStatus.RunningWireless,
            CarPlayStatus.WirelessActive,
            CarPlayStatus.RunningControl,
            -> 3

            CarPlayStatus.ControlEnded -> clampedPrev
            is CarPlayStatus.Failed -> clampedPrev
        }
        return StepState(activeIndex = idx, failed = false, completedAll = false)
    }
}
