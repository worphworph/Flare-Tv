@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package dev.dimension.flare.ui.component.status

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import dev.dimension.flare.data.model.TimelineDisplayMode
import dev.dimension.flare.ui.common.plus
import dev.dimension.flare.ui.component.LocalGlobalAppearance
import dev.dimension.flare.ui.component.LocalTimelineAppearance
import dev.dimension.flare.ui.component.LocalTvNavigation
import dev.dimension.flare.ui.component.LocalTvRailFocus
import dev.dimension.flare.ui.component.LocalTimelinePlayback
import dev.dimension.flare.ui.component.TimelinePlaybackCoordinator
import dev.dimension.flare.ui.theme.PlatformTheme
import dev.dimension.flare.ui.theme.isLightTheme
import dev.dimension.flare.ui.theme.screenHorizontalPadding
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
public fun LazyStatusVerticalStaggeredGrid(
    modifier: Modifier = Modifier,
    columns: StaggeredGridCells = StaggeredGridCells.Adaptive(320.dp),
    state: LazyStaggeredGridState = rememberLazyStaggeredGridState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    reverseLayout: Boolean = false,
    verticalItemSpacing: Dp = 0.dp,
    horizontalArrangement: Arrangement.Horizontal =
        Arrangement.spacedBy(
            8.dp,
            Alignment.CenterHorizontally,
        ),
    flingBehavior: FlingBehavior = ScrollableDefaults.flingBehavior(),
    userScrollEnabled: Boolean = true,
    forceCardMode: Boolean = false,
    allowGalleryMode: Boolean = false,
    cardGridPadding: Dp? = null,
    tvReadingScroll: Boolean = false,
    tvReadingNextFocus: FocusRequester? = null,
    tvOnTopRefresh: (() -> Unit)? = null,
    tvOnTopTabs: (() -> Unit)? = null,
    content: LazyStaggeredGridScope.() -> Unit,
) {
    val displayMode = LocalTimelineAppearance.current.timelineDisplayMode
    val effectiveMode =
        if (forceCardMode || (displayMode == TimelineDisplayMode.Gallery && !allowGalleryMode)) {
            TimelineDisplayMode.Card
        } else {
            displayMode
        }
    val isGallery = effectiveMode == TimelineDisplayMode.Gallery
    val outerPadding =
        contentPadding +
            PaddingValues(
                horizontal = if (isGallery) screenHorizontalPadding else cardGridPadding ?: StatusComponentDefaults.cardHorizontalPadding,
            )
    val multiColumnPadding =
        if (isGallery || cardGridPadding != null) {
            outerPadding
        } else {
            contentPadding +
                PaddingValues(
                    horizontal = StatusComponentDefaults.cardHorizontalPadding - StatusComponentDefaults.multiColumnCardHorizontalPadding,
                )
        }
    val layoutDirection = LocalLayoutDirection.current
    val density = LocalDensity.current
    val viewportWidthPx by remember(state) {
        snapshotFlow { state.layoutInfo.viewportSize.width }
            .distinctUntilChanged()
    }.collectAsState(0)
    val tv = LocalTvNavigation.current
    val effectiveColumns =
        if (TvLanePolicy.useSingleColumn(tv, effectiveMode == TimelineDisplayMode.Plain)) {
            StaggeredGridCells.Fixed(1)
        } else if (isGallery) {
            TimelineGalleryGridCells
        } else {
            columns
        }
    val columnCount =
        with(density) {
            with(effectiveColumns) {
                val horizontalPadding =
                    multiColumnPadding.calculateStartPadding(layoutDirection).roundToPx() +
                        multiColumnPadding.calculateEndPadding(layoutDirection).roundToPx()
                calculateCrossAxisCellSizes(
                    (viewportWidthPx - horizontalPadding).coerceAtLeast(0),
                    horizontalArrangement.spacing.roundToPx(),
                ).size
            }
        }
    val bigScreen = !isGallery && columnCount > 1
    val plainTimeline = !bigScreen && effectiveMode == TimelineDisplayMode.Plain
    val padding =
        when {
            plainTimeline -> contentPadding
            bigScreen -> multiColumnPadding
            else -> outerPadding
        }
    val actualVerticalSpacing =
        when {
            isGallery -> 8.dp
            bigScreen -> verticalItemSpacing
            else -> 2.dp
        }
    val playbackScope = rememberCoroutineScope()
    val railFocus = LocalTvRailFocus.current
    val tvNavigation = remember(state, playbackScope, railFocus) { TvGridNavigation(state, playbackScope, railFocus) }
    DisposableEffect(tvNavigation) { onDispose { tvNavigation.cancelHold(); tvNavigation.cancelTopGesture() } }
    val readingFocus = remember { FocusRequester() }
    val readingTargets = remember { TvReadingTargets(readingFocus) }
    val readingScroll = remember(state, playbackScope) { TvReadingScroll(state, playbackScope) }
    DisposableEffect(readingScroll) { onDispose { readingScroll.cancel() } }
    val scrollSpeed = LocalGlobalAppearance.current.tvScrollSpeed.coerceIn(0.5f, 2f)
    SideEffect {
        tvNavigation.speed = scrollSpeed
        readingScroll.speed = scrollSpeed
        tvNavigation.onTopRefresh = tvOnTopRefresh
        tvNavigation.onTopTabs = tvOnTopTabs
        if (tvOnTopRefresh == null || tvOnTopTabs == null) tvNavigation.cancelTopGesture()
    }
    var readingFocused by remember { mutableStateOf(false) }
    LaunchedEffect(tv, tvReadingScroll) {
        if (tv && tvReadingScroll) runCatching { readingFocus.requestFocus() }
    }
    val readingModifier = if (tv && tvReadingScroll) Modifier
        .focusRequester(readingFocus)
        .onFocusChanged { readingFocused = it.isFocused; if (!readingFocused) readingScroll.cancel() }
        .onPreviewKeyEvent { event ->
            val down = event.key == Key.DirectionDown
            if (!readingFocused || (event.key != Key.DirectionUp && !down)) false
            else {
                val canScroll = if (down) state.canScrollForward else state.canScrollBackward
                if (readingScroll.isHeld || event.type == KeyEventType.KeyUp) {
                    readingScroll.handle(event.key, event.type)
                } else if (event.type == KeyEventType.KeyDown && down && readingTargets.focusVisibleMedia()) {
                    true
                } else if (!canScroll) {
                    if (down && event.type == KeyEventType.KeyDown && tvReadingNextFocus != null) {
                        runCatching { tvReadingNextFocus.requestFocus() }.getOrDefault(false)
                    } else false
                } else readingScroll.handle(event.key, event.type)
            }
        }
        .focusable() else Modifier
    val playback = remember(state) { TimelinePlaybackCoordinator(playbackScope) }
    SideEffect { playback.multipleColumns = columnCount > 1 }
    DisposableEffect(playback) { onDispose { playback.close() } }
    LaunchedEffect(state, playback) {
        snapshotFlow { state.isScrollInProgress }.distinctUntilChanged().collect { scrolling ->
            playback.setScrolling(source = state, scrolling = scrolling, vertical = true)
        }
    }
    val gridModifier =
        if (plainTimeline && isLightTheme()) {
            modifier.background(PlatformTheme.colorScheme.card)
        } else {
            modifier
        }
    val previewTextMeasurer = if (tv && !isGallery && !tvReadingScroll) rememberTextMeasurer(cacheSize = 32) else null
    CompositionLocalProvider(
        LocalTvPreviewTextMeasurer provides previewTextMeasurer,
        LocalIsScrollingInProgress provides state.isScrollInProgress,
        LocalTvReadingTargets provides readingTargets.takeIf { tv && tvReadingScroll },
        LocalTimelinePlayback provides playback,
        LocalMultipleColumns provides bigScreen,
        LocalTvGridNavigation provides if (tv && !isGallery && !tvReadingScroll) tvNavigation else null,
        LocalEffectiveTimelineDisplayMode provides effectiveMode,
        LocalBringIntoViewSpec provides if (tv && !isGallery && !tvReadingScroll) TvTimelineBringIntoViewSpec else LocalBringIntoViewSpec.current,
    ) {
        LazyVerticalStaggeredGrid(
            modifier =
                gridModifier.then(readingModifier).then(
                    if (tv && !tvReadingScroll) Modifier
                        .onFocusChanged { if (!it.hasFocus) tvNavigation.cancelTopGesture() }
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key != Key.DirectionUp) tvNavigation.cancelTopGesture()
                            false
                        }
                        .focusRestorer().focusGroup()
                    else Modifier,
                ).onGloballyPositioned {
                    val bounds = Rect(it.positionInWindow(), it.size.toSize())
                    // Scaffold/window padding reserves the area occupied by bars.
                    val viewport =
                        with(density) {
                            Rect(
                                bounds.left + contentPadding.calculateLeftPadding(layoutDirection).toPx(),
                                bounds.top + contentPadding.calculateTopPadding().toPx(),
                                bounds.right - contentPadding.calculateRightPadding(layoutDirection).toPx(),
                                bounds.bottom - contentPadding.calculateBottomPadding().toPx(),
                            )
                        }
                    playback.viewport = viewport.intersect(it.boundsInWindow())
                    readingTargets.viewport = viewport.intersect(it.boundsInWindow())
                },
            columns = if (plainTimeline) StaggeredGridCells.Fixed(1) else effectiveColumns,
            state = state,
            contentPadding = padding,
            reverseLayout = reverseLayout,
            verticalItemSpacing = actualVerticalSpacing,
            horizontalArrangement = horizontalArrangement,
            flingBehavior = flingBehavior,
            userScrollEnabled = userScrollEnabled,
            content = content,
        )
    }
}

internal val LocalIsScrollingInProgress =
    androidx.compose.runtime.compositionLocalOf { false }

internal val LocalMultipleColumns =
    androidx.compose.runtime.compositionLocalOf { false }

internal val LocalEffectiveTimelineDisplayMode =
    androidx.compose.runtime.compositionLocalOf<TimelineDisplayMode?> { null }
