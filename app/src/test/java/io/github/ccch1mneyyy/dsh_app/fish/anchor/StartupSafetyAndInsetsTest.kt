package io.github.ccch1mneyyy.dsh_app.fish.anchor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StartupSafetyAndInsetsTest {
    private fun appDir(): File =
        listOf(File("app"), File(".")).first { File(it, "src/main/AndroidManifest.xml").exists() }

    private fun srcRoot(): File =
        File(appDir(), "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor")

    @Test
    fun `MainActivity sets system bars after setContentView and defers insetsController safely`() {
        val mainSrc = File(srcRoot(), "ui/MainActivity.kt").readText(Charsets.UTF_8)
        val setContentIdx = mainSrc.indexOf("setContentView(webView)")
        val callBarsIdx = mainSrc.indexOf("setupLightSystemBars()", startIndex = 0)
        assertTrue("setContentView(webView) must exist", setContentIdx > 0)
        assertTrue(
            "setupLightSystemBars() must be called strictly AFTER setContentView(webView)",
            callBarsIdx > setContentIdx,
        )
        assertTrue("Must guard isFinishing || isDestroyed", mainSrc.contains("if (isFinishing || isDestroyed) return"))
        assertTrue("Must defer insetsController in decorView.post", mainSrc.contains("w.decorView.post {"))
        assertTrue("Must guard insetsController call with runCatching", mainSrc.contains("w.insetsController?.let"))
        assertTrue("Must disable unnecessary WebView file access", mainSrc.contains("settings.allowFileAccess = false"))
        assertTrue("Must override onRenderProcessGone", mainSrc.contains("override fun onRenderProcessGone("))
    }

    @Test
    fun `EnforcerGateActivity applies system bars after setContentView with safe post`() {
        val gateSrc = File(srcRoot(), "ui/EnforcerGateActivity.kt").readText(Charsets.UTF_8)
        val setContentIdx = gateSrc.indexOf("setContentView(buildContent())")
        val callBarsIdx = gateSrc.indexOf("setupLightSystemBars()")
        assertTrue("EnforcerGateActivity must call setupLightSystemBars() after setContentView(buildContent())", setContentIdx > 0 && callBarsIdx > setContentIdx)
        assertTrue(gateSrc.contains("if (isFinishing || isDestroyed) return"))
        assertTrue(gateSrc.contains("w.decorView.post {"))
        assertTrue(gateSrc.contains("runCatching {"))
    }

    @Test
    fun `foreground services use RECEIVER_NOT_EXPORTED on API 33 plus and guard startForeground`() {
        val guardianSrc = File(srcRoot(), "service/AnchorGuardianService.kt").readText(Charsets.UTF_8)
        assertTrue(guardianSrc.contains("Context.RECEIVER_NOT_EXPORTED"))
        assertTrue(guardianSrc.contains("private var receiverRegistered = false"))
        assertTrue(guardianSrc.contains("val started = runCatching {"))
        assertTrue(guardianSrc.contains("startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)"))
        assertTrue(guardianSrc.contains("return START_NOT_STICKY"))

        val microSrc = File(srcRoot(), "service/MicroBlockService.kt").readText(Charsets.UTF_8)
        assertTrue(microSrc.contains("val started = runCatching {"))
        assertTrue(microSrc.contains("startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)"))
        assertTrue(microSrc.contains("return START_NOT_STICKY"))
    }

    @Test
    fun `NextDb enables WAL in init block and never inside onConfigure`() {
        val dbSrc = File(srcRoot(), "data/NextDb.kt").readText(Charsets.UTF_8)
        assertTrue(dbSrc.contains("setWriteAheadLoggingEnabled(true)"))
        val cfgStart = dbSrc.indexOf("override fun onConfigure(")
        val createStart = dbSrc.indexOf("override fun onCreate(")
        assertTrue(cfgStart > 0 && createStart > cfgStart)
        val cfgBody = dbSrc.substring(cfgStart, createStart)
        assertFalse("Must not call enableWriteAheadLogging inside onConfigure", cfgBody.contains("enableWriteAheadLogging"))
        assertTrue(cfgBody.contains("setForeignKeyConstraintsEnabled(true)"))
    }

    @Test
    fun `YumaoApplication records uncaught crashes and next css stays design-clean`() {
        val appSrc = File(srcRoot(), "YumaoApplication.kt").readText(Charsets.UTF_8)
        assertTrue(appSrc.contains("setDefaultUncaughtExceptionHandler"))
        assertTrue(appSrc.contains("last_crash.txt"))

        val nextDir = File(appDir(), "src/main/assets/next")
        listOf("tokens.css", "components.css").forEach { name ->
            val css = File(nextDir, name).readText(Charsets.UTF_8)
            assertFalse("$name must not contain !important", css.contains("!important", ignoreCase = true))
            assertFalse("$name must not contain legacy #F4F1EA", css.contains("#F4F1EA", ignoreCase = true))
        }
    }
}
