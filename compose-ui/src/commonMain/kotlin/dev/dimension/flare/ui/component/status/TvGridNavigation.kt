@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package dev.dimension.flare.ui.component.status

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Pure lane geometry used by the TV feed, independent of social platform. */
public data class TvLaneItem(public val index: Int, public val lane: Int, public val top: Int, public val height: Int) {
    public val bottom: Int get() = top + height
}

public object TvLanePolicy {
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

    public fun cardReadStep(item: TvLaneItem, start: Int, end: Int, down: Boolean): Float {
        val height = (end - start).coerceAtLeast(1)
        val remaining = if (down) item.bottom - end else start - item.top
        // Don't waste the next press on a tiny final nudge.
        if (remaining <= max(24, height / 12)) return 0f
        return min(height * 0.38f, remaining.toFloat()) * if (down) 1f else -1f
    }

    public fun animationMillis(distance: Float, viewport: Int): Int =
        (180 + 120 * (abs(distance) / viewport.coerceAtLeast(1)).coerceIn(0f, 1f)).toInt()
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
) {
    private val requesters = mutableMapOf<Any, FocusRequester>()
    private var moving: Job? = null
    private var pending: Key? = null
    private var horizontalPair: Pair<Any, Any>? = null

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
        return if (runCatching { requesters[key]?.requestFocus() == true }.getOrDefault(false)) key else null
    }

    private suspend fun scroll(distance: Float) {
        if (abs(distance) < 1f) return
        val layout = state.layoutInfo
        val viewport = layout.viewportEndOffset - layout.viewportStartOffset
        state.animateScrollBy(distance, tween(TvLanePolicy.animationMillis(distance, viewport), easing = FastOutSlowInEasing))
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
        if (key == Key.DirectionLeft && current.lane == 0) return false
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
        val read = TvLanePolicy.cardReadStep(current, start, end, down)
        if (read != 0f && canScroll) {
            scroll(read)
            return itemKey
        }
        fun candidate(): TvLaneItem? = TvLanePolicy.vertical(items(), current.index, current.lane, down)
        var target = candidate()
        if (target == null && canScroll) {
            // Reveal the next tile but never send focus to another column.
            scroll((end - start).coerceAtLeast(1) * 0.38f * if (down) 1f else -1f)
            target = candidate()
        }
        if (target == null) return itemKey
        val targetKey = focus(target) ?: return itemKey
        // The target is now partially visible; only this controller animates.
        val now = state.layoutInfo
        val focused = itemFor(targetKey) ?: target
        scroll(TvLanePolicy.revealDistance(focused, now.viewportStartOffset, now.viewportEndOffset, down))
        return targetKey
    }
}
