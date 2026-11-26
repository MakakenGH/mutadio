package app.mutadio.viz

import app.mutadio.playback.PcmTap
import com.google.common.truth.Truth.assertThat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Test

class VisualizerSourceTest {

    private val pcm16 = 2

    @Test
    fun `synthetic output is deterministic for a seed`() {
        val first = SyntheticSpectrum(seed = 42)
        val second = SyntheticSpectrum(seed = 42)

        for (step in 0 until 40) {
            val nowMs = step * 33L
            val a = first.next(nowMs, playing = true)
            val b = second.next(nowMs, playing = true)

            assertThat(a.bands.toList()).isEqualTo(b.bands.toList())
            assertThat(a.bass).isEqualTo(b.bass)
            assertThat(a.mid).isEqualTo(b.mid)
            assertThat(a.treble).isEqualTo(b.treble)
            assertThat(a.energy).isEqualTo(b.energy)
            assertThat(a.isSynthetic).isTrue()
        }
    }

    @Test
    fun `synthetic output never contains NaN and changes over time`() {
        val synthetic = SyntheticSpectrum(seed = 7)
        var previous = synthetic.next(1_000, playing = true).bands.copyOf()
        var changed = false

        for (step in 1..100) {
            val spectrum = synthetic.next(1_000 + step * 33L, playing = true)
            for (band in spectrum.bands) {
                assertThat(band.isFinite()).isTrue()
                assertThat(band).isAtLeast(0f)
                assertThat(band).isAtMost(1f)
            }
            listOf(spectrum.bass, spectrum.mid, spectrum.treble, spectrum.energy).forEach { value ->
                assertThat(value.isFinite()).isTrue()
                assertThat(value).isAtLeast(0f)
                assertThat(value).isAtMost(1f)
            }
            if (spectrum.bands.indices.any { abs(spectrum.bands[it] - previous[it]) > 1e-3f }) {
                changed = true
            }
            previous = spectrum.bands.copyOf()
        }

        assertThat(changed).isTrue()
    }

    @Test
    fun `synthetic runs while paused and different seeds diverge`() {
        val paused = SyntheticSpectrum(seed = 1).next(5_000, playing = false)
        val other = SyntheticSpectrum(seed = 2).next(5_000, playing = false)

        assertThat(paused.bands.any { it > 0f }).isTrue()
        assertThat(paused.bands.toList()).isNotEqualTo(other.bands.toList())
    }

    @Test
    fun `paused visualizer motion changes between frames`() {
        val source = VisualizerSource(PcmTap(), SyntheticSpectrum(seed = 3))

        val first = source.spectrum(1_000, playing = false)
        val firstBands = first.bands.copyOf()
        val second = source.spectrum(2_000, playing = false)

        assertThat(first.isSynthetic).isTrue()
        assertThat(second.isSynthetic).isTrue()
        assertThat(
            second.bands.indices.any {
                abs(second.bands[it] - firstBands[it]) > 1e-3f
            },
        ).isTrue()
    }

    @Test
    fun `absent frames fall back to synthetic`() {
        val tap = PcmTap()
        tap.onFormat(48_000, 1, pcm16)
        val source = VisualizerSource(tap, SyntheticSpectrum())

        val spectrum = source.spectrum(nowMs = 0, playing = true)

        assertThat(spectrum.isSynthetic).isTrue()
    }

    @Test
    fun `fresh frames use the real spectrum`() {
        val tap = PcmTap()
        tap.onFormat(48_000, 1, pcm16)
        tap.publish(pcm16Sine(1_000.0, 48_000), 5_000)
        val source = VisualizerSource(tap, SyntheticSpectrum())

        val spectrum = source.spectrum(nowMs = 5_100, playing = true)

        assertThat(spectrum.isSynthetic).isFalse()
    }

    @Test
    fun `frames older than two seconds fall back to synthetic`() {
        val tap = PcmTap()
        tap.onFormat(48_000, 1, pcm16)
        tap.publish(pcm16Sine(1_000.0, 48_000), 5_000)
        val source = VisualizerSource(tap, SyntheticSpectrum())

        assertThat(source.spectrum(nowMs = 7_000, playing = true).isSynthetic).isFalse()
        assertThat(source.spectrum(nowMs = 7_001, playing = true).isSynthetic).isTrue()
    }

    @Test
    fun `a new sample rate is analysed after the tap reconfigures`() {
        val tap = PcmTap()
        tap.onFormat(48_000, 1, pcm16)
        tap.publish(pcm16Sine(1_000.0, 48_000), 1_000)
        val source = VisualizerSource(tap, SyntheticSpectrum())
        assertThat(source.spectrum(1_100, playing = true).isSynthetic).isFalse()

        tap.onFormat(44_100, 1, pcm16)
        assertThat(source.spectrum(1_200, playing = true).isSynthetic).isTrue()
        tap.publish(pcm16Sine(1_000.0, 44_100), 1_250)

        val spectrum = source.spectrum(1_300, playing = true)
        assertThat(spectrum.isSynthetic).isFalse()
        assertThat(spectrum.bands).hasLength(48)
        assertThat(spectrum.energy).isGreaterThan(0f)
    }

    private fun pcm16Sine(frequency: Double, sampleRate: Int): ByteBuffer {
        val samples = 2048
        val buffer = ByteBuffer.allocateDirect(samples * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (index in 0 until samples) {
            val value = (0.8 * sin(2.0 * PI * frequency * index / sampleRate)).toFloat()
            buffer.putShort((value * 32767f).toInt().toShort())
        }
        buffer.position(0)
        return buffer
    }
}
