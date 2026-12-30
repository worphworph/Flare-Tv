package dev.dimension.flare.tv

internal object TvDiagnosticPolicy {
    const val SESSION_MILLIS = 4 * 60 * 60 * 1000L
    const val MAX_NODES = 350
    const val MAX_LABEL_LENGTH = 600
    const val MAX_DEPTH = 32

    fun activeUntil(startedAt: Long, now: Long): Boolean =
        startedAt >= 0 && now >= startedAt && now - startedAt < SESSION_MILLIS

    fun includeNode(password: Boolean, editable: Boolean, className: CharSequence?): Boolean =
        !password && !editable && className?.toString() != "android.webkit.WebView"

    fun label(value: CharSequence?): String =
        value?.toString()?.take(MAX_LABEL_LENGTH).orEmpty()

    fun navigationKey(key: Int): Boolean = key in 19..23 || key == 4

    // Single activation/back or a short sequence of strictly directional keys.
    fun parseRemoteKeys(line: String): List<Int>? {
        if (!line.startsWith("KEY ")) return null
        val values = line.removePrefix("KEY ").split(',')
        if (values.isEmpty() || values.size > 8) return null
        val keys = values.map { it.toIntOrNull() ?: return null }
        if (keys.any { !navigationKey(it) }) return null
        if (keys.size > 1 && keys.any { it !in 19..22 }) return null
        return keys
    }

    fun allowedPeer(peerUid: Int, termuxUid: Int): Boolean =
        termuxUid >= 10000 && peerUid == termuxUid
}
