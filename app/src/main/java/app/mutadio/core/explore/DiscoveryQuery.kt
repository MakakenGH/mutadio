package app.mutadio.core.explore

import app.mutadio.core.model.Discovery
import app.mutadio.core.model.StationFilters
import java.net.URLEncoder

/**
 * Builds the canonical, already percent-encoded query string for a discovery
 * rail. Parameters are emitted in a stable order so cache keys and tests see
 * the same URL for the same inputs. `hidebroken=true` is mandatory for every
 * rail; `is_https=true` is only sent while [StationFilters.httpsOnly] is on.
 */
object DiscoveryQuery {

    private const val QUALITY_FLOOR_KBPS = 192
    private const val UTF_8 = "UTF-8"

    fun build(
        kind: Discovery,
        filters: StationFilters,
        limit: Int,
        offset: Int = 0,
    ): String {
        val params = buildList {
            if (kind == Discovery.BEST_QUALITY) {
                add("bitrateMin" to maxOf(filters.minBitrateKbps, QUALITY_FLOOR_KBPS).toString())
            }
            addFilter("codec", filters.codec)
            addFilter("countrycode", filters.countryCode)
            add("hidebroken" to "true")
            if (filters.httpsOnly) add("is_https" to "true")
            addFilter("language", filters.language)
            add("limit" to limit.toString())
            add("offset" to offset.toString())
            add(
                "order" to when (kind) {
                    Discovery.TRENDING -> "clicktrend"
                    Discovery.MOST_LOVED -> "votes"
                    Discovery.BEST_QUALITY -> "bitrate"
                    Discovery.RECENTLY_VERIFIED -> "lastchecktime"
                },
            )
            add("reverse" to "true")
            addFilter("tag", filters.genreTag)
        }
        return params.joinToString("&") { (name, value) -> "$name=${encode(value)}" }
    }

    private fun MutableList<Pair<String, String>>.addFilter(name: String, value: String?) {
        value?.trim()?.takeIf { it.isNotEmpty() }?.let { add(name to it) }
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, UTF_8).replace("+", "%20")
}
