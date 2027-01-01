package dev.dimension.flare.tv

import dev.dimension.flare.ui.component.status.TvTopUpGesture
import dev.dimension.flare.ui.component.status.TvTopUpGesture.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvTopUpGestureTest {
    @Test
    fun singleUpRefreshesOnceAfterDoubleTapWindow() {
        val gesture = TvTopUpGesture()
        gesture.press()
        assertEquals(Result.WaitForDoubleTap, gesture.release(40))
        assertTrue(gesture.isWaiting)
        assertEquals(Result.Refresh, gesture.finishWaiting())
        assertEquals(Result.None, gesture.finishWaiting())
    }

    @Test
    fun holdingAndRepeatingUpRefreshesOnlyOnRelease() {
        val gesture = TvTopUpGesture()
        gesture.press()
        repeat(10) { gesture.press() }
        assertTrue(gesture.isPressed)
        assertEquals(Result.None, gesture.finishWaiting())
        assertEquals(Result.Refresh, gesture.release(900))
        assertEquals(Result.None, gesture.release(900))
        assertFalse(gesture.isWaiting)
    }

    @Test
    fun doubleTapCancelsRefreshAndOpensSelectedTab() {
        val gesture = TvTopUpGesture()
        gesture.press()
        assertEquals(Result.WaitForDoubleTap, gesture.release(50))
        gesture.press()
        assertEquals(Result.None, gesture.finishWaiting())
        assertEquals(Result.FocusSelectedTab, gesture.release(50))
        assertEquals(Result.None, gesture.finishWaiting())
    }

    @Test
    fun shortPressDeeperScrollsAndNeverRefreshes() {
        val gesture = TvTopUpGesture()
        gesture.press(atTop = false)
        assertEquals(Result.WaitForDoubleTap, gesture.release(40))
        assertEquals(Result.ScrollUp, gesture.finishWaiting())
        assertEquals(Result.None, gesture.finishWaiting())
    }

    @Test
    fun doublePressDeeperOpensSelectedTabWithoutScrolling() {
        val gesture = TvTopUpGesture()
        gesture.press(atTop = false)
        assertEquals(Result.WaitForDoubleTap, gesture.release(50))
        gesture.press(atTop = false)
        assertTrue(gesture.isSecondPress)
        assertEquals(Result.None, gesture.finishWaiting())
        assertEquals(Result.FocusSelectedTab, gesture.release(50))
    }

    @Test
    fun longPressDeeperDoesNotBecomeRefresh() {
        val gesture = TvTopUpGesture()
        gesture.press(atTop = false)
        repeat(5) { gesture.press(atTop = true) }
        assertFalse(gesture.startedAtTop)
        assertEquals(Result.ScrollUp, gesture.release(900))
    }

    @Test
    fun changingFocusCancelsPendingRefreshAndHeldRelease() {
        val gesture = TvTopUpGesture()
        gesture.press()
        gesture.release(50)
        gesture.cancel()
        assertEquals(Result.None, gesture.finishWaiting())
        gesture.press()
        gesture.cancel()
        assertEquals(Result.None, gesture.release(900))
    }
}
