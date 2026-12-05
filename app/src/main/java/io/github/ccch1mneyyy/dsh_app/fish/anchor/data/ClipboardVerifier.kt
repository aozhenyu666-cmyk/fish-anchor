package io.github.ccch1mneyyy.dsh_app.fish.anchor.data

import android.content.ClipboardManager
import android.content.Context
import android.os.SystemClock
import io.github.ccch1mneyyy.dsh_app.fish.anchor.a11y.GeminiLauncher
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorStateMachine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ClipboardProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PermitParseResult
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlanParseResult
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ReceiptRecord
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ReceiptVerifyResult
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.KeepAliveWatchdog
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ShizukuFreezeController

sealed interface ClipboardCheckOutcome {
    data object Skipped : ClipboardCheckOutcome
    data class Error(val message: String) : ClipboardCheckOutcome
    data class NeedsApiDoubleCheck(
        val draftEvidence: String,
        val rawClipboard: String,
    ) : ClipboardCheckOutcome

    data class Success(
        val message: String,
        val shouldFinishLockScreen: Boolean,
        val launchLiveMin: Int? = null,
    ) : ClipboardCheckOutcome
}

/**
 * V5.3 Anti-Cheat Clipboard Verifier:
 * - Never updates `lastClipboardSignature` or consumes `CODE` on error (eliminates retry deadlocks).
 * - 【DFY_PLAN】 -> loads DAG queue (0m reward), enters FOCUS_BLOCK, freezes blacklist.
 * - 【DFY_PERMIT】 -> grants single L3 gray-zone app temporary unfreeze + exact expire alarm.
 * - 【DFY_PASS】 -> if OpenAI Judge API Key is configured & strictDoubleCheck=true, routes to
 *   `VerifySubmissionActivity` for stateless blind-test challenge; otherwise applies local PASS/PARTIAL/PIVOT.
 */
object ClipboardVerifier {
    private fun readPrimaryClipWithText(context: Context): Pair<android.content.ClipData?, String> {
        val app = context.applicationContext ?: context
        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null to ""
        val clip = runCatching { cm.primaryClip }.getOrNull() ?: return null to ""
        val text = clip.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(app)?.toString()?.trim().orEmpty()
        return clip to text
    }

    fun readClipboardText(context: Context): String = readPrimaryClipWithText(context).second

