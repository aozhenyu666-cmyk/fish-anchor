package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

class YumaoShizukuUserService : Binder {
    constructor() : super()

    @Suppress("UNUSED_PARAMETER")
    constructor(context: Context) : super()

    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        when (code) {
            TRANSACT_PROBE -> {
                data.enforceInterface(DESCRIPTOR)
                val out = runShell(PROBE_SCRIPT, timeoutMs = 6_000L)
                reply?.writeNoException()
                reply?.writeString(out)
                return true
            }
            TRANSACT_EXEC -> {
                data.enforceInterface(DESCRIPTOR)
                val script = data.readString().orEmpty()
                val out = if (script.isBlank()) "ERR:empty_script" else runShell(script, timeoutMs = 15_000L)
                reply?.writeNoException()
                reply?.writeString(out)
                return true
            }
            TRANSACT_DESTROY -> {
                data.enforceInterface(DESCRIPTOR)
                reply?.writeNoException()
                exitProcess(0)
            }
        }
        return super.onTransact(code, data, reply, flags)
    }

    private fun runShell(script: String, timeoutMs: Long = 15_000L): String {
        return runCatching {
            val proc = ProcessBuilder("sh", "-c", script)
                .redirectErrorStream(true)
                .start()
            var captured = ""
            val reader = Thread({
                captured = runCatching {
                    proc.inputStream.bufferedReader().use { it.readText() }.take(16_000)
                }.getOrDefault("")
            }, "AnchorShizukuRead")
            reader.start()
            val finished = proc.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!finished) {
                runCatching { proc.destroyForcibly() }
                runCatching { reader.join(500L) }
                return captured.ifBlank { "ERR:shell_timeout" }
            }
            runCatching { reader.join(500L) }
            captured
        }.getOrElse { "ERR:${it.javaClass.simpleName}:${it.message}" }
    }

    companion object {
        const val DESCRIPTOR = "io.github.ccch1mneyyy.dsh_app.fish.anchor.service.IAnchorProbe"
        const val TRANSACT_PROBE = IBinder.FIRST_CALL_TRANSACTION
        const val TRANSACT_EXEC = IBinder.FIRST_CALL_TRANSACTION + 1
        const val TRANSACT_DESTROY = 16777115

        val PROBE_SCRIPT = """
            echo "=== MEDIA_PROJECTION ==="
            dumpsys media_projection 2>/dev/null | head -n 80
            echo "=== DISPLAY_VIRTUAL ==="
            dumpsys display 2>/dev/null | grep -i -E "VirtualDisplay|ownerPackageName|mDisplayState|DisplayDeviceInfo|MediaProjection|ScreenCapture|ScreenRecorder|virtual:com\.google|gemini|bard|quicksearchbox" | head -n 80
            echo "=== CAMERA ==="
            dumpsys media.camera 2>/dev/null | head -n 140 | grep -i -E "Active Camera Clients|Client Package Name|Camera ID|Device .* is open|STATE_ACTIVE|bard|quicksearchbox" | head -n 40
            echo "=== AUDIO ==="
            dumpsys audio 2>/dev/null | grep -i -E "REC_ACTIVE|AudioRecording|AudioTrack|state:started|USAGE_ASSISTANT|mode=MODE_IN|googlequicksearchbox|bard" | head -n 40
            echo "=== FGS ==="
            dumpsys activity services com.google.android.googlequicksearchbox 2>/dev/null | grep -i -E "ServiceRecord|isForeground|foregroundServiceType|types=|foregroundNoti|convmode_notification_channel_id|LiveService|Live|Voice|Screen|Projection|Camera|Mic" | head -n 60
            dumpsys activity services com.google.android.apps.bard 2>/dev/null | grep -i -E "ServiceRecord|isForeground|foregroundServiceType|types=|foregroundNoti|convmode_notification_channel_id|LiveService|Live|Voice|Screen|Projection|Camera|Mic" | head -n 40
            echo "=== APPOPS ==="
            for p in com.google.android.apps.bard com.google.android.googlequicksearchbox; do
              echo "=== ${'$'}p ==="
              cmd appops get ${'$'}p RECORD_AUDIO 2>/dev/null
              cmd appops get ${'$'}p CAMERA 2>/dev/null
              cmd appops get ${'$'}p PROJECT_MEDIA 2>/dev/null
            done
        """.trimIndent()
    }
}
