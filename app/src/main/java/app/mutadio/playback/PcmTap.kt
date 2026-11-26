package app.mutadio.playback

import java.nio.ByteBuffer

/** A short mono window of decoded audio plus the format and capture time. */
data class PcmFrame(
    val sampleRateHz: Int,
    val samples: FloatArray,
    val capturedAtMs: Long,
)

/**
 * Audio-thread to UI-thread bridge for the visualizer.
 *
 * The audio thread keeps the latest [WINDOW_SIZE] mono samples. [publish]
 * mixes into a preallocated buffer, builds the next window in the buffer that
 * is not currently published, and swaps the published index under a short
 * lock. [snapshot] copies the published window into a reused array under that
 * same lock, so the audio thread only ever waits for the pointer swap.
 *
 * No Android or Media3 types are used here; the audio sink supplies the
 * elapsed-realtime timestamps.
 */
class PcmTap {

    private val lock = Any()
    private val buffers = arrayOf(FloatArray(WINDOW_SIZE), FloatArray(WINDOW_SIZE))
    private val incoming = FloatArray(WINDOW_SIZE)
    private val snapshotSamples = FloatArray(WINDOW_SIZE)

    @Volatile
    private var publishedIndex = -1

    @Volatile
    private var lastCaptureMs = 0L

    @Volatile
    private var frameCount = 0L

    @Volatile
    private var formatGeneration = 0

    @Volatile
    private var formatRateHz = 0

    @Volatile
    private var formatChannels = 0

    @Volatile
    private var formatEncoding = 0

    /** The sample rate most recently reported by the audio sink. */
    val sampleRateHz: Int get() = formatRateHz

    /** Number of buffers published since the process started. */
    val framesPublished: Long get() = frameCount

    /** Elapsed-realtime timestamp of the newest published buffer, or 0. */
    val lastCapturedAtMs: Long get() = lastCaptureMs

    fun onFormat(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        if (sampleRateHz == formatRateHz &&
            channelCount == formatChannels &&
            encoding == formatEncoding
        ) {
            return
        }
        synchronized(lock) {
            formatRateHz = sampleRateHz
            formatChannels = channelCount
            formatEncoding = encoding
            formatGeneration += 1
            publishedIndex = -1
            lastCaptureMs = 0L
        }
    }

    /**
     * Called on the audio thread with a buffer whose position is the start of
     * the audio. Does not allocate, does not change the buffer's position, and
     * keeps only the newest [WINDOW_SIZE] samples when a buffer is larger.
     */
    fun publish(buffer: ByteBuffer, nowMs: Long) {
        val generation = formatGeneration
        val channels = formatChannels
        val encoding = formatEncoding
        val rateHz = formatRateHz
        if (channels <= 0 || rateHz <= 0) return
        val bytesPerSample = PcmConversion.bytesPerSample(encoding)
        if (bytesPerSample <= 0) return

        val bytesPerFrame = bytesPerSample * channels
        if (bytesPerFrame <= 0) return
        val remaining = buffer.limit() - buffer.position()
        if (remaining < bytesPerFrame) return
        var frames = remaining / bytesPerFrame
        var start = buffer.position()
        if (frames > WINDOW_SIZE) {
            start += (frames - WINDOW_SIZE) * bytesPerFrame
            frames = WINDOW_SIZE
        }

        val originalPosition = buffer.position()
        val count: Int
        try {
            buffer.position(start)
            count = PcmConversion.mixToMono(
                buffer = buffer,
                encoding = encoding,
                channels = channels,
                out = incoming,
                outSampleRateHz = rateHz,
                inSampleRateHz = rateHz,
            )
        } finally {
            buffer.position(originalPosition)
        }
        if (count <= 0) return

        val previous = publishedIndex
        val next = if (previous == 0) 1 else 0
        val back = buffers[next]
        if (previous >= 0) {
            System.arraycopy(buffers[previous], 0, back, 0, WINDOW_SIZE)
        } else {
            back.fill(0f)
        }
        if (count >= WINDOW_SIZE) {
            System.arraycopy(incoming, 0, back, 0, WINDOW_SIZE)
        } else {
            System.arraycopy(back, count, back, 0, WINDOW_SIZE - count)
            System.arraycopy(incoming, 0, back, WINDOW_SIZE - count, count)
        }

        synchronized(lock) {
            if (generation == formatGeneration && formatChannels > 0) {
                publishedIndex = next
                lastCaptureMs = nowMs
                frameCount += 1
            }
        }
    }

    /**
     * Copies the latest window for the UI. Returns null until a format has
     * been reported and at least one buffer published. The returned frame
     * wraps one reused array; it is valid until the next snapshot call on the
     * same thread. `nowMs` is accepted for the briefed interface; age is
     * judged by the caller from [PcmFrame.capturedAtMs].
     */
    @Suppress("UNUSED_PARAMETER")
    fun snapshot(nowMs: Long): PcmFrame? {
        synchronized(lock) {
            val index = publishedIndex
            if (index < 0) return null
            System.arraycopy(buffers[index], 0, snapshotSamples, 0, WINDOW_SIZE)
            return PcmFrame(
                sampleRateHz = formatRateHz,
                samples = snapshotSamples,
                capturedAtMs = lastCaptureMs,
            )
        }
    }

    companion object {
        const val WINDOW_SIZE = 2048
    }
}
