package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import android.content.Context
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.ActiveSlotRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.FragmentRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs
import java.util.UUID

enum class VerdictTier { PASS, CONVERGE, RETRY }

data class ConvergentVerdict(
    val tier: VerdictTier,
    val rule: String = "",
    val nextStep: String = "",
    val gap: String = "",
    val fix5m: String = "",
    val tip: String = "",
    val bankDeltaMin: Int = 0,
    val autoEscalatedFromRetry: Boolean = false,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "tier" to tier.name,
        "rule" to rule,
        "nextStep" to nextStep,
        "gap" to gap,
        "fix5m" to fix5m,
        "tip" to tip,
        "bankDeltaMin" to bankDeltaMin,
        "autoEscalatedFromRetry" to autoEscalatedFromRetry,
    )
}

/**
 * Balanced 3-tier convergent verdict parser & anti-deadlock state machine.
 * Enforces: at most 1 RETRY per slot; the 2nd stall ALWAYS converts to CONVERGE (5m single-point fix).
 */
object ConvergentVerdictEngine {
    const val PASS_BANK_BONUS_MIN = 4
    const val CONVERGE_BANK_BONUS_MIN = 2

    private val VERDICT_RE = Regex("""\[YUMAO_VERDICT\|TIER=(PASS|CONVERGE|RETRY)(?:\|([^\]]+))?\]""", RegexOption.IGNORE_CASE)

    fun parseTag(rawText: String): ConvergentVerdict? {
        val m = VERDICT_RE.find(rawText) ?: return null
        val tierStr = m.groupValues[1].uppercase()
        val tail = m.groupValues.getOrNull(2).orEmpty()
        val kv = HashMap<String, String>()
        tail.split('|').forEach { part ->
            val idx = part.indexOf('=')
            if (idx > 0) {
                kv[part.substring(0, idx).trim().uppercase()] = part.substring(idx + 1).trim()
            }
        }
        return when (tierStr) {
            "PASS" -> ConvergentVerdict(
                tier = VerdictTier.PASS,
                rule = kv["RULE"].orEmpty().ifBlank { "已完成本轮物理推进" },
                nextStep = kv["NEXT"].orEmpty(),
                bankDeltaMin = PASS_BANK_BONUS_MIN,
            )
            "CONVERGE" -> ConvergentVerdict(
                tier = VerdictTier.CONVERGE,
                gap = kv["GAP"].orEmpty().ifBlank { "局部细节仍需单点巩固" },
                fix5m = kv["FIX_5M"].orEmpty().ifBlank { "用 5 分钟补齐刚才卡住的那 1 步" },
                bankDeltaMin = CONVERGE_BANK_BONUS_MIN,
            )
            else -> ConvergentVerdict(
                tier = VerdictTier.RETRY,
                tip = kv["TIP"].orEmpty().ifBlank { "还缺一点具体推进痕迹，补 1 句做了哪一步或近 20m 截图" },
                bankDeltaMin = 0,
            )
        }
    }

    /**
     * Hard anti-deadlock invariant: if retryCount >= 1, a RETRY verdict is forcibly converted into CONVERGE.
     */
    fun reconcile(raw: ConvergentVerdict, currentRetryCount: Int): ConvergentVerdict {
        if (raw.tier == VerdictTier.RETRY && currentRetryCount >= 1) {
            return ConvergentVerdict(
                tier = VerdictTier.CONVERGE,
                gap = raw.tip.ifBlank { "连续两轮卡在同一处，先降难缩小切口" },
                fix5m = "只用 5 分钟完成最小可检查动作，或唤起 Live 带着过这一步",
                bankDeltaMin = CONVERGE_BANK_BONUS_MIN,
                autoEscalatedFromRetry = true,
            )
        }
        return when (raw.tier) {
            VerdictTier.PASS -> raw.copy(bankDeltaMin = PASS_BANK_BONUS_MIN)
            VerdictTier.CONVERGE -> raw.copy(bankDeltaMin = CONVERGE_BANK_BONUS_MIN)
            VerdictTier.RETRY -> raw.copy(bankDeltaMin = 0)
        }
    }

