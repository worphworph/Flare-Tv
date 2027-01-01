package dev.dimension.flare.ui.screen.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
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
import dev.dimension.flare.ui.component.LocalTvNavigation
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class, ExperimentalMaterial3Api::class)
@RunWith(AndroidJUnit4::class)
class TvAppearanceSliderTest {
    @get:Rule val compose = createComposeRule(config = ComposeUiTestConfig(inputMode = InputMode.Keyboard))

    @Test
    fun eachAppearanceSliderAdjustsAndCommitsOnDpadAndCanExitVertically() {
        val fixtures = listOf(
            Triple(-4f..4f, 7, 0f), // Font size
            Triple(0f..4f, 3, 1f), // Line spacing
            Triple(0f..1.5f, 14, 0.5f), // Paragraph spacing
            Triple(0.5f..2f, 14, 1f), // Scroll speed
            Triple(0.5f..1.3f, 7, 0.9f), // Media scale
            Triple(0f..24f, 23, 12f), // Corner radius
        )
        val saved = fixtures.map { mutableListOf<Float>() }
        compose.setContent {
            CompositionLocalProvider(LocalTvNavigation provides true) {
                MaterialTheme {
                    Column {
                        fixtures.forEachIndexed { index, (range, steps, initial) ->
                            val state = rememberSliderState(value = initial, steps = steps, trackRange = range)
                            AppearanceAdjustmentSlider(
                                state = state,
                                decreaseDescription = "Decrease $index",
                                increaseDescription = "Increase $index",
                                onValueChangeFinished = { saved[index].add(state.value) },
                                sliderModifier = Modifier.testTag("slider-$index"),
                            )
                        }
                        Button(onClick = {}, modifier = Modifier.testTag("next-control")) { Text("Next") }
                    }
                }
            }
        }
        fixtures.forEachIndexed { index, (range, steps, initial) ->
            val slider = compose.onNodeWithTag("slider-$index")
            slider.performSemanticsAction(SemanticsActions.RequestFocus) { it() }
            slider.assertIsFocused().performKeyInput { pressKey(Key.DirectionRight) }
            slider.assertIsFocused().performKeyInput { pressKey(Key.DirectionLeft) }
            compose.runOnIdle {
                assertEquals(2, saved[index].size)
                assertEquals(initial + (range.endInclusive - range.start) / (steps + 1), saved[index][0], 0.001f)
                assertEquals(initial, saved[index][1], 0.001f)
            }
        }
        compose.onNodeWithTag("slider-5").performKeyInput { pressKey(Key.DirectionDown) }
        compose.onNodeWithTag("next-control").assertIsFocused()
    }
}
