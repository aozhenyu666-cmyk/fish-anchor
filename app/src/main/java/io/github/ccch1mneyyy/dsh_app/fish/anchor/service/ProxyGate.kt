package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.a11y.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SafeForegroundPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.AnchorStore

object ProxyGate {
    val PROXY_PACKAGES = SafeForegroundPolicy.PROXY_PACKAGES.toList()

    private const val WAIT_MS = 90_000L
    private const val POLL_MS = 2_000L
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var waitingRunnable: Runnable? = null

    fun isVpnUp(ctx: Context): Boolean = runCatching {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return false
        val active = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        if (active?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) return true
        @Suppress("DEPRECATION")
        cm.allNetworks.any { n -> cm.getNetworkCapabilities(n)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true }
    }.getOrDefault(false)

    private fun resolveTargetProxy(ctx: Context): String? {
        val bound = AnchorStore.config(ctx).boundProxyPackage.trim()
        if (bound.isNotEmpty() && runCatching { ctx.packageManager.getLaunchIntentForPackage(bound) != null }.getOrDefault(false)) {
            return bound
        }
        return PROXY_PACKAGES.firstOrNull { pkg ->
            runCatching { ctx.packageManager.getLaunchIntentForPackage(pkg) != null }.getOrDefault(false)
        }
    }

    fun ensureProxyThen(ctx: Context, onReady: () -> Unit) {
        val app = ctx.applicationContext ?: ctx
        if (isVpnUp(app)) {
            onReady()
            return
        }
        val pkg = resolveTargetProxy(app)
        if (pkg == null) {
            onReady()
            return
        }
        waitingRunnable?.let { main.removeCallbacks(it) }
        val launch = app.packageManager.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val opened = launch != null && (AnchorA11yService.instance?.launchIntent(launch) == true ||
            runCatching { app.startActivity(launch); true }.getOrDefault(false))
        main.post {
            val msg = if (opened) "代理未连：先点击连接代理，连上后自动切入 Gemini" else "代理未连，请先开启代理后重试"
            runCatching { Toast.makeText(app, msg, Toast.LENGTH_LONG).show() }
        }
        if (!opened) return
        val deadline = System.currentTimeMillis() + WAIT_MS
        val tick = object : Runnable {
            override fun run() {
                if (isVpnUp(app)) {
                    waitingRunnable = null
                    onReady()
                    return
                }
                if (System.currentTimeMillis() > deadline) {
                    waitingRunnable = null
                    runCatching { Toast.makeText(app, "90 秒内未连上代理，已取消自动切入", Toast.LENGTH_LONG).show() }
                    return
                }
                main.postDelayed(this, POLL_MS)
            }
        }
        waitingRunnable = tick
        main.postDelayed(tick, POLL_MS)
    }
}
