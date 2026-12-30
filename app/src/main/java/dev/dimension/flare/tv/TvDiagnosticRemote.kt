package dev.dimension.flare.tv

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
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

/** Actual app-window D-pad events; no system injection or ADB. */
internal class TvDiagnosticRemote(
    code: String,
    private val capture: () -> JSONObject?,
    private val hasVisibleWindow: () -> Boolean,
) : Closeable {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var closed = false
    private val server = TvDiagnosticTcpServer(code, handler = { handle(it).toString() })

    fun start() {
        if (Build.VERSION.SDK_INT >= 29) server.start()
    }

    private fun error(value: String) = JSONObject().put("error", value)

    private fun handle(request: String): JSONObject {
        if (request == "SNAPSHOT") return onMain { capture() } ?: error("inactive_or_no_visible_window")
        if (request.startsWith("MEASURE ")) {
            val keys = TvDiagnosticPolicy.parseRemoteKeys("KEY " + request.removePrefix("MEASURE "))
            if (keys?.size != 1 || keys[0] !in 19..22) return error("invalid_measurement")
            return measure(keys[0])
        }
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

    private fun measure(key: Int): JSONObject {
        val result = onMain {
            val window = TvDiagnosticSession.frameWindow ?: return@onMain null
            val probe = TvDiagnosticFrameProbe(window, main)
            probe.start()
            val handled = dispatchKey(key)
            if (handled == null) { probe.stop(); null } else probe to handled
        } ?: return error("inactive_or_no_focused_window")
        Thread.sleep(700L)
        return onMain {
            result.first.stop()
            JSONObject().put("handled", result.second).put("frames", result.first.result())
                .put("snapshot", capture() ?: JSONObject.NULL)
        } ?: error("inactive_or_no_visible_window")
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
        server.close()
    }
}
