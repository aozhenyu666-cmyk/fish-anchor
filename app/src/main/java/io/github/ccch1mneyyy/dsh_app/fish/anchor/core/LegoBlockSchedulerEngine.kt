package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * V15 Module 1: 积木排班工坊 & 15–25 弹性槽矩阵 + 阶梯验收金库锁 + Bullet-Journal 未完迁移.
 * - Supports flexible daily effective-study slot targets between 8..28 (default 16 = 4h, preset
 *   tiers 12/15/18/20/25 so willpower fluctuates safely without all-or-nothing collapse).
 * - Pairs daily targets with a stepped Verification Vault Lock: every [slotsPerPass] (default 3)
 *   verified 15m slots unlocks 1 break-bank withdrawal pass; completing full daily target opens free access.
 * - Eliminates blank-box friction with 10 curated bricks + custom bricks + Gemini slot consultation.
 */
data class ActionBrickTemplate(
    val id: String,
    val categoryCode: String, // "icebreaker" | "drill" | "course" | "career_life" | "custom"
    val categoryLabel: String,
    val title: String,
    val slotsCount: Int, // 1..4 (each slot = 15m)
    val profileCode: String,
    val proofHint: String,
    val isCustom: Boolean = false,
) {
    val totalMinutes: Int get() = slotsCount.coerceIn(1, 4) * 15
}

enum class DailySlotTier(val slots: Int, val label: String, val defaultStep: Int) {
    RECOVERY_12(12, "残血保底 12槽·3h", 2),
    STEADY_15(15, "稳健起步 15槽·3.75h", 2),
    MAIN_18(18, "常态主力 18槽·4.5h", 3),
    PUSH_20(20, "进阶稳推 20槽·5h", 3),
    SPRINT_25(25, "满贯冲刺 25槽·6.25h", 3),
}

data class EveningBreakWindowVerdict(
    val canClaim: Boolean,
    val claimedToday: Boolean,
    val verifiedSlots: Int,
    val targetSlots: Int,
    val grantMinutes: Int,
    val badge: String,
    val reason: String,
)

data class VaultSlotGateVerdict(
    val verifiedSlotsToday: Int,
    val dailyTargetSlots: Int,
    val slotsPerPass: Int,
    val withdrawsUsedToday: Int,
    val unlockedPasses: Int,
    val remainingPasses: Int,
    val slotsUntilNextPass: Int,
    val fullDayMet: Boolean,
    val canWithdraw: Boolean,
    val bankBalanceMin: Int,
    val matrixCells: List<Boolean>,
    val statusBadge: String,
    val reason: String,
)

object LegoBlockSchedulerEngine {
    const val DEFAULT_DAILY_TARGET_SLOTS = 16
    const val DEFAULT_SLOTS_PER_WITHDRAW_PASS = 3
    const val SLOT_MINUTES = 15

    val DEFAULT_BRICKS: List<ActionBrickTemplate> = listOf(
        ActionBrickTemplate(
            id = "brick_ice_5q",
            categoryCode = "icebreaker",
            categoryLabel = "低阻破冰",
            title = "翻开资料分析圈 5 题时间主体",
            slotsCount = 1,
            profileCode = WorkProfile.DRILL_EXAM.code,
            proofHint = "拍圈画草稿纸 + 选出答案",
        ),
        ActionBrickTemplate(
            id = "brick_ice_mistake1",
            categoryCode = "icebreaker",
            categoryLabel = "低阻破冰",
            title = "复盘昨日 2 道错题写出分界口诀",
            slotsCount = 1,
            profileCode = WorkProfile.GENERAL_STUDY.code,
            proofHint = "1句避坑分界条件 + 原题截图",
        ),
        ActionBrickTemplate(
            id = "brick_drill_data20",
            categoryCode = "drill",
            categoryLabel = "行测刷题",
            title = "资料分析套题 4 篇 20 题限时攻坚",
            slotsCount = 2,
            profileCode = WorkProfile.DRILL_EXAM.code,
            proofHint = "粉笔交卷页或纸质对答案红笔照",
        ),
        ActionBrickTemplate(
            id = "brick_drill_verbal20",
            categoryCode = "drill",
            categoryLabel = "行测刷题",
            title = "言语理解选词+片段 20 题快刷",
            slotsCount = 2,
            profileCode = WorkProfile.DRILL_EXAM.code,
            proofHint = "标出错题题号与易混词辨析",
        ),
        ActionBrickTemplate(
            id = "brick_drill_logic15",
            categoryCode = "drill",
            categoryLabel = "行测刷题",
            title = "判断推理图推+削弱加强 15 题",
            slotsCount = 2,
            profileCode = WorkProfile.DRILL_EXAM.code,
            proofHint = "拍题干圈画论证链条",
        ),
        ActionBrickTemplate(
            id = "brick_course_note",
            categoryCode = "course",
            categoryLabel = "网课精听",
            title = "核心方法网课 1 节 + 手写 3 条框架",
            slotsCount = 2,
            profileCode = WorkProfile.GENERAL_STUDY.code,
            proofHint = "网课进度条截图 + 纸面3行框架",
        ),
        ActionBrickTemplate(
            id = "brick_essay_small",
            categoryCode = "drill",
            categoryLabel = "申论输出",
            title = "申论概括/对策小题 1 道动笔成稿",
            slotsCount = 2,
            profileCode = WorkProfile.GENERAL_STUDY.code,
            proofHint = "格子纸手写分点实拍",
        ),
        ActionBrickTemplate(
            id = "brick_career_resume",
            categoryCode = "career_life",
            categoryLabel = "求职简历",
            title = "打磨简历 1 段项目量化指标并投 3 岗",
            slotsCount = 1,
            profileCode = WorkProfile.GENERAL_STUDY.code,
            proofHint = "修改前后对比或投递已读回执",
        ),
        ActionBrickTemplate(
            id = "brick_career_interview",
            categoryCode = "career_life",
            categoryLabel = "求职简历",
            title = "八股/项目高频追问口述演练 3 题",
            slotsCount = 1,
            profileCode = WorkProfile.GENERAL_STUDY.code,
            proofHint = "向 Gemini Live 口述并通过反问",
        ),
        ActionBrickTemplate(
            id = "brick_life_72h",
            categoryCode = "career_life",
            categoryLabel = "现实排雷",
            title = "清掉 1 项 72h 考务/家事硬死线",
            slotsCount = 1,
            profileCode = WorkProfile.GENERAL_STUDY.code,
            proofHint = "办事凭证/通话确认/报名表截图",
        ),
    )

