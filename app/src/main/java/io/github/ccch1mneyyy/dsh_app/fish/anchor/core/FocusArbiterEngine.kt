package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Three companion modes covering user's real Gemini habits:
 * - TEXT_HOME: Keeping Gemini App / chat homepage in foreground counts as active companion (never quota-blocked).
 * - SCREEN_SHARE: Requires live screen-sharing / virtual display / screen share chip.
 * - GUIDED_VISION: Adapted for Accessibility "随行视界" / camera live vision stream.
 */
enum class CompanionMode(val code: String, val label: String, val shortHint: String) {
    TEXT_HOME("text_home", "文字主页常驻", "保持 Gemini 主页在前台即算伴航，适合纯文字深聊"),
    SCREEN_SHARE("screen_share", "屏幕共享伴航", "需开启投屏 / 屏幕共享，离开即按 8s 规则抓回"),
    GUIDED_VISION("guided_vision", "随行视界视觉", "适配无障碍「随行视界」实时视觉与 Live 语音"),
    ;

    companion object {
        fun fromCode(raw: String?): CompanionMode =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: TEXT_HOME
    }
}

/**
 * Dual-layer dynamic whitelist profiles (Mindful / DigiPaws inspired):
 * - Outside a focused slice: GENERAL_STUDY (all configured Tier 1 apps permitted).
 * - Inside a focused slice: narrows strictly to 2-3 task-relevant tools so user cannot drift inside study apps.
 */
enum class WorkProfile(
    val code: String,
    val label: String,
    val narrowedPackages: List<String>,
) {
    GENERAL_STUDY("general_study", "日常普适学习", emptyList()),
    DRILL_EXAM(
        "drill_exam",
        "刷题专用台",
        listOf(
            "com.fenbi.android.servant",
            "com.fenbi.android.solar",
            "com.fenbi.android.leo",
            "com.fenbi.android.zhenti",
            "com.huatu.handclass",
            "com.huatu.ztk",
            "com.huatu.handheld_huatu",
            "com.offcn.android",
            "com.youdao.dict",
            "com.eusoft.eudic",
        ),
    ),
    WRITING_RESEARCH(
        "writing_research",
        "写作沉淀台",
        listOf(
            "md.obsidian",
            "cn.wps.moffice_eng",
            "com.baidu.netdisk",
            "com.ichi2.anki",
            "com.anki.droid",
            "com.termux",
            "com.youdao.dict",
            "com.eusoft.eudic",
        ),
    ),
    PAPER_LIVE_ONLY("paper_live", "纸笔 / 纯伴航", emptyList()),
    ;

    companion object {
        fun fromCode(raw: String?): WorkProfile =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: GENERAL_STUDY
    }
}

enum class ArbiterDecisionKind {
    ALLOW,
    SHOW_UTILITY_TIMED_PASS,
    SHOW_UNCLASSIFIED_TRIAGE,
    SHOW_EXIT_CATCH_BACK,
    SHOW_APP_HOPPING_SNIPER,
    SHOW_HARD_BRICK_BLOCK,
}

