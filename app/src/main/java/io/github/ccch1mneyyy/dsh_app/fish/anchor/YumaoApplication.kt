package io.github.ccch1mneyyy.dsh_app.fish.anchor

import android.app.Activity
import android.app.Application
import android.os.Bundle
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import java.util.concurrent.atomic.AtomicInteger

/**
 * Companion Next lightweight Application entry (PDFBox & legacy WindowOverlayGuard removed).
 */
class YumaoApplication : Application() {
    private val resumedCount = AtomicInteger(0)

    override fun onCreate() {
        super.onCreate()
        if (NextPrefs.deepSeekApiKey(this).isBlank() && BuildConfig.PRESET_API_KEY.isNotBlank()) {
            NextPrefs.saveDeepSeekConfig(
                this,
                baseUrl = BuildConfig.PRESET_API_BASE_URL.ifBlank { NextPrefs.deepSeekBaseUrl(this) },
                apiKey = BuildConfig.PRESET_API_KEY,
                model = BuildConfig.PRESET_API_MODEL.ifBlank { NextPrefs.deepSeekModel(this) },
            )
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
}
