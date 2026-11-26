package app.mutadio.ui.explore

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import app.mutadio.core.explore.HomeFeed
import app.mutadio.core.geo.WorldDots
import app.mutadio.core.model.Station
import app.mutadio.core.model.StationFilters
import app.mutadio.core.net.CountryOption
import app.mutadio.ui.theme.MutadioTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test

class ExploreScreenTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun typing_a_query_calls_back() {
        var lastQuery: String? = null

        setExplore(onQueryChange = { lastQuery = it })

        rule.onNodeWithTag("search-field").performTextInput("jazz")
        rule.runOnIdle {
            assertEquals("jazz", lastQuery)
        }
    }

    @Test
    fun station_row_shows_name_and_meta_and_star_calls_back() {
        var toggled: Station? = null
        val station = fixtureStation()

        setExplore(
            initial = fixtureState().copy(
                home = HomeFeed(
                    trending = listOf(station),
                    loved = emptyList(),
                    quality = emptyList(),
                    verified = emptyList(),
                    fromCache = false,
                ),
            ),
            onToggleFavourite = { toggled = it },
        )

        rule.onNodeWithText("WREK Atlanta").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("UNITED STATES · 128 KBPS · MP3").performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription("Favourite WREK Atlanta").performClick()

        rule.runOnIdle {
            assertEquals(station, toggled)
        }
    }

    @Test
    fun favourite_station_shows_filled_star_and_state_description() {
        var toggled: Station? = null
        val station = fixtureStation()

        setExplore(
            initial = fixtureState().copy(
                home = HomeFeed(
                    trending = listOf(station),
                    loved = emptyList(),
                    quality = emptyList(),
                    verified = emptyList(),
                    fromCache = false,
                ),
            ),
            onToggleFavourite = { toggled = it },
            favouriteIds = setOf(station.id),
        )

        rule.onNodeWithContentDescription("Favourite WREK Atlanta")
            .performScrollTo()
            .assertIsSelected()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Favourite"))
            .performClick()

        rule.runOnIdle {
            assertEquals(station, toggled)
        }
    }

    @Test
    fun offline_badge_is_hidden_for_live_results() {
        setExplore(initial = fixtureState(fromCache = false))

        rule.onNodeWithText("DIRECTORY UNREACHABLE · SHOWING CACHED").assertDoesNotExist()
    }

    @Test
    fun offline_badge_is_visible_for_cached_results() {
        setExplore(initial = fixtureState(fromCache = true))

        rule.onNodeWithText("DIRECTORY UNREACHABLE · SHOWING CACHED").assertIsDisplayed()
    }

    @Test
    fun filter_sheet_toggles_https_and_applies() {
        var applied: StationFilters? = null

        setExplore(
            initial = fixtureState().copy(
                filters = StationFilters(httpsOnly = true),
            ),
            onApplyFilters = { applied = it },
        )

        rule.onNodeWithTag("open-filters").performClick()
        rule.onNodeWithText("HTTPS ONLY").assertIsDisplayed()
        rule.onNodeWithTag("filter-https").performClick()
        rule.onNodeWithTag("filter-apply").performClick()

        rule.runOnIdle {
            assertNotNull(applied)
            assertFalse(applied!!.httpsOnly)
        }
    }

    @Test
    fun filter_sheet_uses_the_shared_bitrate_stops_and_marks_the_selection() {
        var applied: StationFilters? = null

        setExplore(
            initial = fixtureState().copy(filters = StationFilters()),
            onApplyFilters = { applied = it },
        )

        rule.onNodeWithTag("open-filters").performClick()
        rule.onNodeWithTag("filter-bitrate-0").assertIsSelected()
        rule.onNodeWithTag("filter-bitrate-96").assertIsDisplayed()
        rule.onNodeWithText("64").assertDoesNotExist()

        rule.onNodeWithTag("filter-bitrate-96").performClick().assertIsSelected()
        rule.onNodeWithTag("filter-apply").performClick()

        rule.runOnIdle {
            assertEquals(96, applied?.minBitrateKbps)
        }
    }

    @Test
    fun country_picker_applies_through_the_filters_callback() {
        var applied: StationFilters? = null

        setExplore(
            initial = fixtureState().copy(
                countries = listOf(CountryOption("DE", "Germany", 120)),
            ),
            onApplyFilters = { applied = it },
        )

        rule.onNodeWithTag("picker-country").performClick()
        rule.onNodeWithText("GERMANY · 120").performClick()

        rule.runOnIdle {
            assertEquals("DE", applied?.countryCode)
        }
    }

    @Test
    fun empty_search_shows_no_stations_match() {
        setExplore(
            initial = fixtureState().copy(query = "nothing"),
        )

        rule.onNodeWithText("NO STATIONS MATCH").performScrollTo().assertIsDisplayed()
    }

    private fun setExplore(
        initial: ExploreUiState = fixtureState(),
        onQueryChange: (String) -> Unit = {},
        onToggleFavourite: (Station) -> Unit = {},
        onApplyFilters: (StationFilters) -> Unit = {},
        favouriteIds: Set<String> = emptySet(),
    ) {
        rule.setContent {
            var state by remember { mutableStateOf(initial) }
            MutadioTheme {
                ExploreScreen(
                    state = state,
                    onQueryChange = {
                        onQueryChange(it)
                        state = state.copy(query = it)
                    },
                    onOpenStation = {},
                    onToggleFavourite = onToggleFavourite,
                    onOpenMap = {},
                    onOpenFilters = { state = state.copy(showFilters = true) },
                    onCloseFilters = { state = state.copy(showFilters = false) },
                    onApplyFilters = {
                        onApplyFilters(it)
                        state = state.copy(filters = it, showFilters = false)
                    },
                    onSpin = {},
                    worldDots = WorldDots(ByteArray(720 * 360 / 8)),
                    favouriteIds = favouriteIds,
                )
            }
        }
    }

    private fun fixtureState(fromCache: Boolean = false): ExploreUiState = ExploreUiState(
        filters = StationFilters(),
        home = HomeFeed(
            trending = listOf(fixtureStation()),
            loved = emptyList(),
            quality = emptyList(),
            verified = emptyList(),
            fromCache = fromCache,
        ),
        fromCache = fromCache,
    )

    private fun fixtureStation(): Station = Station(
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
