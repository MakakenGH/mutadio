package app.mutadio.ui.map

import app.mutadio.core.data.DirectoryResult
import app.mutadio.core.data.SettingsRepository
import app.mutadio.core.geo.MapViewport
import app.mutadio.core.model.Discovery
import app.mutadio.core.model.Station
import app.mutadio.core.model.StationFilters
import app.mutadio.core.net.CountryOption
import app.mutadio.core.net.Directory
import app.mutadio.core.net.DirectoryException
import app.mutadio.core.net.DirectoryStats
import app.mutadio.core.net.LanguageOption
import app.mutadio.core.net.TagOption
import app.mutadio.testutil.MainDispatcherRule
import com.google.common.truth.Truth.assertThat
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class MapViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private fun settings(
        minBitrateKbps: Int = 0,
        httpsOnly: Boolean = true,
    ): SettingsRepository {
        val repository = SettingsRepository(
            File(temporaryFolder.root, "settings-${System.nanoTime()}.json"),
        )
        repository.update { it.copy(minBitrateKbps = minBitrateKbps, httpsOnly = httpsOnly) }
        return repository
    }

    @Test
    fun `load calls the map layer once with the settings filters`() = runTest {
        val berlin = station("berlin", 52.52, 13.405)
        val tokyo = station("tokyo", 35.68, 139.69)
        val directory = FakeDirectory().apply {
            mapResult = DirectoryResult(listOf(berlin, tokyo), fromCache = false)
        }
        val viewModel = MapViewModel(directory, settings(minBitrateKbps = 192, httpsOnly = false))

        assertThat(viewModel.state.value.loading).isTrue()

        viewModel.load()
        advanceUntilIdle()

        assertThat(directory.mapCalls).hasSize(1)
        assertThat(directory.mapCalls.single().minBitrateKbps).isEqualTo(192)
        assertThat(directory.mapCalls.single().httpsOnly).isFalse()
        assertThat(viewModel.state.value.stations).containsExactly(berlin, tokyo).inOrder()
        assertThat(viewModel.state.value.clusters).hasSize(2)
        assertThat(viewModel.state.value.loading).isFalse()
        assertThat(viewModel.state.value.error).isNull()

        viewModel.load()
        advanceUntilIdle()
        assertThat(directory.mapCalls).hasSize(1)
    }

    @Test
    fun `zoom changes recompute clusters but keep the station list`() = runTest {
        val a = station("a", 0.0, 10.0)
        val b = station("b", 4.0, 10.0)
        val directory = FakeDirectory().apply {
            mapResult = DirectoryResult(listOf(a, b), fromCache = false)
        }
        val viewModel = MapViewModel(directory, settings())
        viewModel.load()
        advanceUntilIdle()
        assertThat(viewModel.state.value.clusters).hasSize(1)
        val initialClusters = viewModel.state.value.clusters

        viewModel.setViewport(MapViewport(zoom = 4f))

        assertThat(viewModel.state.value.stations).containsExactly(a, b).inOrder()
        assertThat(viewModel.state.value.clusters).hasSize(2)
        assertThat(viewModel.state.value.viewport.zoom).isEqualTo(4f)
        assertThat(viewModel.state.value.clusters).isNotSameInstanceAs(initialClusters)
        val zoomedClusters = viewModel.state.value.clusters

        viewModel.setViewport(MapViewport(zoom = 4f, centerLon = 20f))

        assertThat(viewModel.state.value.clusters).isSameInstanceAs(zoomedClusters)
        assertThat(viewModel.state.value.viewport.centerLon).isEqualTo(20f)
    }

    @Test
    fun `stations without coordinates stay in the list but not on the map`() = runTest {
        val mapped = station("mapped", 48.0, 13.0)
        val unmapped = station("unmapped", null, null)
        val directory = FakeDirectory().apply {
            mapResult = DirectoryResult(listOf(mapped, unmapped), fromCache = false)
        }
        val viewModel = MapViewModel(directory, settings())

        viewModel.load()
        advanceUntilIdle()

        assertThat(viewModel.state.value.stations).containsExactly(mapped, unmapped).inOrder()
        assertThat(viewModel.state.value.clusters.flatMap { it.stations })
            .containsExactly(mapped)
    }

    @Test
    fun `select picks the nearest cluster and blank space clears it`() = runTest {
        val berlin = station("berlin", 52.52, 13.405)
        val directory = FakeDirectory().apply {
            mapResult = DirectoryResult(listOf(berlin), fromCache = false)
        }
        val viewModel = MapViewModel(directory, settings())
        viewModel.load()
        advanceUntilIdle()

        viewModel.select(52.7, 13.2)
        assertThat(viewModel.state.value.selected?.stations).containsExactly(berlin)

        viewModel.select(0.0, -150.0)
        assertThat(viewModel.state.value.selected).isNull()
    }

    @Test
    fun `cached load surfaces the offline flag`() = runTest {
        val berlin = station("berlin", 52.52, 13.405)
        val directory = FakeDirectory().apply {
            mapResult = DirectoryResult(listOf(berlin), fromCache = true)
        }
        val viewModel = MapViewModel(directory, settings())

        viewModel.load()
        advanceUntilIdle()

        assertThat(viewModel.state.value.fromCache).isTrue()
        assertThat(viewModel.state.value.stations).containsExactly(berlin)
    }

    @Test
    fun `a directory failure surfaces an error and ends loading`() = runTest {
        val directory = FakeDirectory().apply {
            mapError = DirectoryException.Offline(null)
        }
        val viewModel = MapViewModel(directory, settings())

        viewModel.load()
        advanceUntilIdle()

        assertThat(viewModel.state.value.loading).isFalse()
        assertThat(viewModel.state.value.error).isEqualTo("DIRECTORY UNREACHABLE")
        assertThat(viewModel.state.value.stations).isEmpty()
        assertThat(viewModel.state.value.clusters).isEmpty()
    }

    @Test
    fun `the returned station count is logged`() = runTest {
        val directory = FakeDirectory().apply {
            mapResult = DirectoryResult(
                listOf(station("a", 0.0, 0.0), station("b", 1.0, 1.0)),
                fromCache = false,
            )
        }
        val logs = mutableListOf<String>()
        val viewModel = MapViewModel(directory, settings(), log = { logs += it })

        viewModel.load()
        advanceUntilIdle()

        assertThat(logs).isNotEmpty()
        assertThat(logs.last()).contains("2")
    }

    private class FakeDirectory : Directory {
        var mapResult: DirectoryResult<List<Station>> = DirectoryResult(emptyList(), false)
        var mapError: Throwable? = null
        val mapCalls = mutableListOf<StationFilters>()

        override suspend fun search(
            query: String,
            filters: StationFilters,
            limit: Int,
            offset: Int,
        ): DirectoryResult<List<Station>> = DirectoryResult(emptyList(), false)

        override suspend fun discovery(
            kind: Discovery,
            filters: StationFilters,
            limit: Int,
        ): DirectoryResult<List<Station>> = DirectoryResult(emptyList(), false)

        override suspend fun mapLayer(
            filters: StationFilters,
            limit: Int,
        ): DirectoryResult<List<Station>> {
            mapCalls += filters
            mapError?.let { throw it }
            return mapResult
        }

        override suspend fun random(filters: StationFilters): DirectoryResult<Station?> =
            DirectoryResult(null, false)

        override suspend fun station(id: String): DirectoryResult<Station?> =
            DirectoryResult(null, false)

        override suspend fun countries(): DirectoryResult<List<CountryOption>> =
            DirectoryResult(emptyList(), false)

        override suspend fun languages(): DirectoryResult<List<LanguageOption>> =
            DirectoryResult(emptyList(), false)

        override suspend fun genres(limit: Int): DirectoryResult<List<TagOption>> =
            DirectoryResult(emptyList(), false)

        override suspend fun stats(): DirectoryResult<DirectoryStats> =
            DirectoryResult(DirectoryStats(0, 0, 0, 0), false)
    }

    private companion object {
        fun station(id: String, lat: Double?, lon: Double?): Station = Station(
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
            votes = 10,
            codec = "MP3",
            bitrateKbps = 128,
            isHls = false,
            lastCheckOk = true,
            clickTrend = 0,
            latitude = lat,
            longitude = lon,
        )
    }
}
