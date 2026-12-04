package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorStateMachine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.AnchorStore
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.AnchorLockActivity

/**
 * Control-center quick tile: displays current lock state & today's passed count;
 * tapping immediately triggers a 3m silence flip (or opens AnchorLockActivity).
 */
class AnchorTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        AnchorStore.init(this)
        val cfg = AnchorStore.config(this)
        if (!cfg.lockEnabled) {
            AnchorStore.updateConfig(this) { it.copy(lockEnabled = true) }
        }
        AnchorKeeperService.ensureRunning(this)
        if (AnchorStore.runtime.state == AnchorState.DEFAULT_LOCK) {
            val nowElapsed = android.os.SystemClock.elapsedRealtime()
            AnchorStore.updateRuntime(this) { rt ->
                AnchorStateMachine.enterSilence3m(rt, nowElapsed, cfg, "tile_trigger")
            }
        }
        val i = Intent(this, AnchorLockActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        runCatching { startActivityAndCollapse(i) }
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        AnchorStore.init(this)
        val cfg = AnchorStore.config(this)
        val st = AnchorStore.ledger(this).statsFor(AnchorStore.todayKey())
        tile.state = if (cfg.lockEnabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = if (cfg.lockEnabled) "静默·过${st.passedCount}次" else "静默:关"
        tile.updateTile()
    }
}
