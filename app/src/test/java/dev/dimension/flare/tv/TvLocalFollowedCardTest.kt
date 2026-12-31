package dev.dimension.flare.tv

import dev.dimension.flare.data.model.tab.TimelineFilterConfig
import dev.dimension.flare.data.model.tab.TimelinePostKind
import dev.dimension.flare.data.model.tab.UiSourceTimelineTabItem
import dev.dimension.flare.data.model.tab.createLocalFollowedAccountsCard
import dev.dimension.flare.model.MicroBlogKey
import dev.dimension.flare.ui.model.UiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TvLocalFollowedCardTest {
    private val owner = MicroBlogKey("me", "x.com")
    private val first = MicroBlogKey("one", "x.com")
    private val second = MicroBlogKey("two", "x.com")

    @Test fun customCardHasItsOwnIdentityAndActualAuthorSelection() {
        val card = createLocalFollowedAccountsCard("local:1", owner, " Technology ", listOf(first, second, first))
        val other = createLocalFollowedAccountsCard("local:2", owner, "Other", listOf(first))
        assertEquals(UiText.Raw("Technology"), card.title)
        assertEquals(owner, card.localFollowedAccountsOwner)
        assertEquals(listOf(first, second), card.filterConfig.allowedAuthorKeys)
        assertNotEquals(card.id, other.id)
        assertEquals(card.contentSourceKey, other.contentSourceKey)
        assertFalse(card.enabled) // No duplicate unfiltered feed in the mixed card.
        assertThrows(IllegalArgumentException::class.java) {
            createLocalFollowedAccountsCard("local:3", owner, "Empty", emptyList())
        }
    }

    @Test fun presentationEditCannotAccidentallyEraseSelectedAuthors() {
        val card = createLocalFollowedAccountsCard("local:1", owner, "Technology", listOf(first))
        val revised = card.withPresentationOverrides(
            title = "Renamed",
            icon = card.icon,
            enabled = true,
            filterConfig = TimelineFilterConfig(excludedKinds = listOf(TimelinePostKind.Repost)),
        ) as UiSourceTimelineTabItem
        assertEquals(listOf(first), revised.filterConfig.allowedAuthorKeys)
        assertEquals(listOf(TimelinePostKind.Repost), revised.filterConfig.excludedKinds)
        assertFalse(revised.enabled)
        val changed = revised.withFollowedAccounts("New selection", listOf(second))
        assertEquals(listOf(second), changed.filterConfig.allowedAuthorKeys)
        assertEquals(listOf(TimelinePostKind.Repost), changed.filterConfig.excludedKinds)
    }
}