    fun evaluateFlexibleSlotVaultGate(
        verifiedSlotsToday: Int,
        dailyTargetSlots: Int = DEFAULT_DAILY_TARGET_SLOTS,
        slotsPerPass: Int = DEFAULT_SLOTS_PER_WITHDRAW_PASS,
        withdrawsUsedToday: Int = 0,
        bankBalanceMin: Int = 0,
    ): VaultSlotGateVerdict {
        val safeTarget = dailyTargetSlots.coerceIn(8, 28)
        val safeStep = slotsPerPass.coerceIn(1, 6)
        val safeVerified = verifiedSlotsToday.coerceAtLeast(0)
        val safeUsed = withdrawsUsedToday.coerceAtLeast(0)
        val safeBank = bankBalanceMin.coerceAtLeast(0)

        val fullDayMet = safeVerified >= safeTarget
        val unlockedPasses = if (fullDayMet) 99 else (safeVerified / safeStep)
        val remainingPasses = (unlockedPasses - safeUsed).coerceAtLeast(0)
        val mod = safeVerified % safeStep
        val slotsUntilNextPass = if (fullDayMet) 0 else (safeStep - mod)
        val canWithdraw = remainingPasses > 0 || (fullDayMet && safeBank >= 1)

        val cells = (0 until safeTarget).map { idx -> idx < safeVerified }
        val targetHours = "%.1fh".format((safeTarget * SLOT_MINUTES) / 60.0)

        val badge = when {
            fullDayMet -> "${safeTarget}槽满贯解锁"
            remainingPasses > 0 -> "可提现 ${remainingPasses} 次"
            else -> "差 ${slotsUntilNextPass} 槽解锁"
        }

        val reason = when {
            fullDayMet ->
                "今日已达成 ${safeVerified}/${safeTarget} 槽（$targetHours 满贯），可自由支取单 App 放风（余额 ${safeBank}m）。"
            remainingPasses > 0 ->
                "已验 ${safeVerified}/${safeTarget} 槽（每 ${safeStep} 槽解锁 1 张券），可用 ${remainingPasses} 张放风券（单次保底 10m；存款余 ${safeBank}m）。"
            else ->
                "验收锁拦截：已验 ${safeVerified}/${safeTarget} 槽、已用提现 ${safeUsed} 次；再交 ${slotsUntilNextPass} 槽硬验收即可解锁下次放风。"
        }

        return VaultSlotGateVerdict(
            verifiedSlotsToday = safeVerified,
            dailyTargetSlots = safeTarget,
            slotsPerPass = safeStep,
            withdrawsUsedToday = safeUsed,
            unlockedPasses = unlockedPasses,
            remainingPasses = remainingPasses,
            slotsUntilNextPass = slotsUntilNextPass,
            fullDayMet = fullDayMet,
            canWithdraw = canWithdraw,
            bankBalanceMin = safeBank,
            matrixCells = cells,
            statusBadge = badge,
            reason = reason,
        )
    }

