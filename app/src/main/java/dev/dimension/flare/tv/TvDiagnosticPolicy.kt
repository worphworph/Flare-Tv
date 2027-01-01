package dev.dimension.flare.tv

internal object TvDiagnosticPolicy {
    const val SESSION_MILLIS = 4 * 60 * 60 * 1000L
    const val COLD_ARM_VALID_MS = 600_000L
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
    fun parseHold(line: String): Pair<Int, Long>? {
        val fields = line.split(' ')
        if (fields.size != 3 || fields[0] != "HOLD") return null
        val key = fields[1].toIntOrNull() ?: return null
        val millis = fields[2].toLongOrNull() ?: return null
        if (key !in 19..20 || millis !in 350L..2500L) return null
        return key to millis
    }

    fun consumeColdArm(armedPid: Int, currentPid: Int, armedAt: Long, now: Long): Boolean =
        armedPid != currentPid && armedAt >= 0 && now >= armedAt && now - armedAt <= COLD_ARM_VALID_MS

    // Passive capture for the owner's physical pilot, no remote input.
    fun parseProfile(line: String): Long? {
        val fields = line.split(' ')
        if (fields.size != 2 || fields[0] != "PROFILE") return null
        return fields[1].toLongOrNull()?.takeIf { it in 1000L..20000L }
    }

    fun parseRemoteKeys(line: String): List<Int>? {
        if (!line.startsWith("KEY ")) return null
        val values = line.removePrefix("KEY ").split(',')
        if (values.isEmpty() || values.size > 8) return null
        val keys = values.map { it.toIntOrNull() ?: return null }
        if (keys.any { !navigationKey(it) }) return null
        if (keys.size > 1 && keys.any { it !in 19..22 }) return null
        return keys
    }


}
