package com.shilapi.xcertplay.compat

/**
 * Native C fast paths for API 18/19 (Dalvik):
 * - RFC 8439 ChaCha20-Poly1305 AEAD (avoids pure-Java BouncyCastle CPU/GC overhead on every video/audio packet)
 * - POSIX TCP keepalive / TCP_USER_TIMEOUT socket tuning (Os.setsockoptInt is absent before API 26)
 *
 * Gracefully reports [available] == false on desktop JVM unit tests where the Android `.so` is absent.
 */
object LegacyNative {
    @Volatile
    private var loaded: Boolean? = null

    fun isAvailable(): Boolean {
        loaded?.let { return it }
        val ok = try {
            System.loadLibrary("legacy_fast")
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        } catch (_: SecurityException) {
            false
        }
        loaded = ok
        return ok
    }

    @Volatile
    private var cachedBackendName: String? = null

    fun backendName(): String {
        if (!isAvailable()) return "BouncyCastle"
        cachedBackendName?.let { return it }
        return runCatching { cryptoBackendName() }
            .getOrDefault("jni-chacha20-c")
            .also { cachedBackendName = it }
    }

    @JvmStatic
    external fun cryptoBackendName(): String

    @JvmStatic
    external fun chacha20Poly1305Open(
        key: ByteArray,
        nonce: ByteArray,
        ciphertextAndTag: ByteArray,
        ctOffset: Int,
        ctLength: Int,
        aad: ByteArray?,
        aadOffset: Int,
        aadLength: Int,
        output: ByteArray,
        outputOffset: Int,
    ): Int

    @JvmStatic
    external fun chacha20Poly1305Seal(
        key: ByteArray,
        nonce: ByteArray,
        plaintext: ByteArray,
        ptOffset: Int,
        ptLength: Int,
        aad: ByteArray?,
        aadOffset: Int,
        aadLength: Int,
        output: ByteArray,
        outputOffset: Int,
    ): Int

    @JvmStatic
    external fun tuneTcpLiveness(
        fd: Int,
        idleSec: Int,
        intvlSec: Int,
        count: Int,
        userTimeoutMs: Int,
    ): Int
}
