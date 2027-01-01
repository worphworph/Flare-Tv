package dev.dimension.flare.tv

import java.util.UUID

/** Each approval preview can be consumed once, within its own monotonic time window. */
internal class TvDiagnosticTicketStore<T>(
    private val clock: () -> Long,
    private val ttlMillis: Long = 180_000L,
    private val capacity: Int = 16,
) {
    private data class Entry<T>(val value: T, val expires: Long)
    private val entries = LinkedHashMap<String, Entry<T>>()

    @Synchronized fun issue(value: T): String {
        val now = clock()
        entries.entries.removeAll { it.value.expires <= now }
        while (entries.size >= capacity) entries.remove(entries.keys.first())
        val token = UUID.randomUUID().toString()
        entries[token] = Entry(value, now + ttlMillis)
        return token
    }

    @Synchronized fun consume(token: String): T? =
        entries.remove(token)?.takeIf { it.expires > clock() }?.value
}
