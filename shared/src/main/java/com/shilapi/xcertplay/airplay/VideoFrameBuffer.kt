package com.shilapi.xcertplay.airplay

import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pooled byte buffer carrying one decrypted video access unit `[0, length)` across the
 * receive -> decode queue boundary without per-frame heap allocation on Dalvik.
 */
class VideoFrameBuffer(
    val data: ByteArray,
    val length: Int,
    private val releaser: ((ByteArray) -> Unit)? = null,
) {
    private val released = AtomicBoolean(false)

    fun copyBytes(): ByteArray = data.copyOf(length)

    fun release() {
        if (released.compareAndSet(false, true)) {
            releaser?.invoke(data)
        }
    }
}

/**
 * Bounded best-fit ByteArray pool for video frames. Keeps Dalvik heap churn near zero under
 * 30-60 fps video while bounding retained memory to `maxBuffers * maxPooledBytes`.
 */
internal class VideoFramePool(
    private val maxBuffers: Int = DEFAULT_MAX_BUFFERS,
    private val maxPooledBytes: Int = DEFAULT_MAX_POOLED_BYTES,
) {
    private val buffers = ArrayList<ByteArray>(maxBuffers)
    private var hits = 0
    private var misses = 0

    @Synchronized
    fun acquire(minBytes: Int): ByteArray {
        val needed = minBytes.coerceAtLeast(1)
        var bestIndex = -1
        var bestSize = Int.MAX_VALUE
        for (i in 0 until buffers.size) {
            val size = buffers[i].size
            if (size >= needed && size < bestSize) {
                bestSize = size
                bestIndex = i
            }
        }
        if (bestIndex >= 0) {
            hits++
            return buffers.removeAt(bestIndex)
        }
        misses++
        // Drop the smallest undersized buffer when growing so the pool adapts to stream bitrate.
        if (needed <= maxPooledBytes && buffers.size >= maxBuffers) {
            var smallestIdx = 0
            for (i in 1 until buffers.size) {
                if (buffers[i].size < buffers[smallestIdx].size) smallestIdx = i
            }
            buffers.removeAt(smallestIdx)
        }
        val allocSize = if (needed <= maxPooledBytes) {
            alignCapacity(needed).coerceAtMost(maxPooledBytes)
        } else {
            needed
        }
        return ByteArray(allocSize)
    }

    @Synchronized
    fun recycle(buffer: ByteArray) {
        if (buffer.size > maxPooledBytes) return
        if (buffers.size >= maxBuffers) return
        buffers.add(buffer)
    }

    @Synchronized
    fun drainStats(): Pair<Int, Int> {
        val result = hits to misses
        hits = 0
        misses = 0
        return result
    }

    @Synchronized
    fun pooledCount(): Int = buffers.size

    @Synchronized
    fun clear() {
        buffers.clear()
    }

    private fun alignCapacity(minBytes: Int): Int {
        // Round up to 16 KiB steps so mild frame-size variance reuses existing buffers.
        val step = 16 * 1024
        return ((minBytes + step - 1) / step) * step
    }

    companion object {
        const val DEFAULT_MAX_BUFFERS = 6
        const val DEFAULT_MAX_POOLED_BYTES = 512 * 1024
    }
}
