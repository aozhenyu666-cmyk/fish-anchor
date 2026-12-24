package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import android.provider.Settings
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.*
import java.util.concurrent.Executors

/**
 * Hardware grayscale detox controller (inspired by GitHub DetoxDroid / Grayscaler).
 * Strips color on slippery grey apps, offscreen brick mode, and post-22:30 wind-down;
 * always restores full color for camera, gallery, payment, leisure mode, or when disabled.
 */
object GrayscaleDetoxController {
    private const val KEY_ENABLED = "accessibility_display_daltonizer_enabled"
    private const val KEY_MODE = "accessibility_display_daltonizer"
    private val exec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "GrayscaleDetox").apply { isDaemon = true }
    }

    @Volatile var isGrayActive: Boolean = false
        private set
    @Volatile var lastReason: String = "彩色正常"
        private set

    fun shouldEnableGrayscale(
        featureEnabled: Boolean,
        frontPkg: String,
        modality: TimeModality,
        brickActive: Boolean,
        isWindDown: Boolean,
        isSlipperyGrey: Boolean,
    ): Boolean {
        if (!featureEnabled) return false
        if (frontPkg.contains("fish.anchor", true) || frontPkg.contains("bard", true) || frontPkg.contains("settings", true) || frontPkg.contains("launcher", true)) return false
        if (ProtectedAppPolicy.isCameraQrOrPermissionPackage(frontPkg)) return false
        if (frontPkg in ProtectedAppPolicy.MEDIA_AND_VERIFY_PACKAGES) return false
        if (frontPkg == "com.eg.android.AlipayGphone" || frontPkg == "com.vivo.wallet" || frontPkg == "com.tencent.mm") return false
        if (frontPkg.contains("gallery", true) || frontPkg.contains("album", true) || frontPkg.contains("photos", true)) return false
        if (brickActive) return true
        if (modality == TimeModality.LEISURE) return false
        // v28.4: Never turn the entire phone black-and-white just because clock passed 22:30.
        return isSlipperyGrey
    }

    fun isSystemGrayscaleEnabled(context: Context): Boolean = runCatching {
        Settings.Secure.getInt((context.applicationContext ?: context).contentResolver, KEY_ENABLED, 0) == 1
    }.getOrDefault(isGrayActive)

    fun restoreColorIfDisabled(context: Context) {
        val app = context.applicationContext ?: context
        if (!RuntimePolicyStore.load(app).grayscaleDetoxEnabled && (isGrayActive || isSystemGrayscaleEnabled(app))) {
            setGrayscale(app, false, "开关已关恢复彩色")
        }
    }

    fun syncForContext(
        context: Context,
        frontPkg: String,
        modality: TimeModality,
        brickActive: Boolean,
        isWindDown: Boolean,
    ) {
        val app = context.applicationContext ?: context
        val enabled = RuntimePolicyStore.load(app).grayscaleDetoxEnabled
        val slippery = frontPkg.isNotBlank() && (
            ProtectedAppPolicy.isSlipperyGreyPackage(frontPkg) || frontPkg in NextPrefs.bufferHybridPackages(app)
        )
        val wantGray = shouldEnableGrayscale(enabled, frontPkg, modality, brickActive, isWindDown, slippery)
        val actualGray = isSystemGrayscaleEnabled(app)
        if (wantGray == actualGray && wantGray == isGrayActive) return
        val why = when {
            !enabled -> "开关关闭"
            brickActive -> "变砖离屏"
            wantGray && slippery -> "滑坡灰区"
            else -> "彩色恢复"
        }
        setGrayscale(app, wantGray, why)
    }

    fun setGrayscale(context: Context, enable: Boolean, reason: String) {
        val app = context.applicationContext ?: context
        isGrayActive = enable
        lastReason = if (enable) "灰度护眼（$reason）" else "彩色正常（$reason）"
        val wroteDirect = runCatching {
            val cr = app.contentResolver
            Settings.Secure.putInt(cr, KEY_ENABLED, if (enable) 1 else 0)
            if (enable) Settings.Secure.putInt(cr, KEY_MODE, 0)
            true
        }.getOrDefault(false)
        if (wroteDirect) return

        val (ready, _) = ShizukuProbeClient.checkStatus()
        if (!ready) return
        exec.execute {
            val cmd = if (enable) {
                "settings put secure $KEY_MODE 0 && settings put secure $KEY_ENABLED 1"
            } else {
                "settings put secure $KEY_ENABLED 0"
            }
            runCatching { ShizukuProbeClient.runShellCommand(app, cmd) }
        }
    }
}
