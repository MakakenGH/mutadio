package app.mutadio.ui.shell

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import app.mutadio.playback.PcmTap
import app.mutadio.ui.theme.MutadioTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The 56 dp wordmark bar must stay 56 dp at 1.0 and grow when text scales. */
class WordmarkBarTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun bar_is_56_dp_at_default_scale() {
        var density = 1f

        rule.setContent {
            val current = LocalDensity.current
            density = current.density
            MutadioTheme {
                WordmarkBar(tap = PcmTap(), onOpenSettings = {})
            }
        }

        rule.onNodeWithText("MUTADIO").assertIsDisplayed()
        rule.onNodeWithText("SET").assertIsDisplayed()
        val heightDp = rule.onNodeWithTag("wordmark-bar")
            .fetchSemanticsNode()
            .size
            .height / density
        assertEquals(56f, heightDp, 0.5f)
    }

    @Test
    fun bar_grows_at_font_scale_two() {
        var density = 1f

        rule.setContent {
            val current = LocalDensity.current
            density = current.density
            CompositionLocalProvider(
                LocalDensity provides Density(current.density, fontScale = 2f),
            ) {
                MutadioTheme {
                    WordmarkBar(tap = PcmTap(), onOpenSettings = {})
                }
            }
        }

        rule.onNodeWithText("MUTADIO").assertIsDisplayed()
        rule.onNodeWithText("SET").assertIsDisplayed()
        val heightDp = rule.onNodeWithTag("wordmark-bar")
            .fetchSemanticsNode()
            .size
            .height / density
        val textDp = rule.onNodeWithText("MUTADIO")
            .fetchSemanticsNode()
            .size
            .height / density
        assertTrue(
            "Expected the wordmark bar to grow beyond 56 dp at fontScale 2, " +
                "was bar=$heightDp text=$textDp",
            heightDp > 56f,
        )
    }
}
