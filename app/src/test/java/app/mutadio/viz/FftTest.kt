package app.mutadio.viz

import com.google.common.truth.Truth.assertThat
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Test

class FftTest {

    private val size = 1024
    private val sampleRate = 48_000

    @Test
    fun `a 1 kHz sine peaks at bin 21`() {
        val fft = Fft(size)
        val input = sine(1_000.0, amplitude = 0.8f)
        val out = FloatArray(size / 2 + 1)

        fft.magnitudes(input, out)

        assertThat(peakBin(out)).isIn(20..22)
    }

    @Test
    fun `silence stays below the noise floor`() {
        val fft = Fft(size)
        val out = FloatArray(size / 2 + 1)

        fft.magnitudes(FloatArray(size), out)

        out.forEach { magnitude ->
            assertThat(magnitude).isLessThan(1e-4f)
        }
    }

    @Test
    fun `doubling amplitude doubles the peak within two percent`() {
        val fft = Fft(size)
        val quiet = FloatArray(size / 2 + 1)
        val loud = FloatArray(size / 2 + 1)

        fft.magnitudes(sine(1_000.0, amplitude = 0.25f), quiet)
        fft.magnitudes(sine(1_000.0, amplitude = 0.5f), loud)

        val ratio = loud[peakBin(loud)] / quiet[peakBin(quiet)]
        assertThat(ratio).isWithin(0.04f).of(2f)
    }

    @Test
    fun `output beyond the available bins is cleared`() {
        val fft = Fft(size)
        val out = FloatArray(size) { 1f }

        fft.magnitudes(FloatArray(size), out)

        for (index in size / 2 + 1 until out.size) {
            assertThat(out[index]).isEqualTo(0f)
        }
    }

    private fun sine(frequency: Double, amplitude: Float): FloatArray =
        FloatArray(size) { index ->
            (amplitude * sin(2.0 * PI * frequency * index / sampleRate)).toFloat()
        }

    private fun peakBin(magnitudes: FloatArray): Int {
        var peak = 0
        for (index in magnitudes.indices) {
            if (magnitudes[index] > magnitudes[peak]) peak = index
        }
        return peak
    }
}
