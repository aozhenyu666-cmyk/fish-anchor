package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiTriggerContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiTriggerPacketEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiTriggerScenario
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V220BrainOsTriggerClosedLoopAndCameraFixTest {

    private fun resolveProjectRoot(): File {
        val candidates = listOf(File("."), File(".."))
        return candidates.firstOrNull { File(it, "app/src/main/assets/cockpit/app.js").isFile }
            ?: error("Could not locate project root from ${File(".").absolutePath}")
    }

    @Test
    fun allSixBrainOsTriggersInjectPrefixAndToolDirectivesWithinCompactBudget() {
        val ctx = GeminiTriggerContext(
            logicalDay = "2026-12-11",
            phaseLabel = "推进中",
            energyLabel = "常规续航",
            studyMin = 65,
            aiMin = 24,
            liveMin = 18,
            greyMin = 11,
            entMin = 0,
            verifiedSlots = 4,
            targetSlots = 16,
            breakBankMin = 12,
            anchor12 = "资料分析P14前5题",
            openSlicesSummary = "资料分析P14前5题(15m) | 言语成语20题(15m)",
            urgent72hSummary = "省考报名核对(今日)",
            fragmentSummary = "晚饭前复盘增长率公式",
            pcUsageSummary = "正事95m/娱乐0m (antigravity)",
            pcVaultBrief = "[PC Vault回读|待审:2] 资料分析基期",
            challengeCode = "K-9A2B",
            userDraftNote = "完成第1篇前5题，卡在第4题基期差值",
            proofSpec = "清晰草稿纸或题面截图",
        )

        for (sc in GeminiTriggerScenario.values()) {
            val pkt = GeminiTriggerPacketEngine.buildPacket(sc, ctx)
            assertTrue("${sc.name} must start with @BrainOS", pkt.startsWith("@BrainOS "))
            assertTrue("${sc.name} must fit compact <= 900 chars", pkt.length <= 900)
            assertTrue("${sc.name} must include tool directive", pkt.contains("brain_"))
            assertTrue("${sc.name} must carry live telemetry", pkt.contains("专注65m"))
        }

        val verifyPkt = GeminiTriggerPacketEngine.buildPacket(GeminiTriggerScenario.REMOTE_VERIFY_PHOTO, ctx)
        assertTrue(verifyPkt.contains("brain_verdict_and_pass"))
        assertTrue(verifyPkt.contains("[YUMAO_PASS|CODE=K-9A2B"))
    }

    @Test
    fun tailscaleProtocolParsesRemoteVerdictAcksAndForceTakeover() {
        val raw = """
            {
              "ok": true,
              "message": "同步完成",
              "pending_pushes": [],
              "quiz_items": [],
              "verdict_acks": [
                {
                  "passed": true,
                  "reason": "草稿纸步骤完整",
                  "awardVerifySlot": true,
                  "bonusBankMin": 4,
                  "nextAnchor12": "言语成语20题"
                }
              ],
              "force_takeover": {
                "reason": "空转超时，立即回桌做题",
                "anchor12": "言语成语20题"
              }
            }
        """.trimIndent()
        val parsed = TailscaleBridgeProtocol.parseInboundSyncResponse(raw, 1_800_000_000_000L)
        assertEquals(1, parsed.verdictAcks.size)
        val ack = parsed.verdictAcks.first()
        assertTrue(ack.passed)
        assertTrue(ack.awardVerifySlot)
        assertEquals(4, ack.bonusBankMin)
        assertEquals("言语成语20题", ack.nextAnchor12)
        assertNotNull(parsed.forceTakeover)
        assertEquals("空转超时，立即回桌做题", parsed.forceTakeover?.reason)
        assertEquals("言语成语20题", parsed.forceTakeover?.anchor12)
    }

    @Test
    fun protectedPolicyAndVerifierCameraCaptureHardenBlackScreen() {
        val visionPkgs = listOf(
            "com.vivo.ai.vision",
            "com.vivo.vision",
            "com.iqoo.camera",
            "com.vivo.camera.watermark",
        )
        for (pkg in visionPkgs) {
            assertTrue(
                "$pkg must never be frozen or blocked",
                ProtectedAppPolicy.isConstitutionalProtected(pkg, "io.github.ccch1mneyyy.dsh_app.fish.anchor"),
            )
        }

        val root = resolveProjectRoot()
        val verifierSrc = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/ui/VerificationSubmitActivity.kt").readText()
        assertTrue(verifierSrc.contains("ClipData.newRawUri"))
        assertTrue(verifierSrc.contains("WindowOverlayGuard.dismissCapsule()"))
        assertTrue(verifierSrc.contains("hw.cameraBusy"))
        assertTrue(verifierSrc.contains("@BrainOS 拍图远程审"))

        val sseSrc = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/service/TailscaleBridgeClient.kt").readText()
        assertTrue(sseSrc.contains("vault_updated"))
        assertTrue(sseSrc.contains("gemini_mcp_remote_verify"))
        assertTrue(sseSrc.contains("gemini_mcp_force_takeover"))
    }

    @Test
    fun minimalHomeRetainedWithBrainOsTriggerModal4GroupStorageDrawerAndZeroCdn() {
        val root = resolveProjectRoot()
        val appJs = File(root, "app/src/main/assets/cockpit/app.js").readText()
        assertTrue(appJs.contains("openBrainOsTriggersSheet"))
        assertTrue(appJs.contains("fireBrainOsTrigger"))
        assertTrue(appJs.contains("1. @BrainOS 6 大超级触发器"))
        assertTrue(appJs.contains("2. 长期规划、积木与快速开机总闸"))
        assertTrue(appJs.contains("3. 四大部门、Obsidian 与历史账"))
        assertTrue(appJs.contains("4. DeepSeek 引擎、实景演练与防线自检"))
        assertFalse("V22 fluid label should not contain old squeezing prefix", appJs.contains("文本额 "))

        for (rel in listOf("cockpit/index.html", "sanctuary/index.html", "aicoach/index.html", "quizstudio/index.html")) {
            val txt = File(root, "app/src/main/assets/$rel").readText()
            assertFalse("$rel must stay offline without http://", txt.contains("http://"))
            assertFalse("$rel must stay offline without https://", txt.contains("https://"))
        }
    }
}
