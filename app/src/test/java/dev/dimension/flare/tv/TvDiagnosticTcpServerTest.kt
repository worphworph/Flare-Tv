package dev.dimension.flare.tv

import java.net.InetAddress
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TvDiagnosticTcpServerTest {
    @Test fun authenticatedLoopbackRoundTripAndWrongCodeDoesNotDispatch() {
        val bound = CountDownLatch(1)
        val port = AtomicInteger()
        val dispatches = AtomicInteger()
        TvDiagnosticTcpServer("01234567", 0, { port.set(it); bound.countDown() }) {
            dispatches.incrementAndGet()
            it
        }.use { server ->
            server.start()
            assertTrue(bound.await(3, TimeUnit.SECONDS))
            fun request(line: String): String? = Socket(InetAddress.getByName("127.0.0.1"), port.get()).use {
                it.soTimeout = 2000
                it.getOutputStream().write((line + "\n").toByteArray())
                it.getInputStream().bufferedReader().readLine()
            }
            assertEquals("""{"error":"unauthorized"}""", request("AUTH 99999999 KEY 20"))
            assertEquals("""{"error":"unauthorized"}""", request("KEY 20"))
            assertEquals(0, dispatches.get())
            assertEquals("SNAPSHOT", request("AUTH 01234567 SNAPSHOT"))
            assertEquals("KEY 19,20,22", request("AUTH 01234567 KEY 19,20,22"))
            assertEquals(2, dispatches.get())
            val token = "ab".repeat(32)
            server.rotateCredential(token)
            assertEquals("""{"error":"unauthorized"}""", request("AUTH 01234567 SNAPSHOT"))
            assertEquals("KEY 19,20,22", request("AUTH $token KEY 19,20,22"))
            assertEquals(3, dispatches.get())
            val data = "DATA " + "x".repeat(250)
            assertEquals(data, request("AUTH $token $data"))
            assertEquals(4, dispatches.get())
            assertEquals(null, request("AUTH $token KEY " + "2".repeat(250)))
            assertEquals(4, dispatches.get())
        }
    }
}
