package io.github.ccch1mneyyy.dsh_app.fish.anchor.a11y

import android.accessibilityservice.AccessibilityService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveTamperPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.AnchorStore
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorDeviceAdminReceiver
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorKeeperService

/**
 * Runtime enforcement companion for [LiveTamperPolicy] inside [AnchorA11yService].
 */
object LiveTamperGuard {
    fun onWindowEvaluated(
        service: AccessibilityService,
        pkg: String?,
        screenText: String,
    ) {
        val app = service.applicationContext ?: service
        AnchorStore.init(app)
        val cfg = AnchorStore.config(app)
        val now = System.currentTimeMillis()
        val emergencyActive = AnchorStore.runtime.state == AnchorState.EMERGENCY_3M ||
            AnchorStore.runtime.state == AnchorState.REWARD_PASS
        val action = LiveTamperPolicy.evaluateStrike(
            enabled = cfg.lockEnabled && cfg.antiTamperEnabled,
            emergencyBypassActive = emergencyActive,
            pkg = pkg,
            screenText = screenText,
            nowWallMs = now,
        )
        when (action) {
            LiveTamperPolicy.Action.NONE -> Unit
            LiveTamperPolicy.Action.BACK_OUT -> {
                service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                AnchorKeeperService.playHeadsetRecallChimeAndSpeak(app, "已拦截强停操作。先完成当前动作或走 15 秒急救。")
            }
            LiveTamperPolicy.Action.LOCK_AND_HOME -> {
                service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
                if (!AnchorDeviceAdminReceiver.lockScreenNow(app)) {
                    service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                }
            }
        }
    }
}