    fun checkAndApply(context: Context, manual: Boolean): ClipboardCheckOutcome {
        val app = context.applicationContext ?: context
        AnchorStore.init(app)
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        AnchorStore.lastClipboardCheckWallMs = nowWall

        val (clip, text) = readPrimaryClipWithText(app)
        if (text.isEmpty()) {
            return if (manual) ClipboardCheckOutcome.Error("剪贴板为空，请先复制回复内容。")
            else ClipboardCheckOutcome.Skipped
        }
        if (text == AnchorStore.lastOwnWrittenClipboard) {
            return if (manual) ClipboardCheckOutcome.Error("剪贴板里还是刚发出的【DFY_BRIEF】，请复制回复。")
            else ClipboardCheckOutcome.Skipped
        }

        val ts = runCatching { clip?.description?.timestamp ?: 0L }.getOrDefault(0L)
        val sig = "$ts:${text.hashCode()}"
        if (!manual && sig == AnchorStore.lastClipboardSignature) return ClipboardCheckOutcome.Skipped

        val day = AnchorStore.todayKey(nowWall)
        val cfg = AnchorStore.config(app)

        // 1. Check 【DFY_PLAN】 (0m entertainment reward)
        if (ClipboardProtocol.containsPlanBlock(text)) {
            return when (val planRes = ClipboardProtocol.parsePlanBlock(text)) {
                is PlanParseResult.Rejected -> ClipboardCheckOutcome.Error(planRes.message)
                is PlanParseResult.Parsed -> {
                    AnchorStore.lastClipboardSignature = sig
                    val blocks = planRes.blocks
                    AnchorStore.updateQueue(app) { q -> q.replaceWithPlan(blocks, nowWall) }
                    val first = AnchorStore.queue(app).currentBlock() ?: blocks.first()
                    AnchorStore.updateRuntime(app) { rt ->
                        AnchorStateMachine.enterFocusBlock(rt, nowElapsed, first.durationMin, reason = "plan_loaded")
                    }
                    ShizukuFreezeController.freezeAll(app, "plan_loaded_focus")
                    ClipboardCheckOutcome.Success(
                        message = "✓ 已载入 ${blocks.size} 个 DAG 执行块（0m 娱乐）：当前「${first.title}」(${first.durationMin}m)",
                        shouldFinishLockScreen = false,
                    )
                }
            }
        }

        // 2. Check 【DFY_PERMIT】 (L3 gray-zone single-app permit)
        if (ClipboardProtocol.containsPermitBlock(text)) {
            return when (val pRes = ClipboardProtocol.parsePermitBlock(text, AnchorStore.nonces(app), nowWall, cfg)) {
                is PermitParseResult.Rejected -> ClipboardCheckOutcome.Error(pRes.message)
                is PermitParseResult.Parsed -> {
                    val (canGrant, gateReason) = AnchorStateMachine.canGrantPermit(
                        AnchorStore.runtime, pRes.pkg, day, nowElapsed, cfg,
                    )
                    if (!canGrant) return ClipboardCheckOutcome.Error(gateReason)
                    AnchorStore.lastClipboardSignature = sig
                    AnchorStore.updateNonces(app, pRes.updatedPool)
                    AnchorStore.updateRuntime(app) { rt ->
                        AnchorStateMachine.enterPermit(rt, pRes.pkg, pRes.minutes, day, nowElapsed, cfg)
                    }
                    ShizukuFreezeController.unfreezeSingle(app, pRes.pkg, "dfy_permit")
                    KeepAliveWatchdog.schedulePermitExpireAlarm(app, pRes.pkg, nowWall + pRes.minutes * 60_000L)
                    ClipboardCheckOutcome.Success(
                        message = "🎟 已批准灰区特批 ${pRes.pkg.substringAfterLast('.')} ${pRes.minutes} 分钟（到点强行复冻）",
                        shouldFinishLockScreen = true,
                    )
                }
            }
        }

        // 3. Check 【DFY_PASS】
        if (!ClipboardProtocol.containsPassBlock(text)) {
            return if (manual) {
                ClipboardCheckOutcome.Error("未检测到 【DFY_PLAN】/【DFY_PASS】/【DFY_PERMIT】 块；推荐直接点「提交双重验收」。")
            } else {
                ClipboardCheckOutcome.Skipped
            }
        }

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
            requireGeminiSource = !manual,
        )
        return when (res) {
            is ReceiptVerifyResult.Rejected -> ClipboardCheckOutcome.Error(res.message)
            is ReceiptVerifyResult.Verified -> {
                if (res.result == "LIVE") {
                    AnchorStore.lastClipboardSignature = sig
                    AnchorStore.updateNonces(app, res.updatedPool)
                    AnchorStore.updateLedger(app) { ld ->
                        ld.recordReceipt(
                            ReceiptRecord(
                                atWall = nowWall, day = day, code = res.code, result = "LIVE",
                                task = res.did, did = res.did, score = res.score,
                                breakpoint = res.breakpoint, rewardMin = 0, nextTask = res.breakpoint,
                            ),
                            day = day,
                        )
                    }
                    GeminiLauncher.launchLiveWatch(app, directLive = true, durationMin = res.liveMinutes)
                    return ClipboardCheckOutcome.Success(
                        message = "回执核验通过！切入 Live 盯梢 ${res.liveMinutes} 分钟。",
                        shouldFinishLockScreen = true,
                        launchLiveMin = res.liveMinutes,
                    )
                }

                // Dual verification interception: if Judge API key configured & strict check enabled,
                // DO NOT consume CODE yet — hand off to VerifySubmissionActivity for blind test!
                if (cfg.judgeStrictDoubleCheck && cfg.judgeApiKey.isNotBlank()) {
                    AnchorStore.lastClipboardSignature = sig
                    return ClipboardCheckOutcome.NeedsApiDoubleCheck(
                        draftEvidence = "【来自 Gemini 验收草稿】\n成果：${res.did}\n断点：${res.breakpoint}",
                        rawClipboard = text,
                    )
                }

                AnchorStore.lastClipboardSignature = sig
                AnchorStore.updateNonces(app, res.updatedPool)
                val curTitle = AnchorStore.queue(app).currentBlock()?.title.orEmpty().ifBlank { res.did }
                AnchorStore.updateQueue(app) { q ->
                    if (res.completesBlock) q.completeCurrentBlock(res.breakpoint, nowWall)
                    else q.updateBreakpoint(res.breakpoint, nowWall)
                }
                AnchorStore.updateLedger(app) { ld ->
                    ld.recordReceipt(
                        ReceiptRecord(
                            atWall = nowWall, day = day, code = res.code, result = res.result,
                            task = curTitle, did = res.did, score = res.score,
                            breakpoint = res.breakpoint, rewardMin = res.grantedRewardMin, nextTask = res.breakpoint,
                        ),
                        day = day,
                    )
                }
                if (res.grantedRewardMin > 0) {
                    AnchorStore.updateRuntime(app) { rt ->
                        AnchorStateMachine.enterRewardPass(rt, nowElapsed, rewardMin = res.grantedRewardMin, reason = "pass_${res.result.lowercase()}")
                    }
                    KeepAliveWatchdog.cancelRetrySilenceAlarm(app)
                    ShizukuFreezeController.unfreezeAll(app, "pass_verified")
                    KeepAliveWatchdog.scheduleRefreezeAlarm(app, nowWall + res.grantedRewardMin * 60_000L, isEmergency = false)
                } else {
                    AnchorStore.updateRuntime(app) { rt ->
                        AnchorStateMachine.enterFocusBlock(rt, nowElapsed, AnchorStore.queue(app).currentBlock()?.durationMin ?: 30, reason = "zero_reward_continue")
                    }
                    ShizukuFreezeController.freezeAll(app, "zero_reward_pass")
                }
                ClipboardCheckOutcome.Success(
                    message = "✓ 验收[${res.result} · ${res.score}分]！发放 ${res.grantedRewardMin}m${res.cappedNote}",
                    shouldFinishLockScreen = res.grantedRewardMin > 0,
                )
            }
        }
    }
}
