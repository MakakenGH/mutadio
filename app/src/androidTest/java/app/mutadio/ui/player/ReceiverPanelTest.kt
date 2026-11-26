package app.mutadio.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.mutadio.core.model.Accent
import app.mutadio.playback.PcmTap
import app.mutadio.ui.theme.GreenPalette
import app.mutadio.ui.theme.MutadioTheme
import app.mutadio.viz.SyntheticSpectrum
import app.mutadio.viz.VisualizerSource
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * The panel is decorative and, under reduced motion, must draw exactly one
 * static frame. No real PCM is needed: the synthetic source keeps the render
 * deterministic and makes the SYNTH path the one under test.
 */
class ReceiverPanelTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun reduced_motion_draws_one_static_decorative_frame() {
        val source = VisualizerSource(PcmTap(), SyntheticSpectrum(seed = 5))
        rule.mainClock.autoAdvance = false
        rule.setContent {
            MutadioTheme {
                Box(modifier = Modifier.size(320.dp, 200.dp)) {
                    ReceiverPanel(
                        source = source,
                        receiverId = "matrix",
                        playing = false,
                        accent = Accent.GREEN,
                        animate = false,
                    )
                }
            }
        }

        rule.waitForIdle()
        val first = awaitStableFrame()
        rule.mainClock.advanceTimeBy(2_000)
        rule.waitForIdle()
        val second = capture()

        assertTrue(
            "the receiver should draw glyphs over the surface",
            first.buffer.any { pixel -> pixel in toneColors() },
        )
        assertTrue(
            "reduced motion must not advance the receiver",
            first.buffer.contentEquals(second.buffer),
        )
        rule.onNodeWithText("SYNTH").assertDoesNotExist()
    }

    /**
     * A -> B -> A captures must be byte-identical. The static receiver grid does
     * not change during a size change; if resize() measured its advance with
     * the previous cell's letter spacing, the final A frame's glyphs would be
     * shifted or compressed relative to the first A frame.
     */
    @Test
    fun resizing_recomputes_glyph_metrics() {
        val source = VisualizerSource(PcmTap(), SyntheticSpectrum(seed = 5))
        val panelWidth = mutableStateOf(320.dp)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            MutadioTheme {
                Box(modifier = Modifier.size(panelWidth.value, 200.dp)) {
                    ReceiverPanel(
                        source = source,
                        receiverId = "spectrum",
                        playing = false,
                        accent = Accent.GREEN,
                        animate = false,
                    )
                }
            }
        }

        rule.waitForIdle()
        val wide = awaitStableFrame()
        rule.runOnIdle { panelWidth.value = 160.dp }
        rule.waitForIdle()
        val narrow = capture()
        assertTrue(
            "the narrow panel should still draw tone-coloured glyphs",
            narrow.buffer.any { pixel -> pixel in toneColors() },
        )

        rule.runOnIdle { panelWidth.value = 320.dp }
        rule.waitForIdle()
        val wideAgain = capture()
        assertTrue(
            "resizing back must reproduce the original glyph positions",
            wide.buffer.contentEquals(wideAgain.buffer),
        )
    }

    private fun capture(): PixelMap = rule.onRoot().captureToImage().toPixelMap()

    private fun toneColors(): Set<Int> = setOf(
        GreenPalette.dim.toArgb(),
        GreenPalette.mid.toArgb(),
        GreenPalette.accent.toArgb(),
        GreenPalette.bright.toArgb(),
    )

    /**
     * The first frame can legitimately be redrawn once when the activity
     * reaches RESUMED, so wait for two identical captures before proving that
     * the panel then stays still.
     */
    private fun awaitStableFrame(): PixelMap {
        var previous = capture()
        repeat(10) {
            rule.mainClock.advanceTimeBy(100)
            rule.waitForIdle()
            val next = capture()
            if (next.buffer.contentEquals(previous.buffer)) return next
            previous = next
        }
        return previous
    }
}
