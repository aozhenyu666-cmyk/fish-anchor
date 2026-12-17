package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AntiBypassCheckInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AntiBypassHealthEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AntiBypassSeverity
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MorningMetacognitionEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MorningRitualConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MorningRitualSubmission
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewStage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.A11ySelfHealer
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RefreezeAlarmReceiver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Calendar

class V26107SleepMorningAntiBypassAutostartTest {

    private fun resolveAppDir(): File {
        val candidates = listOf(File("app"), File("."))
        return candidates.firstOrNull { File(it, "src/main/AndroidManifest.xml").isFile }
            ?: error("Could not locate app module dir from ${File(".").absolutePath}")
    }

    @Test
    fun sleepCurfewExemptsFridayAndSaturdayNightsButStrictlyEnforcesSundayThroughThursday() {
        val policy = NightCurfewPolicy() // 22:30 windDown, 23:30 hardLock, 06:30 wake, exemptFriSatNights = true
        assertTrue(policy.exemptFriSatNights)

        // Round-trip encode/decode preserves exemptFriSatNights
        val encodedFalse = NightCurfewPolicy.encode(policy.copy(exemptFriSatNights = false))
        assertFalse(NightCurfewPolicy.decode(encodedFalse).exemptFriSatNights)
        val encodedDefault = NightCurfewPolicy.encode(policy)
        assertTrue(NightCurfewPolicy.decode(encodedDefault).exemptFriSatNights)

        // Sunday..Thursday evenings + overnight mornings are strictly locked
        val enforcedEvenings = listOf(
            Calendar.SUNDAY,
            Calendar.MONDAY,
            Calendar.TUESDAY,
            Calendar.WEDNESDAY,
            Calendar.THURSDAY,
        )
        for (day in enforcedEvenings) {
            assertEquals(NightCurfewStage.EVENING_WIND_DOWN, NightCurfewAndBudgetEngine.resolveStage(22, 35, policy, dayOfWeek = day))
            assertEquals(NightCurfewStage.NIGHT_HARD_CURFEW, NightCurfewAndBudgetEngine.resolveStage(23, 35, policy, dayOfWeek = day))
        }
        // Sunday night -> Monday early morning (01:30) and Thu night -> Fri early morning (01:30) are enforced
        assertEquals(NightCurfewStage.NIGHT_HARD_CURFEW, NightCurfewAndBudgetEngine.resolveStage(1, 30, policy, dayOfWeek = Calendar.MONDAY))
        assertEquals(NightCurfewStage.NIGHT_HARD_CURFEW, NightCurfewAndBudgetEngine.resolveStage(1, 30, policy, dayOfWeek = Calendar.FRIDAY))

        // Friday night (Fri >= 22:30, Sat < 06:30) and Saturday night (Sat >= 22:30, Sun < 06:30) are exempt
        assertEquals(NightCurfewStage.DAYTIME, NightCurfewAndBudgetEngine.resolveStage(22, 40, policy, dayOfWeek = Calendar.FRIDAY))
        assertEquals(NightCurfewStage.DAYTIME, NightCurfewAndBudgetEngine.resolveStage(23, 45, policy, dayOfWeek = Calendar.FRIDAY))
        assertEquals(NightCurfewStage.DAYTIME, NightCurfewAndBudgetEngine.resolveStage(1, 30, policy, dayOfWeek = Calendar.SATURDAY))
        assertEquals(NightCurfewStage.DAYTIME, NightCurfewAndBudgetEngine.resolveStage(22, 40, policy, dayOfWeek = Calendar.SATURDAY))
        assertEquals(NightCurfewStage.DAYTIME, NightCurfewAndBudgetEngine.resolveStage(23, 55, policy, dayOfWeek = Calendar.SATURDAY))
        assertEquals(NightCurfewStage.DAYTIME, NightCurfewAndBudgetEngine.resolveStage(2, 15, policy, dayOfWeek = Calendar.SUNDAY))

        // When exemptFriSatNights = false, Friday night is locked as well
        val strictAllWeek = policy.copy(exemptFriSatNights = false)
        assertEquals(NightCurfewStage.NIGHT_HARD_CURFEW, NightCurfewAndBudgetEngine.resolveStage(23, 45, strictAllWeek, dayOfWeek = Calendar.FRIDAY))
    }

