package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.app.KeyguardManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveHandoff
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import java.util.ArrayDeque

/** Short-lived, user-armed watcher. Never invokes Send, system prompts, camera, mic or share controls. */
internal class TrailLiveSwitch(private val service: AnchorA11yService) {
    private val handler = Handler(Looper.getMainLooper())
    private var session: LiveHandoff? = null
    val armed: Boolean get() = session != null
    private val tick = Runnable { runCatching { inspect() }.onFailure { cancel() } }

    fun arm(marker: String) {
        cancel()
        if (marker.isBlank()) return
        session = LiveHandoff(marker, SystemClock.elapsedRealtime())
        handler.postDelayed(tick, 450L)
    }

    fun cancel() {
        handler.removeCallbacks(tick)
        session = null
    }

    private fun inspect() {
        val request = session ?: return
        if (service.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false) return cancel()
        val root = service.rootInActiveWindow
        val pkg = root?.packageName?.toString()
        val nodes = mutableListOf<AccessibilityNodeInfo>()
        if (root != null) nodes.add(root)
        try {
            var button: AccessibilityNodeInfo? = null
            val state = if (root != null && pkg in ProtectedAppPolicy.REAL_GEMINI_INTERACTIVE_PACKAGES) {
                val hits = root.findAccessibilityNodeInfosByText(request.marker).orEmpty()
                nodes.addAll(hits)
                val marked = hits.filter { n ->
                    n.isVisibleToUser && !n.isPassword && n.packageName?.toString() == pkg &&
                        n.text?.toString()?.trimStart()?.startsWith(request.marker) == true
                }
                val draft = marked.any { it.isEditable }
                val posted = marked.any { !it.isEditable && !it.isClickable }
                val buttons = if (!draft && posted) {
                    val candidates = root.findAccessibilityNodeInfosByText("Live").orEmpty()
                    nodes.addAll(candidates)
                    candidates.filter { n ->
                        val label = n.contentDescription?.toString()?.takeIf { it.isNotBlank() }
                            ?: n.text?.toString().orEmpty()
                        n.packageName?.toString() == pkg && n.windowId == root.windowId &&
                            n.isVisibleToUser && n.isEnabled && n.isClickable && !n.isEditable &&
                            (n.className?.toString()?.endsWith("Button") == true || !n.contentDescription.isNullOrBlank()) &&
                            LiveHandoff.isLiveControl(label)
                    }
                } else {
                    emptyList()
                }
                button = buttons.singleOrNull()
                LiveHandoff.ViewState(
                    window = root.windowId,
                    draft = draft,
                    posted = posted,
                    emptyComposer = button != null && hasEmptyComposer(root, nodes),
                    liveButtons = buttons.size,
                    liveUi = AnchorA11yService.latestGeminiFullscreenLiveUi,
                )
            } else {
                null
            }
            when (request.decide(SystemClock.elapsedRealtime(), state)) {
                LiveHandoff.Action.WAIT -> handler.postDelayed(tick, 600L)
                LiveHandoff.Action.CLICK_ONCE -> {
                    cancel()
                    val clicked = button != null && button.refresh() && button.isVisibleToUser &&
                        button.isEnabled && button.isClickable && button.windowId == state?.window &&
                        LiveHandoff.isLiveControl(
                            button.contentDescription?.toString()?.takeIf { it.isNotBlank() }
                                ?: button.text?.toString().orEmpty(),
                        ) &&
                        button.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    notifyUser(if (clicked) "已请求切换，请确认 Live 是否接通" else "未能切换，请点本对话 Live 按钮")
                }
                LiveHandoff.Action.MANUAL -> {
                    cancel()
                    if (state != null) notifyUser("未确认本题 Live 入口，请在当前对话轻点 Live")
                }
                LiveHandoff.Action.STOP -> cancel()
            }
        } finally {
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < 33) nodes.forEach { runCatching { it.recycle() } }
        }
    }

    private fun notifyUser(text: String) = Toast.makeText(service, text, Toast.LENGTH_SHORT).show()

    private fun hasEmptyComposer(root: AccessibilityNodeInfo, nodes: MutableList<AccessibilityNodeInfo>): Boolean {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var edits = 0
        var visited = 0
        while (queue.isNotEmpty()) {
            if (++visited > 180) return false
            val n = queue.remove()
            if (n.isEditable && n.isVisibleToUser) {
                if (!n.isEnabled || n.isPassword || (!n.isShowingHintText && !n.text.isNullOrBlank())) return false
                edits++
            }
            if (n.childCount > 40) return false
            for (i in 0 until n.childCount) n.getChild(i)?.let { nodes.add(it); queue.add(it) }
        }
        return edits == 1
    }
}
