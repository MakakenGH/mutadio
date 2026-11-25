package app.mutadio.playback

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.mutadio.MutadioApplication
import app.mutadio.core.model.Station
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Exercises the service's dead-stream path end to end: a refused connection is
 * retried through the fallback controller and finally surfaces Failed, which
 * the UI receives through the custom-command snapshot.
 */
@RunWith(AndroidJUnit4::class)
class PlaybackFallbackTest {

    @Test
    fun dead_stream_retries_then_fails() {
        val application = InstrumentationRegistry.getInstrumentation()
            .targetContext
            .applicationContext as MutadioApplication
        val repository = application.graph.playbackRepository
        val station = Station(
            id = "dead-stream-test",
            name = "Dead Stream Test",
            url = "http://127.0.0.1:1/never.mp3",
            resolvedUrl = null,
            homepage = null,
            faviconUrl = null,
            tags = emptyList(),
            country = "Test",
            countryCode = "ZZ",
            languages = emptyList(),
            votes = 0,
            codec = "MP3",
            bitrateKbps = 128,
            isHls = false,
            lastCheckOk = false,
            clickTrend = 0,
            latitude = null,
            longitude = null,
        )

        try {
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            instrumentation.runOnMainSync {
                repository.connect()
                repository.tune(station)
            }

            val seen = mutableListOf<PlaybackUiState>()
            val failed = runBlocking {
                withTimeout(20_000) {
                    repository.state
                        .onEach { seen += it }
                        .first { it is PlaybackUiState.Failed }
                }
            } as PlaybackUiState.Failed

            assertEquals(station.id, failed.station.id)
            assertNull(failed.next)
            assertTrue(seen.filterIsInstance<PlaybackUiState.Retrying>().isNotEmpty())
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                repository.stop()
            }
            application.graph.libraryRepository.importJson(
                """{"favourites":[],"recents":[]}""",
            )
            application.graph.settingsRepository.update { it.copy(lastStationId = null) }
        }
    }
}
