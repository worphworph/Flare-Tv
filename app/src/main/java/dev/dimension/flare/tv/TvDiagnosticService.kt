package dev.dimension.flare.tv

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.io.FileDescriptor
import java.io.PrintWriter
import org.json.JSONArray
import org.json.JSONObject

/**
 * Explicitly enabled, app-scoped debugging only. No networking, event history or
 * input text. Only the latest visible tree is kept in app-private storage.
 */
class TvDiagnosticService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private val capture = Runnable { captureVisibleTree() }

    override fun onServiceConnected() {
        super.onServiceConnected()
        val info = serviceInfo ?: return
        info.packageNames = arrayOf(packageName)
        serviceInfo = info
        TvDiagnosticSession.onSnapshotRequested = ::scheduleCapture
        scheduleCapture()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.packageName?.toString() == packageName) scheduleCapture()
    }

    override fun onInterrupt() {
        handler.removeCallbacks(capture)
        TvDiagnosticSession.clear(this)
    }

    override fun onDestroy() {
        handler.removeCallbacks(capture)
        TvDiagnosticSession.onSnapshotRequested = null
        TvDiagnosticSession.clear(this)
        super.onDestroy()
    }

    // Android ActivityManager exposes this only to callers holding DUMP, such as ADB shell.
    // Unlike run-as, it works on Shield's nonstandard /mnt ownership.
    // Never include personal content in ordinary service dumps.
    override fun dump(fd: FileDescriptor, writer: PrintWriter, args: Array<out String>) {
        if (!TvDiagnosticPolicy.requestedSnapshot(args)) {
            writer.println("Flare TV diagnostics: " + if (TvDiagnosticSession.active()) "active" else "inactive")
            return
        }
        if (!TvDiagnosticSession.active()) {
            writer.println("FLARE_TV_ERROR inactive session")
            return
        }
        captureVisibleTree()
        if (!TvDiagnosticSession.active()) {
            writer.println("FLARE_TV_ERROR inactive session")
            return
        }
        try {
            val snapshot = TvDiagnosticSession.file(this).openRead().bufferedReader().use { it.readText() }
            writer.println("FLARE_TV_SNAPSHOT " + snapshot)
        } catch (_: java.io.IOException) {
            writer.println("FLARE_TV_ERROR no visible snapshot")
        }
    }

    private fun scheduleCapture() {
        if (!TvDiagnosticSession.active()) return
        handler.removeCallbacks(capture)
        handler.postDelayed(capture, 100L)
    }

    private fun captureVisibleTree() {
        if (!TvDiagnosticSession.active()) {
            TvDiagnosticSession.clear(this)
            return
        }
        val root = rootInActiveWindow ?: run {
            TvDiagnosticSession.clear(this)
            return
        }
        try {
            if (root.packageName?.toString() != packageName) {
                TvDiagnosticSession.clear(this)
                return
            }
            val nodes = JSONArray()
            append(root, nodes, 0, -1, intArrayOf(0))
            if (!TvDiagnosticSession.active()) return
            val snapshot = JSONObject()
                .put("schema", 1)
                .put("package", packageName)
                .put("capturedAtElapsedMs", SystemClock.elapsedRealtime())
                .put("capturedAtUnixMs", System.currentTimeMillis())
                .put("lastNavigationKey", TvDiagnosticSession.lastNavigationKey ?: JSONObject.NULL)
                .put("nodes", nodes)
            val file = TvDiagnosticSession.file(this)
            val output = file.startWrite()
            try {
                output.write(snapshot.toString().toByteArray(Charsets.UTF_8))
                file.finishWrite(output)
            } catch (_: java.io.IOException) {
                file.failWrite(output)
            }
        } catch (_: RuntimeException) {
            TvDiagnosticSession.clear(this)
        } catch (_: java.io.IOException) {
            TvDiagnosticSession.clear(this)
        } finally {
            recycle(root)
        }
    }

    private fun append(node: AccessibilityNodeInfo, nodes: JSONArray, depth: Int, parent: Int, visited: IntArray) {
        if (++visited[0] > TvDiagnosticPolicy.MAX_NODES * 3) return
        if (depth > TvDiagnosticPolicy.MAX_DEPTH || nodes.length() >= TvDiagnosticPolicy.MAX_NODES) return
        if (node.packageName?.toString() != packageName ||
            !TvDiagnosticPolicy.includeNode(node.isPassword, node.isEditable, node.className)
        ) return
        var nextParent = parent
        if (node.isVisibleToUser) {
            val bounds = Rect().also(node::getBoundsInScreen)
            nextParent = nodes.length()
            nodes.put(
                JSONObject()
                    .put("parent", parent)
                    .put("depth", depth)
                    .put("role", TvDiagnosticPolicy.label(node.className))
                    .put("id", TvDiagnosticPolicy.label(node.viewIdResourceName))
                    .put("text", TvDiagnosticPolicy.label(node.text))
                    .put("description", TvDiagnosticPolicy.label(node.contentDescription))
                    .put("bounds", JSONArray(listOf(bounds.left, bounds.top, bounds.right, bounds.bottom)))
                    .put("focused", node.isFocused)
                    .put("accessibilityFocused", node.isAccessibilityFocused)
                    .put("focusable", node.isFocusable)
                    .put("clickable", node.isClickable)
                    .put("scrollable", node.isScrollable)
                    .put("selected", node.isSelected)
                    .put("enabled", node.isEnabled),
            )
        }
        for (index in 0 until node.childCount) {
            if (nodes.length() >= TvDiagnosticPolicy.MAX_NODES || visited[0] >= TvDiagnosticPolicy.MAX_NODES * 3) break
            val child = node.getChild(index) ?: continue
            try {
                append(child, nodes, depth + 1, nextParent, visited)
            } finally {
                recycle(child)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun recycle(node: AccessibilityNodeInfo) {
        node.recycle()
    }
}
