package app.mutadio.ui.shell

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.mutadio.core.model.Station
import app.mutadio.playback.PlaybackUiState
import app.mutadio.ui.theme.MutadioTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MiniPlayerTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun idle_renders_no_slot() {
        rule.setContent {
            MutadioTheme {
                MiniPlayerSlot(
                    state = PlaybackUiState.Idle,
                    onOpen = {},
                    onTogglePlay = {},
                )
            }
        }

        rule.onNodeWithTag("mini-player").assertDoesNotExist()
        rule.onNodeWithText("WREK Atlanta").assertDoesNotExist()
        rule.onNodeWithContentDescription("Play").assertDoesNotExist()
    }

    @Test
    fun playing_row_shows_station_meta_and_both_actions() {
        var opens = 0
        var toggles = 0

        rule.setContent {
            MutadioTheme {
                MiniPlayerSlot(
                    state = PlaybackUiState.Playing(station, null),
                    onOpen = { opens++ },
                    onTogglePlay = { toggles++ },
                )
            }
        }

        rule.onNodeWithTag("mini-player")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(56.dp)
        rule.onNodeWithText("WREK Atlanta").assertIsDisplayed()
        rule.onNodeWithText("UNITED STATES · 128 KBPS · MP3").assertIsDisplayed()
        rule.onNodeWithContentDescription("Open now playing, WREK Atlanta").performClick()
        rule.onNodeWithContentDescription("Pause")
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.StateDescription,
                    "Playing",
                ),
            )
            .performClick()

        rule.runOnIdle {
            assertEquals(1, opens)
            assertEquals(1, toggles)
        }
    }

    @Test
    fun buffering_shows_pause_with_buffering_state_and_calls_back() {
        var toggles = 0

        rule.setContent {
            MutadioTheme {
                MiniPlayerSlot(
                    state = PlaybackUiState.Buffering(station),
                    onOpen = {},
                    onTogglePlay = { toggles++ },
                )
            }
        }

        rule.onNodeWithContentDescription("Pause")
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.StateDescription,
                    "Buffering",
                ),
            )
            .performClick()

        rule.runOnIdle {
            assertEquals(1, toggles)
        }
    }

    @Test
    fun failed_has_no_transport_but_still_opens() {
        var opens = 0

        rule.setContent {
            MutadioTheme {
                MiniPlayerSlot(
                    state = PlaybackUiState.Failed(station, null),
                    onOpen = { opens++ },
                    onTogglePlay = {},
                )
            }
        }

        rule.onNodeWithContentDescription("Play").assertDoesNotExist()
        rule.onNodeWithContentDescription("Pause").assertDoesNotExist()
        rule.onNodeWithContentDescription("Play unavailable").assertDoesNotExist()
        rule.onNodeWithText("SIGNAL LOST").assertIsDisplayed()
        rule.onNodeWithContentDescription("Open now playing, WREK Atlanta").performClick()

        rule.runOnIdle {
            assertEquals(1, opens)
        }
    }

    @Test
    fun row_grows_at_large_font_scale_without_clipping_text() {
        var density = 1f

        rule.setContent {
            val current = LocalDensity.current
            density = current.density
            CompositionLocalProvider(
                LocalDensity provides Density(current.density, fontScale = 2f),
            ) {
                MutadioTheme {
                    MiniPlayerSlot(
                        state = PlaybackUiState.Playing(station, null),
                        onOpen = {},
                        onTogglePlay = {},
                    )
                }
            }
        }

        rule.onNodeWithTag("mini-player")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(56.dp)
        rule.onNodeWithText("WREK Atlanta").assertIsDisplayed()
        rule.onNodeWithText("UNITED STATES · 128 KBPS · MP3").assertIsDisplayed()

        val heightDp = rule.onNodeWithTag("mini-player")
            .fetchSemanticsNode()
            .size
            .height / density
        assertTrue(
            "Expected the mini player to grow beyond 56 dp at fontScale 2, was $heightDp",
            heightDp > 56f,
        )
        assertTrue(
            "Expected the mini player to stay compact instead of filling the screen, was $heightDp",
            heightDp < 100f,
        )
    }

    private companion object {
        val station = Station(
            id = "wrek",
            name = "WREK Atlanta",
            url = "https://example.com/wrek.mp3",
            resolvedUrl = null,
            homepage = null,
            faviconUrl = null,
            tags = listOf("college"),
            country = "United States",
            countryCode = "US",
            languages = listOf("english"),
            votes = 10,
            codec = "MP3",
            bitrateKbps = 128,
            isHls = false,
            lastCheckOk = true,
            clickTrend = 0,
            latitude = null,
            longitude = null,
        )
    }
}
