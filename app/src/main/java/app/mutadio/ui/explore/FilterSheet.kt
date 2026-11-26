package app.mutadio.ui.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.mutadio.core.model.StationFilters
import app.mutadio.ui.common.BitrateStopsKbps
import app.mutadio.ui.common.TerminalAction
import app.mutadio.ui.theme.LocalMutadioPalette
import app.mutadio.ui.theme.MutadioType

/**
 * Search filters: HTTPS-only, HLS inclusion, codec and minimum bitrate. Edits
 * stay local until APPLY hands the whole [StationFilters] back to the screen.
 */
@Composable
fun FilterSheet(
    filters: StationFilters,
    onDismiss: () -> Unit,
    onApply: (StationFilters) -> Unit,
) {
    var draft by remember(filters) { mutableStateOf(filters) }
    val palette = LocalMutadioPalette.current

    TerminalSheet(onDismiss = onDismiss, scrollContent = true) {
        SheetHeader(title = "Filters", onDismiss = onDismiss)
        HorizontalDivider(thickness = 1.dp, color = palette.line)

        ToggleRow(
            label = "HTTPS ONLY",
            checked = draft.httpsOnly,
            onCheckedChange = { draft = draft.copy(httpsOnly = it) },
            modifier = Modifier.testTag("filter-https"),
        )
        ToggleRow(
            label = "INCLUDE HLS",
            checked = draft.includeHls,
            onCheckedChange = { draft = draft.copy(includeHls = it) },
            modifier = Modifier.testTag("filter-hls"),
        )

        Spacer(modifier = Modifier.height(8.dp))
        FilterLabel("CODEC")
        Row(modifier = Modifier.fillMaxWidth()) {
            ChoiceChip(
                label = "ANY",
                selected = draft.codec == null,
                onClick = { draft = draft.copy(codec = null) },
            )
            ChoiceChip(
                label = "MP3",
                selected = draft.codec == "MP3",
                onClick = { draft = draft.copy(codec = "MP3") },
            )
            ChoiceChip(
                label = "AAC",
                selected = draft.codec == "AAC",
                onClick = { draft = draft.copy(codec = "AAC") },
            )
            ChoiceChip(
                label = "OGG",
                selected = draft.codec == "OGG",
                onClick = { draft = draft.copy(codec = "OGG") },
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        FilterLabel("MINIMUM BITRATE")
        Row(modifier = Modifier.fillMaxWidth()) {
            BitrateStopsKbps.forEach { kbps ->
                ChoiceChip(
                    label = if (kbps == 0) "ANY" else kbps.toString(),
                    selected = draft.minBitrateKbps == kbps,
                    onClick = { draft = draft.copy(minBitrateKbps = kbps) },
                    modifier = Modifier.testTag("filter-bitrate-$kbps"),
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
        TerminalAction(
            label = "APPLY",
            onClick = { onApply(draft) },
            modifier = Modifier.testTag("filter-apply"),
        )
        Spacer(modifier = Modifier.height(4.dp))
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMutadioPalette.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(
                value = checked,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .semantics { stateDescription = if (checked) "On" else "Off" }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MutadioType.body,
            color = palette.bright,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = if (checked) "ON" else "OFF",
            style = MutadioType.meta.copy(fontWeight = FontWeight.Medium),
            color = if (checked) palette.accent else palette.dim,
        )
    }
}

@Composable
private fun FilterLabel(text: String) {
    val palette = LocalMutadioPalette.current

    Text(
        text = text,
        style = MutadioType.micro,
        color = palette.mid,
        modifier = Modifier.padding(bottom = 4.dp),
    )
}

@Composable
private fun ChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMutadioPalette.current

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .sizeIn(minWidth = 48.dp)
            .padding(end = 8.dp)
            .border(
                width = 1.dp,
                color = if (selected) palette.accent else palette.line,
            )
            .background(
                if (selected) palette.accent.copy(alpha = 0.06f) else Color.Transparent,
            )
            .selectable(
                selected = selected,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MutadioType.meta,
            color = if (selected) palette.accent else palette.dim,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
    }
}
