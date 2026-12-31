package dev.dimension.flare.ui.component.status

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Rect

internal val LocalTvReadingTargets = staticCompositionLocalOf<TvReadingTargets?> { null }

/** Focus visible media without skipping over the unread part of a long post. */
internal class TvReadingTargets(val readingFocus: FocusRequester) {
    var viewport: Rect = Rect.Zero
    private val media = mutableMapOf<FocusRequester, Rect>()

    fun positioned(requester: FocusRequester, bounds: Rect) { media[requester] = bounds }
    fun remove(requester: FocusRequester) { media.remove(requester) }
    fun focusVisibleMedia(): Boolean {
        val target = media.entries.filter {
            val intersection = it.value.intersect(viewport)
            intersection.height >= minOf(it.value.height, viewport.height) * 0.85f &&
                intersection.width > 0f && intersection.height > 0f
        }.minByOrNull { it.value.top } ?: return false
        return runCatching { target.key.requestFocus() }.getOrDefault(false)
    }
}
