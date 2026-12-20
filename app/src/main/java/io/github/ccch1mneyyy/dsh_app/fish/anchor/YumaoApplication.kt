package io.github.ccch1mneyyy.dsh_app.fish.anchor

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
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
            prevHandler?.uncaughtException(thread, throwable)
        }
        runCatching {
            if (NextPrefs.deepSeekApiKey(this).isBlank() && BuildConfig.PRESET_API_KEY.isNotBlank()) {
                NextPrefs.saveDeepSeekConfig(
                    this,
                    baseUrl = BuildConfig.PRESET_API_BASE_URL.ifBlank { NextPrefs.deepSeekBaseUrl(this) },
                    apiKey = BuildConfig.PRESET_API_KEY,
                    model = BuildConfig.PRESET_API_MODEL.ifBlank { NextPrefs.deepSeekModel(this) },
                )
            }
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
