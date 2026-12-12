package com.shilapi.xcertplay

import android.content.Context
import java.util.Calendar

/**
 * Controls how CarPlay day/night appearance is selected.
 *
 * Most Android 4.4 head units never update `Configuration.UI_MODE_NIGHT_MASK`, so [AUTO_TIME]
 * provides automatic evening dark mode (18:30-06:30) without requiring vendor CAN hooks.
 */
enum class NightModePolicy(val storageKey: String, val labelZh: String) {
    AUTO_TIME("auto_time", "按时间自动（18:30–06:30）"),
    FOLLOW_SYSTEM("follow_system", "跟随车机系统"),
    ALWAYS_DARK("always_dark", "始终深色"),
    ALWAYS_LIGHT("always_light", "始终浅色"),
    ;

    companion object {
        const val NIGHT_START_MINUTE = 18 * 60 + 30 // 18:30
        const val NIGHT_END_MINUTE = 6 * 60 + 30    // 06:30

        fun fromStorageKey(key: String?): NightModePolicy =
            values().firstOrNull { it.storageKey == key } ?: AUTO_TIME

        fun isScheduledNight(hourOfDay: Int, minuteOfHour: Int): Boolean {
            val minuteOfDay = hourOfDay * 60 + minuteOfHour
            return minuteOfDay >= NIGHT_START_MINUTE || minuteOfDay < NIGHT_END_MINUTE
        }

        fun resolve(
            policy: NightModePolicy,
            systemUiMode: Int,
            hourOfDay: Int,
            minuteOfHour: Int,
        ): Boolean? = when (policy) {
            ALWAYS_DARK -> true
            ALWAYS_LIGHT -> false
            FOLLOW_SYSTEM -> nightModeOrNull(systemUiMode)
            AUTO_TIME -> isScheduledNight(hourOfDay, minuteOfHour)
        }

        fun resolveNow(context: Context, systemUiMode: Int): Boolean? {
            val policy = AirPlayPersistence.loadNightModePolicy(context)
            return when (policy) {
                ALWAYS_DARK -> true
                ALWAYS_LIGHT -> false
                FOLLOW_SYSTEM -> nightModeOrNull(systemUiMode)
                AUTO_TIME -> {
                    val cal = Calendar.getInstance()
                    isScheduledNight(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
                }
            }
        }
    }
}
