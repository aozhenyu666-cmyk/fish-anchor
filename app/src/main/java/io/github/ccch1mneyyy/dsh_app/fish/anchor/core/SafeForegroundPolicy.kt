package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Pure JVM-testable multi-window foreground policy with 3-tier app governance:
 * - Permanently excludes floating-window / split-screen helpers (`com.vivo.smartmultiwindow`, etc.).
 * - `FREE_WINDOW` / `REWARD_PASS` / `EMERGENCY_3M` allow all apps unconditionally.
 * - `FOCUS_BLOCK` & `IDLE_STANDBY` (non-brick) allow L2 Tool Whitelist + single active L3 Gray-Zone Permit.
 * - `SILENCE_3M` & `FALLBACK_TASK` remain strict zero-escape brick walls.
 */
object SafeForegroundPolicy {
    val OWN_PACKAGES = setOf(
        "io.github.ccch1mneyyy.dsh_app.fish.anchor",
    )

    val PROXY_PACKAGES = setOf(
        "moe.nb4a",
        "io.nekohasekai.sfa",
        "io.nekohasekai.sagernet",
        "com.v2ray.ang",
        "com.github.kr328.clash",
        "com.github.metacubex.clash.meta",
    )

    val PHONE_PACKAGES = setOf(
        "com.android.phone",
        "com.android.incallui",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.android.server.telecom",
        "com.vivo.dialer",
        "com.huawei.contacts",
        "com.miui.contacts",
        "com.oppo.contacts",
        "com.samsung.android.dialer",
    )

    val SMS_PACKAGES = setOf(
        "com.android.mms",
        "com.android.messaging",
        "com.google.android.apps.messaging",
        "com.vivo.mms",
    )

    val ALWAYS_SAFE_SYSTEM_PACKAGES = setOf(
        "android",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.vivo.permissionmanager",
        "moe.shizuku.privileged.api",
    )

    val GEMINI_CAMERA_AND_GALLERY_PACKAGES = setOf(
        "com.vivo.camera",
        "com.android.camera",
        "com.android.camera2",
        "com.huawei.camera",
        "com.miui.camera",
        "com.oppo.camera",
        "com.vivo.gallery",
        "com.android.gallery3d",
        "com.google.android.apps.photos",
        "com.vivo.smartshot",
        "com.vivo.screenrecorder",
        "com.iqoo.screenrecorder",
        "com.vivo.filemanager",
        "com.android.documentsui",
        "com.google.android.documentsui",
        "com.google.android.providers.media.module",
        "com.android.providers.media.module",
        "com.android.intentresolver",
    )

    val LAUNCHER_PACKAGES = setOf(
        "com.vivo.launcher",
        "com.iqoo.launcher",
        "com.bbk.launcher2",
        "com.android.launcher",
        "com.android.launcher3",
        "com.miui.home",
        "com.oppo.launcher",
        "com.huawei.android.launcher",
        "com.hihonor.android.launcher",
        "com.sec.android.app.launcher",
        "com.google.android.apps.nexuslauncher",
        "com.realme.launcher",
        "com.oneplus.launcher",
    )

    private val IME_RE = Regex("(inputmethod|\\.input($|_|\\.)|keyboard|gboard|sogou|baidu\\.input|iflytek|wetype)")

    fun isInputMethodPackage(pkg: String?): Boolean {
        val clean = pkg?.trim()?.lowercase().orEmpty()
        if (clean.isEmpty()) return false
        return IME_RE.containsMatchIn(clean)
    }

    fun isLauncherPackage(pkg: String?): Boolean {
        val p = pkg?.trim().orEmpty()
        if (p.isEmpty()) return false
        if (p in LAUNCHER_PACKAGES) return true
        val low = p.lowercase()
        return low.endsWith(".launcher") || low.endsWith(".launcher2") || low.endsWith(".launcher3")
    }

    fun isPhoneOrSms(pkg: String?): Boolean {
        val p = pkg?.trim().orEmpty()
        if (p.isEmpty()) return false
        if (p in PHONE_PACKAGES || p in SMS_PACKAGES) return true
        val low = p.lowercase()
        return low.contains(".dialer") || low.endsWith(".mms")
    }

    fun isAlwaysSafeSystem(
        pkg: String?,
        ownPackage: String = OWN_PACKAGES.first(),
        ownUiResumed: Boolean = false,
        calibratorShowing: Boolean = false,
    ): Boolean {
        if (ownUiResumed || calibratorShowing) return true
        val p = pkg?.trim().orEmpty()
        if (p.isEmpty()) return false
        if (p == ownPackage || p in OWN_PACKAGES) return true
        if (p in ALWAYS_SAFE_SYSTEM_PACKAGES) return true
        return isInputMethodPackage(p)
    }

    fun isGeminiCompanionMediaPkg(pkg: String?): Boolean {
        val p = pkg?.trim().orEmpty()
        if (p.isEmpty()) return false
        if (p in GEMINI_CAMERA_AND_GALLERY_PACKAGES) return true
        val low = p.lowercase()
        return low.contains(".camera") || low.contains(".gallery")
    }

    fun isGeminiPassCompanion(pkg: String?, boundProxy: String = ""): Boolean {
        val p = pkg?.trim().orEmpty()
        if (p.isEmpty()) return false
        if (p in GeminiNodeMatcher.GEMINI_PACKAGES) return true
        if (p == "com.google.android.gms" || p == "com.android.systemui") return true
        if (p in PROXY_PACKAGES || (boundProxy.isNotBlank() && p == boundProxy.trim())) return true
        return isGeminiCompanionMediaPkg(p)
    }

