package app.mutadio.ui.player

import android.graphics.Paint
import android.graphics.Typeface
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.mutadio.R
import app.mutadio.core.model.Accent
import app.mutadio.ui.theme.AccentPalette
import app.mutadio.ui.theme.LocalMutadioPalette
import app.mutadio.ui.theme.MutadioType
import app.mutadio.viz.GlyphGrid
import app.mutadio.viz.Receivers
import app.mutadio.viz.VisualizerSource
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The NOW receiver: a 48 x 22 glyph grid driven by the real spectrum, drawn on
 * a surface with a 1 dp line border.
 *
 * The visualizer is decorative for TalkBack. It animates at most 30 fps with
 * `withFrameNanos`, never runs below RESUMED, and draws a single static frame
 * when [animate] is false (reduced motion). While [VisualizerSource] reports a
 * synthetic frame, a small `SYNTH` label keeps the fallback honest.
 *
 * [accent] is passed by the shell so a palette change is visible as a
 * recomposition key; the actual colours come from [LocalMutadioPalette].
 */
@Composable
fun ReceiverPanel(
    source: VisualizerSource,
    receiverId: String,
    playing: Boolean,
    accent: Accent,
    animate: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMutadioPalette.current
    val context = LocalContext.current
    val receiver = remember(receiverId) { Receivers.byId(receiverId) }
    val grid = remember { GlyphGrid() }
    val typeface = remember(context) {
        ResourcesCompat.getFont(context, R.font.jetbrains_mono_regular)
            ?: Typeface.MONOSPACE
    }
    val paints = remember(accent, palette, typeface) { GlyphPaints(typeface, palette) }
    val toneRows = remember(grid) { Array(TONE_COUNT) { CharArray(grid.cols) } }
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow
        .collectAsState()
    val resumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)

    var frameVersion by remember { mutableIntStateOf(0) }
    var synthetic by remember { mutableStateOf(false) }

    LaunchedEffect(receiver) {
        receiver.reset(RECEIVER_SEED)
        frameVersion++
    }

    LaunchedEffect(source, receiver, playing, animate, resumed) {
        fun drawFrame() {
            val nowMs = SystemClock.elapsedRealtime()
            val spectrum = source.spectrum(nowMs, playing)
            synthetic = spectrum.isSynthetic
            receiver.frame(grid, spectrum, nowMs)
            frameVersion++
        }

        if (!animate) {
            drawFrame()
            return@LaunchedEffect
        }
        if (!resumed) return@LaunchedEffect

        var lastDrawnNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                if (
                    lastDrawnNanos == 0L ||
                    nanos - lastDrawnNanos >= FRAME_INTERVAL_NANOS
                ) {
                    lastDrawnNanos = nanos
                    drawFrame()
                }
            }
        }
    }

    Box(
        modifier = modifier
            .background(palette.surface)
            .border(width = 1.dp, color = palette.line)
            .clearAndSetSemantics { },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Reading the tick makes this draw phase observe every new frame
            // without recomposing the rest of the screen.
            @Suppress("UNUSED_EXPRESSION")
            frameVersion

            val cell = min(
                size.width / grid.cols.toFloat(),
                size.height / grid.rows.toFloat(),
            )
            if (cell <= 0f) return@Canvas

            val gridWidth = cell * grid.cols
            val gridHeight = cell * grid.rows
            val offsetX = (size.width - gridWidth) / 2f
            val offsetY = (size.height - gridHeight) / 2f
            paints.resize(cell)

            val metrics = paints.bright.fontMetrics
            val baselineOffset =
                (cell - (metrics.descent - metrics.ascent)) / 2f - metrics.ascent
            val canvas = drawContext.canvas.nativeCanvas
            val rowTextX = offsetX + paints.glyphInset

            // Batch by tone and row: four monospace text runs per row instead
            // of one drawText per glyph. Spaces keep every glyph in its cell and
            // the paint's letter spacing makes the advance exactly one cell.
            for (row in 0 until grid.rows) {
                val dim = toneRows[TONE_DIM]
                val mid = toneRows[TONE_MID]
                val accent = toneRows[TONE_ACCENT]
                val bright = toneRows[TONE_BRIGHT]
                dim.fill(' ')
                mid.fill(' ')
                accent.fill(' ')
                bright.fill(' ')
                var hasDim = false
                var hasMid = false
                var hasAccent = false
                var hasBright = false

                for (column in 0 until grid.cols) {
                    val level = grid.levelAt(column, row)
                    if (level <= 0f) continue
                    val index = (level * (grid.ramp.length - 1))
                        .roundToInt()
                        .coerceIn(0, grid.ramp.lastIndex)
                    if (index == 0) continue
                    val glyph = grid.ramp[index]
                    when (toneFor(index, level)) {
                        TONE_DIM -> {
                            dim[column] = glyph
                            hasDim = true
                        }

                        TONE_MID -> {
                            mid[column] = glyph
                            hasMid = true
                        }

                        TONE_ACCENT -> {
                            accent[column] = glyph
                            hasAccent = true
                        }

                        else -> {
                            bright[column] = glyph
                            hasBright = true
                        }
                    }
                }

                val baseline = offsetY + row * cell + baselineOffset
                if (hasDim) {
                    canvas.drawText(dim, 0, grid.cols, rowTextX, baseline, paints.dim)
                }
                if (hasMid) {
                    canvas.drawText(mid, 0, grid.cols, rowTextX, baseline, paints.mid)
                }
                if (hasAccent) {
                    canvas.drawText(accent, 0, grid.cols, rowTextX, baseline, paints.accent)
                }
                if (hasBright) {
                    canvas.drawText(bright, 0, grid.cols, rowTextX, baseline, paints.bright)
                }
            }
        }

        if (synthetic) {
            Text(
                text = "SYNTH",
                style = MutadioType.micro,
                color = palette.warning,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp),
            )
        }
    }
}

