package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import rikka.shizuku.Shizuku

object ShizukuProbeClient {
    private val main: Handler by lazy { Handler(Looper.getMainLooper()) }
    private val guard = Any()
    private val listenersRegistered = AtomicBoolean(false)
    private val bindingInFlight = AtomicBoolean(false)

    @Volatile private var remoteBinder: IBinder? = null
    @Volatile private var activeConnection: ServiceConnection? = null
    @Volatile private var activeArgs: Shizuku.UserServiceArgs? = null

    @Volatile var lastStatus: String = "idle"
        private set
    @Volatile var lastError: String = ""
        private set
    @Volatile var lastRawSnippet: String = ""
        private set

    private fun ensureLifecycleListeners() {
        if (!listenersRegistered.compareAndSet(false, true)) return
        runCatching {
            Shizuku.addBinderDeadListener { clearBinding("shizuku_binder_dead") }
            Shizuku.addBinderReceivedListener {
                if (lastStatus == "shizuku_offline") lastStatus = "shizuku_ready"
            }
        }
    }

    fun clearBinding(note: String = "cleared") {
        val oldArgs: Shizuku.UserServiceArgs?
        val oldConn: ServiceConnection?
        synchronized(guard) {
            oldArgs = activeArgs
            oldConn = activeConnection
            remoteBinder = null
            activeConnection = null
            activeArgs = null
        }
        bindingInFlight.set(false)
        if (oldArgs != null && oldConn != null) {
            runCatching { Shizuku.unbindUserService(oldArgs, oldConn, true) }
        }
        lastStatus = note
    }

    fun diagnosticSummary(): String =
        if (lastError.isBlank()) lastStatus else "$lastStatus ($lastError)"

