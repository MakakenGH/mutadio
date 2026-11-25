package app.mutadio.ui.library

import app.mutadio.core.data.LibraryRepository
import app.mutadio.core.model.Station
import app.mutadio.testutil.MainDispatcherRule
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private var now = 1_000L

    private fun repository(): LibraryRepository = LibraryRepository(
        file = File(temporaryFolder.root, "library.json"),
        clock = { now },
    )

    @Test
    fun `favourites and recents are sorted newest first`() = runTest {
        val repository = repository()
        val older = station("older")
        val newer = station("newer")
        now = 2_000L
        repository.toggleFavourite(older)
        now = 3_000L
        repository.toggleFavourite(newer)
        now = 1_500L
        repository.recordPlayed(newer)
        now = 1_000L
        repository.recordPlayed(older)

        val viewModel = LibraryViewModel(repository)
        advanceUntilIdle()

        assertThat(viewModel.state.value.favourites.map { it.station.id })
            .containsExactly("newer", "older")
            .inOrder()
        assertThat(viewModel.state.value.recents.map { it.station.id })
            .containsExactly("newer", "older")
            .inOrder()
    }

    @Test
    fun `toggling a favourite updates the state and removes it`() = runTest {
        val repository = repository()
        val viewModel = LibraryViewModel(repository)
        advanceUntilIdle()

        viewModel.toggleFavourite(station("one"))
        advanceUntilIdle()
        assertThat(viewModel.state.value.favourites.map { it.station.id }).containsExactly("one")

        viewModel.toggleFavourite(station("one"))
        advanceUntilIdle()
        assertThat(viewModel.state.value.favourites).isEmpty()
    }

    @Test
    fun `recording a play updates recents without network access`() = runTest {
        val repository = repository()
        val viewModel = LibraryViewModel(repository)
        advanceUntilIdle()

        viewModel.recordPlayed(station("one"))
        advanceUntilIdle()

        assertThat(viewModel.state.value.recents.map { it.station.id }).containsExactly("one")
        assertThat(repository.library.value.recents).hasSize(1)
    }

    @Test
    fun `export produces the local library json`() = runTest {
        val repository = repository()
        val viewModel = LibraryViewModel(repository)
        advanceUntilIdle()
        viewModel.toggleFavourite(station("one"))

        val json = viewModel.exportJson()

        assertThat(json).contains("\"favourites\"")
        assertThat(json).contains("\"one\"")
    }

    private fun station(id: String): Station = Station(
        id = id,
        name = "Station $id",
        url = "https://example.com/$id.mp3",
        resolvedUrl = null,
        homepage = null,
        faviconUrl = null,
        tags = emptyList(),
        country = "Germany",
        countryCode = "DE",
        languages = listOf("german"),
        votes = 0,
        codec = "MP3",
        bitrateKbps = 128,
        isHls = false,
        lastCheckOk = true,
        clickTrend = 0,
        latitude = null,
        longitude = null,
    )
}
