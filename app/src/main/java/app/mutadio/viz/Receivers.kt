package app.mutadio.viz

import kotlin.math.floor
import kotlin.random.Random

/**
 * The five receiver styles. Each one is a tiny deterministic simulation driven
 * by the current [Spectrum]; nothing here touches Android or the clock beyond
 * the `nowMs` timestamps the panel supplies.
 */
object Receivers {

    val all: List<Receiver> = listOf(
        MatrixReceiver,
        StarfieldReceiver,
        TunnelReceiver,
        SkylineReceiver,
        SpectrumReceiver,
    )

    fun byId(id: String): Receiver =
        all.firstOrNull { it.id == id } ?: all.first()
}

private const val COLS = 48
private const val ROWS = 22
private const val MAX_DELTA_SECONDS = 0.1f

// StrictMath keeps the golden ASCII stable across JVM/Android libm variants.
private fun sinStrict(value: Float): Float =
    java.lang.StrictMath.sin(value.toDouble()).toFloat()

private fun cosStrict(value: Float): Float =
    java.lang.StrictMath.cos(value.toDouble()).toFloat()

private fun atan2Strict(y: Float, x: Float): Float =
    java.lang.StrictMath.atan2(y.toDouble(), x.toDouble()).toFloat()

private fun sqrtStrict(value: Float): Float =
    java.lang.StrictMath.sqrt(value.toDouble()).toFloat()

private fun deltaSeconds(lastMs: Long, nowMs: Long): Float {
    if (lastMs < 0L) return 0f
    return ((nowMs - lastMs).coerceAtLeast(0L) / 1_000f)
        .coerceAtMost(MAX_DELTA_SECONDS)
}

/** Shared by receivers whose animation phase runs on accumulated frame time. */
private class ReceiverClock {
    var lastMs = -1L
        private set
    var seconds = 0f
        private set

    fun advance(nowMs: Long): Float {
        val delta = deltaSeconds(lastMs, nowMs)
        lastMs = nowMs
        seconds += delta
        return delta
    }

    fun reset() {
        lastMs = -1L
        seconds = 0f
    }
}

/**
 * Green falling code: each column has a bright head and a short trail. Speed
 * follows overall energy; treble keeps the head at the top of the brightness
 * range. Trail length and phase are seeded.
 */
private object MatrixReceiver : Receiver {

    override val id = "matrix"
    override val label = "MATRIX"

    private val head = FloatArray(COLS)
    private val speed = FloatArray(COLS)
    private val trail = IntArray(COLS)
    private val clock = ReceiverClock()

    override fun reset(seed: Long) {
        val random = Random(seed)
        for (column in 0 until COLS) {
            head[column] = random.nextFloat() * ROWS
            speed[column] = 0.7f + random.nextFloat() * 0.6f
            trail[column] = 4 + random.nextInt(7)
        }
        clock.reset()
    }

    override fun frame(grid: GlyphGrid, spectrum: Spectrum, nowMs: Long) {
        grid.clear()
        val delta = clock.advance(nowMs)
        val baseSpeed = 3f + spectrum.energy * 15f
        // Treble moves the head across the visible ramp: '+' at quiet highs,
        // '#'/'*' in the middle and a bright '@' at the top.
        val headLevel = (0.60f + 0.40f * spectrum.treble).coerceIn(0f, 1f)
        val columns = grid.cols.coerceAtMost(COLS)

        for (column in 0 until columns) {
            head[column] += baseSpeed * speed[column] * delta
            val loop = (grid.rows + trail[column]).toFloat()
            while (head[column] >= loop) head[column] -= loop

            val headRow = head[column].toInt()
            for (distance in 0 until trail[column]) {
                val level = when {
                    distance == 0 -> headLevel
                    distance <= 2 -> 7f / 9f
                    distance <= 5 -> 6f / 9f
                    else -> 5f / 9f
                }
                grid.putSafe(column, headRow - distance, level)
            }
        }
    }
}

/**
 * One hundred and twenty stars in three depth layers, flying outward from the
 * centre. Bass changes the radial speed; the near layer is bright and the far
 * layer stays dim.
 */
private object StarfieldReceiver : Receiver {

    override val id = "starfield"
    override val label = "STARFIELD"

    private val angle = FloatArray(STAR_COUNT)
    private val radius = FloatArray(STAR_COUNT)
    private val depth = IntArray(STAR_COUNT) { it % 3 }
    private val jitter = FloatArray(STAR_COUNT)
    private val clock = ReceiverClock()

