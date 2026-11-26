package app.mutadio.viz

import app.mutadio.playback.PcmFrame
import com.google.common.truth.Truth.assertThat
import kotlin.math.PI
import kotlin.math.sqrt
import kotlin.math.sin
import org.junit.Test

class SpectrumAnalyzerTest {

    private val sampleRate = 48_000
    private val frameMs = 33L

    @Test
    fun `1 kHz puts the strongest band between 800 and 1250 Hz`() {
        val analyzer = SpectrumAnalyzer(sampleRate)
        val spectrum = analyzer.analyze(sineFrame(1_000.0), 0)

        val strongest = maxBand(spectrum)
        val centre = analyzer.bandCenterHz(strongest)
        assertThat(centre).isAtLeast(800f)
        assertThat(centre).isAtMost(1_250f)
        assertThat(spectrum.mid).isGreaterThan(spectrum.bass)
        assertThat(spectrum.mid).isGreaterThan(spectrum.treble)
    }

    @Test
    fun `60 Hz puts the strongest band first`() {
        val analyzer = SpectrumAnalyzer(sampleRate)
        var spectrum = analyzer.analyze(sineFrame(60.0), 0)
        for (frame in 1..10) {
            spectrum = analyzer.analyze(sineFrame(60.0), frame * frameMs)
        }

        assertThat(maxBand(spectrum)).isEqualTo(0)
        assertThat(spectrum.bass).isGreaterThan(spectrum.mid)
        assertThat(spectrum.bass).isGreaterThan(spectrum.treble)
    }

    @Test
    fun `silence decays toward zero over one second`() {
        val analyzer = SpectrumAnalyzer(sampleRate)
        var spectrum = analyzer.analyze(sineFrame(1_000.0, amplitude = 1f), 0)
        for (frame in 1..10) {
            spectrum = analyzer.analyze(sineFrame(1_000.0, amplitude = 1f), frame * frameMs)
        }
        val loudest = maxBandValue(spectrum)
        assertThat(loudest).isGreaterThan(0.5f)

        for (frame in 1..30) {
            spectrum = analyzer.analyze(silentFrame(), (10 + frame) * frameMs)
        }

        assertThat(maxBandValue(spectrum)).isLessThan(0.05f)
        assertThat(maxBandValue(spectrum)).isLessThan(loudest * 0.1f)
    }

    @Test
    fun `all outputs stay within zero and one`() {
        val analyzer = SpectrumAnalyzer(sampleRate)
        val frames = listOf(
            sineFrame(60.0, amplitude = 1f),
            sineFrame(1_000.0, amplitude = 1f),
            sineFrame(12_000.0, amplitude = 1f),
            silentFrame(),
        )

        var spectrum = analyzer.analyze(frames.first(), 0)
        for ((index, frame) in frames.withIndex()) {
            spectrum = analyzer.analyze(frame, (index + 1) * frameMs)
            assertThat(spectrum.bands).hasLength(48)
            for (band in spectrum.bands) {
                assertThat(band).isAtLeast(0f)
                assertThat(band).isAtMost(1f)
            }
            listOf(spectrum.bass, spectrum.mid, spectrum.treble, spectrum.energy).forEach { value ->
                assertThat(value).isAtLeast(0f)
                assertThat(value).isAtMost(1f)
            }
        }
    }

    @Test
    fun `energy is the RMS of the bands`() {
        val analyzer = SpectrumAnalyzer(sampleRate)
        analyzer.analyze(sineFrame(1_000.0, amplitude = 0.9f), 0)
        val spectrum = analyzer.analyze(sineFrame(1_000.0, amplitude = 0.9f), frameMs)

        val meanSquare = spectrum.bands.sumOf { (it * it).toDouble() } / spectrum.bands.size
        assertThat(spectrum.energy.toDouble()).isWithin(1e-5).of(sqrt(meanSquare))
    }

    @Test
    fun `repeated analysis reuses the bands array`() {
        val analyzer = SpectrumAnalyzer(sampleRate)

        val first = analyzer.analyze(sineFrame(440.0), 0)
        val second = analyzer.analyze(sineFrame(440.0), frameMs)

        assertThat(first.bands).isSameInstanceAs(second.bands)
        assertThat(first.isSynthetic).isFalse()
    }

    @Test
    fun `only the latest 1024 samples are analysed`() {
        val analyzer = SpectrumAnalyzer(sampleRate)
        val samples = FloatArray(2048)
        // The old half is a loud 1 kHz tone; the latest window is silence.
        for (index in 0 until 1024) {
            samples[index] = (0.9 * sin(2.0 * PI * 1_000.0 * index / sampleRate)).toFloat()
        }

        val spectrum = analyzer.analyze(PcmFrame(sampleRate, samples, 0), 0)

        assertThat(maxBandValue(spectrum)).isEqualTo(0f)
    }

    private fun sineFrame(frequency: Double, amplitude: Float = 0.8f): PcmFrame {
        val samples = FloatArray(2048) { index ->
            (amplitude * sin(2.0 * PI * frequency * index / sampleRate)).toFloat()
        }
        return PcmFrame(sampleRate, samples, 0)
    }

    private fun silentFrame(): PcmFrame = PcmFrame(sampleRate, FloatArray(2048), 0)

    private fun maxBand(spectrum: Spectrum): Int {
        var peak = 0
        for (index in spectrum.bands.indices) {
            if (spectrum.bands[index] > spectrum.bands[peak]) peak = index
        }
        return peak
    }

    private fun maxBandValue(spectrum: Spectrum): Float = spectrum.bands.max()
}
