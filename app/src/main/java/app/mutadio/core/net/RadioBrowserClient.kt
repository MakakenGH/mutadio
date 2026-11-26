package app.mutadio.core.net

import app.mutadio.core.data.DirectoryCache
import app.mutadio.core.data.DirectoryResult
import app.mutadio.core.explore.DiscoveryQuery
import app.mutadio.core.model.Discovery
import app.mutadio.core.model.Station
import app.mutadio.core.model.StationFilters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import okhttp3.CacheControl
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * radio-browser.info client with mirror failover, a polite global request
 * spacing, local filtering and a disk fallback for outages. Per-method cache
 * TTLs bound how long a body may be reused as an outage fallback: an entry is
 * served only within seven TTLs, after which the live failure is surfaced.
 */
class RadioBrowserClient(
    private val cache: DirectoryCache,
    mirrors: List<String> = DEFAULT_MIRRORS,
    private val httpClient: OkHttpClient = HttpFactory.client,
    private val sleeper: suspend (Long) -> Unit = { delay(it) },
    private val clock: () -> Long = System::currentTimeMillis,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : Directory {

    private val selector = MirrorSelector(mirrors)
    private val rateMutex = Mutex()
    private var lastRequestAt: Long? = null

    override suspend fun search(
        query: String,
        filters: StationFilters,
        limit: Int,
        offset: Int,
    ): DirectoryResult<List<Station>> {
        val params = buildList {
            query.trim().takeIf { it.isNotEmpty() }?.let { add("name" to it) }
            addAll(stationParams(filters))
            add("hidebroken" to "true")
            add("limit" to limit.toString())
            add("offset" to offset.toString())
        }
        return cached(
            key = cacheKey(SEARCH_PATH, params),
            ttlMs = TTL_SEARCH,
            decode = { filterStations(decodeStations(it), filters) },
        ) {
            get(SEARCH_PATH, params)
        }
    }

    override suspend fun discovery(
        kind: Discovery,
        filters: StationFilters,
        limit: Int,
    ): DirectoryResult<List<Station>> {
        val query = DiscoveryQuery.build(kind, filters, limit)
        return cached(
            key = cacheKey(SEARCH_PATH, query),
            ttlMs = TTL_DISCOVERY,
            decode = { filterStations(decodeStations(it), filters) },
        ) {
            get(SEARCH_PATH, query)
        }
    }

    override suspend fun mapLayer(
        filters: StationFilters,
        limit: Int,
    ): DirectoryResult<List<Station>> {
        if (limit <= 0) return DirectoryResult(emptyList(), fromCache = false)

        val baseParams = buildList {
            addAll(stationParams(filters))
            add("has_geo_info" to "true")
            add("order" to "votes")
            add("reverse" to "true")
            add("hidebroken" to "true")
        }
        val key = cacheKey(SEARCH_PATH, baseParams + ("limit" to limit.toString()))
        return cached(
            key = key,
            ttlMs = TTL_MAP,
            decode = { body -> filterStations(decodeStations(body), filters, limit) },
        ) {
            val collected = mutableListOf<StationDto>()
            val seenIds = mutableSetOf<String>()
            var offset = 0
            while (true) {
                val body = get(
                    SEARCH_PATH,
                    baseParams + listOf(
                        "limit" to PAGE_SIZE.toString(),
                        "offset" to offset.toString(),
                    ),
                )
                val page = withContext(ioDispatcher) { decodeStations(body) }
                if (page.isEmpty()) break
                val newDtos = page.filter { seenIds.add(it.stationUuid) }
                if (newDtos.isEmpty()) break
                collected += newDtos
                offset += page.size
                if (filterStations(collected, filters, limit).size >= limit) break
            }
            withContext(ioDispatcher) {
                directoryJson.encodeToString(ListSerializer(StationDto.serializer()), collected)
            }
        }
    }

    override suspend fun random(filters: StationFilters): DirectoryResult<Station?> {
        val params = buildList {
            addAll(stationParams(filters))
            add("hidebroken" to "true")
            add("order" to "random")
            add("limit" to RANDOM_POOL_SIZE.toString())
        }
        return cached(
            key = cacheKey(SEARCH_PATH, params),
            ttlMs = TTL_RANDOM,
            decode = { body -> filterStations(decodeStations(body), filters).firstOrNull() },
        ) {
            get(SEARCH_PATH, params)
        }
    }

    override suspend fun station(id: String): DirectoryResult<Station?> {
        val path = "$STATIONS_PATH/byuuid/${id.trim()}"
        return cached(
            key = cacheKey(path, emptyList()),
            ttlMs = TTL_STATION,
            decode = { body -> decodeStations(body).firstOrNull()?.toStation() },
        ) {
            get(path, emptyList())
        }
    }

    override suspend fun countries(): DirectoryResult<List<CountryOption>> = cached(
        key = cacheKey(COUNTRIES_PATH, emptyList()),
        ttlMs = TTL_TAXONOMY,
        decode = ::decodeCountries,
    ) {
        get(COUNTRIES_PATH, emptyList())
    }

    override suspend fun languages(): DirectoryResult<List<LanguageOption>> = cached(
        key = cacheKey(LANGUAGES_PATH, emptyList()),
        ttlMs = TTL_TAXONOMY,
        decode = ::decodeLanguages,
    ) {
        get(LANGUAGES_PATH, emptyList())
    }

    override suspend fun genres(limit: Int): DirectoryResult<List<TagOption>> {
        val params = buildList {
            add("hidebroken" to "true")
            add("order" to "stationcount")
            add("reverse" to "true")
            if (limit > 0) add("limit" to limit.toString())
        }
        val take = limit.coerceAtLeast(0)
        return cached(
            key = cacheKey(TAGS_PATH, params),
            ttlMs = TTL_TAXONOMY,
            decode = { body -> decodeTags(body).take(take) },
        ) {
            get(TAGS_PATH, params)
        }
    }

    override suspend fun stats(): DirectoryResult<DirectoryStats> = cached(
        key = cacheKey(STATS_PATH, emptyList()),
        ttlMs = TTL_STATS,
        decode = { body ->
            val dto = directoryJson.decodeFromString(StatsDto.serializer(), body)
            DirectoryStats(
                stations = dto.stations,
                countries = dto.countries,
                languages = dto.languages,
                tags = dto.tags,
            )
        },
    ) {
        get(STATS_PATH, emptyList())
    }

    private suspend fun <T> cached(
        key: String,
        ttlMs: Long,
        decode: (String) -> T,
        request: suspend () -> String,
    ): DirectoryResult<T> {
        try {
            val body = try {
                request()
            } catch (e: DirectoryException) {
                throw e
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw DirectoryException.Parse(e)
            }
            val data = try {
                withContext(ioDispatcher) { decode(body) }
            } catch (e: DirectoryException) {
                throw e
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw DirectoryException.Parse(e)
            }
            try {
                withContext(ioDispatcher) { cache.write(key, body) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // A cache write failure must not hide a successful directory read.
            }
            return DirectoryResult(data, fromCache = false)
        } catch (e: DirectoryException) {
            val cached = withContext(ioDispatcher) {
                val cachedBody = cache.readStale(
                    key = key,
                    maxAgeMs = ttlMs * STALE_REUSE_MULTIPLIER,
                ) ?: return@withContext null
                try {
                    decode(cachedBody)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            }
            if (cached != null) {
                return DirectoryResult(cached, fromCache = true)
            }
            throw e
        }
    }

    private suspend fun get(path: String, params: List<Pair<String, String>>): String =
        getWithUrl { base -> buildUrl(base, path, params) }

    private suspend fun get(path: String, query: String): String =
        getWithUrl { base -> buildUrl(base, path, query) }

    private suspend fun getWithUrl(urlFor: (String) -> HttpUrl): String {
        var lastFailure: DirectoryException? = null
        repeat(selector.size) {
            val base = selector.current()
            throttle()
            val request = Request.Builder()
                .url(urlFor(base))
                .header("User-Agent", USER_AGENT)
                // The client's own TTL cache is the only outage fallback.
                // Letting OkHttp serve a stale cached body would hide the
                // offline badge and present old data as live.
                .cacheControl(CacheControl.FORCE_NETWORK)
                .build()

            when (val outcome = withContext(ioDispatcher) { execute(request) }) {
                is Outcome.Success -> return outcome.body
                is Outcome.Retry -> {
                    lastFailure = outcome.error
                    selector.advance()
                }
                is Outcome.Fail -> throw outcome.error
            }
        }
        throw lastFailure ?: DirectoryException.Offline(null)
    }

    private fun execute(request: Request): Outcome = try {
        httpClient.newCall(request).execute().use { response ->
            when {
                response.isSuccessful -> Outcome.Success(response.body?.string().orEmpty())
                response.code in 500..599 -> Outcome.Retry(DirectoryException.Server(response.code))
                else -> Outcome.Fail(DirectoryException.Server(response.code))
            }
        }
    } catch (e: IOException) {
        Outcome.Retry(DirectoryException.Offline(e))
    }

    private suspend fun throttle() {
        rateMutex.withLock {
            val now = clock()
            lastRequestAt?.let { previous ->
                val wait = MIN_REQUEST_GAP_MS - (now - previous)
                if (wait > 0) sleeper(wait)
            }
            lastRequestAt = clock()
        }
    }

    private fun stationParams(filters: StationFilters): List<Pair<String, String>> = buildList {
        filters.countryCode?.trim()?.takeIf { it.isNotEmpty() }?.let { add("countrycode" to it) }
        filters.language?.trim()?.takeIf { it.isNotEmpty() }?.let { add("language" to it) }
        filters.genreTag?.trim()?.takeIf { it.isNotEmpty() }?.let { add("tag" to it) }
        filters.codec?.trim()?.takeIf { it.isNotEmpty() }?.let { add("codec" to it) }
        if (filters.minBitrateKbps > 0) add("bitrateMin" to filters.minBitrateKbps.toString())
        if (filters.httpsOnly) add("is_https" to "true")
    }

    private fun filterStations(
        dtos: List<StationDto>,
        filters: StationFilters,
        limit: Int = Int.MAX_VALUE,
    ): List<Station> {
        val seen = HashSet<String>()
        return dtos.asSequence()
            .filter { dto ->
                val playUrl = (dto.resolvedUrl?.trim()?.takeIf { it.isNotEmpty() }
                    ?: dto.url.trim())
                // A station is only tunable through an HTTP(S) stream. This is
                // independent of httpsOnly: ftp:// and junk URLs must never
                // reach the queue and leave old audio under a Failed screen.
                val httpScheme = playUrl.startsWith("http://", ignoreCase = true) ||
                    playUrl.startsWith("https://", ignoreCase = true)
                httpScheme &&
                    (!filters.httpsOnly ||
                        (playUrl.startsWith("https://", ignoreCase = true) &&
                            dto.sslError == 0)) &&
                    (filters.includeHls || dto.hls == 0) &&
                    dto.bitrate >= filters.minBitrateKbps
            }
            .filter { dto -> seen.add(dto.stationUuid) }
            .map { it.toStation() }
            .take(limit)
            .toList()
    }

    private fun decodeStations(body: String): List<StationDto> =
        directoryJson.decodeFromString(ListSerializer(StationDto.serializer()), body)

    private fun decodeCountries(body: String): List<CountryOption> =
        directoryJson.decodeFromString(ListSerializer(CountryDto.serializer()), body)
            .mapNotNull { dto ->
                val code = dto.iso3166?.trim()?.uppercase().orEmpty()
                val name = dto.name.trim()
                if (code.length == 2 && code.all { it in 'A'..'Z' } && name.isNotEmpty() && dto.stationCount > 0) {
                    CountryOption(code = code, name = name, stationCount = dto.stationCount)
                } else {
                    null
                }
            }

    private fun decodeLanguages(body: String): List<LanguageOption> =
        directoryJson.decodeFromString(ListSerializer(LanguageDto.serializer()), body)
            .mapNotNull { dto ->
                val name = dto.name.trim()
                val junk = name.isEmpty() ||
                    name.first().isDigit() ||
                    '#' in name ||
                    '+' in name
                if (junk || dto.stationCount <= 0) {
                    null
                } else {
                    LanguageOption(
                        name = name,
                        iso639 = dto.iso639?.trim()?.takeIf { it.isNotEmpty() },
                        stationCount = dto.stationCount,
                    )
                }
            }

    private fun decodeTags(body: String): List<TagOption> =
        directoryJson.decodeFromString(ListSerializer(TagDto.serializer()), body)
            .mapNotNull { dto ->
                val name = dto.name.trim()
                if (name.isEmpty() || name.length > MAX_TAG_LENGTH || dto.stationCount <= 0) {
                    null
                } else {
                    TagOption(name = name, stationCount = dto.stationCount)
                }
            }
            .sortedWith(compareByDescending<TagOption> { it.stationCount }.thenBy { it.name })

    private fun cacheKey(path: String, params: List<Pair<String, String>>): String =
        cacheKey(buildUrl(selector.current(), path, params))

    private fun cacheKey(path: String, query: String): String =
        cacheKey(buildUrl(selector.current(), path, query))

    private fun cacheKey(url: HttpUrl): String {
        val query = url.encodedQuery
        return if (query.isNullOrEmpty()) url.encodedPath else "${url.encodedPath}?$query"
    }

    private fun buildUrl(base: String, path: String, params: List<Pair<String, String>>): HttpUrl {
        val builder = baseBuilder(base)
        builder.addPathSegments(path.trim('/'))
        params.forEach { (name, value) -> builder.addQueryParameter(name, value) }
        return builder.build()
    }

    private fun buildUrl(base: String, path: String, query: String): HttpUrl {
        val builder = baseBuilder(base)
        builder.addPathSegments(path.trim('/'))
        if (query.isNotEmpty()) builder.encodedQuery(query)
        return builder.build()
    }

    private fun baseBuilder(base: String): HttpUrl.Builder =
        "$base/".toHttpUrlOrNull()
            ?.newBuilder()
            ?: throw DirectoryException.Offline(IllegalArgumentException("invalid directory mirror: $base"))

    private sealed interface Outcome {
        data class Success(val body: String) : Outcome
        data class Retry(val error: DirectoryException) : Outcome
        data class Fail(val error: DirectoryException) : Outcome
    }

    companion object {
        val DEFAULT_MIRRORS = listOf(
            "https://de1.api.radio-browser.info",
            "https://nl1.api.radio-browser.info",
            "https://at1.api.radio-browser.info",
        )

        const val USER_AGENT = "Mutadio/0.1 (Android)"

        private const val SEARCH_PATH = "json/stations/search"
        private const val STATIONS_PATH = "json/stations"
        private const val COUNTRIES_PATH = "json/countries"
        private const val LANGUAGES_PATH = "json/languages"
        private const val TAGS_PATH = "json/tags"
        private const val STATS_PATH = "json/stats"

        private const val MIN_REQUEST_GAP_MS = 300L
        private const val STALE_REUSE_MULTIPLIER = 7L
        private const val RANDOM_POOL_SIZE = 20
        private const val PAGE_SIZE = 100
        private const val MAX_TAG_LENGTH = 40

        private const val MINUTE_MS = 60L * 1000L
        private const val HOUR_MS = 60L * MINUTE_MS
        private const val DAY_MS = 24L * HOUR_MS

        private const val TTL_SEARCH = DAY_MS
        private const val TTL_DISCOVERY = DAY_MS
        private const val TTL_MAP = DAY_MS
        private const val TTL_STATION = DAY_MS
        private const val TTL_TAXONOMY = 7L * DAY_MS
        private const val TTL_STATS = HOUR_MS
        private const val TTL_RANDOM = 10L * MINUTE_MS
    }
}
