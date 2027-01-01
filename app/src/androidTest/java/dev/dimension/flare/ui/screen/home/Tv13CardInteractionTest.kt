package dev.dimension.flare.ui.screen.home

import android.os.SystemClock
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ComposeUiFlags
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.dimension.flare.common.collectPagingState
import dev.dimension.flare.data.datasource.microblog.ActionMenu
import dev.dimension.flare.data.datasource.microblog.PostActionFamily
import dev.dimension.flare.data.model.appearance.GlobalAppearance
import dev.dimension.flare.data.model.appearance.TimelineAppearance
import dev.dimension.flare.ui.component.LocalGlobalAppearance
import dev.dimension.flare.ui.component.LocalTimelineAppearance
import dev.dimension.flare.ui.component.LocalTvNavigation
import dev.dimension.flare.ui.component.status.LazyStatusVerticalStaggeredGrid
import dev.dimension.flare.ui.component.status.status
import dev.dimension.flare.ui.model.ClickEvent
import dev.dimension.flare.ui.model.UiIcon
import dev.dimension.flare.ui.model.UiMedia
import dev.dimension.flare.ui.model.UiTimelineV2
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
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalComposeUiApi::class, ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class Tv13CardInteractionTest {
    @get:Rule val compose = createComposeRule(config = ComposeUiTestConfig(inputMode = InputMode.Keyboard))
    private val originalMediaQuery = ComposeUiFlags.isMediaQueryIntegrationEnabled
    init { ComposeUiFlags.isMediaQueryIntegrationEnabled = true }
    @After fun restoreMediaQueryIntegration() { ComposeUiFlags.isMediaQueryIntegrationEnabled = originalMediaQuery }

    @Test fun longOkMovesToActionsWithoutInvokingThem() {
        val opens = AtomicInteger()
        val replies = AtomicInteger()
        val post = createSampleStatus(createSampleUser()).copy(
            user = null,
            actions = persistentListOf(ActionMenu.Item(
                icon = UiIcon.Reply,
                text = ActionMenu.Item.Text.Raw("Fixture reply"),
                clickEvent = ClickEvent.Deeplink("test://reply"),
                actionFamily = PostActionFamily.Reply,
            )),
            clickEvent = ClickEvent.Deeplink("test://post"),
        )
        show(post, object : UriHandler {
            override fun openUri(uri: String) {
                if (uri == "test://reply") replies.incrementAndGet()
                if (uri == "test://post") opens.incrementAndGet()
            }
        })
        val node = compose.onNodeWithTag("timeline-item:${post.stableItemKey}")
        node.performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        node.assertIsFocused().performKeyInput { keyDown(Key.DirectionCenter) }
        SystemClock.sleep(650L)
        node.performKeyInput { keyUp(Key.DirectionCenter) }
        compose.waitForIdle()
        assertEquals(0, opens.get())
        assertEquals(0, replies.get())
        compose.onNode(hasContentDescription("Fixture reply") and hasClickAction(), useUnmergedTree = true)
            .assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.waitUntil(timeoutMillis = 3000) { replies.get() == 1 }
        assertEquals(0, opens.get())
    }

    @Test fun longTextDoesNotCreateHugeBlankAreaUnderMedia() {
        val pixel = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jBt0AAAAASUVORK5CYII="
        val post = createSampleStatus(createSampleUser()).copy(
            user = null,
            actions = persistentListOf(),
            images = persistentListOf(UiMedia.Image(pixel, pixel, "Fixture media", 900f, 1600f, false)),
            content = UiTranslatableText(List(20) { index -> "Paragraph $index " + "A long text fragment ".repeat(12) }.joinToString("\n\n").toUiPlainText()),
        )
        show(post, object : UriHandler { override fun openUri(uri: String) = Unit })
        val card = compose.onNodeWithTag("timeline-item:${post.stableItemKey}").fetchSemanticsNode().boundsInRoot
        val media = compose.onNodeWithContentDescription("Fixture media", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("Card must not grow far beyond media: $card and $media", card.height <= media.height * 1.40f)
    }

    @Test fun veryLongSingleParagraphUsesTheSameCompactMediaBudget() {
        val pixel = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jBt0AAAAASUVORK5CYII="
        val post = createSampleStatus(createSampleUser()).copy(
            user = null,
            actions = persistentListOf(),
            images = persistentListOf(UiMedia.Image(pixel, pixel, "Long paragraph media", 900f, 1600f, false)),
            content = UiTranslatableText("Long paragraph ".repeat(1500).toUiPlainText()),
        )
        show(post, object : UriHandler { override fun openUri(uri: String) = Unit })
        val card = compose.onNodeWithTag("timeline-item:${post.stableItemKey}").fetchSemanticsNode().boundsInRoot
        val media = compose.onNodeWithContentDescription("Long paragraph media", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("Long paragraph must not expand the card: $card and $media", card.height <= media.height * 1.40f)
    }

    private fun show(post: UiTimelineV2.Post, handler: UriHandler) {
        val source = flowOf<List<UiTimelineV2>>(listOf(post))
        compose.setContent {
            val data = source.collectPagingState().value
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(1200.dp, 675.dp))) {
                CompositionLocalProvider(
                    LocalTvNavigation provides true,
                    LocalGlobalAppearance provides GlobalAppearance(),
                    LocalTimelineAppearance provides TimelineAppearance(showTranslateButton = false),
                ) {
                    FlareTheme(darkTheme = false, dynamicColor = false) {
                        CompositionLocalProvider(LocalUriHandler provides handler) {
                            LazyStatusVerticalStaggeredGrid(modifier = Modifier.fillMaxSize(), columns = StaggeredGridCells.Fixed(1)) { status(data) }
                        }
                    }
                }
            }
        }
    }
}
