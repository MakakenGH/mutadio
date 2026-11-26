package app.mutadio.ui.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import app.mutadio.ui.common.terminalClickable
import app.mutadio.ui.theme.LocalMutadioPalette
import app.mutadio.ui.theme.MutadioType

/** One row in a [PickerSheet]; a null value is the "any" choice. */
data class PickerOption(val value: String?, val label: String)

/**
 * The country/language/genre chooser. Picks flow back through the screen's
 * existing apply-filters callback, so no extra screen parameters are needed.
 */
@Composable
fun PickerSheet(
    title: String,
    options: List<PickerOption>,
    selected: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalMutadioPalette.current

    TerminalSheet(onDismiss = onDismiss) {
        SheetHeader(title = title, onDismiss = onDismiss)
        HorizontalDivider(thickness = 1.dp, color = palette.line)
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            items(options) { option ->
                val isSelected = option.value == selected
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .terminalClickable(
                            role = Role.RadioButton,
                            onClick = { onSelect(option.value) },
                        )
                        .semantics { this.selected = isSelected }
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (isSelected) "●" else "○",
                        style = MutadioType.meta,
                        color = if (isSelected) palette.accent else palette.dim,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = option.label,
                        style = MutadioType.body,
                        color = if (isSelected) palette.bright else palette.mid,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
internal fun SheetHeader(title: String, onDismiss: () -> Unit) {
    val palette = LocalMutadioPalette.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title.uppercase(),
            style = MutadioType.title,
            color = palette.bright,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .semantics { contentDescription = "Close" }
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

/** Full-screen dim plus a bottom-anchored surface panel, without Material chrome. */
@Composable
internal fun TerminalSheet(
    onDismiss: () -> Unit,
    scrollContent: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalMutadioPalette.current
    val density = LocalDensity.current
    val view = LocalView.current
    val navigationBottomPx = ViewCompat.getRootWindowInsets(view)
        ?.getInsets(WindowInsetsCompat.Type.navigationBars())
        ?.bottom ?: 0
    val navigationBottom = with(density) { navigationBottomPx.toDp() }
    val bottomPadding = maxOf(navigationBottom, 24.dp)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.6f))
                    // The scrim dismisses on tap but is deliberately not a
                    // focusable control: TalkBack users use the labelled close
                    // button or the system Back gesture.
                    .pointerInput(onDismiss) {
                        detectTapGestures { onDismiss() }
                    },
            )
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 620.dp),
                color = palette.surface,
            ) {
                Column(
                    modifier = Modifier
                        .padding(
                            start = 16.dp,
                            top = 12.dp,
                            end = 16.dp,
                            bottom = bottomPadding,
                        )
                        .then(
                            if (scrollContent) {
                                Modifier.verticalScroll(rememberScrollState())
                            } else {
                                Modifier
                            },
                        ),
                    content = content,
                )
            }
        }
    }
}
