package app.mutadio.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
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
        val second = rule.onRoot().captureToImage().toPixelMap()

        val tones = setOf(
            GreenPalette.dim.toArgb(),
            GreenPalette.mid.toArgb(),
            GreenPalette.accent.toArgb(),
            GreenPalette.bright.toArgb(),
        )
        assertTrue(
            "the receiver should draw glyphs over the surface",
            first.buffer.any { pixel -> pixel in tones },
        )
        assertTrue(
            "reduced motion must not advance the receiver",
            first.buffer.contentEquals(second.buffer),
        )
        rule.onNodeWithText("SYNTH").assertDoesNotExist()
    }

    /**
     * The first frame can legitimately be redrawn once when the activity
     * reaches RESUMED, so wait for two identical captures before proving that
     * the panel then stays still.
     */
    private fun awaitStableFrame(): PixelMap {
        var previous = rule.onRoot().captureToImage().toPixelMap()
        repeat(10) {
            rule.mainClock.advanceTimeBy(100)
            rule.waitForIdle()
            val next = rule.onRoot().captureToImage().toPixelMap()
            if (next.buffer.contentEquals(previous.buffer)) return next
            previous = next
        }
        return previous
    }
}
