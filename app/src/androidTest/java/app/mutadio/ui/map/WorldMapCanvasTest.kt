package app.mutadio.ui.map

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import app.mutadio.core.geo.MapViewport
import app.mutadio.core.geo.StationCluster
import app.mutadio.core.geo.WorldDots
import app.mutadio.core.model.Station
import app.mutadio.ui.theme.MutadioTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Gesture and hit-test coverage for the stateless dot canvas. The viewport is
 * fed back exactly as MapScreen does, so a pinch, pan and double tap all run
 * through the production projection and sampler.
 */
class WorldMapCanvasTest {

    @get:Rule
    val rule = createComposeRule()

    private val equator = station("equator", 0.0, 0.0)

    @Test
    fun tapping_a_cluster_hits_it_and_blank_space_reports_null() {
        val cluster = StationCluster(0.0, 0.0, listOf(equator))
        var tapped: StationCluster? = null
        var tapCalls = 0
        setCanvas(
            clusters = listOf(cluster),
            onTap = {
                tapCalls++
                tapped = it
            },
        )

        rule.onNodeWithTag("world-map-canvas").performTouchInput { click(center) }
        rule.mainClock.advanceTimeBy(500)
        rule.runOnIdle {
            assertEquals(1, tapCalls)
            assertSame(cluster, tapped)
        }

        tapped = null
        rule.onNodeWithTag("world-map-canvas").performTouchInput {
            click(Offset(40f, 200f))
        }
        rule.mainClock.advanceTimeBy(500)
        rule.runOnIdle {
            // The letterbox is chrome: it neither hits a cluster nor clears.
            assertEquals(1, tapCalls)
            assertNull(tapped)
        }
    }

    @Test
    fun taps_in_the_letterbox_do_not_hit_clusters_at_the_band_edge() {
        val edge = StationCluster(90.0, 0.0, listOf(station("edge", 90.0, 0.0)))
        var tapCalls = 0
        setCanvas(clusters = listOf(edge), onTap = { tapCalls++ })

        val size = rule.onNodeWithTag("world-map-canvas").fetchSemanticsNode().size
        val mapWidth = if (size.width <= size.height * 2f) size.width.toFloat() else size.height * 2f
        val mapTop = (size.height - mapWidth / 2f) / 2f

        rule.onNodeWithTag("world-map-canvas").performTouchInput {
            click(Offset(size.width / 2f, mapTop - 8f))
        }
        rule.mainClock.advanceTimeBy(500)

        rule.runOnIdle { assertEquals(0, tapCalls) }
    }

    @Test
    fun pinch_zooms_and_pan_moves_the_centre() {
        var viewport = MapViewport()
        setCanvas(clusters = emptyList(), onViewport = { viewport = it })

        rule.onNodeWithTag("world-map-canvas").performTouchInput {
            pinch(
                start0 = Offset(280f, 760f),
                end0 = Offset(180f, 760f),
                start1 = Offset(440f, 760f),
                end1 = Offset(540f, 760f),
            )
        }
        rule.waitForIdle()
        assertTrue(viewport.zoom > 1f)

        val beforePan = viewport
        rule.onNodeWithTag("world-map-canvas").performTouchInput {
            swipe(start = Offset(500f, 800f), end = Offset(220f, 800f), durationMillis = 300)
        }
        rule.waitForIdle()
        assertTrue(viewport.centerLon > beforePan.centerLon)
        assertTrue(viewport.zoom in 1f..8f)
        assertTrue(viewport.centerLat in -85f..85f)
    }

    @Test
    fun double_tap_zooms_around_the_tap() {
        var viewport = MapViewport()
        setCanvas(clusters = emptyList(), onViewport = { viewport = it })

        rule.onNodeWithTag("world-map-canvas").performTouchInput {
            doubleClick(Offset(360f, 800f))
        }
        rule.waitForIdle()

        assertEquals(2f, viewport.zoom, 1e-6f)
    }

    @Test
    fun edge_pans_clamp_latitude_and_wrap_longitude() {
        var viewport = MapViewport()
        setCanvas(clusters = emptyList(), onViewport = { viewport = it })

        repeat(3) {
            rule.onNodeWithTag("world-map-canvas").performTouchInput {
                swipe(
                    start = Offset(360f, 600f),
                    end = Offset(360f, 1400f),
                    durationMillis = 200,
                )
            }
            rule.waitForIdle()
        }

        assertTrue(viewport.centerLat <= 85f)
        assertTrue(viewport.centerLat >= -85f)
        assertTrue(viewport.centerLon in -180f..180f)
    }

    private fun setCanvas(
        clusters: List<StationCluster>,
        onTap: (StationCluster?) -> Unit = {},
        onViewport: (MapViewport) -> Unit = {},
    ) {
        val dots = WorldDots(ByteArray(720 * 360 / 8))
        rule.setContent {
            var viewport by remember { mutableStateOf(MapViewport()) }
            MutadioTheme {
                WorldMapCanvas(
                    dots = dots,
                    clusters = clusters,
                    viewport = viewport,
                    onViewportChange = {
                        viewport = it
                        onViewport(it)
                    },
                    onTapCluster = onTap,
                    modifier = Modifier.fillMaxSize(),
                )
            }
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
