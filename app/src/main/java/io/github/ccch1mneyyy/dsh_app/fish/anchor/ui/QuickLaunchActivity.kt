package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import io.github.ccch1mneyyy.dsh_app.fish.anchor.a11y.GeminiLauncher
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorStateMachine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.AnchorStore
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorKeeperService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ShizukuFreezeController

class QuickLaunchActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AnchorStore.init(this)
        AnchorKeeperService.ensureRunning(this)
        when (intent?.action) {
            ACTION_OPEN_VERIFY -> {
                startActivity(Intent(this, VerifySubmissionActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra(VerifySubmissionActivity.EXTRA_MODE, VerifySubmissionActivity.MODE_VERIFY)
                })
            }
            ACTION_TRIGGER_SILENCE -> {
                val cfg = AnchorStore.config(this)
                AnchorStore.flipRollSeed++
                AnchorStore.updateRuntime(this) { rt ->
                    AnchorStateMachine.enterSilence3m(rt, SystemClock.elapsedRealtime(), cfg, "shortcut_silence")
                }
                ShizukuFreezeController.freezeAll(this, "shortcut_silence")
                startActivity(Intent(this, AnchorLockActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                })
            }
            else -> {
                GeminiLauncher.launchLiveWatch(this, directLive = true)
            }
        }
        finish()
    }

    companion object {
        const val ACTION_TRIGGER_SILENCE = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_TRIGGER_SILENCE"
        const val ACTION_DIRECT_LIVE = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_DIRECT_LIVE"
        const val ACTION_OPEN_VERIFY = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_OPEN_VERIFY"
    }
}
