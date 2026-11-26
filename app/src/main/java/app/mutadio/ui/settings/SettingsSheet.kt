package app.mutadio.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.mutadio.core.data.Settings
import app.mutadio.core.model.Accent
import app.mutadio.ui.common.BitrateStopsKbps
import app.mutadio.ui.common.TerminalAction
import app.mutadio.ui.common.terminalClickable
import app.mutadio.ui.theme.LocalMutadioPalette
import app.mutadio.ui.theme.MutadioType
import app.mutadio.ui.theme.paletteFor
import app.mutadio.viz.Receivers
import java.util.Locale

/**
 * Terminal-styled settings, opened from the SET action. Every edit is written
 * straight through [onAccentChange] etc., so the theme, reduced-motion rule and
 * receiver renderer update while the sheet is still open.
 *
 * [exportJson] is called only after the system document picker returns a
 * destination; the sheet writes the JSON itself with the app's content
 * resolver and reports the result in-place.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    settings: Settings,
    onAccentChange: (Accent) -> Unit,
    onMinBitrateChange: (Int) -> Unit,
    onHttpsOnlyChange: (Boolean) -> Unit,
    onReduceMotionChange: (Boolean) -> Unit,
    onReceiverChange: (String) -> Unit,
    exportJson: () -> String,
    onDismiss: () -> Unit,
) {
    val palette = LocalMutadioPalette.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var exportStatus by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) {
            exportStatus = "CANCELLED"
            return@rememberLauncherForActivityResult
        }
        val result = runCatching {
            val json = exportJson()
            val stream = context.contentResolver.openOutputStream(uri)
                ?: error("No output stream for $uri")
            stream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
        }
        exportStatus = if (result.isSuccess) "EXPORTED" else "EXPORT FAILED"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp),
        containerColor = palette.surface,
        contentColor = palette.bright,
        tonalElevation = 0.dp,
        scrimColor = Color.Black.copy(alpha = 0.6f),
        contentWindowInsets = {
            WindowInsets.safeDrawing.only(
                WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal,
            )
        },
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 36.dp, height = 2.dp)
                        .background(palette.line),
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .testTag("settings-sheet"),
        ) {
            SettingsHeader(onDismiss = onDismiss)
            HorizontalDivider(thickness = 1.dp, color = palette.line)

            SectionLabel("ACCENT")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Accent.entries.forEach { accent ->
                    AccentSwatch(
                        accent = accent,
                        selected = accent == settings.accent,
                        onClick = { onAccentChange(accent) },
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            SectionLabel("MINIMUM BITRATE")
            Row(modifier = Modifier.fillMaxWidth()) {
                BitrateStopsKbps.forEach { kbps ->
                    BitrateSegment(
                        kbps = kbps,
                        selected = settings.minBitrateKbps == kbps,
                        onClick = { onMinBitrateChange(kbps) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            ToggleRow(
                label = "HTTPS ONLY",
                checked = settings.httpsOnly,
                onCheckedChange = onHttpsOnlyChange,
                testTag = "settings-https",
            )
            if (!settings.httpsOnly) {
                Text(
                    text = "HTTP streams are unencrypted; anyone on the network can see them.",
                    style = MutadioType.micro,
                    color = palette.warning,
                    modifier = Modifier
                        .padding(bottom = 6.dp)
                        .testTag("settings-http-warning"),
                )
            }

            ToggleRow(
                label = "REDUCED MOTION",
                checked = settings.reduceMotion,
                onCheckedChange = onReduceMotionChange,
                testTag = "settings-motion",
            )

            Spacer(modifier = Modifier.height(18.dp))
            SectionLabel("RECEIVER")
            Receivers.all.forEach { receiver ->
                val isSelected = receiver.id == settings.receiverId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .selectable(
                            selected = isSelected,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.RadioButton,
                            onClick = { onReceiverChange(receiver.id) },
                        )
                        .semantics {
                            contentDescription = "Receiver ${receiver.label}"
                            selected = isSelected
                        }
                        .testTag("receiver-${receiver.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (isSelected) "●" else "○",
                        style = MutadioType.meta,
                        color = if (isSelected) palette.accent else palette.dim,
                    )
                    Spacer(modifier = Modifier.size(width = 10.dp, height = 1.dp))
                    Text(
                        text = receiver.label,
                        style = MutadioType.body,
                        color = if (isSelected) palette.bright else palette.mid,
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
            TerminalAction(
                label = "EXPORT LIBRARY",
                onClick = {
                    exportStatus = null
                    runCatching { exportLauncher.launch("mutadio-library.json") }
                        .onFailure { exportStatus = "EXPORT FAILED" }
                },
                modifier = Modifier.testTag("settings-export"),
            )
            exportStatus?.let { status ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = status,
                    style = MutadioType.micro,
                    color = when (status) {
                        "EXPORTED" -> palette.accent
                        "CANCELLED" -> palette.dim
                        else -> palette.error
                    },
                    modifier = Modifier.testTag("settings-export-status"),
                )
            }

            Spacer(modifier = Modifier.height(22.dp))
            HorizontalDivider(thickness = 1.dp, color = palette.line)
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Mutadio 0.1 · stations by radio-browser.info · MIT",
                style = MutadioType.micro,
                color = palette.dim,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings-about"),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "NO ADS · NO ACCOUNTS · LOCAL ONLY",
                style = MutadioType.micro,
                color = palette.dim,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun SettingsHeader(onDismiss: () -> Unit) {
    val palette = LocalMutadioPalette.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "SETTINGS",
            style = MutadioType.title,
            color = palette.bright,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .semantics { contentDescription = "Close settings" }
                .testTag("settings-close")
                .terminalClickable(onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "×",
                style = MutadioType.title,
                color = palette.mid,
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MutadioType.micro,
        color = LocalMutadioPalette.current.mid,
        modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
    )
}

@Composable
private fun AccentSwatch(
    accent: Accent,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalMutadioPalette.current
    val swatch = paletteFor(accent)
    val name = accent.name.lowercase(Locale.US)

    Box(
        modifier = Modifier
            .size(48.dp)
            .border(
                width = 1.dp,
                color = if (selected) palette.bright else palette.line,
            )
            .selectable(
                selected = selected,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics {
                contentDescription = "$name accent"
                this.selected = selected
            }
            .testTag("accent-$name"),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .background(swatch.accent),
        )
    }
}

@Composable
private fun BitrateSegment(
    kbps: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMutadioPalette.current
    val label = if (kbps == 0) "OFF" else kbps.toString()

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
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
            )
            .semantics {
                contentDescription = if (kbps == 0) {
                    "No minimum bitrate"
                } else {
                    "Minimum $kbps kilobits per second"
                }
                this.selected = selected
            }
            .testTag("min-bitrate-$kbps"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MutadioType.meta.copy(fontWeight = FontWeight.Medium),
            color = if (selected) palette.accent else palette.mid,
        )
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    val palette = LocalMutadioPalette.current

    Row(
        modifier = Modifier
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
            .testTag(testTag)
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
