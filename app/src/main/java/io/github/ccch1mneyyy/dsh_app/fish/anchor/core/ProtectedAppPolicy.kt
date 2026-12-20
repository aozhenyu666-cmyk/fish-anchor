package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Pure JVM-testable V7 constitutional app-governance policy:
 * - Constitutional protected layer (`CONSTITUTIONAL_PROTECTED_PACKAGES` + regex guards): NEVER frozen under any condition.
 * - Includes Gemini (`bard` + `googlequicksearchbox`), camera/gallery/files, IMEs, phone/SMS, WeChat/QQ/Alipay,
 *   major browsers, Baidu Netdisk, maps/life essentials, proxy apps, Shizuku, and custom user-safe apps.
 * - `DEFAULT_L4_BLACKLIST`: pure entertainment & games suspended via `pm suspend` when Shizuku is active.
 */
object ProtectedAppPolicy {
    const val OWN_PACKAGE = "io.github.ccch1mneyyy.dsh_app.fish.anchor"
    const val GEMINI_PACKAGE = "com.google.android.apps.bard"
    const val GOOGLE_LIVE_HOST_PACKAGE = "com.google.android.googlequicksearchbox"
    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"

    private val VALID_PKG_RE = Regex("^[a-zA-Z0-9._]{3,120}$")
    private val IME_RE = Regex("(\\.ime($|_|\\.)|doubao|bytedance.*(ime|input|doubao)|larus.*(ime|nova)|inputmethod|\\.input($|_|\\.)|\\.input_|vivo\\.secime|keyboard|gboard|sogou|baidu\\.input|iflytek|wetype)")
    private val LAUNCHER_RE = Regex("(launcher|\\.home$|trebuchet)")
    private val CAMERA_QR_AUTH_RE = Regex("(camera|cameracard|cameraroll|smartshot|scanner|qrcode|qrscan|scanqr|barcode|authenticator|authy|bitwarden|onepassword|twofas|ente\\.auth|freeotp|yubioath|keepass|github\\.android|vivo\\.vision|vivo\\.ai\\.vision|vivo\\.lens|smartlens|camscanner|passwordbook)")

    val PERMISSION_AND_CAMERA_OVERLAY_YIELD_PACKAGES: Set<String> = setOf(
        "com.vivo.camera",
        "com.iqoo.camera",
        "com.bbk.camera",
        "com.vivo.camerapicker",
        "com.vivo.camera.watermark",
        "com.vivo.cameracard",
        "com.vivo.cameraroll",
        "com.vivo.album",
        "com.vivo.ai.vision",
        "com.vivo.vision",
        "com.vivo.scanner",
        "com.iqoo.scanner",
        "com.vivo.ai.lens",
        "com.vivo.smartlens",
        "com.vivo.scan",
        "com.vivo.passwordbook",
        "com.android.camera",
        "com.android.camera2",
        "com.huawei.camera",
        "com.hihonor.camera",
        "com.miui.camera",
        "com.oppo.camera",
        "com.oplus.camera",
        "com.oneplus.camera",
        "com.sec.android.app.camera",
        "com.google.android.GoogleCamera",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.vivo.permissionmanager",
        "com.github.android",
        "com.google.android.apps.authenticator2",
        "com.azure.authenticator",
        "com.authy.authy",
        "com.beemdevelopment.aegis",
        "org.fedorahosted.freeotp",
        "com.onepassword.android",
        "com.agilebits.onepassword",
        "com.x8bit.bitwarden",
        "com.twofasapp",
        "io.ente.auth",
        "com.duosecurity.duomobile",
        "com.okta.android.auth",
        "com.salesforce.authenticator",
        "com.yubico.yubioath",
        "com.yubico.authenticator",
        "com.kunzisoft.keepass.free",
        "com.intsig.camscanner",
    )

    fun isCameraQrOrPermissionPackage(pkg: String?): Boolean {
        val clean = pkg?.trim().orEmpty()
        if (clean.isEmpty()) return false
        if (clean in PERMISSION_AND_CAMERA_OVERLAY_YIELD_PACKAGES) return true
        return CAMERA_QR_AUTH_RE.containsMatchIn(clean.lowercase())
    }

    val GEMINI_PACKAGES: Set<String> = setOf(
        GEMINI_PACKAGE,
        GOOGLE_LIVE_HOST_PACKAGE,
        "com.google.android.gms",
    )

    val REAL_GEMINI_INTERACTIVE_PACKAGES: Set<String> = setOf(
        GEMINI_PACKAGE,
        GOOGLE_LIVE_HOST_PACKAGE,
    )