    @Test
    fun morningMetacognitionEvaluatesScheduleAndValidatesHandwritingOrTypedPlans() {
        val cfg = MorningRitualConfig(enabled = true, deadlineMinuteOfDay = 8 * 60 + 30)
        val now = 1_790_000_000_000L

        assertFalse(MorningMetacognitionEngine.evaluateDue(5, 30, doneToday = false, lastPromptWallMs = 0L, nowWallMs = now, config = cfg).dueNow)
        val dueEarly = MorningMetacognitionEngine.evaluateDue(7, 50, doneToday = false, lastPromptWallMs = 0L, nowWallMs = now, config = cfg)
        assertTrue(dueEarly.dueNow)
        assertFalse(dueEarly.overdue)
        assertTrue(dueEarly.shouldPromptNow)

        val dueLate = MorningMetacognitionEngine.evaluateDue(8, 45, doneToday = false, lastPromptWallMs = now - 10 * 60_000L, nowWallMs = now, config = cfg)
        assertTrue(dueLate.dueNow)
        assertTrue(dueLate.overdue)
        assertFalse(dueLate.shouldPromptNow) // within 35m cooldown

        assertFalse(MorningMetacognitionEngine.evaluateDue(8, 10, doneToday = true, lastPromptWallMs = 0L, nowWallMs = now, config = cfg).dueNow)

        // Valid handwriting photo passes and yields Obsidian markdown + Live brief + 5m reward
        val photoPass = MorningMetacognitionEngine.validateSubmission(
            MorningRitualSubmission(
                sleepStatus = "23:30 前睡足",
                clarityScore = 4,
                avoidedTopic = "投递 BOSS 简历",
                trapCode = "gemini_text_drift",
                verifyMode = "handwriting_photo",
                deliverable = "资料分析 P18 做完 5 题",
                first10sAction = "翻开桌上 P18 写第 1 行公式",
                photoQualityPassed = true,
                photoSha256 = "abcdef1234567890",
                photoDuplicate = false,
                breathCompletedSec = 42,
            ),
        )
        assertTrue(photoPass.passed)
        assertEquals(5, photoPass.rewardMin)
        assertTrue(photoPass.obsidianMarkdown.contains("纸笔手写直拍验收"))
        assertTrue(photoPass.obsidianMarkdown.contains("sha256:abcdef123456"))
        assertTrue(photoPass.geminiLiveBrief.contains("资料分析 P18"))

        // Reject duplicate handwriting photo and blurry photo
        val dupReject = MorningMetacognitionEngine.validateSubmission(
            MorningRitualSubmission(
                sleepStatus = "00:00 前睡",
                clarityScore = 3,
                avoidedTopic = "投递简历",
                trapCode = "morning_scroll",
                verifyMode = "handwriting_photo",
                deliverable = "资料分析 P18 做完 5 题",
                first10sAction = "翻开第 1 页",
                photoQualityPassed = true,
                photoSha256 = "abcdef1234567890",
                photoDuplicate = true,
            ),
        )
        assertFalse(dupReject.passed)
        assertTrue(dupReject.reason.contains("重复"))

        // Typed plan rejects vague placeholder and accepts concrete anchor
        val vagueReject = MorningMetacognitionEngine.validateSubmission(
            MorningRitualSubmission(
                sleepStatus = "00:00 前睡",
                clarityScore = 3,
                avoidedTopic = "做题",
                trapCode = "morning_scroll",
                verifyMode = "typed_plan",
                deliverable = "学习",
                first10sAction = "拿起笔开始看书",
            ),
        )
        assertFalse(vagueReject.passed)

        val typedPass = MorningMetacognitionEngine.validateSubmission(
            MorningRitualSubmission(
                sleepStatus = "00:00 前睡",
                clarityScore = 3,
                avoidedTopic = "投递简历",
                trapCode = "morning_scroll",
                verifyMode = "typed_plan",
                deliverable = "修改简历项目 1 并投递 2 个岗位",
                first10sAction = "打开简历第 1 段修改动词",
            ),
        )
        assertTrue(typedPass.passed)
    }

