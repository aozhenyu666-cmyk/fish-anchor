package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

enum class MissionChannelPreset(
    val code: String,
    val label: String,
    val primaryPkg: String,
    val primaryAppName: String,
    val allowedPackages: Set<String>,
) {
    OPEN_STUDY(
        code = "open_study",
        label = "默认全学习白名单",
        primaryPkg = "",
        primaryAppName = "学习白名单",
        allowedPackages = emptySet(),
    ),
    JOB_HUNT(
        code = "job_hunt",
        label = "求职投递专道",
        primaryPkg = "com.hpbr.bosszhipin",
        primaryAppName = "BOSS直聘",
        allowedPackages = setOf(
            "com.hpbr.bosszhipin",
            "com.zhaopin.social",
            "com.lietou.mishu",
            "com.job.android",
            "com.nowcoder.app.florida",
            "com.taou.maimai",
            "com.tencent.androidqqmail",
            "cn.wps.moffice_eng",
        ),
    ),
    EXAM_DRILL(
        code = "exam_drill",
        label = "考编刷题专道",
        primaryPkg = "com.fenbi.android.servant",
        primaryAppName = "粉笔",
        allowedPackages = setOf(
            "com.fenbi.android.servant",
            "com.fenbi.android.solar",
            "com.fenbi.android.leo",
            "com.fenbi.android.zhenti",
            "com.huatu.handclass",
            "com.huatu.ztk",
            "com.huatu.handheld_huatu",
            "com.offcn.android",
            "com.ichi2.anki",
            "com.anki.droid",
            "md.obsidian",
        ),
    ),
    DEEP_REVIEW(
        code = "deep_review",
        label = "复盘整理专道",
        primaryPkg = "md.obsidian",
        primaryAppName = "Obsidian",
        allowedPackages = setOf(
            "md.obsidian",
            "notion.id",
            "cn.wps.moffice_eng",
            "com.baidu.netdisk",
        ),
    ),
    CUSTOM(
        code = "custom",
        label = "自定义定向专道",
        primaryPkg = "",
        primaryAppName = "定向应用",
        allowedPackages = emptySet(),
    );

    companion object {
        fun fromCode(code: String?): MissionChannelPreset {
            val clean = code?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.code == clean } ?: OPEN_STUDY
        }
    }
}

data class MissionTunnelInput(
    val frontPackage: String,
    val ownPackage: String = ProtectedAppPolicy.OWN_PACKAGE,
    val channelCode: String = "open_study",
    val customAllowedPackages: Set<String> = emptySet(),
    val activeUntilWallMs: Long = 0L,
    val nowMs: Long = System.currentTimeMillis(),
    val focusSliceRunning: Boolean = false,
    val hasActiveBreakPass: Boolean = false,
    val allowWeChatDuringMission: Boolean = true,
    val isImePackage: Boolean = false,
    val isSystemEssential: Boolean = false,
    val isSystemOrgan: Boolean = false,
    val systemToolsAlwaysExempt: Boolean = true,
    val isGeminiOrHelper: Boolean = false,
    val isHomeLauncher: Boolean = false,
)

data class MissionTunnelDecision(
    val active: Boolean,
    val shouldRedirect: Boolean,
    val channelCode: String,
    val channelLabel: String,
    val targetPackage: String,
    val targetAppName: String,
    val reason: String,
)

object MissionAppTunnelEngine {

    fun evaluateTunnel(input: MissionTunnelInput): MissionTunnelDecision {
        val preset = MissionChannelPreset.fromCode(input.channelCode)
        val effectiveActive = preset != MissionChannelPreset.OPEN_STUDY &&
            (input.activeUntilWallMs > input.nowMs || input.focusSliceRunning)

        val customClean = input.customAllowedPackages.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val primaryPkg = preset.primaryPkg.ifBlank { customClean.firstOrNull().orEmpty() }
        val primaryName = if (preset == MissionChannelPreset.CUSTOM && primaryPkg.isNotBlank()) {
            primaryPkg.substringAfterLast('.')
        } else {
            preset.primaryAppName
        }

        if (!effectiveActive) {
            return MissionTunnelDecision(
                active = false,
                shouldRedirect = false,
                channelCode = preset.code,
                channelLabel = preset.label,
                targetPackage = primaryPkg,
                targetAppName = primaryName,
                reason = "未启用任务定向专道，按默认白名单放行",
            )
        }

        val cleanFront = input.frontPackage.trim()
        if (cleanFront.isEmpty() ||
            cleanFront == input.ownPackage ||
            input.hasActiveBreakPass ||
            input.isImePackage ||
            input.isSystemEssential ||
            (input.systemToolsAlwaysExempt && input.isSystemOrgan) ||
            ProtectedAppPolicy.isCameraQrOrPermissionPackage(cleanFront) ||
            input.isGeminiOrHelper ||
            input.isHomeLauncher ||
            (input.allowWeChatDuringMission && cleanFront == "com.tencent.mm")
        ) {
            return MissionTunnelDecision(
                active = true,
                shouldRedirect = false,
                channelCode = preset.code,
                channelLabel = preset.label,
                targetPackage = primaryPkg,
                targetAppName = primaryName,
                reason = "定向专道保护期：系统工具/Gemini/桌面/通行豁免放行",
            )
        }

        val allowed = buildSet {
            addAll(preset.allowedPackages)
            addAll(customClean)
        }
        if (allowed.isEmpty() || cleanFront in allowed) {
            return MissionTunnelDecision(
                active = true,
                shouldRedirect = false,
                channelCode = preset.code,
                channelLabel = preset.label,
                targetPackage = primaryPkg,
                targetAppName = primaryName,
                reason = "当前应用位于「${preset.label}」定向允许范围内",
            )
        }

        return MissionTunnelDecision(
            active = true,
            shouldRedirect = true,
            channelCode = preset.code,
            channelLabel = preset.label,
            targetPackage = primaryPkg,
            targetAppName = primaryName,
            reason = "已锁定「${preset.label}」：请回到 $primaryName 完成当前交付物（或主动退出专道）",
        )
    }

    fun inferChannelFromText(raw: String): MissionChannelPreset {
        val lower = raw.trim().lowercase()
        if (lower.isEmpty()) return MissionChannelPreset.OPEN_STUDY
        if (listOf("投递", "boss", "简历", "求职", "面试", "岗位", "直聘").any { lower.contains(it) }) {
            return MissionChannelPreset.JOB_HUNT
        }
        if (listOf("粉笔", "行测", "申论", "刷题", "考编", "省考", "事业编", "真题", "错题").any { lower.contains(it) }) {
            return MissionChannelPreset.EXAM_DRILL
        }
        if (listOf("obsidian", "复盘", "整理", "笔记", "知识库").any { lower.contains(it) }) {
            return MissionChannelPreset.DEEP_REVIEW
        }
        return MissionChannelPreset.OPEN_STUDY
    }
}
