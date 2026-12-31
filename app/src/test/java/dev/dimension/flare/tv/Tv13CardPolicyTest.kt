package dev.dimension.flare.tv

import dev.dimension.flare.ui.component.status.tvBalancedMediaHeight
import dev.dimension.flare.ui.component.status.tvPostPressOpensFooter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Tv13CardPolicyTest {
    @Test fun mediaFollowsMinorTextDifferenceButNotShortOrHugeText() {
        assertEquals(450, tvBalancedMediaHeight(450, 80, 600))
        assertEquals(495, tvBalancedMediaHeight(450, 495, 600))
        assertEquals(420, tvBalancedMediaHeight(450, 420, 600))
        assertEquals(450, tvBalancedMediaHeight(450, 850, 600))
        assertEquals(475, tvBalancedMediaHeight(450, 495, 475))
        assertEquals(0, tvBalancedMediaHeight(0, 500, 600))
    }

    @Test fun longOkOpensFooterOnlyWhenAvailable() {
        assertFalse(tvPostPressOpensFooter(499, true))
        assertTrue(tvPostPressOpensFooter(500, true))
        assertTrue(tvPostPressOpensFooter(1500, true))
        assertFalse(tvPostPressOpensFooter(1500, false))
    }
}
