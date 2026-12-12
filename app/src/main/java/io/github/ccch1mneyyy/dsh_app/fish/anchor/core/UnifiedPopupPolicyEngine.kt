package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * V18.0.0 统一单脑弹窗裁决引擎 (Unified Single-Brain Popup Policy Engine) —— 纯 JVM。
 *
 * 将原先分散在 SurfaceArbitrator / LivePresenceEnforcer / FocusArbiter 的多头分支收拢为唯一 U0..U7 裁决：
 * - U0: 处于语锚自身驾驶舱 / 时之轮圣殿 / 硬验收 / 题库页时静默并清理外部拦截浮层；
 * - U1: 输入法 (Doubao/Sogou 等) 与系统核心器官零干预放行；
 * - U2: S1-S3 未核销强接管优先强制拉回时之轮圣殿；
 * - U3: Gemini Live 失联越界，圣殿模式直入圣殿陪伴点火，关闭圣殿时退守 8s 收紧环抓回浮层；
 * - U4: 专注/防守期停留系统桌面 >= 2.5s 自动收拢回「时之轮圣殿」（不再把诱导滑屏的桌面完整保留在外面）；
 * - U5: 黑名单或超限二类/未归类应用：黑名单进圣殿/强锁，二类/未归类先走「渐进多击阻尼」，4 次及以上收归圣殿；
 * - U6: 连续切屏空转跳回圣殿低阻力重置卡；
 * - U7: 安全放行。
 */
enum class UnifiedPolicyAction {
    SUPPRESS_OWN_UI,
    ALLOW_CONSTITUTIONAL,
    SANCTUARY_AI_LANDING_VALVE,
    SANCTUARY_MORNING_THINKING_GATE,
    SANCTUARY_MANDATORY_TAKEOVER,
    SANCTUARY_LIVE_PULLBACK,
    SANCTUARY_DESKTOP_RECLAIM,
    SANCTUARY_BLACKLIST_PULLBACK,
    PROGRESSIVE_FRICTION_GATE,
    EXIT_CATCHBACK_RING,
    HARD_BLOCK_OVERLAY,
    HOPPING_SANCTUARY_RESET,
    SANCTUARY_SOLITUDE_BREAKPOINT,
    ALLOW_SAFE,
}

data class UnifiedPolicyInput(
    val frontPackage: String,
    val ownAppPackage: String = ProtectedAppPolicy.OWN_PACKAGE,
    val ownUiResumed: Boolean = false,
    val sanctuaryResumed: Boolean = false,
    val verificationOrQuizShowing: Boolean = false,
    val isImePackage: Boolean = false,
    val isSystemEssential: Boolean = false,
    val isHomeLauncher: Boolean = false,
    val isGeminiOrHelper: Boolean = false,
    val isStudyOrExtraSafe: Boolean = false,
    val isTier2Utility: Boolean = false,
    val isBlacklist: Boolean = false,
    val isUnclassified: Boolean = false,
    val activePassValid: Boolean = false,
    val anyActiveBreakPass: Boolean = false,
    val sanctuaryMode: SanctuaryEnforcementMode = SanctuaryEnforcementMode.TRIAL_SOFT,
    val sanctuaryTrialPaused: Boolean = false,
    val desktopReclaimEnabled: Boolean = true,
    val desktopDwellMs: Long = 0L,
    val mandatoryTakeoverPending: Boolean = false,
    val escalationStage: Int = 0,
    val defensiveLockActive: Boolean = false,
    val focusSliceRunning: Boolean = false,
    val wartimeActive: Boolean = false,
    val liveRequiredMissing: Boolean = false,
    val liveOfflineSec: Int = 0,
    val liveGraceSec: Int = 8,
    val liveGateShouldTrigger: Boolean = false,
    val hoppingDetected: Boolean = false,
    val recentAppAttempts: Int = 0,
    val aiLandingValveDue: Boolean = false,
    val morningThinkingGateRequired: Boolean = false,
    val solitudeBreakpointDue: Boolean = false,
    val inL0RecoveryWindow: Boolean = false,
)

data class UnifiedPolicyDecision(
    val action: UnifiedPolicyAction,
    val priority: Int,
    val reason: String,
    val shouldDismissGuardOverlays: Boolean = false,
    val shouldKickHomeFirst: Boolean = false,
    val preferredSanctuaryCardCode: String = "",
)

object UnifiedPopupPolicyEngine {

    const val DESKTOP_RECLAIM_DWELL_THRESHOLD_MS = 2_500L

