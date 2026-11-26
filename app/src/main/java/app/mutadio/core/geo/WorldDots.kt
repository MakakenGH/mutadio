package app.mutadio.core.geo

/**
 * The baked half-degree land bitmap. [bits] is row-major from north to south,
 * least-significant bit first; a set bit is land. Parse failures throw
 * [IllegalArgumentException] so a corrupt asset is caught rather than drawn as
 * a blank world.
 */
class WorldDots(
    private val bits: ByteArray,
    val width: Int = DEFAULT_WIDTH,
    val height: Int = DEFAULT_HEIGHT,
) {

    init {
        require(width in 1..MAX_DIMENSION && height in 1..MAX_DIMENSION) {
            "world dots: invalid $width x $height dimensions"
        }
        require(bits.size >= (width.toLong() * height + 7L) / 8L) {
            "world dots: payload too short for $width x $height"
        }
    }

    fun isLand(x: Int, y: Int): Boolean {
        if (x !in 0 until width || y !in 0 until height) return false
        val index = y * width + x
        return (bits[index / 8].toInt() and (1 shl (index % 8))) != 0
    }

    fun dotCount(): Int {
        var count = 0
        var remaining = width * height
        var byteIndex = 0
        while (remaining >= 8) {
            count += Integer.bitCount(bits[byteIndex].toInt() and 0xff)
            byteIndex++
            remaining -= 8
        }
        if (remaining > 0) {
            count += Integer.bitCount(
                bits[byteIndex].toInt() and ((1 shl remaining) - 1),
            )
        }
        return count
    }

    companion object {
        const val DEFAULT_WIDTH = 720
        const val DEFAULT_HEIGHT = 360

        private const val MAX_DIMENSION = 8192
        private val MAGIC = byteArrayOf(0x4d, 0x57, 0x44, 0x31) // "MWD1"

        fun parse(bytes: ByteArray): WorldDots {
            require(bytes.size >= 8) { "world dots: truncated header" }
            for (index in MAGIC.indices) {
                require(bytes[index] == MAGIC[index]) { "world dots: bad magic" }
            }
            val width = (bytes[4].toInt() and 0xff) or
                ((bytes[5].toInt() and 0xff) shl 8)
            val height = (bytes[6].toInt() and 0xff) or
                ((bytes[7].toInt() and 0xff) shl 8)
            require(width in 1..MAX_DIMENSION && height in 1..MAX_DIMENSION) {
                "world dots: invalid $width x $height dimensions"
            }
            val payloadBytes = ((width.toLong() * height + 7L) / 8L).toInt()
            require(bytes.size >= 8 + payloadBytes) { "world dots: truncated payload" }
            return WorldDots(
                bits = bytes.copyOfRange(8, 8 + payloadBytes),
                width = width,
                height = height,
            )
        }
    }
}
