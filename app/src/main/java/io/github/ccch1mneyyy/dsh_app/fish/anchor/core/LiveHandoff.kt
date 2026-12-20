package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/** One explicit request, one marked draft, at most one semantic Live click. Never sends a message. */
class LiveHandoff(val marker: String, private val armedAt: Long) {
    enum class Action { WAIT, CLICK_ONCE, MANUAL, STOP }

    data class ViewState(
        val window: Int,
        val draft: Boolean = false,
        val posted: Boolean = false,
        val emptyComposer: Boolean = false,
        val liveButtons: Int = 0,
        val liveUi: Boolean = false,
    )

    private var draftWindow: Int? = null
    private var readyAt: Long? = null
    private var finished = false

    fun decide(now: Long, state: ViewState?): Action {
        if (finished) return Action.STOP
        if (now < armedAt || now - armedAt >= WINDOW_MS) return finish(Action.MANUAL)
        if (state == null) return if (draftWindow == null && now - armedAt < 6_000L) Action.WAIT else finish(Action.STOP)
        if (state.liveUi) return finish(Action.STOP)
        if (draftWindow != null && draftWindow != state.window) return finish(Action.STOP)
        if (state.draft && !state.posted) draftWindow = state.window
        if (draftWindow != null && !state.draft && state.posted && state.liveButtons > 1) return finish(Action.MANUAL)
        if (draftWindow == null || state.draft || !state.posted || !state.emptyComposer) {
            readyAt = null
            return Action.WAIT
        }
        if (state.liveButtons == 0) {
            readyAt = null
            return Action.WAIT
        }
        val previous = readyAt
        if (previous == null) readyAt = now
        if (previous == null || now - previous < 350L) return Action.WAIT
        return finish(Action.CLICK_ONCE)
    }

    private fun finish(action: Action): Action {
        finished = true
        return action
    }

    companion object {
        const val WINDOW_MS = 45_000L
        private val allowed = setOf(
            "live",
            "gemini live",
            "start live",
            "start gemini live",
            "talk live with gemini",
            "go live",
            "开始 live",
            "开启 live",
            "开始 gemini live",
            "与 gemini 实时对话",
            "与 gemini live 对话",
        )

        fun isLiveControl(label: String): Boolean = label.trim().lowercase() in allowed
    }
}

/** Count foreground transitions only. */
internal class GeminiConnectionEntry {
    private var inGroup = false

    fun enter(pkg: String, helpers: Set<String>, alreadyLive: Boolean): Boolean {
        val now = ProtectedAppPolicy.isGeminiOrHelperPackage(pkg, helpers)
        val start = now && !inGroup && !alreadyLive
        inGroup = now
        return start
    }
}
