package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * V26.10.4 Guided 4-Slot Schedule Rubric & Anti-Deadlock Debate Judge:
 * - Breaks chaotic free-text schedules into 4 inspectable slots (`NOW_ACTION`, `PROOF_METHOD`, `INTERRUPT_DEFENSE`, `NEXT_BLOCK`).
 * - Locks any slot once passed so subsequent rounds NEVER invalidate what the user already got right.
 * - Flags unrealistic bluff pacing (e.g. "5道题做1小时") on Round 1 and extracts a crisp target for MicroBlockService supervision.
 * - Enforces a strict 2-rejection anti-deadlock cap (Round >= 3 passes if >=2 core slots are present) and strips mocking phrases.
 */
object StructuredDebateJudgeEngine {

    const val MAX_REJECTION_ROUNDS = 2
    const val PASS_SCORE_THRESHOLD = 65

    enum class RubricSlotId(val label: String, val shortLabel: String) {
        NOW_ACTION("接下来20分钟精确动作", "20m动作"),
        PROOF_METHOD("验收方式（怎么算做完）", "验收方式"),
        INTERRUPT_DEFENSE("最大打断源与1句防法", "防打断"),
        NEXT_BLOCK("今晚/下一块衔接动作", "今晚衔接"),
    }

    data class SlotStatus(
        val id: RubricSlotId,
        val passed: Boolean,
        val locked: Boolean,
        val detail: String,
        val patchChips: List<String>,
    )

    data class PaceAuditResult(
        val suspicious: Boolean,
        val warning: String,
        val targetSummary: String,
    )

    data class RubricEvaluation(
        val slots: List<SlotStatus>,
        val passedCoreCount: Int,
        val requiredCoreCount: Int,
        val scoreFloor: Int,
        val allCorePassed: Boolean,
        val missingSlots: List<RubricSlotId>,
        val paceAudit: PaceAuditResult,
        val standardTemplate: String,
    )

    data class ReconciledVerdict(
        val passed: Boolean,
        val score: Int,
        val lockedPassedSlotIds: List<String>,
        val missingSlotIds: List<String>,
        val summaryLine: String,
        val nextStepGuide: String,
        val quickPatchChips: List<String>,
        val forcedAntiDeadlockPass: Boolean,
        val targetSummary: String,
    )

    private val ACTION_VERBS = listOf(
        "做", "刷", "写", "投", "背", "看", "改", "整理", "翻开", "完成", "复盘", "听", "记", "梳理", "核对", "练习",
    )

    private val ANCHOR_TOKENS = listOf(
        "页", "题", "篇", "集", "节", "章", "份", "岗", "简历", "模块", "行测", "言语", "资料", "判断", "数量", "申论", "p", "P",
    )

    private val PROOF_TOKENS = listOf(
        "红笔", "拍图", "拍照", "截图", "抄错因", "写错因", "标错因", "口述", "打勾", "对答案",
        "订正清单", "复述", "投递数", "提交", "录屏", "打卡", "拍照发", "发给", "写3条", "错题本",
    )

    private val INTERRUPT_TOKENS = listOf(
        "打断", "防", "阻碍", "手机", "推送", "扣桌", "静音", "专注锁", "困倦", "犯困",
        "起身", "喝水", "站立", "番茄", "闹钟", "放风", "做饭", "b站", "B站", "抖音",
        "小红书", "分心", "免打扰", "断网", "隔绝", "不看", "微信", "弹窗",
    )

    private val NEXT_BLOCK_TOKENS = listOf(
        "今晚", "下一块", "后续", "总计", "一共", "再做", "晚上", "之后", "明天", "明早", "20m后", "完成后",
    )

    private val HOSTILE_PHRASES = listOf(
        "写不出来吗？", "写不出来吗?", "写不出来吗",
        "做不到吗？", "做不到吗?", "做不到吗",
        "连这都写不出来", "连这都", "有这么难吗？", "有这么难吗", "还是写不出",
    )

    private val PACE_SMALL_QTY_REGEX = Regex("""([1-6])\s*道?\s*题""")
    private val PACE_LONG_MIN_REGEX = Regex("""(4[5-9]|[5-9]\d|1\d{2})\s*(?:分钟|min|m)""", RegexOption.IGNORE_CASE)
    private val PACE_HOURS_REGEX = Regex("""([1-3](?:\.\d+)?)\s*(?:个?小时|h)""", RegexOption.IGNORE_CASE)

    fun standardScheduleTemplate(): String =
        "【20m动作】完成___第___页前___题；【验收方式】红笔标错因并拍照；【防打断】手机扣桌开专注锁；【今晚衔接】今晚再完成___。"