    private fun packageVersionCode(context: Context): Int = runCatching {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= 33) {
            pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, 0)
        }
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt()
        else @Suppress("DEPRECATION") info.versionCode
    }.getOrDefault(1)

    private fun ensureBound(context: Context): IBinder? {
        ensureLifecycleListeners()
        synchronized(guard) {
            val existing = remoteBinder
            if (existing != null && existing.isBinderAlive) return existing
            remoteBinder = null
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            lastError = "ensureBound_called_on_main"
            return null
        }
        if (!bindingInFlight.compareAndSet(false, true)) {
            lastError = "bind_in_flight"
            return synchronized(guard) { remoteBinder?.takeIf { it.isBinderAlive } }
        }

        val appCtx = context.applicationContext ?: context
        val latch = CountDownLatch(1)
        var boundNow: IBinder? = null
        val args = Shizuku.UserServiceArgs(ComponentName(appCtx, YumaoShizukuUserService::class.java))
            .daemon(false)
            .processNameSuffix("anchor_probe")
            .debuggable(false)
            .version(packageVersionCode(appCtx))

        val conn = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                synchronized(guard) {
                    remoteBinder = service
                    activeConnection = this
                    activeArgs = args
                }
                boundNow = service
                bindingInFlight.set(false)
                latch.countDown()
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                synchronized(guard) {
                    if (activeConnection === this) {
                        remoteBinder = null
                        activeConnection = null
                    }
                }
                bindingInFlight.set(false)
            }
        }

        return try {
            val posted = main.post {
                runCatching {
                    Shizuku.bindUserService(args, conn)
                }.onFailure { err ->
                    lastError = "bindUserService:${err.javaClass.simpleName}:${err.message}"
                    bindingInFlight.set(false)
                    latch.countDown()
                }
            }
            if (!posted) {
                lastError = "main_post_failed"
                bindingInFlight.set(false)
                return null
            }
            val ok = runCatching { latch.await(5_000L, TimeUnit.MILLISECONDS) }.getOrDefault(false)
            if (!ok) {
                lastError = "user_service_bind_timeout"
                bindingInFlight.set(false)
                return synchronized(guard) { remoteBinder?.takeIf { it.isBinderAlive } }
            }
            boundNow ?: synchronized(guard) { remoteBinder }
        } finally {
            bindingInFlight.set(false)
        }
    }

    private fun transactShell(binder: IBinder, code: Int, arg: String? = null): String? {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(YumaoShizukuUserService.DESCRIPTOR)
            if (arg != null) data.writeString(arg)
            if (!binder.transact(code, data, reply, 0)) {
                lastError = "transact_returned_false"
                return null
            }
            reply.readException()
            reply.readString()
        } catch (t: Throwable) {
            lastError = "transact:${t.javaClass.simpleName}:${t.message}"
            synchronized(guard) { if (remoteBinder === binder) remoteBinder = null }
            null
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    private fun legacyNewProcess(script: String, timeoutMs: Long = 15_000L): String? {
        return runCatching {
            val method = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java,
            ).apply { isAccessible = true }
            val proc = method.invoke(null, arrayOf("sh", "-c", script), null, null) as? Process
                ?: run {
                    lastError = "newProcess_null"
                    return@runCatching null
                }
            var captured = ""
            val reader = Thread({
                captured = runCatching {
                    proc.inputStream.bufferedReader().use { it.readText() }.take(16_000)
                }.getOrDefault("")
            }, "AnchorLegacyShizukuRead")
            reader.start()
            val finished = proc.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!finished) {
                runCatching { proc.destroyForcibly() }
                runCatching { reader.join(500L) }
                if (captured.isBlank()) {
                    lastError = "newProcess_timeout"
                    return@runCatching null
                }
                return@runCatching captured
            }
            runCatching { reader.join(500L) }
            captured
        }.onFailure { t ->
            lastError = "newProcess:${t.javaClass.simpleName}:${t.message}"
        }.getOrNull()
    }

    fun probeRaw(context: Context): Pair<String?, String> =
        execInternal(context, YumaoShizukuUserService.PROBE_SCRIPT, YumaoShizukuUserService.TRANSACT_PROBE, null)

    fun checkStatus(): Pair<Boolean, String> {
        val binderAlive = runCatching {
            Shizuku.pingBinder() || Shizuku.getBinder()?.isBinderAlive == true
        }.getOrDefault(false)
        if (!binderAlive) return false to "shizuku_offline"
        val granted = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        if (!granted) return false to "shizuku_ungranted"
        return true to "shizuku_ready"
    }

    fun runShellCommand(context: Context, script: String): Pair<String?, String> =
        execInternal(context, script, YumaoShizukuUserService.TRANSACT_EXEC, script)

    private fun execInternal(context: Context, script: String, code: Int, arg: String?): Pair<String?, String> {
        val binderAlive = runCatching {
            Shizuku.pingBinder() || Shizuku.getBinder()?.isBinderAlive == true
        }.getOrDefault(false)
        if (!binderAlive) {
            clearBinding("shizuku_offline")
            lastError = ""
            return null to "shizuku_offline"
        }
        val granted = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        if (!granted) {
            lastStatus = "shizuku_ungranted"
            lastError = ""
            return null to "shizuku_ungranted"
        }

        val binder = ensureBound(context)
        if (binder != null && binder.isBinderAlive) {
            val out = transactShell(binder, code, arg)
            if (!out.isNullOrBlank() && !out.startsWith("ERR:")) {
                lastStatus = "user_service_ok"
                lastError = ""
                lastRawSnippet = out.take(700)
                return out to "user_service_ok"
            }
            if (out != null && out.startsWith("ERR:")) lastError = out
        }

        val timeoutMs = if (code == YumaoShizukuUserService.TRANSACT_PROBE) 6_000L else 15_000L
        val fallback = legacyNewProcess(script, timeoutMs)
        if (!fallback.isNullOrBlank()) {
            lastStatus = "legacy_newProcess_ok"
            lastError = ""
            lastRawSnippet = fallback.take(700)
            return fallback to "legacy_newProcess_ok"
        }
        lastStatus = "shizuku_probe_failed"
        return null to "shizuku_probe_failed"
    }

    fun buildLiveKeepaliveShellScript(targetPackages: List<String>, ownPackage: String): String {
        val cleanPkgs = targetPackages.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        return buildString {
            for (p in cleanPkgs) {
                append("dumpsys deviceidle whitelist +$p >/dev/null 2>&1 || true; ")
                append("am set-standby-bucket $p active >/dev/null 2>&1 || true; ")
                append("cmd appops set $p RUN_IN_BACKGROUND allow >/dev/null 2>&1 || true; ")
                append("cmd appops set $p RUN_ANY_IN_BACKGROUND allow >/dev/null 2>&1 || true; ")
                append("cmd appops set $p START_FOREGROUND allow >/dev/null 2>&1 || true; ")
                append("cmd appops set $p RECORD_AUDIO allow >/dev/null 2>&1 || true; ")
                append("cmd appops set $p WAKE_LOCK allow >/dev/null 2>&1 || true; ")
            }
            append(A11ySelfHealer.buildPermanentSelfHealGrantScript(ownPackage))
            append("; echo KEEPALIVE_OK")
        }
    }

    fun discoverInstalledVpnPackages(context: Context): List<String> = runCatching {
        val pm = context.packageManager
        val intent = Intent("android.net.VpnService")
        val services = if (Build.VERSION.SDK_INT >= 33) {
            pm.queryIntentServices(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentServices(intent, 0)
        }
        val blacklist = YumaoPrefs.blacklistPackages(context)
        services.mapNotNull { ri ->
            val si = ri.serviceInfo ?: return@mapNotNull null
            val pkg = si.packageName?.trim().orEmpty()
            val ai = si.applicationInfo
            val isSys = ai != null && ((ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0)
            if (pkg.isEmpty() || pkg == context.packageName || pkg in blacklist || isSys) null else pkg
        }.distinct().take(3)
    }.getOrDefault(emptyList())

    fun applyLiveKeepalivePolicyIfStale(context: Context, minIntervalMs: Long = 6 * 3_600_000L) {
        val app = context.applicationContext ?: context
        if (!checkStatus().first) return
        val now = System.currentTimeMillis()
        val last = YumaoPrefs.lastShizukuKeepaliveAppliedMs(app)
        if (last > 0L && (now - last) < minIntervalMs) return
        applyLiveKeepalivePolicy(app, onDone = null)
    }

    /**
     * V14 OS Keepalive Policy (X-KeepAlive / Service-Keeper pattern):
     * Grants battery Doze exemption, active standby bucket, and persistent background/mic AppOps
     * to Google Live host, Gemini App, GMS, active VPN host, and FishAnchor itself via Shizuku without Root.
     */
    fun applyLiveKeepalivePolicy(
        context: Context,
        onDone: ((Boolean, String) -> Unit)? = null,
    ) {
        val app = context.applicationContext ?: context
        val (ready, code) = checkStatus()
        if (!ready) {
            val msg = if (code == "shizuku_offline") "Shizuku 未启动，暂无法注入防杀保活" else "Shizuku 未授权"
            onDone?.invoke(false, msg)
            return
        }
        val vpnPkgs = discoverInstalledVpnPackages(app)
        val pkgs = (listOf(
            ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE,
            ProtectedAppPolicy.GEMINI_PACKAGE,
            "com.google.android.gms",
            app.packageName,
        ) + vpnPkgs).distinct()
        val script = buildLiveKeepaliveShellScript(pkgs, app.packageName)
        Thread({
            val (out, detail) = runShellCommand(app, script)
            val ok = out != null && out.contains("KEEPALIVE_OK")
            if (ok) {
                YumaoPrefs.setLastShizukuKeepaliveAppliedMs(app, System.currentTimeMillis())
            }
            val msg = if (ok) "已通过 Shizuku 注入防杀/Doze白名单/常驻麦权限 (${pkgs.size} 宿主)" else "保活注入未生效 ($detail)"
            onDone?.invoke(ok, msg)
        }, "YumaoLiveKeepalive").start()
    }
}
