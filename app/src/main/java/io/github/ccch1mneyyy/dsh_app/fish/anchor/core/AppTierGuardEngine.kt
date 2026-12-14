package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

enum class AppTier(val code: String, val label: String) {
    CONSTITUTIONAL_NEVER_BLOCK("constitutional", "第0层 · 宪法永不锁"),
    STUDY_WORK_WHITELIST("study_work", "一类 · 学习工作白名单"),
    LIFE_UTILITY_TIMED("life_utility", "二类 · 生活刚需限时"),
    ENTERTAINMENT_STRICT("entertainment", "三类 · 纯娱乐红区"),
    UNCLASSIFIED_THIRD_PARTY("unclassified", "未归类三方应用"),
}

enum class InterceptAction {
    ALLOW,
    PROMPT_UTILITY_TIMED_PASS,
    BLOCK_ENTERTAINMENT_OR_LOCKED,
    PROMPT_LIVE_TEXT_QUOTA,
}

data class ForegroundGuardContext(
    val frontPackage: String?,
    val ownPackage: String = ProtectedAppPolicy.OWN_PACKAGE,
    val ownUiResumed: Boolean = false,
    val detectedHomePackages: Set<String> = emptySet(),
    val studyWorkPackages: Collection<String> = AppTierGuardEngine.DEFAULT_STUDY_WORK_PACKAGES,
    val lifeUtilityPackages: Collection<String> = AppTierGuardEngine.DEFAULT_LIFE_UTILITY_PACKAGES,
    val entertainmentPackages: Collection<String> = AppTierGuardEngine.DEFAULT_ENTERTAINMENT_PACKAGES,
    val extraSafePackages: Collection<String> = emptyList(),
    val defensiveLockActive: Boolean = true,
    val activePassPkg: String = "",
    val activePassUntilMs: Long = 0L,
    val nowMs: Long = System.currentTimeMillis(),
    val circuitBreakerPaused: Boolean = false,
    val liveOnline: Boolean = false,
    val liveTextQuotaBlocked: Boolean = false,
    val dynamicOrganPackages: Set<String> = emptySet(),
)

data class ForegroundGuardDecision(
    val action: InterceptAction,
    val tier: AppTier,
    val reason: String,
    val triggerCircuitBreakerCheck: Boolean = false,
)

/**
 * Prevents infinite self-locking loops when an OEM launcher or permission sheet triggers rapid intercepts.
 * If >= 5 intercepts happen within 3 seconds, pauses interception for 60 seconds and records the offending package.
 */
class InterceptCircuitBreaker(
    private val windowMs: Long = 3_000L,
    private val maxHitsInWindow: Int = 5,
    private val pauseDurationMs: Long = 60_000L,
) {
    private val hitTimestamps = ArrayDeque<Long>()
    @Volatile var pausedUntilMs: Long = 0L
        private set
    @Volatile var lastTrippedPkg: String = ""
        private set

    fun isPaused(nowMs: Long = System.currentTimeMillis()): Boolean = nowMs < pausedUntilMs

    /** Returns true if this hit just tripped the circuit breaker. */
    fun recordInterceptHit(pkg: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (isPaused(nowMs)) return false
        hitTimestamps.addLast(nowMs)
        while (hitTimestamps.isNotEmpty() && nowMs - hitTimestamps.first() > windowMs) {
            hitTimestamps.removeFirst()
        }
        if (hitTimestamps.size >= maxHitsInWindow) {
            hitTimestamps.clear()
            pausedUntilMs = nowMs + pauseDurationMs
            lastTrippedPkg = pkg
            return true
        }
        return false
    }

    fun reset() {
        hitTimestamps.clear()
        pausedUntilMs = 0L
        lastTrippedPkg = ""
    }
}

/**
 * Pure JVM-testable V9 4-tier foreground guard engine:
 * - Tier 0: Constitutional Never-Block (Launchers, Gallery, Files, Phone, SMS, Camera, IME, WeChat, Alipay, VPNs, Gemini, Own UI)
 * - Tier 1: Study / Work Whitelist (Allowed during locked study hours)
 * - Tier 2: Life Utility Timed (IdleFish, Meituan, Taobao, Maps, Browsers -> floating 3m/5m pass strip)
 * - Tier 3+: Entertainment / Unclassified (Strictly blocked in lockdown; requires earned bank pass)
 */
