package app.mutadio.core.net

import app.mutadio.core.data.DirectoryCache
import app.mutadio.core.model.Discovery
import app.mutadio.core.model.StationFilters
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RadioBrowserClientTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var cache: DirectoryCache
    private lateinit var httpClient: OkHttpClient
    private lateinit var mirrorA: MockWebServer
    private lateinit var mirrorB: MockWebServer
    private lateinit var client: RadioBrowserClient
    private var cacheNow = 1_700_000_000_000L

    @Before
    fun setUp() {
        cache = DirectoryCache(temporaryFolder.newFolder("directory-cache")) { cacheNow }
        httpClient = HttpFactory.create(temporaryFolder.newFolder("http-cache"))
        mirrorA = MockWebServer().apply { start() }
        mirrorB = MockWebServer().apply { start() }
        client = newClient(listOf(mirrorA, mirrorB))
    }

    @After
    fun tearDown() {
        httpClient.dispatcher.executorService.shutdown()
        httpClient.connectionPool.evictAll()
        mirrorA.shutdown()
        mirrorB.shutdown()
    }

    @Test
    fun `mirror a 503 fails over to b and b is remembered`() = runTest {
        mirrorA.enqueue(MockResponse().setResponseCode(503))
        mirrorB.enqueueJson(fixtureBody())

        val first = client.search("jazz", StationFilters())

        assertThat(first.fromCache).isFalse()
        assertThat(first.data.map { it.id }).containsExactly("station-1", "station-3").inOrder()

        val request = mirrorA.takeRequest()
        assertThat(request.getHeader("User-Agent")).isEqualTo("Mutadio/0.1 (Android)")
        assertThat(request.path).contains("/json/stations/search")
        assertThat(request.requestUrl!!.queryParameter("name")).isEqualTo("jazz")

        mirrorB.enqueueJson(fixtureBody())
        client.search("jazz", StationFilters())

        assertThat(mirrorA.requestCount).isEqualTo(1)
        assertThat(mirrorB.requestCount).isEqualTo(2)
    }

    @Test
    fun `search sends filters and rate-limit friendly defaults`() = runTest {
        mirrorA.enqueueJson(fixtureBody())

        client.search(
            query = "  jazz  ",
            filters = StationFilters(
                countryCode = "DE",
                language = "german",
                genreTag = "smooth",
                codec = "MP3",
                minBitrateKbps = 64,
                httpsOnly = true,
            ),
            limit = 25,
            offset = 10,
        )

        val url = mirrorA.takeRequest().requestUrl!!
        assertThat(url.queryParameter("name")).isEqualTo("jazz")
        assertThat(url.queryParameter("countrycode")).isEqualTo("DE")
        assertThat(url.queryParameter("language")).isEqualTo("german")
        assertThat(url.queryParameter("tag")).isEqualTo("smooth")
        assertThat(url.queryParameter("codec")).isEqualTo("MP3")
        assertThat(url.queryParameter("bitrateMin")).isEqualTo("64")
        assertThat(url.queryParameter("is_https")).isEqualTo("true")
        assertThat(url.queryParameter("hidebroken")).isEqualTo("true")
        assertThat(url.queryParameter("limit")).isEqualTo("25")
        assertThat(url.queryParameter("offset")).isEqualTo("10")
    }

    @Test
    fun `discovery sends the rail ordering`() = runTest {
        mirrorA.enqueueJson(fixtureBody())

        client.discovery(Discovery.TRENDING, StationFilters())

        val url = mirrorA.takeRequest().requestUrl!!
        assertThat(url.queryParameter("order")).isEqualTo("clicktrend")
        assertThat(url.queryParameter("reverse")).isEqualTo("true")
        assertThat(url.queryParameter("hidebroken")).isEqualTo("true")
        assertThat(url.queryParameter("limit")).isEqualTo("24")
    }

    @Test
    fun `discovery uses the shared canonical query`() = runTest {
        mirrorA.enqueueJson(fixtureBody())

        client.discovery(
            kind = Discovery.BEST_QUALITY,
            filters = StationFilters(
                countryCode = "DE",
                language = "german",
                genreTag = "jazz",
                codec = "MP3",
                httpsOnly = true,
            ),
            limit = 12,
        )

        assertThat(mirrorA.takeRequest().requestUrl!!.encodedQuery).isEqualTo(
            "bitrateMin=192&codec=MP3&countrycode=DE&hidebroken=true&is_https=true" +
                "&language=german&limit=12&offset=0&order=bitrate&reverse=true&tag=jazz",
        )
    }

    @Test
    fun `io failure with a warm cache returns cached data`() = runTest {
        val solo = newClient(listOf(mirrorA))
        mirrorA.enqueueJson(fixtureBody())
        val fresh = solo.search("jazz", StationFilters())

        mirrorA.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        val cached = solo.search("jazz", StationFilters())

        assertThat(cached.fromCache).isTrue()
        assertThat(cached.data).isEqualTo(fresh.data)
    }

    @Test
    fun `stale cache is served only inside the offline reuse horizon`() = runTest {
        val solo = newClient(listOf(mirrorA))
        mirrorA.enqueueJson(fixtureBody())
        val fresh = solo.search("jazz", StationFilters())

        // Older than the 24 h fresh TTL, but inside the 7 x TTL outage horizon.
        cacheNow += 6L * DAY_MS
        mirrorA.enqueue(MockResponse().setResponseCode(503))
        val cached = solo.search("jazz", StationFilters())

        assertThat(cached.fromCache).isTrue()
        assertThat(cached.data).isEqualTo(fresh.data)

        // Beyond 7 x 24 h the body is too old to present as current.
        cacheNow += 2L * DAY_MS
        mirrorA.enqueue(MockResponse().setResponseCode(503))
        val error = runCatching { solo.search("jazz", StationFilters()) }.exceptionOrNull()

        assertThat(error).isInstanceOf(DirectoryException.Server::class.java)
        assertThat((error as DirectoryException.Server).code).isEqualTo(503)
    }

    @Test
    fun `io failure without cache throws offline`() = runTest {
        val solo = newClient(listOf(mirrorA), DirectoryCache(temporaryFolder.newFolder("empty-cache")))
        mirrorA.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))

        val error = runCatching { solo.search("jazz", StationFilters()) }.exceptionOrNull()

        assertThat(error).isInstanceOf(DirectoryException.Offline::class.java)
    }

    @Test
    fun `all mirrors 5xx throws server`() = runTest {
        mirrorA.enqueue(MockResponse().setResponseCode(503))
        mirrorB.enqueue(MockResponse().setResponseCode(502))

        val error = runCatching { client.countries() }.exceptionOrNull()

        assertThat(error).isInstanceOf(DirectoryException.Server::class.java)
        assertThat((error as DirectoryException.Server).code).isEqualTo(502)
    }

    @Test
    fun `parse failure with warm cache returns stale data`() = runTest {
        mirrorA.enqueueJson(fixtureBody())
        val fresh = client.search("jazz", StationFilters())

        mirrorA.enqueueJson("{not a station list")
        val stale = client.search("jazz", StationFilters())

        assertThat(stale.fromCache).isTrue()
        assertThat(stale.data).isEqualTo(fresh.data)
    }

    @Test
    fun `parse failure without cache throws parse`() = runTest {
        val isolated = newClient(
            listOf(mirrorA),
            DirectoryCache(temporaryFolder.newFolder("parse-cache")),
        )
        mirrorA.enqueueJson("{not a station list")

        val error = runCatching { isolated.search("jazz", StationFilters()) }.exceptionOrNull()

        assertThat(error).isInstanceOf(DirectoryException.Parse::class.java)
    }

    @Test
    fun `httpsOnly drops plain and ssl-error stations`() = runTest {
        val body = """
            [
              $STATION_SECURE,
              $STATION_SSL_ERROR,
              $STATION_PLAIN,
              $STATION_FTP
            ]
        """.trimIndent()

        mirrorA.enqueueJson(body)
        val secure = client.search("", StationFilters(httpsOnly = true))

        assertThat(secure.data.map { it.id }).containsExactly("secure")

        mirrorA.enqueueJson(body)
        val anyScheme = client.search("", StationFilters(httpsOnly = false))

        assertThat(anyScheme.data.map { it.id })
            .containsExactly("secure", "ssl-error", "plain")
            .inOrder()
    }

    @Test
    fun `non-http stations are dropped even when httpsOnly is off`() = runTest {
        mirrorA.enqueueJson(
            """
            [
              $STATION_PLAIN,
              $STATION_FTP
            ]
            """.trimIndent(),
        )

        val result = client.search("", StationFilters(httpsOnly = false))

        assertThat(result.data.map { it.id }).containsExactly("plain")
    }

    @Test
    fun `directory requests bypass the OkHttp cache`() = runTest {
        val cacheDir = temporaryFolder.newFolder("force-network-http-cache")
        val cachedHttp = HttpFactory.create(cacheDir)
        val solo = RadioBrowserClient(
            cache = DirectoryCache(temporaryFolder.newFolder("force-network-directory-cache")),
            mirrors = listOf(mirrorA.url("/").toString()),
            httpClient = cachedHttp,
            sleeper = {},
        )
        try {
            mirrorA.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setHeader("Content-Type", "application/json")
                    .setHeader("Cache-Control", "public, max-age=300")
                    .setBody("[${stationJson("first", 1.0, 2.0)}]"),
            )
            mirrorA.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setHeader("Content-Type", "application/json")
                    .setHeader("Cache-Control", "public, max-age=300")
                    .setBody("[${stationJson("second", 1.0, 2.0)}]"),
            )

            val first = solo.search("same-query", StationFilters())
            val second = solo.search("same-query", StationFilters())

            assertThat(first.data.map { it.id }).containsExactly("first")
            assertThat(second.data.map { it.id }).containsExactly("second")
            assertThat(mirrorA.requestCount).isEqualTo(2)
        } finally {
            cachedHttp.dispatcher.executorService.shutdown()
            cachedHttp.connectionPool.evictAll()
        }
    }

    @Test
    fun `cancellation during a throttled request is not wrapped as a parse error`() = runTest {
        val cancelling = RadioBrowserClient(
            cache = DirectoryCache(temporaryFolder.newFolder("cancel-directory-cache")),
            mirrors = listOf(mirrorA.url("/").toString()),
            httpClient = httpClient,
            sleeper = { throw CancellationException("stop") },
        )
        mirrorA.enqueueJson(fixtureBody())
        cancelling.search("first", StationFilters())

        val error = runCatching {
            cancelling.search("second", StationFilters())
        }.exceptionOrNull()

        assertThat(error).isInstanceOf(CancellationException::class.java)
    }

    @Test
    fun `includeHls and minimum bitrate filter the station list`() = runTest {
        mirrorA.enqueueJson(fixtureBody())
        val noHls = client.search("", StationFilters(includeHls = false))
        assertThat(noHls.data.map { it.id }).containsExactly("station-1")

        mirrorA.enqueueJson(fixtureBody())
        val highBitrate = client.search("", StationFilters(minBitrateKbps = 200))
        assertThat(highBitrate.data.map { it.id }).containsExactly("station-3")
    }

    @Test
    fun `map layer sends geo ordering and pages with offset`() = runTest {
        mirrorA.enqueueJson(stationPage(0 until 100))
        mirrorA.enqueueJson(stationPage(100 until 101))

        val result = client.mapLayer(StationFilters(), limit = 101)

        assertThat(result.fromCache).isFalse()
        assertThat(result.data).hasSize(101)
        assertThat(result.data.map { it.id }.toSet()).hasSize(101)

        val first = mirrorA.takeRequest().requestUrl!!
        assertThat(first.queryParameter("has_geo_info")).isEqualTo("true")
        assertThat(first.queryParameter("order")).isEqualTo("votes")
        assertThat(first.queryParameter("reverse")).isEqualTo("true")
        assertThat(first.queryParameter("hidebroken")).isEqualTo("true")
        assertThat(first.queryParameter("offset")).isEqualTo("0")
        assertThat(first.queryParameter("limit")).isEqualTo("100")

        val second = mirrorA.takeRequest().requestUrl!!
        assertThat(second.queryParameter("offset")).isEqualTo("100")
        assertThat(second.queryParameter("has_geo_info")).isEqualTo("true")
    }

    @Test
    fun `taxonomy responses are sanitised`() = runTest {
        mirrorA.enqueueJson(
            """
            [
              {"name":"Germany","iso_3166_1":"DE","stationcount":100},
              {"name":"Three Letters","iso_3166_1":"DEU","stationcount":5},
              {"name":"Empty","iso_3166_1":"FR","stationcount":0},
              {"name":"Missing Code","stationcount":3}
            ]
            """.trimIndent(),
        )
        mirrorA.enqueueJson(
            """
            [
              {"name":"german","iso_639":"de","stationcount":20},
              {"name":"#japan","iso_639":"ja","stationcount":10},
              {"name":"+7 languages","iso_639":null,"stationcount":2},
              {"name":"1abc","iso_639":null,"stationcount":1},
              {"name":"english","stationcount":5}
            ]
            """.trimIndent(),
        )
        mirrorA.enqueueJson(
            """
            [
              {"name":"jazz","stationcount":10},
              {"name":"   ","stationcount":5},
              {"name":"${"x".repeat(80)}","stationcount":4}
            ]
            """.trimIndent(),
        )

        val countries = client.countries()
        val languages = client.languages()
        val tags = client.genres()

        assertThat(countries.data).containsExactly(CountryOption("DE", "Germany", 100))
        assertThat(languages.data.map { it.name }).containsExactly("german", "english").inOrder()
        assertThat(languages.data.map { it.iso639 }).containsExactly("de", null).inOrder()
        assertThat(tags.data).containsExactly(TagOption("jazz", 10))
    }

    @Test
    fun `stats maps the aggregate counters`() = runTest {
        mirrorA.enqueueJson(
            """{"stations":50000,"countries":200,"languages":300,"tags":400,"stations_broken":10}""",
        )

        val stats = client.stats()

        assertThat(stats.data).isEqualTo(DirectoryStats(50000, 200, 300, 400))
        assertThat(stats.fromCache).isFalse()
    }

    @Test
    fun `station lookup maps by uuid and empty result is null`() = runTest {
        mirrorA.enqueueJson(
            """
            [
              $STATION_SECURE
            ]
            """.trimIndent(),
        )
        val found = client.station("secure")
        assertThat(found.data?.id).isEqualTo("secure")
        assertThat(found.data?.name).isEqualTo("Secure Radio")

        mirrorA.enqueueJson("[]")
        val missing = client.station("missing")
        assertThat(missing.data).isNull()
    }

    @Test
    fun `random returns the first station that passes filters`() = runTest {
        mirrorA.enqueueJson(fixtureBody())

        val result = client.random(StationFilters(httpsOnly = false))

        assertThat(result.data?.id).isEqualTo("station-1")
        assertThat(mirrorA.takeRequest().requestUrl!!.queryParameter("order")).isEqualTo("random")
    }

    private fun newClient(
        mirrors: List<MockWebServer>,
        cache: DirectoryCache = this.cache,
    ): RadioBrowserClient = RadioBrowserClient(
        cache = cache,
        mirrors = mirrors.map { it.url("/").toString() },
        httpClient = httpClient,
        sleeper = {},
    )

    private fun MockWebServer.enqueueJson(body: String) {
        enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody(body),
        )
    }

    private fun fixtureBody(): String =
        checkNotNull(javaClass.getResource("/fixtures/stations.json")).readText()

    private fun stationJson(id: String, latitude: Double, longitude: Double): String =
        """
        {"stationuuid":"$id","name":"Station $id","url":"https://stream.example/$id",
         "url_resolved":"https://stream.example/$id","homepage":null,"favicon":null,
         "tags":"","country":"","countrycode":"","language":"","votes":1,"codec":"MP3",
         "bitrate":128,"hls":0,"lastcheckok":1,"clicktrend":0,"ssl_error":0,
         "geo_lat":$latitude,"geo_long":$longitude}
        """.trimIndent()

    private fun stationPage(ids: IntRange): String =
        ids.joinToString(prefix = "[", postfix = "]") { id ->
            stationJson("s$id", latitude = 10.0 + id * 0.001, longitude = 20.0)
        }

    private companion object {
        const val DAY_MS = 24L * 60L * 60L * 1000L

        val STATION_SECURE = """
            {"stationuuid":"secure","name":"Secure Radio","url":"https://secure.example/live",
             "url_resolved":"https://secure.example/live","homepage":null,"favicon":null,
             "tags":"","country":"","countrycode":"","language":"","votes":10,"codec":"MP3",
             "bitrate":128,"hls":0,"lastcheckok":1,"clicktrend":0,"ssl_error":0,
             "geo_lat":1.0,"geo_long":2.0}
        """.trimIndent()

        val STATION_SSL_ERROR = """
            {"stationuuid":"ssl-error","name":"Broken TLS","url":"https://broken.example/live",
             "url_resolved":null,"homepage":null,"favicon":null,"tags":"","country":"",
             "countrycode":"","language":"","votes":5,"codec":"MP3","bitrate":128,"hls":0,
             "lastcheckok":1,"clicktrend":0,"ssl_error":1,"geo_lat":null,"geo_long":null}
        """.trimIndent()

        val STATION_PLAIN = """
            {"stationuuid":"plain","name":"Plain Radio","url":"http://plain.example/live",
             "url_resolved":null,"homepage":null,"favicon":null,"tags":"","country":"",
             "countrycode":"","language":"","votes":1,"codec":"MP3","bitrate":128,"hls":0,
             "lastcheckok":1,"clicktrend":0,"ssl_error":0,"geo_lat":null,"geo_long":null}
        """.trimIndent()

        val STATION_FTP = """
            {"stationuuid":"ftp","name":"FTP Radio","url":"ftp://ftp.example/live",
             "url_resolved":null,"homepage":null,"favicon":null,"tags":"","country":"",
             "countrycode":"","language":"","votes":1,"codec":"MP3","bitrate":128,"hls":0,
             "lastcheckok":1,"clicktrend":0,"ssl_error":0,"geo_lat":null,"geo_long":null}
        """.trimIndent()
    }
}
