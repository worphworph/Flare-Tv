package dev.dimension.flare.ui.screen.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.paging.LoadState
import dev.dimension.flare.ui.component.LocalTvNavigation
import dev.dimension.flare.ui.component.TvSearchEntry
import dev.dimension.flare.ui.component.FlareTopAppBar
import kotlinx.coroutines.delay
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Users
import dev.dimension.flare.R
import dev.dimension.flare.common.PagingState
import dev.dimension.flare.common.isRefreshing
import dev.dimension.flare.model.AccountType
import dev.dimension.flare.model.MicroBlogKey
import dev.dimension.flare.ui.common.itemsIndexed
import dev.dimension.flare.ui.component.BackButton
import dev.dimension.flare.ui.component.FlareLargeFlexibleTopAppBar
import dev.dimension.flare.ui.component.FlareScaffold
import dev.dimension.flare.ui.component.RefreshContainer
import dev.dimension.flare.ui.component.listCard
import dev.dimension.flare.ui.component.status.ListEmptyView
import dev.dimension.flare.ui.model.UiProfile
import dev.dimension.flare.ui.model.UiState
import dev.dimension.flare.ui.presenter.invoke
import dev.dimension.flare.ui.presenter.profile.FansPresenter
import dev.dimension.flare.ui.presenter.profile.FollowingPresenter
import dev.dimension.flare.ui.presenter.profile.UserListPresenter
import dev.dimension.flare.ui.screen.settings.AccountItem
import dev.dimension.flare.ui.theme.screenHorizontalPadding
import kotlinx.coroutines.launch
import moe.tlaster.precompose.molecule.producePresenter

@Composable
internal fun FollowingScreen(
    accountType: AccountType,
    userKey: MicroBlogKey,
    onBack: () -> Unit,
    onUserClick: (MicroBlogKey) -> Unit,
) {
    val state by producePresenter(
        key = "FollowingScreen$userKey",
    ) {
        val scope = rememberCoroutineScope()
        val state =
            remember(accountType, userKey) {
                FollowingPresenter(accountType, userKey)
            }.invoke()
        object : UserListPresenter.State by state {
            fun refresh() {
                scope.launch {
                    state.refreshSuspend()
                }
            }
        }
    }

    UserListScreen(
        data = state.listState,
        emptyMessage = stringResource(R.string.empty_following),
        title = {
            Text(text = stringResource(R.string.following_title))
        },
        onBack = onBack,
        isRefreshing = state.listState.isRefreshing,
        refresh = state::refresh,
        onUserClick = onUserClick,
        enableTvFollowingSearch = true,
    )
}

