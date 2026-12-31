package dev.dimension.flare.ui.screen.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.List
import dev.dimension.flare.R
import dev.dimension.flare.ui.common.itemsIndexed
import dev.dimension.flare.ui.component.ErrorContent
import dev.dimension.flare.ui.component.ItemPlaceHolder
import dev.dimension.flare.ui.component.status.ListEmptyView
import dev.dimension.flare.ui.model.UiList
import dev.dimension.flare.ui.model.takeSuccess
import dev.dimension.flare.ui.strings.ComposeUiString
import dev.dimension.flare.ui.strings.composeString

internal fun LazyListScope.tvListRows(
    state: AllListWithTabsPresenter.State,
    toList: (UiList) -> Unit,
    editList: (UiList) -> Unit,
    deleteList: (UiList) -> Unit,
) {
    itemsIndexed(
        state.items,
        key = { it.id },
        emptyContent = {
            ListEmptyView(text = composeString(ComposeUiString.list_empty), icon = FontAwesomeIcons.Solid.List)
        },
        errorContent = { ErrorContent(error = it, onRetry = state::refresh) },
        loadingContent = { _, _ -> ItemPlaceHolder() },
    ) { _, _, item ->
        val pinned = state.pins.takeSuccess()?.contains(item)
        TvListRow(
            item = item,
            pinned = pinned,
            onOpen = { toList(item) },
            onPin = { if (pinned == true) state.unpinTab(item) else state.pinTab(item) },
            onEdit = if (!item.readonly) ({ editList(item) }) else null,
            onDelete = if (!item.readonly) ({ deleteList(item) }) else null,
        )
    }
}

/** Keep navigation to content, pin, edit and delete as sibling focus targets. */
@Composable
internal fun TvListRow(
    item: UiList,
    pinned: Boolean?,
    onOpen: () -> Unit,
    onPin: () -> Unit,
    onEdit: (() -> Unit)?,
    onDelete: (() -> Unit)?,
) {
    val openFocus = remember(item.id) { FocusRequester() }
    val pinFocus = remember(item.id) { FocusRequester() }
    val editFocus = remember(item.id) { FocusRequester() }
    val deleteFocus = remember(item.id) { FocusRequester() }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedButton(
            onClick = onOpen,
            modifier = Modifier.weight(1f).testTag("tv-list-open").focusRequester(openFocus).focusProperties {
                if (pinned != null) right = pinFocus
                else if (onEdit != null) right = editFocus
                else if (onDelete != null) right = deleteFocus
            },
        ) {
            Column(Modifier.fillMaxWidth()) {
                Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                (item as? UiList.List)?.description?.takeIf { it.isNotBlank() }?.let {
                    Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (pinned != null) {
            OutlinedButton(
                onClick = onPin,
                modifier = Modifier.testTag("tv-list-pin").focusRequester(pinFocus).focusProperties {
                    left = openFocus
                    if (onEdit != null) right = editFocus
                    else if (onDelete != null) right = deleteFocus
                },
            ) { Text(stringResource(if (pinned) R.string.tv13_unpin_list else R.string.tv13_pin_list)) }
        }
        if (onEdit != null) {
            OutlinedButton(
                onClick = onEdit,
                modifier = Modifier.testTag("tv-list-edit").focusRequester(editFocus).focusProperties {
                    left = if (pinned != null) pinFocus else openFocus
                    if (onDelete != null) right = deleteFocus
                },
            ) { Text(stringResource(R.string.list_edit)) }
        }
        if (onDelete != null) {
            OutlinedButton(
                onClick = onDelete,
                modifier = Modifier.testTag("tv-list-delete").focusRequester(deleteFocus).focusProperties {
                    left = if (onEdit != null) editFocus else if (pinned != null) pinFocus else openFocus
                },
            ) { Text(stringResource(R.string.list_delete), color = MaterialTheme.colorScheme.error) }
        }
    }
}
