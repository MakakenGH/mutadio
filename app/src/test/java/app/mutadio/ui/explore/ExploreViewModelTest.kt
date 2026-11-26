package app.mutadio.ui.explore

import app.mutadio.core.data.DirectoryResult
import app.mutadio.core.data.SettingsRepository
import app.mutadio.core.explore.ExploreSource
import app.mutadio.core.explore.HomeFeed
import app.mutadio.core.model.Station
import app.mutadio.core.model.StationFilters
import app.mutadio.core.net.CountryOption
import app.mutadio.core.net.DirectoryException
import app.mutadio.core.net.LanguageOption
import app.mutadio.testutil.MainDispatcherRule
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class ExploreViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val station = station("one", "WREK Atlanta")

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

    private fun viewModel(
        source: FakeExploreSource = FakeExploreSource(),
        settings: SettingsRepository = settings(),
    ): ExploreViewModel = ExploreViewModel(source, settings)

    @Test
    fun `initial filters come from settings and rails load once`() = runTest {
        val source = FakeExploreSource().apply {
            feed = HomeFeed(listOf(station), emptyList(), emptyList(), emptyList(), fromCache = false)
        }
        val viewModel = viewModel(source, settings(minBitrateKbps = 192, httpsOnly = false))

        advanceUntilIdle()

        assertThat(viewModel.state.value.filters.minBitrateKbps).isEqualTo(192)
        assertThat(viewModel.state.value.filters.httpsOnly).isFalse()
        assertThat(source.homeCalls).hasSize(1)
        assertThat(source.homeCalls.single().minBitrateKbps).isEqualTo(192)
        assertThat(source.homeCalls.single().httpsOnly).isFalse()
        assertThat(viewModel.state.value.home?.trending).containsExactly(station)
        assertThat(viewModel.state.value.isLoading).isFalse()
    }

    @Test
    fun `queries are debounced and only the last one searches`() = runTest {
        val source = FakeExploreSource()
        val viewModel = viewModel(source)
        advanceUntilIdle()
        source.searchCalls.clear()

        viewModel.setQuery("ja")
        advanceTimeBy(200)
        viewModel.setQuery("jazz")
        advanceTimeBy(349)
        runCurrent()

        assertThat(source.searchCalls).isEmpty()

        advanceTimeBy(1)
        runCurrent()
        advanceUntilIdle()

        assertThat(source.searchCalls.map { it.query }).containsExactly("jazz")
        assertThat(viewModel.state.value.query).isEqualTo("jazz")
    }

    @Test
    fun `clearing and retyping the same query clears pending`() = runTest {
        val source = FakeExploreSource().apply {
            searchHandler = { DirectoryResult(listOf(station), fromCache = false) }
        }
        val viewModel = viewModel(source)
        advanceUntilIdle()

        viewModel.setQuery("jazz")
        advanceTimeBy(350)
        runCurrent()
        advanceUntilIdle()
        assertThat(viewModel.state.value.isQueryPending).isFalse()
        source.searchCalls.clear()

        viewModel.setQuery("")
        advanceTimeBy(100)
        viewModel.setQuery("jazz")
        assertThat(viewModel.state.value.isQueryPending).isTrue()

        advanceTimeBy(350)
        runCurrent()
        advanceUntilIdle()

        assertThat(viewModel.state.value.isQueryPending).isFalse()
        assertThat(viewModel.state.value.query).isEqualTo("jazz")
        assertThat(source.searchCalls.map { it.query }).containsExactly("jazz")
    }

    @Test
    fun `a slow earlier response never overwrites a newer search`() = runTest {
        val jazz = station("jazz", "Jazz FM")
        val source = FakeExploreSource().apply {
            searchHandler = { query ->
                if (query == "ja") {
                    withContext(NonCancellable) { delay(1_000) }
                    DirectoryResult(listOf(station("ja", "Old Ja")), fromCache = false)
                } else {
                    DirectoryResult(listOf(jazz), fromCache = false)
                }
            }
        }
        val viewModel = viewModel(source)
        advanceUntilIdle()

        viewModel.setQuery("ja")
        advanceTimeBy(350)
        runCurrent()
        viewModel.setQuery("jazz")
        advanceTimeBy(350)
        runCurrent()
        advanceUntilIdle()

        assertThat(source.searchCalls.map { it.query }).containsExactly("ja", "jazz").inOrder()
        assertThat(viewModel.state.value.results).containsExactly(jazz)
        assertThat(viewModel.state.value.results.map { it.name }).doesNotContain("Old Ja")
    }

    @Test
    fun `applying filters starts a new search immediately`() = runTest {
        val source = FakeExploreSource()
        val viewModel = viewModel(source)
        advanceUntilIdle()
        viewModel.setQuery("jazz")
        advanceTimeBy(350)
        runCurrent()
        advanceUntilIdle()

        val filters = StationFilters(minBitrateKbps = 128, httpsOnly = false, codec = "MP3")
        viewModel.applyFilters(filters)
        advanceUntilIdle()

        assertThat(source.searchCalls.last().filters).isEqualTo(filters)
        assertThat(viewModel.state.value.filters).isEqualTo(filters)
        assertThat(viewModel.state.value.showFilters).isFalse()
    }

    @Test
    fun `an empty query returns to the rails`() = runTest {
        val source = FakeExploreSource().apply {
            feed = HomeFeed(listOf(station), emptyList(), emptyList(), emptyList(), fromCache = false)
            searchHandler = { DirectoryResult(listOf(station), fromCache = false) }
        }
        val viewModel = viewModel(source)
        advanceUntilIdle()
        viewModel.setQuery("jazz")
        advanceTimeBy(350)
        runCurrent()
        advanceUntilIdle()
        source.homeCalls.clear()

        viewModel.setQuery("")
        advanceTimeBy(350)
        runCurrent()
        advanceUntilIdle()

        assertThat(source.homeCalls).hasSize(1)
        assertThat(viewModel.state.value.home?.trending).containsExactly(station)
    }

    @Test
    fun `cached search results surface the offline badge`() = runTest {
        val source = FakeExploreSource().apply {
            searchHandler = { DirectoryResult(listOf(station), fromCache = true) }
        }
        val viewModel = viewModel(source)
        advanceUntilIdle()

        viewModel.setQuery("jazz")
        advanceTimeBy(350)
        runCurrent()
        advanceUntilIdle()

        assertThat(viewModel.state.value.fromCache).isTrue()
        assertThat(viewModel.state.value.results).containsExactly(station)
    }

    @Test
    fun `cached rails surface the offline badge`() = runTest {
        val source = FakeExploreSource().apply {
            feed = HomeFeed(listOf(station), emptyList(), emptyList(), emptyList(), fromCache = true)
        }
        val viewModel = viewModel(source)

        advanceUntilIdle()

        assertThat(viewModel.state.value.fromCache).isTrue()
        assertThat(viewModel.state.value.home?.trending).containsExactly(station)
    }

    @Test
    fun `an error keeps already loaded results visible`() = runTest {
        val source = FakeExploreSource().apply {
            searchHandler = { DirectoryResult(listOf(station), fromCache = false) }
        }
        val viewModel = viewModel(source)
        advanceUntilIdle()
        viewModel.setQuery("jazz")
        advanceTimeBy(350)
        runCurrent()
        advanceUntilIdle()
        assertThat(viewModel.state.value.results).containsExactly(station)

        source.searchError = DirectoryException.Offline(null)
        viewModel.refresh()
        advanceUntilIdle()

        assertThat(viewModel.state.value.results).containsExactly(station)
        assertThat(viewModel.state.value.error).isNotNull()
        assertThat(viewModel.state.value.isLoading).isFalse()
    }

    @Test
    fun `taxonomy is loaded once and populates all pickers`() = runTest {
        val source = FakeExploreSource().apply {
            countries = listOf(CountryOption("US", "United States", 100))
            languages = listOf(LanguageOption("english", "en", 100))
            genres = listOf("jazz", "rock")
        }
        val viewModel = viewModel(source)
        advanceUntilIdle()

        assertThat(viewModel.state.value.countries.map { it.code }).containsExactly("US")
        assertThat(viewModel.state.value.languages.map { it.name }).containsExactly("english")
        assertThat(viewModel.state.value.genres).containsExactly("jazz", "rock")

        viewModel.setQuery("jazz")
        advanceTimeBy(350)
        runCurrent()
        advanceUntilIdle()
        viewModel.refresh()
        advanceUntilIdle()

        assertThat(source.countryCalls).isEqualTo(1)
        assertThat(source.languageCalls).isEqualTo(1)
        assertThat(source.genreCalls).isEqualTo(1)
    }

    @Test
    fun `taxonomy failure leaves pickers empty without breaking the screen`() = runTest {
        val source = FakeExploreSource().apply {
            feed = HomeFeed(listOf(station), emptyList(), emptyList(), emptyList(), fromCache = false)
            taxonomyError = DirectoryException.Offline(null)
        }
        val viewModel = viewModel(source)

        advanceUntilIdle()

        assertThat(viewModel.state.value.countries).isEmpty()
        assertThat(viewModel.state.value.languages).isEmpty()
        assertThat(viewModel.state.value.genres).isEmpty()
        assertThat(viewModel.state.value.home?.trending).containsExactly(station)
        assertThat(viewModel.state.value.error).isNull()
    }

    @Test
    fun `spin emits the chosen station`() = runTest {
        val source = FakeExploreSource().apply { spinStation = station }
        val viewModel = viewModel(source)
        advanceUntilIdle()
        val spins = mutableListOf<Station>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.spins.toList(spins)
        }

        viewModel.spin()
        advanceUntilIdle()

        assertThat(spins).containsExactly(station)
        assertThat(source.spinCalls).isEqualTo(1)
    }

    @Test
    fun `filters sheet opens and closes`() = runTest {
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.openFilters()
        assertThat(viewModel.state.value.showFilters).isTrue()

        viewModel.closeFilters()
        assertThat(viewModel.state.value.showFilters).isFalse()
    }

    private class FakeExploreSource : ExploreSource {
        var feed: HomeFeed = HomeFeed(emptyList(), emptyList(), emptyList(), emptyList(), fromCache = false)
        var homeError: Throwable? = null
        var searchError: Throwable? = null
        var searchHandler: suspend (String) -> DirectoryResult<List<Station>> = {
            DirectoryResult(emptyList(), fromCache = false)
        }
        var spinStation: Station? = null
        var taxonomyError: Throwable? = null
        var countries: List<CountryOption> = emptyList()
        var languages: List<LanguageOption> = emptyList()
        var genres: List<String> = emptyList()

        val homeCalls = mutableListOf<StationFilters>()
        val searchCalls = mutableListOf<SearchCall>()
        var spinCalls = 0
        var countryCalls = 0
        var languageCalls = 0
        var genreCalls = 0

        override suspend fun home(filters: StationFilters): HomeFeed {
            homeCalls += filters
            homeError?.let { throw it }
            return feed
        }

        override suspend fun search(
            query: String,
            filters: StationFilters,
            offset: Int,
        ): DirectoryResult<List<Station>> {
            searchCalls += SearchCall(query, filters, offset)
            searchError?.let { throw it }
            return searchHandler(query)
        }

        override suspend fun spin(filters: StationFilters): DirectoryResult<Station?> {
            spinCalls++
            return DirectoryResult(spinStation, fromCache = false)
        }

        override suspend fun countries(): DirectoryResult<List<CountryOption>> {
            countryCalls++
            taxonomyError?.let { throw it }
            return DirectoryResult(countries, fromCache = false)
        }

        override suspend fun languages(): DirectoryResult<List<LanguageOption>> {
            languageCalls++
            taxonomyError?.let { throw it }
            return DirectoryResult(languages, fromCache = false)
        }

        override suspend fun genres(): List<String> {
            genreCalls++
            taxonomyError?.let { throw it }
            return genres
        }
    }

    private data class SearchCall(
        val query: String,
        val filters: StationFilters,
        val offset: Int,
    )

    private companion object {
        fun station(id: String, name: String): Station = Station(
            id = id,
            name = name,
            url = "https://example.com/$id.mp3",
            resolvedUrl = null,
            homepage = null,
            faviconUrl = null,
            tags = emptyList(),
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
