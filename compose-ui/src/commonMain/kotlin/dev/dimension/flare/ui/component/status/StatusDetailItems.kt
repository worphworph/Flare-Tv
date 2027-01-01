package dev.dimension.flare.ui.component.status

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import dev.dimension.flare.ui.component.platform.PlatformText
import dev.dimension.flare.ui.render.RenderContent
import dev.dimension.flare.ui.render.RenderRun
import dev.dimension.flare.ui.model.UiTimelineV2
import dev.dimension.flare.ui.route.DeeplinkRoute
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Check
import compose.icons.fontawesomeicons.solid.Language
import compose.icons.fontawesomeicons.solid.Images
import compose.icons.fontawesomeicons.solid.Link
import compose.icons.fontawesomeicons.solid.Users
import compose.icons.fontawesomeicons.solid.ChevronDown
import dev.dimension.flare.common.PagingState
import dev.dimension.flare.model.MicroBlogKey
import dev.dimension.flare.model.AccountType
import dev.dimension.flare.ui.component.ErrorContent
import dev.dimension.flare.ui.component.FAIcon
import dev.dimension.flare.ui.component.Text
import dev.dimension.flare.ui.component.UnderlinedTabs
import dev.dimension.flare.ui.component.platform.PlatformDropdownMenu
import dev.dimension.flare.ui.component.platform.PlatformDropdownMenuItem
import dev.dimension.flare.ui.component.platform.PlatformTextButton
import dev.dimension.flare.ui.component.tvMenuFocus
import dev.dimension.flare.ui.model.UiState
import dev.dimension.flare.ui.model.UiProfile
import dev.dimension.flare.ui.model.ClickEvent
import dev.dimension.flare.ui.model.ClickContext
import dev.dimension.flare.ui.model.TranslationBarState
import dev.dimension.flare.ui.model.onClicked
import dev.dimension.flare.ui.model.batchStatusTranslationEvents
import dev.dimension.flare.ui.model.statusTranslationRequests
import dev.dimension.flare.ui.route.toUri
import dev.dimension.flare.ui.model.asTimelinePostItem
import dev.dimension.flare.ui.component.LocalTimelineAppearance
import androidx.compose.runtime.staticCompositionLocalOf
import dev.dimension.flare.ui.presenter.status.StatusContextPresenter
import dev.dimension.flare.ui.strings.ComposeUiString
import dev.dimension.flare.ui.strings.composeString

public fun LazyStaggeredGridScope.statusDetail(
    state: StatusContextPresenter.State,
    statusKey: MicroBlogKey,
    tabs: @Composable () -> Unit = { StatusDetailTabs(state) },
    controlsDivider: @Composable () -> Unit = {},
) {
    statusDetailHeaderItems(
        state = state,
        statusKey = statusKey,
        splitFallback = false,
    )
    statusDetailBodyItems(
        state = state,
        statusKey = statusKey,
        tabs = tabs,
        controlsDivider = controlsDivider,
    )
}

public fun LazyStaggeredGridScope.statusDetailHeaderItems(
    state: StatusContextPresenter.State,
    statusKey: MicroBlogKey,
    splitFallback: Boolean = true,
) {
    if (state.header.isNotEmpty()) {
        state.header.forEachIndexed { index, post ->
            item(key = post.stableItemKey) {
                AdaptiveCard(index = index, totalCount = state.header.size, respectTimelineMode = true) {
                    StatusItem(post, detailStatusKey = statusKey)
                }
            }
        }
    } else if (splitFallback) {
        when (val current = state.current) {
            is UiState.Loading -> {
                item(key = "status_detail_header_loading") {
                    AdaptiveCard(index = 0, totalCount = 1, respectTimelineMode = true) {
                        StatusItem(item = null)
                    }
                }
            }

            is UiState.Error -> {
                item(key = "status_detail_header_error", span = StaggeredGridItemSpan.FullLine) {
                    ErrorContent(
                        error = current.throwable,
                        onRetry = state::refreshAsync,
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                    )
                }
            }

            is UiState.Success -> {
                item(key = current.data.stableItemKey) {
                    AdaptiveCard(index = 0, totalCount = 1, respectTimelineMode = true) {
                        StatusItem(current.data, detailStatusKey = statusKey)
                    }
                }
            }
        }
    }
}

