package app.mutadio.core.data

import app.mutadio.core.model.Station
import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LibraryRepositoryTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private var now = 1_700_000_000_000L
    private val clock: () -> Long = { now }
    private val json = Json { ignoreUnknownKeys = true }

    private val libraryFile: File
        get() = File(temporaryFolder.root, "library.json")

    private fun repository(file: File = libraryFile): LibraryRepository =
        LibraryRepository(file, clock)

    @Test
    fun `toggle favourite adds then removes a station`() {
        val repository = repository()
        val station = station("one")

        repository.toggleFavourite(station)

        assertThat(repository.isFavourite("one")).isTrue()
        assertThat(repository.library.value.favourites.map { it.station.id })
            .containsExactly("one")
        assertThat(repository.library.value.favourites.single().station).isEqualTo(station)

        repository.toggleFavourite(station)

        assertThat(repository.isFavourite("one")).isFalse()
        assertThat(repository.library.value.favourites).isEmpty()
    }

    @Test
    fun `favourites are newest first`() {
        val repository = repository()
        val first = station("first")
        val second = station("second")

        repository.toggleFavourite(first)
        now += 1_000L
        repository.toggleFavourite(second)

        assertThat(repository.library.value.favourites.map { it.station.id })
            .containsExactly("second", "first")
            .inOrder()
        assertThat(repository.library.value.favourites.map { it.savedAtMs })
            .containsExactly(now, now - 1_000L)
            .inOrder()
    }

    @Test
    fun `recordPlayed moves an existing station to the front`() {
        val repository = repository()
        val first = station("first")
        val second = station("second")

        repository.recordPlayed(first)
        now += 1_000L
        repository.recordPlayed(second)
        now += 1_000L
        repository.recordPlayed(first)

        assertThat(repository.library.value.recents.map { it.station.id })
            .containsExactly("first", "second")
            .inOrder()
        assertThat(repository.library.value.recents.first().savedAtMs).isEqualTo(now)
    }

    @Test
    fun `recordPlayed trims recents to thirty and never duplicates`() {
        val repository = repository()

        repeat(31) { index ->
            repository.recordPlayed(station("station-$index"))
            now += 1_000L
        }

        val recents = repository.library.value.recents
        assertThat(recents).hasSize(30)
        assertThat(recents.map { it.station.id }).containsNoDuplicates()
        assertThat(recents.first().station.id).isEqualTo("station-30")
        assertThat(recents.map { it.station.id }).doesNotContain("station-0")

        repository.recordPlayed(station("station-30"))

        val afterReplay = repository.library.value.recents
        assertThat(afterReplay).hasSize(30)
        assertThat(afterReplay.map { it.station.id }).containsNoDuplicates()
        assertThat(afterReplay.first().station.id).isEqualTo("station-30")
    }

    @Test
    fun `second repository on the same file sees persisted state`() {
        val first = repository()
        first.toggleFavourite(station("favourite"))
        first.recordPlayed(station("played"))

        val second = repository()

        assertThat(second.isFavourite("favourite")).isTrue()
        assertThat(second.library.value.favourites.single().station.id)
            .isEqualTo("favourite")
        assertThat(second.library.value.recents.single().station.id).isEqualTo("played")
    }

    @Test
    fun `corrupt file starts empty`() {
        libraryFile.parentFile?.mkdirs()
        libraryFile.writeText("{not json")

        val repository = repository()

        assertThat(repository.library.value).isEqualTo(LibrarySnapshot())
    }

    @Test
    fun `missing file starts empty`() {
        val repository = repository()

        assertThat(repository.library.value).isEqualTo(LibrarySnapshot())
    }

    @Test
    fun `importJson persists and publishes a valid snapshot`() {
        val repository = repository()
        val snapshot = LibrarySnapshot(
            favourites = listOf(SavedStation(station("favourite"), 111L)),
            recents = listOf(SavedStation(station("recent"), 222L)),
        )

        val result = repository.importJson(json.encodeToString(snapshot))

        assertThat(result.isSuccess).isTrue()
        assertThat(repository.library.value).isEqualTo(snapshot)
        assertThat(repository().library.value).isEqualTo(snapshot)
    }

    @Test
    fun `importJson rejects malformed json and leaves the previous library intact`() {
        val repository = repository()
        repository.toggleFavourite(station("existing"))
        repository.recordPlayed(station("played"))
        val before = repository.library.value
        val exportedBefore = repository.exportJson()

        val result = repository.importJson("{not json")

        assertThat(result.isFailure).isTrue()
        assertThat(repository.library.value).isEqualTo(before)
        assertThat(repository.exportJson()).isEqualTo(exportedBefore)
        assertThat(repository().library.value).isEqualTo(before)
    }

    @Test
    fun `importJson rejects duplicate station ids and leaves the previous library intact`() {
        val repository = repository()
        repository.toggleFavourite(station("existing"))
        val before = repository.library.value
        val duplicate = LibrarySnapshot(
            favourites = listOf(
                SavedStation(station("same"), 1L),
                SavedStation(station("same"), 2L),
            ),
        )

        val result = repository.importJson(json.encodeToString(duplicate))

        assertThat(result.isFailure).isTrue()
        assertThat(repository.library.value).isEqualTo(before)
        assertThat(repository().library.value).isEqualTo(before)
    }

    @Test
    fun `exportJson round-trips through a fresh repository`() {
        val source = repository()
        source.toggleFavourite(station("favourite"))
        source.recordPlayed(station("recent"))
        val exported = source.exportJson()

        val target = repository(File(temporaryFolder.root, "other-library.json"))
        val result = target.importJson(exported)

        assertThat(result.isSuccess).isTrue()
        assertThat(target.library.value).isEqualTo(source.library.value)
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
}
