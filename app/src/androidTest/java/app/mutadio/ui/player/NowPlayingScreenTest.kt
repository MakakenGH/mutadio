package app.mutadio.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import app.mutadio.core.model.Station
import app.mutadio.playback.PlaybackUiState
import app.mutadio.ui.theme.MutadioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class NowPlayingScreenTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun play_button_calls_back_and_is_described_as_pause_while_playing() {
        var toggles = 0
        setScreen(
            state = PlaybackUiState.Playing(station, "Artist — Title"),
            onTogglePlay = { toggles++ },
        )

        rule.onNodeWithContentDescription("Pause")
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.StateDescription,
                    "Playing",
                ),
            )
            .performClick()

        rule.runOnIdle {
            assertEquals(1, toggles)
        }
    }

    @Test
    fun buffering_shows_pause_with_buffering_state_and_calls_back() {
        var toggles = 0
        setScreen(
            state = PlaybackUiState.Buffering(station),
            onTogglePlay = { toggles++ },
        )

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
    fun paused_shows_play_with_paused_state() {
        setScreen(state = PlaybackUiState.Paused(station, null))

        rule.onNodeWithContentDescription("Play")
            .assertIsDisplayed()
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.StateDescription,
                    "Paused",
                ),
            )
    }

    @Test
    fun meta_line_is_exact_and_the_track_line_is_prefixed() {
        setScreen(state = PlaybackUiState.Playing(station, "Artist — Title"))

        rule.onNodeWithText("WREK Atlanta").assertIsDisplayed()
        rule.onNodeWithText("COUNTRY · 128 KBPS · MP3").assertIsDisplayed()
        rule.onNodeWithText("▸ Artist — Title").assertIsDisplayed()
    }

    @Test
    fun failed_state_shows_signal_lost_and_try_next_station_when_a_next_exists() {
        var primaryActions = 0
        setScreen(
            state = PlaybackUiState.Failed(station, station.copy(id = "next", name = "Next")),
            onTogglePlay = { primaryActions++ },
        )

        rule.onNodeWithText("SIGNAL LOST").assertIsDisplayed()
        rule.onNodeWithContentDescription("Play").assertDoesNotExist()
        rule.onNodeWithContentDescription("Play unavailable")
            .assertIsDisplayed()
            .assertIsNotEnabled()
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.StateDescription,
                    "Signal lost",
                ),
            )
        rule.onNodeWithContentDescription("Try next station").assertIsDisplayed()
        rule.onNodeWithText("TRY NEXT STATION").assertIsDisplayed().performClick()

        rule.runOnIdle {
            assertEquals(1, primaryActions)
        }
    }

    @Test
    fun failed_state_without_a_next_offers_a_truthful_stop_instead() {
        var primaryActions = 0
        setScreen(
            state = PlaybackUiState.Failed(station, null),
            onTogglePlay = { primaryActions++ },
        )

        rule.onNodeWithText("SIGNAL LOST").assertIsDisplayed()
        rule.onNodeWithText("TRY NEXT STATION").assertDoesNotExist()
        rule.onNodeWithContentDescription("Try next station").assertDoesNotExist()
        rule.onNodeWithContentDescription("Stop playback").assertIsDisplayed()
        rule.onNodeWithText("STOP").assertIsDisplayed().performClick()

        rule.runOnIdle {
            assertEquals(1, primaryActions)
        }
    }

    @Test
    fun visualizer_area_has_no_accessibility_node() {
        setScreen(
            state = PlaybackUiState.Playing(station, null),
            visualizer = { modifier ->
                Box(modifier) {
                    Text("VISUALIZER DECORATION")
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .semantics { contentDescription = "Visualizer canvas" },
                    )
                }
            },
        )

        rule.onNodeWithText("VISUALIZER DECORATION").assertDoesNotExist()
        rule.onNodeWithContentDescription("Visualizer canvas").assertDoesNotExist()
        rule.onNodeWithText("WA").assertDoesNotExist()
    }

    @Test
    fun favourite_star_reflects_state_and_calls_back() {
        var favourites = 0
        setScreen(
            state = PlaybackUiState.Playing(station, null),
            isFavourite = true,
            onToggleFavourite = { favourites++ },
        )

        rule.onNodeWithContentDescription("Favourite WREK Atlanta")
            .assertIsSelected()
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.StateDescription,
                    "Favourite",
                ),
            )
            .performClick()

        rule.runOnIdle {
            assertEquals(1, favourites)
        }
    }

    @Test
    fun receiver_label_cycles_on_tap() {
        var cycles = 0
        setScreen(
            state = PlaybackUiState.Playing(station, null),
            receiverId = "matrix",
            onNextReceiver = { cycles++ },
        )

        rule.onNodeWithText("RECEIVER / MATRIX").assertIsDisplayed()
        rule.onNodeWithContentDescription("Change receiver").performClick()

        rule.runOnIdle {
            assertEquals(1, cycles)
        }
    }

    @Test
    fun sleep_menu_forwards_minutes_and_off() {
        val calls = mutableListOf<Int?>()
        setScreen(
            state = PlaybackUiState.Playing(station, null),
            onSleep = { calls += it },
        )

        rule.onNodeWithContentDescription("Sleep timer").performClick()
        rule.onNodeWithText("15M").performClick()
        rule.onNodeWithContentDescription("Sleep timer").performClick()
        rule.onNodeWithText("OFF").performClick()

        rule.runOnIdle {
            assertEquals(listOf(15, null), calls)
        }
    }

    @Test
    fun active_sleep_timer_shows_remaining_time() {
        setScreen(
            state = PlaybackUiState.Playing(station, null),
            sleepActive = true,
            sleepRemainingMs = 900_000L,
        )

        rule.onNodeWithText("SLEEP · 15:00").assertIsDisplayed()
    }

    private fun setScreen(
        state: PlaybackUiState,
        isFavourite: Boolean = false,
        receiverId: String = "matrix",
        visualizer: @Composable (Modifier) -> Unit = {},
        onTogglePlay: () -> Unit = {},
        onToggleFavourite: () -> Unit = {},
        onSleep: (Int?) -> Unit = {},
        onNextReceiver: () -> Unit = {},
        onSpin: () -> Unit = {},
        sleepActive: Boolean = false,
        sleepRemainingMs: Long = 0L,
    ) {
        rule.setContent {
            MutadioTheme {
                NowPlayingScreen(
                    state = state,
                    isFavourite = isFavourite,
                    receiverId = receiverId,
                    visualizer = visualizer,
                    onTogglePlay = onTogglePlay,
                    onToggleFavourite = onToggleFavourite,
                    onSleep = onSleep,
                    onNextReceiver = onNextReceiver,
                    onSpin = onSpin,
                    sleepActive = sleepActive,
                    sleepRemainingMs = sleepRemainingMs,
                )
            }
        }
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
            country = "Country",
            countryCode = "ZZ",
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
