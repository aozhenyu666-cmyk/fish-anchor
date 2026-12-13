package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HardVerificationEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VerificationUpgradeEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VisualProofQualityResult
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import java.security.MessageDigest

data class FreshImageProof(
    val uri: Uri,
    val sha256: String,
    val aHash: String,
    val modifiedWallMs: Long,
    val sizeKb: Int,
    val displayName: String,
    val visualQuality: VisualProofQualityResult? = null,
)

enum class MediaReadAccess(val code: String, val label: String) {
    FULL("full", "全部允许"),
    PARTIAL("partial", "部分照片权限"),
    DENIED("denied", "未授权"),
}

/**
 * V13 -> V26.9 Multimodal Gemini Handoff & Screenshot Pipeline:
 * - Android 14/15 (`READ_MEDIA_VISUAL_USER_SELECTED`) aware media permission checks + Photo Picker fallback.
 * - Handles OriginOS `SIZE == 0` / ms vs sec timestamp normalization cleanly without main-thread Bitmap decoding.
 */
object ScreenshotHandoffHelper {
    val GEMINI_SHARE_COMPONENT = ComponentName(
        ProtectedAppPolicy.GEMINI_PACKAGE,
        "com.google.android.apps.bard.shellapp.BardEntryPointActivity",
    )

    fun normalizeMediaTimestampWallMs(rawValue: Long): Long {
        if (rawValue <= 0L) return 0L
        return if (rawValue >= 10_000_000_000L) rawValue else rawValue * 1000L
    }

    fun checkMediaReadAccess(context: Context): MediaReadAccess {
        if (Build.VERSION.SDK_INT >= 34) {
            if (context.checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED) {
                return MediaReadAccess.FULL
            }
            if (context.checkSelfPermission("android.permission.READ_MEDIA_VISUAL_USER_SELECTED") == PackageManager.PERMISSION_GRANTED) {
                return MediaReadAccess.PARTIAL
            }
            return MediaReadAccess.DENIED
        }
        if (Build.VERSION.SDK_INT == 33) {
            return if (context.checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED) {
                MediaReadAccess.FULL
            } else MediaReadAccess.DENIED
        }
        return if (context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) {
            MediaReadAccess.FULL
        } else MediaReadAccess.DENIED
    }

