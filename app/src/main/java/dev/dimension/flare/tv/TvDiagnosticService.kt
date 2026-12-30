package dev.dimension.flare.tv

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.io.FileDescriptor
import java.io.PrintWriter
import org.json.JSONArray
import org.json.JSONObject

/**
 * Explicitly enabled, app-scoped debugging only. Loopback only, no event history
 * or input text. The visible tree is captured on demand and never written to disk.
 */
class TvDiagnosticService : AccessibilityService() {
    private var remote: TvDiagnosticRemote? = null

    private fun updateRemote() {
        remote?.close()
        remote = null
        val code = TvDiagnosticSession.credential()
        if (TvDiagnosticSession.enabled && code != null) {
            remote = TvDiagnosticRemote(code, applicationContext, ::captureVisibleTree, ::hasVisibleWindow).also { it.start() }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        val info = serviceInfo ?: return
        info.packageNames = arrayOf(packageName)
        serviceInfo = info
        TvDiagnosticSession.onSessionChanged = ::updateRemote
        updateRemote()
    }

    // Capture only on explicit request, not on every scroll/focus event.
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() {
        remote?.close()
        remote = null
        TvDiagnosticSession.clear(this)
    }

    override fun onDestroy() {
        remote?.close()
        remote = null
        TvDiagnosticSession.onSessionChanged = null
        TvDiagnosticSession.clear(this)
        super.onDestroy()
    }

    // Ordinary Android service dumps contain no visible posts or controls.
    override fun dump(fd: FileDescriptor, writer: PrintWriter, args: Array<out String>) {
        writer.println("Flare TV diagnostics: " + if (TvDiagnosticSession.active()) "active" else "inactive")
    }

    private fun hasVisibleWindow(): Boolean {
        if (!TvDiagnosticSession.active()) return false
        val root = rootInActiveWindow ?: return false
        return try { root.packageName?.toString() == packageName } finally { recycle(root) }
    }

    private fun captureVisibleTree(): JSONObject? {
        if (!TvDiagnosticSession.active()) return null
        val root = rootInActiveWindow ?: return null
        try {
            if (root.packageName?.toString() != packageName) return null
            val nodes = JSONArray()
            append(root, nodes, 0, -1, intArrayOf(0))
            if (!TvDiagnosticSession.active()) return null
            return JSONObject()
                .put("schema", 2)
                .put("package", packageName)
                .put("capturedAtElapsedMs", SystemClock.elapsedRealtime())
                .put("capturedAtUnixMs", System.currentTimeMillis())
                .put("lastNavigationKey", TvDiagnosticSession.lastNavigationKey ?: JSONObject.NULL)
                .put("nodes", nodes)
        } catch (_: RuntimeException) {
            return null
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
                    .put("text", TvDiagnosticPolicy.label(node.text).let(::redactCode))
                    .put("description", TvDiagnosticPolicy.label(node.contentDescription).let(::redactCode))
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

    private fun redactCode(value: String): String = TvDiagnosticSession.pairingCode?.let { value.replace(it, "[code]") } ?: value

    @Suppress("DEPRECATION")
    private fun recycle(node: AccessibilityNodeInfo) {
        node.recycle()
    }
}
