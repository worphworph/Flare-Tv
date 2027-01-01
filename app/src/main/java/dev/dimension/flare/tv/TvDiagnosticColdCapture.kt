package dev.dimension.flare.tv

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.AtomicFile
import android.view.Window
import org.json.JSONObject

/** Explicitly armed, single-use capture, independent of socket startup latency.
 * Only the next new process within ten minutes may capture; no service or polling.
 * Results are content-free and retained only in that process until the paired client reads them.
 */
internal object TvDiagnosticColdCapture {
    private const val WINDOW_MS = 30_000L
    private val main = Handler(Looper.getMainLooper())
    private var probe: TvDiagnosticFrameProbe? = null
    private var running = false
    private var processAgeAtCaptureMs = 0L
    private val finish = Runnable { stop() }

    private fun file(context: Context) = AtomicFile(context.noBackupFilesDir.resolve("tv-cold-profile-arm"))

    fun arm(context: Context): Boolean {
        val target = file(context)
        val out = runCatching { target.startWrite() }.getOrNull() ?: return false
        return try {
            out.write("${Process.myPid()} ${SystemClock.elapsedRealtime()}".encodeToByteArray())
            target.finishWrite(out)
            true
        } catch (_: Exception) {
            target.failWrite(out)
            false
        }
    }

    fun cancel(context: Context) {
        file(context).delete()
        stop()
        probe = null
    }

    fun onLaunch(context: Context, window: Window) {
        val target = file(context)
        val fields = runCatching { target.readFully().decodeToString().split(' ') }.getOrNull() ?: return
        val pid = fields.getOrNull(0)?.toIntOrNull()
        val armed = fields.getOrNull(1)?.toLongOrNull()
        val now = SystemClock.elapsedRealtime()
        if (pid == null || armed == null || now < armed || now - armed > TvDiagnosticPolicy.COLD_ARM_VALID_MS) {
            target.delete()
            return
        }
        if (!TvDiagnosticPolicy.consumeColdArm(pid, Process.myPid(), armed, now)) return
        target.delete()
        if (probe != null) return
        processAgeAtCaptureMs = (now - Process.getStartElapsedRealtime()).coerceAtLeast(0L)
        probe = TvDiagnosticFrameProbe(window, main, WINDOW_MS + 500L).also { it.start() }
        running = true
        main.postDelayed(finish, WINDOW_MS)
    }

    fun stop() {
        if (!running) return
        running = false
        main.removeCallbacks(finish)
        probe?.stop()
    }

    fun result(): JSONObject {
        if (running) return JSONObject().put("status", "recording")
        val completed = probe ?: return JSONObject().put("status", "no_capture")
        val data = completed.result()
        probe = null
        return JSONObject().put("status", "complete").put("processAgeAtCaptureMs", processAgeAtCaptureMs)
            .put("frames", data)
    }
}
