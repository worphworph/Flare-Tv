package dev.dimension.flare.ui.screen.list

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Check
import compose.icons.fontawesomeicons.solid.Plus
import compose.icons.fontawesomeicons.solid.Trash
import dev.dimension.flare.R
import dev.dimension.flare.common.PagingState
import dev.dimension.flare.model.AccountType
import dev.dimension.flare.model.MicroBlogKey
import dev.dimension.flare.ui.common.itemsIndexed
import dev.dimension.flare.ui.component.BackButton
import dev.dimension.flare.ui.component.FAIcon
import dev.dimension.flare.ui.component.FlareScaffold
import dev.dimension.flare.ui.component.FlareTopAppBar
import dev.dimension.flare.ui.model.UiProfile
import dev.dimension.flare.ui.presenter.invoke
import dev.dimension.flare.ui.presenter.list.EditListMemberPresenter
import dev.dimension.flare.ui.presenter.list.NativeListMemberBatch
import dev.dimension.flare.ui.presenter.profile.FollowingPresenter
import dev.dimension.flare.ui.theme.screenHorizontalPadding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import moe.tlaster.precompose.molecule.producePresenter

/** Keep only explicitly toggled entries, never infer removals from absent accounts. */
internal fun toggleNativeListMember(
    baseline: Set<MicroBlogKey>,
    pending: Map<MicroBlogKey, Boolean>,
    key: MicroBlogKey,
): Map<MicroBlogKey, Boolean> {
    val desired = !(pending[key] ?: (key in baseline))
    return if (desired == (key in baseline)) pending - key else pending + (key to desired)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TvNativeListMembersScreen(accountType: AccountType.Specific, listId: String, onBack: () -> Unit) {
    val following by producePresenter {
        remember(accountType) { FollowingPresenter(accountType, accountType.accountKey) }.invoke()
    }
    val publicSearch by producePresenter {
        remember(accountType, listId) { EditListMemberPresenter(accountType, listId) }.invoke()
    }
    val batch = remember(accountType, listId) { NativeListMemberBatch(accountType, listId) }
    var base by remember(accountType, listId) { mutableStateOf<Set<MicroBlogKey>?>(null) }
    var baselineError by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var pending by remember(accountType, listId) { mutableStateOf<Map<MicroBlogKey, Boolean>>(emptyMap()) }
    var names by remember { mutableStateOf<Map<MicroBlogKey, String>>(emptyMap()) }
    var failures by remember { mutableStateOf<List<String>>(emptyList()) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val searchState = rememberTextFieldState()
    var query by remember { mutableStateOf("") }
    var external by remember { mutableStateOf(false) }

    BackHandler(enabled = saving) {}
    LaunchedEffect(batch, attempt) {
        baselineError = false
        try {
            base = batch.members()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            baselineError = true
        }
    }
    val followed = following.listState as? PagingState.Success<UiProfile>
    val count = followed?.itemCount ?: 0
    val append = followed?.appendState
    // UiProfile has no account-relative follow flag; the X profile mapper
    // discards relationship metadata from People search. Use only positive
    // matches to already-present following pages, never trigger pagination here.
    val knownFollowing = remember(followed, count) {
        (0 until count).mapNotNull { followed?.peek(it)?.key }.toSet()
    }
    LaunchedEffect(query, count, append, external) {
        if (!external && query.isNotBlank() && followed != null && count > 0 &&
            append is LoadState.NotLoading && !append.endOfPaginationReached
        ) {
            delay(700)
            followed[count - 1]
        }
    }

    fun commitSearch() {
        query = searchState.text.toString().trim()
        if (external) publicSearch.setFilter(query)
    }
    fun toggle(user: UiProfile) {
        val initial = base ?: return
        names = names + (user.key to user.handle.display)
        pending = toggleNativeListMember(initial, pending, user.key)
    }
    fun confirm() {
        if (saving || pending.isEmpty() || base == null) return
        val requested = pending
        saving = true
        scope.launch {
            val failed = mutableListOf<String>()
            try {
                requested.entries.forEachIndexed { index, (key, member) ->
                    if (index != 0) delay(300)
                    try {
                        batch.setMember(key, member)
                        base = if (member) base.orEmpty() + key else base.orEmpty() - key
                        pending = pending - key
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        failed += names[key] ?: key.id
                    }
                }
                failures = failed
                if (failed.isEmpty()) onBack()
            } finally {
                saving = false
            }
        }
    }

    FlareScaffold(topBar = {
        FlareTopAppBar(
            title = { Text(stringResource(R.string.edit_list_member_title)) },
            navigationIcon = { BackButton(onBack = { if (!saving) onBack() }) },
        )
    }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = screenHorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TvListTextField(
                    state = searchState,
                    label = stringResource(if (external) R.string.tv13_search_public else R.string.tv13_search_following),
                    placeholder = stringResource(R.string.edit_list_member_placeholder),
                    enabled = !saving,
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    tag = "tv-member-search",
                    onDone = { commitSearch() },
                )
                OutlinedButton(onClick = { commitSearch() }, enabled = !saving) {
                    Text(stringResource(R.string.edit_list_member_search))
                }
                OutlinedButton(
                    onClick = { external = false; publicSearch.setFilter("") },
                    enabled = !saving,
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (!external) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent,
                    ),
                ) { Text(stringResource(R.string.tv13_show_following)) }
                OutlinedButton(
                    onClick = { external = true; publicSearch.setFilter(query) },
                    enabled = !saving,
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (external) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent,
                    ),
                ) { Text(stringResource(R.string.tv13_search_public)) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.tv13_members_pending, pending.count { it.value }, pending.count { !it.value }), Modifier.weight(1f))
                OutlinedButton(onClick = { pending = emptyMap(); failures = emptyList() }, enabled = !saving && pending.isNotEmpty()) {
                    Text(stringResource(android.R.string.cancel))
                }
                OutlinedButton(onClick = { confirm() }, enabled = !saving && pending.isNotEmpty() && base != null, modifier = Modifier.testTag("tv-member-confirm")) {
                    Text(stringResource(if (saving) R.string.tv13_saving_members else R.string.tv13_confirm_members))
                }
            }
            if (base == null) {
                if (baselineError) OutlinedButton(onClick = { attempt++ }) { Text(stringResource(R.string.tv13_member_check_error)) }
                else Text(stringResource(R.string.tv13_checking_members))
            }
            if (failures.isNotEmpty()) Text(
                stringResource(R.string.tv13_members_failed, failures.size, failures.take(5).joinToString()),
                color = MaterialTheme.colorScheme.error,
            )
            val matches = remember(followed, count, query) {
                if (query.isBlank()) emptyList() else (0 until count).mapNotNull { followed?.peek(it) }.filter {
                    it.name.innerText.contains(query, ignoreCase = true) ||
                        it.handle.display.contains(query.removePrefix("@"), ignoreCase = true)
                }
            }
            if (!external && query.isNotBlank() && append is LoadState.NotLoading && !append.endOfPaginationReached) {
                Text(stringResource(R.string.tv13_scanning_followed, count), style = MaterialTheme.typography.bodySmall)
            }
            val enabled = base != null && !saving
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (external) {
                    itemsIndexed(publicSearch.users, emptyContent = { Text(stringResource(R.string.edit_list_member_search_empty)) },
                        loadingContent = { _, _ -> Text(stringResource(R.string.tv13_checking_members)) },
                        errorContent = { Text(stringResource(R.string.edit_list_member_search_error)) },
                        key = { it.first.key.toString() }) { _, _, user ->
                        val profile = user.first
                        TvNativeMemberRow(profile, profile.key in base.orEmpty(), pending[profile.key], enabled, followedOnX = profile.key in knownFollowing) { toggle(profile) }
                    }
                } else if (query.isNotBlank()) {
                    items(matches, key = { it.key.toString() }) { profile ->
                        TvNativeMemberRow(profile, profile.key in base.orEmpty(), pending[profile.key], enabled) { toggle(profile) }
                    }
                    if (append is LoadState.Error && followed != null) item {
                        OutlinedButton(onClick = followed::retry) { Text(stringResource(R.string.tv13_retry)) }
                    }
                    if (append is LoadState.NotLoading && append.endOfPaginationReached && matches.isEmpty()) item {
                        Text(stringResource(R.string.edit_list_member_search_empty))
                    }
                } else {
                    itemsIndexed(following.listState, emptyContent = { Text(stringResource(R.string.edit_list_member_search_empty)) },
                        loadingContent = { _, _ -> Text(stringResource(R.string.tv13_checking_members)) },
                        errorContent = { Text(stringResource(R.string.edit_list_member_search_error)) },
                        key = { it.key.toString() }) { _, _, profile ->
                        TvNativeMemberRow(profile, profile.key in base.orEmpty(), pending[profile.key], enabled) { toggle(profile) }
                    }
                    if (append is LoadState.Error && followed != null) item {
                        OutlinedButton(onClick = followed::retry) { Text(stringResource(R.string.tv13_retry)) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TvNativeMemberRow(
    profile: UiProfile,
    existing: Boolean,
    pending: Boolean?,
    enabled: Boolean,
    followedOnX: Boolean = false,
    onToggle: () -> Unit,
) {
    val member = pending ?: existing
    OutlinedButton(onClick = onToggle, enabled = enabled, modifier = Modifier.fillMaxWidth().testTag("tv-member-${profile.key.id}")) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(profile.name.innerText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(profile.handle.display, style = MaterialTheme.typography.bodySmall)
                    if (followedOnX) Text(
                        stringResource(R.string.tv13_followed_badge),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("tv-member-followed"),
                    )
                }
            }
            FAIcon(
                imageVector = if (pending == false) FontAwesomeIcons.Solid.Trash
                    else if (member) FontAwesomeIcons.Solid.Check else FontAwesomeIcons.Solid.Plus,
                contentDescription = null,
            )
            Text(stringResource(when (pending) {
                true -> R.string.tv13_member_will_add
                false -> R.string.tv13_member_will_remove
                null -> if (member) R.string.tv13_member_existing else R.string.tv13_member_select
            }))
        }
    }
}