object AppTierGuardEngine {
    const val TAILSCALE_PACKAGE = "com.tailscale.ipn"

    private val IME_RE = Regex("(\\.ime($|_|\\.)|doubao.*ime|bytedance.*ime|larus.*ime|inputmethod|\\.input($|_|\\.)|keyboard|gboard|sogou|baidu\\.input|iflytek|wetype)")
    private val LAUNCHER_RE = Regex("(launcher|\\.home$|trebuchet|home\\.launcher)")

    val STRICT_CONSTITUTIONAL_PACKAGES: Set<String> = buildSet {
        add(ProtectedAppPolicy.OWN_PACKAGE)
        add(ProtectedAppPolicy.SHIZUKU_PACKAGE)
        addAll(ProtectedAppPolicy.GEMINI_PACKAGES)
        addAll(ProtectedAppPolicy.GEMINI_HELPER_PACKAGES)
        addAll(ProtectedAppPolicy.PHONE_AND_SMS_PACKAGES)
        addAll(ProtectedAppPolicy.MEDIA_AND_VERIFY_PACKAGES)
        addAll(ProtectedAppPolicy.SYSTEM_CORE_PACKAGES)
        addAll(ProtectedAppPolicy.SYSTEM_BROWSER_PACKAGES)
        addAll(ProtectedAppPolicy.SYSTEM_UTILITY_PACKAGES)
        add("com.tencent.mm")
        add("com.eg.android.AlipayGphone")
        add("com.vivo.upslide")
        add("com.vivo.smartmultiwindow")
        add("com.vivo.floatingwindow")
        add("com.android.settings")
        add("com.android.systemui")
        add("com.miui.home")
        add("com.oppo.launcher")
        add("com.huawei.android.launcher")
        add("com.hihonor.android.launcher")
        add("com.sec.android.app.launcher")
        add("com.google.android.apps.nexuslauncher")
        add("com.realme.launcher")
        add("com.oneplus.launcher")
        add("moe.nb4a")
        add("io.nekohasekai.sfa")
        add("io.nekohasekai.sagernet")
        add("com.v2ray.ang")
        add("com.github.kr328.clash")
        add("com.github.metacubex.clash.meta")
        add("com.bytedance.android.doubaoime")
        add("com.vivo.share")
        add("com.vivo.clipboard")
        add("com.android.gallery")
        add("com.miui.gallery")
        add("com.coloros.gallery3d")
        add(TAILSCALE_PACKAGE)
    }

    val DEFAULT_STUDY_WORK_PACKAGES: List<String> = listOf(
        "com.fenbi.android.servant",
        "com.fenbi.android.solar",
        "com.fenbi.android.leo",
        "com.fenbi.android.zhenti",
        "com.huatu.handclass",
        "com.huatu.ztk",
        "com.huatu.handheld_huatu",
        "com.offcn.android",
        "md.obsidian",
        "notion.id",
        "com.tencent.androidqqmail",
        "com.ichi2.anki",
        "com.anki.droid",
        "cn.wps.moffice_eng",
        "com.baidu.netdisk",
        "com.termux",
        "com.hpbr.bosszhipin",
        "com.youdao.dict",
        "com.eusoft.eudic",
    )

    val DEFAULT_LIFE_UTILITY_PACKAGES: List<String> = listOf(
        "com.taobao.idlefish",
        "com.sankuai.meituan",
        "com.sankuai.meituan.takeoutnew",
        "me.ele",
        "com.taobao.taobao",
        "com.xunmeng.pinduoduo",
        "com.jingdong.app.mall",
        "com.autonavi.minimap",
        "com.baidu.BaiduMap",
        "com.cainiao.wireless",
        "com.MobileTicket",
        "com.sdu.didi.psnger",
        "com.android.chrome",
        "com.microsoft.emmx",
        "com.quark.browser",
    )

