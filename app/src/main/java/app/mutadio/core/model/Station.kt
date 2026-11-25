package app.mutadio.core.model

import kotlinx.serialization.Serializable

/**
 * A playable radio station as shown by the directory. Android-free and
 * serialisable so the local library can persist it as JSON.
 */
@Serializable
data class Station(
    val id: String,
    val name: String,
    val url: String,
    val resolvedUrl: String?,
    val homepage: String?,
    val faviconUrl: String?,
    val tags: List<String>,
    val country: String,
    val countryCode: String,
    val languages: List<String>,
    val votes: Int,
    val codec: String,
    val bitrateKbps: Int,
    val isHls: Boolean,
    val lastCheckOk: Boolean,
    val clickTrend: Int,
    val latitude: Double?,
    val longitude: Double?,
)
