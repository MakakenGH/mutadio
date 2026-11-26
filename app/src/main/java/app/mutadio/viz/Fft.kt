package app.mutadio.viz

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Radix-2 FFT with a Hann window, a precomputed bit-reversal table and
 * reusable scratch. [magnitudes] allocates nothing after construction.
 *
 * Output is one-sided amplitude in the same units as the input: a windowed
 * sine of amplitude A produces roughly A at its peak bin (Hann coherent gain
 * is compensated). Bins above [out]'s length are discarded; extra slots are
 * zeroed.
 */
class Fft(private val size: Int = 1024) {

    private val binCount: Int
    private val window: FloatArray
    private val bitReversed: IntArray
    private val cosTable: FloatArray
    private val sinTable: FloatArray
    private val real: FloatArray
    private val imaginary: FloatArray

    init {
        require(size >= 2 && size and (size - 1) == 0) {
            "FFT size must be a power of two >= 2, was $size"
        }
        binCount = size / 2 + 1
        window = FloatArray(size) { index ->
            (0.5 - 0.5 * cos(2.0 * PI * index / size)).toFloat()
        }
        bitReversed = IntArray(size)
        val bits = Integer.numberOfTrailingZeros(size)
        for (index in 0 until size) {
            var value = index
            var reversed = 0
            repeat(bits) {
                reversed = (reversed shl 1) or (value and 1)
                value = value shr 1
            }
            bitReversed[index] = reversed
        }
        cosTable = FloatArray(size / 2) { index ->
            cos(2.0 * PI * index / size).toFloat()
        }
        sinTable = FloatArray(size / 2) { index ->
            -sin(2.0 * PI * index / size).toFloat()
        }
        real = FloatArray(size)
        imaginary = FloatArray(size)
    }

    fun magnitudes(input: FloatArray, out: FloatArray) {
        val copied = minOf(size, input.size)
        for (index in 0 until copied) {
            real[index] = input[index] * window[index]
            imaginary[index] = 0f
        }
        for (index in copied until size) {
            real[index] = 0f
            imaginary[index] = 0f
        }

        for (index in 0 until size) {
            val reversed = bitReversed[index]
            if (reversed > index) {
                val realValue = real[index]
                real[index] = real[reversed]
                real[reversed] = realValue
                val imaginaryValue = imaginary[index]
                imaginary[index] = imaginary[reversed]
                imaginary[reversed] = imaginaryValue
            }
        }

        var length = 2
        while (length <= size) {
            val half = length / 2
            val tableStep = size / length
            var start = 0
            while (start < size) {
                for (offset in 0 until half) {
                    val tableIndex = offset * tableStep
                    val twiddleReal = cosTable[tableIndex]
                    val twiddleImaginary = sinTable[tableIndex]
                    val even = start + offset
                    val odd = even + half
                    val oddReal = real[odd]
                    val oddImaginary = imaginary[odd]
                    val productReal = oddReal * twiddleReal - oddImaginary * twiddleImaginary
                    val productImaginary = oddReal * twiddleImaginary + oddImaginary * twiddleReal
                    real[odd] = real[even] - productReal
                    imaginary[odd] = imaginary[even] - productImaginary
                    real[even] += productReal
                    imaginary[even] += productImaginary
                }
                start += length
            }
            length = length shl 1
        }

        val written = minOf(out.size, binCount)
        val scale = 4f / size
        for (bin in 0 until written) {
            val re = real[bin]
            val im = imaginary[bin]
            out[bin] = sqrt(re * re + im * im) * scale
        }
        for (bin in written until out.size) {
            out[bin] = 0f
        }
    }
}
