package dev.dimension.flare.tv

import android.os.Looper
import dev.dimension.flare.common.TvWorkProbe
import org.json.JSONArray
import org.json.JSONObject

/** Bounded opt-in capture, no post text, keys, URLs or account data. */
internal class TvDiagnosticWorkCapture {
    private data class Event(val stage: String, val beginNs: Long, val endNs: Long, val main: Boolean)
    private val events = ArrayList<Event>(1024)
    private var dropped = 0
    private val listener: (String, Long) -> Unit = { stage, duration ->
        val now = System.nanoTime()
        synchronized(events) {
            if (events.size < 8192) events.add(Event(stage, now - duration, now, Looper.myLooper() == Looper.getMainLooper()))
            else dropped++
        }
    }

    fun start() { TvWorkProbe.start(listener) }
    fun stop() { TvWorkProbe.stop(listener) }

    fun result(frames: List<Pair<Long, Long>>, budgetMs: Double): JSONObject {
        val snapshot = synchronized(events) { events.toList() }
        val stages = JSONObject()
        snapshot.groupBy { it.stage + if (it.main) ".main" else ".worker" }.forEach { (stage, samples) ->
            val intervals = samples.map { (it.endNs - it.beginNs) / 1_000_000.0 }.sorted()
            stages.put(stage, JSONObject()
                .put("count", intervals.size).put("totalMs", intervals.sum())
                .put("p95Ms", intervals[((intervals.size - 1) * .95).toInt()])
                .put("maxMs", intervals.last()))
        }
        val worst = JSONArray()
        frames.filter { it.second / 1_000_000.0 > budgetMs }.sortedByDescending { it.second }.take(15).forEach { (start, duration) ->
            val finish = start + duration
            val overlapping = JSONObject()
            snapshot.filter { it.endNs > start && it.beginNs < finish }.groupBy {
                it.stage + if (it.main) ".main" else ".worker"
            }.forEach { (stage, work) ->
                val ns = work.sumOf { minOf(it.endNs, finish) - maxOf(it.beginNs, start) }
                overlapping.put(stage, ns / 1_000_000.0)
            }
            worst.put(JSONObject().put("frameMs", duration / 1_000_000.0).put("overlapMs", overlapping))
        }
        return JSONObject().put("events", snapshot.size).put("droppedEvents", dropped)
            .put("stages", stages).put("worstFrames", worst)
            .put("note", "Nested intervals overlap; wall timings include suspension and do not measure CPU time.")
    }
}
