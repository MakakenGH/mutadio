package app.mutadio.viz

import kotlin.math.roundToInt

/**
 * A fixed character raster shared by the five receivers.
 *
 * [levels] stores one intensity in `0..1` per cell. Callers either clamp
 * ([put]) or skip out-of-grid writes ([putSafe]); [toAscii] is the exact text
 * form used by the golden tests. The grid is Android-free and allocates only
 * the output builder and string.
 */
class GlyphGrid(
    val cols: Int = 48,
    val rows: Int = 22,
    val ramp: String = DEFAULT_RAMP,
) {

    init {
        require(cols > 0) { "cols must be positive" }
        require(rows > 0) { "rows must be positive" }
        require(ramp.length >= 2) { "ramp needs at least two levels" }
    }

    private val levels = FloatArray(cols * rows)

    fun clear() {
        levels.fill(0f)
    }

    /** Writes [level] at the nearest in-grid cell when [x] or [y] is outside. */
    fun put(x: Int, y: Int, level: Float) {
        val column = x.coerceIn(0, cols - 1)
        val row = y.coerceIn(0, rows - 1)
        levels[row * cols + column] = sanitize(level)
    }

    /** Writes [level] only when the cell is inside the grid. */
    fun putSafe(x: Int, y: Int, level: Float) {
        if (x < 0 || x >= cols || y < 0 || y >= rows) return
        levels[y * cols + x] = sanitize(level)
    }

    fun levelAt(x: Int, y: Int): Float {
        if (x < 0 || x >= cols || y < 0 || y >= rows) return 0f
        return levels[y * cols + x]
    }

    fun charAt(x: Int, y: Int): Char = ramp[indexFor(levelAt(x, y))]

    fun toAscii(): String {
        val out = StringBuilder(cols * rows + rows)
        for (y in 0 until rows) {
            if (y > 0) out.append('\n')
            val rowStart = y * cols
            for (x in 0 until cols) {
                out.append(ramp[indexFor(levels[rowStart + x])])
            }
        }
        return out.toString()
    }

    private fun sanitize(level: Float): Float =
        if (level.isFinite()) level.coerceIn(0f, 1f) else 0f

    private fun indexFor(level: Float): Int =
        (sanitize(level) * (ramp.length - 1)).roundToInt()

    companion object {
        const val DEFAULT_RAMP = " ·:-=+*#%@"
    }
}
