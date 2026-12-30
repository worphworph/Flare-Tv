package dev.dimension.flare.ui.component.status

import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Pure lane geometry used by the TV feed, independent of social platform. */
public data class TvLaneItem(public val index: Int, public val lane: Int, public val top: Int, public val height: Int)

public object TvLanePolicy {
    public fun vertical(items: List<TvLaneItem>, index: Int, lane: Int, down: Boolean): TvLaneItem? =
        if (down) items.filter { it.lane == lane && it.index > index }.minByOrNull { it.index }
        else items.filter { it.lane == lane && it.index < index }.maxByOrNull { it.index }

    public fun horizontal(items: List<TvLaneItem>, current: TvLaneItem, right: Boolean): TvLaneItem? {
        val lane = current.lane + if (right) 1 else -1
        val center = current.top + current.height / 2
        return items.filter { it.lane == lane }
            .minByOrNull { abs(it.top + it.height / 2 - center) }
    }
}

internal val LocalTvGridNavigation = staticCompositionLocalOf<TvGridNavigation?> { null }
internal val LocalTvPostFocus = staticCompositionLocalOf<FocusRequester?> { null }

internal class TvGridNavigation(
    private val state: LazyStaggeredGridState,
    private val scope: CoroutineScope,
) {
    private val requesters = mutableMapOf<Any, FocusRequester>()
    private var moving: Job? = null

    fun register(key: Any, requester: FocusRequester) { requesters[key] = requester }
    fun unregister(key: Any, requester: FocusRequester) {
        if (requesters[key] === requester) requesters.remove(key)
    }

    private fun items(): List<TvLaneItem> =
        state.layoutInfo.visibleItemsInfo.filter { requesters.containsKey(it.key) }
            .map { TvLaneItem(it.index, it.lane, it.offset.y, it.size.height) }

    private fun focus(item: TvLaneItem): Boolean =
        runCatching {
            val key = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == item.index }?.key
            key != null && requesters[key]?.requestFocus(FocusDirection.Enter) == true
        }.getOrDefault(false)

    fun move(itemKey: Any, key: Key): Boolean {
        val index = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == itemKey }?.index ?: return false
        val current = items().firstOrNull { it.index == index } ?: return false
        val vertical = key == Key.DirectionUp || key == Key.DirectionDown
        val horizontal = key == Key.DirectionLeft || key == Key.DirectionRight
        if (!vertical && !horizontal) return false
        if (horizontal) {
            if (key == Key.DirectionLeft && current.lane == 0) return false
            TvLanePolicy.horizontal(items(), current, key == Key.DirectionRight)?.let(::focus)
            return true
        }
        val down = key == Key.DirectionDown
        if (!down && !state.canScrollBackward &&
            TvLanePolicy.vertical(items(), index, current.lane, false) == null) return false
        if (moving?.isActive == true) return true
        moving = scope.launch {
            val layout = state.layoutInfo
            val viewport = (layout.viewportEndOffset - layout.viewportStartOffset).coerceAtLeast(1)
            val step = viewport * 0.55f
            val remaining = if (down) current.top + current.height - layout.viewportEndOffset
                else layout.viewportStartOffset - current.top
            // Read a tall card smoothly before moving to the next post in that lane.
            if (remaining > 8 && (if (down) state.canScrollForward else state.canScrollBackward)) {
                state.animateScrollBy(step.coerceAtMost(remaining.toFloat()) * (if (down) 1f else -1f), tween(180))
                return@launch
            }
            val target = TvLanePolicy.vertical(items(), index, current.lane, down)
            if (target != null && focus(target)) return@launch
            // Reveal off-screen candidates incrementally, never by leaping diagonally.
            repeat(4) {
                if (if (down) !state.canScrollForward else !state.canScrollBackward) return@launch
                state.animateScrollBy(step * (if (down) 1f else -1f), tween(180))
                val next = TvLanePolicy.vertical(items(), index, current.lane, down)
                if (next != null && focus(next)) return@launch
            }
        }
        return true
    }
}
