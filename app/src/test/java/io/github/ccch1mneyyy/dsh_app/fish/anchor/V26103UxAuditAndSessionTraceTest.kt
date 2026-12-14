package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SessionTraceEvent
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TelemetryBlackboxEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TelemetryDaySnapshot
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V26103UxAuditAndSessionTraceTest {

    private fun resolveAppDir(): File {
        val direct = File("app")
        return if (direct.isDirectory) direct else File(".")
    }

    @Test
    fun `session trace ring buffer, roundtrip codec, legacy backward compat, and markdown summary work`() {
        val snap = TelemetryDaySnapshot(day = "2026-12-14")
        for (i in 1..10) {
            TelemetryBlackboxEngine.appendSessionTrace(
                snap,
                SessionTraceEvent(
                    ts = "21:00:%02d".format(i),
                    screen = if (i % 2 == 0) "verify" else "plan_builder",
                    action = if (i % 3 == 0) "exit_abandoned" else "enter",
                    detail = "step=$i|note",
                    dwellSec = i * 5,
                ),
                maxKeep = 6,
            )
        }
        assertEquals(6, snap.sessionTrace.size)
        assertEquals("21:00:05", snap.sessionTrace.first().ts)
        assertEquals("21:00:10", snap.sessionTrace.last().ts)
        assertTrue(snap.sessionTrace.last().detail.contains("｜"))

        val encoded = TelemetryBlackboxEngine.encodeSnapshot(snap)
        val decoded = TelemetryBlackboxEngine.decodeSnapshot(encoded, "2026-12-14")
        assertEquals(6, decoded.sessionTrace.size)
        assertEquals(decoded.sessionTrace.last().action, snap.sessionTrace.last().action)

        // Legacy JSON without sessionTrace field still decodes cleanly
        val legacy = TelemetryBlackboxEngine.decodeSnapshot("""{"day":"2026-12-14","counters":{"a":1}}""", "2026-12-14")
        assertTrue(legacy.sessionTrace.isEmpty())
        assertEquals("", TelemetryBlackboxEngine.buildBehaviorTraceMarkdown(legacy))

        val md = TelemetryBlackboxEngine.buildBehaviorTraceMarkdown(decoded, maxLines = 10)
        assertTrue(md.contains("今日细粒度页面与功能轨迹"))
        assertTrue(md.contains("页面停留与退出汇总"))
        assertTrue(md.contains("放弃"))
    }

    @Test
    fun `ux audit fixes and fine-grained screen trace instrumentation hold across sources`() {
        val appDir = resolveAppDir()
        val javaRoot = File(appDir, "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor")

        val sanctuaryKt = File(javaRoot, "ui/FocusSanctuaryActivity.kt").readText()
        val pauseBlock = sanctuaryKt.substringAfter("fun pauseAllGuardFor30m()")
            .substringBefore("fun fireGeminiAudit()")
        assertFalse("pauseAllGuardFor30m must NOT call unfreezeAllForRecovery (wipes 1m alarm)", pauseBlock.contains("unfreezeAllForRecovery"))
        assertTrue(pauseBlock.contains("tempUnfreezeForMinutes(app, 1"))
        assertTrue(sanctuaryKt.contains("armTextBriefGraceWindow(app, 60)"))
        assertTrue(sanctuaryKt.contains("markScreenEnter(this, \"sanctuary\""))

        val planKt = File(javaRoot, "ui/PlanBuilderActivity.kt").readText()
        assertTrue(planKt.contains("armTextBriefGraceWindow(app, 60)"))
        assertFalse(planKt.contains("armTextBriefGraceWindow(app, 240)"))
        assertTrue(planKt.contains("recordScreenExit(this, \"plan_builder\""))

        val planJs = File(appDir, "src/main/assets/planbuilder/planbuilder.js").readText()
        assertTrue(planJs.contains("onSyncDraftField"))
        assertTrue(planJs.contains("syncVisibleInputsToDraft"))

        val aiJs = File(appDir, "src/main/assets/aicoach/aicoach.js").readText()
        assertTrue(aiJs.contains("clearTimeout(toastTimer)"))
        assertTrue(aiJs.contains("model_api_key_invalid"))
        assertTrue(aiJs.contains("rawContent.replace(/^\\[角色:"))

        val verifyKt = File(javaRoot, "ui/VerificationSubmitActivity.kt").readText()
        val demoBtnBlock = verifyKt.substringAfter("💡 看合格示范").substringBefore("⚡ 本机秒审")
        assertFalse("Viewing format example should not penalize usedScaffoldInSession", demoBtnBlock.contains("usedScaffoldInSession = true"))
        assertTrue(verifyKt.contains("markScreenEnter(this, \"verify\""))

        val exporterKt = File(javaRoot, "service/LifeLedgerExporter.kt").readText()
        assertTrue(exporterKt.contains("buildTodayTraceSummaryMarkdownSync"))
    }
}
