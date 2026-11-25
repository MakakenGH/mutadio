package app.mutadio.core.net

import app.mutadio.core.data.DirectoryResult
import app.mutadio.core.model.Discovery
import app.mutadio.core.model.Station
import app.mutadio.core.model.StationFilters

data class CountryOption(val code: String, val name: String, val stationCount: Int)

data class LanguageOption(val name: String, val iso639: String?, val stationCount: Int)

data class TagOption(val name: String, val stationCount: Int)

data class DirectoryStats(val stations: Int, val countries: Int, val languages: Int, val tags: Int)

sealed class DirectoryException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class Offline(cause: Throwable?) : DirectoryException("directory unreachable", cause)

    class Server(val code: Int) : DirectoryException("directory returned $code")

    class Parse(cause: Throwable) : DirectoryException("directory response unreadable", cause)
}

/**
 * The radio directory used by the explore surface. Implementations return
 * [DirectoryResult.fromCache] only when the directory was unreachable and a
 * previously stored body was substituted.
 */
interface Directory {
    suspend fun search(
        query: String,
        filters: StationFilters,
        limit: Int = 60,
        offset: Int = 0,
    ): DirectoryResult<List<Station>>

    suspend fun discovery(
        kind: Discovery,
        filters: StationFilters,
        limit: Int = 24,
    ): DirectoryResult<List<Station>>

    suspend fun mapLayer(filters: StationFilters, limit: Int = 500): DirectoryResult<List<Station>>

    suspend fun random(filters: StationFilters): DirectoryResult<Station?>

    suspend fun station(id: String): DirectoryResult<Station?>

    suspend fun countries(): DirectoryResult<List<CountryOption>>

    suspend fun languages(): DirectoryResult<List<LanguageOption>>

    suspend fun genres(limit: Int = 60): DirectoryResult<List<TagOption>>

    suspend fun stats(): DirectoryResult<DirectoryStats>
}
