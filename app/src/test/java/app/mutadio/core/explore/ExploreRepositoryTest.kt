package app.mutadio.core.explore

import app.mutadio.core.data.DirectoryResult
import app.mutadio.core.model.Discovery
import app.mutadio.core.model.Station
import app.mutadio.core.model.StationFilters
import app.mutadio.core.net.CountryOption
import app.mutadio.core.net.Directory
import app.mutadio.core.net.DirectoryException
import app.mutadio.core.net.DirectoryStats
import app.mutadio.core.net.LanguageOption
import app.mutadio.core.net.TagOption
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Test

class ExploreRepositoryTest {

    private val directory = FakeDirectory()
    private val repository = ExploreRepository(directory)
    private val filters = StationFilters(countryCode = "DE", httpsOnly = false)

    @Test
    fun `home returns the four rails fetched sequentially`() = runTest {
        val trending = listOf(station("trending"))
        val loved = listOf(station("loved"))
        val quality = listOf(station("quality"))
        val verified = listOf(station("verified"))
        directory.discoveryResults = mapOf(
            Discovery.TRENDING to DirectoryResult(trending, fromCache = false),
            Discovery.MOST_LOVED to DirectoryResult(loved, fromCache = false),
            Discovery.BEST_QUALITY to DirectoryResult(quality, fromCache = false),
            Discovery.RECENTLY_VERIFIED to DirectoryResult(verified, fromCache = false),
        )

        val feed = repository.home(filters)

        assertThat(feed).isEqualTo(
            HomeFeed(
                trending = trending,
                loved = loved,
                quality = quality,
                verified = verified,
                fromCache = false,
            ),
        )
        assertThat(directory.discoveryKinds).containsExactly(
            Discovery.TRENDING,
            Discovery.MOST_LOVED,
            Discovery.BEST_QUALITY,
            Discovery.RECENTLY_VERIFIED,
        ).inOrder()
        assertThat(directory.discoveryFilters).hasSize(4)
        assertThat(directory.discoveryFilters).containsExactly(filters, filters, filters, filters)
        assertThat(directory.maxActiveDiscoveryCalls).isEqualTo(1)
    }

    @Test
    fun `home marks the feed cached when any rail came from the cache`() = runTest {
        directory.discoveryResults = mapOf(
            Discovery.TRENDING to DirectoryResult(listOf(station("trending")), fromCache = false),
            Discovery.MOST_LOVED to DirectoryResult(listOf(station("loved")), fromCache = false),
            Discovery.BEST_QUALITY to DirectoryResult(listOf(station("quality")), fromCache = true),
            Discovery.RECENTLY_VERIFIED to DirectoryResult(listOf(station("verified")), fromCache = false),
        )

        assertThat(repository.home(filters).fromCache).isTrue()
    }

    @Test
    fun `home leaves one failed rail empty and keeps the rest`() = runTest {
        directory.discoveryFailures = mapOf(
            Discovery.TRENDING to DirectoryException.Offline(null),
        )
        directory.discoveryResults = mapOf(
            Discovery.MOST_LOVED to DirectoryResult(listOf(station("loved")), fromCache = false),
            Discovery.BEST_QUALITY to DirectoryResult(listOf(station("quality")), fromCache = false),
            Discovery.RECENTLY_VERIFIED to DirectoryResult(listOf(station("verified")), fromCache = false),
        )

        val feed = repository.home(filters)

        assertThat(feed.trending).isEmpty()
        assertThat(feed.loved.map { it.id }).containsExactly("loved")
        assertThat(feed.quality.map { it.id }).containsExactly("quality")
        assertThat(feed.verified.map { it.id }).containsExactly("verified")
        assertThat(feed.fromCache).isFalse()
        assertThat(directory.discoveryKinds).hasSize(4)
    }

