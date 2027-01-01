package dev.dimension.flare.tv

import dev.dimension.flare.model.MicroBlogKey
import dev.dimension.flare.ui.component.status.tvDetailAuthors
import dev.dimension.flare.ui.component.status.tvDetailTranslationActions
import dev.dimension.flare.ui.component.status.tvDetailTranslationTargets
import dev.dimension.flare.ui.model.ClickEvent
import dev.dimension.flare.ui.model.TranslationBarState
import dev.dimension.flare.ui.model.StatusTranslationAction
import dev.dimension.flare.ui.model.StatusTranslationRequest
import dev.dimension.flare.ui.model.statusTranslationClickEvent
import dev.dimension.flare.ui.model.statusTranslationRequests
import dev.dimension.flare.ui.model.batchStatusTranslationEvents
import dev.dimension.flare.model.AccountType
import dev.dimension.flare.ui.model.UiIcon
import dev.dimension.flare.ui.model.UiTimelineV2
import dev.dimension.flare.ui.model.createSampleStatus
import dev.dimension.flare.ui.model.createSampleUser
import dev.dimension.flare.ui.route.DeeplinkRoute
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TvDetailToolbarTest {
    private fun post(id: String, author: String, status: TranslationBarState.Status = TranslationBarState.Status.Idle) =
        createSampleStatus(createSampleUser().copy(key = MicroBlogKey(author, "example.com"))).copy(
            statusKey = MicroBlogKey(id, "example.com"),
            translationBar = TranslationBarState(status = status, clickEvent = statusTranslationClickEvent(StatusTranslationRequest(
                AccountType.Specific(MicroBlogKey(author, "example.com")), MicroBlogKey(id, "example.com"), when (status) {
                    TranslationBarState.Status.Idle -> StatusTranslationAction.Translate
                    TranslationBarState.Status.Failed -> StatusTranslationAction.Retry
                    TranslationBarState.Status.Translated -> StatusTranslationAction.ShowOriginal
                    TranslationBarState.Status.Translating -> StatusTranslationAction.Translate
                },
            ))),
        )

    @Test
    fun profilesIncludeActualAuthorsAndRepostActorButNotDuplicatesOrOtherNotificationActors() {
        val root = post("root", "root-author")
        val quote = post("quote", "quoted-author")
        val duplicateAuthor = post("another-quote", "root-author")
        val actor = createSampleUser().copy(key = MicroBlogKey("repost-actor", "example.com"))
        val message = UiTimelineV2.Message(
            user = actor,
            statusKey = root.statusKey,
            icon = UiIcon.Retweet,
            type = UiTimelineV2.Message.Type.Localized(UiTimelineV2.Message.Type.Localized.MessageId.Repost),
            createdAt = root.createdAt,
            clickEvent = ClickEvent.Noop,
            accountType = root.accountType,
        )
        val item = UiTimelineV2.TimelinePostItem(root, UiTimelineV2.PostPresentation(
            message = message,
            quotes = persistentListOf(quote, duplicateAuthor, quote),
        ))
        val users = tvDetailAuthors(item)
        assertEquals(listOf("root-author", "quoted-author", "repost-actor"), users.map { it.profile.key.id })
        assertEquals(users.map { it.profile.key }, users.map {
            (DeeplinkRoute.parse(it.profileUri) as DeeplinkRoute.Profile.User).userKey
        })
        val other = item.copy(presentation = item.presentation.copy(
            message = message.copy(type = UiTimelineV2.Message.Type.Localized(UiTimelineV2.Message.Type.Localized.MessageId.Favourite)),
        ))
        assertEquals(2, tvDetailAuthors(other).size)
    }

    @Test
    fun translationOnlyTargetsIdleRootAndQuoteOnceAndNeverTogglesTranslatedPost() {
        val root = post("root", "root-author")
        val quote = post("quote", "quoted-author")
        val translated = post("translated", "other-author", TranslationBarState.Status.Translated)
        val item = UiTimelineV2.TimelinePostItem(root, UiTimelineV2.PostPresentation(
            quotes = persistentListOf(root, quote, quote, translated),
        ))
        val targets = tvDetailTranslationTargets(item)
        assertEquals(3, targets.size)
        assertEquals(listOf(root.statusKey, quote.statusKey), tvDetailTranslationActions(targets).map { it.key.statusKey })
        val actions = tvDetailTranslationActions(targets).map { it.event }
        val batch = requireNotNull(batchStatusTranslationEvents(actions + actions))
        assertEquals(listOf(root.statusKey, quote.statusKey), batch.statusTranslationRequests().map { it.statusKey })
        assertTrue(batch.statusTranslationRequests().all { it.action == StatusTranslationAction.Translate })
        val updating = targets.map {
            if (it.key.statusKey == root.statusKey) it.copy(status = TranslationBarState.Status.Translating) else it
        }
        assertEquals(listOf(quote.statusKey), tvDetailTranslationActions(updating).map { it.key.statusKey })
        val allBusy = updating.map {
            if (it.key.statusKey == quote.statusKey) it.copy(status = TranslationBarState.Status.Translating) else it
        }
        assertTrue(tvDetailTranslationActions(allBusy).isEmpty())
    }

    @Test
    fun failedCanRetryAndTranslatedCanShowOriginalUsingOriginalEvents() {
        val failed = post("failed", "author", TranslationBarState.Status.Failed)
        val translated = post("done", "other", TranslationBarState.Status.Translated)
        val item = UiTimelineV2.TimelinePostItem(translated, UiTimelineV2.PostPresentation(quotes = persistentListOf(failed)))
        val targets = tvDetailTranslationTargets(item)
        assertEquals(failed.translationBar?.clickEvent, tvDetailTranslationActions(targets).single().event)
        val ready = tvDetailTranslationTargets(item.copy(presentation = UiTimelineV2.PostPresentation()))
        assertEquals(translated.translationBar?.clickEvent, tvDetailTranslationActions(ready).single().event)
    }
}
