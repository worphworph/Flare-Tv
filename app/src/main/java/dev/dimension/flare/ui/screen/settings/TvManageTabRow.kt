package dev.dimension.flare.ui.screen.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.dimension.flare.R
import dev.dimension.flare.data.model.tab.UiTimelineTabItem
import dev.dimension.flare.ui.component.TabIcon
import dev.dimension.flare.ui.component.Text as UiText

/**
 * Independent sibling controls: the full-row selectable Material list item used
 * previously intercepted traversal to its trailing controls on TV.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun TvManageTabRow(
    item: UiTimelineTabItem,
    modifier: Modifier = Modifier,
    onEdit: () -> Unit,
    onMove: ((Int) -> Unit)?,
    onDelete: (() -> Unit)?,
) {
    val editFocus = remember(item.id) { FocusRequester() }
    val moveFocus = remember(item.id) { FocusRequester() }
    val deleteFocus = remember(item.id) { FocusRequester() }
    var moving by remember(item.id) { mutableStateOf(false) }
    var moves by remember(item.id) { mutableIntStateOf(0) }
    var confirmDelete by remember(item.id) { mutableStateOf(false) }

    BackHandler(enabled = moving) { moving = false }
    LaunchedEffect(moves) {
        if (moves != 0 && moving) {
            withFrameNanos { }
            // Lazy items retain their stable ID while their index changes.
            runCatching { moveFocus.requestFocus() }
        }
    }

    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedButton(
            onClick = onEdit,
            modifier = Modifier.weight(1f).testTag("tv13-tab-edit").focusRequester(editFocus).focusProperties {
                if (onMove != null) right = moveFocus
                else if (onDelete != null) right = deleteFocus
            },
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TabIcon(item)
                UiText(item.title, modifier = Modifier.weight(1f))
                Text(stringResource(R.string.tab_settings_edit))
            }
        }

        if (onMove != null) {
            val moveLabel = stringResource(if (moving) R.string.tv13_finish_move else R.string.tv13_move)
            val moveModifier = Modifier.testTag("tv13-tab-move").focusRequester(moveFocus)
                .focusProperties {
                    left = if (moving) FocusRequester.Cancel else editFocus
                    if (onDelete != null) right = if (moving) FocusRequester.Cancel else deleteFocus
                }.onPreviewKeyEvent { event ->
                    if (!moving || (event.key != Key.DirectionDown && event.key != Key.DirectionUp)) false
                    else {
                        // Consume both edges; never send the second edge to another control.
                        if (event.type == KeyEventType.KeyDown) {
                            onMove(if (event.key == Key.DirectionUp) -1 else 1)
                            moves++
                        }
                        true
                    }
                }
            OutlinedButton(
                onClick = { moving = !moving },
                modifier = moveModifier,
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (moving) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent,
                ),
            ) { Text(moveLabel) }
        }

        if (onDelete != null) {
            OutlinedButton(
                onClick = { confirmDelete = true },
                modifier = Modifier.testTag("tv13-tab-delete").focusRequester(deleteFocus).focusProperties {
                    left = if (onMove != null) moveFocus else editFocus
                },
            ) {
                Text(stringResource(R.string.tv13_remove), color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.tv13_remove_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    UiText(item.title)
                    Text(stringResource(R.string.tv13_remove_description))
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(android.R.string.cancel)) } },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete?.invoke() }) {
                    Text(stringResource(R.string.tv13_remove))
                }
            },
        )
    }
}
