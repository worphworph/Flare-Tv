@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package dev.dimension.flare.ui.component.status

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import dev.dimension.flare.common.TvWorkProbe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Pure lane geometry used by the TV feed, independent of social platform. */
public data class TvLaneItem(public val index: Int, public val lane: Int, public val top: Int, public val height: Int) {
    public val bottom: Int get() = top + height
}

public object TvLanePolicy {
    public const val longPressMillis: Long = 500L
    public fun useSingleColumn(tv: Boolean, plain: Boolean): Boolean = tv && plain

    public fun compactCardHeight(single: Boolean): Int = if (single) 174 else 220

    // Bound the reserved viewport, never the actual image/video which is fitted.
    public fun mediaColumnFraction(ratio: Float, fontSizeDelta: Float = 0f): Float {
        val base = when {
            !ratio.isFinite() || ratio <= 0f -> 0.40f
            ratio < 0.85f -> 0.30f
            ratio <= 1.2f -> 0.40f
            else -> 0.55f
        }
        val delta = if (fontSizeDelta.isFinite()) fontSizeDelta.coerceIn(-4f, 4f) else 0f
        return (base - delta * 0.025f).coerceIn(0.24f, 0.62f)
    }

    // Feed previews are bounded regardless of author formatting. Keep one
    // paragraph boundary, not a stack of empty lines. Full post stays readable.
    public fun normalizePreviewText(value: String): String =
        value.replace(Regex("\\r\\n?"), "\n").replace(Regex("\\n[\\t ]*\\n(?:[\\t ]*\\n)*"), "\n").trim()

    public fun previewAspectRatio(ratio: Float): Float =
        if (ratio.isFinite() && ratio > 0f) ratio.coerceIn(0.75f, 2.4f) else 16f / 9f

    public fun showCompactMedia(showMedia: Boolean, warningHidden: Boolean, sensitive: Boolean, showSensitive: Boolean): Boolean =
        showMedia && !warningHidden && (!sensitive || showSensitive)

    public fun vertical(items: List<TvLaneItem>, index: Int, lane: Int, down: Boolean): TvLaneItem? =
        if (down) items.filter { it.lane == lane && it.index > index }.minByOrNull { it.index }
        else items.filter { it.lane == lane && it.index < index }.maxByOrNull { it.index }

    // Horizontal travel uses the visible overlap, not distance between card centres.
    // A tall card can share a row with several short cards: prefer the visible
    // leading edge, then the largest overlap. Do not jump into a different row.
    public fun horizontal(
        items: List<TvLaneItem>, current: TvLaneItem, right: Boolean,
        viewportStart: Int = current.top, viewportEnd: Int = current.bottom,
        returnIndex: Int? = null,
    ): TvLaneItem? {
        val lane = current.lane + if (right) 1 else -1
        val top = max(current.top, viewportStart)
        val bottom = min(current.bottom, viewportEnd)
        if (bottom <= top) return null
        val candidates = items.filter { it.lane == lane && it.bottom > viewportStart && it.top < viewportEnd }
        candidates.firstOrNull { it.index == returnIndex }?.let { return it }
        val anchor = top + min(64, (bottom - top) / 3)
        return candidates.filter { min(bottom, it.bottom) > max(top, it.top) }
            .minWithOrNull(compareBy<TvLaneItem>(
                { if (anchor >= it.top && anchor < it.bottom) 0 else 1 },
                { - (min(bottom, it.bottom) - max(top, it.top)) },
                { abs(max(it.top, viewportStart) - top) },
                { it.index },
            ))
    }

    public fun revealDistance(item: TvLaneItem, start: Int, end: Int, down: Boolean): Float {
        val viewport = (end - start).coerceAtLeast(1)
        val offset = if (item.height >= viewport) {
            if (down) item.top - start else item.bottom - end
        } else when {
            item.top < start -> item.top - start
            item.bottom > end -> item.bottom - end
            else -> 0
        }
        return offset.toFloat()
    }

    /** A short press centers the full card, not merely its visible fragment.
     * A card taller than the viewport cannot be centered without hiding its
     * leading edge; keep directional reading for those exceptional cards. */
    public fun centerDistance(item: TvLaneItem, start: Int, end: Int, down: Boolean): Float =
        if (item.height >= (end - start).coerceAtLeast(1)) {
            revealDistance(item, start, end, down)
        } else {
            item.top + item.height / 2f - (start + (end - start) / 2f)
        }

