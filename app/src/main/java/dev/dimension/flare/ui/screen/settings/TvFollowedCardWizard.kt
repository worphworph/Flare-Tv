package dev.dimension.flare.ui.screen.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.paging.LoadState
import dev.dimension.flare.R
import dev.dimension.flare.common.PagingState
import dev.dimension.flare.data.model.tab.TimelineFilterConfig
import dev.dimension.flare.data.model.tab.UiSourceTimelineTabItem
import dev.dimension.flare.data.model.tab.UiTimelineTabItem
import dev.dimension.flare.data.model.tab.createLocalFollowedAccountsCard
import dev.dimension.flare.model.AccountType
import dev.dimension.flare.model.MicroBlogKey
import dev.dimension.flare.ui.component.AvatarComponent
import dev.dimension.flare.ui.component.resolveText
import dev.dimension.flare.ui.model.UiProfile
import dev.dimension.flare.ui.presenter.invoke
import dev.dimension.flare.ui.presenter.profile.FollowingPresenter
import dev.dimension.flare.ui.screen.home.TimelineFilterDialog
import dev.dimension.flare.ui.screen.profile.matchesFollowedAccount
import kotlinx.coroutines.delay
import moe.tlaster.precompose.molecule.producePresenter
import java.util.UUID

private const val X_PLATFORM_ID = "xQt"

@Composable
internal fun TvFollowedCardWizard(
    accountProfiles: List<UiProfile>,
    existing: UiSourceTimelineTabItem? = null,
    onDismiss: () -> Unit,
    onConfirm: (UiTimelineTabItem) -> Unit,
) {
    val accounts = remember(accountProfiles) { accountProfiles.filter { it.platformId == X_PLATFORM_ID } }
    val originalTitle = existing?.title?.resolveText().orEmpty()
    var owner by remember(existing?.id) { mutableStateOf(existing?.localFollowedAccountsOwner) }
    var name by remember(existing?.id) { mutableStateOf(originalTitle) }
    var selected by remember(existing?.id) { mutableStateOf(existing?.filterConfig?.allowedAuthorKeys?.toSet().orEmpty()) }
    var filters by remember(existing?.id) { mutableStateOf(existing?.filterConfig ?: TimelineFilterConfig()) }
    var showFilters by remember { mutableStateOf(false) }
    val cancelFocus = remember { FocusRequester() }

    LaunchedEffect(accounts, owner) {
        if (owner == null && accounts.size == 1) owner = accounts.single().key
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(.94f).fillMaxHeight(.92f),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    stringResource(if (existing == null) R.string.tv13_create_local else R.string.tv13_edit_local),
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(stringResource(R.string.tv13_local_description), style = MaterialTheme.typography.bodySmall)
                if (owner == null) {
                    Text(stringResource(R.string.tv13_choose_account))
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(accounts, key = { it.key.toString() }) { account ->
                            OutlinedButton(onClick = { owner = account.key; selected = emptySet() }, modifier = Modifier.fillMaxWidth()) {
                                Text(account.handle.display)
                            }
                        }
                        if (accounts.isEmpty()) {
                            item { Text(stringResource(R.string.tv13_no_accounts)) }
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text(stringResource(R.string.tv13_card_name)) },
                            modifier = Modifier.weight(1f).testTag("tv13-card-name"),
                            singleLine = true,
                        )
                        OutlinedButton(onClick = { showFilters = true }) { Text(stringResource(R.string.tab_settings_filter_title)) }
                        if (accounts.size > 1 && existing == null) {
                            TextButton(onClick = { owner = null; selected = emptySet() }) { Text(stringResource(R.string.tv13_change_account)) }
                        }
                    }
                    val currentOwner = checkNotNull(owner)
                    key(currentOwner) {
                        TvFollowedCardAccounts(
                            owner = currentOwner,
                            selected = selected,
                            onToggle = { profile ->
                                selected = if (profile.key in selected) selected - profile.key else selected + profile.key
                            },
                            onClear = { selected = emptySet() },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onDismiss, modifier = Modifier.focusRequester(cancelFocus)) {
                        Text(stringResource(android.R.string.cancel))
                    }
                    Button(
                        modifier = Modifier.testTag("tv13-card-save"),
                        enabled = owner != null && name.isNotBlank() && selected.isNotEmpty(),
                        onClick = {
                            val chosenOwner = owner ?: return@Button
                            val card = existing?.withFollowedAccounts(name.trim(), selected.toList(), filters)
                                ?: createLocalFollowedAccountsCard(
                                    cardId = "local-following:${UUID.randomUUID()}",
                                    owner = chosenOwner,
                                    name = name.trim(),
                                    authors = selected.toList(),
                                    filters = filters,
                                )
                            onConfirm(card)
                        },
                    ) {
                        Text(stringResource(if (existing == null) R.string.tv13_create else R.string.tv13_save))
                    }
                }
            }
        }
    }

    if (showFilters) {
        TimelineFilterDialog(
            filterConfig = filters,
            onDismissRequest = { showFilters = false },
            onConfirm = { filters = it; showFilters = false },
        )
    }
}

