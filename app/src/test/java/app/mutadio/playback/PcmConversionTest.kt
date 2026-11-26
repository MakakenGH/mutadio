package app.mutadio.playback

import com.google.common.truth.Truth.assertThat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Test

/**
 * The tap must turn any Media3 PCM encoding it accepts into mono floats
 * without disturbing the buffer ExoPlayer is about to hand to AudioTrack.
 */
class PcmConversionTest {

    private val pcm16 = 2
    private val pcmFloat = 4

    @Test
    fun `opposite stereo channels cancel to silence`() {
        val buffer = pcm16Buffer(16384, -16384)
        val out = FloatArray(4)

        val count = PcmConversion.mixToMono(buffer, pcm16, 2, out, 48_000, 48_000)

        assertThat(count).isEqualTo(1)
        assertThat(out[0]).isWithin(1e-4f).of(0f)
    }

    @Test
    fun `equal stereo channels keep their level`() {
        val buffer = pcm16Buffer(8192, 8192)
        val out = FloatArray(4)

        val count = PcmConversion.mixToMono(buffer, pcm16, 2, out, 48_000, 48_000)

        assertThat(count).isEqualTo(1)
        assertThat(out[0]).isWithin(1e-4f).of(0.25f)
    }

    @Test
    fun `float encoding is read little endian`() {
        val buffer = ByteBuffer.allocateDirect(8).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putFloat(0.5f)
        buffer.putFloat(-0.25f)
        buffer.position(0)
        val out = FloatArray(4)

        val count = PcmConversion.mixToMono(buffer, pcmFloat, 1, out, 48_000, 48_000)

        assertThat(count).isEqualTo(2)
        assertThat(out[0]).isWithin(1e-6f).of(0.5f)
        assertThat(out[1]).isWithin(1e-6f).of(-0.25f)
    }

    @Test
    fun `stereo float is averaged`() {
        val buffer = ByteBuffer.allocateDirect(8).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putFloat(0.75f)
        buffer.putFloat(-0.25f)
        buffer.position(0)
        val out = FloatArray(4)

        val count = PcmConversion.mixToMono(buffer, pcmFloat, 2, out, 48_000, 48_000)

        assertThat(count).isEqualTo(1)
        assertThat(out[0]).isWithin(1e-6f).of(0.25f)
    }

    @Test
    fun `48k to 24k box decimation halves the frame count`() {
        val frames = 1024
        val buffer = ByteBuffer.allocateDirect(frames * 2).order(ByteOrder.LITTLE_ENDIAN)
        repeat(frames) { buffer.putShort(8192) }
        buffer.position(0)
        val out = FloatArray(frames)

        val count = PcmConversion.mixToMono(buffer, pcm16, 1, out, 24_000, 48_000)

        assertThat(count).isEqualTo(frames / 2)
        assertThat(out[0]).isWithin(1e-4f).of(0.25f)
        assertThat(out[count - 1]).isWithin(1e-4f).of(0.25f)
    }

    @Test
    fun `box decimation averages adjacent pairs`() {
        val buffer = pcm16Buffer(16384, 0, 16384, 0)
        val out = FloatArray(4)

        val count = PcmConversion.mixToMono(buffer, pcm16, 1, out, 24_000, 48_000)

        assertThat(count).isEqualTo(2)
        assertThat(out[0]).isWithin(1e-4f).of(0.25f)
        assertThat(out[1]).isWithin(1e-4f).of(0.25f)
    }

    @Test
    fun `buffer position and limit are unchanged`() {
        val buffer = pcm16Buffer(8192, 8192, 8192, 8192)
        buffer.position(2)
        val beforePosition = buffer.position()
        val beforeLimit = buffer.limit()
        val out = FloatArray(4)

        PcmConversion.mixToMono(buffer, pcm16, 1, out, 48_000, 48_000)

        assertThat(buffer.position()).isEqualTo(beforePosition)
        assertThat(buffer.limit()).isEqualTo(beforeLimit)
    }

    private fun pcm16Buffer(vararg samples: Int): ByteBuffer =
        ByteBuffer.allocateDirect(samples.size * 2)
            .order(ByteOrder.LITTLE_ENDIAN)
            .apply {
                samples.forEach { putShort(it.toShort()) }
                position(0)
            }
}