    fun quickChipsForSlot(slot: RubricSlotId): List<String> = when (slot) {
        RubricSlotId.NOW_ACTION -> listOf(
            "接下来20m完成言语第10页前15题",
            "接下来20m刷资料分析P14前10题",
            "接下来20m改完简历投2个岗位",
        )
        RubricSlotId.PROOF_METHOD -> listOf(
            "验收：做完用红笔标错因并拍照",
            "验收：拍照发完成页码与对答案结果",
            "验收：截图投递记录并记1条错因",
        )
        RubricSlotId.INTERRUPT_DEFENSE -> listOf(
            "防打断：手机扣桌开专注锁防推送",
            "防打断：若犯困立刻起身喝水站立2分钟",
            "防打断：刷完这20m再去领3m脉冲额度",
        )
        RubricSlotId.NEXT_BLOCK -> listOf(
            "今晚衔接：今晚再做15题并汇总错题本",
            "今晚衔接：20m后核对错因再收尾今晚任务",
        )
    }

    fun quickDiagnosticChipsForAntiFluff(reason: String, isScheduleCard: Boolean): List<String> {
        val r = reason.trim()
        return when {
            r.contains("因果") || r.contains("逻辑") || r.contains("因为") -> listOf(
                "因为上次卡在___，所以这次改为___",
                "如果把题干前提改为___，则结论会变成___",
                "因为手机推送容易打断，所以扣桌开专注锁先干20m",
            )
            r.contains("页码") || r.contains("数字") || r.contains("空话") || r.contains("事实") -> listOf(
                "完成言语第10页前15题，用红笔标错因并拍照",
                "改完1页简历并投递2个目标岗位，截图留档",
                "对照错题本重做3道同类母题并写1句避坑口诀",
            )
            isScheduleCard -> listOf(
                standardScheduleTemplate(),
                "验收：红笔标错因并拍照",
                "防打断：手机扣桌开专注锁",
            )
            else -> listOf(
                "因为___，具体物理动作：___（红笔/拍照验收）",
                "已完成第___页___题，核心错因在于___",
            )
        }
    }

    fun evaluateScheduleRubric(
        rawAnswer: String,
        previouslyLocked: Set<RubricSlotId> = emptySet(),
    ): RubricEvaluation {
        val text = rawAnswer.trim()
        val hasNumber = text.any { it.isDigit() }
        val hasAction = ACTION_VERBS.any { text.contains(it) }
        val hasAnchor = ANCHOR_TOKENS.any { text.contains(it, ignoreCase = true) }

        val nowActionDetected = hasAction && (hasAnchor || hasNumber)
        val proofDetected = PROOF_TOKENS.any { text.contains(it, ignoreCase = true) }
        val defenseDetected = INTERRUPT_TOKENS.any { text.contains(it, ignoreCase = true) }
        val nextDetected = NEXT_BLOCK_TOKENS.any { text.contains(it, ignoreCase = true) }

        val nowPassed = RubricSlotId.NOW_ACTION in previouslyLocked || nowActionDetected
        val proofPassed = RubricSlotId.PROOF_METHOD in previouslyLocked || proofDetected
        val defensePassed = RubricSlotId.INTERRUPT_DEFENSE in previouslyLocked || defenseDetected
        val nextPassed = RubricSlotId.NEXT_BLOCK in previouslyLocked || nextDetected

        val slots = listOf(
            SlotStatus(
                id = RubricSlotId.NOW_ACTION,
                passed = nowPassed,
                locked = RubricSlotId.NOW_ACTION in previouslyLocked || nowPassed,
                detail = if (nowPassed) "已锁定具体动作与页码/题量" else "缺页码/题量/岗位的具体动词",
                patchChips = quickChipsForSlot(RubricSlotId.NOW_ACTION),
            ),
            SlotStatus(
                id = RubricSlotId.PROOF_METHOD,
                passed = proofPassed,
                locked = RubricSlotId.PROOF_METHOD in previouslyLocked || proofPassed,
                detail = if (proofPassed) "已明确可核验的产出证据" else "缺“怎么做完算过”（如红笔标错因/拍照）",
                patchChips = quickChipsForSlot(RubricSlotId.PROOF_METHOD),
            ),
            SlotStatus(
                id = RubricSlotId.INTERRUPT_DEFENSE,
                passed = defensePassed,
                locked = RubricSlotId.INTERRUPT_DEFENSE in previouslyLocked || defensePassed,
                detail = if (defensePassed) "已写出防打断抓手" else "缺最大打断源及具体防法（如手机扣桌/起身喝水）",
                patchChips = quickChipsForSlot(RubricSlotId.INTERRUPT_DEFENSE),
            ),
            SlotStatus(
                id = RubricSlotId.NEXT_BLOCK,
                passed = nextPassed,
                locked = RubricSlotId.NEXT_BLOCK in previouslyLocked || nextPassed,
                detail = if (nextPassed) "已交代今晚/后续衔接" else "可选：补充今晚衔接",
                patchChips = quickChipsForSlot(RubricSlotId.NEXT_BLOCK),
            ),
        )

        val coreSlots = slots.filter { it.id != RubricSlotId.NEXT_BLOCK }
        val passedCoreCount = coreSlots.count { it.passed }
        val missingCore = coreSlots.filterNot { it.passed }.map { it.id }
        val paceAudit = auditUnitPace(text)
        val scoreFloor = (35 + passedCoreCount * 15 + if (nextPassed) 5 else 0).coerceIn(0, 95)

        return RubricEvaluation(
            slots = slots,
            passedCoreCount = passedCoreCount,
            requiredCoreCount = coreSlots.size,
            scoreFloor = scoreFloor,
            allCorePassed = missingCore.isEmpty(),
            missingSlots = missingCore,
            paceAudit = paceAudit,
            standardTemplate = standardScheduleTemplate(),
        )
    }

