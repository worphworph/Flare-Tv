package dev.dimension.flare.ui.screen.media

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class TvPlaybackBarTest {
    @get:Rule val compose = createComposeRule(config = ComposeUiTestConfig(inputMode = InputMode.Keyboard))

    @Test fun barTogglesSeeksAndReturnsToToolbar() {
        var toggles = 0
        val seeks = mutableListOf<Long>()
        compose.setContent {
            val toolbar = remember { FocusRequester() }
            MaterialTheme {
                Column {
                    OutlinedButton({}, modifier = Modifier.focusRequester(toolbar).testTag("toolbar")) { Text("Speed") }
                    TvPlaybackBar(progress = .25f, time = "00:30 / 02:00", paused = false,
                        onToggle = { toggles++ }, onSeek = { seeks.add(it) }, onUp = { toolbar.requestFocus() })
                }
            }
        }
        val bar = compose.onNodeWithTag("tv-playback-bar")
        bar.performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        bar.assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        bar.assertIsFocused().performKeyInput { pressKey(Key.DirectionRight) }
        bar.assertIsFocused().performKeyInput { pressKey(Key.DirectionLeft) }
        compose.runOnIdle { assertEquals(1, toggles); assertEquals(listOf(10_000L, -10_000L), seeks) }
        bar.assertIsFocused().performKeyInput { pressKey(Key.DirectionUp) }
        compose.onNodeWithTag("toolbar").assertIsFocused()
    }
}
