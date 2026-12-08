package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

enum class DefensiveQuotaMode(
    val code: String,
    val label: String,
    val hint: String,
) {
    DAILY_FLAT(
        code = "daily_flat",
        label = "全日保底",
        hint = "全天累计过 N 个 10m 验收即解除非学习段防御锁",
    ),
    SPLIT_AM_PM(
        code = "split_am_pm",
        label = "上下午双防线",
        hint = "上午与午后各自验收达标后分别解封午休与晚间",
    ),
    ;

    companion object {
        fun fromCode(raw: String?): DefensiveQuotaMode =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: DAILY_FLAT
    }
}

enum class VerificationPaceMode(
    val code: String,
    val label: String,
    val hint: String,
) {
    SMART_LADDER(
        code = "smart_ladder",
        label = "智能阶梯 (10m→25m)",
        hint = "前 2 个 10m 强抓防假启动，连过后切 25m 护心流",
    ),
    FIXED_10M(
        code = "fixed_10m",
        label = "严格每 10m 必验",
        hint = "固定每 10 分钟为单位验收 1 次",
    ),
    ;

    companion object {
        fun fromCode(raw: String?): VerificationPaceMode =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: SMART_LADDER
    }
}

data class DefensiveLockPolicy(
    val enabled: Boolean = true,
    val quotaMode: DefensiveQuotaMode = DefensiveQuotaMode.DAILY_FLAT,
    val paceMode: VerificationPaceMode = VerificationPaceMode.SMART_LADDER,
    val dailyTargetUnits: Int = 2,
    val amTargetUnits: Int = 3,
    val pmTargetUnits: Int = 3,
    val microPassDailyQuota: Int = 3,
    val microPassMaxMin: Int = 5,
) {
    fun normalized(): DefensiveLockPolicy = copy(
        dailyTargetUnits = dailyTargetUnits.coerceIn(1, 12),
        amTargetUnits = amTargetUnits.coerceIn(1, 8),
        pmTargetUnits = pmTargetUnits.coerceIn(1, 8),
        microPassDailyQuota = microPassDailyQuota.coerceIn(1, 8),
        microPassMaxMin = microPassMaxMin.coerceIn(3, 10),
    )

    companion object {
        fun encode(policy: DefensiveLockPolicy): String {
            val p = policy.normalized()
            return AnchorJson.encode(
                linkedMapOf<String, Any?>(
                    "enabled" to p.enabled,
                    "quotaMode" to p.quotaMode.code,
                    "paceMode" to p.paceMode.code,
                    "dailyTargetUnits" to p.dailyTargetUnits,
                    "amTargetUnits" to p.amTargetUnits,
                    "pmTargetUnits" to p.pmTargetUnits,
                    "microPassDailyQuota" to p.microPassDailyQuota,
                    "microPassMaxMin" to p.microPassMaxMin,
                ),
            )
        }

        fun decode(json: String?): DefensiveLockPolicy {
            if (json.isNullOrBlank()) return DefensiveLockPolicy()
            val m = runCatching { AnchorJson.parse(json) as? Map<*, *> }.getOrNull() ?: return DefensiveLockPolicy()
            return DefensiveLockPolicy(
                enabled = (m["enabled"] as? Boolean) ?: true,
                quotaMode = DefensiveQuotaMode.fromCode(m["quotaMode"] as? String),
                paceMode = VerificationPaceMode.fromCode(m["paceMode"] as? String),
                dailyTargetUnits = (m["dailyTargetUnits"] as? Number)?.toInt() ?: 2,
                amTargetUnits = (m["amTargetUnits"] as? Number)?.toInt() ?: 3,
                pmTargetUnits = (m["pmTargetUnits"] as? Number)?.toInt() ?: 3,
                microPassDailyQuota = (m["microPassDailyQuota"] as? Number)?.toInt() ?: 3,
                microPassMaxMin = (m["microPassMaxMin"] as? Number)?.toInt() ?: 5,
            ).normalized()
        }
    }
}

data class DefensiveLockContext(
    val hourOfDay: Int,
    val activeTrack: TimeSlotTrack,
    val policy: DefensiveLockPolicy,
    val verifiedTotalToday: Int,
    val verifiedAmToday: Int,
    val verifiedPmToday: Int,
    val tempBreakOrPassActive: Boolean = false,
    val emergencyExemptActive: Boolean = false,
)

