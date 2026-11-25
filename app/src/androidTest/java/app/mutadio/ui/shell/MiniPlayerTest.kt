package app.mutadio.ui.shell

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.mutadio.core.model.Station
import app.mutadio.playback.PlaybackUiState
import app.mutadio.ui.theme.MutadioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MiniPlayerTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun idle_renders_nothing() {
        rule.setContent {
            MutadioTheme {
                MiniPlayerSlot(
                    state = PlaybackUiState.Idle,
                    onOpen = {},
                    onTogglePlay = {},
                )
            }
        }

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

        rule.onNodeWithText("WREK Atlanta").assertIsDisplayed()
        rule.onNodeWithText("UNITED STATES · 128 KBPS · MP3").assertIsDisplayed()
        rule.onNodeWithContentDescription("Open now playing, WREK Atlanta").performClick()
        rule.onNodeWithContentDescription("Pause").performClick()

        rule.runOnIdle {
            assertEquals(1, opens)
            assertEquals(1, toggles)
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
