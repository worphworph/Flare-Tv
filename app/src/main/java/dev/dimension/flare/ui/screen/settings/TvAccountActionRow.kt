package dev.dimension.flare.ui.screen.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.dimension.flare.R
import dev.dimension.flare.ui.component.tvMenuFocus

/** Like the TV tab manager: separate focus targets, never nested inside the selectable account. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun TvAccountActionRow(
    accountKey: String,
    onMove: (Int) -> Unit,
    overflow: @Composable (Modifier) -> Unit,
    account: @Composable (Modifier) -> Unit,
) {
    val moveFocus = remember(accountKey) { FocusRequester() }
    val menuFocus = remember(accountKey) { FocusRequester() }
    var moving by remember(accountKey) { mutableStateOf(false) }
    var moves by remember(accountKey) { mutableIntStateOf(0) }
    BackHandler(enabled = moving) { moving = false }
    LaunchedEffect(moves) {
        if (moves != 0 && moving) {
            withFrameNanos { }
            runCatching { moveFocus.requestFocus() }
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        account(Modifier.weight(1f).testTag("tv-account-select").focusProperties { right = moveFocus })
        OutlinedButton(
            onClick = { moving = !moving },
            modifier = Modifier.testTag("tv-account-move").focusRequester(moveFocus)
                .focusProperties {
                    if (moving) {
                        left = FocusRequester.Cancel
                        right = FocusRequester.Cancel
                    } else right = menuFocus
                }.onPreviewKeyEvent { event ->
                    if (!moving || (event.key != Key.DirectionUp && event.key != Key.DirectionDown)) false
                    else {
                        if (event.type == KeyEventType.KeyDown) {
                            onMove(if (event.key == Key.DirectionUp) -1 else 1)
                            moves++
                        }
                        true
                    }
                }.tvMenuFocus(true),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = if (moving) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
            ),
        ) { Text(stringResource(if (moving) R.string.tv13_finish_move else R.string.tv13_move)) }
        overflow(Modifier.testTag("tv-account-overflow").focusRequester(menuFocus).focusProperties { left = moveFocus })
    }
}
