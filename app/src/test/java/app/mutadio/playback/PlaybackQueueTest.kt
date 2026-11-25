package app.mutadio.playback

import app.mutadio.core.model.Station
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PlaybackQueueTest {

    private val first = station("first")
    private val second = station("second")
    private val third = station("third")

    @Test
    fun `advance walks the list and stops at the end`() {
        val queue = PlaybackQueue(listOf(first, second, third))

        assertThat(queue.current).isEqualTo(first)
        assertThat(queue.advance()).isEqualTo(second)
        assertThat(queue.advance()).isEqualTo(third)
        assertThat(queue.advance()).isNull()
        assertThat(queue.advance()).isNull()
        assertThat(queue.current).isNull()
    }

    @Test
    fun `reset restarts from the first station`() {
        val queue = PlaybackQueue(listOf(first, second))
        queue.advance()

        queue.reset(listOf(third, first))

        assertThat(queue.current).isEqualTo(third)
        assertThat(queue.advance()).isEqualTo(first)
        assertThat(queue.advance()).isNull()
    }

    @Test
    fun `empty queue yields null`() {
        val queue = PlaybackQueue(emptyList())

        assertThat(queue.current).isNull()
        assertThat(queue.advance()).isNull()
    }

    @Test
    fun `duplicate ids are only played once`() {
        val queue = PlaybackQueue(listOf(first, first, second))

        assertThat(queue.current).isEqualTo(first)
        assertThat(queue.advance()).isEqualTo(second)
        assertThat(queue.advance()).isNull()
    }

    private fun station(id: String): Station = Station(
        id = id,
        name = "Station $id",
        url = "https://stream.example/$id",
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
}
