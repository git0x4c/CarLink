package com.shilapi.xcertplay.airplay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoFramePoolTest {
    @Test
    fun reusesBestFitBuffersBoundsRetainedMemoryAndPreventsDoubleRelease() {
        val pool = VideoFramePool(maxBuffers = 2, maxPooledBytes = 64 * 1024)
        val first = pool.acquire(10_000)
        assertTrue(first.size >= 10_000)

        val frame = VideoFrameBuffer(first, 10_000, pool::recycle)
        frame.release()
        frame.release() // idempotent
        assertEquals(1, pool.pooledCount())

        val reused = pool.acquire(9_000)
        assertSame(first, reused)
        val (hits, misses) = pool.drainStats()
        assertEquals(1, hits)
        assertEquals(1, misses)

        // Oversized keyframe bypasses pool retention.
        val huge = pool.acquire(128 * 1024)
        assertEquals(128 * 1024, huge.size)
        pool.recycle(huge)
        assertEquals(0, pool.pooledCount())
    }
}
