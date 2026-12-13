package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SparringCoachEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.V26OfflineAssetLoader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V268SparringCoachAndImeFixTest {

    private fun resolveAppDir(): File {
        val candidates = listOf(File("app"), File("."))
        return candidates.first { File(it, "src/main/assets").isDirectory }
    }

    @Test
    fun streetSmartPackAndThinkingDrillsMergeIntoAtLeast160Cases() {
        val assets = File(resolveAppDir(), "src/main/assets")
        val streetJson = File(assets, "quiz/street_smart_cases_v268.json").readText()
        val drillsJson = File(assets, "quiz/thinking_drills_v26.json").readText()

        val streetCases = SparringCoachEngine.parseStreetSmartCasesJson(streetJson)
        assertTrue("Expected >= 40 street-smart cases, got ${streetCases.size}", streetCases.size >= 40)

        val expectedDomains = setOf("规则人性局", "职场求职", "消费防坑", "游戏竞技", "人际边界", "生活反直觉")
        assertTrue(streetCases.map { it.domain }.toSet().containsAll(expectedDomains))
        assertEquals(6, streetCases.map { it.moveCode }.distinct().size)

        val drills = V26OfflineAssetLoader.parseThinkingDrillsJson(drillsJson)
        val merged = SparringCoachEngine.buildUnifiedCaseLibrary(streetCases, drills)
        assertTrue("Expected >= 160 unified cases, got ${merged.size}", merged.size >= 160)

        val firstCase = SparringCoachEngine.pickNextCase(merged, domainFilter = "全部", seenIds = emptySet(), seed = 0L)!!
        val hit = SparringCoachEngine.evaluateSparringMatch(firstCase, firstCase.beat1CorrectIndex, firstCase.beat2CorrectIndex)
        assertEquals(2, hit.score)
        assertEquals(24, hit.nextFsrsHours)

        val miss = SparringCoachEngine.evaluateSparringMatch(
            firstCase,
            (firstCase.beat1CorrectIndex + 1) % 3,
            firstCase.beat2CorrectIndex,
        )
        assertEquals(1, miss.score)
        assertEquals(4, miss.nextFsrsHours)
    }

    @Test
    fun doubaoImeCameraAnd2faAuthenticatorsAreConstitutionallyProtected() {
        val essentialPkgs = listOf(
            "com.bytedance.android.doubaoime",
            "com.bytedance.ime",
            "com.larus.ime",
            "com.larus.nova",
            "com.vivo.camera",
            "com.android.camera",
            "com.google.android.apps.authenticator2",
            "com.azure.authenticator",
        )
        essentialPkgs.forEach { pkg ->
            assertTrue(
                "$pkg must be constitutional protected",
                ProtectedAppPolicy.isConstitutionalProtected(pkg),
            )
            assertTrue(
                "$pkg must survive hard curfew",
                NightCurfewAndBudgetEngine.isHardCurfewSurvivalEssential(pkg),
            )
        }
    }

    @Test
    fun thinkingFlowRemovesOnpasteBlockAndRemainsOffline() {
        val assets = File(resolveAppDir(), "src/main/assets")
        val flowJs = File(assets, "thinkingflow/flow.js").readText()
        val flowHtml = File(assets, "thinkingflow/index.html").readText()
        assertFalse("onpaste blocker hurts Doubao IME", flowJs.contains("onpaste"))
        assertFalse(flowHtml.contains("http://"))
        assertFalse(flowHtml.contains("https://"))
    }
}
