package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * V16.0.0 单界面表面仲裁引擎 (Surface Arbitrator Engine) —— 纯 JVM 无 Android 依赖。
 *
 * 解决四大界面冲突：
 * 1) 自己的 WebView 驾驶舱 / 时之轮圣殿在前台时，绝不再叠加悬浮胶囊或挡屏 Live 蒙层；
 * 2) S1/S2/S3 升级接管或强制锁机未核销前，即使用户手势划走/切回桌面，也在后台切换后立刻通过统一仲裁重新拉回（不可绕过）；
 * 3) 正向入口（Sanctuary `TRIAL_SOFT` / `STRICT_PORTAL`）只对黑名单与未放行白名单生效，工具/输入法/系统桌面在受控规则下不死锁；
 * 4) 同一时刻 P0..P5 唯一主裁决，彻底消除多个弹窗与 Live 提示互踩重叠。
 */
enum class ArbitratedSurfaceKind {
    NONE,
    SUPPRESS_OWN_UI,
    PROACTIVE_POPUP_ACTIVE,
    SANCTUARY_MANDATORY_TAKEOVER,
    SANCTUARY_PORTAL_PULLBACK,
    ACCESSIBILITY_GUARD_OVERLAY,
    LIVE_REMINDER_CAPSULE,
}

enum class SanctuaryEnforcementMode(
    val code: String,
    val label: String,
    val description: String,
) {
    OFF(
        code = "off",
        label = "仅传统守卫",
        description = "仅在黑名单/限时/弹窗触发时拦截，不启用桌面正向入口台。",
    ),
    TRIAL_SOFT(
        code = "trial_soft",
        label = "柔和试做圣殿",
        description = "拦截未放行娱乐与游荡回流到时之轮入口；保留 15m 试做应急休止与常用工具直通，永不死锁。",
    ),
    STRICT_PORTAL(
        code = "strict_portal",
        label = "严格正向入口",
        description = "强专注期仅允许时之轮圣殿、已签核白名单与应急学习通道，越界秒拉回圣殿。",
    );

    companion object {
        fun fromCode(raw: String?): SanctuaryEnforcementMode {
            val clean = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.code == clean } ?: TRIAL_SOFT
        }
    }
}

data class SurfaceArbitrationInput(
    val frontPackage: String,
    val ownAppPackage: String,
    val ownUiResumed: Boolean,
    val sanctuaryResumed: Boolean,
    val proactivePopupShowing: Boolean,
    val liveEnforcerShowing: Boolean,
    val overlayGuardShowing: Boolean,
    val isImePackage: Boolean,
    val isSystemEssential: Boolean,
    val isGeminiOrHelper: Boolean,
    val isSafeOrWhitelisted: Boolean,
    val isBlacklistedOrOutsidePortal: Boolean,
    val sanctuaryMode: SanctuaryEnforcementMode,
    val sanctuaryTrialPaused: Boolean,
    val mandatoryTakeoverPending: Boolean,
    val escalationStage: Int,
    val liveRequiredMissing: Boolean,
)

data class SurfaceArbitrationVerdict(
    val surface: ArbitratedSurfaceKind,
    val priority: Int,
    val reason: String,
    val shouldSuppressFloatingOverlays: Boolean,
    val shouldPullBackToSanctuary: Boolean,
)

