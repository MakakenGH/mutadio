package app.mutadio.core.explore

import app.mutadio.core.model.Discovery
import app.mutadio.core.model.StationFilters
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DiscoveryQueryTest {

    @Test
    fun `trending builds the click trend query exactly`() {
        val query = DiscoveryQuery.build(
            kind = Discovery.TRENDING,
            filters = StationFilters(
                codec = "MP3",
                countryCode = "DE",
                language = "german",
                genreTag = "jazz",
                minBitrateKbps = 128,
                httpsOnly = true,
            ),
            limit = 24,
            offset = 0,
        )

        assertThat(query).isEqualTo(
            "codec=MP3&countrycode=DE&hidebroken=true&is_https=true&language=german" +
                "&limit=24&offset=0&order=clicktrend&reverse=true&tag=jazz",
        )
    }

    @Test
    fun `most loved builds the votes query exactly without https when disabled`() {
        val query = DiscoveryQuery.build(
            kind = Discovery.MOST_LOVED,
            filters = StationFilters(httpsOnly = false),
            limit = 10,
            offset = 5,
        )

        assertThat(query).isEqualTo(
            "hidebroken=true&limit=10&offset=5&order=votes&reverse=true",
        )
        assertThat(query).doesNotContain("is_https")
    }

    @Test
    fun `best quality floors the bitrate at 192`() {
        val low = DiscoveryQuery.build(
            kind = Discovery.BEST_QUALITY,
            filters = StationFilters(minBitrateKbps = 0, httpsOnly = false),
            limit = 12,
        )

        assertThat(low).isEqualTo(
            "bitrateMin=192&hidebroken=true&limit=12&offset=0&order=bitrate&reverse=true",
        )

        val high = DiscoveryQuery.build(
            kind = Discovery.BEST_QUALITY,
            filters = StationFilters(minBitrateKbps = 256, httpsOnly = false),
            limit = 12,
        )

        assertThat(high).contains("bitrateMin=256")
        assertThat(high).doesNotContain("bitrateMin=192")
    }

    @Test
    fun `recently verified builds the last check query exactly`() {
        val query = DiscoveryQuery.build(
            kind = Discovery.RECENTLY_VERIFIED,
            filters = StationFilters(httpsOnly = false),
            limit = 24,
            offset = 48,
        )

        assertThat(query).isEqualTo(
            "hidebroken=true&limit=24&offset=48&order=lastchecktime&reverse=true",
        )
    }

    @Test
    fun `blank filters are omitted and values are trimmed and encoded`() {
        val query = DiscoveryQuery.build(
            kind = Discovery.TRENDING,
            filters = StationFilters(
                countryCode = "  DE ",
                language = "   ",
                genreTag = " drum and bass ",
                codec = "",
                httpsOnly = false,
            ),
            limit = 7,
            offset = 14,
        )

        assertThat(query).isEqualTo(
            "countrycode=DE&hidebroken=true&limit=7&offset=14&order=clicktrend" +
                "&reverse=true&tag=drum%20and%20bass",
        )
    }

    @Test
    fun `hidebroken and https are present for every kind`() {
        Discovery.entries.forEach { kind ->
            val query = DiscoveryQuery.build(kind, StationFilters(httpsOnly = true), limit = 1)

            assertThat(query).contains("hidebroken=true")
            assertThat(query).contains("is_https=true")
            assertThat(query).contains("offset=0")
        }
    }
}