    public fun cardReadStep(item: TvLaneItem, start: Int, end: Int, down: Boolean): Float {
        val height = (end - start).coerceAtLeast(1)
        val remaining = if (down) item.bottom - end else start - item.top
        // Don't waste the next press on a tiny final nudge.
        if (remaining <= max(24, height / 12)) return 0f
        return min(height * 0.38f, remaining.toFloat()) * if (down) 1f else -1f
    }

    public fun atPivot(
        items: List<TvLaneItem>, lane: Int, pivot: Int, previousIndex: Int, down: Boolean,
    ): TvLaneItem? {
        val candidates = items.filter { it.lane == lane && (if (down) it.index >= previousIndex else it.index <= previousIndex) }
        return candidates.firstOrNull { pivot in it.top until it.bottom }
            ?: candidates.minByOrNull { min(abs(it.top - pivot), abs(it.bottom - pivot)) }
    }

    public fun releaseTarget(
        items: List<TvLaneItem>, lane: Int, start: Int, end: Int, preferred: Int?,
        atStart: Boolean = false, atEnd: Boolean = false,
    ): TvLaneItem? {
        val middle = start + (end - start) / 2
        val visible = items.filter { it.lane == lane && it.bottom > start && it.top < end }
        if (atStart) return visible.minByOrNull { it.index }
        if (atEnd) return visible.maxByOrNull { it.index }
        val current = visible.firstOrNull { it.index == preferred }
        if (current != null && middle >= current.top && middle < current.bottom) return current
        return visible.firstOrNull { middle >= it.top && middle < it.bottom }
            ?: visible.minByOrNull { min(abs(it.top - middle), abs(it.bottom - middle)) }
    }

    public fun pixelsPerFrame(viewport: Int, elapsedNanos: Long): Float =
        viewport.coerceAtLeast(1) * 0.85f * (elapsedNanos.coerceIn(0L, 70_000_000L) / 1_000_000_000f)

    public fun animationMillis(distance: Float, viewport: Int): Int =
        (180 + 120 * (abs(distance) / viewport.coerceAtLeast(1)).coerceIn(0f, 1f)).toInt()
}

/** One complete key cycle is a press. Remote auto-repeat is never a second press. */
public class TvTopUpGesture {
    public enum class Result { None, WaitForDoubleTap, Refresh, ScrollUp, FocusSelectedTab }

    private enum class Phase { Idle, Pressed, Waiting, SecondPressed }

    private var phase = Phase.Idle
    private var pressedAtTop = true

    public val startedAtTop: Boolean get() = pressedAtTop
    public val isSecondPress: Boolean get() = phase == Phase.SecondPressed
    public val isPressed: Boolean get() = phase == Phase.Pressed || phase == Phase.SecondPressed
    public val isWaiting: Boolean get() = phase == Phase.Waiting

    public fun press(atTop: Boolean = true) {
        phase = when (phase) {
            Phase.Idle -> {
                pressedAtTop = atTop
                Phase.Pressed
            }
            Phase.Waiting -> Phase.SecondPressed
            else -> phase
        }
    }

    public fun release(heldMillis: Long): Result =
        when (phase) {
            Phase.Pressed -> if (heldMillis >= LONG_PRESS_MILLIS) {
                phase = Phase.Idle
                if (pressedAtTop) Result.Refresh else Result.ScrollUp
            } else {
                phase = Phase.Waiting
                Result.WaitForDoubleTap
            }
            Phase.SecondPressed -> {
                phase = Phase.Idle
                Result.FocusSelectedTab
            }
            else -> Result.None
        }

    public fun finishWaiting(): Result =
        if (isWaiting) {
            phase = Phase.Idle
            if (pressedAtTop) Result.Refresh else Result.ScrollUp
        } else Result.None

    public fun cancel() {
        phase = Phase.Idle
    }

    public companion object {
        public const val DOUBLE_TAP_MILLIS: Long = 330L
        public const val DEEPER_DOUBLE_TAP_MILLIS: Long = 240L
        public const val LONG_PRESS_MILLIS: Long = 500L
    }
}

/** The manual lane controller handles revealing a partially visible card. Avoid
 * competing native auto-scroll when focus moves between unequal-height posts. */
internal val TvTimelineBringIntoViewSpec = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        when {
            offset < containerSize && offset + size > 0 -> 0f
            offset >= containerSize -> offset - containerSize + min(size, containerSize)
            else -> offset
        }
}

internal val LocalTvGridNavigation = staticCompositionLocalOf<TvGridNavigation?> { null }
internal val LocalTvPostFocus = staticCompositionLocalOf<FocusRequester?> { null }
internal val LocalTvPostFocused = staticCompositionLocalOf<MutableState<Boolean>?> { null }

