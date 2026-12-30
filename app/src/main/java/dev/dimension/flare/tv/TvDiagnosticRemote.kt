package dev.dimension.flare.tv

import android.content.Context
import android.net.LocalServerSocket
import android.net.LocalSocket
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.inspector.WindowInspector
import org.json.JSONObject
import java.io.Closeable
import java.io.InputStream
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

/**
 * Local, kernel-authenticated Termux connection. No TCP listener, ADB, gestures,
 * accessibility clicks, or external input injection. Only the app's active window.
 */
internal class TvDiagnosticRemote(
    private val context: Context,
    private val capture: () -> JSONObject?,
    private val hasVisibleWindow: () -> Boolean,
) : Closeable {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var closed = false
    @Volatile private var listener: LocalServerSocket? = null
    @Volatile private var client: LocalSocket? = null

    fun start() {
        val uid = runCatching { context.packageManager.getPackageUid("com.termux", 0) }.getOrDefault(-1)
        if (uid < 10000 || Build.VERSION.SDK_INT < 29) return
        Thread({
            try {
                val server = LocalServerSocket("dev.dimension.flare.tv.diagnostics")
                listener = server
                if (closed) { server.close(); return@Thread }
                server.use {
                    while (!closed) {
                        val socket = server.accept()
                        client = socket
                        try {
                            socket.use connection@{
                                if (closed || !TvDiagnosticPolicy.allowedPeer(socket.peerCredentials.uid, uid)) return@connection
                                socket.soTimeout = 1500
                                val request = readLine(socket.inputStream) ?: return@connection
                                val result = handle(request)
                                socket.outputStream.write((result.toString() + "\n").toByteArray(Charsets.UTF_8))
                                socket.outputStream.flush()
                            }
                        } catch (_: Exception) {
                            // A disconnected or malformed client cannot trigger a replay.
                        } finally {
                            client = null
                        }
                    }
                }
            } catch (_: Exception) {
                // No fallback to unprotected sockets or privileged input.
            }
        }, "flare-tv-diagnostics").apply { isDaemon = true; start() }
    }

    private fun readLine(input: InputStream): String? {
        val result = StringBuilder()
        repeat(80) {
            val b = input.read()
            if (b < 0) return null
            if (b == 10) return result.toString()
            if (b !in 32..126) return null
            result.append(b.toChar())
        }
        return null
    }

    private fun error(value: String) = JSONObject().put("error", value)

    private fun handle(request: String): JSONObject {
        if (request == "SNAPSHOT") return onMain { capture() } ?: error("inactive_or_no_visible_window")
        val keys = TvDiagnosticPolicy.parseRemoteKeys(request) ?: return error("invalid_request")
        val effects = org.json.JSONArray()
        for (key in keys) {
            val handled = onMain { dispatchKey(key) } ?: return error("inactive_or_no_focused_window").put("sent", effects.length())
            effects.put(JSONObject().put("key", key).put("handled", handled))
            // Separate events by a frame interval and let navigation/scroll settle.
            Thread.sleep(125L)
        }
        return JSONObject().put("keys", effects).put("snapshot", onMain { capture() } ?: JSONObject.NULL)
    }

    private fun dispatchKey(key: Int): Boolean? {
        if (closed || !TvDiagnosticSession.active() || !TvDiagnosticPolicy.navigationKey(key)) return null
        if (Build.VERSION.SDK_INT < 29 || !hasVisibleWindow()) return null
        // WindowInspector includes this process's actual dialog and popup roots.
        // Never select a view by geometry or invoke AccessibilityNodeInfo actions.
        val window = WindowInspector.getGlobalWindowViews().singleOrNull {
            it.isAttachedToWindow && it.isShown && it.hasWindowFocus()
        } ?: return null
        val now = SystemClock.uptimeMillis()
        fun event(action: Int) = KeyEvent(
            now, SystemClock.uptimeMillis(), action, key, 0, 0,
            KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_DPAD,
        )
        TvDiagnosticSession.navigationKey(key)
        val down = window.dispatchKeyEvent(event(KeyEvent.ACTION_DOWN))
        val up = window.dispatchKeyEvent(event(KeyEvent.ACTION_UP))
        return down || up
    }

    private fun <T> onMain(block: () -> T?): T? {
        if (closed) return null
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return if (!closed && TvDiagnosticSession.active()) block() else null
        }
        val task = FutureTask<T?> { if (!closed && TvDiagnosticSession.active()) block() else null }
        if (!main.post(task)) return null
        return try { task.get(2, TimeUnit.SECONDS) }
        catch (_: Exception) { task.cancel(false); null }
    }

    override fun close() {
        closed = true
        runCatching { client?.close() }
        runCatching { listener?.close() }
    }
}