    fun auditUnitPace(rawAnswer: String): PaceAuditResult {
        val text = rawAnswer.trim()
        val smallMatch = PACE_SMALL_QTY_REGEX.find(text)
        val longMinMatch = PACE_LONG_MIN_REGEX.find(text)
        val hourMatch = PACE_HOURS_REGEX.find(text)
        val smallQty = smallMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
        val longMinutes = longMinMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
        val hasSuspiciousSmallLarge = smallQty != null && smallQty <= 6 && (
            (longMinutes != null && longMinutes >= 45) ||
                (hourMatch != null && !text.contains("今晚") && !text.contains("总计"))
            )
        val hasDirectHourPerSmall = smallQty != null && smallQty <= 6 && hourMatch != null &&
            Regex("""[1-6]\s*道?\s*题.{0,8}[1-3](?:\.\d+)?\s*(?:个?小时|h)""", RegexOption.IGNORE_CASE).containsMatchIn(text)

        val suspicious = hasDirectHourPerSmall || hasSuspiciousSmallLarge
        val warning = if (suspicious) {
            "配速预警：写“${smallQty}题耗时较长”极易变相拖延磨洋工，请拆分这20分钟明确题量或写清具体卡壳公式。"
        } else {
            ""
        }
        val targetSummary = extractConciseTargetSummary(text)
        return PaceAuditResult(suspicious = suspicious, warning = warning, targetSummary = targetSummary)
    }

    private fun extractConciseTargetSummary(text: String): String {
        val clean = text.replace(Regex("""【[^】]{1,12}】"""), "").trim()
        val pageM = Regex("""([Pp第]?\s*\d+\s*页?)""").find(clean)?.value?.replace(" ", "")
        val qtyM = Regex("""前?\s*(\d+\s*道?\s*题|\d+\s*个?\s*岗|\d+\s*份)""").find(clean)?.value?.replace(" ", "")
        val topic = listOf("资料分析", "言语", "判断", "数量", "申论", "简历", "投递", "错题")
            .firstOrNull { clean.contains(it) }
        val assembled = listOfNotNull(topic, pageM, qtyM).joinToString("·").trim()
        if (assembled.isNotBlank()) return assembled.take(24)
        return clean.lineSequence().firstOrNull()?.take(20).orEmpty().ifBlank { "20m聚焦切片" }
    }

    fun sanitizeCoachText(raw: String): String {
        var out = raw.trim()
        for (bad in HOSTILE_PHRASES) {
            out = out.replace(bad, "")
        }
        return out.replace(Regex("""\s{2,}"""), " ").trim().trimEnd('，', ',', ' ')
    }

