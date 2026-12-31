package dev.dimension.flare.ui.screen.settings

import androidx.compose.material3.MaterialTheme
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
import dev.dimension.flare.data.model.tab.TimelineSpec
import dev.dimension.flare.data.model.tab.toUiTimelineTabItem
import dev.dimension.flare.data.platform.CommonTimelineSpecs
import dev.dimension.flare.model.MicroBlogKey
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class TvManageTabRowTest {
    @get:Rule val compose = createComposeRule(config = ComposeUiTestConfig(inputMode = InputMode.Keyboard))

    @Test fun moveAndDeleteAreReachableWithoutActivatingEdit() {
        val item = CommonTimelineSpecs.list.candidate(TimelineSpec.AccountResourceData(MicroBlogKey("owner", "x.com"), "test")).toUiTimelineTabItem()
        var edited = 0
        var deleted = 0
        var displacement = 0
        compose.setContent {
            MaterialTheme {
                TvManageTabRow(item, onEdit = { edited++ }, onMove = { displacement += it }, onDelete = { deleted++ })
            }
        }
        val edit = compose.onNodeWithTag("tv13-tab-edit")
        edit.performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        edit.assertIsFocused().performKeyInput { pressKey(Key.DirectionRight) }
        val move = compose.onNodeWithTag("tv13-tab-move")
        move.assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        move.performKeyInput { pressKey(Key.DirectionDown) }
        compose.runOnIdle { assertEquals(1, displacement) }
        move.assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        move.performKeyInput { pressKey(Key.DirectionRight) }
        compose.onNodeWithTag("tv13-tab-delete").assertIsFocused()
        compose.runOnIdle { assertEquals(0, edited); assertEquals(0, deleted) }
    }
}
