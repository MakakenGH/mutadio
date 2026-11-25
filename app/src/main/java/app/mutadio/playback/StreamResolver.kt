package app.mutadio.playback

import app.mutadio.core.model.Station

/** One stream URL for a station and whether the player must treat it as HLS. */
data class StreamCandidate(val url: String, val isHls: Boolean)

/**
 * Orders the stream URLs a station advertises. HTTPS is preferred over plain
 * HTTP; within the same scheme the directory's resolved URL is tried before
 * the original one. Blank values and duplicates are dropped.
 */
object StreamResolver {

    fun candidates(station: Station): List<StreamCandidate> {
        val unique = listOf(station.resolvedUrl, station.url)
            .mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
            .distinct()
        val ordered = unique.filter(::isHttps) + unique.filterNot(::isHttps)
        return ordered.map { url ->
            StreamCandidate(url = url, isHls = station.isHls || isHlsUrl(url))
        }
    }

    private fun isHttps(url: String): Boolean = url.startsWith("https://", ignoreCase = true)

    private fun isHlsUrl(url: String): Boolean =
        url.substringBefore('?')
            .substringBefore('#')
            .endsWith(".m3u8", ignoreCase = true)
}
