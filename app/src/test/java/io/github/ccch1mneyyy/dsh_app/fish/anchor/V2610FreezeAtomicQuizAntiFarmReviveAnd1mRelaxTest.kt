package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V2610FreezeAtomicQuizAntiFarmReviveAnd1mRelaxTest {

    private fun resolveAppDir(): File {
        val candidates = listOf(File("app"), File("."))
        return candidates.first { File(it, "src/main/assets").isDirectory }
    }

    @Test
    fun offlineQuizBankExpandedOver500UniqueValidQuestions() {
        val appDir = resolveAppDir()
        val jsonText = File(appDir, "src/main/assets/quiz/offline_bank_v26.json").readText(Charsets.UTF_8)
        val parsed = AnchorJson.parse(jsonText) as? Map<*, *>
        assertNotNull(parsed)
        @Suppress("UNCHECKED_CAST")
        val questions = parsed?.get("questions") as? List<Map<String, Any?>> ?: emptyList()
        assertTrue("Expected >= 500 questions, got ${questions.size}", questions.size >= 500)

        val ids = HashSet<String>()
        val stems = HashSet<String>()
        questions.forEach { q ->
            val id = q["id"]?.toString().orEmpty().trim()
            val stem = q["stem"]?.toString().orEmpty().trim()
            val ans = q["answer"]?.toString().orEmpty().trim()
            val opts = (q["options"] as? List<*>) ?: emptyList<Any?>()
            assertTrue("Missing id", id.isNotEmpty())
            assertTrue("Duplicate id: $id", ids.add(id))
            assertTrue("Missing stem in $id", stem.isNotEmpty())
            assertTrue("Duplicate stem in $id", stems.add(stem))
            assertEquals("Expected 4 options in $id", 4, opts.size)
            assertTrue("Invalid answer $ans in $id", ans in setOf("A", "B", "C", "D"))
        }
    }

    @Test
    fun persistentProactiveModeHasNoDailyCapWhileRespectingRestWindows() {
        val now = 3_000_000_000L
        val highCountInput = GovernorInput(
            priority = DispatchPriority.P3_AMBIENT_NUDGE,
            sourceTag = "proactive_push_deck",
            nowWallMs = now,
            lastAnyProactiveWallMs = now - 20 * 60_000L,
            proactiveCountToday = 120,
            dailyCap = GlobalDispatchGovernorEngine.PERSISTENT_DAILY_CAP,
            minGapMinutes = GlobalDispatchGovernorEngine.PERSISTENT_MIN_GAP_MIN,
            unansweredPopupStreak = 9,
            persistentActiveMode = true,
        )
        val res = GlobalDispatchGovernorEngine.evaluate(highCountInput)
        assertTrue("Persistent active mode must allow even at proactiveCountToday=120", res.allowed)

        val breakPass = GlobalDispatchGovernorEngine.evaluate(highCountInput.copy(breakPassActive = true))
        assertFalse("1m break pass must stay silent", breakPass.allowed)
        assertEquals("break_pass", breakPass.reasonCode)

        val night = GlobalDispatchGovernorEngine.evaluate(highCountInput.copy(curfewStage = NightCurfewStage.NIGHT_HARD_CURFEW))
        assertFalse("Night curfew must stay silent", night.allowed)
        assertEquals("night_curfew", night.reasonCode)
    }

    @Test
    fun atomicUnfreezeQuizAntiFarmServiceRevivalAnd1mRelaxContractsHold() {
        val appDir = resolveAppDir()
        val pkgDir = File(appDir, "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor")

        val freezeSrc = File(pkgDir, "service/EntertainmentFreezeController.kt").readText()
        assertTrue(freezeSrc.contains("fun isPackageSystemSuspended("))
        assertTrue(freezeSrc.contains("rollbackUnfreezeDeclaration"))

        val overlaySrc = File(pkgDir, "overlay/WindowOverlayGuard.kt").readText()
        val bankIdx = overlaySrc.indexOf("存款放风")
        assertTrue(bankIdx > 0)
        val bankSlice = overlaySrc.substring(bankIdx - 80, bankIdx + 550)
        assertTrue(bankSlice.contains("if (ok)"))
        assertTrue(overlaySrc.contains("val grantMin = 1"))
        assertFalse(overlaySrc.contains("外出30m"))

        val dbSrc = File(pkgDir, "data/YumaoDb.kt").readText()
        assertTrue(dbSrc.contains("wrong_count = 0, last_seen_at = ?"))
        assertTrue(dbSrc.contains("24L * 3600_000L"))
        assertTrue(dbSrc.contains("ensureV2610BankExpandedIfNeeded") || dbSrc.contains("v2610Synced"))
        assertFalse(dbSrc.contains("SUM(attempts)"))

        val reviverFile = File(pkgDir, "service/ServiceRevivalCoordinator.kt")
        assertTrue("ServiceRevivalCoordinator must exist", reviverFile.exists())
        val reviverSrc = reviverFile.readText()
        assertTrue(reviverSrc.contains("fun reviveAllBackgroundMonitors("))

        listOf(
            "ui/FocusSanctuaryActivity.kt",
            "ui/QuizGateActivity.kt",
            "ui/VerificationSubmitActivity.kt",
            "ui/ApiCoachActivity.kt",
            "ui/PlanBuilderActivity.kt",
            "ui/LiveEnforcerGateActivity.kt",
        ).forEach { rel ->
            val txt = File(pkgDir, rel).readText()
            assertTrue("$rel must revive background monitors in onResume", txt.contains("ServiceRevivalCoordinator.reviveAllBackgroundMonitors"))
        }

        val sanSrc = File(pkgDir, "ui/FocusSanctuaryActivity.kt").readText()
        assertTrue(sanSrc.contains("now + 1 * 60_000L"))
        assertTrue(sanSrc.contains("setSanctuaryTrialPausedForMinutes(this@FocusSanctuaryActivity, 1, now)"))
        assertTrue(sanSrc.contains("setL0RecoveryUntilWallMs(app, now + 60_000L)"))
        assertTrue(sanSrc.contains("armTextBriefGraceWindow(app, 60)"))

        val sanHtml = File(appDir, "src/main/assets/sanctuary/index.html").readText()
        assertTrue(sanHtml.contains("应急 1 分钟放松"))
        assertTrue(sanHtml.contains("onReviveBackgroundMonitorsNow"))
    }
}
