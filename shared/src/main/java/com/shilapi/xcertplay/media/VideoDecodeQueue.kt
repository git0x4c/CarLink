package com.shilapi.xcertplay.media

import android.view.Surface
import com.shilapi.xcertplay.airplay.VideoCodec
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

internal sealed interface VideoJob {
    data class Config(val codec: VideoCodec, val codecData: ByteArray) : VideoJob
    class Frame(
        val nalus: ByteArray,
        val length: Int = nalus.size,
        val receivedNs: Long = System.nanoTime(),
        private val releaser: (() -> Unit)? = null,
    ) : VideoJob {
        @JvmField internal var queueEpoch: Long = 0L
        fun release() { releaser?.invoke() }
    }
    data class SurfaceChanged(val surface: Surface?) : VideoJob
    data object Resync : VideoJob
}

/** Do not resume dependent pictures after losing a reference frame. */
internal class VideoReferenceChain {
    var needsKeyFrame = true
        private set
    fun reset() { needsKeyFrame = true }
    fun accepts(bytes: ByteArray, codec: VideoCodec, length: Int = bytes.size): Boolean =
        !needsKeyFrame || MediaCodecSupport.isRandomAccess(bytes, length, codec)
    fun onQueued() { needsKeyFrame = false }
}

/** Limit latency and memory without ever dropping a reference frame silently. */
internal class VideoDecodeQueue(
    // Wi-Fi delivers frames in bursts after a radio gap; the decoder's 250 ms age check bounds latency.
    private val maxFrames: Int = 60,
    private val maxBytes: Int = 8 * 1024 * 1024,
) {
    private val jobs = LinkedBlockingQueue<VideoJob>()
    private var queuedFrames = 0
    private var queuedBytes = 0L
    private var discardEpoch = 0L

    @Synchronized fun offer(job: VideoJob) {
        if (job is VideoJob.Frame) {
            if (queuedFrames >= maxFrames || queuedBytes + job.length > maxBytes) {
                discardFrames()
                jobs.offer(VideoJob.Resync)
            }
            // A single oversized frame is also a lost reference chain.
            if (job.length > maxBytes) {
                job.release()
                return
            }
            job.queueEpoch = discardEpoch
            queuedFrames++
            queuedBytes += job.length
        }
        jobs.offer(job)
    }

    @Synchronized fun discardFrames() {
        // Collection.removeIf is a Java default method added in API 24; use the iterator on 4.3.
        val iterator = jobs.iterator()
        while (iterator.hasNext()) {
            when (val item = iterator.next()) {
                is VideoJob.Frame -> {
                    iterator.remove()
                    item.release()
                }
                is VideoJob.Resync -> iterator.remove()
                else -> Unit
            }
        }
        discardEpoch++
        queuedFrames = 0
        queuedBytes = 0L
    }

    @Synchronized fun clear() {
        val iterator = jobs.iterator()
        while (iterator.hasNext()) {
            val item = iterator.next()
            iterator.remove()
            if (item is VideoJob.Frame) item.release()
        }
        discardEpoch++
        queuedFrames = 0
        queuedBytes = 0L
    }

    fun poll(timeoutMillis: Long): VideoJob? {
        val job = jobs.poll(timeoutMillis, TimeUnit.MILLISECONDS)
        if (job is VideoJob.Frame) {
            synchronized(this) {
                if (job.queueEpoch == discardEpoch) {
                    if (queuedFrames > 0) queuedFrames--
                    queuedBytes = (queuedBytes - job.length).coerceAtLeast(0L)
                }
            }
        }
        return job
    }
}

/** Drain output while waiting for input: full output buffers can otherwise starve input forever. */
internal object VideoInputPump {
    fun acquire(
        running: () -> Boolean,
        drain: () -> Unit,
        dequeue: () -> Int,
        nanoTime: () -> Long = System::nanoTime,
        timeoutNs: Long = TimeUnit.MILLISECONDS.toNanos(500),
    ): Int {
        val start = nanoTime()
        while (running()) {
            drain()
            val index = dequeue()
            if (index >= 0) return index
            if (nanoTime() - start >= timeoutNs) break
        }
        return -1
    }
}
