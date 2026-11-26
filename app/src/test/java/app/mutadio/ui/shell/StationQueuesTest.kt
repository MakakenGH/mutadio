package app.mutadio.ui.shell

import app.mutadio.core.explore.HomeFeed
import app.mutadio.core.model.Station
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class StationQueuesTest {

    @Test
    fun `explore uses visible search results and drops the tuned duplicate`() {
        val a = station("a")
        val b = station("b")
        val c = station("c")

        val queue = StationQueues.explore(
            query = "jazz",
            results = listOf(a, b, a, c),
            home = feed(trending = listOf(c, b)),
            tuned = b,
        )

        assertThat(queue.map { it.id }).containsExactly("a", "c").inOrder()
    }

    @Test
    fun `explore with a blank query uses all home rails and dedupes across them`() {
        val a = station("a")
        val b = station("b")
        val c = station("c")
        val d = station("d")

        val queue = StationQueues.explore(
            query = "",
            results = listOf(station("stale-result")),
            home = feed(
                trending = listOf(a, b),
                loved = listOf(b, c),
                quality = listOf(d, a),
                verified = listOf(c),
            ),
            tuned = a,
        )

        assertThat(queue.map { it.id }).containsExactly("b", "c", "d").inOrder()
    }

    @Test
    fun `explore with no visible stations is empty`() {
        val tuned = station("tuned")

        assertThat(
            StationQueues.explore("jazz", emptyList(), null, tuned),
        ).isEmpty()
        assertThat(
            StationQueues.explore(
                query = "",
                results = emptyList(),
                home = feed(trending = listOf(tuned)),
                tuned = tuned,
            ),
        ).isEmpty()
    }

    @Test
    fun `library queues favourites then recents, deduped and without the tuned station`() {
        val a = station("a")
        val b = station("b")
        val c = station("c")
        val d = station("d")

        val queue = StationQueues.library(
            favourites = listOf(a, b),
            recents = listOf(b, c, a, d),
            tuned = c,
        )

        assertThat(queue.map { it.id }).containsExactly("a", "b", "d").inOrder()
    }

    @Test
    fun `library empty lists yield an empty queue`() {
        assertThat(
            StationQueues.library(emptyList(), emptyList(), station("tuned")),
        ).isEmpty()
    }

    @Test
    fun `map queue follows the sheet's distance order and keeps the tapped station`() {
        val near = station("near", lat = 48.0, lon = 13.0)
        val far = station("far", lat = 49.0, lon = 14.0)
        val centreOnly = station("centre-only", lat = null, lon = null)

        val queue = StationQueues.map(
            stations = listOf(far, centreOnly, near),
            centerLat = 48.0,
            centerLon = 13.0,
        )

        assertThat(queue.map { it.id })
            .containsExactly("centre-only", "near", "far")
            .inOrder()
    }

    private fun feed(
        trending: List<Station> = emptyList(),
        loved: List<Station> = emptyList(),
        quality: List<Station> = emptyList(),
        verified: List<Station> = emptyList(),
    ): HomeFeed = HomeFeed(
        trending = trending,
        loved = loved,
        quality = quality,
        verified = verified,
        fromCache = false,
    )

    private fun station(id: String, lat: Double? = null, lon: Double? = null): Station =
        Station(
            id = id,
            name = "Station $id",
            url = "https://stream.example/$id",
            resolvedUrl = null,
            homepage = null,
            faviconUrl = null,
            tags = emptyList(),
            country = "Test",
            countryCode = "ZZ",
            languages = emptyList(),
            votes = 0,
            codec = "MP3",
            bitrateKbps = 128,
            isHls = false,
            lastCheckOk = true,
            clickTrend = 0,
            latitude = lat,
            longitude = lon,
        )
}
