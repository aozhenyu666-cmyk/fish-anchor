package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V267CodeAndUiCraftTest {

    private fun resolveAppDir(): File {
        val candidates = listOf(File("app"), File("."))
        return candidates.first { File(it, "src/main/assets").isDirectory }
    }

    @Test
    fun unifiedBridgeUrlBuildersHandleTsNetPort443LanAndEmpty() {
        assertEquals("", TailscaleBridgeProtocol.bridgeBaseUrl(TailscaleBridgeConfig(host = "")))

        val tsCfg = TailscaleBridgeConfig(host = "https://laptop-hanac4q6.tailc51dda.ts.net/", obsidianBridgePort = 8765)
        assertEquals("https://laptop-hanac4q6.tailc51dda.ts.net", TailscaleBridgeProtocol.bridgeBaseUrl(tsCfg))
        assertEquals("https://laptop-hanac4q6.tailc51dda.ts.net/api/ai", TailscaleBridgeProtocol.aiRelayBaseUrl(tsCfg))
        assertEquals(
            "https://laptop-hanac4q6.tailc51dda.ts.net/api/thinking/graph-next",
            TailscaleBridgeProtocol.bridgeEndpointUrl(tsCfg, "/api/thinking/graph-next"),
        )

        val lanCfg = TailscaleBridgeConfig(host = "100.64.1.9", obsidianBridgePort = 8765)
        assertEquals("http://100.64.1.9:8765", TailscaleBridgeProtocol.bridgeBaseUrl(lanCfg))
        assertEquals("http://100.64.1.9:8765/api/ai", TailscaleBridgeProtocol.aiRelayBaseUrl(lanCfg))

        val port443Cfg = TailscaleBridgeConfig(host = "100.64.1.9", obsidianBridgePort = 443)
        assertEquals("https://100.64.1.9", TailscaleBridgeProtocol.bridgeBaseUrl(port443Cfg))
    }

    @Test
    fun warmLinenCssTokensAndAccessibilityArePresentAcrossAllSurfaces() {
        val assets = File(resolveAppDir(), "src/main/assets")

        val cockpitCss = File(assets, "cockpit/styles.css").readText()
        assertTrue(cockpitCss.contains("--cobalt: #254EDB;"))
        assertTrue(cockpitCss.contains("prefers-reduced-motion: reduce"))
        assertTrue(cockpitCss.contains("safe-area-inset-bottom"))
        assertFalse("Dead .deck-pager CSS should be removed", cockpitCss.contains(".deck-pager"))

        val flowCss = File(assets, "thinkingflow/flow.css").readText()
        assertTrue(flowCss.contains("prefers-reduced-motion: reduce"))
        assertTrue(flowCss.contains("min-height: 44px"))

        val coachCss = File(assets, "aicoach/aicoach.css").readText()
        assertTrue(coachCss.contains("prefers-reduced-motion: reduce"))
        assertFalse("Cold #131824 should be unified to Warm Linen --ink", coachCss.contains("#131824"))

        val quizHtml = File(assets, "quizstudio/index.html").readText()
        assertFalse("Cold #EEF1F6 should be replaced with Warm Linen", quizHtml.contains("#EEF1F6"))
        assertFalse(quizHtml.contains("#E4E9F2"))
    }

    @Test
    fun noColdGrayWebViewFlashInUiActivities() {
        val uiDir = File(resolveAppDir(), "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/ui")
        listOf("ApiCoachActivity.kt", "QuizStudioActivity.kt", "LiveEnforcerGateActivity.kt").forEach { name ->
            val txt = File(uiDir, name).readText()
            assertFalse("$name still has cold #EEF1F6 background", txt.contains("#EEF1F6"))
        }
    }
}
