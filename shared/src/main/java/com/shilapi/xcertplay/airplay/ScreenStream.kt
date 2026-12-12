package com.shilapi.xcertplay.airplay

import android.util.Log
import java.io.BufferedInputStream
import java.io.Closeable
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

enum class VideoCodec { H264, H265 }

/**
 * Receives one CarPlay screen stream on a TCP data port.
 *
 * Each message is a 128-byte AirPlayScreenHeader followed by a body: a clear VideoConfig
 * (avcC/hvcC) or a ChaCha20-Poly1305 sealed VideoFrame. The key is the DataStream output key
 * and the per-frame nonce is an 8-byte little-endian counter.
 */
class ScreenStream(private val key: ByteArray, private val onDiagnostic: (String) -> Unit = {}) : Closeable {
    interface Listener {
        fun onCodec(codec: VideoCodec) {}
        fun onConfig(codecData: ByteArray) {}
        fun onFrame(naluBytes: ByteArray) {}
        fun onClosed(cause: Throwable?) {}
    }

    private val closed = AtomicBoolean(false)
    private val frameCounter = AtomicLong(0)
    private val firstFrameLogged = AtomicBoolean(false)
    private var server: ServerSocket? = null
    private var socket: Socket? = null
    private var thread: Thread? = null
    @Volatile private var listener: Listener = object : Listener {}

    fun listen(listener: Listener): Int {
        this.listener = listener
        val bound = ServerSocket()
        bound.reuseAddress = true
        com.shilapi.xcertplay.compat.WildcardBind.bind(bound)
        server = bound
        thread = Thread({ accept(bound) }, "airplay-screen").apply { isDaemon = true; start() }
        return bound.localPort
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        safeClose(socket)
        safeClose(server)
        thread?.interrupt()
    }

    private fun accept(bound: ServerSocket) {
        try {
            val accepted = bound.accept()
            accepted.tcpNoDelay = true
            runCatching {
                if (accepted.receiveBufferSize < VIDEO_RECEIVE_BUFFER_BYTES) {
                    accepted.receiveBufferSize = VIDEO_RECEIVE_BUFFER_BYTES
                }
            }
            com.shilapi.xcertplay.network.TcpLiveness.configure(accepted, onDiagnostic)
            socket = accepted
            run(accepted)
        } catch (error: Exception) {
            if (!closed.get()) listener.onClosed(error)
        }
    }

    private fun run(sock: Socket) {
        runCatching { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DISPLAY) }
        var failure: Throwable? = null
        val stats = StreamReceiveStats("video", onDiagnostic)
        val header = ByteArray(HEADER_LEN)
        var perfWindowStartNs = System.nanoTime()
        var perfFrames = 0
        var perfReadSumNs = 0L
        var perfDecryptSumNs = 0L
        var perfDecryptMaxNs = 0L
        try {
            val input = BufferedInputStream(sock.getInputStream(), INPUT_STREAM_BUFFER_BYTES)
            while (!closed.get()) {
                stats.reading()
                val readStartNs = System.nanoTime()
                if (!readFullyInto(input, header, HEADER_LEN)) break
                val bodySize = readU32Le(header, 0)
                if (bodySize > MAX_BODY) break
                val body = readFully(input, bodySize) ?: break
                val readElapsedNs = System.nanoTime() - readStartNs
                stats.received(HEADER_LEN + bodySize)
                val decryptNs = onMessage(header, body)
                if (decryptNs >= 0L) {
                    perfFrames++
                    perfReadSumNs += readElapsedNs
                    perfDecryptSumNs += decryptNs
                    if (decryptNs > perfDecryptMaxNs) perfDecryptMaxNs = decryptNs
                    val nowNs = System.nanoTime()
                    if (nowNs - perfWindowStartNs >= PERF_WINDOW_NS) {
                        val n = perfFrames.toLong()
                        onDiagnostic(
                            "PERF video.rx n=$perfFrames " +
                                "readAvgUs=${perfReadSumNs / n / 1000} " +
                                "decryptAvgUs=${perfDecryptSumNs / n / 1000} " +
                                "decryptMaxUs=${perfDecryptMaxNs / 1000} " +
                                "poolHit=0 poolMiss=$perfFrames",
                        )
                        perfWindowStartNs = nowNs
                        perfFrames = 0
                        perfReadSumNs = 0L
                        perfDecryptSumNs = 0L
                        perfDecryptMaxNs = 0L
                    }
                }
                stats.processed()
            }
        } catch (error: Exception) {
            failure = error
        } finally {
            if (perfFrames > 0) {
                val n = perfFrames.toLong()
                onDiagnostic(
                    "PERF video.rx n=$perfFrames " +
                        "readAvgUs=${perfReadSumNs / n / 1000} " +
                        "decryptAvgUs=${perfDecryptSumNs / n / 1000} " +
                        "decryptMaxUs=${perfDecryptMaxNs / 1000} " +
                        "poolHit=0 poolMiss=$perfFrames",
                )
            }
            stats.flush(ended = true)
            if (socket === sock) socket = null
            safeClose(sock)
            if (!closed.get()) listener.onClosed(failure)
        }
    }

    /** Returns decryption elapsed nanoseconds for video frames, or -1 for config/other opcodes. */
    private fun onMessage(header: ByteArray, body: ByteArray): Long {
        when (header[OPCODE_OFFSET].toInt() and 0xff) {
            OP_VIDEO_FRAME -> {
                val decryptStartNs = System.nanoTime()
                val payload = if (body.size >= ScreenCodec.TAG_SIZE) {
                    ScreenCodec.decryptFrame(key, frameCounter.get(), header, body)
                        .also { frameCounter.incrementAndGet() }
                } else {
                    body
                }
                val decryptElapsedNs = System.nanoTime() - decryptStartNs
                if (firstFrameLogged.compareAndSet(false, true)) {
                    Log.i(
                        TAG,
                        "video first decrypted frame sealed=${body.size} plain=${payload.size} " +
                            "head=${payload.hexPrefix(16)} chacha=${AirPlayCrypto.chachaImplementation}",
                    )
                }
                listener.onFrame(ScreenCodec.lengthPrefixedToAnnexB(payload))
                return decryptElapsedNs
            }
            OP_VIDEO_CONFIG -> {
                val (codec, codecData) = ScreenCodec.detectConfig(body)
                Log.i(TAG, "video codec config codec=$codec body=${body.size} data=${codecData.size}")
                listener.onCodec(codec)
                listener.onConfig(codecData)
            }
        }
        return -1L
    }

    private fun readFully(input: InputStream, length: Int): ByteArray? {
        if (length < 0) return null
        val output = ByteArray(length)
        return if (readFullyInto(input, output, length)) output else null
    }

    private fun readFullyInto(input: InputStream, output: ByteArray, length: Int): Boolean {
        var offset = 0
        while (offset < length) {
            val read = input.read(output, offset, length - offset)
            if (read < 0) return false
            offset += read
        }
        return true
    }

    private companion object {
        const val TAG = "xcertplay-usb"
        const val HEADER_LEN = 128
        const val OPCODE_OFFSET = 4
        const val OP_VIDEO_FRAME = 0
        const val OP_VIDEO_CONFIG = 1
        const val MAX_BODY = 8 * 1024 * 1024
        const val VIDEO_RECEIVE_BUFFER_BYTES = 512 * 1024
        const val INPUT_STREAM_BUFFER_BYTES = 64 * 1024
        const val PERF_WINDOW_NS = 5_000_000_000L
    }
}

