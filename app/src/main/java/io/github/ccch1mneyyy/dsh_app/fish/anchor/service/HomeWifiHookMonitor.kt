package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore

/**
 * Monitors return-to-home Wi-Fi transitions to fire the 15-minute desk-landing hook
 * carrying the bookmark captured during OUTDOOR_VOICE mode.
 */
object HomeWifiHookMonitor {
    @Volatile private var registered = false
    @Volatile private var wasOnMobile = false

    fun register(context: Context) {
        if (registered) return
        val app = context.applicationContext ?: context
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        runCatching {
            val req = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
                .build()
            cm.registerNetworkCallback(
                req,
                object : ConnectivityManager.NetworkCallback() {
                    override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                        val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                        val isCell = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                        if (isCell && !isWifi) {
                            wasOnMobile = true
                        } else if (isWifi && wasOnMobile) {
                            wasOnMobile = false
                            handleReturnedToWifi(app)
                        }
                    }

                    override fun onLost(network: Network) {
                        NextPrefs.setLastNetDropMs(app, System.currentTimeMillis())
                    }
                },
            )
            registered = true
        }
    }

    fun triggerManualReturnHook(context: Context) {
        val app = context.applicationContext ?: context
        handleReturnedToWifi(app, force = true)
    }

    private fun handleReturnedToWifi(app: Context, force: Boolean = false) {
        val cfgSsid = RuntimePolicyStore.load(app).homeWifiSsid.trim()
        if (!force && cfgSsid.isNotBlank()) {
            val curSsid = runCatching {
                @Suppress("DEPRECATION")
                (app.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager)
                    ?.connectionInfo?.ssid?.trim('"').orEmpty()
            }.getOrDefault("")
            if (curSsid.isNotBlank() && curSsid != "<unknown ssid>" && !curSsid.equals(cfgSsid, ignoreCase = true)) {
                return
            }
        }
        val slot = NextDb.get(app).getActiveSlot()
        val bookmark = NextPrefs.outdoorBookmark(app).ifBlank { slot.endBookmark }
        if (force || slot.postureMode == "OUTDOOR_VOICE" || bookmark.isNotBlank()) {
            val now = System.currentTimeMillis()
            NextPrefs.setHomeHookUntilMs(app, now + 15 * 60_000L)
            RefreezeAlarmReceiver.postNotification(
                app,
                7208,
                "回屋落座钩子（15 分钟）",
                if (bookmark.isNotBlank()) "路上留的起手书签：$bookmark" else "已切回室内 Wi-Fi，先开 10 分钟桌面主线",
                openTab = "p01",
            )
        }
    }
}
