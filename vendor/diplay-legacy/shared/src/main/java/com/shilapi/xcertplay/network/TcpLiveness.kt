package com.shilapi.xcertplay.network

import android.os.Build
import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import androidx.annotation.RequiresApi
import com.shilapi.xcertplay.compat.LegacyNative
import java.io.FileDescriptor
import java.net.Socket

/**
 * Detect a vanished peer on all API levels (including Android 4.4 / API 19), without treating a
 * legitimately idle CarPlay screen as a failure.
 *
 * Without tuning, Linux's default TCP keepalive is 2 hours — a half-open wireless drop during
 * driving leaves the AirPlay control/screen sockets blocked indefinitely until the app is killed.
 */
internal object TcpLiveness {
    private const val KEEP_IDLE_SEC = 10
    private const val KEEP_INTVL_SEC = 3
    private const val KEEP_CNT = 3
    private const val USER_TIMEOUT_MS = 20_000

    fun configure(socket: Socket, diagnostic: (String) -> Unit) {
        socket.keepAlive = true
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ParcelFileDescriptor.fromSocket(socket).use { duplicate ->
                    ModernTcpLiveness.tune(duplicate.fileDescriptor, KEEP_IDLE_SEC, KEEP_INTVL_SEC, KEEP_CNT, USER_TIMEOUT_MS)
                }
                diagnostic("TCP peer health enabled idle=${KEEP_IDLE_SEC}s interval=${KEEP_INTVL_SEC}s count=$KEEP_CNT deadline=${USER_TIMEOUT_MS}ms")
            } else if (Build.VERSION.SDK_INT >= 26) {
                val fd = extractFileDescriptor(socket) ?: return
                ModernTcpLiveness.tune(fd, KEEP_IDLE_SEC, KEEP_INTVL_SEC, KEEP_CNT, USER_TIMEOUT_MS)
                diagnostic("TCP peer health enabled idle=${KEEP_IDLE_SEC}s interval=${KEEP_INTVL_SEC}s count=$KEEP_CNT deadline=${USER_TIMEOUT_MS}ms")
            } else {
                // API 18-25 (Android 4.3-7.x): Os.setsockoptInt is absent, so tune the raw socket fd
                // via POSIX setsockopt in JNI without taking ownership or closing the descriptor.
                if (!LegacyNative.isAvailable()) {
                    diagnostic("TCP peer health tuning unavailable: native library absent on API ${Build.VERSION.SDK_INT}")
                    return
                }
                val fd = extractFileDescriptor(socket)?.let(::extractRawFd)
                if (fd == null || fd < 0) {
                    diagnostic("TCP peer health tuning unavailable: raw fd unreadable on API ${Build.VERSION.SDK_INT}")
                    return
                }
                val rc = LegacyNative.tuneTcpLiveness(fd, KEEP_IDLE_SEC, KEEP_INTVL_SEC, KEEP_CNT, USER_TIMEOUT_MS)
                if (rc == 0) {
                    diagnostic("TCP peer health enabled via JNI idle=${KEEP_IDLE_SEC}s interval=${KEEP_INTVL_SEC}s count=$KEEP_CNT deadline=${USER_TIMEOUT_MS}ms")
                } else {
                    diagnostic("TCP peer health JNI tuning failed rc=$rc")
                }
            }
        } catch (failure: Exception) {
            diagnostic("TCP peer health tuning unavailable: ${failure.javaClass.simpleName}")
        }
    }

    private fun extractFileDescriptor(socket: Socket): FileDescriptor? = runCatching {
        socket.javaClass.getMethod("getFileDescriptor\$").invoke(socket) as? FileDescriptor
    }.getOrNull()

    private fun extractRawFd(fd: FileDescriptor): Int? = runCatching {
        val field = FileDescriptor::class.java.getDeclaredField("descriptor")
        field.isAccessible = true
        field.getInt(fd)
    }.getOrNull()
}

/** Isolated API 26+ class so Dalvik (API 18/19) never verifies android.system.Os. */
@RequiresApi(26)
internal object ModernTcpLiveness {
    // Linux UAPI <linux/tcp.h>; Android's SDK omits these three OsConstants fields.
    private const val TCP_KEEPIDLE = 4
    private const val TCP_KEEPINTVL = 5
    private const val TCP_KEEPCNT = 6

    fun tune(fd: FileDescriptor, idleSec: Int, intvlSec: Int, count: Int, userTimeoutMs: Int) {
        Os.setsockoptInt(fd, OsConstants.IPPROTO_TCP, TCP_KEEPIDLE, idleSec)
        Os.setsockoptInt(fd, OsConstants.IPPROTO_TCP, TCP_KEEPINTVL, intvlSec)
        Os.setsockoptInt(fd, OsConstants.IPPROTO_TCP, TCP_KEEPCNT, count)
        Os.setsockoptInt(fd, OsConstants.IPPROTO_TCP, OsConstants.TCP_USER_TIMEOUT, userTimeoutMs)
    }
}
