package dev.dimension.flare.ui.screen.list

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.dimension.flare.ui.model.UiList
import dev.dimension.flare.ui.model.createSampleUser
import dev.dimension.flare.model.MicroBlogKey
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class TvListControlsTest {
    @get:Rule val compose = createComposeRule(config = ComposeUiTestConfig(inputMode = InputMode.Keyboard))

    @Test fun directionalNavigationDoesNotEnterTextInput() {
        compose.setContent {
            MaterialTheme {
                Column {
                    TvListTextField(rememberTextFieldState(), "Name", "Name", true, Modifier.fillMaxWidth(), true, "name")
                    TvListTextField(rememberTextFieldState(), "Description", "Description", true, Modifier.fillMaxWidth(), false, "description")
                    OutlinedButton(onClick = {}, modifier = Modifier.fillMaxWidth().testTag("confirm")) { Text("Confirm") }
                    OutlinedButton(onClick = {}, modifier = Modifier.fillMaxWidth().testTag("cancel")) { Text("Cancel") }
                }
            }
        }
        val name = compose.onNodeWithTag("name")
        name.performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        name.assertIsFocused().performKeyInput { pressKey(Key.DirectionDown) }
        compose.onNodeWithTag("name-editor").assertDoesNotExist()
        val description = compose.onNodeWithTag("description")
        description.assertIsFocused().performKeyInput { pressKey(Key.DirectionDown) }
        compose.onNodeWithTag("description-editor").assertDoesNotExist()
        compose.onNodeWithTag("confirm").assertIsFocused().performKeyInput { pressKey(Key.DirectionDown) }
        compose.onNodeWithTag("cancel").assertIsFocused()
        name.performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        name.performKeyInput { pressKey(Key.DirectionCenter) }
        compose.onNodeWithTag("name-editor").assertExists()
        // Software keyboard visibility is not assumed on the hardware-keyboard emulator.
        // A directional event delivered to the editor must leave text input.
        compose.onNodeWithTag("name-editor").performKeyInput { pressKey(Key.DirectionDown) }
        compose.onNodeWithTag("name-editor").assertDoesNotExist()
        description.assertIsFocused()
    }

    @Test fun listPinAndEditAreIndependentFocusTargets() {
        var opened = 0
        var pinned = 0
        var edited = 0
        compose.setContent {
            MaterialTheme {
                TvListRow(UiList.List("one", "Technology"), false,
                    onOpen = { opened++ }, onPin = { pinned++ }, onEdit = { edited++ }, onDelete = {})
            }
        }
        val open = compose.onNodeWithTag("tv-list-open")
        open.performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        open.assertIsFocused().performKeyInput { pressKey(Key.DirectionRight) }
        val pin = compose.onNodeWithTag("tv-list-pin")
        pin.assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        pin.performKeyInput { pressKey(Key.DirectionRight) }
        compose.onNodeWithTag("tv-list-edit").assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.runOnIdle { assertEquals(0, opened); assertEquals(1, pinned); assertEquals(1, edited) }
    }
    @Test fun nativeMemberRowsCanStageMultipleChangesWithoutCallingSave() {
        val a = createSampleUser().copy(key = MicroBlogKey("a", "x.com"))
        val b = createSampleUser().copy(key = MicroBlogKey("b", "x.com"))
        val existingOutsideView = MicroBlogKey("untouched", "x.com")
        val baseline = setOf(b.key, existingOutsideView)
        var saved = emptyMap<MicroBlogKey, Boolean>()
        compose.setContent {
            MaterialTheme {
                var pending by remember { mutableStateOf<Map<MicroBlogKey, Boolean>>(emptyMap()) }
                Column {
                    TvNativeMemberRow(a, false, pending[a.key], true) { pending = toggleNativeListMember(baseline, pending, a.key) }
                    TvNativeMemberRow(b, true, pending[b.key], true) { pending = toggleNativeListMember(baseline, pending, b.key) }
                    OutlinedButton(onClick = { saved = pending }, modifier = Modifier.testTag("save-members")) { Text("Save") }
                }
            }
        }
        val first = compose.onNodeWithTag("tv-member-a")
        first.performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        first.performKeyInput { pressKey(Key.DirectionCenter); pressKey(Key.DirectionDown) }
        val second = compose.onNodeWithTag("tv-member-b")
        second.assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.runOnIdle { assertEquals(emptyMap<MicroBlogKey, Boolean>(), saved) }
        second.performKeyInput { pressKey(Key.DirectionDown) }
        compose.onNodeWithTag("save-members").assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.runOnIdle { assertEquals(mapOf(a.key to true, b.key to false), saved) }
    }
    @Test fun followedBadgeIsIndependentOfListMembership() {
        val profile = createSampleUser().copy(key = MicroBlogKey("followed", "x.com"))
        compose.setContent {
            MaterialTheme {
                TvNativeMemberRow(profile, existing = false, pending = null, enabled = true, followedOnX = true, onToggle = {})
            }
        }
        compose.onNodeWithTag("tv-member-followed", useUnmergedTree = true).assertExists()
    }
}
