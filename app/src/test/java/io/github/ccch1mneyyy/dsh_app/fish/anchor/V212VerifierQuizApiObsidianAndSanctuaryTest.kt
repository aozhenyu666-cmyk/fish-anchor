package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AntiFluffValidator
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ApiProviderPresets
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HardVerificationEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LocalQuizImporter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ObsidianDatabaseSnapshot
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ObsidianVaultDatabaseEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OneBoxVerificationInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.QuizDocumentParserEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryWheelContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryWheelEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V212VerifierQuizApiObsidianAndSanctuaryTest {

    @Test
    fun verifierRejectsAiChatBluffAndPassesConcreteFacts() {
        val now = 1_800_000_000_000L
        val bluff = "任务完成，我已经做好了和 AI 进行交流和倾诉的内容。"
        assertNotNull(AntiFluffValidator.detectVerificationBluff(bluff))

        val resBluff = HardVerificationEngine.validateOneBox(
            OneBoxVerificationInput(
                bodyText = bluff,
                hasScreenshot = false,
                lastVerifyWallMs = now - 10 * 60_000L,
                nowWallMs = now,
            ),
        )
        assertFalse(resBluff.passed)

        val factual = "完成资料分析P14第1-5题，错第3题基期倍数算反，已复核公式"
        assertNull(AntiFluffValidator.detectVerificationBluff(factual))
        val resPass = HardVerificationEngine.validateOneBox(
            OneBoxVerificationInput(
                bodyText = factual,
                hasScreenshot = false,
                lastVerifyWallMs = now - 10 * 60_000L,
                rollSeed = 1,
                nowWallMs = now,
            ),
        )
        assertTrue("Expected factual report to pass, got: ${resPass.reason}", resPass.passed)
    }

    @Test
    fun proxyBaseUrlNormalizesAndParsesMixedModelListsUpTo400() {
        assertEquals(
            "https://proxy.example.com/v1/models",
            ApiProviderPresets.buildModelsEndpoint("https://proxy.example.com"),
        )
        assertEquals(
            "https://proxy.example.com/v1/chat/completions",
            ApiProviderPresets.buildChatCompletionsEndpoint("https://proxy.example.com/"),
        )

        val openaiAndGeminiJson = """
            {
              "data": [
                {"id": "text-embedding-3-small"},
                {"id": "gemini-2.5-flash"},
                {"id": "gpt-4o-mini"},
                {"id": "tts-1"}
              ],
              "models": [
                {"name": "models/gemini-2.5-pro"}
              ]
            }
        """.trimIndent()
        val parsed = ApiProviderPresets.parseModelsListResponse(openaiAndGeminiJson)
        assertTrue(parsed.contains("gemini-2.5-flash"))
        assertTrue(parsed.contains("gemini-2.5-pro"))
        assertTrue(parsed.contains("gpt-4o-mini"))
        // Chat models must sort ahead of embedding/tts utility models
        assertTrue(parsed.indexOf("gemini-2.5-flash") < parsed.indexOf("tts-1"))

        val manyData = (1..430).joinToString(",") { "{\"id\":\"gpt-model-$it\"}" }
        val capped = ApiProviderPresets.parseModelsListResponse("{\"data\":[$manyData]}")
        assertEquals(400, capped.size)
    }

    @Test
    fun quizParserHandlesChineseZeroSpaceNumberingMarkdownAndMistakeNotes() {
        val raw = """
            ### 行测错题速刷
            **第1题** 某省上半年增长率为 **12%**，上年同期基准为 100，现期约多少？（答案：B）
            A、110
            B、112
            C、115
            D、120
            解析：100*(1+12%)=112。

            2、基期比重与现期比重差值若 a>b 则现期比重偏大，[答案]A
            A.正确
            B.错误
        """.trimIndent()

        val outcome = LocalQuizImporter.importQuestions(raw, "行测测试")
        assertEquals(2, outcome.questions.size)
        assertFalse(outcome.questions[0].stem.contains("**"))
        assertEquals("B", outcome.questions[0].answer)
        assertEquals(4, outcome.questions[0].options.size)
        assertEquals("A", outcome.questions[1].answer)
        assertEquals(2, outcome.questions[1].options.size)

        val mistakeParagraphs = """
            ## 错因一：基期倍数多算了1倍
            答案点：问“是几倍”用 A/B，问“多几倍/增长率”用 (A-B)/B，切忌混用。

            ---

            ## 错因二：隔年增长率漏掉乘积项
            答案点：R = r1 + r2 + r1*r2，当两个百分数绝对值都大于 5% 时乘积项不可省略。
        """.trimIndent()
        val fallbackOutcome = QuizDocumentParserEngine.parseRawText(mistakeParagraphs, "错题本")
        assertEquals(2, fallbackOutcome.questions.size)
        assertEquals(2, fallbackOutcome.questions[0].options.size)
        assertTrue(fallbackOutcome.questions[0].analysis.isNotBlank())
    }

    @Test
    fun obsidianDatabaseBuildsFourDepartmentsAndCompactHandoffPrefix() {
        val snap = ObsidianDatabaseSnapshot(
            day = "2026-12-11",
            updatedIso = "2026-12-11T12:30:00+08:00",
            campaignName = "省考+秋招双线",
            parentGoal = "行测75+",
            deadlineDate = "2026-12-20",
            task3dTitle = "资料分析+简历定稿",
            tomorrowFirstStep = "资料P14前5题",
            energyModeLabel = "均衡态",
            weekOneThing = "资料分析提速到25分内",
            focusAnchor12 = "资料分析P14",
            studyMin = 95,
            aiMin = 20,
            greyMin = 10,
            entMin = 0,
            liveMin = 40,
            verifiedSlots = 5,
            targetSlots = 16,
            breakBankMin = 14,
            starSummaries = listOf("省考行测75+ (3/12)"),
            openSlices = listOf("资料分析P14前5题 (15m)"),
            urgentRealTasks = listOf("周四17:00交报名表"),
            fragments = listOf("错题容易把增长量当增长率"),
            recentDecisions = listOf("砍掉无意义刷手机，优先15m最小切片"),
            strategyNotes = listOf("先做5题立即口述复盘"),
            mistakeItems = listOf("资料分析：基期倍数错看成增长倍数"),
            pcSummaryLine = "PC工作 80m",
        )

        val files = ObsidianVaultDatabaseEngine.buildVaultDatabaseFiles(snap)
        val relPaths = files.map { (it.subDirs + it.fileName).joinToString("/") }.toSet()
        assertTrue(relPaths.contains("语锚数据库/汇报/谋划思考.md"))
        assertTrue(relPaths.contains("语锚数据库/汇报/统筹规划.md"))
        assertTrue(relPaths.contains("语锚数据库/汇报/信息收集.md"))
        assertTrue(relPaths.contains("语锚数据库/汇报/行为管理.md"))
        assertTrue(relPaths.contains("语锚数据库/会话交接/最新交接卡.md"))
        assertTrue(relPaths.contains("语锚数据库/错题与题库/错题本汇总.md"))

        val prefix = ObsidianVaultDatabaseEngine.buildCompactGeminiHandoffPrefix(snap)
        assertTrue(prefix.contains("省考+秋招双线"))
        assertTrue(prefix.contains("周四17:00交报名表"))
        assertTrue(prefix.contains("基期倍数"))
    }

    @Test
    fun sanctuaryUserShuffleBreaksPlanCobuildHijack() {
        val baseCtx = SanctuaryWheelContext(
            focusAnchor12 = "资料分析P14",
            activeTrackTitle = "省考行测75+",
            currentSliceTitle = "资料分析前5题",
            liveConnected = true,
            escalationStage = 0,
            todayCompletedSlices = 0,
            dailyTargetSlots = 16,
            breakBankMin = 5,
            openFragmentCount = 1,
            quizQuestionTitle = "隔年增长率公式？",
            quizChoices = listOf("r1+r2+r1*r2", "r1+r2"),
            quizCorrectIndex = 0,
            quizExplain = "需带乘积项",
            recentCardCodes = listOf(SanctuaryCardKind.GEMINI_PLAN_COBUILD.code),
            seed = 20261211L,
            openSliceCount = 0,
            hasPendingHarvestOrCompiled = false,
            userRequestedShuffle = true,
        )
        // Even with 0 open slices, when user explicitly shuffled away from GEMINI_PLAN_COBUILD,
        // the wheel must rotate to a non-recent card instead of trapping in GEMINI_PLAN_COBUILD.
        val picked = SanctuaryWheelEngine.pickNextSpotlightCard(baseCtx)
        assertNotEquals(SanctuaryCardKind.GEMINI_PLAN_COBUILD, picked.kind)
    }

    @Test
    fun allFourOfflineWebviewsHaveZeroCdnUrls() {
        val roots = listOf(
            File("src/main/assets"),
            File("app/src/main/assets"),
        )
        val assetsRoot = roots.firstOrNull { it.isDirectory }
            ?: error("Could not locate assets directory from ${File(".").absolutePath}")

        val pages = listOf(
            File(assetsRoot, "cockpit/index.html"),
            File(assetsRoot, "sanctuary/index.html"),
            File(assetsRoot, "aicoach/index.html"),
            File(assetsRoot, "quizstudio/index.html"),
        )
        for (page in pages) {
            assertTrue("Missing offline HTML asset: ${page.path}", page.isFile)
            val txt = page.readText()
            assertFalse("${page.name} must not contain http://", txt.contains("http://"))
            assertFalse("${page.name} must not contain https://", txt.contains("https://"))
        }
    }
}