    val GEMINI_HELPER_PACKAGES: Set<String> = setOf(
        "com.google.android.gsf",
        "com.google.android.apps.googleassistant",
        "com.google.android.tts",
        "com.google.android.as",
        "com.google.android.as.oss",
        "com.vivo.appfilter",
        "com.vivo.abe",
        "com.iqoo.secure",
        "io.github.ccch1mneyyy.dsh_app.fish.live",
        "com.follow.clash",
        "com.metacubex.clash.meta",
        "com.karing.app",
        "app.hiddify.com",
        "com.getsurfboard.surfboard",
    )

    fun isGeminiOrHelperPackage(
        pkg: String?,
        dynamicHelpers: Set<String> = emptySet(),
    ): Boolean {
        val clean = pkg?.trim().orEmpty()
        if (clean.isEmpty()) return false
        if (clean in GEMINI_PACKAGES || clean in GEMINI_HELPER_PACKAGES || clean in dynamicHelpers) return true
        val low = clean.lowercase()
        return low.startsWith("com.google.android.apps.bard") ||
            low.contains("googleassistant") ||
            low.contains("visualinterpreter")
    }

    val PHONE_AND_SMS_PACKAGES: Set<String> = setOf(
        "com.android.phone",
        "com.android.incallui",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.android.server.telecom",
        "com.vivo.dialer",
        "com.huawei.contacts",
        "com.miui.contacts",
        "com.oppo.contacts",
        "com.android.mms",
        "com.android.messaging",
        "com.google.android.apps.messaging",
        "com.vivo.mms",
    )

    val MEDIA_AND_VERIFY_PACKAGES: Set<String> = setOf(
        "com.vivo.camera",
        "com.iqoo.camera",
        "com.bbk.camera",
        "com.vivo.camerapicker",
        "com.vivo.camera.watermark",
        "com.vivo.cameracard",
        "com.vivo.cameraroll",
        "com.vivo.album",
        "com.vivo.ai.vision",
        "com.vivo.vision",
        "com.vivo.scanner",
        "com.iqoo.scanner",
        "com.vivo.ai.lens",
        "com.vivo.smartlens",
        "com.vivo.scan",
        "com.vivo.passwordbook",
        "com.android.camera",
        "com.android.camera2",
        "com.huawei.camera",
        "com.hihonor.camera",
        "com.miui.camera",
        "com.oppo.camera",
        "com.oplus.camera",
        "com.oneplus.camera",
        "com.sec.android.app.camera",
        "com.google.android.GoogleCamera",
        "com.vivo.gallery",
        "com.vivo.share",
        "com.vivo.clipboard",
        "com.android.gallery",
        "com.android.gallery3d",
        "com.miui.gallery",
        "com.coloros.gallery3d",
        "com.google.android.apps.photos",
        "com.vivo.smartshot",
        "com.vivo.filemanager",
        "com.android.documentsui",
        "com.google.android.documentsui",
        "com.google.android.providers.media.module",
        "com.android.providers.media.module",
        "com.android.intentresolver",
        "com.bytedance.android.doubaoime",
        "com.bytedance.ime",
        "com.bytedance.android.ime",
        "com.larus.ime",
        "com.larus.nova",
        "com.sohu.inputmethod.sogou.vivo",
        "com.baidu.input_vivo",
        "com.vivo.inputmethod",
        "com.github.android",
        "com.google.android.apps.authenticator2",
        "com.azure.authenticator",
        "com.authy.authy",
        "com.beemdevelopment.aegis",
        "org.fedorahosted.freeotp",
        "com.onepassword.android",
        "com.agilebits.onepassword",
        "com.x8bit.bitwarden",
        "com.twofasapp",
        "io.ente.auth",
        "com.duosecurity.duomobile",
        "com.okta.android.auth",
        "com.salesforce.authenticator",
        "com.yubico.yubioath",
        "com.yubico.authenticator",
        "com.kunzisoft.keepass.free",
        "com.intsig.camscanner",
    )

    val SYSTEM_BROWSER_PACKAGES: Set<String> = setOf(
        "com.android.browser",
        "com.vivo.browser",
        "com.huawei.browser",
        "com.miui.browser",
        "com.heytap.browser",
        "com.coloros.browser",
        "com.oppo.browser",
        "com.sec.android.app.sbrowser",
    )