    override fun reset(seed: Long) {
        val random = Random(seed)
        for (star in 0 until STAR_COUNT) {
            angle[star] = random.nextFloat() * TWO_PI
            radius[star] = 0.03f + random.nextFloat() * 0.97f
            jitter[star] = 0.8f + random.nextFloat() * 0.4f
        }
        clock.reset()
    }

    override fun frame(grid: GlyphGrid, spectrum: Spectrum, nowMs: Long) {
        grid.clear()
        val delta = clock.advance(nowMs)
        val speed = 0.12f + spectrum.bass * 0.9f
        val centreX = (grid.cols - 1) / 2f
        val centreY = (grid.rows - 1) / 2f

        for (star in 0 until STAR_COUNT) {
            val layer = depth[star]
            radius[star] += speed * LAYER_SPEED[layer] * jitter[star] * delta
            if (radius[star] > 1.12f) radius[star] -= 1.1f

            val distance = radius[star]
            val x = (centreX + cosStrict(angle[star]) * distance * centreX)
                .toInt()
            val y = (centreY + sinStrict(angle[star]) * distance * centreY)
                .toInt()
            val fade = 0.55f + 0.45f * distance
            val level = (LAYER_LEVEL[layer] * fade).coerceIn(0f, 1f)
            grid.putSafe(x, y, level)
        }
    }

    private const val STAR_COUNT = 120
    private const val TWO_PI = 6.2831855f
    private val LAYER_SPEED = floatArrayOf(0.55f, 1f, 1.75f)
    private val LAYER_LEVEL = floatArrayOf(0.28f, 0.55f, 0.82f)
}

/**
 * Concentric rings pushed outward by a clock and pulsed by bass. Treble bends
 * each ring into a slow three-lobed wobble, so the tunnel breathes with the
 * music instead of just spinning.
 */
private object TunnelReceiver : Receiver {

    override val id = "tunnel"
    override val label = "TUNNEL"

    private var phase = 0f
    private val clock = ReceiverClock()
    private var cachedCols = -1
    private var cachedRows = -1
    private var distance = FloatArray(0)
    private var sin3 = FloatArray(0)
    private var cos3 = FloatArray(0)

    override fun reset(seed: Long) {
        phase = ((seed % 997L).toFloat() / 997f) * TWO_PI
        clock.reset()
    }

    override fun frame(grid: GlyphGrid, spectrum: Spectrum, nowMs: Long) {
        grid.clear()
        clock.advance(nowMs)
        ensureGeometry(grid.cols, grid.rows)

        val pulse = spectrum.bass * 0.10f
        val wobbleDepth = spectrum.treble * 0.12f
        val outward = (clock.seconds * RING_SPEED + pulse) / RING_SPACING
        val phaseSin = sinStrict(clock.seconds * 1.1f + phase)
        val phaseCos = cosStrict(clock.seconds * 1.1f + phase)
        var index = 0

        for (row in 0 until grid.rows) {
            for (column in 0 until grid.cols) {
                // sin(3a + t) expanded with precomputed sin/cos(3a), so a
                // frame costs two trig calls instead of one per cell.
                val wobble = wobbleDepth * (sin3[index] * phaseCos + cos3[index] * phaseSin)
                val radius = distance[index] + wobble - outward
                index += 1

                val ring = floor(radius)
                if (radius - ring >= RING_WIDTH) continue
                val level = when (ring.toInt().mod(3)) {
                    0 -> 4f / 9f
                    1 -> 5f / 9f
                    else -> 3f / 9f
                }
                grid.putSafe(column, row, level)
            }
        }
    }

    private fun ensureGeometry(cols: Int, rows: Int) {
        if (cols == cachedCols && rows == cachedRows) return
        cachedCols = cols
        cachedRows = rows

        val centreX = (cols - 1) / 2f
        val centreY = (rows - 1) / 2f
        val safeX = centreX.coerceAtLeast(1f)
        val safeY = centreY.coerceAtLeast(1f)
        distance = FloatArray(cols * rows)
        sin3 = FloatArray(cols * rows)
        cos3 = FloatArray(cols * rows)

        var index = 0
        for (row in 0 until rows) {
            for (column in 0 until cols) {
                val nx = (column - centreX) / safeX
                val ny = (row - centreY) / safeY
                distance[index] = sqrtStrict(nx * nx + ny * ny) / RING_SPACING
                val angle3 = atan2Strict(ny, nx) * 3f
                sin3[index] = sinStrict(angle3) / RING_SPACING
                cos3[index] = cosStrict(angle3) / RING_SPACING
                index += 1
            }
        }
    }

    private const val RING_SPEED = 0.16f
    private const val RING_SPACING = 0.16f
    private const val RING_WIDTH = 0.34f
    private const val TWO_PI = 6.2831855f
}

