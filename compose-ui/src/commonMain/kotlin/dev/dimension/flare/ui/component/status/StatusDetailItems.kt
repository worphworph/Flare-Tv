package dev.dimension.flare.ui.component.status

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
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
import compose.icons.fontawesomeicons.solid.ChevronDown
import dev.dimension.flare.common.PagingState
import dev.dimension.flare.model.MicroBlogKey
import dev.dimension.flare.ui.component.ErrorContent
import dev.dimension.flare.ui.component.FAIcon
import dev.dimension.flare.ui.component.Text
import dev.dimension.flare.ui.component.UnderlinedTabs
import dev.dimension.flare.ui.component.platform.PlatformDropdownMenu
import dev.dimension.flare.ui.component.platform.PlatformDropdownMenuItem
import dev.dimension.flare.ui.component.platform.PlatformTextButton
import dev.dimension.flare.ui.model.UiState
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
    val current = when (val value = state.current) {
        is UiState.Success -> value.data.asTimelinePostItem()?.displayPost
        else -> null
    } ?: return
    val appearance = LocalTimelineAppearance.current
    val allowed = current.contentWarning?.original?.isEmpty != false || appearance.expandContentWarning
    val links = remember(current.content, current.card, allowed) { if (allowed) tvPostLinks(current) else emptyList() }
    val mediaIndex = if (allowed && appearance.showMedia && (!current.sensitive || appearance.showSensitiveContent))
        current.images.indexOfFirst { it !is dev.dimension.flare.ui.model.UiMedia.Image || !it.sensitive || appearance.showSensitiveContent } else -1
    val uri = LocalUriHandler.current
    var expanded by remember(current.statusKey) { mutableStateOf(false) }
    Column(modifier.fillMaxWidth()) {
        if (mediaIndex >= 0 || links.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (mediaIndex >= 0) {
                    PlatformTextButton(onClick = { current.openMedia(mediaIndex, uri::openUri) }, modifier = Modifier.testTag("tv-post-media")) {
                        PlatformText(composeString(ComposeUiString.tv_post_media))
                    }
                }
                if (links.isNotEmpty()) {
                    Box {
                        PlatformTextButton(onClick = { expanded = true }, modifier = Modifier.testTag("tv-post-links")) {
                            PlatformText(composeString(ComposeUiString.tv_post_links) + " (" + links.size + ")")
                        }
                        PlatformDropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                            links.forEach { link ->
                                PlatformDropdownMenuItem(text = { PlatformText(link.label, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                    onClick = { expanded = false; uri.openUri(link.url) })
                            }
                        }
                    }
                }
            }
        }
        if (current.hasVisiblePostActions(appearance, isDetail = true)) StatusActions(current.actions, modifier = Modifier.fillMaxWidth())
    }
}
