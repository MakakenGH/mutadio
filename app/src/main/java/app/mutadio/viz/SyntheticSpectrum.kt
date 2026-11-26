package app.mutadio.viz

import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Clock-driven spectrum for streams whose PCM the tap cannot see.
 *
 * Three detuned sines over a seeded, smoothly interpolated noise table give
 * motion that is deterministic for a seed, always finite, and visibly changes
 * over time. Values are smoothed toward their targets so frames do not flicker;
 * playback only scales the level, never stops the motion (a paused receiver
 * should still look alive).
 */
class SyntheticSpectrum(seed: Long = 1) {

    private val bands = FloatArray(BAND_COUNT)
    private val noise = FloatArray(NOISE_SIZE)
    private val phase = ((seed and 0xFFFF) / 1_000.0)
    private val bassEnd: Int
    private val midEnd: Int

    init {
        val random = Random(seed)
        for (index in noise.indices) {
            noise[index] = random.nextFloat() * 2f - 1f
        }

        var bass = 0
        var mid = 0
        for (index in 0 until BAND_COUNT) {
            val low = edgeHz(index)
            val high = edgeHz(index + 1)
            val centre = sqrt(low * high)
            when {
                centre < MID_START_HZ -> bass += 1
                centre < TREBLE_START_HZ -> mid += 1
            }
        }
        bassEnd = bass
        midEnd = bass + mid
    }

    fun next(nowMs: Long, playing: Boolean): Spectrum {
        val seconds = nowMs / 1_000.0
        val level = if (playing) 1.0 else 0.3
        var bassSum = 0f
        var midSum = 0f
        var trebleSum = 0f
        var squareSum = 0f

        for (band in 0 until BAND_COUNT) {
            val position = band.toDouble() / (BAND_COUNT - 1)
            val tilt = 1.0 - 0.65 * position
            val wave = (
                sin(seconds * 2.1 + band * 0.37 + phase) +
                    sin(seconds * 3.7 + band * 0.19 + phase * 1.7) +
                    sin(seconds * 6.3 + band * 0.53 + phase * 0.6)
                ) / 3.0

            val noisePosition = seconds * 2.3 + band * 1.7 + phase * 0.37
            val noiseIndex = floor(noisePosition).toInt()
            val fraction = (noisePosition - floor(noisePosition)).toFloat()
            val noiseLow = noise[noiseIndex.mod(NOISE_SIZE)]
            val noiseHigh = noise[(noiseIndex + 1).mod(NOISE_SIZE)]
            val noiseValue = noiseLow + (noiseHigh - noiseLow) * fraction

            val target = ((0.34 + 0.26 * wave + 0.14 * noiseValue) * tilt * level)
                .coerceIn(0.0, 1.0)
                .toFloat()
            bands[band] = (bands[band] + (target - bands[band]) * SMOOTHING)
                .coerceIn(0f, 1f)

            val value = bands[band]
            when {
                band < bassEnd -> bassSum += value
                band < midEnd -> midSum += value
                else -> trebleSum += value
            }
            squareSum += value * value
        }

        return Spectrum(
            bands = bands,
            bass = if (bassEnd > 0) bassSum / bassEnd else 0f,
            mid = if (midEnd > bassEnd) midSum / (midEnd - bassEnd) else 0f,
            treble = if (BAND_COUNT > midEnd) trebleSum / (BAND_COUNT - midEnd) else 0f,
            energy = sqrt(squareSum / BAND_COUNT),
            isSynthetic = true,
        )
    }

    private fun edgeHz(index: Int): Double = when {
        index <= 0 -> MIN_HZ
        index == 1 -> BASS_TOP_HZ
        index >= BAND_COUNT -> MAX_HZ
        else -> BASS_TOP_HZ * (MAX_HZ / BASS_TOP_HZ).pow(
            (index - 1).toDouble() / (BAND_COUNT - 1),
        )
    }

    private companion object {
        const val BAND_COUNT = 48
        const val NOISE_SIZE = 256
        const val MIN_HZ = 40.0
        const val BASS_TOP_HZ = 100.0
        const val MAX_HZ = 16_000.0
        const val MID_START_HZ = 250.0
        const val TREBLE_START_HZ = 4_000.0
        const val SMOOTHING = 0.22f
    }
}