internal class TvGridNavigation(
    private val state: LazyStaggeredGridState,
    private val scope: CoroutineScope,
    private val railFocus: FocusRequester? = null,
) {
    var speed: Float = 1f

    var onTopRefresh: (() -> Unit)? = null
    var onTopTabs: (() -> Unit)? = null
    private val topGesture = TvTopUpGesture()
    private var topGestureItem: Any? = null
    private var topPressStarted: kotlin.time.TimeMark? = null
    private var topTapJob: Job? = null

    fun cancelTopGesture() {
        topTapJob?.cancel()
        topTapJob = null
        topPressStarted = null
        topGestureItem = null
        topGesture.cancel()
    }

    private fun atTop(itemKey: Any): Boolean {
        val current = itemFor(itemKey) ?: return false
        return !state.canScrollBackward && TvLanePolicy.vertical(items(), current.index, current.lane, false) == null
    }

    private fun handleTopGesture(itemKey: Any, key: Key, type: KeyEventType): Boolean {
        if (onTopRefresh == null || onTopTabs == null) return false
        if (key != Key.DirectionUp) {
            if (type == KeyEventType.KeyDown) cancelTopGesture()
            return false
        }
        if (type == KeyEventType.KeyDown) {
            // Auto-repeat is still the first physical press. A deeper hold must
            // keep feeding the existing continuous-scroll controller.
            if (topGesture.isPressed) return topGesture.startedAtTop || topGesture.isSecondPress
            if (heldKey == key) return false
            if (topGesture.isWaiting && topGestureItem != itemKey) cancelTopGesture()
            val secondPress = topGesture.isWaiting
            topTapJob?.cancel()
            topTapJob = null
            topGestureItem = itemKey
            topGesture.press(atTop(itemKey))
            topPressStarted = kotlin.time.TimeSource.Monotonic.markNow()
            if (secondPress || topGesture.startedAtTop) {
                cancelHold()
                return true
            }
            // Deeper first key-down starts ordinary hold detection immediately.
            // Only a short release is deferred to distinguish a double tap.
            return false
        }
        if (type == KeyEventType.KeyUp && topGesture.isPressed) {
            val duration = topPressStarted?.elapsedNow()?.inWholeMilliseconds ?: 0L
            val startedAtTop = topGesture.startedAtTop
            if (!startedAtTop && !topGesture.isSecondPress && (holding || duration >= 250L)) {
                cancelTopGesture()
                // Existing long-scroll release must settle focus normally.
                return false
            }
            val origin = topGestureItem ?: itemKey
            cancelHold()
            val result = topGesture.release(duration)
            topPressStarted = null
            when (result) {
                TvTopUpGesture.Result.WaitForDoubleTap -> {
                    topTapJob = scope.launch {
                        delay(if (startedAtTop) TvTopUpGesture.DOUBLE_TAP_MILLIS else TvTopUpGesture.DEEPER_DOUBLE_TAP_MILLIS)
                        topTapJob = null
                        topGestureItem = null
                        when (topGesture.finishWaiting()) {
                            TvTopUpGesture.Result.Refresh -> onTopRefresh?.invoke()
                            TvTopUpGesture.Result.ScrollUp -> move(origin, Key.DirectionUp)
                            else -> Unit
                        }
                    }
                }
                TvTopUpGesture.Result.Refresh -> {
                    topGestureItem = null
                    onTopRefresh?.invoke()
                }
                TvTopUpGesture.Result.ScrollUp -> {
                    topGestureItem = null
                    move(origin, Key.DirectionUp)
                }
                TvTopUpGesture.Result.FocusSelectedTab -> {
                    topGestureItem = null
                    pending = null
                    moving?.cancel()
                    moving = null
                    horizontalPair = null
                    onTopTabs?.invoke()
                }
                TvTopUpGesture.Result.None -> Unit
            }
            return true
        }
        return false
    }
    private val requesters = mutableMapOf<Any, FocusRequester>()
    private var moving: Job? = null
    private var pending: Key? = null
    private var horizontalPair: Pair<Any, Any>? = null
    private var heldKey: Key? = null
    private var heldItem: Any? = null
    private var heldLane: Int? = null
    private var holding = false
    private var holdJob: Job? = null
    private var lastRepeat: kotlin.time.TimeMark? = null

    fun cancelHold() {
        heldKey = null
        heldItem = null
        heldLane = null
        holding = false
        holdJob?.cancel()
        holdJob = null
        lastRepeat = null
    }

    fun handleKey(itemKey: Any, key: Key, type: KeyEventType): Boolean {
        if (handleTopGesture(itemKey, key, type)) return true
        if (key != Key.DirectionDown && key != Key.DirectionUp) {
            if (type == KeyEventType.KeyDown && (key == Key.DirectionLeft || key == Key.DirectionRight)) {
                cancelHold()
                return move(itemKey, key)
            }
            return false
        }
        if (type == KeyEventType.KeyDown) {
            if (heldKey == key) {
                lastRepeat = kotlin.time.TimeSource.Monotonic.markNow()
                return true
            }
            val current = itemFor(itemKey) ?: return false
            if (key == Key.DirectionUp && !state.canScrollBackward &&
                TvLanePolicy.vertical(items(), current.index, current.lane, false) == null) return false
            cancelHold()
            heldKey = key
            heldItem = itemKey
            heldLane = current.lane
            lastRepeat = kotlin.time.TimeSource.Monotonic.markNow()
            holdJob = scope.launch {
                delay(250L)
                if (heldKey != key) return@launch
                holding = true
                pending = null
                moving?.cancelAndJoin()
                horizontalPair = null
                continuous(itemKey, key == Key.DirectionDown)
            }
            return true
        }
        if (type == KeyEventType.KeyUp && heldKey == key) {
            val tap = !holding
            val start = heldItem ?: itemKey
            val lane = heldLane
            val previousHold = holdJob
            cancelHold()
            if (tap) move(start, key)
            else if (lane != null) {
                moving = scope.launch {
                    previousHold?.join()
                    withFrameNanos { }
                    if (heldKey != null) return@launch
                    val layout = state.layoutInfo
                    val atStart = key == Key.DirectionUp && !state.canScrollBackward
                    val atEnd = key == Key.DirectionDown && !state.canScrollForward
                    val target = TvLanePolicy.releaseTarget(
                        items(), lane, layout.viewportStartOffset, layout.viewportEndOffset,
                        itemFor(itemKey)?.index, atStart = atStart, atEnd = atEnd,
                    )
                    if (target != null) {
                        focus(target)
                        val viewport = layout.viewportEndOffset - layout.viewportStartOffset
                        if (!atStart && !atEnd && target.height < viewport) {
                            scroll(TvLanePolicy.revealDistance(target, layout.viewportStartOffset, layout.viewportEndOffset, key == Key.DirectionDown))
                        }
                    }
                    val next = pending
                    pending = null
                    if (next != null && target != null) keyFor(target.index)?.let { perform(it, next) }
                }
            }
            return true
        }
        return false
    }

    private suspend fun continuous(initialKey: Any, down: Boolean) {
        val initial = itemFor(initialKey) ?: return
        val layout = state.layoutInfo
        val start = layout.viewportStartOffset
        val end = layout.viewportEndOffset
        val viewport = (end - start).coerceAtLeast(1)
        val top = max(initial.top, start)
        val bottom = min(initial.bottom, end)
        val pivot = (top + (bottom - top).coerceAtLeast(0) / 3).coerceIn(start, end)
        var currentIndex = initial.index
        var previousFrame = 0L
        var blocked = 0
        state.scroll(MutatePriority.UserInput) {
            while (heldKey != null && (lastRepeat?.elapsedNow()?.inWholeMilliseconds ?: Long.MAX_VALUE) < 1000) {
                val now = withFrameNanos { it }
                if (previousFrame == 0L) { previousFrame = now; continue }
                val step = TvLanePolicy.pixelsPerFrame(viewport, now - previousFrame) * speed * if (down) 1f else -1f
                previousFrame = now
                val consumed = TvWorkProbe.measure("scroll.hold.step") { scrollBy(step) }
                if (abs(consumed) < 0.1f) {
                    if (++blocked >= 3) {
                        val boundary = if (down) !state.canScrollForward else !state.canScrollBackward
                        if (boundary) {
                            val edgeLayout = state.layoutInfo
                            TvLanePolicy.releaseTarget(
                                items(), initial.lane, edgeLayout.viewportStartOffset, edgeLayout.viewportEndOffset,
                                currentIndex, atStart = !down, atEnd = down,
                            )?.let { focus(it) }
                        }
                        break
                    }
                } else blocked = 0
                val candidate = TvLanePolicy.atPivot(items(), initial.lane, pivot, currentIndex, down)
                if (candidate != null && candidate.index != currentIndex && focus(candidate) != null) {
                    currentIndex = candidate.index
                }
            }
        }
    }

    // Native focus restoration, including Back from a detail view, must reveal
    // the returning tile. During controlled movement the lane controller owns scrolling.
    fun onFocused(key: Any) {
        if (topGestureItem != null && topGestureItem != key) cancelTopGesture()
        if (moving?.isActive == true || holding) return
        val item = itemFor(key) ?: return
        val layout = state.layoutInfo
        val distance = TvLanePolicy.revealDistance(item, layout.viewportStartOffset, layout.viewportEndOffset, true)
        if (abs(distance) < 1f) return
        moving = scope.launch { scroll(distance) }
    }

    fun register(key: Any, requester: FocusRequester) { requesters[key] = requester }
    fun unregister(key: Any, requester: FocusRequester) {
        if (requesters[key] === requester) requesters.remove(key)
    }

    private fun items(): List<TvLaneItem> =
        state.layoutInfo.visibleItemsInfo.filter { requesters.containsKey(it.key) }
            .map { TvLaneItem(it.index, it.lane, it.offset.y, it.size.height) }

    private fun keyFor(index: Int): Any? = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }?.key
    private fun itemFor(key: Any): TvLaneItem? {
        val index = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }?.index ?: return null
        return items().firstOrNull { it.index == index }
    }

    private fun focus(item: TvLaneItem): Any? {
        val key = keyFor(item.index) ?: return null
        return TvWorkProbe.measure("focus.request") {
            if (runCatching { requesters[key]?.requestFocus() == true }.getOrDefault(false)) key else null
        }
    }

    private suspend fun scroll(distance: Float) {
        if (abs(distance) < 1f) return
        val layout = state.layoutInfo
        val viewport = layout.viewportEndOffset - layout.viewportStartOffset
        TvWorkProbe.measure("scroll.tap.wall") {
            state.animateScrollBy(distance, tween((TvLanePolicy.animationMillis(distance, viewport) / speed).toInt().coerceAtLeast(45), easing = FastOutSlowInEasing))
        }
    }

    fun move(itemKey: Any, key: Key): Boolean {
        val current = itemFor(itemKey) ?: return false
        val vertical = key == Key.DirectionUp || key == Key.DirectionDown
        val horizontal = key == Key.DirectionLeft || key == Key.DirectionRight
        if (!vertical && !horizontal) return false
        if (moving?.isActive == true) {
            pending = key // coalesce key repeats rather than lose every second press
            return true
        }
        if (key == Key.DirectionLeft && current.lane == 0) {
            horizontalPair = null
            return runCatching { railFocus?.requestFocus() == true }.getOrDefault(false)
        }
        if (key == Key.DirectionUp && !state.canScrollBackward &&
            TvLanePolicy.vertical(items(), current.index, current.lane, false) == null) return false
        moving = scope.launch {
            var activeKey = itemKey
            var nextKey: Key? = key
            while (nextKey != null) {
                pending = null
                activeKey = perform(activeKey, nextKey) ?: activeKey
                nextKey = pending
            }
        }
        return true
    }

    private suspend fun perform(itemKey: Any, key: Key): Any? {
        val current = itemFor(itemKey) ?: return null
        val layout = state.layoutInfo
        val start = layout.viewportStartOffset
        val end = layout.viewportEndOffset
        if (key == Key.DirectionLeft || key == Key.DirectionRight) {
            val right = key == Key.DirectionRight
            val returnKey = horizontalPair?.takeIf { it.second == itemKey }?.first
            val returnIndex = returnKey?.let { itemFor(it)?.index }
            val target = TvLanePolicy.horizontal(items(), current, right, start, end, returnIndex) ?: return null
            val targetKey = focus(target) ?: return null
            horizontalPair = itemKey to targetKey
            return targetKey
        }
        horizontalPair = null
        val down = key == Key.DirectionDown
        val canScroll = if (down) state.canScrollForward else state.canScrollBackward
        val read = if (current.height >= end - start) TvLanePolicy.cardReadStep(current, start, end, down) else 0f
        if (read != 0f && canScroll) {
            scroll(read)
            return itemKey
        }
        fun candidate(): TvLaneItem? = TvLanePolicy.vertical(items(), current.index, current.lane, down)
        var target = candidate()
        if (target == null && canScroll) {
            // Reveal the next tile but never send focus to another column.
            scroll((end - start).coerceAtLeast(1) * 0.38f * if (down) 1f else -1f)
            // A prepended post can become visible before its FocusRequester is registered.
            // Let the lazy grid finish composing it before deciding there is no next post.
            withFrameNanos { }
            target = candidate()
        }
        if (target == null) return itemKey
        val targetKey = focus(target) ?: return itemKey
        // Only the manual controller animates: use full layout geometry once.
        // Native focus auto-scroll is suppressed for cards already in the viewport.
        val now = state.layoutInfo
        val focused = itemFor(targetKey) ?: target
        scroll(TvLanePolicy.centerDistance(focused, now.viewportStartOffset, now.viewportEndOffset, down))
        return targetKey
    }
}