    fun appendBrickToQueue(
        existingSlices: List<PlanSliceRow>,
        brick: ActionBrickTemplate,
        day: String,
        nowMs: Long = System.currentTimeMillis(),
    ): List<PlanSliceRow> {
        val count = brick.slotsCount.coerceIn(1, 4)
        val baseOrder = (existingSlices.maxOfOrNull { it.orderIndex } ?: -1) + 1
        val added = (0 until count).map { idx ->
            val suffix = if (count > 1) " (${idx + 1}/$count)" else ""
            PlanSliceRow(
                id = "sl_brick_${nowMs.toString(36)}_${brick.id.takeLast(6)}_$idx",
                day = day,
                title = "${brick.title}$suffix".take(60),
                durationMin = SLOT_MINUTES,
                workProfileCode = brick.profileCode,
                status = "open",
                orderIndex = baseOrder + idx,
                linkedStarNodeId = "",
                createdAt = nowMs + idx,
            )
        }
        return (existingSlices + added).mapIndexed { i, row -> row.copy(orderIndex = i) }
    }

    fun migrateUnfinishedSlices(
        slices: List<PlanSliceRow>,
        action: String, // "rollover" | "downscale" | "drop_done_keep_top2"
        targetDay: String,
    ): List<PlanSliceRow> {
        val openList = slices.filter { it.status != "done" && it.status != "archived" }
        val result = when (action.trim().lowercase()) {
            "rollover" -> openList.mapIndexed { idx, row ->
                row.copy(day = targetDay, orderIndex = idx)
            }
            "downscale" -> openList.mapIndexed { idx, row ->
                val clean = row.title.removePrefix("[微步10m] ").trim()
                row.copy(
                    day = targetDay,
                    title = "[微步10m] $clean".take(60),
                    durationMin = 10,
                    orderIndex = idx,
                )
            }
            "drop_done_keep_top2" -> openList.take(2).mapIndexed { idx, row ->
                row.copy(day = targetDay, orderIndex = idx)
            }
            else -> slices
        }
        return result
    }

    fun summarizeQueueLoad(
        slices: List<PlanSliceRow>,
        verifiedSlotsToday: Int,
        dailyTargetSlots: Int = DEFAULT_DAILY_TARGET_SLOTS,
    ): String {
        val openSlots = slices.count { it.status != "done" && it.status != "archived" }
        val projected = verifiedSlotsToday + openSlots
        val gap = (dailyTargetSlots - projected).coerceAtLeast(0)
        return if (gap == 0) {
            "已验 ${verifiedSlotsToday} 槽 + 待跑 ${openSlots} 槽 = 覆盖 ${projected}/${dailyTargetSlots} 槽目标"
        } else {
            "已验 ${verifiedSlotsToday} 槽 + 待跑 ${openSlots} 槽，距 ${dailyTargetSlots} 槽还差 ${gap} 槽可拼积木"
        }
    }

    fun buildConsultDailySlotsBrief(
        verifiedSlots: Int,
        dailyTargetSlots: Int,
        slotsPerPass: Int,
        openSlices: List<PlanSliceRow>,
        recent7dAvgSlots: Double,
        todayDay: String,
    ): String {
        val avgStr = "%.1f".format(recent7dAvgSlots)
        val queueText = openSlices.take(5).mapIndexed { i, row ->
            "${i + 1}. ${row.title} (${row.durationMin}m)"
        }.ifEmpty { listOf("今日待办队列暂时为空") }.joinToString("\n")
        return """
【语锚 V15 · 弹性槽位与积木排班咨询单 ($todayDay)】
• 当前设定：今日弹性目标 ${dailyTargetSlots} 槽（${dailyTargetSlots * 15} 分钟 · 可在 15–25 槽间随时回调）｜每过审 ${slotsPerPass} 槽解锁 1 次放风
• 客观实证：今日已核销 ${verifiedSlots} 槽｜近7天真实日均 ${avgStr} 槽（记住我有 50% 计划衰减与低意志约束）
• 队列现状（${openSlices.size} 块）：
$queueText

请像务实总参谋一样直接回答我：
1. 结合我近7天日均 ${avgStr} 槽与今天状态，你建议今天把弹性目标设在 12 / 15 / 18 / 20 哪一档最容易起跑且不崩？
2. 给我接下来 90 分钟的 3 块 15m 微步积木顺序，并在文末输出 1 行可导入指令：
【语锚调度】模式=专注 | 放行=无 | 焦点=12字以内现在第1块动作 | 拉回=15 | 验收=做完这15m交哪句话或哪张图
        """.trim()
    }