    fun isStudyToolOrPermitAllowed(pkg: String, config: AnchorConfig, activePermitPkg: String): Boolean {
        if (pkg in config.toolWhitelistPackages || pkg in config.customWhitelistPackages) return true
        if (activePermitPkg.isNotBlank() && pkg == activePermitPkg.trim()) return true
        // Always allow camera, gallery, or Gemini during study focus so taking proof notes works seamlessly
        return isGeminiCompanionMediaPkg(pkg) || GeminiNodeMatcher.isGeminiPackage(pkg) || pkg in PROXY_PACKAGES ||
            (config.boundProxyPackage.isNotBlank() && pkg == config.boundProxyPackage.trim())
    }

    data class VisibleEvalResult(
        val allowed: Boolean,
        val blockedPackage: String? = null,
        val reason: String = "ok",
    )

    fun evaluateVisiblePackages(
        visibleAppPackages: Collection<String>,
        state: AnchorState,
        config: AnchorConfig,
        ownPackage: String = OWN_PACKAGES.first(),
        ownUiResumed: Boolean = false,
        calibratorShowing: Boolean = false,
        activePermitPkg: String = "",
        extraAllowedPkgs: Collection<String> = emptyList(),
    ): VisibleEvalResult {
        if (ownUiResumed || calibratorShowing) return VisibleEvalResult(true, null, "own_ui_resumed")
        if (!config.lockEnabled) return VisibleEvalResult(true, null, "lock_disabled")
        if (state == AnchorState.REWARD_PASS || state == AnchorState.EMERGENCY_3M || state == AnchorState.FREE_WINDOW) {
            return VisibleEvalResult(true, null, state.name.lowercase())
        }

        val extraSet = extraAllowedPkgs.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val cleanVisible = visibleAppPackages.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleanVisible.isEmpty()) return VisibleEvalResult(true, null, "no_visible_app")

        for (pkg in cleanVisible) {
            if (isAlwaysSafeSystem(pkg, ownPackage, ownUiResumed = false, calibratorShowing = false)) continue

            val phoneOk = !config.pureBrickMode && config.allowPhoneSms && isPhoneOrSms(pkg)
            if (phoneOk) continue

            val allowedForState = when (state) {
                AnchorState.SILENCE_3M,
                AnchorState.FALLBACK_TASK -> false

                AnchorState.FOCUS_BLOCK -> {
                    if (config.pureBrickMode) {
                        isGeminiCompanionMediaPkg(pkg) || (activePermitPkg.isNotBlank() && pkg == activePermitPkg.trim())
                    } else {
                        isLauncherPackage(pkg) ||
                            pkg == "com.android.systemui" ||
                            isStudyToolOrPermitAllowed(pkg, config, activePermitPkg)
                    }
                }

                AnchorState.IDLE_STANDBY -> {
                    if (config.pureBrickMode) {
                        activePermitPkg.isNotBlank() && pkg == activePermitPkg.trim()
                    } else {
                        isLauncherPackage(pkg) ||
                            pkg == "com.android.settings" ||
                            isStudyToolOrPermitAllowed(pkg, config, activePermitPkg)
                    }
                }

                AnchorState.GEMINI_PLAN_PASS,
                AnchorState.GEMINI_VERIFY_PASS -> {
                    isGeminiPassCompanion(pkg, config.boundProxyPackage) ||
                        (!config.pureBrickMode && (pkg == "com.android.settings" || pkg in config.toolWhitelistPackages || (activePermitPkg.isNotBlank() && pkg == activePermitPkg.trim())))
                }

                AnchorState.GEMINI_LIVE_WATCH -> {
                    GeminiNodeMatcher.isGeminiPackage(pkg) ||
                        pkg == "com.google.android.gms" ||
                        pkg == "com.android.systemui" ||
                        pkg in PROXY_PACKAGES ||
                        (config.boundProxyPackage.isNotBlank() && pkg == config.boundProxyPackage.trim()) ||
                        (!config.pureBrickMode && isStudyToolOrPermitAllowed(pkg, config, activePermitPkg))
                }

                AnchorState.EXAM_SESSION -> {
                    isLauncherPackage(pkg) ||
                        pkg == "com.android.systemui" ||
                        pkg in extraSet ||
                        isStudyToolOrPermitAllowed(pkg, config, activePermitPkg)
                }

                AnchorState.DEFENSE_AUDIT -> {
                    isGeminiPassCompanion(pkg, config.boundProxyPackage) ||
                        (!config.pureBrickMode && (pkg in config.toolWhitelistPackages || (activePermitPkg.isNotBlank() && pkg == activePermitPkg.trim())))
                }

                AnchorState.REWARD_PASS,
                AnchorState.EMERGENCY_3M,
                AnchorState.FREE_WINDOW -> true
            }

            if (!allowedForState) {
                return VisibleEvalResult(
                    allowed = false,
                    blockedPackage = pkg,
                    reason = if (config.pureBrickMode) "pure_brick_blocked:$pkg" else "blocked_in_${state.name.lowercase()}:$pkg",
                )
            }
        }
        return VisibleEvalResult(true, null, "all_visible_allowed")
    }
}
