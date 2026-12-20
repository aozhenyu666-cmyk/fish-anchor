package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.content.ServiceConnection
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import rikka.shizuku.Shizuku

/**
 * Clean Shizuku probe & shell bridge (replaces legacy YumaoPrefs-coupled version).
 */
object ShizukuProbeClient {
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

    fun checkStatus(): Pair<Boolean, String> = runCatching {
        if (!Shizuku.pingBinder()) {
            lastStatus = "shizuku_offline"
            return false to "shizuku_offline"
        }
        val granted = Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            lastStatus = "shizuku_denied"
            return false to "shizuku_denied"
        }
        lastStatus = "shizuku_ready"
        lastError = ""
        true to "shizuku_ready"
    }.getOrElse {
        lastError = it.javaClass.simpleName
        false to "shizuku_offline"
    }

    fun requestPermission(requestCode: Int = 1001): Boolean = runCatching {
        if (!Shizuku.pingBinder()) return false
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) return true
        Shizuku.requestPermission(requestCode)
        true
    }.getOrDefault(false)

    private fun ensureLifecycleListeners() {
        if (!listenersRegistered.compareAndSet(false, true)) return
        runCatching {
            Shizuku.addBinderDeadListener { clearBinding("shizuku_binder_dead") }
            Shizuku.addBinderReceivedListener {
                lastStatus = "shizuku_ready"
                lastError = ""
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
            lastError = "called_on_main"
            return null
        }
        if (!bindingInFlight.compareAndSet(false, true)) {
            return synchronized(guard) { remoteBinder?.takeIf { it.isBinderAlive } }
        }
        val appCtx = context.applicationContext ?: context
        val latch = CountDownLatch(1)
        var boundNow: IBinder? = null
        val args = Shizuku.UserServiceArgs(ComponentName(appCtx, YumaoShizukuUserService::class.java))
            .daemon(true)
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
                        activeArgs = null
                    }
                }
                bindingInFlight.set(false)
            }
        }
        return try {
            Shizuku.bindUserService(args, conn)
            latch.await(4500L, TimeUnit.MILLISECONDS)
            boundNow ?: synchronized(guard) { remoteBinder }
        } catch (e: Throwable) {
            lastError = e.message ?: e.javaClass.simpleName
            bindingInFlight.set(false)
            null
        }
    }

    fun runShellCommand(context: Context, script: String): Pair<String?, String> {
        val (ready, code) = checkStatus()
        if (!ready) return null to code
        val binder = ensureBound(context) ?: return null to (lastError.ifBlank { "bind_failed" })
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(YumaoShizukuUserService.DESCRIPTOR)
            data.writeString(script)
            val ok = binder.transact(YumaoShizukuUserService.TRANSACT_EXEC, data, reply, 0)
            if (!ok) return null to "transact_false"
            reply.readException()
            val out = reply.readString().orEmpty()
            out to "ok"
        } catch (e: Throwable) {
            lastError = e.message ?: e.javaClass.simpleName
            null to lastError
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    fun ensureAccessibilityEnabledIfAllowed(context: Context): Boolean {
        val (ready, _) = checkStatus()
        if (!ready) return false
        val svc = ComponentName(context, AnchorA11yService::class.java).flattenToString()
        val cmd = """
            CUR=$(settings get secure enabled_accessibility_services 2>/dev/null)
            case ":${'$'}CUR:" in
              *":$svc:"*) echo ALREADY ;;
              *)
                if [ -z "${'$'}CUR" ] || [ "${'$'}CUR" = "null" ]; then NEXT="$svc"; else NEXT="${'$'}CUR:$svc"; fi
                settings put secure enabled_accessibility_services "${'$'}NEXT"
                settings put secure accessibility_enabled 1
                echo HEALED
                ;;
            esac
        """.trimIndent()
        val (out, _) = runShellCommand(context, cmd)
        return out != null && (out.contains("ALREADY") || out.contains("HEALED"))
    }
}
