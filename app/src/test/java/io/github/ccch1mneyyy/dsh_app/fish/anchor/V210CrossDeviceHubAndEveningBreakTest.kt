package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LegoBlockSchedulerEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V210CrossDeviceHubAndEveningBreakTest {

    private fun resolveProjectRoot(): File {
        var cur: File? = File(System.getProperty("user.dir") ?: ".")
        repeat(4) {
            if (cur != null && File(cur, "app/src/main").exists()) return cur
            cur = cur?.parentFile
        }
        return File("D:/code/fish-anchor")
    }

    @Test
    fun tailscaleBridgeProtocol_supportsZeroVpnFunnelHttps_whilePreservingLegacyPorts() {
        val funnelCfg = TailscaleBridgeConfig(
            host = "laptop-hanac4q6.tailc51dda.ts.net",
            deepTutorWebPort = 3782,
            obsidianBridgePort = 443,
            authToken = "tok-xyz",
        )
        assertEquals("https://laptop-hanac4q6.tailc51dda.ts.net/health", TailscaleBridgeProtocol.obsidianHealthUrl(funnelCfg))
        assertEquals("https://laptop-hanac4q6.tailc51dda.ts.net/api/sync", TailscaleBridgeProtocol.obsidianSyncUrl(funnelCfg))
        assertEquals("https://laptop-hanac4q6.tailc51dda.ts.net/dt-web/?token=tok-xyz", TailscaleBridgeProtocol.deepTutorWebUrl(funnelCfg))
        assertEquals("https://laptop-hanac4q6.tailc51dda.ts.net/ui/tok-xyz", TailscaleBridgeProtocol.pcDashboardUrl(funnelCfg))

        val lanCfg = TailscaleBridgeConfig(
            host = "100.77.226.124",
            deepTutorWebPort = 3782,
            obsidianBridgePort = 8765,
        )
        assertEquals("http://100.77.226.124:8765/health", TailscaleBridgeProtocol.obsidianHealthUrl(lanCfg))
        assertEquals("http://100.77.226.124:8765/api/sync", TailscaleBridgeProtocol.obsidianSyncUrl(lanCfg))
        assertEquals("http://100.77.226.124:3782/", TailscaleBridgeProtocol.deepTutorWebUrl(lanCfg))
    }

    @Test
    fun parseInboundSyncResponse_extractsPlanSlicesBreakPassAndDeepTutorStatus() {
        val raw = """
            {
              "ok": true,
              "message": "synced",
              "deeptutor_online": true,
              "pending_pushes": [],
              "quiz_items": [],
              "plan_slices": [
                {"title": "资料分析P14前5题", "durationMin": 15, "replaceToday": true, "focusAnchor12": "P14前5题"}
              ],
              "break_pass": {
                "appQuery": "ALL_EVENING",
                "minutes": 45,
                "reason": "Gemini 对账批准 · 晚间整块无罪放风窗"
              },
              "pc_activity": {
                "dayKey": "2026-12-10",
                "workMinutes": 42.5,
                "entertainmentMinutes": 3.0,
                "dualMinutes": 5.0,
                "afkMinutes": 10.0,
                "activeApp": "obsidian",
                "activeTitle": "00_Index.md",
                "blocksTriggered": 0
              }
            }
        """.trimIndent()
        val res = TailscaleBridgeProtocol.parseInboundSyncResponse(raw, 1_800_000_000_000L)
        assertTrue(res.deepTutorOnline)
        assertEquals(1, res.planSlices.size)
        assertEquals("资料分析P14前5题", res.planSlices.first().title)
        assertTrue(res.planSlices.first().replaceToday)
        assertNotNull(res.breakPass)
        assertEquals("ALL_EVENING", res.breakPass!!.appQuery)
        assertEquals(45, res.breakPass!!.minutes)
        assertNotNull(res.pcActivity)
        assertEquals(42.5, res.pcActivity!!.workMinutes, 0.01)
    }

    @Test
    fun eveningGuiltFreeWindow_enforcesBaselineAndEveningOrSurplusAndSingleClaim() {
        val belowTarget = LegoBlockSchedulerEngine.evaluateEveningGuiltFreeWindow(
            verifiedSlotsToday = 5,
            hourOfDay = 21,
            minuteOfHour = 0,
            targetSlots = 6,
            alreadyClaimedToday = false,
        )
        assertFalse(belowTarget.canClaim)

        val tooEarlyAtBaseline = LegoBlockSchedulerEngine.evaluateEveningGuiltFreeWindow(
            verifiedSlotsToday = 6,
            hourOfDay = 16,
            minuteOfHour = 0,
            targetSlots = 6,
            alreadyClaimedToday = false,
        )
        assertFalse(tooEarlyAtBaseline.canClaim)

        val readyEvening = LegoBlockSchedulerEngine.evaluateEveningGuiltFreeWindow(
            verifiedSlotsToday = 6,
            hourOfDay = 21,
            minuteOfHour = 0,
            targetSlots = 6,
            alreadyClaimedToday = false,
        )
        assertTrue(readyEvening.canClaim)
        assertEquals(45, readyEvening.grantMinutes)

        val surplusEarlyFastTrack = LegoBlockSchedulerEngine.evaluateEveningGuiltFreeWindow(
            verifiedSlotsToday = 8,
            hourOfDay = 15,
            minuteOfHour = 30,
            targetSlots = 6,
            alreadyClaimedToday = false,
        )
        assertTrue(surplusEarlyFastTrack.canClaim)

        val alreadyClaimed = LegoBlockSchedulerEngine.evaluateEveningGuiltFreeWindow(
            verifiedSlotsToday = 8,
            hourOfDay = 21,
            minuteOfHour = 15,
            targetSlots = 6,
            alreadyClaimedToday = true,
        )
        assertFalse(alreadyClaimed.canClaim)
        assertTrue(alreadyClaimed.claimedToday)
    }

    @Test
    fun v210StaticWiringAndOfflineSafety_pass() {
        val root = resolveProjectRoot()
        val guardianKt = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/service/AnchorGuardianService.kt").readText(Charsets.UTF_8)
        assertTrue(guardianKt.contains("lastPcAutoSyncWallMs"))

        val mainKt = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/ui/MainActivity.kt").readText(Charsets.UTF_8)
        assertTrue(mainKt.contains("claimEveningGuiltFreeBreak"))
        assertTrue(mainKt.contains("savePcFunnelQuickConfig"))
        assertTrue(mainKt.contains("syncPcHubNow"))

        val cockpitJs = File(root, "app/src/main/assets/cockpit/app.js").readText(Charsets.UTF_8)
        assertTrue(cockpitJs.contains("openPcBridgeModal"))
        assertTrue(cockpitJs.contains("claimEveningGuiltFreeBreak"))
        assertTrue(cockpitJs.contains("simpleFlowMode"))

        for (rel in listOf(
            "app/src/main/assets/cockpit/index.html",
            "app/src/main/assets/sanctuary/index.html",
            "app/src/main/assets/aicoach/index.html",
        )) {
            val html = File(root, rel).readText(Charsets.UTF_8)
            assertFalse("No external http:// CDN in $rel", html.contains("http://"))
            assertFalse("No external https:// CDN in $rel", html.contains("https://"))
        }
    }
}
