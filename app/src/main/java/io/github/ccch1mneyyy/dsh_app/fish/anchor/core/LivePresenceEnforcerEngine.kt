package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Pure JVM-testable Hard Live Presence Enforcer:
 * - Treats "Gemini Live must stay active during study windows" as an actual hard OS lock.
 * - Tracks manual close strikes inside a sliding 10-minute window:
 *   * 1st close: full-screen recovery gate (0 penalty).
 *   * 2nd close: -5m break bank penalty + objective audit line injected into next Gemini brief.
 *   * >=3rd close: -5m penalty + 180s silent cooldown lock (cleared immediately once Live comes back online).
 * - Exempts phone calls, genuine study media playback (+ 30s post-pause grace), active passes,
 *   manual yields, bedtime/midday buffer (unless wartime override active), and explicit text-brief grace.
 */
data class LiveEnforcerConfig(
    val enabled: Boolean = true,
    val graceSec: Int = 5,
    val enforceOverWeChat: Boolean = true,
    val enforceOverStudy: Boolean = true,
    val strikeWindowMs: Long = 600_000L,
    val cooldownAfterStrikes: Int = 3,
    val cooldownSec: Int = 180,
    val mediaPostPauseGraceMs: Long = 30_000L,
)

data class LiveStrikeOutcome(
    val updatedTimestamps: List<Long>,
    val recentManualKills: Int,
    val bankPenaltyMin: Int,
    val triggerCooldownSec: Int,
    val geminiAuditLine: String,
)

data class LiveGateContext(
    val frontPackage: String?,
    val ownPackage: String = ProtectedAppPolicy.OWN_PACKAGE,
    val ownUiResumed: Boolean = false,
    val gateActivityActive: Boolean = false,
    val config: LiveEnforcerConfig = LiveEnforcerConfig(),
    val liveHardwareOnline: Boolean = false,
    val offlineSec: Int = 0,
    val connectingProtectActive: Boolean = false,
    val textBriefGraceActive: Boolean = false,
    val inPhoneCall: Boolean = false,
    val authorizedStudyMediaPlaying: Boolean = false,
    val mediaPausedAtMs: Long = 0L,
    val activePassValid: Boolean = false,
    val manualYieldValid: Boolean = false,
    val dayPhase: DayPhase = DayPhase.ACTIVE_FLOW,
    val wartimeOverrideActive: Boolean = false,
    val isStudyPackage: Boolean = false,
    val isGeminiHelperPackage: Boolean = false,
    val strikesIn10m: Int = 0,
    val cooldownUntilWallMs: Long = 0L,
    val nowMs: Long = System.currentTimeMillis(),
    val cameraHardwareInUse: Boolean = false,
)

data class LiveGateDecision(
    val shouldShowGate: Boolean,
    val reason: String,
    val offlineSec: Int,
    val cooldownRemainingSec: Int,
    val strikesIn10m: Int,
)

object LivePresenceEnforcerEngine {
    private val SYSTEM_CRITICAL_EXEMPT_PREFIXES = listOf(
        "com.android.settings",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.vivo.permissionmanager",
    )

    fun classifyDropReason(
        inLegalYield: Boolean,
        screenInteractive: Boolean,
        recentUnlockSec: Int,
        recentNetworkOrVpnDrop: Boolean,
        pausedNotifResumable: Boolean,
    ): Pair<Boolean, String> = when {
        inLegalYield -> false to "legal_yield"
        !screenInteractive -> false to "screen_off"
        recentUnlockSec in 0..8 -> false to "post_unlock"
        recentNetworkOrVpnDrop -> false to "vpn_or_net_drop"
        pausedNotifResumable -> false to "google_idle_pause"
        else -> true to "manual_close"
    }

    fun recordManualClose(
        existingTimestamps: List<Long>,
        nowMs: Long,
        cfg: LiveEnforcerConfig = LiveEnforcerConfig(),
    ): LiveStrikeOutcome {
        val cutoff = nowMs - cfg.strikeWindowMs
        val pruned = existingTimestamps.filter { it in cutoff..nowMs }.toMutableList()
        pruned.add(nowMs)
        val count = pruned.size
        return when {
            count >= cfg.cooldownAfterStrikes -> LiveStrikeOutcome(
                updatedTimestamps = pruned,
                recentManualKills = count,
                bankPenaltyMin = 5,
                triggerCooldownSec = cfg.cooldownSec,
                geminiAuditLine = "⚠️ 近10分钟内手动关断 Gemini Live 达 ${count} 次，已触发 ${cfg.cooldownSec}s 冷静锁并罚扣 -5m 放风存款",
            )
            count == 2 -> LiveStrikeOutcome(
                updatedTimestamps = pruned,
                recentManualKills = count,
                bankPenaltyMin = 5,
                triggerCooldownSec = 0,
                geminiAuditLine = "⚠️ 近10分钟内手动关断 Gemini Live 2 次（已罚扣 -5m 放风存款）",
            )
            else -> LiveStrikeOutcome(
                updatedTimestamps = pruned,
                recentManualKills = count,
                bankPenaltyMin = 0,
                triggerCooldownSec = 0,
                geminiAuditLine = "",
            )
        }
    }