/**
 * Four phosphor tone paints created once per palette. The glyph ramp's top two
 * steps are bright; the next two accent; the middle band mid; and the faint
 * tail dim.
 */
private class GlyphPaints(
    typeface: Typeface,
    palette: AccentPalette,
) {
    val dim = tonePaint(typeface, palette.dim)
    val mid = tonePaint(typeface, palette.mid)
    val accent = tonePaint(typeface, palette.accent)
    val bright = tonePaint(typeface, palette.bright)

    var glyphInset = 0f
        private set

    private var lastCell = -1f

    fun resize(cell: Float) {
        if (cell == lastCell) return
        lastCell = cell

        val textSize = cell * 1.05f
        dim.textSize = textSize
        mid.textSize = textSize
        accent.textSize = textSize
        bright.textSize = textSize

        // A monospace glyph is narrower than its cell. Extra letter spacing
        // advances each character by exactly one cell, and the inset centres
        // the glyph inside that cell.
        val advance = bright.measureText("M")
        val extra = (cell - advance).coerceAtLeast(0f)
        val spacing = if (textSize > 0f) extra / textSize else 0f
        dim.letterSpacing = spacing
        mid.letterSpacing = spacing
        accent.letterSpacing = spacing
        bright.letterSpacing = spacing
        glyphInset = extra / 2f
    }

    private fun tonePaint(typeface: Typeface, color: Color): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            this.color = color.toArgb()
            textAlign = Paint.Align.LEFT
            isSubpixelText = true
        }
}

private fun toneFor(index: Int, level: Float): Int = when {
    index >= 8 -> if (level >= 0.97f) TONE_BRIGHT else TONE_ACCENT
    index >= 6 -> TONE_ACCENT
    index >= 3 -> TONE_MID
    else -> TONE_DIM
}

private const val TONE_DIM = 0
private const val TONE_MID = 1
private const val TONE_ACCENT = 2
private const val TONE_BRIGHT = 3
private const val TONE_COUNT = 4

private const val RECEIVER_SEED = 9_731L

// Just under two 60 Hz vsyncs: exact 33.333 ms arithmetic can round one
// nanosecond short and silently fall to every third frame (20 fps).
private const val FRAME_INTERVAL_NANOS = 33_000_000L