    fun reconcileVerdict(
        attemptRound: Int,
        rawAnswer: String,
        localEval: RubricEvaluation,
        aiScore: Int?,
        aiPassed: Boolean?,
        aiCritique: String,
        aiCounterQ: String,
        previousRoundScore: Int,
        isScheduleCard: Boolean = true,
    ): ReconciledVerdict {
        val round = attemptRound.coerceAtLeast(1)
        val effectiveScore = maxOf(
            aiScore ?: localEval.scoreFloor,
            localEval.scoreFloor,
            previousRoundScore,
        ).coerceIn(0, 100)

        val lockedIds = localEval.slots.filter { it.passed }.map { it.id.name }
        val lockedLabels = localEval.slots.filter { it.passed }.joinToString("、") { it.id.shortLabel }
        val missingIds = localEval.missingSlots.map { it.name }
        val cleanCritique = sanitizeCoachText(aiCritique)
        val cleanCounterQ = sanitizeCoachText(aiCounterQ)

        // 1. Pace bluff guard on Round 1
        if (localEval.paceAudit.suspicious && round == 1) {
            return ReconciledVerdict(
                passed = false,
                score = minOf(effectiveScore, 58),
                lockedPassedSlotIds = lockedIds,
                missingSlotIds = (missingIds + RubricSlotId.NOW_ACTION.name).distinct(),
                summaryLine = "第 $round/$MAX_REJECTION_ROUNDS 轮定位（${minOf(effectiveScore, 58)}分）：${if (lockedLabels.isNotBlank()) "✅ 已锁定：$lockedLabels" else "请先明确20分钟真实题量"}",
                nextStepGuide = localEval.paceAudit.warning,
                quickPatchChips = listOf(
                    "改配速：接下来20m完成10题并标出卡壳步骤",
                    "改配速：若难题卡壳，先用15m只攻前5道+对答案抄公式",
                ) + quickChipsForSlot(localEval.missingSlots.firstOrNull() ?: RubricSlotId.PROOF_METHOD).take(1),
                forcedAntiDeadlockPass = false,
                targetSummary = localEval.paceAudit.targetSummary,
            )
        }

        // 2. All core rubric slots satisfied + fair AI check
        if (localEval.allCorePassed && !localEval.paceAudit.suspicious &&
            (aiPassed != false || effectiveScore >= PASS_SCORE_THRESHOLD || round >= 2)
        ) {
            val finalScore = maxOf(effectiveScore, 75)
            return ReconciledVerdict(
                passed = true,
                score = finalScore,
                lockedPassedSlotIds = lockedIds,
                missingSlotIds = emptyList(),
                summaryLine = "✓ ${finalScore}分过关！动作、验收与防打断均已锁定，立刻开跑 20m",
                nextStepGuide = cleanCritique.ifBlank { "执行锚点：${localEval.paceAudit.targetSummary}" },
                quickPatchChips = emptyList(),
                forcedAntiDeadlockPass = false,
                targetSummary = localEval.paceAudit.targetSummary,
            )
        }

        // 3. Anti-deadlock cap after 2 rejections: avoid endless punishment loop
        val eligibleForAntiDeadlock = if (isScheduleCard) {
            localEval.passedCoreCount >= 2 && rawAnswer.trim().length >= 18
        } else {
            rawAnswer.trim().length >= 14
        }
        if (round > MAX_REJECTION_ROUNDS && eligibleForAntiDeadlock) {
            val passScore = maxOf(effectiveScore, 70)
            return ReconciledVerdict(
                passed = true,
                score = passScore,
                lockedPassedSlotIds = lockedIds,
                missingSlotIds = emptyList(),
                summaryLine = "✓ 防死锁放行（${passScore}分）：已为你锁死「${localEval.paceAudit.targetSummary}」，切勿空耗在输入框，直接开干 20m！",
                nextStepGuide = "20 分钟结束后将校验完成页码/错因。",
                quickPatchChips = emptyList(),
                forcedAntiDeadlockPass = true,
                targetSummary = localEval.paceAudit.targetSummary,
            )
        }

        // 4. Constructive guided rejection with locked slots & 1-tap patch chips
        val firstMissing = localEval.missingSlots.firstOrNull() ?: RubricSlotId.PROOF_METHOD
        val missingText = if (localEval.missingSlots.isNotEmpty()) {
            localEval.missingSlots.joinToString(" + ") { it.shortLabel }
        } else {
            firstMissing.shortLabel
        }
        val lockedBanner = if (lockedLabels.isNotBlank()) "✅ 已达标锁定【$lockedLabels】｜" else ""
        val summary = "第 $round/$MAX_REJECTION_ROUNDS 轮引导（${effectiveScore}分）：${lockedBanner}还差【$missingText】，点下方快捷补丁即可过关"
        val guide = cleanCounterQ.ifBlank {
            when (firstMissing) {
                RubricSlotId.NOW_ACTION -> "请补写接下来20分钟精确到页码/题量的动作（可直接点下方卡片一键补入）。"
                RubricSlotId.PROOF_METHOD -> "请补1句怎么验收算做完（例如点下方“红笔标错因并拍照”）。"
                RubricSlotId.INTERRUPT_DEFENSE -> "请补1句最可能打断你的原因及防法（例如点下方“手机扣桌开专注锁”）。"
                RubricSlotId.NEXT_BLOCK -> "可顺手写一句今晚或下一块衔接任务。"
            }
        }
        val chips = localEval.missingSlots.flatMap { quickChipsForSlot(it).take(2) }.ifEmpty {
            quickChipsForSlot(firstMissing)
        }.take(4)

        return ReconciledVerdict(
            passed = false,
            score = effectiveScore,
            lockedPassedSlotIds = lockedIds,
            missingSlotIds = missingIds,
            summaryLine = summary,
            nextStepGuide = guide,
            quickPatchChips = chips,
            forcedAntiDeadlockPass = false,
            targetSummary = localEval.paceAudit.targetSummary,
        )
    }
}
