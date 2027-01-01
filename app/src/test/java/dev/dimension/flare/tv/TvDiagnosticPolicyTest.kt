package dev.dimension.flare.tv

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test

class TvDiagnosticPolicyTest {
    @Test
    fun coldArmOnlyAppliesToNewProcessWithinTenMinutes() {
        assertTrue(TvDiagnosticPolicy.consumeColdArm(100, 101, 10L, 12L))
        assertFalse(TvDiagnosticPolicy.consumeColdArm(100, 100, 10L, 12L))
        assertFalse(TvDiagnosticPolicy.consumeColdArm(100, 101, 10L, 600_011L))
        assertFalse(TvDiagnosticPolicy.consumeColdArm(100, 101, 10L, 9L))
    }

    @Test
    fun passiveProfileHasStrictBoundsAndNoKeys() {
        assertEquals(15000L, TvDiagnosticPolicy.parseProfile("PROFILE 15000"))
        assertEquals(20000L, TvDiagnosticPolicy.parseProfile("PROFILE 20000"))
        assertNull(TvDiagnosticPolicy.parseProfile("PROFILE 20001"))
        assertNull(TvDiagnosticPolicy.parseProfile("PROFILE 999"))
        assertNull(TvDiagnosticPolicy.parseProfile("PROFILE 15000 20"))
    }

    @Test fun excludesSensitiveInputAndWebViews() {
        assertFalse(TvDiagnosticPolicy.includeNode(true, false, "TextView"))
        assertFalse(TvDiagnosticPolicy.includeNode(false, true, "EditText"))
        assertFalse(TvDiagnosticPolicy.includeNode(false, false, "android.webkit.WebView"))
        assertTrue(TvDiagnosticPolicy.includeNode(false, false, "TextView"))
    }

    @Test fun sessionExpiresAndNeverStartsAutomatically() {
        assertFalse(TvDiagnosticPolicy.activeUntil(-1, 100))
        assertTrue(TvDiagnosticPolicy.activeUntil(100, 101))
        assertFalse(TvDiagnosticPolicy.activeUntil(100, 99))
        assertFalse(TvDiagnosticPolicy.activeUntil(100, 100 + TvDiagnosticPolicy.SESSION_MILLIS))
    }

    @Test fun sessionLengthIsFourHours() {
        assertEquals(4 * 60 * 60 * 1000L, TvDiagnosticPolicy.SESSION_MILLIS)
    }

    @Test fun remoteDpadIsStrictAndBounded() {
        assertEquals(listOf(19, 20, 21, 22), TvDiagnosticPolicy.parseRemoteKeys("KEY 19,20,21,22"))
        assertEquals(listOf(23), TvDiagnosticPolicy.parseRemoteKeys("KEY 23"))
        assertEquals(listOf(4), TvDiagnosticPolicy.parseRemoteKeys("KEY 4"))
        for (bad in listOf("KEY 29", "TAP 100 200", "KEY 23,20", "KEY 4,19", "KEY ", "KEY 19,20,21,22,19,20,21,22,19")) {
            assertNull(TvDiagnosticPolicy.parseRemoteKeys(bad))
        }
    }

    @Test fun holdOnlySupportsBoundedVerticalNavigation() {
        assertEquals(20 to 1500L, TvDiagnosticPolicy.parseHold("HOLD 20 1500"))
        assertEquals(19 to 500L, TvDiagnosticPolicy.parseHold("HOLD 19 500"))
        assertNull(TvDiagnosticPolicy.parseHold("HOLD 23 1500"))
        assertNull(TvDiagnosticPolicy.parseHold("HOLD 20 9000"))
        assertNull(TvDiagnosticPolicy.parseHold("HOLD 20 50"))
    }

    @Test fun onlyNavigationKeysAndBoundedLabels() {
        assertTrue((19..23).all(TvDiagnosticPolicy::navigationKey))
        assertTrue(TvDiagnosticPolicy.navigationKey(4))
        assertFalse(TvDiagnosticPolicy.navigationKey(29))
        assertEquals(600, TvDiagnosticPolicy.label("a".repeat(900)).length)
    }
}
