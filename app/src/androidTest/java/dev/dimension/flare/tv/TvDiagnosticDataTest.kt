package dev.dimension.flare.tv

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TvDiagnosticDataTest {
    @Test fun pairedActiveGateAndNoDirectMutation() {
        var active = false
        TvDiagnosticData { active }.use { endpoint ->
            assertEquals("inactive_or_not_paired", endpoint.handle("""{"op":"capabilities"}""").getString("error"))
            active = true
            val capabilities = endpoint.handle("""{"op":"capabilities"}""")
            assertTrue(capabilities.getBoolean("ok"))
            assertTrue(capabilities.getJSONArray("reads").toString().contains("catalog"))
            assertEquals("unsupported_operation", endpoint.handle("""{"op":"set_follow","account":"a@b","profile":"p@b","following":true}""").getString("error"))
            assertEquals("unknown_or_consumed_ticket", endpoint.handle("""{"op":"commit","ticket":"fake"}""").getString("error"))
            assertEquals("invalid_request", endpoint.handle("""{"op":"preview","change":{"op":"arbitrary_command"}}""").getString("error"))
            active = false
            assertEquals("inactive_or_not_paired", endpoint.handle("""{"op":"commit","ticket":"fake"}""").getString("error"))
        }
    }
}
