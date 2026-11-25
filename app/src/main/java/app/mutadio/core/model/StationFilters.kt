package app.mutadio.core.model

/**
 * Client-side directory filters. The client turns these into radio-browser
 * query parameters and also enforces the playback-safety rules locally.
 */
data class StationFilters(
    val countryCode: String? = null,
    val language: String? = null,
    val genreTag: String? = null,
    val codec: String? = null,
    val minBitrateKbps: Int = 0,
    val httpsOnly: Boolean = true,
    val includeHls: Boolean = true,
)
