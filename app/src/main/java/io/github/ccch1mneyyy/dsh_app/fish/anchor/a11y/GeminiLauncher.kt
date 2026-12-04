package io.github.ccch1mneyyy.dsh_app.fish.anchor.a11y

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.R
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorStateMachine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiNodeMatcher
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveCheckMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.AnchorStore
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorKeeperService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ProxyGate

object GeminiLauncher {
    private const val CHANNEL_ID = "fish-anchor-launch"
    private const val NOTIF_ID = 7701
    private val main = Handler(Looper.getMainLooper())

    /**
     * Idempotent singleton launcher for Gemini Plan (定计划) or Verify (交图验收):
     * - If an active window of `targetState` with `stateEndsElapsedMs > now` is already running,
     *   never resets its 10m timer or regenerates CODE!
     */
    fun launchPlanPass(context: Context, onDone: ((ok: Boolean) -> Unit)? = null) {
        launchTextSingleton(context, AnchorState.GEMINI_PLAN_PASS) { ok, _ -> onDone?.invoke(ok) }
    }

    fun launchVerifyPass(context: Context, onDone: ((ok: Boolean, code: String) -> Unit)? = null) {
        launchTextSingleton(context, AnchorState.GEMINI_VERIFY_PASS, onDone)
    }

    private fun launchTextSingleton(
        context: Context,
        targetState: AnchorState,
        onDone: ((ok: Boolean, code: String) -> Unit)? = null,
    ) {
        val app = context.applicationContext ?: context
        val runNow = Runnable {
            AnchorStore.init(app)
            GeminiLiveAutomator.cancel()
            val cfg = AnchorStore.config(app)
            val nowElapsed = SystemClock.elapsedRealtime()
            val nowWall = System.currentTimeMillis()
            val prevRt = AnchorStore.runtime

            if (AnchorStateMachine.isGeminiInCooldown(prevRt, nowElapsed)) {
                val remSec = AnchorStateMachine.geminiCooldownRemainingSec(prevRt, nowElapsed)
                Toast.makeText(app, "连续空手冷却中，剩余 ${remSec / 60}m${remSec % 60}s，请做保底任务", Toast.LENGTH_LONG).show()
                onDone?.invoke(false, "")
                return@Runnable
            }

            val alreadyActive = prevRt.state == targetState && prevRt.stateEndsElapsedMs > nowElapsed
            val code: String
            val brief: String
            if (targetState == AnchorState.GEMINI_PLAN_PASS) {
                code = ""
                brief = AnchorStore.buildPlanBrief(app, nowWall)
            } else {
                val pair = AnchorStore.buildVerifyBrief(app, nowWall)
                code = pair.first
                brief = pair.second
            }

            // Copy brief on fresh entry OR if user clipboard doesn't hold a valid receipt yet
            if (!alreadyActive || AnchorStore.lastOwnWrittenClipboard.isBlank()) {
                copyToClipboard(app, brief, label = if (targetState == AnchorState.GEMINI_PLAN_PASS) "语锚·定计划简报" else "语锚·验收简报")
            }

            AnchorStore.updateRuntime(app) { rt ->
                AnchorStateMachine.enterOrResumeGeminiWindow(
                    runtime = rt,
                    nowElapsedMs = nowElapsed,
                    targetState = targetState,
                    durationMin = cfg.geminiPassDurationMin,
                    code = code,
                )
            }
            AnchorStore.lastGeminiForegroundWallMs = nowWall

            ProxyGate.ensureProxyThen(app) {
                val opened = startGeminiActivityNoReset(app)
                val leftMin = (AnchorStateMachine.stateRemainingSec(AnchorStore.runtime, SystemClock.elapsedRealtime()) / 60).coerceAtLeast(1)
                if (opened) {
                    val tip = if (alreadyActive) {
                        "回到 Gemini（保留原倒计时剩 ${leftMin}m${if (code.isNotBlank()) " | CODE:$code" else ""}）"
                    } else if (targetState == AnchorState.GEMINI_PLAN_PASS) {
                        "已复制定计划简报，限时 ${cfg.geminiPassDurationMin} 分钟"
                    } else {
                        "已复制验收简报 (CODE:$code)，限时 ${cfg.geminiPassDurationMin} 分钟"
                    }
                    Toast.makeText(app, tip, Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(app, "未检测到官方 Gemini App，简报已写入剪贴板", Toast.LENGTH_LONG).show()
                }
                onDone?.invoke(opened, code)
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) runNow.run() else main.post(runNow)
    }

    fun launchLiveWatch(
        context: Context,
        directLive: Boolean? = null,
        durationMin: Int? = null,
        explicitBrief: String? = null,
        skipClipboardAndBrief: Boolean = false,
        onDone: ((ok: Boolean, reason: String) -> Unit)? = null,
    ) {
        val app = context.applicationContext ?: context
        val runnable = Runnable {
            launchLiveOnMain(app, directLive, durationMin, explicitBrief, skipClipboardAndBrief, onDone)
        }
        if (Looper.myLooper() == Looper.getMainLooper()) runnable.run() else main.post(runnable)
    }

    private fun launchLiveOnMain(
        app: Context,
        directLiveArg: Boolean?,
        durationMinArg: Int?,
        explicitBrief: String?,
        skipClipboardAndBrief: Boolean,
        onDone: ((Boolean, String) -> Unit)?,
    ) {
        AnchorStore.init(app)
        val cfg = AnchorStore.config(app)
        val nowElapsed = SystemClock.elapsedRealtime()
        if (!skipClipboardAndBrief && AnchorStateMachine.isGeminiInCooldown(AnchorStore.runtime, nowElapsed)) {
            val remSec = AnchorStateMachine.geminiCooldownRemainingSec(AnchorStore.runtime, nowElapsed)
            Toast.makeText(app, "Gemini 冷却中（${remSec / 60}m${remSec % 60}s），请先做保底任务", Toast.LENGTH_LONG).show()
            onDone?.invoke(false, "gemini_cooldown")
            return
        }
        val useDirect = if (skipClipboardAndBrief) true else (directLiveArg ?: (cfg.defaultLaunchMode == "direct_live"))
        val brief = if (skipClipboardAndBrief) "" else (explicitBrief?.takeIf { it.isNotBlank() } ?: AnchorStore.buildLiveCommandBrief(app))

        if (!skipClipboardAndBrief && brief.isNotBlank()) {
            copyToClipboard(app, brief, label = "语锚·静默 Live 指令")
        }

        AnchorKeeperService.silenceTtsAndReleaseFocus(app)
        runCatching {
            val am = app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            @Suppress("DEPRECATION")
            am?.abandonAudioFocus(null)
        }

        AnchorStore.updateRuntime(app) { rt ->
            AnchorStateMachine.enterGeminiLiveWatch(
                rt,
                nowElapsed,
                cfg,
                durationMin = durationMinArg ?: cfg.liveWatchDurationMin,
            )
        }

        ProxyGate.ensureProxyThen(app) {
            val opened = startGeminiActivityNoReset(app)
            if (!opened) {
                Toast.makeText(app, "未检测到官方 Gemini App，指令已复制到剪贴板", Toast.LENGTH_LONG).show()
                onDone?.invoke(false, "gemini_not_installed")
                return@ensureProxyThen
            }

            val reqShare = cfg.liveCheckMode == LiveCheckMode.SCREEN_SHARE_REQUIRED || cfg.liveCheckMode == LiveCheckMode.VISUAL_LIVE
            val reqCam = cfg.liveCheckMode == LiveCheckMode.CAMERA_REQUIRED
            if (AnchorA11yService.isConnected(app) && AnchorA11yService.instance != null) {
                GeminiLiveAutomator.run(
                    app = app,
                    brief = brief,
                    directLive = useDirect,
                    requestScreenShare = reqShare,
                    requestCamera = reqCam,
                ) { ok, reason ->
                    onDone?.invoke(ok, reason)
                }
            } else {
                Toast.makeText(app, "已打开 Gemini（指令在剪贴板），开启无障碍可自动进 Live", Toast.LENGTH_LONG).show()
                onDone?.invoke(true, "opened_manual_a11y_off")
            }
        }
    }

    /** Never pass FLAG_ACTIVITY_CLEAR_TOP so active Gemini Live / text session stack is preserved. */
    private fun startGeminiActivityNoReset(app: Context): Boolean {
        val pm = app.packageManager
        val intents = GeminiNodeMatcher.GEMINI_PACKAGES.mapNotNull { pkg ->
            runCatching { pm.getLaunchIntentForPackage(pkg) }.getOrNull()?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        if (intents.isEmpty()) return false
        val a11y = AnchorA11yService.instance
        if (a11y != null) {
            for (intent in intents) {
                if (a11y.launchIntent(intent)) return true
            }
        }
        for (intent in intents) {
            if (runCatching { app.startActivity(intent); true }.getOrDefault(false)) return true
        }
        return postFullScreenFallback(app, intents.first())
    }

    fun copyToClipboard(app: Context, text: String, label: String = "语锚·静默") {
        if (text.isBlank()) return
        runCatching {
            val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
            cm.setPrimaryClip(ClipData.newPlainText(label, text))
            AnchorStore.lastOwnWrittenClipboard = text.trim()
        }
    }

    private fun postFullScreenFallback(app: Context, intent: Intent): Boolean = runCatching {
        val nm = app.getSystemService(NotificationManager::class.java) ?: return@runCatching false
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Gemini 直达切回", NotificationManager.IMPORTANCE_HIGH).apply {
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
            )
        }
        val pi = PendingIntent.getActivity(app, NOTIF_ID, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notif = Notification.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_live)
            .setContentTitle("⚡ 切入 Gemini")
            .setContentText("简报已写入剪贴板，点击直达 Gemini")
            .setCategory(Notification.CATEGORY_CALL)
            .setFullScreenIntent(pi, true)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setTimeoutAfter(30_000L)
            .build()
        nm.notify(NOTIF_ID, notif)
        true
    }.getOrDefault(false)
}
