package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Pure JVM-testable 3-tier app governance & Shizuku `pm suspend` policy:
 * - L1 Dead-Lock Blacklist (`freezeBlacklistPackages`): frozen hard in focus, NEVER eligible for single-app permit.
 * - L2 Study Tool Whitelist (`toolWhitelistPackages`): always allowed during FOCUS_BLOCK & never suspended.
 * - L3 Gray-Zone High-Risk Mix (`grayZonePackages`, e.g., Bilibili, Xianyu):
 *   frozen by default during focus, ONLY single-app unfrozen via high-friction AI permit.
 * - Essential Life Immunity (`ESSENTIAL_LIFE_PACKAGES`, e.g., WeChat, Alipay, Browsers): never frozen unless explicitly added to L1 blacklist.
 */
object PackageFreezePolicy {
    private val VALID_PKG_RE = Regex("^[a-zA-Z0-9._]{3,120}$")

    // L1 Dead-Lock pure entertainment & games (Bilibili intentionally moved to L3 Gray Zone)
    val DEFAULT_FREEZE_BLACKLIST: List<String> = listOf(
        "com.ss.android.ugc.aweme",
        "com.ss.android.ugc.aweme.lite",
        "com.smile.gifmaker",
        "com.kuaishou.nebula",
        "com.xingin.xhs",
        "com.sina.weibo",
        "com.weico.international",
        "com.zhihu.android",
        "com.qiyi.video",
        "com.tencent.qqlive",
        "com.youku.phone",
        "com.hunantv.imgo.activity",
        "com.netease.cloudmusic",
        "com.tencent.qqmusic",
        "com.tencent.tmgp.sgame",
        "com.tencent.tmgp.pubgmhd",
        "com.miHoYo.Yuanshen",
        "com.miHoYo.hkrpg",
        "com.hypergryph.arknights",
    )

    // L3 High-risk mixed apps (useful for study/errands occasionally, high binge risk)
    val DEFAULT_GRAY_ZONE_PACKAGES: List<String> = listOf(
        "tv.danmaku.bili",
        "tv.danmaku.bilibilihd",
        "com.taobao.idlefish",
    )

    // Essential life / communication / payment / browser apps immune from auto-freeze by default
    val ESSENTIAL_LIFE_PACKAGES: List<String> = listOf(
        "com.tencent.mm",
        "com.tencent.mobileqq",
        "com.eg.android.AlipayGphone",
        "com.android.browser",
        "com.vivo.browser",
        "com.android.chrome",
        "org.mozilla.firefox",
        "com.autonavi.minimap",
        "com.sankuai.meituan",
    )

    // L2 Study tool whitelist (Obsidian, Termux, Fenbi, Anki, etc.) - allowed during FOCUS_BLOCK
    val DEFAULT_TOOL_WHITELIST: List<String> = listOf(
        "md.obsidian",
        "com.termux",
        "com.fenbi.android.servant",
        "com.fenbi.android.zhenti",
        "com.huatu.handheld_huatu",
        "com.ichi2.anki",
        "com.anki.droid",
    )

    val NEVER_SUSPEND_GUARD: Set<String> = buildSet {
        add("android")
        add("com.android.systemui")
        add("com.android.settings")
        addAll(SafeForegroundPolicy.OWN_PACKAGES)
        addAll(GeminiNodeMatcher.GEMINI_PACKAGES)
        add("com.google.android.gms")
        addAll(SafeForegroundPolicy.PHONE_PACKAGES)
        addAll(SafeForegroundPolicy.SMS_PACKAGES)
        addAll(SafeForegroundPolicy.ALWAYS_SAFE_SYSTEM_PACKAGES)
        addAll(SafeForegroundPolicy.GEMINI_CAMERA_AND_GALLERY_PACKAGES)
        addAll(SafeForegroundPolicy.LAUNCHER_PACKAGES)
        addAll(SafeForegroundPolicy.PROXY_PACKAGES)
    }

