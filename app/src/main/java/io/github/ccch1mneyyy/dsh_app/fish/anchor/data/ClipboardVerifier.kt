package io.github.ccch1mneyyy.dsh_app.fish.anchor.data

import android.content.ClipboardManager
import android.content.Context
import android.os.SystemClock
import io.github.ccch1mneyyy.dsh_app.fish.anchor.a11y.GeminiLauncher
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorStateMachine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ClipboardProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ReceiptRecord
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ReceiptVerifyResult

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
 * Shared OriginOS-safe clipboard reader, deduplicator, and 【DFY_PASS】 state applier.
 */
object ClipboardVerifier {
    fun checkAndApply(context: Context, manual: Boolean): ClipboardCheckOutcome {
        val app = context.applicationContext ?: context
        AnchorStore.init(app)
        val nowWall = System.currentTimeMillis()
        AnchorStore.lastClipboardCheckWallMs = nowWall

        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return ClipboardCheckOutcome.Skipped
        val clip = runCatching { cm.primaryClip }.getOrNull()
        val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(app)?.toString()?.trim().orEmpty()
        if (text.isEmpty()) {
            return if (manual) ClipboardCheckOutcome.Error("剪贴板为空，请先复制 Gemini 的整段回复。")
            else ClipboardCheckOutcome.Skipped
        }
        if (text == AnchorStore.lastOwnWrittenClipboard) {
            return if (manual) ClipboardCheckOutcome.Error("剪贴板里还是刚发出的【DFY_BRIEF】，请复制 Gemini 的回执回复。")
            else ClipboardCheckOutcome.Skipped
        }

        val ts = runCatching { clip?.description?.timestamp ?: 0L }.getOrDefault(0L)
        val sig = "$ts:${text.hashCode()}"
        if (!manual && sig == AnchorStore.lastClipboardSignature) return ClipboardCheckOutcome.Skipped
        AnchorStore.lastClipboardSignature = sig

        val day = AnchorStore.todayKey(nowWall)
        val cfg = AnchorStore.config(app)
        val res = ClipboardProtocol.parseAndVerifyReceipt(
            rawClipboard = text,
            noncePool = AnchorStore.nonces(app),
            nowWall = nowWall,
            day = day,
            ledger = AnchorStore.ledger(app),
            config = cfg,
            lastGeminiForegroundWallMs = AnchorStore.lastGeminiForegroundWallMs,
            requireGeminiSource = true,
        )
        return when (res) {
            is ReceiptVerifyResult.Rejected -> {
                if (manual || text.contains("DFY_PASS", ignoreCase = true)) {
                    ClipboardCheckOutcome.Error(res.message)
                } else {
                    ClipboardCheckOutcome.Skipped
                }
            }
            is ReceiptVerifyResult.Verified -> {
                AnchorStore.updateNonces(app, res.updatedPool)
                AnchorStore.updateLedger(app) { ld ->
                    ld.recordReceipt(
                        ReceiptRecord(
                            atWall = nowWall,
                            day = day,
                            code = res.code,
                            result = res.result,
                            task = res.task,
                            rewardMin = res.grantedRewardMin,
                            nextTask = res.nextTask,
                        ),
                        day = day,
                    )
                }
                val nowElapsed = SystemClock.elapsedRealtime()
                when (res.result) {
                    "LIVE" -> {
                        GeminiLauncher.launchLiveWatch(app, directLive = true, durationMin = res.liveMinutes)
                        ClipboardCheckOutcome.Success(
                            message = "回执核验通过！切入 Live 盯梢 ${res.liveMinutes} 分钟。",
                            shouldFinishLockScreen = true,
                            launchLiveMin = res.liveMinutes,
                        )
                    }
                    "PLAN" -> {
                        AnchorStore.updateRuntime(app) { rt ->
                            AnchorStateMachine.enterRewardPass(rt, nowElapsed, rewardMin = 0, reason = "plan_updated")
                        }
                        ClipboardCheckOutcome.Success(
                            message = "已更新下一手目标：「${res.nextTask.ifBlank { res.task }}」",
                            shouldFinishLockScreen = false,
                        )
                    }
                    else -> {
                        AnchorStore.updateRuntime(app) { rt ->
                            AnchorStateMachine.enterRewardPass(rt, nowElapsed, rewardMin = res.grantedRewardMin, reason = "receipt_pass")
                        }
                        ClipboardCheckOutcome.Success(
                            message = "✓ 验收通过！发放 ${res.grantedRewardMin} 分钟通行证${res.cappedNote}",
                            shouldFinishLockScreen = true,
                        )
                    }
                }
            }
        }
    }
}
