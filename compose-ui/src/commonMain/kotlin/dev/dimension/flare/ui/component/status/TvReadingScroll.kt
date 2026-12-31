package dev.dimension.flare.ui.component.status

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** One velocity-controlled animation for a held direction; key repeats do not restart tweens. */
internal class TvReadingScroll(private val state: LazyStaggeredGridState, private val scope: CoroutineScope) {
    var speed: Float = 1f
    private var held: Key? = null
    private var holding = false
    private var holdJob: Job? = null
    private var tapJob: Job? = null
    private var lastRepeat: TimeMark? = null
    private var pendingTap = 0
    val isHeld get() = held != null

    fun cancel() {
        held = null; holding = false; lastRepeat = null
        holdJob?.cancel(); holdJob = null
        tapJob?.cancel(); tapJob = null; pendingTap = 0
    }

    fun handle(key: Key, type: KeyEventType): Boolean {
        if (key != Key.DirectionUp && key != Key.DirectionDown) return false
        val direction = if (key == Key.DirectionDown) 1 else -1
        if (type == KeyEventType.KeyDown) {
            if (held == key) { lastRepeat = TimeSource.Monotonic.markNow(); return true }
            if (held != null) cancel()
            if (direction > 0 && !state.canScrollForward || direction < 0 && !state.canScrollBackward) return false
            held = key
            holding = false
            lastRepeat = TimeSource.Monotonic.markNow()
            holdJob = scope.launch {
                delay(250)
                if (held != key) return@launch
                holding = true
                pendingTap = 0
                tapJob?.cancelAndJoin()
                state.scroll(MutatePriority.UserInput) {
                    var previous = 0L
                    while (held == key && (lastRepeat?.elapsedNow()?.inWholeMilliseconds ?: Long.MAX_VALUE) < 1000L) {
                        val now = withFrameNanos { it }
                        if (previous != 0L) {
                            val viewport = state.layoutInfo.viewportSize.height
                            val consumed = scrollBy(TvLanePolicy.pixelsPerFrame(viewport, now - previous) * speed * direction)
                            if (abs(consumed) < 0.1f) break
                        }
                        previous = now
                    }
                }
            }
            return true
        }
        if (type == KeyEventType.KeyUp && held == key) {
            val tap = !holding
            held = null; holding = false
            holdJob?.cancel(); holdJob = null
            if (tap) {
                pendingTap = direction
                if (tapJob?.isActive != true) tapJob = scope.launch {
                    while (pendingTap != 0) {
                        val next = pendingTap
                        pendingTap = 0
                        val height = state.layoutInfo.viewportSize.height.coerceAtLeast(1)
                        state.animateScrollBy(height * 0.28f * next, tween((220 / speed).toInt().coerceAtLeast(45), easing = LinearEasing))
                    }
                }
            }
            return true
        }
        return false
    }
}
