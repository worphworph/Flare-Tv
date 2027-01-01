package dev.dimension.flare.ui.screen.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.ComposeUiFlags
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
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
import dev.dimension.flare.ui.model.UiTranslatableText
import dev.dimension.flare.ui.model.createSampleStatus
import dev.dimension.flare.ui.model.createSampleUser
import dev.dimension.flare.ui.render.toUi
import dev.dimension.flare.ui.render.toUiPlainText
import dev.dimension.flare.ui.theme.FlareTheme
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Instant

@OptIn(ExperimentalComposeUiApi::class, ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class TvTopRefreshFocusTest {
    @get:Rule val compose = createComposeRule(config = ComposeUiTestConfig(inputMode = InputMode.Keyboard))

    private val originalMediaQuery = ComposeUiFlags.isMediaQueryIntegrationEnabled

    init {
        ComposeUiFlags.isMediaQueryIntegrationEnabled = true
    }

    @After
    fun restoreMediaQueryIntegration() {
        ComposeUiFlags.isMediaQueryIntegrationEnabled = originalMediaQuery
    }

    @Test
    fun upRefreshesAtTopScrollsDeeperAndDoubleTapReturnsToSelectedTab() {
        val refreshCount = AtomicInteger()
        val template = createSampleStatus(createSampleUser()).copy(
            user = null,
            actions = persistentListOf(),
            createdAt = Instant.DISTANT_PAST.toUi(),
        )
        val first = template.copy(
            statusKey = MicroBlogKey("first", "example.com"),
            content = UiTranslatableText("First test post".toUiPlainText()),
        )
        val second = template.copy(
            statusKey = MicroBlogKey("second", "example.com"),
            content = UiTranslatableText("Second test post".toUiPlainText()),
        )
        val source = flowOf<List<UiTimelineV2>>(listOf(first, second))
        compose.setContent {
            val data = source.collectPagingState().value
            val feedFocus = remember { FocusRequester() }
            val selectedTabFocus = remember { FocusRequester() }
            CompositionLocalProvider(
                LocalTvNavigation provides true,
                LocalGlobalAppearance provides GlobalAppearance(),
                LocalTimelineAppearance provides TimelineAppearance(showTranslateButton = false),
            ) {
                FlareTheme(darkTheme = false, dynamicColor = false) {
                    Column(Modifier.fillMaxSize()) {
                        Row {
                            Button(onClick = {}, modifier = Modifier.testTag("other-tab")) { Text("Other") }
                            Button(
                                onClick = {},
                                modifier = Modifier.focusRequester(selectedTabFocus)
                                    .focusProperties { down = feedFocus }
                                    .testTag("selected-tab"),
                            ) { Text("Selected") }
                        }
                        LazyStatusVerticalStaggeredGrid(
                            modifier = Modifier.weight(1f).focusRequester(feedFocus),
                            columns = StaggeredGridCells.Fixed(1),
                            tvOnTopRefresh = { refreshCount.incrementAndGet() },
                            tvOnTopTabs = { selectedTabFocus.requestFocus() },
                        ) {
                            status(data)
                        }
                    }
                }
            }
        }
        val firstNode = compose.onNodeWithTag("timeline-item:${first.stableItemKey}")
        firstNode.performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        firstNode.assertIsFocused().performKeyInput { pressKey(Key.DirectionUp) }
        compose.waitUntil(timeoutMillis = 3000) { refreshCount.get() == 1 }
        firstNode.assertIsFocused()

        firstNode.performKeyInput {
            pressKey(Key.DirectionUp)
            pressKey(Key.DirectionUp)
        }
        compose.onNodeWithTag("selected-tab").assertIsFocused()
            .performKeyInput { pressKey(Key.DirectionDown) }
        firstNode.assertIsFocused()
        assertEquals(1, refreshCount.get())

        val secondNode = compose.onNodeWithTag("timeline-item:${second.stableItemKey}")
        secondNode.performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        secondNode.assertIsFocused().performKeyInput {
            pressKey(Key.DirectionUp)
            pressKey(Key.DirectionUp)
        }
        compose.onNodeWithTag("selected-tab").assertIsFocused()
            .performKeyInput { pressKey(Key.DirectionDown) }
        // Entering the visible feed must not jump to the sidebar or trigger refresh.
        // Focus may return to either visible card when entering via the group requester.
        check(runCatching { firstNode.assertIsFocused() }.isSuccess ||
            runCatching { secondNode.assertIsFocused() }.isSuccess) { "Focus must return to the visible feed" }
        assertEquals(1, refreshCount.get())

        secondNode.performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        secondNode.assertIsFocused().performKeyInput { pressKey(Key.DirectionUp) }
        compose.waitUntil(timeoutMillis = 3000) {
            runCatching { firstNode.assertIsFocused(); true }.getOrDefault(false)
        }
        assertEquals(1, refreshCount.get())
    }
}