data class DefensiveLockDecision(
    val shouldKeepLocked: Boolean,
    val inStudyWindow: Boolean,
    val quotaMet: Boolean,
    val currentUnits: Int,
    val targetUnits: Int,
    val statusBadge: String,
    val reason: String,
)

data class VerificationUnitRow(
    val id: Long,
    val day: String,
    val period: String,
    val noteText: String,
    val screenshotUri: String,
    val screenshotHash: String,
    val unitMinutes: Int,
    val bankAwardMin: Int,
    val createdAt: Long,
)

data class VerificationEvidenceResult(
    val passed: Boolean,
    val hasScreenshot: Boolean,
    val bonusBankMin: Int,
    val reason: String,
)

data class MicroPassDecision(
    val allowed: Boolean,
    val grantedMin: Int,
    val remainingFreePasses: Int,
    val reason: String,
)

/**
 * Pure JVM-testable V8.1 Defensive Verification Lock & Utility Micro-Pass Engine:
 * - Supports both DAILY_FLAT and SPLIT_AM_PM quota modes, plus SMART_LADDER / FIXED_10M paces.
 * - Default-locked during study slots AND unfulfilled off-hours; accepts screenshot + short note OR communication note.
 * - Grants 3/5m single-app Utility Micro-Passes for controlled semi-utility apps (e.g. IdleFish / Taobao).
 */
object DefensiveVerificationEngine {
    private val VAGUE_MICRO_PURPOSES = setOf(
        "看看", "随便看看", "玩一会", "刷一下", "无聊", "逛逛", "摸鱼", "休息",
    )

    fun evaluateLockState(ctx: DefensiveLockContext): DefensiveLockDecision {
        val policy = ctx.policy.normalized()
        val (curUnits, tgtUnits) = when (policy.quotaMode) {
            DefensiveQuotaMode.DAILY_FLAT -> ctx.verifiedTotalToday to policy.dailyTargetUnits
            DefensiveQuotaMode.SPLIT_AM_PM -> if (ctx.hourOfDay < 14) {
                ctx.verifiedAmToday to policy.amTargetUnits
            } else {
                ctx.verifiedPmToday to policy.pmTargetUnits
            }
        }
        val quotaMet = curUnits >= tgtUnits
        val inStudyWindow = ctx.activeTrack == TimeSlotTrack.CAMPAIGN_SPRINT ||
            ctx.activeTrack == TimeSlotTrack.MIXED_REVIEW_REAL

        return when {
            !policy.enabled -> DefensiveLockDecision(
                shouldKeepLocked = false,
                inStudyWindow = inStudyWindow,
                quotaMet = quotaMet,
                currentUnits = curUnits,
                targetUnits = tgtUnits,
                statusBadge = "○ 防御锁已关闭",
                reason = "当前已关闭默认防御性验收锁",
            )
            ctx.tempBreakOrPassActive -> DefensiveLockDecision(
                shouldKeepLocked = false,
                inStudyWindow = inStudyWindow,
                quotaMet = quotaMet,
                currentUnits = curUnits,
                targetUnits = tgtUnits,
                statusBadge = "🔑 临时放行/办事中",
                reason = "正在单 App 放风或办事通行证计时内，到期将自动重锁",
            )
            ctx.emergencyExemptActive -> DefensiveLockDecision(
                shouldKeepLocked = false,
                inStudyWindow = inStudyWindow,
                quotaMet = quotaMet,
                currentUnits = curUnits,
                targetUnits = tgtUnits,
                statusBadge = "🛟 今日急事豁免中",
                reason = "今日急事 15m 豁免生效中，到期自动恢复防御锁",
            )
            inStudyWindow -> DefensiveLockDecision(
                shouldKeepLocked = true,
                inStudyWindow = true,
                quotaMet = quotaMet,
                currentUnits = curUnits,
                targetUnits = tgtUnits,
                statusBadge = "🔒 学习段默认锁 · 验收 $curUnits/$tgtUnits",
                reason = "处于学习段（${ctx.activeTrack.label}）：默认冻结娱乐与半刚需灰名单，请从锁机页使用学习白名单",
            )
            ctx.activeTrack == TimeSlotTrack.QUIET_SLEEP -> DefensiveLockDecision(
                shouldKeepLocked = true,
                inStudyWindow = false,
                quotaMet = quotaMet,
                currentUnits = curUnits,
                targetUnits = tgtUnits,
                statusBadge = "🌙 夜间静默受控",
                reason = "夜间护眼静默期，保持娱乐与半刚需灰名单受控",
            )
            !quotaMet -> DefensiveLockDecision(
                shouldKeepLocked = true,
                inStudyWindow = false,
                quotaMet = false,
                currentUnits = curUnits,
                targetUnits = tgtUnits,
                statusBadge = "🛡️ 欠账防御锁 · 差 ${tgtUnits - curUnits} 单位",
                reason = "非学习段但当前验收未过线（$curUnits/$tgtUnits 单位），防御性验收锁保持生效",
            )
            else -> DefensiveLockDecision(
                shouldKeepLocked = false,
                inStudyWindow = false,
                quotaMet = true,
                currentUnits = curUnits,
                targetUnits = tgtUnits,
                statusBadge = "🔓 验收已过线 ($curUnits/$tgtUnits)",
                reason = "保底验收已达标，非学习段自动解除默认防御锁",
            )
        }
    }

