package app.mutadio.playback

import app.mutadio.core.model.Station
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PlaybackStateReducerTest {

    private val station = Station(
        id = "station",
        name = "Station",
        url = "https://stream.example/live",
        resolvedUrl = null,
        homepage = null,
        faviconUrl = null,
        tags = emptyList(),
        country = "Germany",
        countryCode = "DE",
        languages = emptyList(),
        votes = 1,
        codec = "MP3",
        bitrateKbps = 128,
        isHls = false,
        lastCheckOk = true,
        clickTrend = 0,
        latitude = null,
        longitude = null,
    )

    @Test
    fun `idle is applied from every other state`() {
        val states = listOf(
            PlaybackUiState.Tuning(station),
            PlaybackUiState.Buffering(station),
            PlaybackUiState.Playing(station, "Track"),
            PlaybackUiState.Paused(station, "Track"),
            PlaybackUiState.Retrying(station, 2),
            PlaybackUiState.Failed(station, null),
        )

        states.forEach { current ->
            assertThat(PlaybackStateReducer.apply(current, PlaybackUiState.Idle))
                .isEqualTo(PlaybackUiState.Idle)
        }
    }

    @Test
    fun `same-station playing snapshot keeps a known track title`() {
        val current = PlaybackUiState.Playing(station, "Known track")

        val applied = PlaybackStateReducer.apply(
            current,
            PlaybackUiState.Playing(station, null),
        )

        assertThat(applied).isEqualTo(PlaybackUiState.Playing(station, "Known track"))
    }

    @Test
    fun `a different station does not inherit the previous track title`() {
        val other = station.copy(id = "other", name = "Other")

        val applied = PlaybackStateReducer.apply(
            PlaybackUiState.Playing(station, "Known track"),
            PlaybackUiState.Playing(other, null),
        )

        assertThat(applied).isEqualTo(PlaybackUiState.Playing(other, null))
    }
}