@Composable
private fun TvFollowedCardAccounts(
    owner: MicroBlogKey,
    selected: Set<MicroBlogKey>,
    onToggle: (UiProfile) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by producePresenter(key = "tv13-followed-$owner") {
        remember(owner) { FollowingPresenter(AccountType.Specific(owner), owner) }.invoke()
    }
    val data = state.listState
    val success = data as? PagingState.Success<UiProfile>
    val count = success?.itemCount ?: 0
    val append = success?.appendState
    var query by remember(owner) { mutableStateOf("") }
    val searchFocus = remember(owner) { FocusRequester() }
    LaunchedEffect(owner) {
        withFrameNanos { }
        runCatching { searchFocus.requestFocus() }
    }

    // Search through the same paginated Following directory, not public search.
    // Pace requests as the query settles. Never request individual post feeds here.
    LaunchedEffect(query, count, append) {
        if (query.isNotBlank() && success != null && count > 0 && append is LoadState.NotLoading && !append.endOfPaginationReached) {
            delay(700L)
            success[count - 1]
        }
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                query, { query = it },
                label = { Text(stringResource(R.string.tv13_search_followed)) },
                singleLine = true,
                modifier = Modifier.weight(1f).focusRequester(searchFocus).testTag("tv13-card-search"),
            )
            if (query.isNotEmpty()) {
                TextButton(onClick = { query = "" }) { Text(stringResource(R.string.clear_search)) }
            }
            Text(stringResource(R.string.tv13_selected, selected.size))
            TextButton(onClick = onClear, enabled = selected.isNotEmpty()) { Text(stringResource(R.string.tv13_clear_selected)) }
        }
        when (data) {
            is PagingState.Loading -> Text(stringResource(R.string.tv13_loading_followed))
            is PagingState.Error -> OutlinedButton(onClick = data.onRetry) { Text(stringResource(R.string.tv_following_retry)) }
            is PagingState.Empty -> Text(stringResource(R.string.tv13_no_followed))
            is PagingState.Success -> {
                // Keep paging access hints on the unfiltered list; a search only
                // renders matches from already-loaded pages and asks for more above.
                val matches = remember(data, query, count) {
                    (0 until count).mapNotNull { index ->
                        data.peek(index)?.takeIf { matchesFollowedAccount(it, query) }?.let { index to it }
                    }.distinctBy { it.second.key }
                }
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(matches, key = { it.second.key.toString() }) { (index, user) ->
                        if (query.isBlank()) data[index]
                        val checked = user.key in selected
                        OutlinedButton(
                            onClick = { onToggle(user) },
                            modifier = Modifier.fillMaxWidth().testTag("tv13-followed-${user.key}"),
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AvatarComponent(user.avatar, size = 40.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(user.name.innerText, maxLines = 1)
                                    Text(user.handle.display, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                                }
                                Checkbox(checked = checked, onCheckedChange = null)
                            }
                        }
                    }
                    if (matches.isEmpty()) {
                        item {
                            Text(stringResource(if (append is LoadState.NotLoading && append.endOfPaginationReached) R.string.tv13_no_followed else R.string.tv13_loading_followed))
                        }
                    }
                    if (append is LoadState.Error) {
                        item { OutlinedButton(onClick = data::retry) { Text(stringResource(R.string.tv_following_retry)) } }
                    } else if (append is LoadState.NotLoading && !append.endOfPaginationReached && count > 0) {
                        item {
                            OutlinedButton(onClick = { data[count - 1] }) { Text(stringResource(R.string.tv13_more_followed)) }
                        }
                    }
                }
            }
        }
    }
}