@Composable
internal fun FansScreen(
    accountType: AccountType,
    userKey: MicroBlogKey,
    onBack: () -> Unit,
    onUserClick: (MicroBlogKey) -> Unit,
) {
    val state by producePresenter(
        key = "FansScreen$userKey",
    ) {
        val scope = rememberCoroutineScope()
        val state =
            remember(accountType, userKey) {
                FansPresenter(accountType, userKey)
            }.invoke()
        object : UserListPresenter.State by state {
            fun refresh() {
                scope.launch {
                    state.refreshSuspend()
                }
            }
        }
    }

    UserListScreen(
        data = state.listState,
        emptyMessage = stringResource(R.string.empty_followers),
        title = {
            Text(text = stringResource(R.string.fans_title))
        },
        onBack = onBack,
        isRefreshing = state.listState.isRefreshing,
        refresh = state::refresh,
        onUserClick = onUserClick,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun UserListScreen(
    data: PagingState<UiProfile>,
    emptyMessage: String,
    title: @Composable () -> Unit,
    onBack: () -> Unit,
    isRefreshing: Boolean,
    refresh: () -> Unit,
    onUserClick: (MicroBlogKey) -> Unit,
    enableTvFollowingSearch: Boolean = false,
) {
    val tvSearch = enableTvFollowingSearch && LocalTvNavigation.current
    if (tvSearch) {
        TvFollowingList(data, emptyMessage, title, onBack, isRefreshing, refresh, onUserClick)
        return
    }
    val topAppBarScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    FlareScaffold(
        modifier = Modifier.nestedScroll(topAppBarScrollBehavior.nestedScrollConnection),
        topBar = {
            FlareLargeFlexibleTopAppBar(
                title = title,
                scrollBehavior = topAppBarScrollBehavior,
                navigationIcon = {
                    BackButton(onBack = onBack)
                },
            )
        },
    ) { contentPadding ->
        RefreshContainer(
            modifier =
                Modifier
                    .fillMaxSize(),
            indicatorPadding = contentPadding,
            isRefreshing = isRefreshing,
            onRefresh = refresh,
            content = {
                LazyColumn(
                    contentPadding = contentPadding,
                    modifier =
                        Modifier
                            .padding(horizontal = screenHorizontalPadding),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    itemsIndexed(
                        data,
                        emptyContent = {
                            ListEmptyView(
                                Modifier.fillParentMaxSize(),
                                text = emptyMessage,
                                icon = FontAwesomeIcons.Solid.Users,
                            )
                        },
                        loadingContent = { index, itemCount ->
                            AccountItem(
                                modifier =
                                    Modifier
                                        .listCard(
                                            index = index,
                                            totalCount = itemCount,
                                        ),
                                userState = UiState.Loading(),
                                onClick = { onUserClick(it) },
                                toLogin = {},
                            )
                        },
                    ) { index, itemCount, it ->
                        AccountItem(
                            modifier =
                                Modifier
                                    .listCard(
                                        index = index,
                                        totalCount = itemCount,
                                    ),
                            userState = UiState.Success(it),
                            onClick = { onUserClick(it) },
                            toLogin = {},
                        )
                    }
                }
            },
        )
    }
}

internal fun matchesFollowedAccount(profile: UiProfile, query: String): Boolean {
    val q = query.trim().removePrefix("@")
    return q.isEmpty() || profile.name.innerText.contains(q, ignoreCase = true) || profile.handle.display.contains(q, ignoreCase = true)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TvFollowingList(
    data: PagingState<UiProfile>, emptyMessage: String, title: @Composable () -> Unit, onBack: () -> Unit,
    isRefreshing: Boolean, refresh: () -> Unit, onUserClick: (MicroBlogKey) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var draft by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf(false) }
    val searchFocus = remember { FocusRequester() }
    val editorFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { withFrameNanos {}; runCatching { searchFocus.requestFocus() } }
    val success = data as? PagingState.Success<UiProfile>
    val count = success?.itemCount ?: 0
    val append = success?.appendState
    // Drive the same paged following source, not a global user search. Do not
    // fetch the whole list until the user actually commits a query.
    LaunchedEffect(query, count, append) {
        if (success != null && query.isNotBlank() && count > 0 && append is LoadState.NotLoading && !append.endOfPaginationReached) {
            delay(700L)
            success[count - 1]
        }
    }
    FlareScaffold(topBar = { FlareTopAppBar(title = title, navigationIcon = { BackButton(onBack) }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = screenHorizontalPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TvSearchEntry(query, true, searchFocus, onOpen = { draft = query; editing = true },
                trailing = if (query.isNotBlank()) { { TextButton(onClick = { query = "" }) { Text(stringResource(R.string.clear_search)) } } } else null,
                placeholder = stringResource(R.string.tv_following_search))
            if (query.isNotBlank()) {
                val matches = remember(data, count, query) { (0 until count).mapNotNull { success?.peek(it) }.filter { matchesFollowedAccount(it, query) } }
                if (append !is LoadState.NotLoading || !append.endOfPaginationReached) {
                    Text(stringResource(R.string.tv_following_search_scanning, count), style = MaterialTheme.typography.bodySmall)
                }
                if (append is LoadState.Error) TextButton(onClick = { success?.retry() }) { Text(stringResource(R.string.tv_following_retry)) }
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    items(matches, key = { it.key.toString() }) { user ->
                        AccountItem(userState = UiState.Success(user), onClick = onUserClick, toLogin = {})
                    }
                    if (matches.isEmpty() && append is LoadState.NotLoading && append.endOfPaginationReached) {
                        item { ListEmptyView(Modifier.fillMaxWidth(), text = emptyMessage, icon = FontAwesomeIcons.Solid.Users) }
                    }
                }
            } else {
                RefreshContainer(modifier = Modifier.weight(1f), isRefreshing = isRefreshing, onRefresh = refresh, content = {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        itemsIndexed(data,
                            emptyContent = { ListEmptyView(Modifier.fillParentMaxSize(), text = emptyMessage, icon = FontAwesomeIcons.Solid.Users) },
                            loadingContent = { _, _ -> AccountItem(userState = UiState.Loading(), onClick = onUserClick, toLogin = {}) },
                        ) { index, itemCount, user ->
                            AccountItem(modifier = Modifier.listCard(index = index, totalCount = itemCount), userState = UiState.Success(user), onClick = onUserClick, toLogin = {})
                        }
                    }
                })
            }
        }
    }
    if (editing) {
        val keyboard = LocalSoftwareKeyboardController.current
        val commit: () -> Unit = { query = draft.trim(); editing = false; keyboard?.hide() }
        AlertDialog(onDismissRequest = { editing = false }, title = { Text(stringResource(R.string.tv_following_search)) },
            text = {
                OutlinedTextField(draft, { draft = it }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().focusRequester(editorFocus).testTag("tv-following-search-input"),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { commit() }))
                LaunchedEffect(Unit) { withFrameNanos {}; runCatching { editorFocus.requestFocus() }; keyboard?.show() }
            },
            confirmButton = { TextButton(onClick = commit) { Text(stringResource(android.R.string.ok)) } },
        )
    }
}