    @Test
    fun `home propagates the last error when every rail fails`() = runTest {
        directory.discoveryFailures = mapOf(
            Discovery.TRENDING to DirectoryException.Server(500),
            Discovery.MOST_LOVED to DirectoryException.Server(501),
            Discovery.BEST_QUALITY to DirectoryException.Server(502),
            Discovery.RECENTLY_VERIFIED to DirectoryException.Server(503),
        )

        val error = runCatching { repository.home(filters) }.exceptionOrNull()

        assertThat(error).isInstanceOf(DirectoryException.Server::class.java)
        assertThat((error as DirectoryException.Server).code).isEqualTo(503)
    }

    @Test
    fun `byGenre sets the tag and leaves the other filters intact`() = runTest {
        val expected = listOf(station("genre"))
        directory.searchResult = DirectoryResult(expected, fromCache = true)
        val original = filters.copy(
            language = "german",
            genreTag = "old",
            codec = "MP3",
            minBitrateKbps = 96,
            includeHls = false,
        )

        val result = repository.byGenre("jazz", original, limit = 30)

        assertThat(result.data).isEqualTo(expected)
        assertThat(result.fromCache).isTrue()
        val call = checkNotNull(directory.lastSearch)
        assertThat(call.query).isEmpty()
        assertThat(call.filters).isEqualTo(original.copy(genreTag = "jazz"))
        assertThat(call.limit).isEqualTo(30)
        assertThat(call.offset).isEqualTo(0)
    }

    @Test
    fun `byCountry sets the country code and leaves the other filters intact`() = runTest {
        directory.searchResult = DirectoryResult(emptyList(), fromCache = false)
        val original = filters.copy(language = "german", genreTag = "jazz")

        repository.byCountry("FR", original, limit = 25)

        val call = checkNotNull(directory.lastSearch)
        assertThat(call.query).isEmpty()
        assertThat(call.filters).isEqualTo(original.copy(countryCode = "FR"))
        assertThat(call.limit).isEqualTo(25)
    }

    @Test
    fun `search forwards the query and offset`() = runTest {
        directory.searchResult = DirectoryResult(listOf(station("search")), fromCache = false)

        val result = repository.search("  jazz ", filters, offset = 40)

        assertThat(result.data.map { it.id }).containsExactly("search")
        val call = checkNotNull(directory.lastSearch)
        assertThat(call.query).isEqualTo("  jazz ")
        assertThat(call.filters).isEqualTo(filters)
        assertThat(call.limit).isEqualTo(60)
        assertThat(call.offset).isEqualTo(40)
    }

    @Test
    fun `genres keeps curated order and drops unknown directory tags`() = runTest {
        directory.genresResult = DirectoryResult(
            listOf(
                TagOption("polka", 90),
                TagOption("rock", 20),
                TagOption("unknown", 10),
                TagOption("jazz", 5),
                TagOption("ambient", 1),
            ),
            fromCache = false,
        )

        assertThat(repository.genres()).containsExactly("jazz", "rock", "ambient").inOrder()
    }

    @Test
    fun `genres falls back to the curated list on a directory failure`() = runTest {
        directory.genresFailure = DirectoryException.Offline(null)

        assertThat(repository.genres()).isEqualTo(ExploreDefaults.genres)
    }

    @Test
    fun `curated genres are the 28 documented entries in order`() {
        assertThat(ExploreDefaults.genres).containsExactly(
            "jazz",
            "classical",
            "electronic",
            "rock",
            "pop",
            "hip hop",
            "soul",
            "funk",
            "blues",
            "folk",
            "country",
            "metal",
            "punk",
            "indie",
            "ambient",
            "chillout",
            "lounge",
            "house",
            "techno",
            "trance",
            "drum and bass",
            "reggae",
            "salsa",
            "latin",
            "bollywood",
            "k-pop",
            "j-pop",
            "oldies",
        ).inOrder()
        assertThat(ExploreDefaults.genres).hasSize(28)
    }

