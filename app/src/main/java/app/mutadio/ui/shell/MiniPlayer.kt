package app.mutadio.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import app.mutadio.ui.player.statusLine
import app.mutadio.ui.theme.LocalMutadioPalette
import app.mutadio.ui.theme.MutadioType

/**
 * Persistent 56 dp row above the tab bar on Explore and Library. Hidden while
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
    val meta = when (state) {
        is PlaybackUiState.Failed -> "SIGNAL LOST"
        else -> state.statusLine() ?: stationMeta(station)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(palette.surface)
            .semantics(mergeDescendants = true) {
                contentDescription = "Open now playing, ${station.name}"
            }
            .terminalClickable(onClick = onOpen),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(2.dp)
                .fillMaxHeight()
                .background(if (playing) palette.accent else Color.Transparent),
        )
        Spacer(modifier = Modifier.width(14.dp))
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
        Box(
            modifier = Modifier
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .semantics {
                    contentDescription = if (playing) "Pause" else "Play"
                    stateDescription = if (playing) "Playing" else "Paused"
                }
                .terminalClickable(onClick = onTogglePlay)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            PlayPauseGlyph(
                playing = playing,
                color = if (playing) palette.accent else palette.mid,
                modifier = Modifier.size(18.dp),
            )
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
