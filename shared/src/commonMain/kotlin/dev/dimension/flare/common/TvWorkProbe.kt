@file:OptIn(kotlin.concurrent.atomics.ExperimentalAtomicApi::class)

package dev.dimension.flare.common

import kotlin.concurrent.atomics.AtomicReference
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** Opt-in, content-free timings. No allocations or timestamps when no capture is active. */
public object TvWorkProbe {
    private val sink = AtomicReference<((String, Long) -> Unit)?>(null)

    public class Mark internal constructor(
        internal val sink: (String, Long) -> Unit,
        internal val time: TimeMark,
    )

    public fun start(callback: (String, Long) -> Unit): Boolean = sink.compareAndSet(null, callback)
    public fun stop(callback: (String, Long) -> Unit) { sink.compareAndSet(callback, null) }

    public fun begin(): Mark? = sink.load()?.let { Mark(it, TimeSource.Monotonic.markNow()) }

    public fun end(stage: String, mark: Mark?) {
        if (mark != null && sink.load() === mark.sink) {
            mark.sink(stage, mark.time.elapsedNow().inWholeNanoseconds)
        }
    }

    public inline fun <T> measure(stage: String, block: () -> T): T {
        val mark = begin()
        return try { block() } finally { end(stage, mark) }
    }
}
