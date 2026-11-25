package app.mutadio.playback

import app.mutadio.core.model.Station
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PlaybackSnapshotCodecTest {

    @Test
    fun `retrying snapshot keeps attempt and station`() {
        val station = station("retry")
        val decoded = PlaybackSnapshotCodec.decode(
            PlaybackSnapshotCodec.encode(PlaybackUiState.Retrying(station, attempt = 2)),
        )

        assertThat(decoded).isEqualTo(PlaybackUiState.Retrying(station, 2))
    }

    @Test
    fun `failed snapshot keeps the next station`() {
        val station = station("failed")
        val next = station("next")
        val decoded = PlaybackSnapshotCodec.decode(
            PlaybackSnapshotCodec.encode(PlaybackUiState.Failed(station, next)),
        )

        assertThat(decoded).isEqualTo(PlaybackUiState.Failed(station, next))
    }

    @Test
    fun `paused snapshot keeps the icy track title`() {
        val station = station("paused")
        val decoded = PlaybackSnapshotCodec.decode(
            PlaybackSnapshotCodec.encode(PlaybackUiState.Paused(station, "Artist - Track")),
        )

        assertThat(decoded).isEqualTo(
            PlaybackUiState.Paused(station, "Artist - Track"),
        )
    }

    @Test
    fun `station and queue payloads round trip`() {
        val tuned = station("tuned")
        val other = station("other")
        val queue = listOf(tuned, other)

        val encodedStation = PlaybackSnapshotCodec.encodeStation(tuned)
        val encodedQueue = PlaybackSnapshotCodec.encodeStations(queue)

        assertThat(PlaybackSnapshotCodec.decodeStation(encodedStation)).isEqualTo(tuned)
        assertThat(PlaybackSnapshotCodec.decodeStations(encodedQueue)).isEqualTo(queue)
    }

    private fun station(id: String): Station = Station(
        id = id,
        name = "Station $id",
        url = "https://stream.example/$id",
        resolvedUrl = null,
        homepage = null,
        faviconUrl = "https://stream.example/$id.png",
        tags = listOf("jazz"),
        country = "United States",
        countryCode = "US",
        languages = listOf("english"),
        votes = 3,
        codec = "MP3",
        bitrateKbps = 320,
        isHls = false,
        lastCheckOk = true,
        clickTrend = 1,
        latitude = 33.7,
        longitude = -84.4,
    )
}
