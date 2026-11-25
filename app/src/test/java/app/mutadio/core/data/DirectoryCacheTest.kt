package app.mutadio.core.data

import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DirectoryCacheTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private var now = 1_700_000_000_000L
    private val twentyFourHours = 24L * 60L * 60L * 1000L

    private fun newCache(): Pair<DirectoryCache, File> {
        val directory = temporaryFolder.newFolder()
        return DirectoryCache(directory) { now } to directory
    }

    @Test
    fun `write then read fresh`() {
        val (cache, _) = newCache()
        val key = "https://de1.api.radio-browser.info/json/stations/search?name=jazz"

        cache.write(key, """[{"stationuuid":"one"}]""")

        assertThat(cache.read(key, twentyFourHours)).isEqualTo("""[{"stationuuid":"one"}]""")
        assertThat(cache.readStale(key)).isEqualTo("""[{"stationuuid":"one"}]""")
    }

    @Test
    fun `read missing key is null`() {
        val (cache, _) = newCache()

        assertThat(cache.read("https://example.test/nothing", twentyFourHours)).isNull()
        assertThat(cache.readStale("https://example.test/nothing")).isNull()
    }

    @Test
    fun `expired entry is null when fresh but available as stale`() {
        val (cache, _) = newCache()
        val key = "https://de1.api.radio-browser.info/json/countries"
        val body = """[{"name":"Germany","iso_3166_1":"DE","stationcount":42}]"""

        cache.write(key, body)
        now += 25L * 60L * 60L * 1000L

        assertThat(cache.read(key, twentyFourHours)).isNull()
        assertThat(cache.readStale(key)).isEqualTo(body)
    }

    @Test
    fun `corrupt file yields null instead of throwing`() {
        val (cache, directory) = newCache()
        val key = "https://de1.api.radio-browser.info/json/tags"

        cache.write(key, """[{"name":"jazz"}]""")
        val stored = directory.listFiles().orEmpty().single()
        stored.writeText("{not json")

        assertThat(cache.read(key, twentyFourHours)).isNull()
        assertThat(cache.readStale(key)).isNull()
    }

    @Test
    fun `readStale honours an optional maximum age`() {
        val (cache, _) = newCache()
        val key = "https://de1.api.radio-browser.info/json/languages"
        val body = """[{"name":"german","stationcount":1}]"""

        cache.write(key, body)
        now += 6L * 24L * 60L * 60L * 1000L

        assertThat(cache.read(key, twentyFourHours)).isNull()
        assertThat(cache.readStale(key, 7L * twentyFourHours)).isEqualTo(body)

        now += 2L * 24L * 60L * 60L * 1000L

        assertThat(cache.readStale(key, 7L * twentyFourHours)).isNull()
        assertThat(cache.readStale(key)).isEqualTo(body)
    }

    @Test
    fun `body is stored under a sha-1 file name`() {
        val (cache, directory) = newCache()

        cache.write("https://de1.api.radio-browser.info/json/stats", """{"stations":10}""")

        val name = directory.listFiles().orEmpty().single().name
        assertThat(name).matches("[0-9a-f]{40}\\.json")
    }

    @Test
    fun `write replaces an existing entry`() {
        val (cache, _) = newCache()
        val key = "https://de1.api.radio-browser.info/json/stats"

        cache.write(key, """{"stations":10}""")
        now += 1_000L
        cache.write(key, """{"stations":11}""")

        assertThat(cache.read(key, twentyFourHours)).isEqualTo("""{"stations":11}""")
    }
}
