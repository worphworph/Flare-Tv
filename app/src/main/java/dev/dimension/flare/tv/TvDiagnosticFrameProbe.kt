package dev.dimension.flare.tv

import android.os.Handler
import android.view.FrameMetrics
import android.view.Window
import org.json.JSONObject

/** Bounded render timing for a single explicitly requested directional test. */
internal class TvDiagnosticFrameProbe(private val window: Window, private val main: Handler, private val expiryMs: Long = 900L) {
    private val samples = ArrayList<Double>(60)
    private val timestamps = ArrayList<Pair<Long, Long>>(60)
    private val work = TvDiagnosticWorkCapture()
    private val phases = linkedMapOf(
        "layoutMeasure" to FrameMetrics.LAYOUT_MEASURE_DURATION,
        "draw" to FrameMetrics.DRAW_DURATION,
        "sync" to FrameMetrics.SYNC_DURATION,
        "commandIssue" to FrameMetrics.COMMAND_ISSUE_DURATION,
        "swap" to FrameMetrics.SWAP_BUFFERS_DURATION,
        "unknownDelay" to FrameMetrics.UNKNOWN_DELAY_DURATION,
        "animation" to FrameMetrics.ANIMATION_DURATION,
        "input" to FrameMetrics.INPUT_HANDLING_DURATION,
    )
    private val phaseSamples = phases.keys.associateWith { ArrayList<Double>() }
    private var dropped = 0
    private var running = false
    private val refreshHz = window.decorView.display?.refreshRate?.toDouble()?.takeIf { it > 0 } ?: 60.0
    private val budgetMs = 1000.0 / refreshHz
    private val listener = Window.OnFrameMetricsAvailableListener { _, metrics, dropCount ->
        if (running) {
            val time = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
            if (time >= 0L && samples.size < 1800) {
                samples.add(time / 1_000_000.0)
                val start = metrics.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP)
                if (start > 0) timestamps.add(start to time)
                phases.forEach { (name, metric) ->
                    val value = metrics.getMetric(metric)
                    if (value >= 0) phaseSamples.getValue(name).add(value / 1_000_000.0)
                }
            }
            dropped += dropCount
        }
    }
    private val expiry = Runnable { stop() }

    fun start() {
        if (running) return
        window.addOnFrameMetricsAvailableListener(listener, main)
        running = true
        work.start()
        // Always remove the listener, even if the session stops or client disconnects.
        main.postDelayed(expiry, expiryMs)
    }

    fun stop() {
        if (!running) return
        running = false
        work.stop()
        main.removeCallbacks(expiry)
        runCatching { window.removeOnFrameMetricsAvailableListener(listener) }
    }

    fun result(): JSONObject = JSONObject()
        .put("refreshHz", refreshHz)
        .put("budgetMs", budgetMs)
        .put("samples", samples.size)
        .put("overBudget", samples.count { it > budgetMs })
        .put("maxMs", samples.maxOrNull() ?: JSONObject.NULL)
        .put("droppedMetricCallbacks", dropped)
        .put("work", work.result(timestamps, budgetMs))
        .put("phases", JSONObject().also { result ->
            phaseSamples.forEach { (name, values) ->
                if (values.isNotEmpty()) {
                    val ordered = values.sorted()
                    result.put(name, JSONObject()
                        .put("meanMs", values.average())
                        .put("p95Ms", ordered[((ordered.size - 1) * 0.95).toInt()])
                        .put("maxMs", ordered.last()))
                }
            }
        })
}
