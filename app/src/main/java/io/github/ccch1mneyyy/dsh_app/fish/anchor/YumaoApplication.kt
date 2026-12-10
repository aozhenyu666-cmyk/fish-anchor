package io.github.ccch1mneyyy.dsh_app.fish.anchor

import android.app.Activity
import android.app.Application
import android.os.Bundle
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import java.util.concurrent.atomic.AtomicInteger

/**
 * V11 Global Process Lifecycle Coordinator:
 * Guarantees every Activity in Fish Anchor keeps `AnchorA11yService.ownUiResumed` accurate
 * without relying on per-Activity manual bookkeeping, preventing flicker across all screens.
 */
class YumaoApplication : Application() {
    private val resumedCount = AtomicInteger(0)

    override fun onCreate() {
        super.onCreate()
        runCatching { com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(applicationContext) }
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox.installGlobalCrashHandler(this)
        registerActivityLifecycleCallbacks(
            object : ActivityLifecycleCallbacks {
                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
                override fun onActivityStarted(activity: Activity) = Unit

                override fun onActivityResumed(activity: Activity) {
                    resumedCount.incrementAndGet()
                    AnchorA11yService.ownUiResumed = true
                    WindowOverlayGuard.dismissInterceptOverlays()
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
