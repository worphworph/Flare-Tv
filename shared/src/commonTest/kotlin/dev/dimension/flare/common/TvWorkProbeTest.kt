package dev.dimension.flare.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TvWorkProbeTest {
    @Test
    fun capturesOnlyCurrentSessionAndStops() {
        val stages = mutableListOf<String>()
        val sink: (String, Long) -> Unit = { stage, elapsed ->
            assertTrue(elapsed >= 0)
            stages.add(stage)
        }
        assertNull(TvWorkProbe.begin())
        assertTrue(TvWorkProbe.start(sink))
        try {
            assertFalse(TvWorkProbe.start { _, _ -> error("unexpected second capture") })
            assertEquals(42, TvWorkProbe.measure("stage") { 42 })
            val mark = TvWorkProbe.begin()
            TvWorkProbe.stop(sink)
            TvWorkProbe.end("late", mark)
            assertEquals(listOf("stage"), stages)
            assertNull(TvWorkProbe.begin())
        } finally {
            TvWorkProbe.stop(sink)
        }
    }
}
