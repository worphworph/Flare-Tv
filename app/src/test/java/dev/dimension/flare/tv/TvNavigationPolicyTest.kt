package dev.dimension.flare.tv

import dev.dimension.flare.ui.component.status.TvLaneItem
import dev.dimension.flare.ui.component.status.TvLanePolicy
import dev.dimension.flare.ui.component.status.TvVideoDuration
import dev.dimension.flare.ui.component.status.TvPostZone
import dev.dimension.flare.ui.component.status.tvPostZoneAfterHorizontal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TvNavigationPolicyTest {
    private val left = TvLaneItem(0, 0, 0, 400)
    private val right = TvLaneItem(1, 1, 0, 100)
    private val rightNext = TvLaneItem(2, 1, 100, 120)
    private val leftNext = TvLaneItem(3, 0, 400, 200)
    private val items = listOf(left, right, rightNext, leftNext)

    @Test fun downAndUpNeverSwitchLane() {
        assertEquals(leftNext, TvLanePolicy.vertical(items, left.index, left.lane, true))
        assertEquals(left, TvLanePolicy.vertical(items, leftNext.index, leftNext.lane, false))
        assertEquals(rightNext, TvLanePolicy.vertical(items, right.index, right.lane, true))
        assertNull(TvLanePolicy.vertical(items, leftNext.index, leftNext.lane, true))
    }

    @Test fun horizontalTargetsAdjacentLane() {
        assertEquals(right, TvLanePolicy.horizontal(items, left, true))
        assertEquals(left, TvLanePolicy.horizontal(items, right, false))
        assertNull(TvLanePolicy.horizontal(items, left, false))
    }

    @Test fun horizontalIsReversibleEvenWhenHeightsDiffer() {
        val a = TvLaneItem(7, 0, -30, 1100)
        val b = TvLaneItem(8, 1, 100, 900)
        val earlier = TvLaneItem(6, 0, 100, 320)
        val visible = listOf(a, b, earlier)
        assertEquals(b, TvLanePolicy.horizontal(visible, a, true, 0, 900))
        assertEquals(a, TvLanePolicy.horizontal(visible, b, false, 0, 900, returnIndex = a.index))
        assertNull(TvLanePolicy.horizontal(listOf(a, TvLaneItem(9, 1, 1200, 200)), a, true, 0, 900))
    }

    @Test fun scrollRevealsTallAndShortCardsWithoutTinyNudges() {
        assertEquals(100f, TvLanePolicy.revealDistance(TvLaneItem(2, 0, 800, 200), 0, 900, true))
        assertEquals(600f, TvLanePolicy.revealDistance(TvLaneItem(2, 0, 600, 1100), 0, 900, true))
        assertEquals(0f, TvLanePolicy.cardReadStep(TvLaneItem(2, 0, 0, 910), 0, 900, true))
        assertEquals(342f, TvLanePolicy.cardReadStep(TvLaneItem(2, 0, 0, 1400), 0, 900, true), 0.01f)
        assertTrue(TvLanePolicy.animationMillis(600f, 900) > TvLanePolicy.animationMillis(20f, 900))
    }

    @Test fun shortPressCentersFullCardEvenWhenClippedAtEitherEdge() {
        assertEquals(-350f, TvLanePolicy.centerDistance(TvLaneItem(1, 0, -50, 300), 0, 900, false), 0.01f)
        assertEquals(350f, TvLanePolicy.centerDistance(TvLaneItem(2, 0, 700, 200), 0, 900, true), 0.01f)
        assertEquals(0f, TvLanePolicy.centerDistance(TvLaneItem(3, 0, 300, 300), 0, 900, true), 0.01f)
        assertEquals(600f, TvLanePolicy.centerDistance(TvLaneItem(4, 0, 600, 1100), 0, 900, true), 0.01f)
        assertEquals(-200f, TvLanePolicy.centerDistance(TvLaneItem(5, 0, -400, 1100), 0, 900, false), 0.01f)
    }

    @Test fun continuousScrollStaysInLaneAndNeverMovesBackward() {
        val a = TvLaneItem(4, 0, -30, 120)
        val b = TvLaneItem(6, 0, 100, 200)
        val other = TvLaneItem(5, 1, 0, 300)
        assertEquals(a, TvLanePolicy.atPivot(listOf(a, b, other), 0, 60, 4, true))
        assertEquals(b, TvLanePolicy.atPivot(listOf(a, b, other), 0, 150, 4, true))
        assertEquals(b, TvLanePolicy.atPivot(listOf(a, b, other), 0, 60, 6, true))
    }

    @Test fun releaseFocusFollowsVisibleCenterNotPreviousClippedCard() {
        val old = TvLaneItem(1, 0, -160, 300)
        val center = TvLaneItem(2, 0, 144, 550)
        val below = TvLaneItem(3, 0, 700, 300)
        assertEquals(center, TvLanePolicy.releaseTarget(listOf(old, center, below), 0, 0, 900, old.index))
        assertEquals(center, TvLanePolicy.releaseTarget(listOf(old, center, below), 0, 0, 900, center.index))
    }

    @Test fun releasingAtBoundaryKeepsShortFirstOrLastCardInsteadOfCenterCard() {
        val first = TvLaneItem(0, 0, 0, 70)
        val middle = TvLaneItem(1, 0, 74, 600)
        val last = TvLaneItem(2, 0, 678, 222)
        val visible = listOf(first, middle, last)
        assertEquals(middle, TvLanePolicy.releaseTarget(visible, 0, 0, 900, middle.index))
        assertEquals(first, TvLanePolicy.releaseTarget(visible, 0, 0, 900, middle.index, atStart = true))
        assertEquals(last, TvLanePolicy.releaseTarget(visible, 0, 0, 900, middle.index, atEnd = true))
    }

    @Test fun followingSearchMatchesOnlyLocalNameAndHandle() {
        val sample = dev.dimension.flare.ui.model.createSampleUser()
        assertTrue(dev.dimension.flare.ui.screen.profile.matchesFollowedAccount(sample, "@SAMPLEUSER"))
        assertTrue(dev.dimension.flare.ui.screen.profile.matchesFollowedAccount(sample, ""))
        assertFalse(dev.dimension.flare.ui.screen.profile.matchesFollowedAccount(sample, "unrelated-account"))
    }

    @Test fun paragraphPreviewCollapsesAuthoredBlankLineStacks() {
        assertEquals(listOf("One", "Two\nthree"), dev.dimension.flare.ui.component.status.tvPreviewParagraphs("One\r\n\r\n \r\nTwo\nthree"))
    }

    @Test fun scrollSpeedScalesByTimeInsteadOfCardSize() {
        assertEquals(12.75f, TvLanePolicy.pixelsPerFrame(900, 16_666_667L), 0.05f)
        assertEquals(25.5f, TvLanePolicy.pixelsPerFrame(900, 33_333_334L), 0.05f)
        assertEquals(53.55f, TvLanePolicy.pixelsPerFrame(900, 200_000_000L), 0.05f)
    }

    @Test fun splitZonesKeepVerticalNavigationIndependentOfMedia() {
        assertEquals(TvPostZone.Text, tvPostZoneAfterHorizontal(TvPostZone.Whole, false, true))
        assertEquals(TvPostZone.Media, tvPostZoneAfterHorizontal(TvPostZone.Whole, true, true))
        assertEquals(TvPostZone.Text, tvPostZoneAfterHorizontal(TvPostZone.Media, false, true))
        assertEquals(TvPostZone.Media, tvPostZoneAfterHorizontal(TvPostZone.Text, true, true))
        assertNull(tvPostZoneAfterHorizontal(TvPostZone.Text, false, true))
        assertNull(tvPostZoneAfterHorizontal(TvPostZone.Whole, true, false))
    }

    @Test fun horizontalPreviewUsesAspectDependentColumnWidths() {
        assertEquals(0.30f, TvLanePolicy.mediaColumnFraction(9f / 16f), 0.001f)
        assertEquals(0.40f, TvLanePolicy.mediaColumnFraction(1f), 0.001f)
        assertEquals(0.55f, TvLanePolicy.mediaColumnFraction(16f / 9f), 0.001f)
        assertEquals(0.40f, TvLanePolicy.mediaColumnFraction(Float.NaN), 0.001f)
    }

    @Test fun largerTextGetsMoreWidthAndPreviewNeverKeepsStacksOfBlankLines() {
        assertTrue(TvLanePolicy.mediaColumnFraction(16f / 9f, 4f) < TvLanePolicy.mediaColumnFraction(16f / 9f, 0f))
        assertEquals("A\nB\nC", TvLanePolicy.normalizePreviewText("A\n\n\nB\n \nC"))
        assertEquals("A\nB", TvLanePolicy.normalizePreviewText("A\r\n\r\nB"))
    }

    @Test fun previewViewportPreservesValidRatiosAndBoundsExtremeContainers() {
        assertEquals(16f / 9f, TvLanePolicy.previewAspectRatio(16f / 9f), 0.001f)
        assertEquals(0.75f, TvLanePolicy.previewAspectRatio(0.5f), 0.001f)
        assertEquals(2.4f, TvLanePolicy.previewAspectRatio(8f), 0.001f)
        assertEquals(16f / 9f, TvLanePolicy.previewAspectRatio(Float.NaN), 0.001f)
    }

    @Test fun returningFocusRevealsClippedCard() {
        assertEquals(-84f, TvLanePolicy.revealDistance(TvLaneItem(1, 0, -84, 300), 0, 900, true))
        assertEquals(100f, TvLanePolicy.revealDistance(TvLaneItem(1, 0, 800, 200), 0, 900, true))
    }

    @Test fun videoDurationOnlyWhenKnown() {
        assertEquals("0:52", TvVideoDuration.format(52000))
        assertEquals("1:01:02", TvVideoDuration.format(3662000))
        assertNull(TvVideoDuration.format(null))
        assertNull(TvVideoDuration.format(0))
    }

    @Test fun tvPreviewRequiresFocusAndRespectsUserSetting() {
        assertTrue(TvVideoDuration.previewEnabled(true, true, true))
        assertFalse(TvVideoDuration.previewEnabled(true, true, false))
        assertFalse(TvVideoDuration.previewEnabled(true, false, true))
        assertTrue(TvVideoDuration.previewEnabled(false, true, false))
    }

    @Test fun tvPlainModeUsesOneColumnAndCardHeightsAreStable() {
        assertTrue(TvLanePolicy.useSingleColumn(true, true))
        assertFalse(TvLanePolicy.useSingleColumn(true, false))
        assertFalse(TvLanePolicy.useSingleColumn(false, true))
        assertEquals(174, TvLanePolicy.compactCardHeight(true))
        assertEquals(220, TvLanePolicy.compactCardHeight(false))
    }

    @Test fun compactMediaRespectsContentWarningsAndSensitivity() {
        assertFalse(TvLanePolicy.showCompactMedia(false, false, false, true))
        assertFalse(TvLanePolicy.showCompactMedia(true, true, false, true))
        assertFalse(TvLanePolicy.showCompactMedia(true, false, true, false))
        assertTrue(TvLanePolicy.showCompactMedia(true, false, true, true))
        assertTrue(TvLanePolicy.showCompactMedia(true, false, false, false))
    }

    @Test fun explicitRailSwitchClearsNestedFollowingRoute() {
        data class Destination(val value: String) : androidx.navigation3.runtime.NavKey
        val home = Destination("home")
        val following = Destination("following")
        val bookmarks = Destination("bookmarks")
        val stack = dev.dimension.flare.ui.component.TopLevelBackStack(home)
        stack.add(following)
        stack.selectRail(home)
        assertEquals(home, stack.currentKey)
        assertFalse(stack.canRemoveLast())
        stack.selectRail(following)
        stack.selectRail(bookmarks)
        stack.removeLast()
        assertEquals(home, stack.currentKey)
        assertFalse(stack.isInBackStack(following))
    }
}