    fun isNeverSuspendProtected(pkg: String?, ownPackage: String = SafeForegroundPolicy.OWN_PACKAGES.first()): Boolean {
        val p = pkg?.trim().orEmpty()
        if (p.isEmpty()) return true
        if (p == ownPackage || p in NEVER_SUSPEND_GUARD) return true
        if (SafeForegroundPolicy.isInputMethodPackage(p)) return true
        if (SafeForegroundPolicy.isLauncherPackage(p)) return true
        if (SafeForegroundPolicy.isPhoneOrSms(p)) return true
        if (SafeForegroundPolicy.isGeminiCompanionMediaPkg(p)) return true
        val low = p.lowercase()
        if (low.startsWith("com.android.providers.") || low == "com.android.shell") return true
        return false
    }

    fun sanitizePackageList(
        configured: Collection<String>,
        ownPackage: String = SafeForegroundPolicy.OWN_PACKAGES.first(),
        maxCount: Int = 64,
    ): List<String> = configured.asSequence()
        .map { it.trim() }
        .filter { VALID_PKG_RE.matches(it) }
        .filterNot { isNeverSuspendProtected(it, ownPackage) }
        .distinct()
        .take(maxCount)
        .toList()

    fun sanitizeFreezeTargets(
        configured: Collection<String>,
        ownPackage: String = SafeForegroundPolicy.OWN_PACKAGES.first(),
    ): List<String> = sanitizePackageList(configured, ownPackage, maxCount = 64)

    fun allFreezeTargets(
        config: AnchorConfig,
        ownPackage: String = SafeForegroundPolicy.OWN_PACKAGES.first(),
        activePermitPkg: String = "",
    ): List<String> {
        val toolSet = (config.toolWhitelistPackages + config.customWhitelistPackages).map { it.trim() }.toSet()
        val blacklistSet = config.freezeBlacklistPackages.map { it.trim() }.toSet()
        val essentialImmune = ESSENTIAL_LIFE_PACKAGES.filterNot { it in blacklistSet }.toSet()
        val permit = activePermitPkg.trim()
        return sanitizePackageList(config.freezeBlacklistPackages + config.grayZonePackages, ownPackage, 96)
            .filterNot { it in toolSet || it in essentialImmune || (permit.isNotEmpty() && it == permit) }
    }

    /**
     * Whitelist-only freeze mode: freezes ALL installed third-party apps except L2 tools,
     * custom whitelist, essential life apps (unless in L1 blacklist), active permit, exam allow-list, and protected system apps.
     */
    fun resolveWhitelistOnlyTargets(
        installedThirdPartyPkgs: Collection<String>,
        config: AnchorConfig,
        ownPackage: String = SafeForegroundPolicy.OWN_PACKAGES.first(),
        activePermitPkg: String = "",
        extraExamAllowed: Collection<String> = emptyList(),
    ): List<String> {
        val blacklistSet = config.freezeBlacklistPackages.map { it.trim() }.toSet()
        val allowed = buildSet {
            addAll(config.toolWhitelistPackages.map { it.trim() })
            addAll(config.customWhitelistPackages.map { it.trim() })
            addAll(extraExamAllowed.map { it.trim() })
            ESSENTIAL_LIFE_PACKAGES.filterNot { it in blacklistSet }.forEach { add(it) }
            val p = activePermitPkg.trim()
            if (p.isNotEmpty()) add(p)
        }
        return sanitizePackageList(
            installedThirdPartyPkgs + config.freezeBlacklistPackages + config.grayZonePackages,
            ownPackage,
            256,
        ).filterNot { it in allowed }
    }

