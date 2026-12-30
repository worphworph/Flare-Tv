package dev.dimension.flare.tv

import dev.dimension.flare.ui.component.status.TvLaneItem
import dev.dimension.flare.ui.component.status.TvLanePolicy
import dev.dimension.flare.ui.component.status.TvVideoDuration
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
        assertEquals(rightNext, TvLanePolicy.horizontal(items, left, true))
        assertEquals(left, TvLanePolicy.horizontal(items, right, false))
        assertNull(TvLanePolicy.horizontal(items, left, false))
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
}