    fun evaluateLiveGate(ctx: LiveGateContext): LiveGateDecision {
        val cfg = ctx.config
        val cooldownRem = if (ctx.cooldownUntilWallMs > ctx.nowMs) {
            ((ctx.cooldownUntilWallMs - ctx.nowMs + 999L) / 1000L).toInt().coerceAtLeast(1)
        } else 0

        if (!cfg.enabled) {
            return LiveGateDecision(false, "Live 铁律守门已关闭", ctx.offlineSec, cooldownRem, ctx.strikesIn10m)
        }
        if (ctx.liveHardwareOnline) {
            return LiveGateDecision(false, "Gemini Live 硬件信号在线", 0, 0, ctx.strikesIn10m)
        }
        if (ctx.ownUiResumed || ctx.gateActivityActive) {
            return LiveGateDecision(false, "语锚本界面前台操作中", ctx.offlineSec, cooldownRem, ctx.strikesIn10m)
        }
        if (ctx.cameraHardwareInUse) {
            return LiveGateDecision(false, "摄像头拍照/扫码硬件使用中安全豁免", ctx.offlineSec, cooldownRem, ctx.strikesIn10m)
        }

        val clean = ctx.frontPackage?.trim().orEmpty()
        if (clean.isEmpty() ||
            clean == ctx.ownPackage ||
            clean == ProtectedAppPolicy.SHIZUKU_PACKAGE ||
            clean in ProtectedAppPolicy.PHONE_AND_SMS_PACKAGES ||
            clean in SYSTEM_CRITICAL_EXEMPT_PREFIXES ||
            ProtectedAppPolicy.isCameraQrOrPermissionPackage(clean)
        ) {
            return LiveGateDecision(false, "系统通话/相机/扫码/权限安全通道豁免", ctx.offlineSec, cooldownRem, ctx.strikesIn10m)
        }

        val inGeminiApp = clean in ProtectedAppPolicy.GEMINI_PACKAGES
        if (ctx.isGeminiHelperPackage && !inGeminiApp) {
            return LiveGateDecision(false, "Gemini 语音/快捷拉起服务安全豁免", ctx.offlineSec, cooldownRem, ctx.strikesIn10m)
        }
        if (inGeminiApp && (ctx.connectingProtectActive || ctx.textBriefGraceActive)) {
            return LiveGateDecision(false, "Gemini 启动/文字收割保护窗中", ctx.offlineSec, cooldownRem, ctx.strikesIn10m)
        }
        if (ctx.connectingProtectActive) {
            return LiveGateDecision(false, "25s Live 拉起连接缓冲窗", ctx.offlineSec, cooldownRem, ctx.strikesIn10m)
        }

        val quietPhase = !ctx.wartimeOverrideActive &&
            (ctx.dayPhase == DayPhase.BEDTIME_SHIELD || ctx.dayPhase == DayPhase.MIDDAY_BUFFER)
        val inMediaPauseGrace = ctx.mediaPausedAtMs > 0L &&
            ctx.nowMs >= ctx.mediaPausedAtMs &&
            (ctx.nowMs - ctx.mediaPausedAtMs) < cfg.mediaPostPauseGraceMs

        if (ctx.inPhoneCall ||
            ctx.authorizedStudyMediaPlaying ||
            inMediaPauseGrace ||
            ctx.activePassValid ||
            ctx.manualYieldValid ||
            quietPhase
        ) {
            val why = when {
                ctx.inPhoneCall -> "通话中自动让行"
                ctx.authorizedStudyMediaPlaying -> "学习音视频播放中合法让行"
                inMediaPauseGrace -> "停播 30s 缓冲期内"
                ctx.activePassValid -> "限时放行票据生效中"
                ctx.manualYieldValid -> "已声明合法请假让行"
                else -> "${ctx.dayPhase.label} 待命免打扰"
            }
            return LiveGateDecision(false, why, ctx.offlineSec, cooldownRem, ctx.strikesIn10m)
        }

        if (!cfg.enforceOverWeChat && clean == "com.tencent.mm") {
            return LiveGateDecision(false, "已配置微信免强弹 Live 门禁", ctx.offlineSec, cooldownRem, ctx.strikesIn10m)
        }
        if (!cfg.enforceOverStudy && ctx.isStudyPackage) {
            return LiveGateDecision(false, "已配置学习白名单内免强弹 Live 门禁", ctx.offlineSec, cooldownRem, ctx.strikesIn10m)
        }

        if (ctx.offlineSec < cfg.graceSec.coerceIn(1, 30)) {
            return LiveGateDecision(false, "离线宽限读秒中 (${ctx.offlineSec}/${cfg.graceSec}s)", ctx.offlineSec, cooldownRem, ctx.strikesIn10m)
        }

        val reason = if (cooldownRem > 0) {
            "10m 内多次关断 Live 触发冷静锁（余 ${cooldownRem}s），必须重开 Gemini Live 解锁"
        } else {
            "Live 已真实离线 ${ctx.offlineSec}s（非网课/通话让行态），强制弹全屏重开门禁"
        }
        return LiveGateDecision(
            shouldShowGate = true,
            reason = reason,
            offlineSec = ctx.offlineSec,
            cooldownRemainingSec = cooldownRem,
            strikesIn10m = ctx.strikesIn10m,
        )
    }
}
