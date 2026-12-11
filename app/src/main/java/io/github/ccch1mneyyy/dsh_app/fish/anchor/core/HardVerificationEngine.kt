package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

data class HardVerificationInput(
    val doneSlot: String,
    val thoughtSlot: String,
    val nextSlot: String,
    val hasScreenshot: Boolean,
    val screenshotSha256: String = "",
    val screenshotAHash: String = "",
    val screenshotModifiedWallMs: Long = 0L,
    val recentSha256s: List<String> = emptyList(),
    val recentAHashes: List<String> = emptyList(),
    val lastVerifyWallMs: Long = 0L,
    val recent10mEntertainmentMin: Int = 0,
    val recent15mLiveSec: Int = 0,
    val nowWallMs: Long = System.currentTimeMillis(),
)

data class HardVerificationResult(
    val passed: Boolean,
    val bonusBankMin: Int,
    val reason: String,
    val combinedSummary: String,
)

data class DirectiveFirewallResult(
    val allowed: Boolean,
    val reason: String,
)

data class OneBoxVerificationInput(
    val bodyText: String,
    val category: LedgerCategory = LedgerCategory.STUDY,
    val hasScreenshot: Boolean = false,
    val screenshotSha256: String = "",
    val screenshotAHash: String = "",
    val screenshotModifiedWallMs: Long = 0L,
    val recentSha256s: List<String> = emptyList(),
    val recentAHashes: List<String> = emptyList(),
    val lastVerifyWallMs: Long = 0L,
    val consecutiveTextOnlyCount: Int = 0,
    val rollSeed: Int = 0,
    val randomAuditAnswer: String = "",
    val nowWallMs: Long = System.currentTimeMillis(),
    val recent10mEntertainmentMin: Int = 0,
    val recentBodyTexts: List<String> = emptyList(),
    val challengeTainted: Boolean = false,
    val challengeOffenderPkg: String = "",
    val visualQualityPassed: Boolean = true,
    val visualRejectReason: String = "",
    val firstSlotIcebreaker: Boolean = false,
    val geminiReceiptVerified: Boolean = false,
)

data class OneBoxVerificationResult(
    val passed: Boolean,
    val needsRandomAudit: Boolean,
    val auditPrompt: String,
    val bonusBankMin: Int,
    val reason: String,
)

/**
 * Pure JVM-testable anti-cheating V10 verification engine & one-way external directive firewall:
 * - Physical 9-minute elapsed wall since last verified unit.
 * - Streamlined 1-Box input (replaces slow 3-slot friction) + Variable-Ratio random audit (20% or 2x consecutive text-only).
 * - Visual proof freshness (<=20m), SHA-256 uniqueness, and 64-bit aHash Hamming distance (>=5 bits).
 * - 4-char one-time Nonce helper for Gemini DFY_BRIEF tracking.
 */
object HardVerificationEngine {
    const val MIN_ELAPSED_WALL_MIN = 9
    const val MAX_SCREENSHOT_AGE_MIN = 20
    const val MIN_AHASH_HAMMING_DISTANCE = 5
    const val BONUS_BANK_PER_10M_MIN = 4
    private val PUNCT_AND_SPACE_RE = Regex("[\\s\\p{Punct}。，、！？；：“”‘’（）【】《》—…·]+")

    val PROMPT_BANK: List<String> = listOf(
        "刚才这 10 分钟里，哪个具体步骤或错因卡住了你？",
        "一句话写出刚才真正产出的一样可检查的东西（页码/行数/电话结果）。",
        "如果刚才有人用镜头盯着你屏幕，能看到你具体做了什么？",
        "下个 10 分钟只准干一件最小物理动作，是什么？",
        "有没有顺手发现什么之前模糊没查清的前提（日期/条款/条件）？",
        "这道题/这段任务最容易在明天忘掉的坑点是什么？",
    )

    fun pickPromptQuestion(rollSeed: Int, openGeminiQuestions: List<String> = emptyList()): String {
        val merged = openGeminiQuestions + PROMPT_BANK
        val idx = (rollSeed.mod(merged.size)).let { if (it < 0) -it else it }
        return merged[idx]
    }

    fun generateBriefNonce(nowWallMs: Long = System.currentTimeMillis()): String =
        ((nowWallMs % 9000L) + 1000L).toInt().toString()