data class ArbiterContext(
    val frontPackage: String?,
    val ownPackage: String = ProtectedAppPolicy.OWN_PACKAGE,
    val ownUiResumed: Boolean = false,
    val detectedHomePackages: Set<String> = emptySet(),
    val studyWorkPackages: Collection<String> = AppTierGuardEngine.DEFAULT_STUDY_WORK_PACKAGES,
    val lifeUtilityPackages: Collection<String> = AppTierGuardEngine.DEFAULT_LIFE_UTILITY_PACKAGES,
    val entertainmentPackages: Collection<String> = AppTierGuardEngine.DEFAULT_ENTERTAINMENT_PACKAGES,
    val extraSafePackages: Collection<String> = emptyList(),
    val dynamicImePackages: Set<String> = emptySet(),
    val dynamicOrganPackages: Set<String> = emptySet(),
    val companionMode: CompanionMode = CompanionMode.TEXT_HOME,
    val companionEnforced: Boolean = false,
    val catchBack8sEnabled: Boolean = true,
    val silentFlip3mEnabled: Boolean = true,
    val defensiveLockActive: Boolean = true,
    val activeFocusSliceRunning: Boolean = false,
    val activeWorkProfile: WorkProfile = WorkProfile.GENERAL_STUDY,
    val micOrVoiceLiveActive: Boolean = false,
    val screenShareActive: Boolean = false,
    val cameraLiveActive: Boolean = false,
    val connectingProtectUntilMs: Long = 0L,
    val lastCompanionSeenMs: Long = 0L,
    val activePassPkg: String = "",
    val activePassUntilMs: Long = 0L,
    val circuitBreakerPaused: Boolean = false,
    val hoppingDriftDetected: Boolean = false,
    val recentHopCount: Int = 0,
    val consecutiveLockHits: Int = 0,
    val silentFlipUntilMs: Long = 0L,
    val guidedVisionOverlayActive: Boolean = false,
    val mediaMutualYieldActive: Boolean = false,
    val mediaYieldReason: String = "",
    val dayPhase: DayPhase = DayPhase.ACTIVE_FLOW,
    val emergencyReceiptPending: Boolean = false,
    val nowMs: Long = System.currentTimeMillis(),
)

data class ArbiterDecision(
    val kind: ArbiterDecisionKind,
    val tier: AppTier,
    val companionSatisfied: Boolean,
    val awayFromCompanionSec: Int,
    val forceSilentFlipSec: Int = 0,
    val reason: String,
    val triggerCircuitBreakerCheck: Boolean = false,
)

/**
 * Innovation #1: Anti-Hopping Drift Detector.
 * Prevents users from escaping work by rapidly bouncing across whitelisted/safe apps.
 * Triggers if distinct non-home/non-Gemini app switches hit >= maxSwitches inside windowMs (3m).
 */
class AppHoppingDetector(
    private val windowMs: Long = 180_000L,
    private val maxSwitches: Int = 6,
) {
    private val events = ArrayDeque<Pair<Long, String>>()
    private var lastPkg: String = ""

    fun recordForeground(
        pkg: String,
        ignoredPackages: Set<String>,
        nowMs: Long = System.currentTimeMillis(),
    ): Pair<Boolean, Int> {
        val clean = pkg.trim()
        if (clean.isEmpty() || clean in ignoredPackages) return false to 0
        if (clean == lastPkg) {
            prune(nowMs)
            return (events.size >= maxSwitches) to events.size
        }
        lastPkg = clean
        events.addLast(nowMs to clean)
        prune(nowMs)
        val distinctApps = events.map { it.second }.toSet().size
        val hopped = events.size >= maxSwitches && distinctApps >= 3
        return hopped to events.size
    }

    private fun prune(nowMs: Long) {
        while (events.isNotEmpty() && nowMs - events.first().first > windowMs) {
            events.removeFirst()
        }
    }

    fun reset() {
        events.clear()
        lastPkg = ""
    }
}

/**
 * Single Active Arbiter (V10 convergence):
 * Replaces 5 competing locks & 4 overlapping guards with one deterministic pipeline:
 * 0. Constitutional never-lock baseline (phone, SMS, settings, payments, launchers, own UI)
 * 1. Valid timed single-app pass
 * 2. Companion catch-back (>8s outside Gemini/Live when companionEnforced)
 * 3. WorkProfile narrowed whitelist during active focus slice
 * 4. Anti-hopping sniper when bouncing across apps
 * 5. Tier 2 timed utility strip (3m/5m) & Tier 3/Unclassified hard lock (+3-hit 3m silent flip)
 */
object FocusArbiterEngine {
    const val EXIT_CATCH_BACK_THRESHOLD_SEC = 8
    const val SILENT_FLIP_DURATION_SEC = 180

