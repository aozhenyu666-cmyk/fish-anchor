package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.provider.OpenableColumns
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HardVerificationEngine
import java.security.MessageDigest

data class ScreenshotFingerprint(
    val uri: String,
    val displayName: String,
    val sha256: String,
    val aHash64: String,
    val modifiedWallMs: Long,
)

/**
 * Distilled screenshot freshness & perceptual hash extractor (reuses HardVerificationEngine).
 */
object ScreenshotHandoffHelper {
    fun inspectUri(context: Context, uri: Uri): ScreenshotFingerprint? {
        val app = context.applicationContext ?: context
        val cr = app.contentResolver
        val bytes = runCatching {
            cr.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull() ?: return null
        if (bytes.isEmpty()) return null

        val sha = sha256Hex(bytes)
        val aHash = computeAHash(bytes)
        var name = "screenshot.png"
        var modifiedMs = System.currentTimeMillis()
        runCatching {
            cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, "last_modified"), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (ni >= 0 && !c.isNull(ni)) name = c.getString(ni)
                    val mi = c.getColumnIndex("last_modified")
                    if (mi >= 0 && !c.isNull(mi)) {
                        val lm = c.getLong(mi)
                        if (lm > 1_000_000_000_000L) modifiedMs = lm
                    }
                }
            }
        }
        return ScreenshotFingerprint(
            uri = uri.toString(),
            displayName = name,
            sha256 = sha,
            aHash64 = aHash,
            modifiedWallMs = modifiedMs,
        )
    }

    private fun sha256Hex(data: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(data)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun computeAHash(data: ByteArray): String {
        val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
        val bmp = BitmapFactory.decodeByteArray(data, 0, data.size, opts) ?: return ""
        val scaled = Bitmap.createScaledBitmap(bmp, 8, 8, true)
        val pixels = IntArray(64)
        var idx = 0
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val c = scaled.getPixel(x, y)
                val gray = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000
                pixels[idx++] = gray
            }
        }
        if (scaled !== bmp) scaled.recycle()
        bmp.recycle()
        return HardVerificationEngine.computeAHash64(pixels)
    }
}
