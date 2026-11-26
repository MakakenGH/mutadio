package app.mutadio.viz

import app.mutadio.playback.PcmFrame
import kotlin.math.ceil
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Turns the tap's latest window into a 48-band log spectrum.
 *
 * The first band is a dedicated 40–100 Hz sub-bass octave so a 60 Hz tone has
 * somewhere honest to land; the remaining bands are log-spaced from 100 Hz to
 * 16 kHz. Magnitudes are converted to dB (−60 dB floor) and normalised to
 * 0..1, then smoothed with attack 0.6 / release 0.15 per 30 fps frame.
 *
 * The bands array is allocated once and reused; [analyze] only allocates the
 * small [Spectrum] wrapper.
 */
class SpectrumAnalyzer(
    private val sampleRateHz: Int,
    bandCount: Int = 48,
) {

    private val bandCount: Int = bandCount
    private val fft = Fft(FFT_SIZE)
    private val windowSamples = FloatArray(FFT_SIZE)
    private val magnitudes = FloatArray(FFT_SIZE / 2 + 1)
    private val bands = FloatArray(bandCount)
    private val bandCenters = FloatArray(bandCount)
    private val startBins = IntArray(bandCount)
    private val endBins = IntArray(bandCount)

    init {
        require(sampleRateHz > 0) { "sample rate must be positive" }
        require(bandCount > 0) { "band count must be positive" }

        val edges = FloatArray(bandCount + 1)
        edges[0] = MIN_HZ
        if (bandCount == 1) {
            edges[1] = MAX_HZ
        } else {
            edges[1] = BASS_TOP_HZ
            for (band in 1 until bandCount) {
                val fraction = band.toFloat() / (bandCount - 1)
                edges[band + 1] = BASS_TOP_HZ * (MAX_HZ / BASS_TOP_HZ).pow(fraction)
            }
        }

        val bins = FFT_SIZE / 2 + 1
        for (band in 0 until bandCount) {
            bandCenters[band] = sqrt(edges[band] * edges[band + 1])
            val start = ceil(edges[band] * FFT_SIZE / sampleRateHz).toInt().coerceAtLeast(1)
            val end = ceil(edges[band + 1] * FFT_SIZE / sampleRateHz).toInt()
                .coerceAtLeast(start + 1)
            startBins[band] = start.coerceAtMost(bins)
            endBins[band] = end.coerceAtMost(bins)
        }
    }

    /** Centre frequency of a band, mainly for tests and debugging. */
    internal fun bandCenterHz(index: Int): Float {
        require(index in 0 until bandCount) { "band $index out of range" }
        return bandCenters[index]
    }

    @Suppress("UNUSED_PARAMETER")
    fun analyze(frame: PcmFrame, nowMs: Long): Spectrum {
        val copied = minOf(FFT_SIZE, frame.samples.size)
        if (copied > 0) {
            System.arraycopy(
                frame.samples,
                frame.samples.size - copied,
                windowSamples,
                0,
                copied,
            )
        }
        for (index in copied until FFT_SIZE) {
            windowSamples[index] = 0f
        }
        fft.magnitudes(windowSamples, magnitudes)

        for (band in 0 until bandCount) {
            val start = startBins[band]
            val end = endBins[band]
            var peak = 0f
            for (bin in start until end) {
                val magnitude = magnitudes[bin]
                if (magnitude > peak) peak = magnitude
            }
            val decibels = 20f * log10(max(peak, 1e-6f))
            var target = ((decibels - FLOOR_DB) / (CEILING_DB - FLOOR_DB))
                .coerceIn(0f, 1f)
            if (!target.isFinite()) target = 0f

            val current = bands[band]
            val coefficient = if (target > current) ATTACK else RELEASE
            bands[band] = (current + (target - current) * coefficient).coerceIn(0f, 1f)
        }

        var bassSum = 0f
        var bassCount = 0
        var midSum = 0f
        var midCount = 0
        var trebleSum = 0f
        var trebleCount = 0
        var squareSum = 0f
        for (band in 0 until bandCount) {
            val value = bands[band]
            val centre = bandCenters[band]
            when {
                centre < MID_START_HZ -> {
                    bassSum += value
                    bassCount += 1
                }
                centre < TREBLE_START_HZ -> {
                    midSum += value
                    midCount += 1
                }
                else -> {
                    trebleSum += value
                    trebleCount += 1
                }
            }
            squareSum += value * value
        }

        return Spectrum(
            bands = bands,
            bass = if (bassCount > 0) bassSum / bassCount else 0f,
            mid = if (midCount > 0) midSum / midCount else 0f,
            treble = if (trebleCount > 0) trebleSum / trebleCount else 0f,
            energy = sqrt(squareSum / bandCount),
            isSynthetic = false,
        )
    }

    private companion object {
        const val FFT_SIZE = 1024
        const val MIN_HZ = 40f
        const val BASS_TOP_HZ = 100f
        const val MAX_HZ = 16_000f
        const val MID_START_HZ = 250f
        const val TREBLE_START_HZ = 4_000f
        const val FLOOR_DB = -60f
        const val CEILING_DB = 0f
        const val ATTACK = 0.6f
        const val RELEASE = 0.15f
    }
}