private fun ByteArray.hexPrefix(length: Int): String =
    copyOf(minOf(size, length)).toHexString()

/** Extracts the avcC/hvcC codec-data record from a VideoConfig payload. */
object ScreenCodec {
    fun decryptFrame(key: ByteArray, counter: Long, header: ByteArray, body: ByteArray): ByteArray =
        if (body.size < TAG_SIZE) body
        else AirPlayCrypto.chachaOpen(key, AirPlayCrypto.nonce64(counter), body, header)

    /**
     * Replaces each four-byte NAL length with an Annex B start code in place.
     *
     * The payload is left untouched unless every length-prefixed NAL is valid, so malformed
     * input keeps its original bytes for the normal decoder error path.
     */
    fun lengthPrefixedToAnnexB(payload: ByteArray): ByteArray {
        if (payload.size < 4 || payload.startsWithStartCode()) return payload

        var offset = 0
        while (offset + 4 <= payload.size) {
            val length = readU32Be(payload, offset)
            offset += 4
            if (length <= 0 || offset + length > payload.size) return payload
            offset += length
        }
        if (offset != payload.size) return payload

        offset = 0
        while (offset + 4 <= payload.size) {
            val length = readU32Be(payload, offset)
            payload[offset] = 0
            payload[offset + 1] = 0
            payload[offset + 2] = 0
            payload[offset + 3] = 1
            offset += 4 + length
        }
        return payload
    }

    fun detectConfig(payload: ByteArray): Pair<VideoCodec, ByteArray> {
        for (index in 4..payload.size - 4) {
            val fourcc = String(payload, index, 4, Charsets.US_ASCII)
            when (fourcc) {
                "hvcC" -> return VideoCodec.H265 to payload.copyOfRange(index + 4, payload.size)
                "avcC" -> return VideoCodec.H264 to payload.copyOfRange(index + 4, payload.size)
            }
        }
        return if (looksLikeAvcC(payload)) VideoCodec.H264 to payload else VideoCodec.H265 to payload
    }

    private fun looksLikeAvcC(payload: ByteArray): Boolean {
        if (payload.size < 9) return false
        if ((payload[5].toInt() and 0x1f) < 1) return false
        val spsLength = readU16Be(payload, 6)
        if (8 + spsLength > payload.size) return false
        return (payload[8].toInt() and 0x1f) == 7
    }

    private fun readU16Be(source: ByteArray, offset: Int): Int =
        ((source[offset].toInt() and 0xff) shl 8) or (source[offset + 1].toInt() and 0xff)

    const val TAG_SIZE = 16
}

private fun ByteArray.startsWithStartCode(): Boolean =
    size >= 4 &&
        this[0] == 0.toByte() &&
        this[1] == 0.toByte() &&
        this[2] == 0.toByte() &&
        this[3] == 1.toByte()

private fun readU32Be(source: ByteArray, offset: Int): Int =
    ((source[offset].toInt() and 0xff) shl 24) or
        ((source[offset + 1].toInt() and 0xff) shl 16) or
        ((source[offset + 2].toInt() and 0xff) shl 8) or
        (source[offset + 3].toInt() and 0xff)

private fun readU32Le(source: ByteArray, offset: Int): Int =
    (source[offset].toInt() and 0xff) or
        ((source[offset + 1].toInt() and 0xff) shl 8) or
        ((source[offset + 2].toInt() and 0xff) shl 16) or
        ((source[offset + 3].toInt() and 0xff) shl 24)