    val DEFAULT_ENTERTAINMENT_PACKAGES: List<String> = buildList {
        addAll(ProtectedAppPolicy.DEFAULT_L4_BLACKLIST)
        add("com.baidu.tieba")
        add("com.hupu.games")
        add("com.douban.frodo")
        add("com.taptap")
    }.distinct()

    fun isConstitutionalPackage(
        pkg: String?,
        ownPackage: String = ProtectedAppPolicy.OWN_PACKAGE,
        detectedHomePackages: Set<String> = emptySet(),
        extraSafePackages: Collection<String> = emptyList(),
        dynamicImePackages: Set<String> = emptySet(),
        dynamicSystemTransientPackages: Set<String> = emptySet(),
        dynamicOrganPackages: Set<String> = emptySet(),
    ): Boolean {
        val clean = pkg?.trim().orEmpty()
        if (clean.isEmpty()) return true
        if (clean == ownPackage || clean in STRICT_CONSTITUTIONAL_PACKAGES) return true
        if (clean in dynamicImePackages || clean in dynamicSystemTransientPackages || clean in dynamicOrganPackages) return true
        if (clean in detectedHomePackages) return true
        if (ProtectedAppPolicy.isCameraQrOrPermissionPackage(clean)) return true
        if (extraSafePackages.any { it.trim() == clean }) return true
        val low = clean.lowercase()
        if (IME_RE.containsMatchIn(low) || LAUNCHER_RE.containsMatchIn(low)) return true
        if (low.startsWith("com.android.providers.")) return true
        return false
    }

    fun classifyPackage(
        pkg: String?,
        ownPackage: String = ProtectedAppPolicy.OWN_PACKAGE,
        detectedHomePackages: Set<String> = emptySet(),
        studyWorkPackages: Collection<String> = DEFAULT_STUDY_WORK_PACKAGES,
        lifeUtilityPackages: Collection<String> = DEFAULT_LIFE_UTILITY_PACKAGES,
        entertainmentPackages: Collection<String> = DEFAULT_ENTERTAINMENT_PACKAGES,
        extraSafePackages: Collection<String> = emptyList(),
        dynamicImePackages: Set<String> = emptySet(),
        dynamicSystemTransientPackages: Set<String> = emptySet(),
        dynamicOrganPackages: Set<String> = emptySet(),
    ): AppTier {
        val clean = pkg?.trim().orEmpty()
        if (clean.isEmpty()) return AppTier.CONSTITUTIONAL_NEVER_BLOCK
        if (isConstitutionalPackage(
                clean,
                ownPackage,
                detectedHomePackages,
                extraSafePackages,
                dynamicImePackages,
                dynamicSystemTransientPackages,
                dynamicOrganPackages,
            )
        ) {
            return AppTier.CONSTITUTIONAL_NEVER_BLOCK
        }
        if (studyWorkPackages.any { it.trim() == clean }) return AppTier.STUDY_WORK_WHITELIST
        if (lifeUtilityPackages.any { it.trim() == clean }) return AppTier.LIFE_UTILITY_TIMED
        if (entertainmentPackages.any { it.trim() == clean }) return AppTier.ENTERTAINMENT_STRICT
        return AppTier.UNCLASSIFIED_THIRD_PARTY
    }

