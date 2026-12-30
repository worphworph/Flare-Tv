package dev.dimension.flare.tv

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.AtomicFile
import android.view.Window
import java.security.SecureRandom
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

internal object TvDiagnosticSession {
    private const val SNAPSHOT = "tv-diagnostic.json"
    private var startedAt = -1L
    private val handler = Handler(Looper.getMainLooper())
    private var expiry: Runnable? = null
    var enabled by mutableStateOf(false)
        private set
    var pairingCode by mutableStateOf<String?>(null)
        private set
    var frameWindow: Window? = null
        private set
    fun attachFrameWindow(window: Window?) { frameWindow = window }
    var foreground = false
        private set
    var lastNavigationKey: Int? = null
        private set
    var onSessionChanged: (() -> Unit)? = null

    fun start(context: Context) {
        stop(context)
        startedAt = SystemClock.elapsedRealtime()
        pairingCode = SecureRandom().nextInt(100_000_000).toString().padStart(8, '0')
        enabled = true
        val app = context.applicationContext
        expiry = Runnable { stop(app) }.also { handler.postDelayed(it, TvDiagnosticPolicy.SESSION_MILLIS) }
        onSessionChanged?.invoke()
    }

    fun stop(context: Context) {
        expiry?.let(handler::removeCallbacks)
        expiry = null
        startedAt = -1
        enabled = false
        pairingCode = null
        lastNavigationKey = null
        clear(context)
        onSessionChanged?.invoke()
    }

    fun setForeground(context: Context, value: Boolean) {
        foreground = value
        if (!value) clear(context)
    }

    fun active(): Boolean =
        enabled && foreground && TvDiagnosticPolicy.activeUntil(startedAt, SystemClock.elapsedRealtime())

    fun navigationKey(key: Int) {
        if (active() && TvDiagnosticPolicy.navigationKey(key)) {
            lastNavigationKey = key
        }
    }

    fun file(context: Context): AtomicFile = AtomicFile(context.filesDir.resolve(SNAPSHOT))

    fun clear(context: Context) {
        file(context).delete()
    }
}
