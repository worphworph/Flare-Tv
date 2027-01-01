package dev.dimension.flare.ui.screen.home

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Window
import android.util.Log
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.ComposeUiFlags
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.dimension.flare.common.collectPagingState
import dev.dimension.flare.data.model.appearance.GlobalAppearance
import dev.dimension.flare.data.model.appearance.TimelineAppearance
import dev.dimension.flare.model.MicroBlogKey
import dev.dimension.flare.ui.component.LocalGlobalAppearance
import dev.dimension.flare.ui.component.LocalTimelineAppearance
import dev.dimension.flare.ui.component.LocalTvNavigation
import dev.dimension.flare.ui.component.status.LazyStatusVerticalStaggeredGrid
import dev.dimension.flare.ui.component.status.status
import dev.dimension.flare.ui.model.UiTimelineV2
import dev.dimension.flare.ui.model.UiMedia
import dev.dimension.flare.tv.TvDiagnosticFrameProbe
import dev.dimension.flare.ui.model.UiTranslatableText
import dev.dimension.flare.ui.model.createSampleStatus
import dev.dimension.flare.ui.model.createSampleUser
import dev.dimension.flare.ui.render.toUiPlainText
import dev.dimension.flare.ui.theme.FlareTheme
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

@OptIn(ExperimentalComposeUiApi::class, ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class TvCenterNavigationTest {
    @get:Rule val compose = createComposeRule(config = ComposeUiTestConfig(inputMode = InputMode.Keyboard))
    private val originalMediaQuery = ComposeUiFlags.isMediaQueryIntegrationEnabled
    init { ComposeUiFlags.isMediaQueryIntegrationEnabled = true }
    @After fun restoreMediaQueryIntegration() { ComposeUiFlags.isMediaQueryIntegrationEnabled = originalMediaQuery }

    @Test fun singlePressCentersUnequalTextCardsInBothDirections() = exerciseFeed(false)

    @Test fun singlePressCentersUnequalMediaCardsInBothDirections() = exerciseFeed(true)

    private fun exerciseFeed(withMedia: Boolean) {
        val pixel = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jBt0AAAAASUVORK5CYII="
        var window: Window? = null
        val template = createSampleStatus(createSampleUser()).copy(user = null, actions = persistentListOf(), images = persistentListOf())
        val posts = List(16) { index ->
            template.copy(
                statusKey = MicroBlogKey("center-$index", "example.com"),
                content = UiTranslatableText(("Fixture $index " + "Variable paragraph. ".repeat(3 + index % 4 * 6)).toUiPlainText()),
                images = if (withMedia) persistentListOf(UiMedia.Image(pixel, pixel, "Fixture media $index", 900f, 1600f, false)) else persistentListOf(),
            )
        }
        val source = flowOf<List<UiTimelineV2>>(posts)
        compose.setContent {
            val context = LocalContext.current
            SideEffect { window = context.fixtureActivity()?.window }
            val data = source.collectPagingState().value
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(1200.dp, 675.dp))) {
                CompositionLocalProvider(
                    LocalTvNavigation provides true,
                    LocalGlobalAppearance provides GlobalAppearance(),
                    LocalTimelineAppearance provides TimelineAppearance(showTranslateButton = false),
                ) {
                    FlareTheme(darkTheme = true, dynamicColor = false) {
                        LazyStatusVerticalStaggeredGrid(
                            modifier = Modifier.fillMaxSize().testTag("center-grid"),
                            columns = StaggeredGridCells.Fixed(1),
                        ) { status(data) }
                    }
                }
            }
        }
        fun node(index: Int) = compose.onNodeWithTag("timeline-item:${posts[index].stableItemKey}")
        node(0).performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        var current = 0
        fun startProbe(): TvDiagnosticFrameProbe? = compose.runOnIdle {
            window?.let { TvDiagnosticFrameProbe(it, Handler(Looper.getMainLooper()), 10_000L).also { probe -> probe.start() } }
        }
        fun finishProbe(label: String, probe: TvDiagnosticFrameProbe?) {
            compose.runOnIdle {
                probe?.stop()
                val result = checkNotNull(probe).result()
                val stages = result.getJSONObject("work").getJSONObject("stages")
                assertTrue("Missing navigation timings: $label $stages", stages.has(if (label == "hold-up") "scroll.hold.step.main" else "scroll.tap.wall.main"))
                Log.i("FlareTvPerf", "media=$withMedia pass=$label $result")
            }
        }
        val firstPass = startProbe()
        // The first and last card may be constrained by the scroll boundary.
        repeat(5) {
            node(current).assertIsFocused().performKeyInput { pressKey(Key.DirectionDown) }
            current++
            node(current).assertIsFocused()
            if (current >= 3) {
                val card = node(current).fetchSemanticsNode().boundsInRoot
                val viewport = compose.onNodeWithTag("center-grid").fetchSemanticsNode().boundsInRoot
                assertTrue("Expected fully visible card $current: $card / $viewport", card.top >= viewport.top && card.bottom <= viewport.bottom)
                assertTrue("Expected center $current: $card / $viewport", abs(card.center.y - viewport.center.y) < viewport.height * .06f)
            }
        }
        finishProbe("first-down", firstPass)
        val returnPass = startProbe()
        repeat(2) {
            node(current).assertIsFocused().performKeyInput { pressKey(Key.DirectionUp) }
            current--
            val card = node(current).assertIsFocused().fetchSemanticsNode().boundsInRoot
            val viewport = compose.onNodeWithTag("center-grid").fetchSemanticsNode().boundsInRoot
            assertTrue("Expected center on upward pass: $card / $viewport", abs(card.center.y - viewport.center.y) < viewport.height * .06f)
        }
        finishProbe("return-up", returnPass)
        assertEquals(3, current)
        val repeatPass = startProbe()
        repeat(2) {
            node(current).assertIsFocused().performKeyInput { pressKey(Key.DirectionDown) }
            current++
            node(current).assertIsFocused()
        }
        finishProbe("repeat-down", repeatPass)
        // Repeat actual short moves back to the start; do not strand the short first item.
        repeat(current - 1) {
            node(current).assertIsFocused().performKeyInput { pressKey(Key.DirectionUp) }
            current--
        }
        node(1).assertIsFocused()
        val grid = compose.onNodeWithTag("center-grid")
        val holdPass = startProbe()
        // A wall-clock sleep alone does not advance the virtual Compose frame clock.
        // Keep the direction physically down while driving enough frames for the
        // existing 250 ms hold detector and the actual continuous scroll loop.
        compose.mainClock.autoAdvance = false
        try {
            grid.performKeyInput { keyDown(Key.DirectionUp) }
            compose.mainClock.advanceTimeBy(350L)
            SystemClock.sleep(300L)
            compose.mainClock.advanceTimeBy(800L)
            grid.performKeyInput { keyUp(Key.DirectionUp) }
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.waitUntil(timeoutMillis = 3000) {
            runCatching { node(0).assertIsFocused(); true }.getOrDefault(false)
        }
        node(0).assertIsFocused()
        finishProbe("hold-up", holdPass)
    }
}

private tailrec fun Context?.fixtureActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.fixtureActivity()
        else -> null
    }
