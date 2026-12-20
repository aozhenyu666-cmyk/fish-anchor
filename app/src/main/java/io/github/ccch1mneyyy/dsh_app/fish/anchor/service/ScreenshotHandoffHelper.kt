package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HardVerificationEngine
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import kotlin.math.max

data class ScreenshotFingerprint(
    val uri: String,
    val displayName: String,
    val sha256: String,
    val aHash64: String,
    val modifiedWallMs: Long,
    val jpegBytes: ByteArray? = null,
    val thumbBase64: String = "",
)

/**
 * Screenshot freshness, perceptual hash extractor, and independent diary photo compressor.
 */
object ScreenshotHandoffHelper {
    private const val DIARY_DIR = "diary_photos"

    fun inspectUri(context: Context, uri: Uri, includeCompressed: Boolean = false): ScreenshotFingerprint? {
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
        val compressed = if (includeCompressed) compressBytesToJpeg(bytes, 1280, 350_000) else null
        val thumb = if (compressed != null) makeThumbnailBase64(compressed, 320) else makeThumbnailBase64(bytes, 240)
        return ScreenshotFingerprint(
            uri = uri.toString(),
            displayName = name,
            sha256 = sha,
            aHash64 = aHash,
            modifiedWallMs = modifiedMs,
            jpegBytes = compressed,
            thumbBase64 = thumb,
        )
    }

    fun compressBytesToJpeg(raw: ByteArray, maxDim: Int = 1280, maxBytes: Int = 350_000): ByteArray? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > maxDim * 2) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(raw, 0, raw.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val ratio = maxDim.toFloat() / max(bmp.width, bmp.height).coerceAtLeast(1)
        val scaled = if (ratio < 1f) {
            Bitmap.createScaledBitmap(bmp, (bmp.width * ratio).toInt().coerceAtLeast(1), (bmp.height * ratio).toInt().coerceAtLeast(1), true)
        } else {
            bmp
        }
        var quality = 82
        var outBytes: ByteArray
        do {
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            outBytes = out.toByteArray()
            quality -= 12
        } while (outBytes.size > maxBytes && quality >= 34)
        if (scaled !== bmp) scaled.recycle()
        bmp.recycle()
        outBytes
    }.getOrNull()

    fun makeThumbnailBase64(raw: ByteArray, maxDim: Int = 320): String = runCatching {
        val small = compressBytesToJpeg(raw, maxDim, 45_000) ?: return ""
        "data:image/jpeg;base64," + Base64.encodeToString(small, Base64.NO_WRAP)
    }.getOrDefault("")

    fun savePrivateDiaryPhoto(context: Context, fileName: String, jpegBytes: ByteArray): String {
        val dir = File((context.applicationContext ?: context).filesDir, DIARY_DIR).apply { mkdirs() }
        val safeName = fileName.replace(Regex("[\\\\/:*?\"<>|]"), "_")
        val file = File(dir, safeName)
        file.writeBytes(jpegBytes)
        return file.absolutePath
    }

    fun readPrivateDiaryPhotoThumb(context: Context, fileName: String): String {
        val f = File(File((context.applicationContext ?: context).filesDir, DIARY_DIR), fileName)
        if (!f.exists()) return ""
        return runCatching { makeThumbnailBase64(f.readBytes(), 420) }.getOrDefault("")
    }

    fun readPrivateDiaryPhotoBytes(context: Context, fileName: String): ByteArray? {
        val f = File(File((context.applicationContext ?: context).filesDir, DIARY_DIR), fileName)
        return if (f.exists()) runCatching { f.readBytes() }.getOrNull() else null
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
