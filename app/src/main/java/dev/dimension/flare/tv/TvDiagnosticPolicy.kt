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

    fun requestedSnapshot(args: Array<out String>): Boolean = args.contains("--tv-snapshot")

    fun navigationKey(key: Int): Boolean = key in 19..23 || key == 4
}
