package dev.dimension.flare.tv

import android.content.Context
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
    private val context: Context,
    private val capture: () -> JSONObject?,
    private val hasVisibleWindow: () -> Boolean,
) : Closeable {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var closed = false
    private val data = TvDiagnosticData { onMain { TvDiagnosticSession.paired && hasVisibleWindow() } == true }
    private val server = TvDiagnosticTcpServer(code, handler = { handle(it).toString() })

    fun start() {
        if (Build.VERSION.SDK_INT >= 29) server.start()
    }

    private fun error(value: String) = JSONObject().put("error", value)

    private fun handle(request: String): JSONObject {
        if (request == "PAIR") {
            val token = onMain { TvDiagnosticSession.pair(context) } ?: return error("pairing_unavailable")
            server.rotateCredential(token)
            return JSONObject().put("token", token)
        }
        if (request.startsWith("DATA ")) return data.handle(request.removePrefix("DATA "))
        if (request == "SNAPSHOT") return onMain { capture() } ?: error("inactive_or_no_visible_window")
        if (request == "ARM_COLD") return onMain {
            if (!TvDiagnosticSession.paired || !hasVisibleWindow()) error("inactive_or_unpaired")
            else JSONObject().put("armed", TvDiagnosticColdCapture.arm(context))
        } ?: error("inactive_or_no_visible_window")
        if (request == "CANCEL_COLD") return onMain {
            TvDiagnosticColdCapture.cancel(context)
            JSONObject().put("cancelled", true)
        } ?: error("inactive_or_no_visible_window")
        if (request == "COLD_RESULT") return onMain { TvDiagnosticColdCapture.result() }
            ?: error("inactive_or_no_visible_window")
        if (request.startsWith("PROFILE ")) {
            val millis = TvDiagnosticPolicy.parseProfile(request) ?: return error("invalid_profile_duration")
            return profile(millis)
        }
        if (request.startsWith("HOLD ")) {
            val hold = TvDiagnosticPolicy.parseHold(request) ?: return error("invalid_hold")
            return holdDirection(hold.first, hold.second)
        }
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

    private fun profile(millis: Long): JSONObject {
        val probe = onMain {
            val window = TvDiagnosticSession.frameWindow ?: return@onMain null
            if (!hasVisibleWindow()) return@onMain null
            TvDiagnosticFrameProbe(window, main, millis + 300L).also { it.start() }
        } ?: return error("inactive_or_no_visible_window")
        Thread.sleep(millis)
        return onMain {
            probe.stop()
            JSONObject().put("frames", probe.result())
        } ?: error("inactive_or_no_visible_window")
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

    private fun holdDirection(key: Int, millis: Long): JSONObject {
        val downTime = SystemClock.uptimeMillis()
        val probe = onMain {
            val window = TvDiagnosticSession.frameWindow ?: return@onMain null
            val p = TvDiagnosticFrameProbe(window, main, millis + 500L)
            p.start()
            if (dispatchPart(key, KeyEvent.ACTION_DOWN, downTime, 0) == null) { p.stop(); null } else p
        } ?: return error("inactive_or_no_focused_window")
        var repeats = 0
        var released = false
        try {
            Thread.sleep(minOf(400L, millis))
            while (SystemClock.uptimeMillis() - downTime < millis) {
                val repeat = onMain { dispatchPart(key, KeyEvent.ACTION_DOWN, downTime, repeats + 1) }
                if (repeat == null) break
                repeats++
                Thread.sleep(minOf(100L, (millis - (SystemClock.uptimeMillis() - downTime)).coerceAtLeast(1L)))
            }
        } finally {
            released = onMain { dispatchPart(key, KeyEvent.ACTION_UP, downTime, 0) } != null
        }
        Thread.sleep(180L)
        return onMain {
            probe.stop()
            JSONObject().put("released", released).put("repeatEvents", repeats)
                .put("frames", probe.result()).put("snapshot", capture() ?: JSONObject.NULL)
        } ?: error("inactive_or_no_visible_window")
    }

    private fun dispatchKey(key: Int): Boolean? {
        val now = SystemClock.uptimeMillis()
        val down = dispatchPart(key, KeyEvent.ACTION_DOWN, now, 0) ?: return null
        val up = dispatchPart(key, KeyEvent.ACTION_UP, now, 0) ?: return down
        return down || up
    }

    private fun dispatchPart(key: Int, action: Int, downTime: Long, repeatCount: Int): Boolean? {
        if (closed || !TvDiagnosticSession.active() || !TvDiagnosticPolicy.navigationKey(key)) return null
        if (Build.VERSION.SDK_INT < 29 || !hasVisibleWindow()) return null
        // The actual focused app window receives both down and up; no coordinate clicks.
        val window = WindowInspector.getGlobalWindowViews().singleOrNull {
            it.isAttachedToWindow && it.isShown && it.hasWindowFocus()
        } ?: return null
        val event = KeyEvent(
            downTime, SystemClock.uptimeMillis(), action, key, repeatCount, 0,
            KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_DPAD,
        )
        if (action == KeyEvent.ACTION_DOWN) TvDiagnosticSession.navigationKey(key)
        return window.dispatchKeyEvent(event)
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
        data.close()
        server.close()
    }
}
