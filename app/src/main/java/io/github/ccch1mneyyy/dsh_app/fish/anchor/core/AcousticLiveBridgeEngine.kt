package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

enum class AcousticCueKind(val code: String, val label: String) {
    MORNING_NO_PLAN("morning_no_plan", "晨间零计划催办"),
    POPUP_STALL_45S("popup_stall_45s", "弹窗发呆45秒呼救"),
    SLICE_DUE_VERIFY("slice_due_verify", "15分钟到点反刍抽查"),
    DRIFT_ESCAPE("drift_escape", "切离学习告状喊回"),
    LIVE_KEEPALIVE("live_keepalive", "伴航轻声保活"),
}

data class AcousticGateInput(
    val enabled: Boolean,
    val screenInteractive: Boolean,
    val keyguardLocked: Boolean,
    val liveHardwareOnline: Boolean,
    val headsetConnected: Boolean,
    val inPhoneCall: Boolean,
    val mediaVolumeZero: Boolean,
    val nowMs: Long,
    val lastGlobalSpeakMs: Long,
    val lastSameKindSpeakMs: Long,
    val kind: AcousticCueKind,
    val focusAnchor: String = "",
    val extraDetail: String = "",
)

data class AcousticVerdict(
    val allowSpeak: Boolean,
    val skipReason: String,
    val spokenDirective: String,
)

/**
 * V19.0 6-Gate Acoustic Live Bridge:
 * Prevents useless / infinite TTS talk when screen is off, locked, earbuds connected, Live offline, or cooling down.
 * Fires crisp structured directives ONLY when Gemini Live speaker->mic loop can genuinely hear and reply.
 */
object AcousticLiveBridgeEngine {
    const val GLOBAL_COOLDOWN_MS = 90_000L
    const val SAME_KIND_COOLDOWN_MS = 180_000L

    fun evaluate(input: AcousticGateInput): AcousticVerdict {
        if (!input.enabled) {
            return AcousticVerdict(false, "声学桥开关已关闭", "")
        }
        if (!input.screenInteractive) {
            return AcousticVerdict(false, "屏幕已熄灭：禁放防自言自语", "")
        }
        if (input.keyguardLocked) {
            return AcousticVerdict(false, "处于锁屏态：Gemini Live 不会响应", "")
        }
        if (!input.liveHardwareOnline) {
            return AcousticVerdict(false, "Gemini Live 未在实时通话态", "")
        }
        if (input.headsetConnected) {
            return AcousticVerdict(false, "耳机接入中：声学回环无法到达麦克风", "")
        }
        if (input.inPhoneCall) {
            return AcousticVerdict(false, "正常语音通话中：禁止抢通道", "")
        }
        if (input.mediaVolumeZero) {
            return AcousticVerdict(false, "媒体音量为零：声音发不出", "")
        }
        if (input.lastGlobalSpeakMs > 0L && (input.nowMs - input.lastGlobalSpeakMs) < GLOBAL_COOLDOWN_MS) {
            val left = ((GLOBAL_COOLDOWN_MS - (input.nowMs - input.lastGlobalSpeakMs) + 999L) / 1000L).toInt()
            return AcousticVerdict(false, "全局声学防循环冷却中 (${left}s)", "")
        }
        if (input.lastSameKindSpeakMs > 0L && (input.nowMs - input.lastSameKindSpeakMs) < SAME_KIND_COOLDOWN_MS) {
            val left = ((SAME_KIND_COOLDOWN_MS - (input.nowMs - input.lastSameKindSpeakMs) + 999L) / 1000L).toInt()
            return AcousticVerdict(false, "同类播报冷却中 (${left}s)", "")
        }

        val cleanAnchor = input.focusAnchor.trim().take(12).ifBlank { "当前任务" }
        val directive = when (input.kind) {
            AcousticCueKind.MORNING_NO_PLAN ->
                "小鱼汇报：今日零计划，请用两句话逼他定下第一个十分钟动作。"
            AcousticCueKind.POPUP_STALL_45S ->
                "小鱼汇报：他在弹窗前发呆卡住了，请立刻点名叫醒他选第一步。"
            AcousticCueKind.SLICE_DUE_VERIFY ->
                "小鱼汇报：十五分钟到点，请立刻追问刚学核心点防敷衍过关。"
            AcousticCueKind.DRIFT_ESCAPE ->
                "小鱼汇报：检测到切离专注，请立刻喊他回到${cleanAnchor}。"
            AcousticCueKind.LIVE_KEEPALIVE ->
                "小鱼在线汇报：正在做${cleanAnchor}，请保持随行。"
        }
        return AcousticVerdict(true, "6 闸门全绿：外放唤醒 Gemini Live", directive)
    }
}
