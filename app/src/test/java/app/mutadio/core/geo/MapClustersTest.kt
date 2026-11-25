package app.mutadio.core.geo

import app.mutadio.core.model.Station
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MapClustersTest {

    @Test
    fun `nearby stations share a cell`() {
        val a = station("a", lat = 0.1, lon = 0.1)
        val b = station("b", lat = 0.2, lon = 0.2)

        val clusters = MapClusters.cluster(listOf(a, b), cellDeg = 0.5)

        assertThat(clusters).hasSize(1)
        assertThat(clusters.single().stations.map { it.id }).containsExactly("a", "b").inOrder()
        assertThat(clusters.single().count).isEqualTo(2)
    }

    @Test
    fun `stations in different cells stay separate`() {
        val a = station("a", lat = 0.1, lon = 0.1)
        val b = station("b", lat = 1.2, lon = 0.1)

        val clusters = MapClusters.cluster(listOf(a, b), cellDeg = 0.5)

        assertThat(clusters).hasSize(2)
        assertThat(clusters.map { it.stations.single().id }).containsExactly("a", "b").inOrder()
    }

    @Test
    fun `stations without coordinates are excluded`() {
        val missingLat = station("missing-lat", lat = null, lon = 10.0)
        val missingLon = station("missing-lon", lat = 10.0, lon = null)
        val valid = station("valid", lat = 10.0, lon = 10.0)

        val clusters = MapClusters.cluster(listOf(missingLat, missingLon, valid), cellDeg = 0.5)

        assertThat(clusters).hasSize(1)
        assertThat(clusters.single().stations.map { it.id }).containsExactly("valid")
    }

    @Test
    fun `out of range coordinates are excluded`() {
        val stations = listOf(
            station("north", lat = 90.1, lon = 0.0),
            station("south", lat = -90.1, lon = 0.0),
            station("east", lat = 0.0, lon = 180.1),
            station("west", lat = 0.0, lon = -180.1),
            station("edge", lat = 90.0, lon = 180.0),
        )

        val clusters = MapClusters.cluster(stations, cellDeg = 0.5)

        assertThat(clusters).hasSize(1)
        assertThat(clusters.single().stations.map { it.id }).containsExactly("edge")
    }

    @Test
    fun `cluster centre is the mean of member coordinates`() {
        val a = station("a", lat = 0.1, lon = 0.1)
        val b = station("b", lat = 0.2, lon = 0.3)

        val cluster = MapClusters.cluster(listOf(a, b), cellDeg = 0.5).single()

        assertThat(cluster.centerLat).isWithin(1e-9).of(0.15)
        assertThat(cluster.centerLon).isWithin(1e-9).of(0.2)
        assertThat(cluster.stations.map { it.id }).containsExactly("a", "b").inOrder()
    }

    @Test
    fun `clusters are stably sorted by cell and keep member order`() {
        val lateA = station("late-a", lat = 10.0, lon = 20.0)
        val early = station("early", lat = -10.0, lon = 20.0)
        val west = station("west", lat = 10.0, lon = -20.0)
        val lateB = station("late-b", lat = 10.4, lon = 20.4)

        val clusters = MapClusters.cluster(listOf(lateA, early, west, lateB), cellDeg = 0.5)

        assertThat(clusters.map { it.stations.map(Station::id) }).isEqualTo(
            listOf(
                listOf("early"),
                listOf("west"),
                listOf("late-a", "late-b"),
            ),
        )
    }

    @Test
    fun `a non-positive cell size yields no clusters`() {
        val point = station("a", lat = 0.0, lon = 0.0)

        assertThat(MapClusters.cluster(listOf(point), cellDeg = 0.0)).isEmpty()
        assertThat(MapClusters.cluster(listOf(point), cellDeg = -0.5)).isEmpty()
    }

    private fun station(id: String, lat: Double?, lon: Double?): Station = Station(
        id = id,
        name = "Station $id",
        url = "https://stream.example/$id",
        resolvedUrl = "https://stream.example/$id",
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