    /**
     * Instant defense when user uninstalls & reinstalls an entertainment app or installs a fresh game:
     * auto-freezes immediately unless inside an unrestricted window or explicitly whitelisted.
     */
    fun shouldAutoFreezeNewInstall(
        pkg: String,
        config: AnchorConfig,
        state: AnchorState,
        ownPackage: String = SafeForegroundPolicy.OWN_PACKAGES.first(),
    ): Boolean {
        val clean = pkg.trim()
        if (!config.lockEnabled || !config.autoFreezeNewInstalls) return false
        if (clean.isEmpty() || !VALID_PKG_RE.matches(clean)) return false
        if (state == AnchorState.FREE_WINDOW || state == AnchorState.REWARD_PASS || state == AnchorState.EMERGENCY_3M) {
            return false
        }
        if (isNeverSuspendProtected(clean, ownPackage)) return false
        if (clean in ESSENTIAL_LIFE_PACKAGES && clean !in config.freezeBlacklistPackages) return false
        if (clean in config.toolWhitelistPackages || clean in config.customWhitelistPackages) return false
        return config.whitelistOnlyFreezeMode ||
            clean in config.freezeBlacklistPackages ||
            clean in config.grayZonePackages
    }

    fun allUnfreezeTargets(
        config: AnchorConfig,
        ownPackage: String = SafeForegroundPolicy.OWN_PACKAGES.first(),
    ): List<String> = sanitizePackageList(
        config.freezeBlacklistPackages +
            config.grayZonePackages +
            DEFAULT_FREEZE_BLACKLIST +
            DEFAULT_GRAY_ZONE_PACKAGES +
            ESSENTIAL_LIFE_PACKAGES,
        ownPackage,
        128,
    )

    fun isGrayZoneEligibleForPermit(pkg: String?, config: AnchorConfig): Boolean {
        val p = pkg?.trim().orEmpty()
        if (p.isEmpty() || !VALID_PKG_RE.matches(p)) return false
        if (p in config.freezeBlacklistPackages) return false // L1 strictly forbids permit!
        return p in config.grayZonePackages
    }

    /**
     * Universal high-friction permit eligibility:
     * Any non-system app that is NOT inside L1 Dead-Lock Blacklist (i.e. both L3 gray-zone AND
     * unlisted necessary utility/errand apps like Alipay, Meituan, 12306, WPS, QQ) can be
     * temporarily approved with purpose + today's usage review.
     */
    fun isPermitEligible(
        pkg: String?,
        config: AnchorConfig,
        ownPackage: String = SafeForegroundPolicy.OWN_PACKAGES.first(),
    ): Boolean {
        val p = pkg?.trim().orEmpty()
        if (p.isEmpty() || !VALID_PKG_RE.matches(p)) return false
        if (p in config.freezeBlacklistPackages) return false
        if (isNeverSuspendProtected(p, ownPackage)) return false
        return true
    }

    fun buildSuspendShellCmd(pkgs: List<String>): String {
        if (pkgs.isEmpty()) return "echo NO_TARGETS"
        val joined = pkgs.joinToString(" ")
        return "for p in $joined; do pm suspend --user 0 \"${'$'}p\" >/dev/null 2>&1 || true; done; echo SUSPENDED:${pkgs.size}"
    }

    fun buildUnsuspendShellCmd(pkgs: List<String>): String {
        if (pkgs.isEmpty()) return "echo NO_TARGETS"
        val joined = pkgs.joinToString(" ")
        return "for p in $joined; do pm unsuspend --user 0 \"${'$'}p\" >/dev/null 2>&1 || true; done; echo UNSUSPENDED:${pkgs.size}"
    }

    fun buildSingleSuspendCmd(pkg: String): String {
        val clean = pkg.trim()
        if (!VALID_PKG_RE.matches(clean) || isNeverSuspendProtected(clean)) return "echo SKIPPED"
        return "pm suspend --user 0 \"$clean\" >/dev/null 2>&1 && echo SUSPENDED_ONE || echo FAILED_ONE"
    }

    fun buildSingleUnsuspendCmd(pkg: String): String {
        val clean = pkg.trim()
        if (!VALID_PKG_RE.matches(clean)) return "echo SKIPPED"
        return "pm unsuspend --user 0 \"$clean\" >/dev/null 2>&1 && echo UNSUSPENDED_ONE || echo FAILED_ONE"
    }
}