    @Test
    fun `spin returns null on an empty pool and passes the filters`() = runTest {
        val spinFilters = StationFilters(language = "german", httpsOnly = true)
        directory.randomResult = DirectoryResult(null, fromCache = false)

        val result = repository.spin(spinFilters)

        assertThat(result.data).isNull()
        assertThat(result.fromCache).isFalse()
        assertThat(directory.lastRandomFilters).isEqualTo(spinFilters)
    }

    @Test
    fun `taxonomy calls return the directory results unchanged`() = runTest {
        val countries = DirectoryResult(listOf(CountryOption("DE", "Germany", 100)), fromCache = true)
        val languages = DirectoryResult(listOf(LanguageOption("german", "de", 20)), fromCache = false)
        directory.countriesResult = countries
        directory.languagesResult = languages

        assertThat(repository.countries()).isEqualTo(countries)
        assertThat(repository.languages()).isEqualTo(languages)
    }

    private fun station(id: String): Station = Station(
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
        latitude = null,
        longitude = null,
    )

    private data class SearchCall(
        val query: String,
        val filters: StationFilters,
        val limit: Int,
        val offset: Int,
    )

    private class FakeDirectory : Directory {
        val discoveryKinds = mutableListOf<Discovery>()
        val discoveryFilters = mutableListOf<StationFilters>()
        var discoveryResults: Map<Discovery, DirectoryResult<List<Station>>> = emptyMap()
        var discoveryFailures: Map<Discovery, DirectoryException> = emptyMap()
        var maxActiveDiscoveryCalls = 0
        private var activeDiscoveryCalls = 0

        var searchResult: DirectoryResult<List<Station>> = DirectoryResult(emptyList(), false)
        var lastSearch: SearchCall? = null

        var randomResult: DirectoryResult<Station?> = DirectoryResult(null, false)
        var lastRandomFilters: StationFilters? = null

        var genresResult: DirectoryResult<List<TagOption>> = DirectoryResult(emptyList(), false)
        var genresFailure: DirectoryException? = null

        var countriesResult: DirectoryResult<List<CountryOption>> =
            DirectoryResult(emptyList(), false)
        var languagesResult: DirectoryResult<List<LanguageOption>> =
            DirectoryResult(emptyList(), false)

        override suspend fun search(
            query: String,
            filters: StationFilters,
            limit: Int,
            offset: Int,
        ): DirectoryResult<List<Station>> {
            lastSearch = SearchCall(query, filters, limit, offset)
            return searchResult
        }

        override suspend fun discovery(
            kind: Discovery,
            filters: StationFilters,
            limit: Int,
        ): DirectoryResult<List<Station>> {
            discoveryKinds += kind
            discoveryFilters += filters
            activeDiscoveryCalls++
            maxActiveDiscoveryCalls = maxOf(maxActiveDiscoveryCalls, activeDiscoveryCalls)
            try {
                yield()
                discoveryFailures[kind]?.let { throw it }
                return discoveryResults[kind] ?: DirectoryResult(emptyList(), false)
            } finally {
                activeDiscoveryCalls--
            }
        }

        override suspend fun mapLayer(
            filters: StationFilters,
            limit: Int,
        ): DirectoryResult<List<Station>> = DirectoryResult(emptyList(), false)

        override suspend fun random(filters: StationFilters): DirectoryResult<Station?> {
            lastRandomFilters = filters
            return randomResult
        }

        override suspend fun station(id: String): DirectoryResult<Station?> =
            DirectoryResult(null, false)

        override suspend fun countries(): DirectoryResult<List<CountryOption>> = countriesResult

        override suspend fun languages(): DirectoryResult<List<LanguageOption>> = languagesResult

        override suspend fun genres(limit: Int): DirectoryResult<List<TagOption>> {
            genresFailure?.let { throw it }
            return genresResult
        }

        override suspend fun stats(): DirectoryResult<DirectoryStats> =
            DirectoryResult(DirectoryStats(0, 0, 0, 0), false)
    }
}
