package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TieredVerificationEngine
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V26130DesignSystemAndWiringAuditTest {
    private fun appDir(): File =
        listOf(File("app"), File(".")).first { File(it, "src/main/AndroidManifest.xml").exists() }

    @Test
    fun `all 8 webview html pages link companion_ds offline with zero finance copy`() {
        val assets = File(appDir(), "src/main/assets")
        val pages = listOf(
            "cockpit/index.html",
            "sanctuary/index.html",
            "planninghub/index.html",
            "aicoach/index.html",
            "morningritual/index.html",
            "thinkingflow/index.html",
            "quizstudio/index.html",
            "planbuilder/index.html",
        )
        val forbidden = listOf("记一笔支出", "记一笔收入", "账户之间转账", "周期账单", "净资产", "欠款")
        for (rel in pages) {
            val f = File(assets, rel)
            val txt = f.readText(Charsets.UTF_8)
            assertTrue("$rel must link porcelain_tokens.css", txt.contains("../shared/porcelain_tokens.css"))
            assertTrue("$rel must link companion_ds.css", txt.contains("../shared/companion_ds.css"))
            assertTrue("$rel must load companion_ds.js", txt.contains("../shared/companion_ds.js"))
            assertFalse("$rel must stay 100% offline", txt.contains("http://") || txt.contains("https://"))
            for (bad in forbidden) {
                assertFalse("$rel must not contain finance copy: $bad", txt.contains(bad))
            }
        }
        val dsCss = File(assets, "shared/companion_ds.css").readText(Charsets.UTF_8)
        assertTrue(dsCss.contains("#F5F6F8"))
        assertTrue(dsCss.contains("#2563EB"))
        assertTrue(dsCss.contains("#commandOrbBtn"))
        assertTrue(dsCss.contains("prefers-reduced-motion: reduce"))
        val dsCssNoSvgNs = dsCss.replace("http://www.w3.org/2000/svg", "")
        assertFalse(dsCssNoSvgNs.contains("http://") || dsCssNoSvgNs.contains("https://"))
    }

    @Test
    fun `zero fake bridge calls across cockpit and all 7 webview subpages`() {
        val main = appDir()
        val assets = File(main, "src/main/assets")
        val uiDir = File(main, "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/ui")
        val pairs = listOf(
            "cockpit/cungen_shell.js" to "MainActivity.kt",
            "aicoach/aicoach.js" to "ApiCoachActivity.kt",
            "morningritual/morningritual.js" to "MorningRitualActivity.kt",
            "planbuilder/planbuilder.js" to "PlanBuilderActivity.kt",
            "planninghub/planninghub.js" to "PlanningIntelHubActivity.kt",
            "quizstudio/quizstudio.js" to "QuizStudioActivity.kt",
            "sanctuary/sanctuary.js" to "FocusSanctuaryActivity.kt",
            "thinkingflow/flow.js" to "ThinkingGraphActivity.kt",
        )
        val ignored = setOf(
            "addEventListener", "setAttribute", "forEach", "map", "filter", "push", "slice", "join", "trim", "replace", "toString", "hasOwnProperty",
        )
        val ifaceRe = Regex("""@JavascriptInterface\s+fun\s+(\w+)""")
        val callRe = Regex("""(?:bridge\(\)|b\(\)|br\(\)|native\(\)|api\(\)|\bb)\s*\.\s*(\w+)\s*\(""")
        val callNativeRe = Regex("""callNative\(\s*["'](\w+)["']""")

        for ((jsRel, ktName) in pairs) {
            val jsTxt = File(assets, jsRel).readText(Charsets.UTF_8)
            val ktTxt = File(uiDir, ktName).readText(Charsets.UTF_8)
            val ifaceSet = ifaceRe.findAll(ktTxt).map { it.groupValues[1] }.toSet()
            val called = (callRe.findAll(jsTxt).map { it.groupValues[1] } + callNativeRe.findAll(jsTxt).map { it.groupValues[1] })
                .filterNot { it in ignored }
                .toSet()
            val missing = called.filterNot { it in ifaceSet }
            assertTrue("$jsRel calls missing @JavascriptInterface methods in $ktName: $missing", missing.isEmpty())
        }

        // Explicitly confirm legacy broken aliases are gone
        val shellJs = File(assets, "cockpit/cungen_shell.js").readText(Charsets.UTF_8)
        assertFalse(shellJs.contains("openSanctuary()"))
        assertFalse(shellJs.contains("launchSanctuary()"))
        assertFalse(shellJs.contains("window.openBrainOsTriggersSheet"))
        assertTrue(shellJs.contains("openSanctuaryNow"))
        assertTrue(shellJs.contains("launchGeminiLiveCoachV2613"))
        assertTrue(shellJs.contains("openPlanningHubV2613"))
        assertTrue(shellJs.contains("openVerificationV2613"))
        assertTrue(shellJs.contains("fireBrainOsTrigger"))
    }

    @Test
    fun `sanctuary polish and thinking gym step wording fixes hold`() {
        val main = appDir()
        val sanHtml = File(main, "src/main/assets/sanctuary/index.html").readText(Charsets.UTF_8)
        assertTrue(sanHtml.contains("sanDrillMetaBtn"))
        assertTrue(sanHtml.contains("sanMetaPopover"))
        assertTrue(sanHtml.contains("cds-glass-circle"))
        assertFalse(sanHtml.contains("▶"))

        val gymKt = File(main, "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/core/ThinkingGymEngine.kt").readText(Charsets.UTF_8)
        assertTrue(gymKt.contains("第 2 拍反推还差 1 句具体变化"))
        assertFalse(gymKt.contains("过于敷衍"))
        assertFalse(gymKt.contains("第 3 步变更要素推演"))
    }

    @Test
    fun `tiered verification gives gentle template on first reject and unlocks fallback on second`() {
        val r1 = TieredVerificationEngine.evaluateRejection(1, "再看看", "过于敷衍")
        assertFalse(r1.fallbackUnlocked)
        assertFalse(r1.gentleMessage.contains("过于敷衍"))
        assertTrue(r1.copyableTemplate.isNotBlank())

        val r2 = TieredVerificationEngine.evaluateRejection(2, "再看看", "")
        assertTrue(r2.fallbackUnlocked)
        assertTrue(r2.fallbackChecklist.size == 3)
        assertFalse(TieredVerificationEngine.canPassViaTieredFallback(false, 3, true))
        assertFalse(TieredVerificationEngine.canPassViaTieredFallback(true, 1, true))
        assertFalse(TieredVerificationEngine.canPassViaTieredFallback(true, 2, false))
        assertTrue(TieredVerificationEngine.canPassViaTieredFallback(true, 2, true))
    }
}
