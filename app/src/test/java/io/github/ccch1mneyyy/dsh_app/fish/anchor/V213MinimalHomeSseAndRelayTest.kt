package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryWheelContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryWheelEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V213MinimalHomeSseAndRelayTest {

    private fun resolveProjectRoot(): File {
        val candidates = listOf(File("."), File(".."))
        return candidates.firstOrNull { File(it, "app/src/main/assets/cockpit/app.js").isFile }
            ?: error("Could not locate project root from ${File(".").absolutePath}")
    }

    @Test
    fun tailscaleProtocolBuildsSseStreamUrlAndParsesVaultBrief() {
        val funnelCfg = TailscaleBridgeConfig(
            host = "laptop-hanac4q6.tailc51dda.ts.net",
            obsidianBridgePort = 443,
            authToken = "tok_demo_123456",
        )
        assertEquals(
            "https://laptop-hanac4q6.tailc51dda.ts.net/api/stream",
            TailscaleBridgeProtocol.obsidianStreamUrl(funnelCfg),
        )

        val lanCfg = TailscaleBridgeConfig(
            host = "100.77.226.124",
            obsidianBridgePort = 8765,
            authToken = "tok_demo_123456",
        )
        assertEquals(
            "http://100.77.226.124:8765/api/stream",
            TailscaleBridgeProtocol.obsidianStreamUrl(lanCfg),
        )

        val syncJson = """
            {
              "ok": true,
              "message": "已同步",
              "pending_pushes": [],
              "quiz_items": [],
              "deeptutor_online": true,
              "vault_brief": {
                "brief_line": "[PC Vault回读|待审:2|战役:省考攻坚] 最新焦距: 资料分析P14前5题"
              }
            }
        """.trimIndent()
        val parsed = TailscaleBridgeProtocol.parseInboundSyncResponse(syncJson, 1_800_000_000_000L)
        assertTrue(parsed.deepTutorOnline)
        assertTrue(parsed.vaultBriefLine.contains("PC Vault回读"))
        assertTrue(parsed.vaultBriefLine.contains("资料分析P14前5题"))
    }

    @Test
    fun minimalHomeDefaultsTrueWhilePreservingSanctuaryRandomLowFreqSurfacing() {
        val root = resolveProjectRoot()
        val prefsKt = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/data/YumaoPrefs.kt").readText()
        assertTrue(
            "simpleFlowModeEnabled should default to true in V21.3",
            prefsKt.contains("prefs(context).getBoolean(\"v21_simple_flow_mode\", true)"),
        )

        val cockpitJs = File(root, "app/src/main/assets/cockpit/app.js").readText()
        assertTrue(cockpitJs.contains("时之轮 · 主动防遗忘"))
        assertTrue(cockpitJs.contains("openAiCoachStudio"))
        assertTrue(
            "callNative must forward multi-arg pairing calls up to arguments[4]",
            cockpitJs.contains("arguments[4]") && cockpitJs.contains("openPcBridgeModal"),
        )

        // Verify Sanctuary keeps low-frequency modules alive as random spotlight candidates
        val cards = SanctuaryWheelEngine.buildCandidateCards(
            SanctuaryWheelContext(
                focusAnchor12 = "资料分析P14",
                activeTrackTitle = "省考75+",
                currentSliceTitle = "P14前5题",
                liveConnected = false,
                escalationStage = 0,
                todayCompletedSlices = 2,
                dailyTargetSlots = 16,
                breakBankMin = 5,
                openFragmentCount = 2,
                quizQuestionTitle = "基期计算公式",
                quizChoices = listOf("A/B", "B/A"),
                quizCorrectIndex = 0,
                quizExplain = "基础",
                recentCardCodes = emptyList(),
                seed = 123L,
                openSliceCount = 2,
                urgentRealTaskCount = 1,
                urgentRealTaskTitle = "周四报名",
            ),
        )
        val kinds = cards.map { it.kind }.toSet()
        assertTrue(kinds.contains(SanctuaryCardKind.ONE_THOUGHT_HARVEST))
        assertTrue(kinds.contains(SanctuaryCardKind.LEGO_QUEUE_EDIT))
        assertTrue(kinds.contains(SanctuaryCardKind.HORIZON_EDIT))
        assertTrue(kinds.contains(SanctuaryCardKind.FOUR_BUCKET_RESULT))
        assertTrue(kinds.contains(SanctuaryCardKind.DAY_JOURNAL_RESULT))
        assertTrue(kinds.contains(SanctuaryCardKind.ONE_QUIZ_SPARK))
    }

    @Test
    fun aiStudioRenamedCleanlyWithAgent2ApiPresetMistakeActionAndZeroCdn() {
        val root = resolveProjectRoot()
        val aiHtml = File(root, "app/src/main/assets/aicoach/index.html").readText()
        assertFalse("AI studio title should no longer confuse user as external RikkaHub app", aiHtml.contains("<title>语锚 RikkaHub"))
        assertTrue(aiHtml.contains("语锚 AI 参谋工作室"))

        val aiJs = File(root, "app/src/main/assets/aicoach/aicoach.js").readText()
        assertTrue(aiJs.contains("applyPcAgent2ApiRelayNow"))
        assertTrue(aiJs.contains("msgToMistake"))
        assertFalse(aiJs.contains("RikkaHub"))

        for (rel in listOf("cockpit/index.html", "sanctuary/index.html", "aicoach/index.html", "quizstudio/index.html")) {
            val txt = File(root, "app/src/main/assets/$rel").readText()
            assertFalse("$rel must stay offline without http://", txt.contains("http://"))
            assertFalse("$rel must stay offline without https://", txt.contains("https://"))
        }
    }
}
