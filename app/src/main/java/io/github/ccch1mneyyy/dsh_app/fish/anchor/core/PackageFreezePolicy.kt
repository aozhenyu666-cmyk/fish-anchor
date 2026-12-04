package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Pure JVM-testable Shizuku `pm suspend` policy with hard safety shields:
 * - Never suspends system/dialer/SMS/IME/launcher/camera/gallery/Gemini/proxy/own packages.
 * - Sanitizes package names strictly to `[a-zA-Z0-9._]+` to prevent shell injection.
 */
object PackageFreezePolicy {
    private val VALID_PKG_RE = Regex("^[a-zA-Z0-9._]{3,120}$")

    val DEFAULT_FREEZE_BLACKLIST: List<String> = listOf(
        "tv.danmaku.bili",
        "tv.danmaku.bilibilihd",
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

    fun sanitizeFreezeTargets(
        configured: Collection<String>,
        ownPackage: String = SafeForegroundPolicy.OWN_PACKAGES.first(),
    ): List<String> = configured.asSequence()
        .map { it.trim() }
        .filter { VALID_PKG_RE.matches(it) }
        .filterNot { isNeverSuspendProtected(it, ownPackage) }
        .distinct()
        .take(64)
        .toList()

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
}