    fun fallbackEvaluate(userText: String, hasFreshScreenshot: Boolean, currentRetryCount: Int): ConvergentVerdict {
        val clean = userText.trim()
        val hasProgress = hasFreshScreenshot || clean.length >= 12
        val raw = when {
            hasProgress && (clean.contains("卡") || clean.contains("错") || clean.contains("混") || clean.contains("忘了")) ->
                ConvergentVerdict(
                    tier = VerdictTier.CONVERGE,
                    gap = clean.take(60),
                    fix5m = "针对刚才提到的卡点做 5 分钟单点修补",
                )
            hasProgress ->
                ConvergentVerdict(
                    tier = VerdictTier.PASS,
                    rule = clean.take(40).ifBlank { "截图核验已留档" },
                    nextStep = "",
                )
            else ->
                ConvergentVerdict(
                    tier = VerdictTier.RETRY,
                    tip = "请补充具体推进痕迹（如页码/修改段落/近 20m 截图）",
                )
        }
        return reconcile(raw, currentRetryCount)
    }

    fun applyToDb(
        context: Context,
        slot: ActiveSlotRow,
        verdict: ConvergentVerdict,
        nowMs: Long = System.currentTimeMillis(),
    ): Int {
        val db = NextDb.get(context)
        val newBank = if (verdict.bankDeltaMin > 0) NextPrefs.addBreakBankMin(context, verdict.bankDeltaMin) else NextPrefs.breakBankMin(context)
        when (verdict.tier) {
            VerdictTier.PASS -> {
                if (!slot.matterId.isNullOrBlank()) {
                    db.touchMatterProgress(
                        id = slot.matterId,
                        nextStepOverride = verdict.nextStep.ifBlank { null },
                        addSlot = 1,
                        nowMs = nowMs,
                    )
                }
                if (verdict.rule.isNotBlank()) {
                    db.insertFragmentIgnoreDup(
                        FragmentRow(
                            id = "ef_${UUID.randomUUID().toString().take(8)}",
                            matterId = slot.matterId,
                            source = "echo_flaw",
                            summary = verdict.rule,
                            rawContent = "PASS 固化口诀",
                            isResolved = true,
                            createdMs = nowMs,
                        ),
                    )
                }
                NextPrefs.setLastVerifyWallMs(context, nowMs)
                db.upsertActiveSlot(slot.copy(status = "DONE", verdictTier = "PASS", retryCount = 0, endsMs = 0L))
            }
            VerdictTier.CONVERGE -> {
                if (!slot.matterId.isNullOrBlank()) {
                    db.touchMatterProgress(
                        id = slot.matterId,
                        nextStepOverride = verdict.fix5m.ifBlank { null },
                        addSlot = 0,
                        nowMs = nowMs,
                    )
                }
                db.insertFragmentIgnoreDup(
                    FragmentRow(
                        id = "ef_${UUID.randomUUID().toString().take(8)}",
                        matterId = slot.matterId,
                        source = "echo_flaw",
                        summary = verdict.gap.ifBlank { "待 5 分钟单点修补" },
                        rawContent = "FIX_5M: ${verdict.fix5m}",
                        isResolved = false,
                        createdMs = nowMs,
                    ),
                )
                NextPrefs.setLastVerifyWallMs(context, nowMs)
                db.upsertActiveSlot(
                    slot.copy(
                        slotMode = "FIX_5M",
                        title = verdict.fix5m.ifBlank { "5 分钟单点修补" }.take(60),
                        durationMin = 5,
                        status = "IDLE",
                        verdictTier = "CONVERGE",
                        retryCount = 0,
                        startedMs = 0L,
                        endsMs = 0L,
                    ),
                )
            }
            VerdictTier.RETRY -> {
                db.upsertActiveSlot(
                    slot.copy(
                        status = "VERIFYING",
                        verdictTier = "RETRY",
                        retryCount = (slot.retryCount + 1).coerceAtMost(1),
                    ),
                )
            }
        }
        MatterSchedulerEngine.recomputeAllDecay(context, nowMs)
        return newBank
    }
}