public fun LazyStaggeredGridScope.statusDetailBodyItems(
    state: StatusContextPresenter.State,
    statusKey: MicroBlogKey,
    tabs: @Composable () -> Unit = { StatusDetailTabs(state) },
    controlsDivider: @Composable () -> Unit = {},
    suppressMirroredHeaderError: Boolean = false,
    includeControls: Boolean = true,
) {
    if (suppressMirroredHeaderError && state.header.isEmpty() && state.current is UiState.Error) {
        return
    }
    // Keep the controls from becoming the scroll anchor before the post arrives.
    if (includeControls && state.header.isNotEmpty() && (state.tabs.size > 1 || state.filters.isNotEmpty())) {
        item(key = "status_detail_controls", span = StaggeredGridItemSpan.FullLine) {
            Column(Modifier.fillMaxWidth()) {
                StatusDetailControls(state, tabs)
                controlsDivider()
            }
        }
    }
    val children = state.listState
    when {
        children !is PagingState.Empty -> {
            status(children, detailStatusKey = statusKey)
        }

        state.selectedFilterId != state.defaultFilterId -> {
            item(span = StaggeredGridItemSpan.FullLine) {
                ListEmptyView(Modifier.fillMaxWidth(), text = composeString(ComposeUiString.status_detail_filter_empty))
            }
        }

        state.tabs.isNotEmpty() || state.header.isEmpty() -> {
            status(children, detailStatusKey = statusKey)
        }
    }
}

