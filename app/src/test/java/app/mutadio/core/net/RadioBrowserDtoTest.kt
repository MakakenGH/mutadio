package app.mutadio.core.net

import app.mutadio.core.model.Station
import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Test

class RadioBrowserDtoTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private fun fixtureStations(): List<Station> {
        val body = checkNotNull(javaClass.getResource("/fixtures/stations.json")).readText()
        return json.decodeFromString<List<StationDto>>(body).map { it.toStation() }
    }

    @Test
    fun `maps a normal station and tolerantly parses string geolocation`() {
        val station = fixtureStations().first { it.id == "station-1" }

        assertThat(station.name).isEqualTo("Radio One")
        assertThat(station.url).isEqualTo("http://stream.example/one.mp3")
        assertThat(station.resolvedUrl).isEqualTo("https://stream.example/one.mp3")
        assertThat(station.homepage).isEqualTo("https://one.example")
        assertThat(station.faviconUrl).isEqualTo("https://one.example/favicon.png")
        assertThat(station.tags).containsExactly("jazz", "smooth").inOrder()
        assertThat(station.country).isEqualTo("Germany")
        assertThat(station.countryCode).isEqualTo("DE")
        assertThat(station.languages).containsExactly("german", "english").inOrder()
        assertThat(station.votes).isEqualTo(120)
        assertThat(station.codec).isEqualTo("MP3")
        assertThat(station.bitrateKbps).isEqualTo(192)
        assertThat(station.isHls).isFalse()
        assertThat(station.lastCheckOk).isTrue()
        assertThat(station.clickTrend).isEqualTo(4)
        assertThat(station.latitude).isEqualTo(52.52)
        assertThat(station.longitude).isEqualTo(13.405)
    }

    @Test
    fun `whitespace name becomes unnamed and null fields stay null`() {
        val station = fixtureStations().first { it.id == "station-2" }

        assertThat(station.name).isEqualTo("Unnamed station")
        assertThat(station.faviconUrl).isNull()
        assertThat(station.latitude).isNull()
        assertThat(station.longitude).isNull()
        assertThat(station.bitrateKbps).isEqualTo(0)
        assertThat(station.lastCheckOk).isFalse()
        assertThat(station.clickTrend).isEqualTo(-1)
        assertThat(station.resolvedUrl).isEqualTo("http://stream.example/two.mp3")
    }

    @Test
    fun `hls null resolved url falls back to url and blank lists become empty`() {
        val station = fixtureStations().first { it.id == "station-3" }

        assertThat(station.resolvedUrl).isEqualTo("https://stream.example/three.m3u8")
        assertThat(station.isHls).isTrue()
        assertThat(station.languages).isEmpty()
        assertThat(station.latitude).isEqualTo(40.4)
        assertThat(station.longitude).isEqualTo(-3.7)
    }

    @Test
    fun `names strip control and bidi characters and collapse whitespace`() {
        val dto = StationDto(
            stationUuid = "dirty",
            name = "  Jazz\u0000\u202E  Radio \t Live \u200F ",
            url = "https://stream.example/dirty",
        )

        assertThat(dto.toStation().name).isEqualTo("Jazz Radio Live")
    }

    @Test
    fun `names are capped and an all-control name falls back`() {
        val longName = "X".repeat(250)
        val longDto = StationDto(
            stationUuid = "long",
            name = longName,
            url = "https://stream.example/long",
        )
        val controlOnly = StationDto(
            stationUuid = "controls",
            name = "\u202A\u2066\u200E  \u0007",
            url = "https://stream.example/controls",
        )

        assertThat(longDto.toStation().name).hasLength(200)
        assertThat(controlOnly.toStation().name).isEqualTo(StationDto.UNNAMED_STATION)
    }
}
