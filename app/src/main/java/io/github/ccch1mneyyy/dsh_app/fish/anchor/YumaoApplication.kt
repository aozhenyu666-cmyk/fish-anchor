package io.github.ccch1mneyyy.dsh_app.fish.anchor

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.atomic.AtomicInteger

/**
 * Companion Next lightweight Application entry (PDFBox & legacy WindowOverlayGuard removed).
 * Includes a minimal local uncaught-exception recorder for OEM runtime diagnostics.
 */
class YumaoApplication : Application() {
    private val resumedCount = AtomicInteger(0)

    override fun onCreate() {
        super.onCreate()
        val prevHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            recordThrowable(this, "uncaught:${thread.name}", throwable)
            runCatching { io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RefreezeAlarmReceiver.scheduleGuardianRevive(this, 8_000L) }
            prevHandler?.uncaughtException(thread, throwable)
        }
        runCatching {
            val cur = io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore.load(this)
            var a2 = cur.agent2Api; var changed = false
            val needsModelUpgrade = a2.activeModel.equals("gemini-3-flash", true) ||
                a2.activeModel.equals("deepseek-v4.1-flash", true) ||
                a2.readTimeoutSec < 20 ||
                a2.modelsChain.any { it.equals("GLM-5.3-Flash", true) || it.equals("hy4flash-free", true) }
            if (BuildConfig.PRESET_API_KEY.isNotBlank() && (NextPrefs.agent2ApiKey(this).isBlank() || a2.baseUrl.isBlank() || needsModelUpgrade)) {
                val rawPreset = BuildConfig.PRESET_API_MODEL.trim().lowercase()
                val m = if (rawPreset.isBlank() || rawPreset == "deepseek-v4.1-flash") "glm-5.4" else rawPreset
                a2 = a2.copy(
                    baseUrl = BuildConfig.PRESET_API_BASE_URL.ifBlank { a2.baseUrl },
                    activeModel = m,
                    system2Model = if (a2.system2Model.isBlank() || a2.system2Model.equals("gemini-2.5-pro", true)) "glm-5.3" else a2.system2Model.lowercase(),
                    docModel = m,
                    readTimeoutSec = 25,
                    modelsChain = listOf(m, "glm-5.4", "glm-5.3", "glm-5.2").distinct(),
                ).normalized()
                NextPrefs.setAgent2ApiKey(this, BuildConfig.PRESET_API_KEY); changed = true
            } else if (needsModelUpgrade) {
                a2 = a2.copy(
                    activeModel = if (a2.activeModel.equals("deepseek-v4.1-flash", true) || a2.activeModel.equals("gemini-3-flash", true)) "glm-5.4" else a2.activeModel.lowercase(),
                    readTimeoutSec = maxOf(a2.readTimeoutSec, 25),
                    modelsChain = listOf("glm-5.4", "glm-5.3", "glm-5.2"),
                ).normalized()
                changed = true
            }
            if (BuildConfig.PRESET_PC_TOKEN.isNotBlank() && (NextPrefs.pcHubToken(this).isBlank() || a2.pcHubBaseUrl.isBlank())) {
                val host = BuildConfig.PRESET_PC_PRIMARY_HOST.trim()
                val pcUrl = if (host.startsWith("http")) host else "https://$host"
                a2 = a2.copy(pcHubBaseUrl = pcUrl, pcVaultBriefEnabled = true, pcSyncEnabled = true, deepTutorUrl = a2.deepTutorUrl.ifBlank { "http://100.77.226.124:3782" })
                NextPrefs.setPcHubToken(this, BuildConfig.PRESET_PC_TOKEN); changed = true
            }
            if (changed) io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore.save(this, cur.copy(agent2Api = a2), "preset", "初始化预置网关")
        }
        registerActivityLifecycleCallbacks(
            object : ActivityLifecycleCallbacks {
                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
                override fun onActivityStarted(activity: Activity) = Unit
                override fun onActivityResumed(activity: Activity) {
                    resumedCount.incrementAndGet()
                    AnchorA11yService.ownUiResumed = true
                }
                override fun onActivityPaused(activity: Activity) {
                    val left = resumedCount.decrementAndGet().coerceAtLeast(0)
                    if (resumedCount.get() < 0) resumedCount.set(0)
                    AnchorA11yService.ownUiResumed = left > 0
                }
                override fun onActivityStopped(activity: Activity) = Unit
                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
                override fun onActivityDestroyed(activity: Activity) = Unit
            },
        )
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            runCatching { io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ServiceRevivalCoordinator.reviveAllBackgroundMonitors(this, "app_cold_start") }
        }, 1_500L)
    }

    companion object {
        private const val CRASH_FILE = "last_crash.txt"

        fun recordThrowable(ctx: Context, tag: String, t: Throwable) {
            runCatching {
                val app = ctx.applicationContext ?: ctx
                val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("Asia/Shanghai")
                }
                val entry = "[${fmt.format(Date())}] $tag\n${t.stackTraceToString().take(4000)}"
                File(app.filesDir, CRASH_FILE).writeText(entry, Charsets.UTF_8)
            }
        }

        fun readLastCrash(ctx: Context): String = runCatching {
            val app = ctx.applicationContext ?: ctx
            val f = File(app.filesDir, CRASH_FILE)
            if (f.exists()) f.readText(Charsets.UTF_8).take(4000) else ""
        }.getOrDefault("")

        fun clearLastCrash(ctx: Context) {
            runCatching {
                val app = ctx.applicationContext ?: ctx
                File(app.filesDir, CRASH_FILE).delete()
            }
        }
    }
}
