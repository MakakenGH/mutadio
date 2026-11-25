package app.mutadio.playback

import app.mutadio.core.model.Station
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class StreamResolverTest {

    @Test
    fun `https candidate comes first even when it is the original url`() {
        val station = station(
            resolvedUrl = "http://stream.example/relay",
            url = "https://stream.example/direct",
        )

        assertThat(StreamResolver.candidates(station).map { it.url })
            .containsExactly(
                "https://stream.example/direct",
                "http://stream.example/relay",
            )
            .inOrder()
    }

    @Test
    fun `resolved url precedes url within the same scheme`() {
        val station = station(
            resolvedUrl = "https://resolved.example/live",
            url = "https://fallback.example/live",
        )

        assertThat(StreamResolver.candidates(station).map { it.url })
            .containsExactly(
                "https://resolved.example/live",
                "https://fallback.example/live",
            )
            .inOrder()
    }

    @Test
    fun `duplicate urls are resolved once`() {
        val station = station(
            resolvedUrl = "https://same.example/live",
            url = "https://same.example/live",
        )

        assertThat(StreamResolver.candidates(station).map { it.url })
            .containsExactly("https://same.example/live")
    }

    @Test
    fun `blank urls yield no candidates`() {
        val station = station(resolvedUrl = "  ", url = "")
        assertThat(StreamResolver.candidates(station)).isEmpty()

        val noUrls = station(resolvedUrl = null, url = "")
        assertThat(StreamResolver.candidates(noUrls)).isEmpty()
    }

    @Test
    fun `hls urls are flagged as hls`() {
        val station = station(
            resolvedUrl = "https://stream.example/live.m3u8?token=1",
            url = "https://stream.example/audio.mp3",
        )

        val candidates = StreamResolver.candidates(station)

        assertThat(candidates[0].isHls).isTrue()
        assertThat(candidates[1].isHls).isFalse()
    }

    private fun station(
        resolvedUrl: String?,
        url: String,
    ): Station = Station(
        id = "station",
        name = "Station",
        url = url,
        resolvedUrl = resolvedUrl,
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
}
