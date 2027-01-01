package dev.dimension.flare.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TvDiagnosticTicketStoreTest {
    @Test fun exactPreviewCanOnlyBeConsumedOnce() {
        val store = TvDiagnosticTicketStore<String>(clock = { 0L })
        val ticket = store.issue("account-A:follow-profile-B")
        assertNull(store.consume("forged"))
        assertEquals("account-A:follow-profile-B", store.consume(ticket))
        assertNull(store.consume(ticket))
    }

    @Test fun expiryAndCapacity() {
        var now = 10L
        val store = TvDiagnosticTicketStore<String>(clock = { now }, ttlMillis = 100L, capacity = 2)
        val first = store.issue("old")
        val second = store.issue("second")
        val third = store.issue("third")
        assertNull(store.consume(first))
        assertEquals("second", store.consume(second))
        now = 110L
        assertNull(store.consume(third))
    }
}
