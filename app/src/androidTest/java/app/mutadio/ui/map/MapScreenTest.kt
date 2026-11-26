package app.mutadio.ui.map

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.mutadio.core.geo.StationCluster
import app.mutadio.core.geo.WorldDots
import app.mutadio.core.model.Station
import app.mutadio.ui.theme.MutadioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Binding tests for the stateless map screen: inset chrome, empty state and sheet. */
class MapScreenTest {

    @get:Rule
    val rule = createComposeRule()

    private val dots = WorldDots(ByteArray(720 * 360 / 8))

    @Test
    fun loading_is_requested_once_and_close_reports_back() {
        var loads = 0
        var closed = 0

        rule.setContent {
            MutadioTheme {
                MapScreen(
                    state = MapUiState(loading = false),
                    dots = dots,
                    onLoad = { loads++ },
                    onViewportChange = {},
                    onSelect = { _, _ -> },
                    onClearSelection = {},
                    onOpenStation = { _, _ -> },
                    onClose = { closed++ },
                )
            }
        }
        rule.waitForIdle()

        assertEquals(1, loads)
        rule.onNodeWithText("NO GEO SIGNALS").assertIsDisplayed()
        rule.onNodeWithContentDescription("Close map").assertIsDisplayed().performClick()
        assertEquals(1, closed)
    }

    @Test
    fun cached_state_shows_the_offline_badge() {
        rule.setContent {
            MutadioTheme {
                MapScreen(
                    state = MapUiState(loading = false, fromCache = true),
                    dots = dots,
                    onLoad = {},
                    onViewportChange = {},
                    onSelect = { _, _ -> },
                    onClearSelection = {},
                    onOpenStation = { _, _ -> },
                    onClose = {},
                )
            }
        }

        rule.onNodeWithText("DIRECTORY UNREACHABLE · SHOWING CACHED").assertIsDisplayed()
    }

    @Test
    fun selected_cluster_opens_a_sorted_sheet_and_tunes_with_the_cluster_queue() {
        val near = station("near", 48.0, 13.0)
        val far = station("far", 49.0, 14.0)
        val cluster = StationCluster(48.0, 13.0, listOf(far, near))
        var tuned: Station? = null
        var queue: List<Station>? = null

        rule.setContent {
            MutadioTheme {
                MapScreen(
                    state = MapUiState(
                        stations = listOf(near, far),
                        clusters = listOf(cluster),
                        loading = false,
                        selected = cluster,
                    ),
                    dots = dots,
                    onLoad = {},
                    onViewportChange = {},
                    onSelect = { _, _ -> },
                    onClearSelection = {},
                    onOpenStation = { station, stations ->
                        tuned = station
                        queue = stations
                    },
                    onClose = {},
                )
            }
        }
        rule.waitForIdle()

        rule.onNodeWithText("48.0°N 13.0°E · 2 STATIONS").assertIsDisplayed()
        rule.onNodeWithContentDescription("Play Station near, 0.0 KM from the cell centre")
            .assertIsDisplayed()
            .performClick()

        rule.runOnIdle {
            assertEquals(near, tuned)
            assertEquals(listOf(far, near), queue)
        }
    }

    private fun station(id: String, lat: Double, lon: Double): Station = Station(
        id = id,
        name = "Station $id",
        url = "https://stream.example/$id",
        resolvedUrl = null,
        homepage = null,
        faviconUrl = null,
        tags = emptyList(),
        country = "Germany",
        countryCode = "DE",
        languages = listOf("german"),
        votes = 1,
        codec = "MP3",
        bitrateKbps = 128,
        isHls = false,
        lastCheckOk = true,
        clickTrend = 0,
        latitude = lat,
        longitude = lon,
    )
}
