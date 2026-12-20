package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs

object A11ySelfHealer {
    private const val COOLDOWN_MS = 120_000L

    fun attemptAutoHealIfCooledDown(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean {
        val app = context.applicationContext ?: context
        if (!NextPrefs.a11yGuardEnabled(app)) return false
        if (AnchorA11yService.isEnabledInSettings(app)) return true
        val last = NextPrefs.lastA11yHealWallMs(app)
        if (nowMs - last < COOLDOWN_MS) return false
        NextPrefs.setLastA11yHealWallMs(app, nowMs)
        return ShizukuProbeClient.ensureAccessibilityEnabledIfAllowed(app)
    }
}