object SurfaceArbitratorEngine {
    /**
     * P0..P5 单一裁决优先级：
     * - P0: 正在操作自己主驾驶舱 / 时之轮圣殿 / ProactivePopup / LiveEnforcer 且未试图逃逸 -> 静默并禁止叠加悬浮层
     * - P1: 输入法 / 核心系统组件 / 正在使用 Gemini 本体 -> 不打断当前焦点，仅记录上下文
     * - P2: 存在未核销的强接管 (`mandatoryTakeoverPending` 或 `escalationStage >= 1`) 且离开己方门户 -> 立即拉回时之轮强接管
     * - P3: 门户/黑名单越界（黑名单或 STRICT_PORTAL 非白名单，且不在试做暂停期） -> 拉回时之轮正向入口（或传统守卫兜底）
     * - P4: Live 必开未开但当前为安全应用 -> 轻度胶囊/状态提醒（不弹全屏遮挡）
     * - P5: 放行无动作
     */
    fun evaluate(input: SurfaceArbitrationInput): SurfaceArbitrationVerdict {
        val front = input.frontPackage.trim()
        val inOwnActivity =
            input.ownUiResumed ||
                input.sanctuaryResumed ||
                input.proactivePopupShowing ||
                input.liveEnforcerShowing ||
                (front.isNotEmpty() && front == input.ownAppPackage)

        if (inOwnActivity) {
            val surface = if (input.proactivePopupShowing) {
                ArbitratedSurfaceKind.PROACTIVE_POPUP_ACTIVE
            } else {
                ArbitratedSurfaceKind.SUPPRESS_OWN_UI
            }
            return SurfaceArbitrationVerdict(
                surface = surface,
                priority = 0,
                reason = "处于语锚自身门户/交互页，抑制一切外部叠加悬浮层防互踩与键盘卡顿",
                shouldSuppressFloatingOverlays = true,
                shouldPullBackToSanctuary = false,
            )
        }

        if (input.isImePackage || input.isSystemEssential) {
            return SurfaceArbitrationVerdict(
                surface = ArbitratedSurfaceKind.NONE,
                priority = 1,
                reason = "系统核心/输入法焦点保护，零干预放行",
                shouldSuppressFloatingOverlays = false,
                shouldPullBackToSanctuary = false,
            )
        }

        // 已触发 S1/S2/S3 或主动弹窗未交账且划离了己方页面：即使是 TRIAL_SOFT 也不可逃逸（必须先核销或开 10m 起手哨）
        if ((input.mandatoryTakeoverPending || input.escalationStage >= 1) && !input.isGeminiOrHelper) {
            return SurfaceArbitrationVerdict(
                surface = ArbitratedSurfaceKind.SANCTUARY_MANDATORY_TAKEOVER,
                priority = 2,
                reason = "存在未核销主动接管(stage=${input.escalationStage})，禁止划走后台绕过，强制拉回时之轮破冰核销",
                shouldSuppressFloatingOverlays = true,
                shouldPullBackToSanctuary = true,
            )
        }

        val portalActive = input.sanctuaryMode != SanctuaryEnforcementMode.OFF && !input.sanctuaryTrialPaused
        if (portalActive && !input.isSafeOrWhitelisted && !input.isGeminiOrHelper && input.isBlacklistedOrOutsidePortal) {
            val useSanctuary = input.sanctuaryMode == SanctuaryEnforcementMode.STRICT_PORTAL ||
                (input.sanctuaryMode == SanctuaryEnforcementMode.TRIAL_SOFT)
            return if (useSanctuary) {
                SurfaceArbitrationVerdict(
                    surface = ArbitratedSurfaceKind.SANCTUARY_PORTAL_PULLBACK,
                    priority = 3,
                    reason = "模式(${input.sanctuaryMode.code})拦截越界应用[$front]，切入正向时之轮入口",
                    shouldSuppressFloatingOverlays = true,
                    shouldPullBackToSanctuary = true,
                )
            } else {
                SurfaceArbitrationVerdict(
                    surface = ArbitratedSurfaceKind.ACCESSIBILITY_GUARD_OVERLAY,
                    priority = 3,
                    reason = "传统守卫拦截[$front]",
                    shouldSuppressFloatingOverlays = false,
                    shouldPullBackToSanctuary = false,
                )
            }
        }

        if (!portalActive && input.isBlacklistedOrOutsidePortal && !input.isSafeOrWhitelisted && !input.isGeminiOrHelper) {
            return SurfaceArbitrationVerdict(
                surface = ArbitratedSurfaceKind.ACCESSIBILITY_GUARD_OVERLAY,
                priority = 3,
                reason = "传统黑名单拦截[$front]",
                shouldSuppressFloatingOverlays = false,
                shouldPullBackToSanctuary = false,
            )
        }

        if (input.liveRequiredMissing && !input.overlayGuardShowing) {
            return SurfaceArbitrationVerdict(
                surface = ArbitratedSurfaceKind.LIVE_REMINDER_CAPSULE,
                priority = 4,
                reason = "Live 未常驻，保留轻量边缘状态胶囊",
                shouldSuppressFloatingOverlays = false,
                shouldPullBackToSanctuary = false,
            )
        }

        return SurfaceArbitrationVerdict(
            surface = ArbitratedSurfaceKind.NONE,
            priority = 5,
            reason = "安全上下文放行",
            shouldSuppressFloatingOverlays = false,
            shouldPullBackToSanctuary = false,
        )
    }
}
