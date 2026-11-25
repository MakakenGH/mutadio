package app.mutadio.core.explore

import app.mutadio.core.data.DirectoryResult
import app.mutadio.core.model.Discovery
import app.mutadio.core.model.Station
import app.mutadio.core.model.StationFilters
import app.mutadio.core.net.CountryOption
import app.mutadio.core.net.Directory
import app.mutadio.core.net.DirectoryException
import app.mutadio.core.net.LanguageOption

/** The four Explore rails plus whether any rail was served from the cache. */
data class HomeFeed(
    val trending: List<Station>,
    val loved: List<Station>,
    val quality: List<Station>,
    val verified: List<Station>,
    val fromCache: Boolean,
)

/**
 * The Explore use cases the UI depends on. Kept as an interface so ViewModel
 * tests can substitute a scripted source without HTTP or disk.
 */
interface ExploreSource {
    suspend fun home(filters: StationFilters): HomeFeed

    suspend fun search(
        query: String,
        filters: StationFilters,
        offset: Int = 0,
    ): DirectoryResult<List<Station>>

    suspend fun spin(filters: StationFilters): DirectoryResult<Station?>

    suspend fun countries(): DirectoryResult<List<CountryOption>>

    suspend fun languages(): DirectoryResult<List<LanguageOption>>

    suspend fun genres(): List<String>
}

/**
 * Explore-facing use cases over [Directory]. Rails load sequentially because
 * the directory client applies a global request spacing. A single failed rail
 * becomes an empty rail; only a total rail outage is surfaced as an error.
 */
class ExploreRepository(private val directory: Directory) : ExploreSource {

    override suspend fun home(filters: StationFilters): HomeFeed {
        var failures = 0
        var lastFailure: DirectoryException? = null
        var fromCache = false

        suspend fun load(kind: Discovery): List<Station> = try {
            val result = directory.discovery(kind, filters, HOME_RAIL_LIMIT)
            if (result.fromCache) fromCache = true
            result.data
        } catch (e: DirectoryException) {
            failures++
            lastFailure = e
            emptyList()
        }

        val trending = load(Discovery.TRENDING)
        val loved = load(Discovery.MOST_LOVED)
        val quality = load(Discovery.BEST_QUALITY)
        val verified = load(Discovery.RECENTLY_VERIFIED)

        if (failures == Discovery.entries.size) {
            throw checkNotNull(lastFailure)
        }
        return HomeFeed(
            trending = trending,
            loved = loved,
            quality = quality,
            verified = verified,
            fromCache = fromCache,
        )
    }

    override suspend fun search(
        query: String,
        filters: StationFilters,
        offset: Int,
    ): DirectoryResult<List<Station>> = directory.search(query, filters, offset = offset)

    override suspend fun spin(filters: StationFilters): DirectoryResult<Station?> = directory.random(filters)

    suspend fun byCountry(
        code: String,
        filters: StationFilters,
        limit: Int = 100,
    ): DirectoryResult<List<Station>> =
        directory.search("", filters.copy(countryCode = code), limit = limit)

    suspend fun byGenre(
        tag: String,
        filters: StationFilters,
        limit: Int = 100,
    ): DirectoryResult<List<Station>> =
        directory.search("", filters.copy(genreTag = tag), limit = limit)

    override suspend fun countries(): DirectoryResult<List<CountryOption>> = directory.countries()

    override suspend fun languages(): DirectoryResult<List<LanguageOption>> = directory.languages()

    /**
     * The curated genres, in their documented order, limited to tags the
     * directory actually knows. A directory failure falls back to the full
     * curated list so the picker still works offline.
     */
    override suspend fun genres(): List<String> {
        val available = try {
            directory.genres(limit = GENRE_TAG_LIMIT).data
        } catch (_: DirectoryException) {
            return ExploreDefaults.genres
        }.mapTo(HashSet()) { it.name.trim().lowercase() }
        return ExploreDefaults.genres.filter { it in available }
    }

    private companion object {
        const val HOME_RAIL_LIMIT = 24
        const val GENRE_TAG_LIMIT = 500
    }
}