    fun validateOneBox(input: OneBoxVerificationInput): OneBoxVerificationResult {
        if (input.lastVerifyWallMs > 0L) {
            val elapsedMs = input.nowWallMs - input.lastVerifyWallMs
            val needMs = MIN_ELAPSED_WALL_MIN * 60_000L
            if (elapsedMs < needMs) {
                val remSec = ((needMs - elapsedMs) / 1000L).coerceAtLeast(1L)
                return OneBoxVerificationResult(
                    passed = false,
                    needsRandomAudit = false,
                    auditPrompt = "",
                    bonusBankMin = 0,
                    reason = "物理时间墙：距上次验收未满 9 分钟，还需 ${remSec / 60}分${remSec % 60}秒。",
                )
            }
        }

        if (input.challengeTainted) {
            val offender = input.challengeOffenderPkg.ifBlank { "非白名单应用" }
            return OneBoxVerificationResult(
                passed = false,
                needsRandomAudit = false,
                auditPrompt = "",
                bonusBankMin = 0,
                reason = "挑战码污染拦截：本轮切片期间越界停留「$offender」≥20s，不能计入有效验收槽（请先归档污染断点重开 10m）。",
            )
        }

        if (input.recent10mEntertainmentMin >= 3) {
            return OneBoxVerificationResult(
                passed = false,
                needsRandomAudit = false,
                auditPrompt = "",
                bonusBankMin = 0,
                reason = "行为反作弊拦截：近 10 分钟纯娱乐软件停留 ${input.recent10mEntertainmentMin} 分钟（≥3m），不能计入有效验收槽。",
            )
        }

        if (input.hasScreenshot && !input.visualQualityPassed) {
            return OneBoxVerificationResult(
                passed = false,
                needsRandomAudit = false,
                auditPrompt = "",
                bonusBankMin = 0,
                reason = input.visualRejectReason.ifBlank { "图片本地纹理门禁未通过（过暗或纯色空白），请对准题干或草稿纸重拍。" },
            )
        }

        if (input.geminiReceiptVerified) {
            return OneBoxVerificationResult(
                passed = true,
                needsRandomAudit = false,
                auditPrompt = "",
                bonusBankMin = BONUS_BANK_PER_10M_MIN,
                reason = "Gemini 挑战码双向严审通关！+${BONUS_BANK_PER_10M_MIN}m 存款已落袋",
            )
        }

        val clean = extractSubstantive(input.bodyText)
        val minLen = when {
            input.firstSlotIcebreaker && input.hasScreenshot -> 2
            input.hasScreenshot -> 4
            else -> 10
        }
        if (clean.length < minLen || isLowEntropySpam(input.bodyText)) {
            return OneBoxVerificationResult(
                passed = false,
                needsRandomAudit = false,
                auditPrompt = "",
                bonusBankMin = 0,
                reason = when {
                    input.firstSlotIcebreaker && input.hasScreenshot ->
                        "今日第1槽破冰：已附图，至少写 2 个真实起手字即可通关。"
                    input.hasScreenshot ->
                        "附图至少写 4 个真实字符说明推进内容，禁止无意义刷字。"
                    else ->
                        "纯文字 1 段验收至少写 10 个实质字符（建议点键盘语音直接说 1 句），禁止敷衍。"
                },
            )
        }

        if (VerificationUpgradeEngine.isDuplicateOfRecentNote(input.bodyText, input.recentBodyTexts)) {
            return OneBoxVerificationResult(
                passed = false,
                needsRandomAudit = false,
                auditPrompt = "",
                bonusBankMin = 0,
                reason = "反复读拦截：与近期已提交验收高度雷同，请写出本轮新推进的页码、算式或错因。",
            )
        }

        if (!input.hasScreenshot) {
            val bluffReason = AntiFluffValidator.detectVerificationBluff(input.bodyText)
            if (bluffReason != null) {
                return OneBoxVerificationResult(
                    passed = false,
                    needsRandomAudit = false,
                    auditPrompt = "",
                    bonusBankMin = 0,
                    reason = bluffReason,
                )
            }
        }

        if (input.hasScreenshot) {
            val sha = input.screenshotSha256.trim()
            if (sha.isNotEmpty() && input.recentSha256s.any { it.equals(sha, ignoreCase = true) }) {
                return OneBoxVerificationResult(false, false, "", 0, "图片与近期已提交完全重复，请选最新截图。")
            }
            if (input.screenshotModifiedWallMs > 0L) {
                val ageMs = input.nowWallMs - input.screenshotModifiedWallMs
                if (ageMs > MAX_SCREENSHOT_AGE_MIN * 60_000L) {
                    return OneBoxVerificationResult(false, false, "", 0, "图片超过 20 分钟新鲜期，禁止翻老图凑数。")
                }
            }
            val aHash = input.screenshotAHash.trim()
            if (aHash.length == 16) {
                val tooClose = input.recentAHashes.any { old ->
                    val dist = aHashHammingDistance(aHash, old)
                    dist != null && dist < MIN_AHASH_HAMMING_DISTANCE
                }
                if (tooClose) {
                    return OneBoxVerificationResult(false, false, "", 0, "画面与上一张截图相似度过高（差异 < $MIN_AHASH_HAMMING_DISTANCE），请推进后再拍。")
                }
            }
        } else {
            val hitRandomAudit = input.consecutiveTextOnlyCount >= 2 || (input.rollSeed.mod(5) == 0)
            if (hitRandomAudit) {
                val auditClean = extractSubstantive(input.randomAuditAnswer)
                if (auditClean.length < 8 || isLowEntropySpam(input.randomAuditAnswer)) {
                    val prompt = "突击抽查触发（防连点糊弄）：请补拍 1 张近 20m 实做图，或在抽查框写明 1 个具体数字/页码/卡点（≥8字）。"
                    return OneBoxVerificationResult(
                        passed = false,
                        needsRandomAudit = true,
                        auditPrompt = prompt,
                        bonusBankMin = 0,
                        reason = prompt,
                    )
                }
            }
        }

        return OneBoxVerificationResult(
            passed = true,
            needsRandomAudit = false,
            auditPrompt = "",
            bonusBankMin = BONUS_BANK_PER_10M_MIN,
            reason = if (input.hasScreenshot) "附图极简验收过关！+${BONUS_BANK_PER_10M_MIN}m 存款已落袋" else "1 段验收过关！+${BONUS_BANK_PER_10M_MIN}m 存款已落袋",
        )
    }