@Composable
public fun StatusDetailControls(
    state: StatusContextPresenter.State,
    tabs: @Composable () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            if (state.tabs.size > 1) tabs()
        }
        val filter = state.filters.firstOrNull { it.id == state.selectedFilterId }
        if (filter != null) {
            var expanded by remember(state.selectedTabId) { mutableStateOf(false) }
            Box(Modifier.padding(horizontal = 8.dp)) {
                PlatformTextButton(onClick = { expanded = true }, modifier = Modifier.testTag("status-detail-filter")) {
                    Text(filter.title, modifier = Modifier.widthIn(max = 112.dp))
                    FAIcon(FontAwesomeIcons.Solid.ChevronDown, null, modifier = Modifier.padding(start = 6.dp).size(10.dp))
                }
                PlatformDropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                    state.filters.forEach { option ->
                        PlatformDropdownMenuItem(
                            text = { Text(option.title) },
                            onClick = {
                                state.selectFilter(option.id)
                                expanded = false
                            },
                            trailingIcon =
                                if (option.id == filter.id) {
                                    { FAIcon(FontAwesomeIcons.Solid.Check, null) }
                                } else {
                                    null
                                },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusDetailTabs(state: StatusContextPresenter.State) {
    UnderlinedTabs(
        titles = state.tabs.map { it.title },
        selectedIndex = state.tabs.indexOfFirst { it.id == state.selectedTabId },
        onTabSelected = { state.selectTab(state.tabs[it].id) },
    )
}

// Provided only inside the TV detail pane when its actions are rendered in
// a fixed footer. Parent/quoted posts retain their own existing actions.
public val LocalTvPinnedDetailActions: androidx.compose.runtime.ProvidableCompositionLocal<Boolean> =
    staticCompositionLocalOf { false }

public val LocalTvTextOnlyDetail: androidx.compose.runtime.ProvidableCompositionLocal<Boolean> =
    staticCompositionLocalOf { false }

public data class TvDetailPostKey(val accountType: AccountType, val statusKey: MicroBlogKey)

public val LocalTvPinnedDetailPostKeys: androidx.compose.runtime.ProvidableCompositionLocal<Set<TvDetailPostKey>> =
    staticCompositionLocalOf { emptySet() }

private fun tvDetailPosts(item: UiTimelineV2.TimelinePostItem): List<UiTimelineV2.Post> =
    (listOf(item.displayPost) + item.presentation.quotes)
        .distinctBy { TvDetailPostKey(it.accountType, it.statusKey) }

public fun tvDetailPostKeys(item: UiTimelineV2?): Set<TvDetailPostKey> =
    item?.asTimelinePostItem()?.let { root ->
        tvDetailPosts(root).map { TvDetailPostKey(it.accountType, it.statusKey) }.toSet()
    }.orEmpty()

public data class TvDetailAuthor(val profile: UiProfile, val accountType: AccountType) {
    public val profileUri: String get() = DeeplinkRoute.Profile.User(accountType, profile.key).toUri()
}

/** Real profiles only: do not infer authors from mentions, handles in text or the replies. */
public fun tvDetailAuthors(item: UiTimelineV2.TimelinePostItem): List<TvDetailAuthor> =
    buildList {
        tvDetailPosts(item).forEach { post -> post.user?.let { add(TvDetailAuthor(it, post.accountType)) } }
        if (item.presentation.repost != null) {
            item.post.user?.let { add(TvDetailAuthor(it, item.post.accountType)) }
        }
        val message = item.presentation.message
        if (message != null && (message.type as? UiTimelineV2.Message.Type.Localized)?.data ==
            UiTimelineV2.Message.Type.Localized.MessageId.Repost) {
            message.user?.let { add(TvDetailAuthor(it, message.accountType)) }
        }
    }.distinctBy { it.profile.platformId to it.profile.key }

public data class TvDetailTranslationTarget(
    val key: TvDetailPostKey,
    val status: TranslationBarState.Status,
    val event: ClickEvent,
)

/** Collect the real per-post actions already bound by the translation presenter. */
public fun tvDetailTranslationTargets(item: UiTimelineV2.TimelinePostItem): List<TvDetailTranslationTarget> =
    tvDetailPosts(item).mapNotNull { post ->
        post.translationBar?.let {
            if (it.status == TranslationBarState.Status.Translating || it.clickEvent.statusTranslationRequests().isNotEmpty())
                TvDetailTranslationTarget(TvDetailPostKey(post.accountType, post.statusKey), it.status, it.clickEvent)
            else null
        }
    }

/** Never toggle already-translated content when some of the group still offers translation. */
public fun tvDetailTranslationActions(targets: List<TvDetailTranslationTarget>): List<TvDetailTranslationTarget> {
    val status = when {
        targets.any { it.status == TranslationBarState.Status.Idle } -> TranslationBarState.Status.Idle
        targets.any { it.status == TranslationBarState.Status.Translating } -> return emptyList()
        targets.any { it.status == TranslationBarState.Status.Failed } -> TranslationBarState.Status.Failed
        else -> TranslationBarState.Status.Translated
    }
    return targets.filter { it.status == status && it.event != ClickEvent.Noop }.distinctBy { it.event }
}

public data class TvPostLink(val label: String, val url: String)

/** Use URLs from the already parsed text, not text matching or an external fetch. */
public fun tvPostLinks(post: UiTimelineV2.Post): List<TvPostLink> {
    val text = listOfNotNull(post.content.original, post.content.translation)
    return (text.flatMap { rich ->
        rich.renderRuns.filterIsInstance<RenderContent.Text>().flatMap { block ->
            block.runs.filterIsInstance<RenderRun.Text>().mapNotNull { run ->
                run.style.link?.takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) || DeeplinkRoute.isDeeplink(it) }
                    ?.let { TvPostLink(run.text.ifBlank { it }, it) }
            }
        }
    } + listOfNotNull(post.card?.let { card -> card.url.takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) || DeeplinkRoute.isDeeplink(it) }?.let { TvPostLink(card.title.ifBlank { it }, it) } })).distinctBy { it.url }
}