/**
 * A procedural skyline across the bottom eight rows. Window lights sample the
 * mid bands and blink on a deterministic 2 Hz bucket; the whole skyline drifts
 * sideways faster as energy rises.
 */
private object SkylineReceiver : Receiver {

    override val id = "skyline"
    override val label = "SKYLINE"

    private val heights = IntArray(COLS)
    private val phase = IntArray(COLS)
    private val clock = ReceiverClock()

    override fun reset(seed: Long) {
        val random = Random(seed)
        for (column in 0 until COLS) {
            heights[column] = if (random.nextInt(7) == 0) 0 else 2 + random.nextInt(7)
            phase[column] = random.nextInt(4)
        }
        clock.reset()
    }

    override fun frame(grid: GlyphGrid, spectrum: Spectrum, nowMs: Long) {
        grid.clear()
        clock.advance(nowMs)
        val offset = (clock.seconds * (0.4f + spectrum.energy * 1.8f)).toInt()
        val columns = grid.cols.coerceAtMost(COLS)
        val buildingLevel = 0.30f + 0.05f * spectrum.energy
        val blink = (clock.seconds * 2f).toInt()
        val bands = spectrum.bands

        for (column in 0 until columns) {
            val sourceColumn = (column + offset).mod(COLS)
            val height = heights[sourceColumn]
            if (height <= 0) continue
            val top = grid.rows - height

            for (row in top.coerceAtLeast(0) until grid.rows) {
                val localRow = row - top
                val window = localRow > 0 &&
                    localRow < height - 1 &&
                    (sourceColumn + localRow * 3) % 4 == phase[sourceColumn]
                if (!window) {
                    grid.putSafe(column, row, buildingLevel)
                    continue
                }

                val on = (sourceColumn * 31 + row * 17 + blink * 7) % 5 != 0
                if (!on) {
                    grid.putSafe(column, row, buildingLevel)
                    continue
                }
                if (bands.isEmpty()) {
                    grid.putSafe(column, row, buildingLevel)
                    continue
                }
                val band = 8 + (sourceColumn * 17 + row * 7) % 24
                val windowLevel = 0.35f + 0.6f * bands[band]
                grid.putSafe(column, row, windowLevel.coerceIn(0f, 1f))
            }
        }
    }
}

/**
 * The direct spectrum: 48 bars, a falling peak cap per bar, and a faint
 * mirrored reflection in the bottom four rows. Peaks drop at exactly two cells
 * per second.
 */
private object SpectrumReceiver : Receiver {

    override val id = "spectrum"
    override val label = "SPECTRUM"

    private val peaks = FloatArray(COLS)
    private val clock = ReceiverClock()

    override fun reset(seed: Long) {
        peaks.fill(0f)
        clock.reset()
    }

    override fun frame(grid: GlyphGrid, spectrum: Spectrum, nowMs: Long) {
        grid.clear()
        val delta = clock.advance(nowMs)
        if (spectrum.bands.isEmpty()) return
        val reflectionRows = minOf(REFLECTION_ROWS, grid.rows / 3)
        val baseline = (grid.rows - reflectionRows - 1).coerceAtLeast(0)
        val mainRows = baseline + 1
        val columns = grid.cols.coerceAtMost(COLS)

        for (column in 0 until columns) {
            val band = (column.toLong() * spectrum.bands.size / grid.cols)
                .toInt()
                .coerceIn(0, spectrum.bands.lastIndex)
            val level = spectrum.bands[band].coerceIn(0f, 1f)
            val height = level * mainRows

            if (height >= peaks[column]) {
                peaks[column] = height
            } else {
                peaks[column] = (peaks[column] - PEAK_FALL_CELLS_PER_SECOND * delta)
                    .coerceAtLeast(0f)
            }

            for (row in 0..baseline) {
                val fromBottom = baseline - row
                if (fromBottom >= height) continue
                grid.putSafe(column, row, level)
            }

            val peakRow = (baseline - peaks[column].toInt()).coerceAtLeast(0)
            if (peaks[column] > 0.05f) {
                grid.putSafe(column, peakRow, 8f / 9f)
            }

            for (mirror in 1..reflectionRows) {
                if (mirror - 1 >= height) continue
                val fade = 1f - (mirror - 1).toFloat() / reflectionRows
                grid.putSafe(column, baseline + mirror, level * 0.30f * fade)
            }
        }
    }

    private const val REFLECTION_ROWS = 4
    private const val PEAK_FALL_CELLS_PER_SECOND = 2f
}