    val SYSTEM_UTILITY_PACKAGES: Set<String> = setOf(
        "com.android.deskclock",
        "com.android.BBKClock",
        "com.bbk.calendar",
        "com.android.calendar",
        "com.android.bbkcalculator",
        "com.vivo.calculator",
        "com.android.calculator2",
        "com.vivo.notes",
        "com.android.notes",
        "com.android.bbksoundrecorder",
        "com.android.soundrecorder",
        "com.vivo.weather",
        "com.vivo.compass",
        "com.vivo.scanner",
        "com.vivo.wallet",
        "com.android.contacts",
        "com.vivo.contacts",
        "com.android.providers.downloads.ui",
        "com.vivo.ai.copilot",
        "com.vivo.aiservice",
        "com.vivo.assistant",
        "com.vivo.translator",
        "com.vivo.easyshare",
        "com.vivo.findphone",
        "com.vivo.hiboard",
        "com.vivo.secime.service",
        "com.android.bluetooth",
        "com.android.nfc",
        "com.android.printspooler",
        "com.android.vpndialogs",
        "com.android.captiveportallogin",
        "com.google.android.deskclock",
        "com.google.android.calendar",
        "com.google.android.calculator",
        "com.google.android.contacts",
    )

    val BROWSER_PACKAGES: Set<String> = SYSTEM_BROWSER_PACKAGES + setOf(
        "com.android.chrome",
        "org.mozilla.firefox",
        "com.microsoft.emmx",
        "com.quark.browser",
        "com.UCMobile",
    )

    val LIFE_AND_NET_PACKAGES: Set<String> = setOf(
        "com.tencent.mm",
        "com.tencent.mobileqq",
        "com.eg.android.AlipayGphone",
        "com.autonavi.minimap",
        "com.baidu.BaiduMap",
        "com.sankuai.meituan",
        "com.baidu.netdisk",
        "moe.nb4a",
        "io.nekohasekai.sfa",
        "io.nekohasekai.sagernet",
        "com.v2ray.ang",
        "com.github.kr328.clash",
        "com.github.metacubex.clash.meta",
    )

    val SYSTEM_CORE_PACKAGES: Set<String> = setOf(
        "android",
        "com.android.systemui",
        "com.android.settings",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.vivo.permissionmanager",
        "com.android.shell",
        "com.vivo.launcher",
        "com.iqoo.launcher",
        "com.bbk.launcher2",
        "com.android.launcher",
        "com.android.launcher3",
    )

    val CONSTITUTIONAL_PROTECTED_PACKAGES: Set<String> = buildSet {
        add(OWN_PACKAGE)
        add(SHIZUKU_PACKAGE)
        addAll(GEMINI_PACKAGES)
        addAll(GEMINI_HELPER_PACKAGES)
        addAll(PHONE_AND_SMS_PACKAGES)
        addAll(MEDIA_AND_VERIFY_PACKAGES)
        addAll(BROWSER_PACKAGES)
        addAll(LIFE_AND_NET_PACKAGES)
        addAll(SYSTEM_CORE_PACKAGES)
        addAll(SYSTEM_BROWSER_PACKAGES)
        addAll(SYSTEM_UTILITY_PACKAGES)
    }