@Composable
public fun TvPinnedDetailActions(state: StatusContextPresenter.State, modifier: Modifier = Modifier) {
    val item = when (val value = state.current) {
        is UiState.Success -> value.data.asTimelinePostItem()
        else -> null
    } ?: return
    val current = item.displayPost
    val appearance = LocalTimelineAppearance.current
    val authors = tvDetailAuthors(item)
    val translationTargets = if (appearance.showTranslateButton) tvDetailTranslationTargets(item) else emptyList()
    val translationActions = tvDetailTranslationActions(translationTargets)
    var requested by remember(current.accountType, current.statusKey) { mutableStateOf(emptySet<TvDetailTranslationTarget>()) }
    LaunchedEffect(translationTargets) {
        // Release the click guard only when the provider has reported a new state.
        requested = requested.intersect(translationTargets.toSet())
    }
    val availableTranslations = translationActions.filterNot { it in requested }
    val translationLabel = when {
        availableTranslations.isEmpty() -> ComposeUiString.translation_badge_translating
        availableTranslations.first().status == TranslationBarState.Status.Failed -> ComposeUiString.translation_retry
        availableTranslations.first().status == TranslationBarState.Status.Translated -> ComposeUiString.translation_show_original
        else -> ComposeUiString.status_detail_translate
    }
    val allowed = current.contentWarning?.original?.isEmpty != false || appearance.expandContentWarning
    val links = remember(current.content, current.card, allowed) { if (allowed) tvPostLinks(current) else emptyList() }
    val mediaIndex = if (allowed && appearance.showMedia && (!current.sensitive || appearance.showSensitiveContent))
        current.images.indexOfFirst { it !is dev.dimension.flare.ui.model.UiMedia.Image || !it.sensitive || appearance.showSensitiveContent } else -1
    val uri = LocalUriHandler.current
    var expanded by remember(current.statusKey) { mutableStateOf(false) }
    var authorsExpanded by remember(current.statusKey) { mutableStateOf(false) }
    Column(modifier.fillMaxWidth()) {
        if (mediaIndex >= 0 || links.isNotEmpty() || authors.isNotEmpty() || translationTargets.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (mediaIndex >= 0) {
                    TvDetailActionButton(onClick = { current.openMedia(mediaIndex, uri::openUri) }, modifier = Modifier.testTag("tv-post-media")) {
                        FAIcon(FontAwesomeIcons.Solid.Images, composeString(ComposeUiString.tv_post_media), Modifier.size(24.dp))
                    }
                }
                if (links.isNotEmpty()) {
                    Box {
                        TvDetailActionButton(onClick = { expanded = true }, modifier = Modifier.testTag("tv-post-links")) {
                            FAIcon(FontAwesomeIcons.Solid.Link, composeString(ComposeUiString.tv_post_links) + " (" + links.size + ")", Modifier.size(24.dp))
                        }
                        PlatformDropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                            links.forEach { link ->
                                PlatformDropdownMenuItem(text = { PlatformText(link.label, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                    onClick = { expanded = false; uri.openUri(link.url) })
                            }
                        }
                    }
                }
                if (authors.isNotEmpty()) {
                    Box {
                        TvDetailActionButton(
                            onClick = { authorsExpanded = true },
                            modifier = Modifier.testTag("tv-post-users"),
                        ) {
                            FAIcon(FontAwesomeIcons.Solid.Users, composeString(ComposeUiString.tv_post_users) + " (" + authors.size + ")", Modifier.size(24.dp))
                        }
                        PlatformDropdownMenu(authorsExpanded, onDismissRequest = { authorsExpanded = false }) {
                            authors.forEach { author ->
                                PlatformDropdownMenuItem(
                                    text = {
                                        Column {
                                            PlatformText(author.profile.name.innerText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            PlatformText(author.profile.handle.display, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    },
                                    onClick = { authorsExpanded = false; uri.openUri(author.profileUri) },
                                )
                            }
                        }
                    }
                }
                if (translationTargets.isNotEmpty()) {
                    TvDetailActionButton(
                        onClick = {
                            batchStatusTranslationEvents(availableTranslations.map { it.event })?.let { batch ->
                                requested = requested + availableTranslations
                                batch.onClicked(ClickContext(launcher = uri::openUri))
                            }
                        },
                        modifier = Modifier.testTag("tv-post-translation"),
                    ) {
                        FAIcon(FontAwesomeIcons.Solid.Language, composeString(translationLabel), Modifier.size(24.dp))
                    }
                }
            }
        }
        if (current.hasVisiblePostActions(appearance, isDetail = true)) StatusActions(current.actions, modifier = Modifier.fillMaxWidth())
    }
}


@Composable
private fun TvDetailActionButton(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier = modifier.size(48.dp).tvMenuFocus(true).clickable(
            interactionSource = null,
            indication = null,
            role = Role.Button,
            onClick = onClick,
        ),
        contentAlignment = Alignment.Center,
    ) { content() }
}