    fun evaluateForeground(ctx: ForegroundGuardContext): ForegroundGuardDecision {
        if (ctx.ownUiResumed) {
            return ForegroundGuardDecision(
                action = InterceptAction.ALLOW,
                tier = AppTier.CONSTITUTIONAL_NEVER_BLOCK,
                reason = "语锚自身页面前台互保放行",
            )
        }
        val clean = ctx.frontPackage?.trim().orEmpty()
        if (clean.isEmpty()) {
            return ForegroundGuardDecision(
                action = InterceptAction.ALLOW,
                tier = AppTier.CONSTITUTIONAL_NEVER_BLOCK,
                reason = "空包名默认安全放行",
            )
        }
        val tier = classifyPackage(
            pkg = clean,
            ownPackage = ctx.ownPackage,
            detectedHomePackages = ctx.detectedHomePackages,
            studyWorkPackages = ctx.studyWorkPackages,
            lifeUtilityPackages = ctx.lifeUtilityPackages,
            entertainmentPackages = ctx.entertainmentPackages,
            extraSafePackages = ctx.extraSafePackages,
            dynamicOrganPackages = ctx.dynamicOrganPackages,
        )

        if (tier == AppTier.CONSTITUTIONAL_NEVER_BLOCK) {
            if (clean == ProtectedAppPolicy.GEMINI_PACKAGE && ctx.liveTextQuotaBlocked && !ctx.liveOnline) {
                return ForegroundGuardDecision(
                    action = InterceptAction.PROMPT_LIVE_TEXT_QUOTA,
                    tier = tier,
                    reason = "Gemini 文字配额已耗尽：请先开启 Gemini Live / 共享屏幕补充额度（2 分钟 Live = 1 分钟文字）",
                )
            }
            return ForegroundGuardDecision(
                action = InterceptAction.ALLOW,
                tier = tier,
                reason = "第0层宪法保护放行",
            )
        }

        if (ctx.circuitBreakerPaused) {
            return ForegroundGuardDecision(
                action = InterceptAction.ALLOW,
                tier = tier,
                reason = "防死循环熔断保护窗内暂缓拦截",
            )
        }

        if (ctx.activePassPkg.isNotBlank() && ctx.activePassPkg == clean && ctx.nowMs < ctx.activePassUntilMs) {
            val remSec = ((ctx.activePassUntilMs - ctx.nowMs) / 1000L).coerceAtLeast(1L)
            return ForegroundGuardDecision(
                action = InterceptAction.ALLOW,
                tier = tier,
                reason = "单 App 限时通行证有效（剩 ${remSec}s）",
            )
        }

        return when (tier) {
            AppTier.STUDY_WORK_WHITELIST -> ForegroundGuardDecision(
                action = InterceptAction.ALLOW,
                tier = tier,
                reason = "一类学习工作白名单放行",
            )
            AppTier.LIFE_UTILITY_TIMED -> if (ctx.defensiveLockActive) {
                ForegroundGuardDecision(
                    action = InterceptAction.PROMPT_UTILITY_TIMED_PASS,
                    tier = tier,
                    reason = "二类生活刚需：请先选择 3 分钟或 5 分钟限时办事，到点强制收回",
                )
            } else {
                ForegroundGuardDecision(
                    action = InterceptAction.ALLOW,
                    tier = tier,
                    reason = "非锁机态生活刚需放行",
                )
            }
            AppTier.ENTERTAINMENT_STRICT -> if (ctx.defensiveLockActive) {
                ForegroundGuardDecision(
                    action = InterceptAction.BLOCK_ENTERTAINMENT_OR_LOCKED,
                    tier = tier,
                    reason = "三类娱乐红区冻结中：须用 10 分钟硬验收攒够存款后再单 App 放行",
                    triggerCircuitBreakerCheck = true,
                )
            } else {
                ForegroundGuardDecision(
                    action = InterceptAction.BLOCK_ENTERTAINMENT_OR_LOCKED,
                    tier = tier,
                    reason = "三类纯娱乐必须主动申请限时放风票据，绝不允许无计时自由刷屏",
                    triggerCircuitBreakerCheck = true,
                )
            }
            AppTier.UNCLASSIFIED_THIRD_PARTY -> if (ctx.defensiveLockActive) {
                ForegroundGuardDecision(
                    action = InterceptAction.BLOCK_ENTERTAINMENT_OR_LOCKED,
                    tier = tier,
                    reason = "锁机期间未归类应用默认拦截（若确为正事或刚需，请在「防线」页归类）",
                    triggerCircuitBreakerCheck = true,
                )
            } else {
                ForegroundGuardDecision(
                    action = InterceptAction.ALLOW,
                    tier = tier,
                    reason = "非锁机态未归类应用放行",
                )
            }
            AppTier.CONSTITUTIONAL_NEVER_BLOCK -> ForegroundGuardDecision(
                action = InterceptAction.ALLOW,
                tier = tier,
                reason = "宪法放行",
            )
        }
    }
}
