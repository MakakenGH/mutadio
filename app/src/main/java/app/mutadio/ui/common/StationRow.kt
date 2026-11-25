package app.mutadio.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.mutadio.core.model.Station
import app.mutadio.ui.theme.LocalMutadioPalette
import app.mutadio.ui.theme.MutadioType

/**
 * One station: favicon, name, `COUNTRY · 128 KBPS · MP3`, and the favourite
 * star. The row reads as a single item to TalkBack; the star stays its own
 * control with an exact `Favourite <name>` description.
 */
@Composable
fun StationRow(
    station: Station,
    isFavourite: Boolean,
    onOpen: () -> Unit,
    onToggleFavourite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMutadioPalette.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .terminalClickable(onClick = onOpen)
            .semantics(mergeDescendants = true) { }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Favicon(url = station.faviconUrl)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = station.name,
                style = MutadioType.body,
                color = palette.bright,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stationMeta(station),
                style = MutadioType.meta,
                color = palette.dim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .semantics {
                    contentDescription = "Favourite ${station.name}"
                    stateDescription = if (isFavourite) "Favourite" else "Not favourite"
                    selected = isFavourite
                }
                .terminalClickable(onClick = onToggleFavourite),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (isFavourite) "★" else "☆",
                style = MutadioType.title,
                color = if (isFavourite) palette.accent else palette.dim,
                modifier = Modifier.clearAndSetSemantics { },
            )
        }
    }
}

/** `COUNTRY · 128 KBPS · MP3`, with the country name (or code) upper-cased. */
internal fun stationMeta(station: Station): String {
    val rawCountry = station.country.trim().ifEmpty { station.countryCode }
    val country = if (rawCountry.length > MAX_COUNTRY_NAME_LENGTH) {
        station.countryCode.trim().ifEmpty { rawCountry }
    } else {
        rawCountry
    }.uppercase()
    val bitrate = "${station.bitrateKbps} KBPS"
    val codec = station.codec.trim().uppercase()
    return listOfNotNull(
        country.ifEmpty { null },
        bitrate,
        codec.ifEmpty { null },
    ).joinToString(" · ")
}

private const val MAX_COUNTRY_NAME_LENGTH = 16