    fun nextCheckpointIntervalMin(verifiedToday: Int, policy: DefensiveLockPolicy): Int =
        when (policy.paceMode) {
            VerificationPaceMode.FIXED_10M -> 10
            VerificationPaceMode.SMART_LADDER -> if (verifiedToday >= 2) 25 else 10
        }

    fun validateVerificationEvidence(
        noteText: String,
        screenshotHash: String,
        recentScreenshotHashes: Collection<String> = emptyList(),
    ): VerificationEvidenceResult {
        val note = noteText.trim()
        val hash = screenshotHash.trim()
        if (hash.isNotEmpty()) {
            if (recentScreenshotHashes.any { it.equals(hash, ignoreCase = true) }) {
                return VerificationEvidenceResult(
                    passed = false,
                    hasScreenshot = true,
                    bonusBankMin = 0,
                    reason = "拦截重复旧截图：这张图刚刚交过，请现截最新进度或改拍纸笔草稿。",
                )
            }
            if (note.length < 4) {
                return VerificationEvidenceResult(
                    passed = false,
                    hasScreenshot = true,
                    bonusBankMin = 0,
                    reason = "已选截图，请补写至少 4 字简短说明（例：写了2页/和Gemini聊完结论）。",
                )
            }
            return VerificationEvidenceResult(
                passed = true,
                hasScreenshot = true,
                bonusBankMin = 5,
                reason = "📸 截图 + 简述验收通过（+1 个 10m 单位 · +5m 放风存款）",
            )
        }

        val check = AntiFluffValidator.validate(note, minChars = 10, requireConcreteFact = false)
        return if (!check.passed) {
            VerificationEvidenceResult(
                passed = false,
                hasScreenshot = false,
                bonusBankMin = 0,
                reason = check.reason,
            )
        } else {
            VerificationEvidenceResult(
                passed = true,
                hasScreenshot = false,
                bonusBankMin = 4,
                reason = "✍️ 编写/交流验收通过（+1 个 10m 单位 · +4m 放风存款）",
            )
        }
    }

    fun evaluateMicroPassRequest(
        usedToday: Int,
        requestedMin: Int,
        targetPkg: String,
        purpose: String,
        policy: DefensiveLockPolicy,
    ): MicroPassDecision {
        val cleanPolicy = policy.normalized()
        if (targetPkg.isBlank()) {
            return MicroPassDecision(false, 0, (cleanPolicy.microPassDailyQuota - usedToday).coerceAtLeast(0), "请选择要临时办事的受控 App")
        }
        val cleanPurpose = purpose.trim()
        if (cleanPurpose.length < 4 || cleanPurpose in VAGUE_MICRO_PURPOSES) {
            return MicroPassDecision(
                false,
                0,
                (cleanPolicy.microPassDailyQuota - usedToday).coerceAtLeast(0),
                "请写明具体办事目的（≥4字，如：看闲鱼快递单号 / 联系卖家改价）",
            )
        }
        if (usedToday >= cleanPolicy.microPassDailyQuota) {
            return MicroPassDecision(
                false,
                0,
                0,
                "今日免费办事通行证已用完 (${usedToday}/${cleanPolicy.microPassDailyQuota})，请改用放风金库支取或先交 1 个 10m 验收",
            )
        }
        val mins = requestedMin.coerceIn(1, cleanPolicy.microPassMaxMin)
        val remaining = (cleanPolicy.microPassDailyQuota - usedToday - 1).coerceAtLeast(0)
        return MicroPassDecision(
            allowed = true,
            grantedMin = mins,
            remainingFreePasses = remaining,
            reason = "已发放 ${mins}m 单 App 办事通行证（到点自动重锁，今日余 ${remaining} 次）",
        )
    }
}
