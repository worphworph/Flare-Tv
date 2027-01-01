package dev.dimension.flare.tv

import java.io.Closeable
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest

/**
 * A session-scoped TCP transport, bound exclusively to 127.0.0.1.
 * No LAN listener, file export, or changes to Android permissions.
 * An initial eight-digit code or the paired client token is required for each request. Five failed
 * attempts close the listener until the owner deliberately starts another session.
 */
internal class TvDiagnosticTcpServer(
    code: String,
    private val port: Int = 38471,
    private val onListening: (Int) -> Unit = {},
    private val handler: (String) -> String,
) : Closeable {
    @Volatile private var credential = code
    fun rotateCredential(token: String) { credential = token }
    @Volatile private var closed = false
    @Volatile private var listener: ServerSocket? = null
    @Volatile private var client: Socket? = null
    private var failed = 0

    fun start() {
        Thread({
            try {
                val server = ServerSocket().apply { reuseAddress = true }
                listener = server
                if (closed) { server.close(); return@Thread }
                server.use {
                    server.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 2)
                    onListening(server.localPort)
                    while (!closed && failed < 5) {
                        val socket = server.accept()
                        client = socket
                        try {
                            socket.use connection@ {
                                if (closed || !socket.inetAddress.isLoopbackAddress) return@connection
                                socket.soTimeout = 2000
                                val line = readLine(socket.getInputStream()) ?: return@connection
                                val parts = line.split(' ', limit = 3)
                                val authorized = parts.size == 3 && parts[0] == "AUTH" &&
                                    MessageDigest.isEqual(credential.toByteArray(Charsets.US_ASCII), parts[1].toByteArray(Charsets.US_ASCII))
                                val response = if (authorized && !closed) {
                                    handler(parts[2])
                                } else {
                                    failed++
                                    """{"error":"unauthorized"}"""
                                }
                                socket.getOutputStream().write((response + "\n").toByteArray(Charsets.UTF_8))
                                socket.getOutputStream().flush()
                            }
                        } catch (_: Exception) {
                            // Do not retry a disconnected/uncertain input operation.
                        } finally {
                            client = null
                        }
                    }
                }
            } catch (_: Exception) {
                // A bind failure must not create a different, less restricted listener.
            }
        }, "flare-tv-diagnostic-local").apply { isDaemon = true; start() }
    }

    private fun readLine(input: InputStream): String? {
        val result = StringBuilder()
        repeat(8192) {
            val ch = input.read()
            if (ch < 0) return null
            if (ch == 10) return result.toString()
            if (ch !in 32..126) return null
            result.append(ch.toChar())
            // Only structured DATA requests use the expanded line limit.
            if (result.length == 101 && !result.matches(Regex("^AUTH [0-9a-f]{64} DATA .*$"))) return null
        }
        return null
    }

    override fun close() {
        closed = true
        runCatching { client?.close() }
        runCatching { listener?.close() }
    }
}
