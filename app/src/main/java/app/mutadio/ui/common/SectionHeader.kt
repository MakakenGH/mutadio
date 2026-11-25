package app.mutadio.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.mutadio.ui.theme.LocalMutadioPalette
import app.mutadio.ui.theme.MutadioType

/**
 * A rail or library section title with an optional trailing action such as
 * `ALL`. The action is only rendered as a control when [onAction] is set.
 */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val palette = LocalMutadioPalette.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title.uppercase(),
            style = MutadioType.meta.copy(fontWeight = FontWeight.Medium),
            color = palette.mid,
            modifier = Modifier.weight(1f),
        )
        if (action != null) {
            val actionModifier = if (onAction != null) {
                Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .terminalClickable(onClick = onAction)
                    .padding(horizontal = 8.dp)
            } else {
                Modifier.padding(horizontal = 8.dp)
            }
            Box(
                modifier = actionModifier,
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = action.uppercase(),
                    style = MutadioType.meta,
                    color = if (onAction != null) palette.accent else palette.dim,
                )
            }
        }
    }
}
