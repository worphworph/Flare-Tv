package dev.dimension.flare.ui.screen.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.testTag
import dev.dimension.flare.ui.component.TvSearchEntry
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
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
class TvColorSamplerTest {
    @get:Rule val compose = createComposeRule(config = ComposeUiTestConfig(inputMode = InputMode.Keyboard))

    @Test fun dpadSelectsAColorWithoutTouch() {
        var selected = Color.Red
        compose.setContent { MaterialTheme { TvColorSampler(Color.Red) { selected = it } } }
        val first = compose.onNodeWithTag("tv-color-swatch-0")
        first.performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        first.assertIsFocused().performKeyInput { pressKey(Key.DirectionRight) }
        val second = compose.onNodeWithTag("tv-color-swatch-1")
        second.assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.runOnIdle { assertEquals(Color.hsv(60f, 0.78f, 0.92f), selected) }
    }

    @Test fun emptySearchEntryDoesNotOpenOnDirectionDown() {
        var opened = 0
        compose.setContent {
            MaterialTheme {
                Column {
                    TvSearchEntry("", true, remember { FocusRequester() }, { opened++ })
                    Button(onClick = {}, modifier = Modifier.testTag("next-card")) { Text("Next card") }
                }
            }
        }
        val search = compose.onNodeWithTag("tv-search-entry")
        search.performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        search.performKeyInput { pressKey(Key.DirectionDown) }
        compose.onNodeWithTag("next-card").assertIsFocused()
        compose.runOnIdle { assertEquals(0, opened) }
        search.performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        search.performKeyInput { pressKey(Key.DirectionCenter) }
        compose.runOnIdle { assertEquals(1, opened) }
    }

    @Test fun clearSearchIsReachableAsSeparateDpadTarget() {
        var cleared = 0
        var opened = 0
        compose.setContent {
            MaterialTheme {
                TvSearchEntry("example", true, remember { FocusRequester() }, { opened++ }, trailing = {
                    Button(onClick = { cleared++ }, modifier = Modifier.testTag("clear-search")) { Text("Clear") }
                })
            }
        }
        val search = compose.onNodeWithTag("tv-search-entry")
        search.performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        search.performKeyInput { pressKey(Key.DirectionRight) }
        compose.onNodeWithTag("clear-search").assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.runOnIdle { assertEquals(1, cleared); assertEquals(0, opened) }
    }
}
