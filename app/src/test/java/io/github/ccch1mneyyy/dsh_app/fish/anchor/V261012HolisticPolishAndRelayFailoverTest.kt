package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AutoProvisionEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StructuredDebateJudgeEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V261012HolisticPolishAndRelayFailoverTest {

    private fun resolveAppDir(): File {
        val candidates = listOf(File("app"), File("."))
        return candidates.firstOrNull { File(it, "src/main/AndroidManifest.xml").isFile }
            ?: error("Could not locate app module dir from ${File(".").absolutePath}")
    }

    @Test
    fun pcRelayUrlRewritingSwitchesHostsAndNeverAltersExternalApiUrls() {
        assertTrue(AutoProvisionEngine.isPcRelayAiUrl("https://laptop-hanac4q6.tailc51dda.ts.net/api/ai"))
        assertTrue(AutoProvisionEngine.isPcRelayAiUrl("http://192.168.1.5:8765/api/ai"))
        assertFalse(AutoProvisionEngine.isPcRelayAiUrl("https://api.deepseek.com/v1"))
        assertFalse(AutoProvisionEngine.isPcRelayAiUrl("https://api.openai.com/v1"))

        val lanActiveCfg = TailscaleBridgeConfig(host = "192.168.1.127", obsidianBridgePort = 8765, authToken = "tok")
        assertEquals(
            "http://192.168.1.127:8765/api/ai",
            AutoProvisionEngine.rewritePcRelayAiUrl("https://laptop-hanac4q6.tailc51dda.ts.net/api/ai", lanActiveCfg),
        )

        val funnelActiveCfg = TailscaleBridgeConfig(host = "laptop-hanac4q6.tailc51dda.ts.net", obsidianBridgePort = 443, authToken = "tok")
        assertEquals(
            "https://laptop-hanac4q6.tailc51dda.ts.net/api/ai",
            AutoProvisionEngine.rewritePcRelayAiUrl("http://192.168.1.5:8765/api/ai", funnelActiveCfg),
        )

        // Direct 3rd-party API URLs must remain untouched
        assertEquals(
            "https://api.deepseek.com/v1",
            AutoProvisionEngine.rewritePcRelayAiUrl("https://api.deepseek.com/v1", lanActiveCfg),
        )
    }

    @Test
    fun quickDiagnosticChipsMatchCausalAndFactRejectionReasons() {
        val causalChips = StructuredDebateJudgeEngine.quickDiagnosticChipsForAntiFluff("缺少因果逻辑连接词", isScheduleCard = true)
        assertTrue(causalChips.any { it.contains("因为") || it.contains("如果") })

        val factChips = StructuredDebateJudgeEngine.quickDiagnosticChipsForAntiFluff("拦截空话口号：请写具体页码数字", isScheduleCard = false)
        assertTrue(factChips.any { it.contains("10页") || it.contains("2个") || it.contains("3道") })
    }

    @Test
    fun scoutingSatelliteFailoverSseAndPolishedCopyContractsVerified() {
        val appDir = resolveAppDir()

        val sanctuaryKt = File(appDir, "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/ui/FocusSanctuaryActivity.kt").readText(Charsets.UTF_8)
        assertTrue(sanctuaryKt.contains("fun openScoutingPulseSheet()"))

        val sanctuaryJs = File(appDir, "src/main/assets/sanctuary/sanctuary.js").readText(Charsets.UTF_8)
        assertTrue(sanctuaryJs.contains("openScoutingPulseSheet"))
        assertTrue(sanctuaryJs.contains("orbRadialHint"))
        assertFalse("Broken scouting_pulse_pass card dispatch must be replaced", sanctuaryJs.contains("scouting_pulse_pass"))

        val cockpitJs = File(appDir, "src/main/assets/cockpit/app.js").readText(Charsets.UTF_8)
        assertTrue(cockpitJs.contains("radialSuppressNextClick"))
        assertTrue(cockpitJs.contains("1. @BrainOS 6 大超级触发器"))

        val popupKt = File(appDir, "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/ui/ProactivePopupActivity.kt").readText(Charsets.UTF_8)
        assertFalse(popupKt.contains("写不出来？"))
        assertTrue(popupKt.contains("卡壳了？切 Gemini 语音理清"))

        val bridgeKt = File(appDir, "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/service/TailscaleBridgeClient.kt").readText(Charsets.UTF_8)
        assertTrue(bridgeKt.contains("rewritePcRelayAiUrl"))
        assertTrue(bridgeKt.contains("ensureSseStreamRunning(app)"))

        val apiAgentKt = File(appDir, "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/service/YumaoApiAgent.kt").readText(Charsets.UTF_8)
        assertTrue(apiAgentKt.contains("resolveFailoverRelayUrl"))
        assertTrue(apiAgentKt.contains("quickDiagnosticChipsForAntiFluff"))

        val gradleSrc = File(appDir, "build.gradle.kts").readText(Charsets.UTF_8)
        assertTrue(gradleSrc.contains("\"26.10.9-fish-anchor\""))
    }
}