    fun requiredMediaPermissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= 34 -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            "android.permission.READ_MEDIA_VISUAL_USER_SELECTED",
        )
        Build.VERSION.SDK_INT == 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun hasImageReadPermission(context: Context): Boolean =
        checkMediaReadAccess(context) != MediaReadAccess.DENIED

    fun buildPhotoPickerIntent(): Intent =
        if (Build.VERSION.SDK_INT >= 33) {
            Intent(MediaStore.ACTION_PICK_IMAGES).apply {
                type = "image/*"
            }
        } else {
            Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
            }
        }

    /**
     * Lightweight O(1) MediaStore metadata check (no file stream read, no SHA-256, no Bitmap decode).
     */
    fun hasFreshImageQuick(
        context: Context,
        maxAgeMin: Int = HardVerificationEngine.MAX_SCREENSHOT_AGE_MIN,
        nowWallMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val app = context.applicationContext ?: context
        if (!hasImageReadPermission(app)) return false
        return runCatching {
            val cols = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DATE_MODIFIED,
                MediaStore.Images.Media.DATE_ADDED,
            )
            val cutoffMs = nowWallMs - maxAgeMin * 60_000L
            val cutoffSec = cutoffMs / 1000L
            app.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                cols,
                "${MediaStore.Images.Media.DATE_MODIFIED} >= ? OR ${MediaStore.Images.Media.DATE_ADDED} >= ?",
                arrayOf(cutoffSec.toString(), cutoffSec.toString()),
                "${MediaStore.Images.Media.DATE_ADDED} DESC, ${MediaStore.Images.Media.DATE_MODIFIED} DESC",
            )?.use { c ->
                var scanned = 0
                while (c.moveToNext() && scanned < 6) {
                    scanned++
                    val modWall = maxOf(
                        normalizeMediaTimestampWallMs(c.getLong(1)),
                        normalizeMediaTimestampWallMs(c.getLong(2)),
                    )
                    if (modWall >= cutoffMs) return@use true
                }
                false
            } ?: false
        }.getOrDefault(false)
    }

    fun queryLatestFreshImage(
        context: Context,
        maxAgeMin: Int = HardVerificationEngine.MAX_SCREENSHOT_AGE_MIN,
        nowWallMs: Long = System.currentTimeMillis(),
    ): FreshImageProof? {
        val app = context.applicationContext ?: context
        if (!hasImageReadPermission(app)) return null
        return runCatching {
            val cols = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.DATE_MODIFIED,
                MediaStore.Images.Media.DATE_ADDED,
                MediaStore.Images.Media.SIZE,
            )
            val cutoffMs = nowWallMs - maxAgeMin * 60_000L
            val cutoffSec = cutoffMs / 1000L
            app.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                cols,
                "${MediaStore.Images.Media.DATE_MODIFIED} >= ? OR ${MediaStore.Images.Media.DATE_ADDED} >= ?",
                arrayOf(cutoffSec.toString(), cutoffSec.toString()),
                "${MediaStore.Images.Media.DATE_ADDED} DESC, ${MediaStore.Images.Media.DATE_MODIFIED} DESC",
            )?.use { c ->
                var scanned = 0
                while (c.moveToNext() && scanned < 12) {
                    scanned++
                    val id = c.getLong(0)
                    val name = c.getString(1).orEmpty()
                    val modWallMs = maxOf(
                        normalizeMediaTimestampWallMs(c.getLong(2)),
                        normalizeMediaTimestampWallMs(c.getLong(3)),
                    )
                    val reportedSize = c.getLong(4)
                    if (reportedSize in 1L..1024L) continue
                    if (modWallMs <= 0L || modWallMs < cutoffMs) continue
                    val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                    val proof = computeProofForUri(app, uri, name.ifBlank { "最新截图" }, modWallMs)
                    if (proof != null) return@use proof
                }
                null
            }
        }.getOrNull()
    }

    fun queryLatestYumaoCameraCapture(
        context: Context,
        maxAgeMin: Int = 5,
        nowWallMs: Long = System.currentTimeMillis(),
    ): FreshImageProof? {
        val app = context.applicationContext ?: context
        return runCatching {
            val cols = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.DATE_MODIFIED,
                MediaStore.Images.Media.DATE_ADDED,
            )
            val cutoffSec = (nowWallMs - maxAgeMin * 60_000L) / 1000L
            app.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                cols,
                "${MediaStore.Images.Media.DISPLAY_NAME} LIKE ? AND (${MediaStore.Images.Media.DATE_ADDED} >= ? OR ${MediaStore.Images.Media.DATE_MODIFIED} >= ?)",
                arrayOf("yumao_proof_%", cutoffSec.toString(), cutoffSec.toString()),
                "${MediaStore.Images.Media.DATE_ADDED} DESC",
            )?.use { c ->
                if (c.moveToFirst()) {
                    val id = c.getLong(0)
                    val name = c.getString(1).orEmpty()
                    val modWall = maxOf(
                        normalizeMediaTimestampWallMs(c.getLong(2)),
                        normalizeMediaTimestampWallMs(c.getLong(3)),
                    ).coerceAtLeast(nowWallMs)
                    val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                    computeProofForUri(app, uri, name.ifBlank { "页内直拍" }, modWall)
                } else null
            }
        }.getOrNull()
    }

    fun computeProofForUri(
        context: Context,
        uri: Uri,
        displayNameHint: String = "现场图",
        modifiedWallMsHint: Long = System.currentTimeMillis(),
    ): FreshImageProof? = runCatching {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
        if (bytes.size <= 1024) return@runCatching null
        val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
        while (maxDim / sample > 960 && sample < 16) {
            sample *= 2
        }
        val bmp = BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample },
        )
        val aHash = if (bmp != null) computeAHash(bmp) else ""
        val visualQ = if (bmp != null) evaluateBitmapVisualQuality(bmp) else null
        FreshImageProof(
            uri = uri,
            sha256 = sha,
            aHash = aHash,
            modifiedWallMs = modifiedWallMsHint,
            sizeKb = (bytes.size / 1024).coerceAtLeast(1),
            displayName = displayNameHint,
            visualQuality = visualQ,
        )
    }.getOrNull()

    fun evaluateBitmapVisualQuality(bmp: Bitmap): VisualProofQualityResult {
        val w = 96
        val h = 96
        val scaled = Bitmap.createScaledBitmap(bmp, w, h, true)
        val pixels = IntArray(w * h)
        var idx = 0
        for (y in 0 until h) {
            for (x in 0 until w) {
                val px = scaled.getPixel(x, y)
                pixels[idx++] = (Color.red(px) * 30 + Color.green(px) * 59 + Color.blue(px) * 11) / 100
            }
        }
        return VerificationUpgradeEngine.evaluateVisualProofGrayscale(pixels, w, h)
    }

    fun createCameraCaptureUri(context: Context): Uri? = runCatching {
        val now = System.currentTimeMillis()
        val cv = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "yumao_proof_$now.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/YumaoProofs")
            }
        }
        context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv)
    }.getOrNull()

    private fun computeAHash(bmp: Bitmap): String {
        val small = Bitmap.createScaledBitmap(bmp, 8, 8, true)
        val pixels = IntArray(64)
        var idx = 0
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val px = small.getPixel(x, y)
                pixels[idx++] = (Color.red(px) * 30 + Color.green(px) * 59 + Color.blue(px) * 11) / 100
            }
        }
        return HardVerificationEngine.compute64BitAHashFromGrayscale8x8(pixels)
    }

    fun sendToGeminiMultimodal(
        context: Context,
        briefText: String,
        imageUri: Uri? = null,
    ): Pair<Boolean, String> {
        val app = context.applicationContext ?: context
        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("语锚V13定向简报", briefText))
        YumaoPrefs.setLastPendingGeminiBrief(app, briefText)
        YumaoPrefs.armConnectingProtectWindow(app, 25)

        val directIntent = Intent(Intent.ACTION_SEND).apply {
            component = GEMINI_SHARE_COMPONENT
            putExtra(Intent.EXTRA_TEXT, briefText)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (imageUri != null) {
                type = "image/*"
                putExtra(Intent.EXTRA_STREAM, imageUri)
                clipData = ClipData.newUri(app.contentResolver, "语锚现场截图", imageUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else {
                type = "text/plain"
            }
        }
        val directOk = runCatching {
            app.startActivity(directIntent)
            true
        }.getOrDefault(false)
        if (directOk) {
            return true to if (imageUri != null) {
                "已通过 ACTION_SEND 将最新截图 + 简报直投 Gemini"
            } else {
                "已通过 ACTION_SEND 将定向简报直投 Gemini"
            }
        }

        val pkgFallback = Intent(Intent.ACTION_SEND).apply {
            setPackage(ProtectedAppPolicy.GEMINI_PACKAGE)
            putExtra(Intent.EXTRA_TEXT, briefText)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (imageUri != null) {
                type = "image/*"
                putExtra(Intent.EXTRA_STREAM, imageUri)
                clipData = ClipData.newUri(app.contentResolver, "语锚现场截图", imageUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else {
                type = "text/plain"
            }
        }
        val pkgOk = runCatching {
            app.startActivity(pkgFallback)
            true
        }.getOrDefault(false)
        if (pkgOk) {
            return true to "已直投 Gemini（包级分享通道）"
        }

        val (fallbackOk, _) = GeminiLiveProbe.launchGeminiApp(app, copyBriefFirst = false)
        return fallbackOk to if (fallbackOk) {
            "已复制简报到剪贴板并切入 Gemini（长按粘贴或传图即可）"
        } else {
            "已复制简报到剪贴板，但未检测到 Gemini App"
        }
    }
}