    fun encodeCustomBricks(list: List<ActionBrickTemplate>): String = AnchorJson.encode(
        list.take(24).map { b ->
            linkedMapOf(
                "id" to b.id,
                "categoryCode" to b.categoryCode,
                "categoryLabel" to b.categoryLabel,
                "title" to b.title,
                "slotsCount" to b.slotsCount.coerceIn(1, 4),
                "profileCode" to b.profileCode,
                "proofHint" to b.proofHint,
                "isCustom" to true,
            )
        },
    )

    fun decodeCustomBricks(json: String?): List<ActionBrickTemplate> {
        if (json.isNullOrBlank()) return emptyList()
        val parsed = runCatching { AnchorJson.parse(json) as? List<*> }.getOrNull() ?: return emptyList()
        return parsed.mapNotNull { elem ->
            val m = elem as? Map<*, *> ?: return@mapNotNull null
            val id = m["id"]?.toString()?.trim().orEmpty()
            val title = m["title"]?.toString()?.trim().orEmpty()
            if (id.isEmpty() || title.isEmpty()) return@mapNotNull null
            ActionBrickTemplate(
                id = id,
                categoryCode = m["categoryCode"]?.toString()?.ifBlank { "custom" } ?: "custom",
                categoryLabel = m["categoryLabel"]?.toString()?.ifBlank { "自定积木" } ?: "自定积木",
                title = title.take(40),
                slotsCount = ((m["slotsCount"] as? Number)?.toInt() ?: 1).coerceIn(1, 4),
                profileCode = m["profileCode"]?.toString()?.ifBlank { WorkProfile.GENERAL_STUDY.code } ?: WorkProfile.GENERAL_STUDY.code,
                proofHint = m["proofHint"]?.toString()?.ifBlank { "交现场实拍或1句结论" } ?: "交现场实拍或1句结论",
                isCustom = true,
            )
        }
    }

    /**
     * V21.0 Dual-Track Evening Guilt-Free Release Window:
     * Replaces painful 10m daytime micro-teasers with a clean 45m guilt-free evening block
     * once the daily baseline slots (default 6) are verified and evening threshold (20:30+) or +2 surplus is reached.
     */
    fun evaluateEveningGuiltFreeWindow(
        verifiedSlotsToday: Int,
        hourOfDay: Int,
        minuteOfHour: Int,
        targetSlots: Int = 6,
        alreadyClaimedToday: Boolean = false,
        grantMinutes: Int = 45,
    ): EveningBreakWindowVerdict {
        val safeTarget = targetSlots.coerceIn(4, 12)
        val safeVerified = verifiedSlotsToday.coerceAtLeast(0)
        val safeGrant = grantMinutes.coerceIn(15, 60)
        val isEveningTime = (hourOfDay > 20) || (hourOfDay == 20 && minuteOfHour >= 30)
        val isSurplusFastTrack = safeVerified >= safeTarget + 2

        return when {
            alreadyClaimedToday -> EveningBreakWindowVerdict(
                canClaim = false,
                claimedToday = true,
                verifiedSlots = safeVerified,
                targetSlots = safeTarget,
                grantMinutes = safeGrant,
                badge = "今晚整块已领",
                reason = "今日 ${safeGrant}m 晚间无罪放风已使用完毕，安心收尾准备明日第 1 步。",
            )
            safeVerified < safeTarget -> EveningBreakWindowVerdict(
                canClaim = false,
                claimedToday = false,
                verifiedSlots = safeVerified,
                targetSlots = safeTarget,
                grantMinutes = safeGrant,
                badge = "差 ${safeTarget - safeVerified} 槽享整块 ${safeGrant}m",
                reason = "告别白天 10m 焦虑撕扯：交满 ${safeTarget} 槽保底（还差 ${safeTarget - safeVerified} 槽）并在 20:30 后即可一次性整块无罪解冻 ${safeGrant}m。",
            )
            !isEveningTime && !isSurplusFastTrack -> EveningBreakWindowVerdict(
                canClaim = false,
                claimedToday = false,
                verifiedSlots = safeVerified,
                targetSlots = safeTarget,
                grantMinutes = safeGrant,
                badge = "20:30 开启整块窗",
                reason = "保底 ${safeVerified}/${safeTarget} 槽已达标！晚 20:30 开启 ${safeGrant}m 无罪整块放风（或再交 2 槽立即直通）。",
            )
            else -> EveningBreakWindowVerdict(
                canClaim = true,
                claimedToday = false,
                verifiedSlots = safeVerified,
                targetSlots = safeTarget,
                grantMinutes = safeGrant,
                badge = "可领 ${safeGrant}m 整块放风",
                reason = "已过审 ${safeVerified}/${safeTarget} 槽！立即一键全解冻黑名单 ${safeGrant} 分钟、关闭所有打断弹窗，到期自动复冻。",
            )
        }
    }
}