    private val ESSENTIALS_NEVER_CATCH_BACK: Set<String> = buildSet {
        addAll(ProtectedAppPolicy.PHONE_AND_SMS_PACKAGES)
        addAll(ProtectedAppPolicy.MEDIA_AND_VERIFY_PACKAGES)
        addAll(ProtectedAppPolicy.GEMINI_PACKAGES)
        add(ProtectedAppPolicy.OWN_PACKAGE)
        add(ProtectedAppPolicy.SHIZUKU_PACKAGE)
        add("com.android.settings")
        add("com.android.permissioncontroller")
        add("com.google.android.permissioncontroller")
        add("com.vivo.permissionmanager")
        add("com.eg.android.AlipayGphone")
        add("moe.nb4a")
        add("io.nekohasekai.sfa")
        add("io.nekohasekai.sagernet")
        add("com.v2ray.ang")
        add("com.github.kr328.clash")
        add("com.github.metacubex.clash.meta")
        add(AppTierGuardEngine.TAILSCALE_PACKAGE)
    }

    fun isCompanionSatisfied(ctx: ArbiterContext): Boolean {
        val frontInGemini = (ctx.frontPackage?.trim().orEmpty()) in ProtectedAppPolicy.GEMINI_PACKAGES
        return when (ctx.companionMode) {
            CompanionMode.TEXT_HOME -> frontInGemini || ctx.micOrVoiceLiveActive || ctx.screenShareActive || ctx.cameraLiveActive || ctx.guidedVisionOverlayActive
            CompanionMode.SCREEN_SHARE -> ctx.screenShareActive
            CompanionMode.GUIDED_VISION -> ctx.cameraLiveActive || ctx.screenShareActive || ctx.micOrVoiceLiveActive || ctx.guidedVisionOverlayActive
        }
    }

    fun computeRemainingSilentFlipSec(
        silentFlip3mEnabled: Boolean,
        consecutiveLockHits: Int,
        silentFlipUntilMs: Long,
        nowMs: Long,
    ): Int {
        if (!silentFlip3mEnabled) return 0
        if (silentFlipUntilMs > nowMs) {
            return ((silentFlipUntilMs - nowMs + 999L) / 1000L).toInt().coerceAtLeast(1)
        }
        return if (consecutiveLockHits >= 3) SILENT_FLIP_DURATION_SEC else 0
    }

    /**
     * Strictly strips Tier 1 (study/work) & Tier 2 (life utility) from OS-level Shizuku pm suspend targets,
     * ensuring Tier 2 utility apps launch cleanly so Accessibility can show the 3m/5m Porcelain timed pass.
     */
    fun sanitizeTier3OnlyFreezeTargets(
        blacklistPackages: Collection<String>,
        lifeUtilityPackages: Collection<String>,
        studyWorkPackages: Collection<String>,
        extraSafePackages: Collection<String>,
        ownPackage: String,
    ): List<String> = ProtectedAppPolicy.sanitizeFreezeTargets(
        configuredBlacklist = blacklistPackages,
        ownPackage = ownPackage,
        extraSafePkgs = extraSafePackages + studyWorkPackages + lifeUtilityPackages,
    )

    fun resolveContextualRewardKind(
        stageCode: String?,
        cognitiveKindName: String?,
        triggerReason: String,
        hasCustomPayload: Boolean,
    ): RewardModalKind {
        if (hasCustomPayload) {
            return when {
                triggerReason.contains("排雷") || triggerReason.contains("现实") -> RewardModalKind.INFO_RADAR_CAPTURE
                triggerReason.contains("Gemini") -> RewardModalKind.FORCE_GEMINI_HANDOFF
                triggerReason.contains("专注") -> RewardModalKind.PLAN_SLICE_EDIT
                else -> RewardModalKind.PROACTIVE_QA
            }
        }
        if (!stageCode.isNullOrBlank()) {
            return when (stageCode) {
                FeaturePushStage.FOCUS_LAUNCHPAD.code -> RewardModalKind.PLAN_SLICE_EDIT
                FeaturePushStage.GEMINI_VOICE_STAGE.code -> RewardModalKind.FORCE_GEMINI_HANDOFF
                FeaturePushStage.BREAK_BANK_VAULT.code -> RewardModalKind.ONE_BOX_VERIFY
                else -> RewardModalKind.PROACTIVE_QA
            }
        }
        if (!cognitiveKindName.isNullOrBlank()) {
            return when (cognitiveKindName) {
                ProactiveCardKind.REAL_TASK_PUSH.name, ProactiveCardKind.RADAR_CHECK.name -> RewardModalKind.INFO_RADAR_CAPTURE
                ProactiveCardKind.SCHEDULE_COMMIT.name -> RewardModalKind.PLAN_SLICE_EDIT
                ProactiveCardKind.USAGE_MIRROR.name -> RewardModalKind.ONE_BOX_VERIFY
                else -> RewardModalKind.PROACTIVE_QA
            }
        }
        return RewardModalKind.ONE_BOX_VERIFY
    }

