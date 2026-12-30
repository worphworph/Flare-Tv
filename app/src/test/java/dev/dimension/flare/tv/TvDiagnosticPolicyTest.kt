package dev.dimension.flare.tv

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test

class TvDiagnosticPolicyTest {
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

    @Test fun dumpRequiresExplicitSnapshotFlag() {
        assertFalse(TvDiagnosticPolicy.requestedSnapshot(emptyArray()))
        assertFalse(TvDiagnosticPolicy.requestedSnapshot(arrayOf("--all")))
        assertTrue(TvDiagnosticPolicy.requestedSnapshot(arrayOf("--tv-snapshot")))
        assertEquals(4 * 60 * 60 * 1000L, TvDiagnosticPolicy.SESSION_MILLIS)
    }

    @Test fun onlyNavigationKeysAndBoundedLabels() {
        assertTrue((19..23).all(TvDiagnosticPolicy::navigationKey))
        assertTrue(TvDiagnosticPolicy.navigationKey(4))
        assertFalse(TvDiagnosticPolicy.navigationKey(29))
        assertEquals(600, TvDiagnosticPolicy.label("a".repeat(900)).length)
    }
}
