package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Pure-JVM Active Back-Pressure Funnel & Anti-Tamper Engine:
 * Solves "what if I just refuse to think / stare blankly at the screen?" by combining:
 * 1) Rapid downward resistance ramp (45s collapse typing into 2s binary choice + 1-tap voice speaking)
 * 2) Escalating audio-haptic + 90s one-tap Gemini Live rescue
 * 3) Every 120s stalling deducts -1m break bank (allowing debt down to -10m so waiting out is net-negative)
 * 4) Settings anti-tamper guard against force-stop / uninstall / disable A11y outside maintenance windows.
 */
enum class BackpressureStage(val level: Int, val label: String) {
    STAGE0_NORMAL(0, "正常单步推演"),
    STAGE1_ZERO_TYPING_VOICE(1, "45s 降维零打字：先选 A/B + 语音口述"),
    STAGE2_LIVE_ESCALATION(2, "90s 语音追问 + 一键拉 Gemini Live 带练"),
    STAGE3_DEBT_BACKPRESSURE(3, "120s+ 倒逼扣债（负债须干真产出填平）"),
}

data class BackpressureVerdict(
    val stage: BackpressureStage,
    val collapseTypingToBinaryVoice: Boolean,
    val speakPromptAloud: Boolean,
    val showGeminiLiveRescueBtn: Boolean,
    val vibratePulseLevel: Int,
    val bankDebtDeltaMin: Int,
    val totalDebtTicksNow: Int,
    val statusBanner: String,
)

object ActiveBackpressureEngine {
    const val STAGE1_ZERO_TYPING_SEC = 45
    const val STAGE2_LIVE_RESCUE_SEC = 90
    const val DEBT_INTERVAL_SEC = 120
    const val MIN_BREAK_BANK_DEBT_MIN = -10

    private val SETTINGS_TAMPER_PACKAGES = setOf(
        "com.android.settings",
        "com.vivo.permissionmanager",
        "com.iqoo.secure",
        "com.vivo.abe",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.bbk.launcher2",
        "com.vivo.appstore",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.vivo.daemonService",
    )

    private val OWN_APP_SIGNATURES = listOf("语锚", "fish.anchor", "fish_anchor", "Yumao")
    private val TAMPER_ACTION_KEYWORDS = listOf(
        "强行停止",
        "停止运行",
        "卸载",
        "移除",
        "删除应用",
        "清除数据",
        "清除全部数据",
        "停用",
        "取消激活",
        "关闭无障碍",
        "禁止自启动",
        "关闭自启动",
        "取消关联启动",
        "关闭悬浮窗",
        "设备管理应用",
        "停用此设备管理应用",
        "停止服务",
        "强制停止",
        "Force stop",
        "Uninstall",
        "Deactivate",
    )

    fun isSettingsTamperPackage(frontPkg: String): Boolean = frontPkg.trim() in SETTINGS_TAMPER_PACKAGES

    fun evaluateStall(
        stallSec: Int,
        alreadyDeductedDebtTicks: Int,
        currentBankMin: Int,
        isMandatoryContext: Boolean,
    ): BackpressureVerdict {
        val sec = stallSec.coerceAtLeast(0)
        val stage = when {
            sec >= DEBT_INTERVAL_SEC && isMandatoryContext -> BackpressureStage.STAGE3_DEBT_BACKPRESSURE
            sec >= STAGE2_LIVE_RESCUE_SEC -> BackpressureStage.STAGE2_LIVE_ESCALATION
            sec >= STAGE1_ZERO_TYPING_SEC -> BackpressureStage.STAGE1_ZERO_TYPING_VOICE
            else -> BackpressureStage.STAGE0_NORMAL
        }
        val targetTicks = if (isMandatoryContext) sec / DEBT_INTERVAL_SEC else 0
        val newTicks = (targetTicks - alreadyDeductedDebtTicks.coerceAtLeast(0)).coerceAtLeast(0)
        val rawDelta = -newTicks
        val clampedDelta = if (rawDelta < 0) {
            val allowedDrop = (currentBankMin - MIN_BREAK_BANK_DEBT_MIN).coerceAtLeast(0)
            -minOf(-rawDelta, allowedDrop)
        } else {
            0
        }

        val banner = when (stage) {
            BackpressureStage.STAGE0_NORMAL ->
                "正在推演 (${sec}s)：先选选项或填 1 句因果，无需硬憋大段文字。"
            BackpressureStage.STAGE1_ZERO_TYPING_VOICE ->
                "已卡 ${sec}s · 已自动收起长打字框！先点 2 秒二选一 + 点麦克风大白话口述 1 句即可。"
            BackpressureStage.STAGE2_LIVE_ESCALATION ->
                "已卡 ${sec}s · 已触发语音念题提醒！实在卡死可点「一键拉 Gemini Live 带练本题」。"
            BackpressureStage.STAGE3_DEBT_BACKPRESSURE ->
                "已空转 ${sec}s · 主动倒逼扣债中（当前余额 ${currentBankMin + clampedDelta}m，最低 -10m）：向前推 1 小步比装死更省力！"
        }

        return BackpressureVerdict(
            stage = stage,
            collapseTypingToBinaryVoice = sec >= STAGE1_ZERO_TYPING_SEC,
            speakPromptAloud = sec >= STAGE1_ZERO_TYPING_SEC,
            showGeminiLiveRescueBtn = sec >= STAGE2_LIVE_RESCUE_SEC,
            vibratePulseLevel = when {
                sec >= DEBT_INTERVAL_SEC -> 3
                sec >= STAGE2_LIVE_RESCUE_SEC -> 2
                sec >= STAGE1_ZERO_TYPING_SEC -> 1
                else -> 0
            },
            bankDebtDeltaMin = clampedDelta,
            totalDebtTicksNow = targetTicks,
            statusBanner = banner,
        )
    }

    fun isSettingsTamperTarget(
        frontPkg: String,
        windowTexts: List<String>,
        maintenanceWindowActive: Boolean,
    ): Boolean {
        if (maintenanceWindowActive) return false
        val cleanPkg = frontPkg.trim()
        if (cleanPkg !in SETTINGS_TAMPER_PACKAGES) return false
        val joined = windowTexts.joinToString("\n")
        if (joined.isBlank()) return false
        val mentionsOwn = OWN_APP_SIGNATURES.any { joined.contains(it, ignoreCase = true) }
        val mentionsTamper = TAMPER_ACTION_KEYWORDS.any { joined.contains(it, ignoreCase = true) }
        return mentionsOwn && mentionsTamper
    }
}
