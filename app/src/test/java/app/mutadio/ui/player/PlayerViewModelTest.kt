package app.mutadio.ui.player

import app.mutadio.core.data.LibraryRepository
import app.mutadio.core.data.SettingsRepository
import app.mutadio.core.model.Station
import app.mutadio.playback.PlaybackSource
import app.mutadio.playback.PlaybackUiState
import app.mutadio.testutil.MainDispatcherRule
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var playback: FakePlaybackSource
    private lateinit var library: LibraryRepository
    private lateinit var settings: SettingsRepository
    private var fileIndex = 0

    @Test
    fun `tuning and buffering map to terse copy`() = runTest {
        val viewModel = createViewModel()

        playback.state.value = PlaybackUiState.Tuning(station)
        advanceUntilIdle()
        assertThat(viewModel.state.value.statusLine).isEqualTo("TUNING…")

        playback.state.value = PlaybackUiState.Buffering(station)
        advanceUntilIdle()
        assertThat(viewModel.state.value.statusLine).isEqualTo("BUFFERING…")
    }

    @Test
    fun `retrying maps to terse copy`() = runTest {
        val viewModel = createViewModel()

        playback.state.value = PlaybackUiState.Retrying(station, attempt = 2)
        advanceUntilIdle()

        assertThat(viewModel.state.value.statusLine).isEqualTo("RETRYING…")
    }

    @Test
    fun `playing with an icy title exposes the prefixed track line`() = runTest {
        val viewModel = createViewModel()

        playback.state.value = PlaybackUiState.Playing(station, "Artist — Title")
        advanceUntilIdle()

        assertThat(viewModel.state.value.trackTitle).isEqualTo("Artist — Title")
        assertThat(viewModel.state.value.trackLine).isEqualTo("▸ Artist — Title")
    }

    @Test
    fun `failed exposes the next station action only when one exists`() = runTest {
        val next = station(id = "next", name = "Next Station")
        val viewModel = createViewModel()

        playback.state.value = PlaybackUiState.Failed(station, next)
        advanceUntilIdle()

        assertThat(viewModel.state.value.canTryNext).isTrue()
        assertThat(viewModel.state.value.failed?.next?.id).isEqualTo("next")

        playback.state.value = PlaybackUiState.Failed(station, null)
        advanceUntilIdle()

        assertThat(viewModel.state.value.canTryNext).isFalse()
    }

    @Test
    fun `receiver animation is off unless playing with motion allowed`() = runTest {
        assertThat(shouldAnimateReceiver(false, PlaybackUiState.Playing(station, null)))
            .isTrue()
        assertThat(shouldAnimateReceiver(true, PlaybackUiState.Playing(station, null)))
            .isFalse()
        assertThat(shouldAnimateReceiver(false, PlaybackUiState.Paused(station, null)))
            .isFalse()
        assertThat(shouldAnimateReceiver(false, PlaybackUiState.Tuning(station)))
            .isFalse()
        assertThat(shouldAnimateReceiver(false, PlaybackUiState.Retrying(station, 1)))
            .isFalse()
        assertThat(shouldAnimateReceiver(false, PlaybackUiState.Failed(station, null)))
            .isFalse()
    }

    @Test
    fun `toggle on a failure asks playback for the next station`() = runTest {
        val viewModel = createViewModel()
        playback.state.value = PlaybackUiState.Failed(station, null)
        advanceUntilIdle()

        viewModel.togglePlay()

        assertThat(playback.nextCalls).isEqualTo(1)
        assertThat(playback.toggleCalls).isEqualTo(0)
    }

    @Test
    fun `sleep choices are forwarded and active state is reflected`() = runTest {
        val viewModel = createViewModel()

        viewModel.setSleep(15)
        viewModel.setSleep(30)
        viewModel.setSleep(60)
        viewModel.setSleep(null)

        assertThat(playback.sleepCalls).containsExactly(15, 30, 60, null).inOrder()

        playback.isSleepActive.value = true
        playback.sleepRemainingMs.value = 900_000L
        advanceUntilIdle()

        assertThat(viewModel.state.value.sleepActive).isTrue()
        assertThat(viewModel.state.value.sleepRemainingMs).isEqualTo(900_000L)
    }

    @Test
    fun `favourite toggles the current station in the library`() = runTest {
        val viewModel = createViewModel()
        playback.state.value = PlaybackUiState.Playing(station, null)
        advanceUntilIdle()

        viewModel.toggleFavourite()
        advanceUntilIdle()

        assertThat(library.isFavourite(station.id)).isTrue()
        assertThat(viewModel.state.value.isFavourite).isTrue()

        viewModel.toggleFavourite()
        advanceUntilIdle()

        assertThat(library.isFavourite(station.id)).isFalse()
        assertThat(viewModel.state.value.isFavourite).isFalse()
    }

    @Test
    fun `favourite is ignored while idle`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.toggleFavourite()

        assertThat(library.library.value.favourites).isEmpty()
    }

    @Test
    fun `receiver cycling follows the shared order and persists`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()
        assertThat(viewModel.state.value.receiverId).isEqualTo("matrix")

        val ids = mutableListOf(viewModel.state.value.receiverId)
        repeat(4) {
            viewModel.nextReceiver()
            advanceUntilIdle()
            ids += viewModel.state.value.receiverId
        }

        assertThat(ids)
            .containsExactly("matrix", "starfield", "tunnel", "skyline", "spectrum")
            .inOrder()

        viewModel.nextReceiver()
        advanceUntilIdle()

        assertThat(viewModel.state.value.receiverId).isEqualTo("matrix")
        assertThat(settings.settings.value.receiverId).isEqualTo("matrix")
    }

    @Test
    fun `an unknown persisted receiver falls back to matrix`() = runTest {
        playback = FakePlaybackSource()
        library = LibraryRepository(File(temporaryFolder.root, "unknown-library.json"))
        settings = SettingsRepository(File(temporaryFolder.root, "unknown-settings.json"))
        settings.update { it.copy(receiverId = "not-a-receiver") }

        val viewModel = PlayerViewModel(playback, library, settings)
        advanceUntilIdle()

        assertThat(viewModel.state.value.receiverId).isEqualTo("matrix")
    }

    private fun createViewModel(): PlayerViewModel {
        playback = FakePlaybackSource()
        library = LibraryRepository(
            File(temporaryFolder.root, "library-${fileIndex++}.json"),
        )
        settings = SettingsRepository(
            File(temporaryFolder.root, "settings-${fileIndex++}.json"),
        )
        return PlayerViewModel(playback, library, settings)
    }

    private class FakePlaybackSource : PlaybackSource {
        override val state = MutableStateFlow<PlaybackUiState>(PlaybackUiState.Idle)
        override val sleepRemainingMs = MutableStateFlow(0L)
        override val isSleepActive = MutableStateFlow(false)

        val sleepCalls = mutableListOf<Int?>()
        var toggleCalls = 0
        var nextCalls = 0
        var stopCalls = 0

        override fun tune(station: Station, queue: List<Station>) = Unit

        override fun toggle() {
            toggleCalls++
        }

        override fun next() {
            nextCalls++
        }

        override fun stop() {
            stopCalls++
        }

        override fun setSleepTimer(minutes: Int?) {
            sleepCalls += minutes
        }

        override fun cancelSleepTimer(): Boolean {
            sleepCalls += null
            return true
        }
    }

    private companion object {
        val station = Station(
            id = "wrek",
            name = "WREK Atlanta",
            url = "https://example.com/wrek.mp3",
            resolvedUrl = null,
            homepage = null,
            faviconUrl = null,
            tags = listOf("college"),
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

        fun station(id: String, name: String): Station = station.copy(id = id, name = name)
    }
}
