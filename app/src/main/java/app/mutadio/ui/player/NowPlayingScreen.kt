package app.mutadio.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mutadio.core.model.Station
import app.mutadio.playback.PlaybackUiState
import app.mutadio.playback.stationOrNull
import app.mutadio.ui.common.stationMeta
import app.mutadio.ui.common.terminalClickable
import app.mutadio.ui.theme.LocalMutadioPalette
import app.mutadio.ui.theme.MutadioType

/**
 * NOW: a bordered receiver panel over the top ~55%, then the station, its
 * meta/track lines and the transport. The visualizer slot is generic so Task 9
 * can pass the real receiver panel; until then the station initials sit
 * underneath it. The panel is decorative to TalkBack.
 *
 * [sleepActive]/[sleepRemainingMs] extend the briefed signature so the active
 * timer can be shown; they default off so the stateless screen still works
 * with only the briefed arguments.
 */
@Composable
fun NowPlayingScreen(
    state: PlaybackUiState,
    isFavourite: Boolean,
    receiverId: String,
    visualizer: @Composable (Modifier) -> Unit,
    onTogglePlay: () -> Unit,
    onToggleFavourite: () -> Unit,
    onSleep: (Int?) -> Unit,
    onNextReceiver: () -> Unit,
    onSpin: () -> Unit,
    sleepActive: Boolean = false,
    sleepRemainingMs: Long = 0L,
) {
    val palette = LocalMutadioPalette.current
    val station = state.stationOrNull
    val failed = state is PlaybackUiState.Failed
    val transport = state.transportMode()
    val status = state.statusLine()
    val receiver = PlayerReceivers.byId(receiverId)
    var sleepMenuOpen by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("now-playing"),
    ) {
        ReceiverPanel(
            station = station,
            receiver = receiver,
            visualizer = visualizer,
            onNextReceiver = onNextReceiver,
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.55f),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.45f)
                .verticalScroll(rememberScrollState())
                .padding(top = 14.dp),
        ) {
            Text(
                text = station?.name ?: "NO STATION",
                style = MutadioType.title,
                color = palette.bright,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("now-station"),
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = station?.let(::stationMeta) ?: "TUNE FROM EXPLORE",
                style = MutadioType.micro,
                color = palette.dim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("now-meta"),
            )

            state.trackLine()?.let { track ->
                Spacer(modifier = Modifier.height(9.dp))
                Text(
                    text = track,
                    style = MutadioType.body,
                    color = palette.bright,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("now-track"),
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TransportButton(
                    description = if (station != null) "Favourite ${station.name}" else "Favourite",
                    enabled = station != null,
                    stateText = if (isFavourite) "Favourite" else "Not favourite",
                    selectedValue = isFavourite,
                    onClick = onToggleFavourite,
                    modifier = Modifier.testTag("player-favourite"),
                ) {
                    StarGlyph(
                        filled = isFavourite,
                        color = if (isFavourite) palette.accent else palette.mid,
                        modifier = Modifier.size(22.dp),
                    )
                }

                TransportButton(
                    description = "Sleep timer",
                    stateText = sleepStateText(sleepActive, sleepRemainingMs),
                    borderColor = if (sleepActive) palette.accent else null,
                    onClick = { sleepMenuOpen = !sleepMenuOpen },
                    modifier = Modifier.testTag("player-sleep"),
                ) {
                    TimerGlyph(
                        color = if (sleepActive) palette.accent else palette.mid,
                        modifier = Modifier.size(22.dp),
                    )
                }

                when (transport) {
                    TransportMode.NONE -> Spacer(modifier = Modifier.size(48.dp))

                    TransportMode.UNAVAILABLE -> TransportButton(
                        description = "Play unavailable",
                        enabled = false,
                        stateText = state.transportStateDescription(),
                        borderColor = palette.line,
                        onClick = {},
                        modifier = Modifier.testTag("player-play"),
                    ) {
                        PlayPauseGlyph(
                            playing = false,
                            color = palette.dim,
                            modifier = Modifier.size(22.dp),
                        )
                    }

                    TransportMode.PAUSE, TransportMode.PLAY -> TransportButton(
                        description = if (transport == TransportMode.PAUSE) "Pause" else "Play",
                        stateText = state.transportStateDescription(),
                        borderColor = if (transport == TransportMode.PAUSE) {
                            palette.accent
                        } else {
                            palette.line
                        },
                        onClick = onTogglePlay,
                        modifier = Modifier.testTag("player-play"),
                    ) {
                        PlayPauseGlyph(
                            playing = transport == TransportMode.PAUSE,
                            color = palette.accent,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                TransportButton(
                    description = "Spin the dial",
                    onClick = onSpin,
                    modifier = Modifier.testTag("player-spin"),
                ) {
                    SpinGlyph(
                        color = palette.mid,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            if (sleepMenuOpen) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(15, 30, 60).forEach { minutes ->
                        SleepOption(
                            label = "${minutes}M",
                            description = "Sleep $minutes minutes",
                            selected = false,
                            onClick = {
                                sleepMenuOpen = false
                                onSleep(minutes)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sleep-$minutes"),
                        )
                    }
                    SleepOption(
                        label = "OFF",
                        description = "Sleep off",
                        selected = !sleepActive,
                        onClick = {
                            sleepMenuOpen = false
                            onSleep(null)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sleep-off"),
                    )
                }
            }

            if (sleepActive) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "SLEEP · ${formatSleepRemaining(sleepRemainingMs)}",
                    style = MutadioType.micro,
                    color = palette.accent,
                    modifier = Modifier.testTag("sleep-active"),
                )
            }

            when {
                failed -> {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "SIGNAL LOST",
                        style = MutadioType.title.copy(fontWeight = FontWeight.Medium),
                        color = palette.error,
                        modifier = Modifier.testTag("signal-lost"),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    TryNextStation(onClick = onTogglePlay)
                }

                status != null -> {
                    Spacer(modifier = Modifier.height(9.dp))
                    Text(
                        text = status,
                        style = MutadioType.body.copy(fontWeight = FontWeight.Medium),
                        color = if (state is PlaybackUiState.Retrying) {
                            palette.warning
                        } else {
                            palette.mid
                        },
                        modifier = Modifier.testTag("playback-status"),
                    )
                }
            }
        }
    }
}

@Composable
private fun ReceiverPanel(
    station: Station?,
    receiver: PlayerReceiver,
    visualizer: @Composable (Modifier) -> Unit,
    onNextReceiver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMutadioPalette.current

    Box(
        modifier = modifier
            .background(palette.surface)
            .border(width = 1.dp, color = palette.line),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clearAndSetSemantics { },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = station?.let { stationInitials(it.name) } ?: "◍",
                style = MutadioType.display.copy(fontSize = 48.sp),
                color = palette.dim.copy(alpha = 0.8f),
                textAlign = TextAlign.Center,
            )
            visualizer(Modifier.fillMaxSize())
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .semantics {
                    contentDescription = "Change receiver"
                    stateDescription = receiver.label
                }
                .terminalClickable(onClick = onNextReceiver)
                .padding(horizontal = 6.dp)
                .testTag("receiver-label"),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "RECEIVER / ${receiver.label}",
                style = MutadioType.micro,
                color = palette.mid,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TransportButton(
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    stateText: String? = null,
    selectedValue: Boolean? = null,
    borderColor: Color? = null,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .then(
                if (borderColor != null) {
                    Modifier.border(width = 1.dp, color = borderColor)
                } else {
                    Modifier
                },
            )
            .semantics {
                contentDescription = description
                stateText?.let { stateDescription = it }
                selectedValue?.let { selected = it }
            }
            .terminalClickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun SleepOption(
    label: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMutadioPalette.current

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .border(
                width = 1.dp,
                color = if (selected) palette.accent else palette.line,
            )
            .semantics {
                contentDescription = description
                this.selected = selected
            }
            .terminalClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MutadioType.meta,
            color = if (selected) palette.accent else palette.mid,
        )
    }
}

@Composable
private fun TryNextStation(onClick: () -> Unit) {
    val palette = LocalMutadioPalette.current

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .border(width = 1.dp, color = palette.error)
            .semantics { contentDescription = "Try next station" }
            .terminalClickable(onClick = onClick)
            .testTag("try-next"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "TRY NEXT STATION",
            style = MutadioType.meta.copy(fontWeight = FontWeight.Medium),
            color = palette.error,
        )
    }
}

/** One or two letters from the station name for the pre-visualizer panel. */
internal fun stationInitials(name: String): String {
    val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.size == 1) {
        return words.single()
            .filter { it.isLetterOrDigit() }
            .take(2)
            .uppercase()
            .ifEmpty { "◍" }
    }
    val letters = words.mapNotNull { word -> word.firstOrNull { it.isLetterOrDigit() } }
    return letters
        .take(2)
        .joinToString(separator = "")
        .uppercase()
        .ifEmpty { "◍" }
}

internal fun formatSleepRemaining(remainingMs: Long): String {
    val totalSeconds = (remainingMs.coerceAtLeast(0L) + 999L) / 1_000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
}

private fun sleepStateText(active: Boolean, remainingMs: Long): String =
    if (active) {
        "Active, ${formatSleepRemaining(remainingMs)} remaining"
    } else {
        "Off"
    }
