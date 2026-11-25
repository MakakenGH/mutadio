package app.mutadio.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.mutadio.playback.PlaybackUiState
import app.mutadio.playback.stationOrNull
import app.mutadio.ui.common.stationMeta
import app.mutadio.ui.common.terminalClickable
import app.mutadio.ui.player.PlayPauseGlyph
import app.mutadio.ui.player.TransportMode
import app.mutadio.ui.player.statusLine
import app.mutadio.ui.player.transportMode
import app.mutadio.ui.player.transportStateDescription
import app.mutadio.ui.theme.LocalMutadioPalette
import app.mutadio.ui.theme.MutadioType

/**
 * Persistent row above the tab bar on Explore and Library: 56 dp at normal
 * font scale, growing when the system font scale needs more room. Hidden while
 * idle, and the shell never shows it on the player route. The 2 dp accent bar
 * marks actual playing, not buffering.
 */
@Composable
fun MiniPlayer(
    state: PlaybackUiState,
    onOpen: () -> Unit,
    onTogglePlay: () -> Unit,
) {
    val palette = LocalMutadioPalette.current
    val station = state.stationOrNull ?: return
    val playing = state is PlaybackUiState.Playing
    val transport = state.transportMode()
    val meta = when (state) {
        is PlaybackUiState.Failed -> "SIGNAL LOST"
        else -> state.statusLine() ?: stationMeta(station)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .background(palette.surface)
            .drawBehind {
                if (playing) {
                    drawRect(
                        color = palette.accent,
                        size = Size(2.dp.toPx(), size.height),
                    )
                }
            }
            .testTag("mini-player")
            .semantics(mergeDescendants = true) {
                contentDescription = "Open now playing, ${station.name}"
            }
            .terminalClickable(onClick = onOpen),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = station.name,
                style = MutadioType.body,
                color = palette.bright,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = meta,
                style = MutadioType.micro,
                color = if (state is PlaybackUiState.Failed) palette.error else palette.dim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        if (transport == TransportMode.PAUSE || transport == TransportMode.PLAY) {
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("mini-player-transport")
                    .semantics {
                        contentDescription = if (transport == TransportMode.PAUSE) "Pause" else "Play"
                        stateDescription = state.transportStateDescription()
                    }
                    .terminalClickable(onClick = onTogglePlay)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                PlayPauseGlyph(
                    playing = transport == TransportMode.PAUSE,
                    color = if (transport == TransportMode.PAUSE) {
                        palette.accent
                    } else {
                        palette.mid
                    },
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
    }
}

/** The reserved slot: a divider plus [MiniPlayer], or nothing while idle. */
@Composable
fun MiniPlayerSlot(
    state: PlaybackUiState,
    onOpen: () -> Unit,
    onTogglePlay: () -> Unit,
) {
    val palette = LocalMutadioPalette.current
    if (state is PlaybackUiState.Idle) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surface),
    ) {
        HorizontalDivider(thickness = 1.dp, color = palette.line)
        MiniPlayer(state = state, onOpen = onOpen, onTogglePlay = onTogglePlay)
    }
}
