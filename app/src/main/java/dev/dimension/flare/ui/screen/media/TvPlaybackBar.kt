package dev.dimension.flare.ui.screen.media

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Pause
import compose.icons.fontawesomeicons.solid.Play
import dev.dimension.flare.R
import dev.dimension.flare.ui.component.FAIcon
import dev.dimension.flare.ui.component.tvMenuFocus

/** One TV focus target: center toggles, left/right seek, up opens the top controls. */
@Composable
internal fun TvPlaybackBar(
    modifier: Modifier = Modifier,
    progress: Float,
    time: String,
    paused: Boolean,
    onToggle: () -> Unit,
    onSeek: (Long) -> Unit,
    onUp: () -> Unit,
) {
    val playLabel = stringResource(if (paused) R.string.media_play else R.string.media_pause)
    Row(
        modifier = modifier.testTag("tv-playback-bar")
            .tvMenuFocus(true)
            .semantics(mergeDescendants = true) {
                contentDescription = playLabel
                onClick { onToggle(); true }
            }
            .onPreviewKeyEvent { event ->
                when (event.key) {
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        if (event.type == KeyEventType.KeyUp) onToggle()
                        true
                    }
                    Key.DirectionLeft, Key.DirectionRight -> {
                        if (event.type == KeyEventType.KeyDown) onSeek(if (event.key == Key.DirectionLeft) -10_000L else 10_000L)
                        true
                    }
                    Key.DirectionUp -> {
                        if (event.type == KeyEventType.KeyDown) onUp()
                        true
                    }
                    else -> false
                }
            }
            .focusable()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FAIcon(if (paused) FontAwesomeIcons.Solid.Play else FontAwesomeIcons.Solid.Pause, contentDescription = null, modifier = Modifier.size(20.dp))
        LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, modifier = Modifier.weight(1f))
        Text(time, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), maxLines = 1)
    }
}