    fun arbitrate(ctx: ArbiterContext): ArbiterDecision {
        val clean = ctx.frontPackage?.trim().orEmpty()
        val companionOk = isCompanionSatisfied(ctx)

        if (ctx.ownUiResumed || clean.isEmpty()) {
            return ArbiterDecision(
                kind = ArbiterDecisionKind.ALLOW,
                tier = AppTier.CONSTITUTIONAL_NEVER_BLOCK,
                companionSatisfied = companionOk,
                awayFromCompanionSec = 0,
                reason = "语锚自身前台互保放行",
            )
        }

        val tier = AppTierGuardEngine.classifyPackage(
            pkg = clean,
            ownPackage = ctx.ownPackage,
            detectedHomePackages = ctx.detectedHomePackages,
            studyWorkPackages = ctx.studyWorkPackages,
            lifeUtilityPackages = ctx.lifeUtilityPackages,
            entertainmentPackages = ctx.entertainmentPackages,
            extraSafePackages = ctx.extraSafePackages,
            dynamicImePackages = ctx.dynamicImePackages,
            dynamicOrganPackages = ctx.dynamicOrganPackages,
        )

        // Strict constitutional core (calls, SMS, settings, payments, gallery, files, IME, Gemini, proxies) NEVER locked
        val hardEssential = clean in ESSENTIALS_NEVER_CATCH_BACK ||
            clean in ctx.extraSafePackages ||
            clean in ctx.dynamicImePackages ||
            clean in ctx.dynamicOrganPackages ||
            AppTierGuardEngine.isConstitutionalPackage(
                clean,
                ctx.ownPackage,
                emptySet(),
                ctx.extraSafePackages,
                ctx.dynamicImePackages,
                emptySet(),
                ctx.dynamicOrganPackages,
            ) &&
            clean !in ctx.detectedHomePackages &&
            tier == AppTier.CONSTITUTIONAL_NEVER_BLOCK

        if (hardEssential || ctx.circuitBreakerPaused) {
            return ArbiterDecision(
                kind = ArbiterDecisionKind.ALLOW,
                tier = AppTier.CONSTITUTIONAL_NEVER_BLOCK,
                companionSatisfied = companionOk,
                awayFromCompanionSec = 0,
                reason = if (ctx.circuitBreakerPaused) "防误锁熔断暂缓窗口" else "第0层宪法底层绝对免锁",
            )
        }

        // Timed utility/entertainment pass actively running -> allow target app immediately
        if (ctx.activePassPkg.isNotBlank() && ctx.activePassPkg == clean && ctx.nowMs < ctx.activePassUntilMs) {
            val remSec = ((ctx.activePassUntilMs - ctx.nowMs) / 1000L).coerceAtLeast(1L)
            return ArbiterDecision(
                kind = ArbiterDecisionKind.ALLOW,
                tier = tier,
                companionSatisfied = companionOk || ctx.mediaMutualYieldActive,
                awayFromCompanionSec = 0,
                reason = "单 App 限时票据有效（剩 ${remSec}s）",
            )
        }

        // Away-from-companion catch-back check (> 8s) when companionEnforced is active
        // Suppressed cleanly during Option A Media Mutual Yield, Midday Buffer, and Bedtime Shield!
        val quietOrYieldActive = ctx.mediaMutualYieldActive ||
            ctx.dayPhase == DayPhase.BEDTIME_SHIELD ||
            ctx.dayPhase == DayPhase.MIDDAY_BUFFER
        val inConnectingGuard = ctx.nowMs < ctx.connectingProtectUntilMs
        val awaySec = if (!companionOk && !quietOrYieldActive && ctx.lastCompanionSeenMs > 0L && ctx.nowMs >= ctx.lastCompanionSeenMs) {
            ((ctx.nowMs - ctx.lastCompanionSeenMs) / 1000L).toInt()
        } else 0

        if (ctx.companionEnforced &&
            ctx.catchBack8sEnabled &&
            !companionOk &&
            !quietOrYieldActive &&
            !inConnectingGuard &&
            awaySec >= EXIT_CATCH_BACK_THRESHOLD_SEC &&
            tier != AppTier.LIFE_UTILITY_TIMED
        ) {
            val allowedByFocusedStudyProfile = ctx.activeFocusSliceRunning &&
                ctx.activeWorkProfile != WorkProfile.PAPER_LIVE_ONLY &&
                isPermittedUnderProfile(clean, ctx.activeWorkProfile, ctx.studyWorkPackages)
            if (!allowedByFocusedStudyProfile) {
                return ArbiterDecision(
                    kind = ArbiterDecisionKind.SHOW_EXIT_CATCH_BACK,
                    tier = tier,
                    companionSatisfied = false,
                    awayFromCompanionSec = awaySec,
                    reason = "离开 Gemini ${ctx.companionMode.label} 已 ${awaySec} 秒（规则阈值 ${EXIT_CATCH_BACK_THRESHOLD_SEC}s）",
                    triggerCircuitBreakerCheck = true,
                )
            }
        }

        // Launcher home screen is constitutional never-brick unless caught-back above
        if (tier == AppTier.CONSTITUTIONAL_NEVER_BLOCK) {
            return ArbiterDecision(
                kind = ArbiterDecisionKind.ALLOW,
                tier = tier,
                companionSatisfied = companionOk,
                awayFromCompanionSec = awaySec,
                reason = "第0层桌面与基础服务放行",
            )
        }

        // Focused WorkProfile narrowing check (Study apps outside active profile become locked)
        if (ctx.activeFocusSliceRunning && ctx.activeWorkProfile != WorkProfile.GENERAL_STUDY) {
            if (!isPermittedUnderProfile(clean, ctx.activeWorkProfile, ctx.studyWorkPackages)) {
                return if (tier == AppTier.LIFE_UTILITY_TIMED) {
                    ArbiterDecision(
                        kind = ArbiterDecisionKind.SHOW_UTILITY_TIMED_PASS,
                        tier = tier,
                        companionSatisfied = companionOk,
                        awayFromCompanionSec = awaySec,
                        reason = "当前为「${ctx.activeWorkProfile.label}」切片：仅限本场景核心工具，刚需可申请 3/5m 放行",
                    )
                } else {
                    val flip = computeRemainingSilentFlipSec(ctx.silentFlip3mEnabled, ctx.consecutiveLockHits, ctx.silentFlipUntilMs, ctx.nowMs)
                    ArbiterDecision(
                        kind = ArbiterDecisionKind.SHOW_HARD_BRICK_BLOCK,
                        tier = tier,
                        companionSatisfied = companionOk,
                        awayFromCompanionSec = awaySec,
                        forceSilentFlipSec = flip,
                        reason = "当前正锁定在「${ctx.activeWorkProfile.label}」：此 App 不在当前场景台内，防止伪学习横跳",
                        triggerCircuitBreakerCheck = true,
                    )
                }
            }
        }

        // App-hopping drift sniper
        if (ctx.hoppingDriftDetected && tier != AppTier.LIFE_UTILITY_TIMED) {
            return ArbiterDecision(
                kind = ArbiterDecisionKind.SHOW_APP_HOPPING_SNIPER,
                tier = tier,
                companionSatisfied = companionOk,
                awayFromCompanionSec = awaySec,
                reason = "近 3 分钟已在可用应用间频繁切换 ${ctx.recentHopCount} 次，触发防绕路截停",
                triggerCircuitBreakerCheck = true,
            )
        }

        // Standard 3-tier enforcement
        return when (tier) {
            AppTier.STUDY_WORK_WHITELIST -> ArbiterDecision(
                kind = ArbiterDecisionKind.ALLOW,
                tier = tier,
                companionSatisfied = companionOk,
                awayFromCompanionSec = awaySec,
                reason = "一类学习工作白名单放行",
            )
            AppTier.LIFE_UTILITY_TIMED -> if (ctx.defensiveLockActive) {
                ArbiterDecision(
                    kind = ArbiterDecisionKind.SHOW_UTILITY_TIMED_PASS,
                    tier = tier,
                    companionSatisfied = companionOk,
                    awayFromCompanionSec = awaySec,
                    reason = "二类生活刚需：请选取 3 分钟或 5 分钟限时票据，到点强力收回",
                )
            } else {
                ArbiterDecision(
                    kind = ArbiterDecisionKind.ALLOW,
                    tier = tier,
                    companionSatisfied = companionOk,
                    awayFromCompanionSec = awaySec,
                    reason = "非锁机期生活刚需放行",
                )
            }
            AppTier.ENTERTAINMENT_STRICT -> {
                val flip = computeRemainingSilentFlipSec(ctx.silentFlip3mEnabled, ctx.consecutiveLockHits, ctx.silentFlipUntilMs, ctx.nowMs)
                ArbiterDecision(
                    kind = ArbiterDecisionKind.SHOW_HARD_BRICK_BLOCK,
                    tier = tier,
                    companionSatisfied = companionOk,
                    awayFromCompanionSec = awaySec,
                    forceSilentFlipSec = flip,
                    reason = "三类纯娱乐红区冻结中：必须通过 10m 验收或奖励轮盘兑换单 App 限时放风",
                    triggerCircuitBreakerCheck = true,
                )
            }
            AppTier.UNCLASSIFIED_THIRD_PARTY -> if (inConnectingGuard) {
                ArbiterDecision(
                    kind = ArbiterDecisionKind.ALLOW,
                    tier = tier,
                    companionSatisfied = true,
                    awayFromCompanionSec = 0,
                    reason = "Gemini 拉起缓冲窗内放行中间拉起服务",
                )
            } else if (ctx.defensiveLockActive || ctx.dayPhase == DayPhase.BEDTIME_SHIELD) {
                ArbiterDecision(
                    kind = ArbiterDecisionKind.SHOW_UNCLASSIFIED_TRIAGE,
                    tier = tier,
                    companionSatisfied = companionOk || quietOrYieldActive,
                    awayFromCompanionSec = awaySec,
                    reason = "未归类三方应用（$clean）：请 1 秒定性为免锁系统/学习/限时或交由 Gemini 批放行",
                    triggerCircuitBreakerCheck = false,
                )
            } else {
                ArbiterDecision(
                    kind = ArbiterDecisionKind.ALLOW,
                    tier = tier,
                    companionSatisfied = companionOk || quietOrYieldActive,
                    awayFromCompanionSec = awaySec,
                    reason = "非锁机期未归类应用放行",
                )
            }
            AppTier.CONSTITUTIONAL_NEVER_BLOCK -> ArbiterDecision(
                kind = ArbiterDecisionKind.ALLOW,
                tier = tier,
                companionSatisfied = companionOk,
                awayFromCompanionSec = awaySec,
                reason = "宪法底层放行",
            )
        }
    }

    fun isPermittedUnderProfile(
        pkg: String,
        profile: WorkProfile,
        generalStudyPkgs: Collection<String>,
    ): Boolean = when (profile) {
        WorkProfile.GENERAL_STUDY -> generalStudyPkgs.any { it.trim() == pkg }
        WorkProfile.PAPER_LIVE_ONLY -> false
        WorkProfile.DRILL_EXAM, WorkProfile.WRITING_RESEARCH -> profile.narrowedPackages.any { it == pkg }
    }
}
