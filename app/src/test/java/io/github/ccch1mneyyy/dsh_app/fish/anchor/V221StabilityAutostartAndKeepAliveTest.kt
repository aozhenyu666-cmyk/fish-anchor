package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StabilityCheckInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StabilityHealthEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.A11ySelfHealer
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RefreezeAlarmReceiver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V221StabilityAutostartAndKeepAliveTest {

    private fun resolveProjectRoot(): File {
        val candidates = listOf(File("."), File(".."))
        return candidates.firstOrNull { File(it, "app/src/main/assets/cockpit/app.js").isFile }
            ?: error("Could not locate project root from ${File(".").absolutePath}")
    }

    @Test
    fun stabilityHealthEngineScoresAllTiersAccurately() {
        val full = StabilityHealthEngine.evaluate(
            StabilityCheckInput(
                batteryOptimizationIgnored = true,
                exactAlarmGranted = true,
                guardianServiceRunning = true,
                a11yAlive = true,
                a11yOfflineSelfHealReady = true,
                sseOrRecentPcSyncOk = true,
            ),
        )
        assertEquals(6, full.readyCount)
        assertEquals(6, full.totalCount)
        assertEquals(100, full.scorePct)
        assertEquals("全项稳固就绪", full.statusLabel)
        assertTrue(full.items.all { it.ok })

        val partial = StabilityHealthEngine.evaluate(
            StabilityCheckInput(
                batteryOptimizationIgnored = true,
                exactAlarmGranted = true,
                guardianServiceRunning = true,
                a11yAlive = true,
                a11yOfflineSelfHealReady = false,
                sseOrRecentPcSyncOk = false,
            ),
        )
        assertEquals(4, partial.readyCount)
        assertTrue(partial.statusLabel.contains("待补 2 项"))
        assertFalse(partial.items.first { it.key == "offline_heal" }.ok)

        val critical = StabilityHealthEngine.evaluate(
            StabilityCheckInput(
                batteryOptimizationIgnored = false,
                exactAlarmGranted = false,
                guardianServiceRunning = false,
                a11yAlive = false,
                a11yOfflineSelfHealReady = false,
                sseOrRecentPcSyncOk = false,
            ),
        )
        assertEquals(0, critical.readyCount)
        assertEquals(0, critical.scorePct)
        assertTrue(critical.statusLabel.contains("高风险"))
    }

    @Test
    fun shizukuAntiKillGrantScriptContainsAllOemKeepAliveDirectives() {
        val script = A11ySelfHealer.buildPermanentSelfHealGrantScript("io.github.ccch1mneyyy.dsh_app.fish.anchor")
        assertTrue(script.contains("WRITE_SECURE_SETTINGS"))
        assertTrue(script.contains("ACCESS_RESTRICTED_SETTINGS"))
        assertTrue(script.contains("RUN_IN_BACKGROUND"))
        assertTrue(script.contains("RUN_ANY_IN_BACKGROUND"))
        assertTrue(script.contains("SYSTEM_ALERT_WINDOW"))
        assertTrue(script.contains("SCHEDULE_EXACT_ALARM"))
        assertTrue(script.contains("dumpsys deviceidle whitelist"))
        assertTrue(script.contains("set-standby-bucket"))
        assertTrue(script.contains("SELF_HEAL_GRANT_OK"))
    }

    @Test
    fun manifestAndReceiverWireBootUnlockQuickbootAndGuardianRevive() {
        assertEquals(
            "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_GUARDIAN_REVIVE",
            RefreezeAlarmReceiver.ACTION_GUARDIAN_REVIVE,
        )
        val root = resolveProjectRoot()
        val manifest = File(root, "app/src/main/AndroidManifest.xml").readText(Charsets.UTF_8)
        assertTrue(manifest.contains("android.intent.action.USER_UNLOCKED"))
        assertTrue(manifest.contains("android.intent.action.QUICKBOOT_POWERON"))
        assertTrue(manifest.contains("io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_GUARDIAN_REVIVE"))

        val guardianSrc = File(
            root,
            "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/service/AnchorGuardianService.kt",
        ).readText(Charsets.UTF_8)
        assertTrue(guardianSrc.contains("override fun onTaskRemoved"))
        assertTrue(guardianSrc.contains("registerDefaultNetworkCallback"))
        assertTrue(guardianSrc.contains("TailscaleBridgeClient.wakeSseAndSync"))
    }

    @Test
    fun shieldUiExposesBatteryAutostartExactAlarmAndActionRouting() {
        val root = resolveProjectRoot()
        val js = File(root, "app/src/main/assets/cockpit/app.js").readText(Charsets.UTF_8)
        assertTrue(js.contains("双端稳固与自启动护盾"))
        assertTrue(js.contains("requestBatteryOptimizationWhitelist"))
        assertTrue(js.contains("openOemAutostartSettings"))
        assertTrue(js.contains("openExactAlarmSettings"))
        assertTrue(js.contains("case \"requestBatteryOptimizationWhitelist\":"))
        assertTrue(js.contains("case \"openOemAutostartSettings\":"))
        assertTrue(js.contains("case \"openExactAlarmSettings\":"))
    }
}
