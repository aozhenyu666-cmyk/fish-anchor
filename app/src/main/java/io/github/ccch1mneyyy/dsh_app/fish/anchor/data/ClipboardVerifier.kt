package io.github.ccch1mneyyy.dsh_app.fish.anchor.data

import android.content.ClipboardManager
import android.content.Context
import android.os.SystemClock
import io.github.ccch1mneyyy.dsh_app.fish.anchor.a11y.GeminiLauncher
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorStateMachine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ClipboardProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlanParseResult
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ReceiptRecord
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ReceiptVerifyResult
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.KeepAliveWatchdog
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ShizukuFreezeController

sealed interface ClipboardCheckOutcome {
    data object Skipped : ClipboardCheckOutcome
    data class Error(val message: String) : ClipboardCheckOutcome
    data class Success(
        val message: String,
        val shouldFinishLockScreen: Boolean,
        val launchLiveMin: Int? = null,
    ) : ClipboardCheckOutcome
}

/**
 * V5.2 Anti-Cheat Clipboard Verifier:
 * - 【DFY_PLAN】 -> Loads 1–4 serial blocks into PlanQueueState, enters FOCUS_BLOCK, grants 0m reward, keeps blacklist frozen.
 * - 【DFY_PASS】 -> Enforces 60s dwell + bound CODE + score>=60 + did + breakpoint, unfreezes via Shizuku,
 *   schedules exact refreeze alarm, and enters REWARD_PASS.
 */
object ClipboardVerifier {
    fun checkAndApply(context: Context, manual: Boolean): ClipboardCheckOutcome {
        val app = context.applicationContext ?: context
        AnchorStore.init(app)
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        AnchorStore.lastClipboardCheckWallMs = nowWall

        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return ClipboardCheckOutcome.Skipped
        val clip = runCatching { cm.primaryClip }.getOrNull()
        val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(app)?.toString()?.trim().orEmpty()
        if (text.isEmpty()) {
            return if (manual) ClipboardCheckOutcome.Error("剪贴板为空，请先复制 Gemini 的整段回复。")
            else ClipboardCheckOutcome.Skipped
        }
        if (text == AnchorStore.lastOwnWrittenClipboard) {
            return if (manual) ClipboardCheckOutcome.Error("剪贴板里还是刚发出的【DFY_BRIEF】，请复制 Gemini 的回复。")
            else ClipboardCheckOutcome.Skipped
        }

        val ts = runCatching { clip?.description?.timestamp ?: 0L }.getOrDefault(0L)
        val sig = "$ts:${text.hashCode()}"
        if (!manual && sig == AnchorStore.lastClipboardSignature) return ClipboardCheckOutcome.Skipped
        AnchorStore.lastClipboardSignature = sig

        // 1. Check 【DFY_PLAN】 first (separates planning from pass: 0m entertainment reward!)
        if (ClipboardProtocol.containsPlanBlock(text)) {
            return when (val planRes = ClipboardProtocol.parsePlanBlock(text)) {
                is PlanParseResult.Rejected -> ClipboardCheckOutcome.Error(planRes.message)
                is PlanParseResult.Parsed -> {
                    val blocks = planRes.blocks
                    AnchorStore.updateQueue(app) { q -> q.replaceWithPlan(blocks, nowWall) }
                    val first = blocks.first()
                    AnchorStore.updateRuntime(app) { rt ->
                        AnchorStateMachine.enterFocusBlock(rt, nowElapsed, first.durationMin, reason = "plan_loaded")
                    }
                    ShizukuFreezeController.freezeAll(app, "plan_loaded_focus")
                    ClipboardCheckOutcome.Success(
                        message = "✓ 已载入 ${blocks.size} 个执行块（发 0m 娱乐）：当前第 1 块「${first.title}」(${first.durationMin}m)",
                        shouldFinishLockScreen = false,
                    )
                }
            }
        }

        // 2. Check 【DFY_PASS】
        if (!ClipboardProtocol.containsPassBlock(text)) {
            return if (manual) {
                ClipboardCheckOutcome.Error("未检测到 【DFY_PLAN】 或 【DFY_PASS】 协议块，请复制完整回复。")
            } else {
                ClipboardCheckOutcome.Skipped
            }
        }

        val day = AnchorStore.todayKey(nowWall)
        val cfg = AnchorStore.config(app)
        val rtSnapshot = AnchorStore.runtime
        val res = ClipboardProtocol.parseAndVerifyPass(
            rawClipboard = text,
            noncePool = AnchorStore.nonces(app),
            activeWindowCode = rtSnapshot.activeWindowCode,
            windowStartedElapsedMs = rtSnapshot.geminiWindowStartedElapsedMs,
            nowElapsedMs = nowElapsed,
            nowWall = nowWall,
            day = day,
            ledger = AnchorStore.ledger(app),
            config = cfg,
            lastGeminiForegroundWallMs = AnchorStore.lastGeminiForegroundWallMs,
            requireGeminiSource = true,
        )
        return when (res) {
            is ReceiptVerifyResult.Rejected -> ClipboardCheckOutcome.Error(res.message)
            is ReceiptVerifyResult.Verified -> {
                AnchorStore.updateNonces(app, res.updatedPool)
                val curTitle = AnchorStore.queue(app).currentBlock()?.title.orEmpty().ifBlank { res.did }
                AnchorStore.updateQueue(app) { q -> q.completeCurrentBlock(res.breakpoint, nowWall) }
                AnchorStore.updateLedger(app) { ld ->
                    ld.recordReceipt(
                        ReceiptRecord(
                            atWall = nowWall,
                            day = day,
                            code = res.code,
                            result = res.result,
                            task = curTitle,
                            did = res.did,
                            score = res.score,
                            breakpoint = res.breakpoint,
                            rewardMin = res.grantedRewardMin,
                            nextTask = res.breakpoint,
                        ),
                        day = day,
                    )
                }
                when (res.result) {
                    "LIVE" -> {
                        GeminiLauncher.launchLiveWatch(app, directLive = true, durationMin = res.liveMinutes)
                        ClipboardCheckOutcome.Success(
                            message = "回执核验通过！切入 Live 盯梢 ${res.liveMinutes} 分钟。",
                            shouldFinishLockScreen = true,
                            launchLiveMin = res.liveMinutes,
                        )
                    }
                    else -> {
                        AnchorStore.updateRuntime(app) { rt ->
                            AnchorStateMachine.enterRewardPass(rt, nowElapsed, rewardMin = res.grantedRewardMin, reason = "pass_score_${res.score}")
                        }
                        if (res.grantedRewardMin > 0) {
                            KeepAliveWatchdog.cancelRetrySilenceAlarm(app)
                            ShizukuFreezeController.unfreezeAll(app, "pass_verified")
                            KeepAliveWatchdog.scheduleRefreezeAlarm(
                                app,
                                nowWall + res.grantedRewardMin * 60_000L,
                                isEmergency = false,
                            )
                        } else {
                            ShizukuFreezeController.freezeAll(app, "zero_reward_pass")
                        }
                        ClipboardCheckOutcome.Success(
                            message = "✓ 验收通过 (${res.score}分)！解冻发放 ${res.grantedRewardMin} 分钟通行证${res.cappedNote}",
                            shouldFinishLockScreen = res.grantedRewardMin > 0,
                        )
                    }
                }
            }
        }
    }
}