    val DEFAULT_L4_BLACKLIST: List<String> = listOf(
        "com.ss.android.ugc.aweme",
        "com.ss.android.ugc.aweme.lite",
        "com.smile.gifmaker",
        "com.kuaishou.nebula",
        "com.xingin.xhs",
        "tv.danmaku.bili",
        "tv.danmaku.bilibilihd",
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

    val DEFAULT_L1_STUDY_TOOLS: List<String> = listOf(
        "com.baidu.netdisk",
        "com.fenbi.android.servant",
        "com.fenbi.android.zhenti",
        "com.huatu.handheld_huatu",
        "com.ichi2.anki",
        "com.anki.droid",
        "md.obsidian",
        "com.termux",
        "cn.wps.moffice_eng",
        "com.hpbr.bosszhipin",
    )

    val DEFAULT_CONTROLLED_UTILITIES: List<String> = listOf(
        "com.taobao.idlefish",
        "com.taobao.taobao",
        "com.xunmeng.pinduoduo",
        "com.jingdong.app.mall",
    )

    val UTILITY_GENTLE_PACKAGES: Set<String> = buildSet {
        add("com.tencent.mm")
        add("com.tencent.mobileqq")
        add("com.eg.android.AlipayGphone")
        add("com.alibaba.android.rimet")
        add("com.ss.android.lark")
        add("com.tencent.wework")
        add("cn.wps.moffice_eng")
        add("com.android.email")
        addAll(BROWSER_PACKAGES)
    }

    val DEFAULT_L35_GREY_ZONE: Set<String> = setOf(
        "tv.danmaku.bili",
        "tv.danmaku.bilibilihd",
        "com.zhihu.android",
        "com.xingin.xhs",
        "com.baidu.tieba",
    )

    fun isSlipperyGreyPackage(pkg: String?): Boolean = pkg?.trim().orEmpty() in DEFAULT_L35_GREY_ZONE

    fun isUtilityGentlePackage(pkg: String?): Boolean = pkg?.trim().orEmpty() in UTILITY_GENTLE_PACKAGES

    fun isConstitutionalProtected(
        pkg: String?,
        ownPackage: String = OWN_PACKAGE,
        extraSafePkgs: Collection<String> = emptyList(),
    ): Boolean {
        val clean = pkg?.trim().orEmpty()
        if (clean.isEmpty()) return true
        if (clean == ownPackage || clean in CONSTITUTIONAL_PROTECTED_PACKAGES) return true
        if (clean in DEFAULT_L1_STUDY_TOOLS) return true
        if (extraSafePkgs.any { it.trim() == clean }) return true
        val low = clean.lowercase()
        if (IME_RE.containsMatchIn(low) || LAUNCHER_RE.containsMatchIn(low) || CAMERA_QR_AUTH_RE.containsMatchIn(low)) return true
        if (low.startsWith("com.android.providers.")) return true
        return false
    }

    fun sanitizeFreezeTargets(
        configuredBlacklist: Collection<String>,
        ownPackage: String = OWN_PACKAGE,
        extraSafePkgs: Collection<String> = emptyList(),
    ): List<String> = configuredBlacklist.asSequence()
        .map { it.trim() }
        .filter { VALID_PKG_RE.matches(it) }
        .filterNot { isConstitutionalProtected(it, ownPackage, extraSafePkgs) }
        .distinct()
        .take(128)
        .toList()

    /**
     * Migrated from legacy FocusArbiterEngine: strictly strips Tier 1 (study/work) & Tier 2 (life utility)
     * from OS-level Shizuku pm suspend targets.
     */
    fun sanitizeTier3OnlyFreezeTargets(
        blacklistPackages: Collection<String>,
        lifeUtilityPackages: Collection<String>,
        studyWorkPackages: Collection<String>,
        extraSafePackages: Collection<String>,
        ownPackage: String = OWN_PACKAGE,
    ): List<String> = sanitizeFreezeTargets(
        configuredBlacklist = blacklistPackages,
        ownPackage = ownPackage,
        extraSafePkgs = extraSafePackages + studyWorkPackages + lifeUtilityPackages,
    )

    fun sanitizePackageList(
        packages: Collection<String>,
        maxCount: Int = 128,
    ): List<String> = packages.asSequence()
        .map { it.trim() }
        .filter { VALID_PKG_RE.matches(it) }
        .distinct()
        .take(maxCount)
        .toList()

    fun allUnfreezeTargets(
        configuredBlacklist: Collection<String>,
        ownPackage: String = OWN_PACKAGE,
    ): List<String> = sanitizePackageList(
        configuredBlacklist + DEFAULT_L4_BLACKLIST + DEFAULT_CONTROLLED_UTILITIES + CONSTITUTIONAL_PROTECTED_PACKAGES,
        maxCount = 256,
    ).filterNot { it == ownPackage || it == SHIZUKU_PACKAGE }

    fun buildSuspendShellCmd(pkgs: List<String>): String {
        val clean = pkgs.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (clean.isEmpty()) return "echo NO_TARGETS"
        return buildString {
            clean.chunked(32).forEach { chunk ->
                val joined = chunk.joinToString(" ")
                append("cmd package suspend --user 0 $joined 2>&1 || { for p in $joined; do pm suspend --user 0 \"\${'$'}p\" 2>&1 || true; done; }; ")
            }
            append("echo SUSPENDED:${clean.size}")
        }
    }

    fun buildUnsuspendShellCmd(pkgs: List<String>): String {
        val clean = pkgs.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (clean.isEmpty()) return "echo NO_TARGETS"
        return buildString {
            clean.chunked(32).forEach { chunk ->
                val joined = chunk.joinToString(" ")
                append("cmd package unsuspend --user 0 $joined 2>&1 || { for p in $joined; do pm unsuspend --user 0 \"\${'$'}p\" 2>&1 || true; done; }; ")
            }
            append("echo UNSUSPENDED:${clean.size}")
        }
    }
}
