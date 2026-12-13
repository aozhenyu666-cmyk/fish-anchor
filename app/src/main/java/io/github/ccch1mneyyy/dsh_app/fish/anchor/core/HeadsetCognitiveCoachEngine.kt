package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Pure-JVM Active Earbuds Cognitive Coach Engine.
 *
 * Proactively initiates low-friction cognitive micro-prompts through connected headphones
 * when the user is drifting/idle outside an active focus slice, while respecting quiet curfew
 * hours, a 15-minute cooldown, and active focus immunity.
 */
data class HeadsetCoachInput(
    val headsetConnected: Boolean,
    val coachEnabled: Boolean,
    val hourOfDay: Int,
    val minuteOfHour: Int,
    val nowWallMs: Long,
    val lastSpokenWallMs: Long,
    val focusSliceRunning: Boolean,
    val idleOrDriftMin: Int,
    val dueFsrsTopic: String,
    val currentBreakpoint: String,
    val todayDoneSlots: Int,
)

data class HeadsetCoachDecision(
    val shouldSpeak: Boolean,
    val reasonCode: String,
    val spokenScript: String,
    val suggestedMove: String,
    val notifTitle: String,
)

object HeadsetCognitiveCoachEngine {
    const val COOLDOWN_MS = 15 * 60_000L

    fun evaluate(input: HeadsetCoachInput): HeadsetCoachDecision {
        fun silent(code: String) = HeadsetCoachDecision(
            shouldSpeak = false,
            reasonCode = code,
            spokenScript = "",
            suggestedMove = "M1",
            notifTitle = "",
        )

        if (!input.headsetConnected || !input.coachEnabled) return silent("NO_HEADSET_OR_DISABLED")
        if (input.hourOfDay >= 23 || input.hourOfDay < 7 || (input.hourOfDay == 22 && input.minuteOfHour >= 45)) {
            return silent("QUIET_CURFEW")
        }
        if (input.lastSpokenWallMs > 0L && (input.nowWallMs - input.lastSpokenWallMs) < COOLDOWN_MS) {
            return silent("COOLDOWN")
        }
        if (input.focusSliceRunning) return silent("ACTIVE_SLICE_IMMUNE")

        val cleanTopic = input.dueFsrsTopic.trim().take(36)
        val bp = input.currentBreakpoint.trim().take(36).ifBlank { "当前待定动作" }

        if (cleanTopic.isNotEmpty() && input.idleOrDriftMin >= 8) {
            return HeadsetCoachDecision(
                shouldSpeak = true,
                reasonCode = "FSRS_BLIND_RECALL",
                spokenScript = "耳机闭卷抽背。先不看屏幕，回忆一下「$cleanTopic」的核心公式或错因，想完点进六思考流检验。",
                suggestedMove = "M6",
                notifTitle = "🎧 耳机闭卷抽背 · $cleanTopic",
            )
        }
        if (input.idleOrDriftMin >= 12) {
            return HeadsetCoachDecision(
                shouldSpeak = true,
                reasonCode = "DRIFT_RESCUE",
                spokenScript = "耳机主动拉回。你空转满 ${input.idleOrDriftMin} 分钟了，当前停点是「$bp」。现在用 1 句话口述下一步怎么推进？",
                suggestedMove = "M1",
                notifTitle = "🎧 空转满 ${input.idleOrDriftMin}m · 点此 1 句精简破冰",
            )
        }
        if (input.hourOfDay in 8..11 && input.todayDoneSlots == 0 && input.idleOrDriftMin >= 5) {
            return HeadsetCoachDecision(
                shouldSpeak = true,
                reasonCode = "MORNING_IGNITION",
                spokenScript = "早间耳机点火。今天第 1 个切片还没开张，先用 1 分钟口述今天唯一要交付的靶子。",
                suggestedMove = "M1",
                notifTitle = "🎧 早间耳机点火 · 定今日第 1 个靶子",
            )
        }
        if (input.hourOfDay == 22 && input.minuteOfHour in 20..44) {
            return HeadsetCoachDecision(
                shouldSpeak = true,
                reasonCode = "EVENING_WIND_DOWN",
                spokenScript = "晚间收敛提醒。还有 10 分钟进入护眠收敛，先把刚才的想法口述 1 句存进明早断点。",
                suggestedMove = "M1",
                notifTitle = "🎧 晚间收敛 · 1 句锁明早断点",
            )
        }
        return silent("NOT_DUE")
    }
}