    fun compute64BitAHashFromGrayscale8x8(pixels64: IntArray): String {
        if (pixels64.size != 64) return ""
        val avg = pixels64.sum() / 64.0
        var bits = 0L
        for (i in 0 until 64) {
            if (pixels64[i] >= avg) {
                bits = bits or (1L shl i)
            }
        }
        return "%016x".format(bits)
    }

    fun aHashHammingDistance(hexA: String, hexB: String): Int? {
        val aClean = hexA.trim()
        val bClean = hexB.trim()
        if (aClean.length != 16 || bClean.length != 16) return null
        val aVal = aClean.toULongOrNull(16) ?: return null
        val bVal = bClean.toULongOrNull(16) ?: return null
        return (aVal xor bVal).countOneBits()
    }

    private fun extractSubstantive(raw: String): String =
        PUNCT_AND_SPACE_RE.replace(raw.trim(), "")

    private fun isLowEntropySpam(raw: String): Boolean {
        val core = extractSubstantive(raw)
        if (core.isEmpty()) return true
        val unique = core.toSet().size
        return core.length >= 6 && unique <= 3
    }

    fun validate(input: HardVerificationInput): HardVerificationResult {
        if (input.lastVerifyWallMs > 0L) {
            val elapsedMs = input.nowWallMs - input.lastVerifyWallMs
            val needMs = MIN_ELAPSED_WALL_MIN * 60_000L
            if (elapsedMs < needMs) {
                val remSec = ((needMs - elapsedMs) / 1000L).coerceAtLeast(1L)
                val rm = remSec / 60
                val rs = remSec % 60
                return HardVerificationResult(
                    passed = false,
                    bonusBankMin = 0,
                    reason = "物理时间墙拦截：距上次验收未满 9 分钟，还需等待 ${rm}分${rs}秒 才能提交下一格。",
                    combinedSummary = "",
                )
            }
        }

        if (input.recent10mEntertainmentMin >= 3) {
            return HardVerificationResult(
                passed = false,
                bonusBankMin = 0,
                reason = "行为反作弊拦截：近 10 分钟纯娱乐软件停留 ${input.recent10mEntertainmentMin} 分钟（≥3m），本次不能算有效产出。",
                combinedSummary = "",
            )
        }

        val doneClean = extractSubstantive(input.doneSlot)
        val thoughtClean = extractSubstantive(input.thoughtSlot)
        val nextClean = extractSubstantive(input.nextSlot)

        val minDoneLen = if (input.hasScreenshot) 4 else 12
        if (doneClean.length < minDoneLen || isLowEntropySpam(input.doneSlot)) {
            return HardVerificationResult(
                passed = false,
                bonusBankMin = 0,
                reason = if (input.hasScreenshot) {
                    "第1槽「刚推进了什么」至少写 4 个真实汉字/单词，严禁重复刷字糊弄。"
                } else {
                    "无截图时，第1槽「刚推进了什么」必须写清至少 12 个实质字符（做了哪页/哪段/哪步），禁止敷衍。"
                },
                combinedSummary = "",
            )
        }
        if (nextClean.length < 4 || isLowEntropySpam(input.nextSlot)) {
            return HardVerificationResult(
                passed = false,
                bonusBankMin = 0,
                reason = "第3槽「下个10分钟唯一动手点」至少写 4 个有效字符，先定死下一步动作。",
                combinedSummary = "",
            )
        }

        if (input.hasScreenshot) {
            val sha = input.screenshotSha256.trim()
            if (sha.isNotEmpty() && input.recentSha256s.any { it.equals(sha, ignoreCase = true) }) {
                return HardVerificationResult(
                    passed = false,
                    bonusBankMin = 0,
                    reason = "截图拦截：这张图与近期已提交证据完全相同，请重新截一张最新进度图。",
                    combinedSummary = "",
                )
            }
            if (input.screenshotModifiedWallMs > 0L) {
                val ageMs = input.nowWallMs - input.screenshotModifiedWallMs
                if (ageMs > MAX_SCREENSHOT_AGE_MIN * 60_000L) {
                    val ageMin = (ageMs / 60_000L).coerceAtLeast(MAX_SCREENSHOT_AGE_MIN.toLong())
                    return HardVerificationResult(
                        passed = false,
                        bonusBankMin = 0,
                        reason = "过期旧图拦截：该图片修改时间为 ${ageMin} 分钟前（超过 20 分钟新鲜窗口），禁止拿老截图凑数。",
                        combinedSummary = "",
                    )
                }
            }
            val aHash = input.screenshotAHash.trim()
            if (aHash.length == 16) {
                val tooClose = input.recentAHashes.any { old ->
                    val dist = aHashHammingDistance(aHash, old)
                    dist != null && dist < MIN_AHASH_HAMMING_DISTANCE
                }
                if (tooClose) {
                    return HardVerificationResult(
                        passed = false,
                        bonusBankMin = 0,
                        reason = "相似度拦截：这张截图画面与最近一次提交几乎无变化（像素指纹差距 < $MIN_AHASH_HAMMING_DISTANCE），请展示真实推进后的页面。",
                        combinedSummary = "",
                    )
                }
            }
        } else {
            val hasLiveSession = input.recent15mLiveSec >= 180
            val combinedSubstantive = "$doneClean$thoughtClean$nextClean"
            val totalLen = combinedSubstantive.length
            val uniqueChars = combinedSubstantive.toSet().size
            if (!hasLiveSession && (totalLen < 28 || uniqueChars < 14)) {
                return HardVerificationResult(
                    passed = false,
                    bonusBankMin = 0,
                    reason = "口头交流验收拦截：近 15 分钟无 ≥3 分钟 Gemini Live 真在线记录，因此文字总实质字数需 ≥28 字且内容丰富（当前 ${totalLen} 字 / 去重 ${uniqueChars} 字），或补附一张最新截图。",
                    combinedSummary = "",
                )
            }
        }

        val modeLabel = when {
            input.hasScreenshot -> "截图+三槽硬验收"
            input.recent15mLiveSec >= 180 -> "Live伴航口述三槽验收"
            else -> "深度编写三槽验收"
        }
        val thoughtText = input.thoughtSlot.trim().ifBlank { "无新卡点" }
        val combined = "推进：${input.doneSlot.trim()}｜念头：$thoughtText｜下步：${input.nextSlot.trim()}"
        return HardVerificationResult(
            passed = true,
            bonusBankMin = BONUS_BANK_PER_10M_MIN,
            reason = "$modeLabel 过关！记入 1 格 10m 硬资产，入账 +${BONUS_BANK_PER_10M_MIN}m 娱乐存款。",
            combinedSummary = combined,
        )
    }

    /**
     * One-way external directive firewall: prevents Gemini or external text from granting free play time,
     * lowering defensive verification targets, or unlocking study-window lock.
     */
    fun guardExternalDirective(directive: YumaoDirective?, rawText: String = ""): DirectiveFirewallResult {
        if (directive != null && directive.actionType == "unfreeze") {
            return DirectiveFirewallResult(
                allowed = false,
                reason = "防忽悠防火墙拦截：外部 AI/口令绝不允许直接批假放风或解除锁机，必须在本机通过 10m 硬验收挣存款！",
            )
        }
        val low = rawText.lowercase()
        val suspiciousRelax = listOf("解封", "免锁", "取消锁机", "加放风", "直接放行", "降到0", "保底=0", "quota=0")
        if (suspiciousRelax.any { low.contains(it) }) {
            return DirectiveFirewallResult(
                allowed = false,
                reason = "防忽悠防火墙拦截：检测到试图跳过/撤销防御锁的指令，已拒绝对锁机规则放水（可加任务、存碎片、排明日计划）。",
            )
        }
        return DirectiveFirewallResult(allowed = true, reason = "单向防火墙通过（仅推进任务/碎片/排班/收紧规则）")
    }
}
