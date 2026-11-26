package app.mutadio.playback

import java.nio.ByteBuffer

/**
 * Converts decoded PCM into mono floats for the visualizer without touching
 * the buffer ExoPlayer is about to write to AudioTrack: every read is absolute
 * from the current position, so position, limit and byte order stay unchanged.
 *
 * Media3 may hand over 16-bit, float or 8-bit PCM. Multi-channel frames are
 * averaged; when [outSampleRateHz] is lower than [inSampleRateHz] the input is
 * box-decimated by averaging the source frames that fall into each output
 * frame. The tap always asks for the input rate, so normal playback is a plain
 * channel mix with no resampling.
 */
object PcmConversion {

    private const val PCM_8BIT = 3
    private const val PCM_16BIT = 2
    private const val PCM_FLOAT = 4

    /** Bytes per sample for the encodings the tap understands, or 0. */
    internal fun bytesPerSample(encoding: Int): Int = when (encoding) {
        PCM_8BIT -> 1
        PCM_16BIT -> 2
        PCM_FLOAT -> 4
        else -> 0
    }

    /**
     * Writes at most `out.size` mono samples and returns how many were written.
     * Reads start at `buffer.position()` and never move it.
     */
    fun mixToMono(
        buffer: ByteBuffer,
        encoding: Int,
        channels: Int,
        out: FloatArray,
        outSampleRateHz: Int,
        inSampleRateHz: Int,
    ): Int {
        val bytesPerSample = bytesPerSample(encoding)
        if (bytesPerSample <= 0 || channels <= 0 || out.isEmpty()) return 0

        val position = buffer.position()
        val limit = buffer.limit()
        val bytesPerFrame = bytesPerSample * channels
        if (position < 0 || limit <= position) return 0
        val frames = (limit - position) / bytesPerFrame
        if (frames <= 0) return 0

        val decimating = inSampleRateHz > 0 &&
            outSampleRateHz in 1 until inSampleRateHz
        val available = if (decimating) {
            ((frames.toLong() * outSampleRateHz) / inSampleRateHz).toInt()
        } else {
            frames
        }
        val count = minOf(out.size, available)
        if (count <= 0) return 0

        for (index in 0 until count) {
            val startFrame: Int
            val endFrame: Int
            if (decimating) {
                startFrame = (index.toLong() * inSampleRateHz / outSampleRateHz).toInt()
                endFrame = (((index + 1L) * inSampleRateHz + outSampleRateHz - 1) /
                    outSampleRateHz).toInt().coerceAtMost(frames)
            } else {
                startFrame = index
                endFrame = index + 1
            }

            var sum = 0f
            var sampleCount = 0
            for (frame in startFrame until endFrame) {
                val frameOffset = position + frame * bytesPerFrame
                for (channel in 0 until channels) {
                    sum += readSample(
                        buffer,
                        frameOffset + channel * bytesPerSample,
                        encoding,
                    )
                    sampleCount += 1
                }
            }
            out[index] = if (sampleCount > 0) sum / sampleCount else 0f
        }
        return count
    }

    private fun readSample(buffer: ByteBuffer, offset: Int, encoding: Int): Float =
        when (encoding) {
            PCM_8BIT -> ((buffer.get(offset).toInt() and 0xff) - 128) / 128f
            PCM_16BIT -> {
                val bits = (buffer.get(offset).toInt() and 0xff) or
                    ((buffer.get(offset + 1).toInt() and 0xff) shl 8)
                bits.toShort().toFloat() / 32_768f
            }
            PCM_FLOAT -> Float.fromBits(
                (buffer.get(offset).toInt() and 0xff) or
                    ((buffer.get(offset + 1).toInt() and 0xff) shl 8) or
                    ((buffer.get(offset + 2).toInt() and 0xff) shl 16) or
                    ((buffer.get(offset + 3).toInt() and 0xff) shl 24),
            )
            else -> 0f
        }
}
