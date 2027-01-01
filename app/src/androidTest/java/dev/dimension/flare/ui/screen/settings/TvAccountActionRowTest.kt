package dev.dimension.flare.ui.screen.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
class TvAccountActionRowTest {
    @get:Rule val compose = createComposeRule(config = ComposeUiTestConfig(inputMode = InputMode.Keyboard))

    @Test fun reachMoveAndOverflowWithoutChangingActiveAccount() {
        var selected = 0
        var displacement = 0
        var opened = 0
        compose.setContent {
            MaterialTheme {
                TvAccountActionRow(
                    accountKey = "fixture",
                    onMove = { displacement += it },
                    overflow = { modifier ->
                        OutlinedButton(onClick = { opened++ }, modifier = modifier) { Text("Menu") }
                    },
                ) { modifier ->
                    OutlinedButton(onClick = { selected++ }, modifier = modifier) { Text("Account") }
                }
            }
        }
        val select = compose.onNodeWithTag("tv-account-select")
        select.performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        select.assertIsFocused().performKeyInput { pressKey(Key.DirectionRight) }
        val move = compose.onNodeWithTag("tv-account-move")
        move.assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        move.performKeyInput { pressKey(Key.DirectionDown) }
        compose.runOnIdle { assertEquals(1, displacement) }
        move.assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        move.performKeyInput { pressKey(Key.DirectionRight) }
        compose.onNodeWithTag("tv-account-overflow").assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.runOnIdle { assertEquals(0, selected); assertEquals(1, opened) }
    }
}