    fun evaluate(input: UnifiedPolicyInput): UnifiedPolicyDecision {
        val front = input.frontPackage.trim()
        val inOwnActivity =
            input.ownUiResumed ||
                input.sanctuaryResumed ||
                input.verificationOrQuizShowing ||
                (front.isNotEmpty() && front == input.ownAppPackage)

        // U0: Own Portal Active
        if (inOwnActivity) {
            return UnifiedPolicyDecision(
                action = UnifiedPolicyAction.SUPPRESS_OWN_UI,
                priority = 0,
                reason = "处于语锚自有驾驶舱或圣殿交互内，禁止外部浮层互踩",
                shouldDismissGuardOverlays = true,
            )
        }

        // U1: Constitutional System & IME Immunity
        if (input.isImePackage || input.isSystemEssential) {
            return UnifiedPolicyDecision(
                action = UnifiedPolicyAction.ALLOW_CONSTITUTIONAL,
                priority = 1,
                reason = "输入法或系统基础组件免疫放行",
            )
        }

        val hasLegalPass = input.activePassValid || input.anyActiveBreakPass

        // U1.5: AI 20m Continuous Escape Landing Valve (overrides isGeminiOrHelper blanket immunity!)
        if (!hasLegalPass && input.aiLandingValveDue) {
            return UnifiedPolicyDecision(
                action = UnifiedPolicyAction.SANCTUARY_AI_LANDING_VALVE,
                priority = 1,
                reason = "已连续停留在 Gemini/AI 满 20 分钟且无真产出验收：强制切入 30 秒落地压缩卡",
                shouldDismissGuardOverlays = true,
                preferredSanctuaryCardCode = SanctuaryCardKind.AI_LANDING_VALVE.code,
            )
        }

        // U1.8: Morning Thinking Gym Gate (1st unlock of active day)
        if (!hasLegalPass && !input.inL0RecoveryWindow && input.morningThinkingGateRequired && !input.isHomeLauncher && !input.isGeminiOrHelper) {
            return UnifiedPolicyDecision(
                action = UnifiedPolicyAction.SANCTUARY_MORNING_THINKING_GATE,
                priority = 1,
                reason = "今日第 1 局基础思维健身房门禁未过（3 分钟 L0-L3 推演 + 锁今日首步）",
                shouldDismissGuardOverlays = true,
                preferredSanctuaryCardCode = SanctuaryCardKind.COGNITIVE_WARMUP.code,
            )
        }

        // L0 Guilt-free Recovery Window: suppress non-blacklist nagging pullbacks
        if (input.inL0RecoveryWindow && !input.isBlacklist) {
            return UnifiedPolicyDecision(
                action = UnifiedPolicyAction.ALLOW_SAFE,
                priority = 7,
                reason = "处于刷题后 L0 无罪恢复窗，免催促放行（黑名单仍锁定）",
                shouldDismissGuardOverlays = true,
            )
        }

        // U2: Unresolved S1-S3 Mandatory Takeover (never hijack an active paid break pass!)
        if (!hasLegalPass && (input.mandatoryTakeoverPending || input.escalationStage >= 1) && !input.isGeminiOrHelper) {
            return UnifiedPolicyDecision(
                action = UnifiedPolicyAction.SANCTUARY_MANDATORY_TAKEOVER,
                priority = 2,
                reason = "存在未解除主动接管 (S${input.escalationStage.coerceAtLeast(1)})，强制收归时之轮解除",
                shouldDismissGuardOverlays = true,
                preferredSanctuaryCardCode = SanctuaryCardKind.LOW_RESISTANCE_RESET.code,
            )
        }

        // U3: Gemini Live Presence Enforcement
        if (!hasLegalPass && input.liveGateShouldTrigger && !input.isGeminiOrHelper) {
            return if (input.sanctuaryMode != SanctuaryEnforcementMode.OFF) {
                UnifiedPolicyDecision(
                    action = UnifiedPolicyAction.SANCTUARY_LIVE_PULLBACK,
                    priority = 3,
                    reason = "Gemini Live 已离线 ${input.liveOfflineSec}s（超宽限 ${input.liveGraceSec}s），切入时之轮伴航重连",
                    shouldDismissGuardOverlays = true,
                    preferredSanctuaryCardCode = SanctuaryCardKind.GEMINI_LIVE_BRIDGE.code,
                )
            } else {
                UnifiedPolicyDecision(
                    action = UnifiedPolicyAction.EXIT_CATCHBACK_RING,
                    priority = 3,
                    reason = "Gemini Live 离线 ${input.liveOfflineSec}s，触发 8s 收紧环抓回",
                )
            }
        }

        val activeDefenseWindow = input.defensiveLockActive || input.focusSliceRunning || input.wartimeActive
        val portalActive = input.sanctuaryMode != SanctuaryEnforcementMode.OFF && !input.sanctuaryTrialPaused

        // U4: Focus-period System Desktop Reclaim (disabled while an active paid break pass is running)
        if (!hasLegalPass &&
            input.isHomeLauncher &&
            input.desktopReclaimEnabled &&
            portalActive &&
            activeDefenseWindow &&
            input.desktopDwellMs >= DESKTOP_RECLAIM_DWELL_THRESHOLD_MS
        ) {
            return UnifiedPolicyDecision(
                action = UnifiedPolicyAction.SANCTUARY_DESKTOP_RECLAIM,
                priority = 4,
                reason = "专注/防守期停留系统桌面满 ${(input.desktopDwellMs / 1000L)}s，收拢回时之轮正面入口",
                shouldDismissGuardOverlays = true,
                preferredSanctuaryCardCode = SanctuaryCardKind.WHEEL_IGNITE.code,
            )
        }

        // U5: Blacklist / Tier2 Utility / Unclassified / Strict Outside-Portal Enforcement
        if (activeDefenseWindow && !input.activePassValid && !input.isGeminiOrHelper && !input.isStudyOrExtraSafe && !input.isHomeLauncher) {
            if (input.isBlacklist) {
                return if (portalActive) {
                    UnifiedPolicyDecision(
                        action = UnifiedPolicyAction.SANCTUARY_BLACKLIST_PULLBACK,
                        priority = 5,
                        reason = "黑名单娱乐应用 [$front] 越界，踢出并切回时之轮圣殿",
                        shouldDismissGuardOverlays = true,
                        shouldKickHomeFirst = true,
                        preferredSanctuaryCardCode = SanctuaryCardKind.WHEEL_IGNITE.code,
                    )
                } else {
                    UnifiedPolicyDecision(
                        action = UnifiedPolicyAction.HARD_BLOCK_OVERLAY,
                        priority = 5,
                        reason = "传统强拦截拦截娱乐应用 [$front]",
                        shouldKickHomeFirst = true,
                    )
                }
            }

            if (input.isTier2Utility || input.isUnclassified) {
                if (input.recentAppAttempts >= 4 && portalActive) {
                    return UnifiedPolicyDecision(
                        action = UnifiedPolicyAction.SANCTUARY_BLACKLIST_PULLBACK,
                        priority = 5,
                        reason = "短窗内多次反复点开 [$front]，升格收回时之轮圣殿",
                        shouldDismissGuardOverlays = true,
                        shouldKickHomeFirst = true,
                        preferredSanctuaryCardCode = SanctuaryCardKind.WHEEL_IGNITE.code,
                    )
                }
                return UnifiedPolicyDecision(
                    action = UnifiedPolicyAction.PROGRESSIVE_FRICTION_GATE,
                    priority = 5,
                    reason = "应用 [$front] 需先通过渐进呼吸与连续确认阻尼",
                )
            }

            if (input.sanctuaryMode == SanctuaryEnforcementMode.STRICT_PORTAL && !input.sanctuaryTrialPaused) {
                return UnifiedPolicyDecision(
                    action = UnifiedPolicyAction.SANCTUARY_BLACKLIST_PULLBACK,
                    priority = 5,
                    reason = "严格正向入口拦截非白名单 [$front]",
                    shouldDismissGuardOverlays = true,
                    shouldKickHomeFirst = true,
                    preferredSanctuaryCardCode = SanctuaryCardKind.WHEEL_IGNITE.code,
                )
            }
        }

        // U6: Cross-App Hopping Idle Drift
        if (input.hoppingDetected && !input.isHomeLauncher && !input.isGeminiOrHelper && portalActive) {
            return UnifiedPolicyDecision(
                action = UnifiedPolicyAction.HOPPING_SANCTUARY_RESET,
                priority = 6,
                reason = "检测到连续切屏空转漂移，切回时之轮低阻力断点重置",
                shouldDismissGuardOverlays = true,
                preferredSanctuaryCardCode = SanctuaryCardKind.LOW_RESISTANCE_RESET.code,
            )
        }

        // U6.5: 25-minute Solitude Breakpoint Resume
        if (!hasLegalPass && input.solitudeBreakpointDue && !input.isGeminiOrHelper && portalActive) {
            return UnifiedPolicyDecision(
                action = UnifiedPolicyAction.SANCTUARY_SOLITUDE_BREAKPOINT,
                priority = 6,
                reason = "独处空转满 25 分钟：切回圣殿置顶上次原停点并递上最小第 1 步",
                shouldDismissGuardOverlays = true,
                preferredSanctuaryCardCode = SanctuaryCardKind.WHEEL_IGNITE.code,
            )
        }

        // U7: Safe Allow
        return UnifiedPolicyDecision(
            action = UnifiedPolicyAction.ALLOW_SAFE,
            priority = 7,
            reason = "合法白名单 / 临时通行 / 非防守上下文放行",
            shouldDismissGuardOverlays = true,
        )
    }
}
