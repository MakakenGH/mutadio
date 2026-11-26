package app.mutadio.core.net

import app.mutadio.core.model.Station
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.nullable
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/** Shared JSON configuration for every directory payload. */
internal val directoryJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
}

/**
 * Wire shape of a radio-browser station. Types vary between mirrors (geolocation
 * is sometimes a string), so numeric fields use lenient serializers and fall
 * back to a safe default instead of failing the whole response.
 */
@Serializable
data class StationDto(
    @SerialName("stationuuid") val stationUuid: String = "",
    val name: String = "",
    val url: String = "",
    @SerialName("url_resolved") val resolvedUrl: String? = null,
    val homepage: String? = null,
    @SerialName("favicon") val faviconUrl: String? = null,
    val tags: String = "",
    val country: String = "",
    @SerialName("countrycode") val countryCode: String = "",
    val language: String = "",
    @Serializable(with = LenientIntSerializer::class) val votes: Int = 0,
    val codec: String = "",
    @Serializable(with = LenientIntSerializer::class) val bitrate: Int = 0,
    @Serializable(with = LenientIntSerializer::class) val hls: Int = 0,
    @SerialName("lastcheckok")
    @Serializable(with = LenientIntSerializer::class)
    val lastCheckOk: Int = 1,
    @SerialName("clicktrend")
    @Serializable(with = LenientIntSerializer::class)
    val clickTrend: Int = 0,
    @SerialName("ssl_error")
    @Serializable(with = LenientIntSerializer::class)
    val sslError: Int = 0,
    @SerialName("geo_lat")
    @Serializable(with = LenientDoubleSerializer::class)
    val latitude: Double? = null,
    @SerialName("geo_long")
    @Serializable(with = LenientDoubleSerializer::class)
    val longitude: Double? = null,
) {
    fun toStation(): Station {
        val fallbackUrl = resolvedUrl?.trim()?.takeIf { it.isNotEmpty() } ?: url.trim()
        return Station(
            id = stationUuid,
            name = sanitizeStationName(name),
            url = url,
            resolvedUrl = fallbackUrl,
            homepage = homepage?.takeIf { it.isNotBlank() },
            faviconUrl = faviconUrl?.takeIf { it.isNotBlank() },
            tags = splitList(tags),
            country = country,
            countryCode = countryCode.trim(),
            languages = splitList(language),
            votes = votes,
            codec = codec,
            bitrateKbps = bitrate,
            isHls = hls != 0,
            lastCheckOk = lastCheckOk != 0,
            clickTrend = clickTrend,
            latitude = latitude,
            longitude = longitude,
        )
    }

    private fun splitList(value: String): List<String> =
        value.split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    companion object {
        const val UNNAMED_STATION = "Unnamed station"
        const val MAX_STATION_NAME_LENGTH = 200

        /**
         * Directory names are community-entered. Strip ISO control and bidi
         * control characters, collapse whitespace, cap the displayed length,
         * then fall back to [UNNAMED_STATION].
         */
        internal fun sanitizeStationName(raw: String): String {
            val builder = StringBuilder(raw.length)
            var lastWasSpace = false
            for (ch in raw) {
                val code = ch.code
                val control = code <= 0x1F || code in 0x7F..0x9F
                val bidi = ch == '\u200E' || ch == '\u200F' ||
                    code in 0x202A..0x202E || code in 0x2066..0x2069
                if (control || bidi) {
                    // Control whitespace still separates words; other controls
                    // and bidi overrides are removed entirely.
                    if (control && ch.isWhitespace() && !lastWasSpace) {
                        builder.append(' ')
                        lastWasSpace = true
                    }
                    continue
                }
                if (ch.isWhitespace()) {
                    if (!lastWasSpace) {
                        builder.append(' ')
                        lastWasSpace = true
                    }
                } else {
                    builder.append(ch)
                    lastWasSpace = false
                }
            }
            return builder.toString()
                .trim()
                .take(MAX_STATION_NAME_LENGTH)
                .trim()
                .ifEmpty { UNNAMED_STATION }
        }
    }
}

@Serializable
data class CountryDto(
    val name: String = "",
    @SerialName("iso_3166_1") val iso3166: String? = null,
    @SerialName("stationcount")
    @Serializable(with = LenientIntSerializer::class)
    val stationCount: Int = 0,
)

@Serializable
data class LanguageDto(
    val name: String = "",
    @SerialName("iso_639") val iso639: String? = null,
    @SerialName("stationcount")
    @Serializable(with = LenientIntSerializer::class)
    val stationCount: Int = 0,
)

@Serializable
data class TagDto(
    val name: String = "",
    @SerialName("stationcount")
    @Serializable(with = LenientIntSerializer::class)
    val stationCount: Int = 0,
)

@Serializable
data class StatsDto(
    @Serializable(with = LenientIntSerializer::class) val stations: Int = 0,
    @Serializable(with = LenientIntSerializer::class) val countries: Int = 0,
    @Serializable(with = LenientIntSerializer::class) val languages: Int = 0,
    @Serializable(with = LenientIntSerializer::class) val tags: Int = 0,
)

/** Accepts `52.5`, `"52.5"` or junk (mapped to null) without failing the object. */
@OptIn(ExperimentalSerializationApi::class)
internal object LenientDoubleSerializer : KSerializer<Double?> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("app.mutadio.LenientDouble", PrimitiveKind.DOUBLE).nullable

    override fun deserialize(decoder: Decoder): Double? {
        val jsonDecoder = decoder as? JsonDecoder ?: return decoder.decodeDouble()
        return (jsonDecoder.decodeJsonElement() as? JsonPrimitive)?.doubleOrNull
    }

    override fun serialize(encoder: Encoder, value: Double?) {
        if (value == null) encoder.encodeNull() else encoder.encodeDouble(value)
    }
}

/** Accepts `128`, `"128"` or junk (mapped to 0) without failing the object. */
internal object LenientIntSerializer : KSerializer<Int> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("app.mutadio.LenientInt", PrimitiveKind.INT)

    override fun deserialize(decoder: Decoder): Int {
        val jsonDecoder = decoder as? JsonDecoder ?: return decoder.decodeInt()
        return (jsonDecoder.decodeJsonElement() as? JsonPrimitive)?.intOrNull ?: 0
    }

    override fun serialize(encoder: Encoder, value: Int) = encoder.encodeInt(value)
}
