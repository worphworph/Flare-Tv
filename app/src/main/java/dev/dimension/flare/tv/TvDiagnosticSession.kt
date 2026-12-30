package dev.dimension.flare.tv

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.AtomicFile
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
    var foreground = false
        private set
    var lastNavigationKey: Int? = null
        private set
    var onSnapshotRequested: (() -> Unit)? = null

    fun start(context: Context) {
        stop(context)
        startedAt = SystemClock.elapsedRealtime()
        enabled = true
        val app = context.applicationContext
        expiry = Runnable { stop(app) }.also { handler.postDelayed(it, TvDiagnosticPolicy.SESSION_MILLIS) }
        onSnapshotRequested?.invoke()
    }

    fun stop(context: Context) {
        expiry?.let(handler::removeCallbacks)
        expiry = null
        startedAt = -1
        enabled = false
        lastNavigationKey = null
        clear(context)
    }

    fun setForeground(context: Context, value: Boolean) {
        foreground = value
        if (value) onSnapshotRequested?.invoke() else clear(context)
    }

    fun active(): Boolean =
        enabled && foreground && TvDiagnosticPolicy.activeUntil(startedAt, SystemClock.elapsedRealtime())

    fun navigationKey(key: Int) {
        if (active() && TvDiagnosticPolicy.navigationKey(key)) {
            lastNavigationKey = key
            onSnapshotRequested?.invoke()
        }
    }

    fun file(context: Context): AtomicFile = AtomicFile(context.filesDir.resolve(SNAPSHOT))

    fun clear(context: Context) {
        file(context).delete()
    }
}
