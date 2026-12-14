package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import kotlin.math.abs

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
    val indoorOnly: Boolean = false,
    val wifiConnected: Boolean = true,
    val variantSeed: Int = 0,
)

data class AcousticVerdict(
    val allowSpeak: Boolean,
    val skipReason: String,
    val spokenDirective: String,
    val skipCode: String = "",
)

/**
 * V20.0 -> V21.1 Contextual Acoustic Live Bridge:
 * - Fixes the V19 `MODE_IN_COMMUNICATION` false-block bug and supports optional Indoor Wi-Fi gate.
 * - Uses crisp 3-char AEC wake prefix `"滴，系统播报："` + randomized contextual templates tied to live activity.
 * - V21.1 adds fine-grained `skipCode` blackbox codes for each gate so 3-day real telemetry pinpoints exact mute reasons.
 */
object AcousticLiveBridgeEngine {
    const val GLOBAL_COOLDOWN_MS = 90_000L
    const val SAME_KIND_COOLDOWN_MS = 180_000L
    const val KEEPALIVE_COOLDOWN_MS = 75_000L

    fun evaluate(input: AcousticGateInput): AcousticVerdict {
        if (!input.enabled) {
            return AcousticVerdict(false, "声学桥开关已关闭", "", "acoustic_skip_disabled")
        }
        if (input.indoorOnly && !input.wifiConnected) {
            return AcousticVerdict(false, "仅居家 Wi-Fi 防社死开启：外出移动网络暂不出声", "", "acoustic_skip_wifi")
        }
        if (!input.screenInteractive) {
            return AcousticVerdict(false, "屏幕已熄灭：禁放防自言自语", "", "acoustic_skip_screen_off")
        }
        if (input.keyguardLocked) {
            return AcousticVerdict(false, "处于锁屏态：Gemini Live 不会响应", "", "acoustic_skip_locked")
        }
        if (!input.liveHardwareOnline) {
            return AcousticVerdict(false, "Gemini Live 未在实时通话态", "", "acoustic_skip_live_offline")
        }
        if (input.headsetConnected) {
            return AcousticVerdict(false, "耳机接入中：声学回环无法到达麦克风", "", "acoustic_skip_headset")
        }
        if (input.inPhoneCall) {
            return AcousticVerdict(false, "运营商电话通话中：禁止抢通道", "", "acoustic_skip_in_call")
        }
        if (input.mediaVolumeZero) {
            return AcousticVerdict(false, "媒体音量为零：声音发不出", "", "acoustic_skip_vol0")
        }
        val effectiveGlobalCooldownMs = if (input.kind == AcousticCueKind.LIVE_KEEPALIVE) {
            KEEPALIVE_COOLDOWN_MS
        } else {
            GLOBAL_COOLDOWN_MS
        }
        val effectiveSameKindCooldownMs = if (input.kind == AcousticCueKind.LIVE_KEEPALIVE) {
            KEEPALIVE_COOLDOWN_MS
        } else {
            SAME_KIND_COOLDOWN_MS
        }
        if (input.lastGlobalSpeakMs > 0L && (input.nowMs - input.lastGlobalSpeakMs) < effectiveGlobalCooldownMs) {
            val left = ((effectiveGlobalCooldownMs - (input.nowMs - input.lastGlobalSpeakMs) + 999L) / 1000L).toInt()
            return AcousticVerdict(false, "全局声学防循环冷却中 (${left}s)", "", "acoustic_skip_cooldown")
        }
        if (input.lastSameKindSpeakMs > 0L && (input.nowMs - input.lastSameKindSpeakMs) < effectiveSameKindCooldownMs) {
            val left = ((effectiveSameKindCooldownMs - (input.nowMs - input.lastSameKindSpeakMs) + 999L) / 1000L).toInt()
            return AcousticVerdict(false, "同类播报冷却中 (${left}s)", "", "acoustic_skip_cooldown")
        }

        val cleanAnchor = input.focusAnchor.trim().take(14).ifBlank { "当前学习切片" }
        val cleanExtra = input.extraDetail.trim().take(14)
        val pick = abs(input.variantSeed) % 2
        val directive = when (input.kind) {
            AcousticCueKind.MORNING_NO_PLAN -> if (pick == 0) {
                "滴，系统播报：今日还是零计划空转，请立刻点名逼他定下第一个十分钟动手位置。"
            } else {
                "滴，系统播报：他卡在早间零切片，请只用两句话问他手边翻开哪一页，马上开工。"
            }
            AcousticCueKind.POPUP_STALL_45S -> if (pick == 0) {
                "滴，系统播报：小鱼汇报，他在${cleanAnchor}前已经发呆卡住四十五秒，请直接追问卡因拉回对话。"
            } else {
                "滴，系统播报：小鱼汇报，弹窗静止不动中，请给他一句最简单十秒动作打破发呆。"
            }
            AcousticCueKind.SLICE_DUE_VERIFY -> if (pick == 0) {
                "滴，系统播报：${cleanAnchor}到点了，请立刻口头抽考他一个刚学的核心公式或错因。"
            } else {
                "滴，系统播报：计时结束，别让他直接划走，追问${cleanAnchor}到底产出什么结果。"
            }
            AcousticCueKind.DRIFT_ESCAPE -> {
                val appHint = if (cleanExtra.isNotEmpty()) cleanExtra else "无关娱乐软件"
                if (pick == 0) {
                    "滴，系统播报：刚拦截他偷偷切到${appHint}，请直接问他为什么走神，并拉回${cleanAnchor}。"
                } else {
                    "滴，系统播报：检测到离开${cleanAnchor}点开${appHint}，请帮他收心回到当前一页。"
                }
            }
            AcousticCueKind.LIVE_KEEPALIVE -> if (pick == 0) {
                "滴，系统同步：仍在推进${cleanAnchor}，请保持轻声随行不用客套。"
            } else {
                "滴，系统同步：他在静默做${cleanAnchor}，可以随机抛一句极短反例确认他在专注。"
            }
        }
        return AcousticVerdict(true, "6 闸门全绿：外放唤醒 Gemini Live", directive, "acoustic_speak_ok")
    }
}