    @Test
    fun antiBypassHealthEngineDetectsMissingShieldsAndRespectsReminderRateLimits() {
        val now = 1_790_000_000_000L
        val allOn = AntiBypassHealthEngine.evaluate(
            AntiBypassCheckInput(
                antiUninstallEnabled = true,
                shizukuFreezeEnabled = true,
                shizukuOnline = true,
                a11yAlive = true,
                sanctuaryOff = false,
                disabledSinceWallMs = 0L,
                lastReminderWallMs = 0L,
                nowWallMs = now,
                curfewStage = NightCurfewStage.DAYTIME,
                activeFocusRunning = false,
                activeBreakRunning = false,
            ),
        )
        assertTrue(allOn.allArmed)
        assertEquals(AntiBypassSeverity.OK, allOn.severity)
        assertFalse(allOn.shouldRemind)

        // Disabled 15m (within 30m grace): shouldRemind = false
        val grace = AntiBypassHealthEngine.evaluate(
            AntiBypassCheckInput(
                antiUninstallEnabled = false,
                shizukuFreezeEnabled = false,
                shizukuOnline = false,
                a11yAlive = true,
                sanctuaryOff = false,
                disabledSinceWallMs = now - 15 * 60_000L,
                lastReminderWallMs = 0L,
                nowWallMs = now,
                curfewStage = NightCurfewStage.DAYTIME,
                activeFocusRunning = false,
                activeBreakRunning = false,
            ),
        )
        assertFalse(grace.allArmed)
        assertEquals(2, grace.missingLabels.size)
        assertFalse(grace.shouldRemind)

        // Disabled 45m -> remind!
        val stale = grace.let {
            AntiBypassHealthEngine.evaluate(
                AntiBypassCheckInput(
                    antiUninstallEnabled = false,
                    shizukuFreezeEnabled = false,
                    shizukuOnline = true,
                    a11yAlive = true,
                    sanctuaryOff = false,
                    disabledSinceWallMs = now - 45 * 60_000L,
                    lastReminderWallMs = 0L,
                    nowWallMs = now,
                    curfewStage = NightCurfewStage.DAYTIME,
                    activeFocusRunning = false,
                    activeBreakRunning = false,
                ),
            )
        }
        assertTrue(stale.shouldRemind)
        assertEquals(AntiBypassSeverity.WARN, stale.severity)

        // Rate-limited within 120m, triggered after 125m, CRITICAL after 240m
        val cooledDownBlocked = AntiBypassHealthEngine.evaluate(
            AntiBypassCheckInput(
                antiUninstallEnabled = false,
                shizukuFreezeEnabled = true,
                shizukuOnline = true,
                a11yAlive = true,
                sanctuaryOff = false,
                disabledSinceWallMs = now - 250 * 60_000L,
                lastReminderWallMs = now - 30 * 60_000L,
                nowWallMs = now,
                curfewStage = NightCurfewStage.DAYTIME,
                activeFocusRunning = false,
                activeBreakRunning = false,
            ),
        )
        assertEquals(AntiBypassSeverity.CRITICAL, cooledDownBlocked.severity)
        assertFalse(cooledDownBlocked.shouldRemind)

        // Suppressed during hard sleep curfew or active focus
        val curfewSuppressed = AntiBypassHealthEngine.evaluate(
            AntiBypassCheckInput(
                antiUninstallEnabled = false,
                shizukuFreezeEnabled = false,
                shizukuOnline = true,
                a11yAlive = true,
                sanctuaryOff = false,
                disabledSinceWallMs = now - 250 * 60_000L,
                lastReminderWallMs = 0L,
                nowWallMs = now,
                curfewStage = NightCurfewStage.NIGHT_HARD_CURFEW,
                activeFocusRunning = false,
                activeBreakRunning = false,
            ),
        )
        assertFalse(curfewSuppressed.shouldRemind)
    }

    @Test
    fun autostartScriptManifestAndSafetyDefaultsContractsHold() {
        val script = A11ySelfHealer.buildPermanentSelfHealGrantScript("io.github.ccch1mneyyy.dsh_app.fish.anchor")
        assertTrue(script.contains("BOOT_COMPLETED"))
        assertTrue(script.contains("AUTO_START"))
        assertEquals(
            "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_MORNING_RITUAL_ALARM",
            RefreezeAlarmReceiver.ACTION_MORNING_RITUAL_ALARM,
        )
        assertEquals(
            "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_DAILY_AUTOSTART_REFRESH",
            RefreezeAlarmReceiver.ACTION_DAILY_AUTOSTART_REFRESH,
        )

        val appDir = resolveAppDir()
        val manifest = File(appDir, "src/main/AndroidManifest.xml").readText(Charsets.UTF_8)
        assertTrue(manifest.contains(".ui.MorningRitualActivity"))
        assertTrue(manifest.contains(RefreezeAlarmReceiver.ACTION_MORNING_RITUAL_ALARM))
        assertTrue(manifest.contains(RefreezeAlarmReceiver.ACTION_DAILY_AUTOSTART_REFRESH))

        val mrHtml = File(appDir, "src/main/assets/morningritual/index.html").readText(Charsets.UTF_8)
        assertFalse(mrHtml.contains("http://") || mrHtml.contains("https://"))

        val prefsSrc = File(appDir, "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/data/YumaoPrefs.kt").readText(Charsets.UTF_8)
        assertTrue(prefsSrc.contains("getBoolean(KEY_ANTI_UNINSTALL_ENABLED, false)"))
        assertTrue(prefsSrc.contains("getBoolean(\"shizuku_freeze_enabled\", false)"))
    }
}
