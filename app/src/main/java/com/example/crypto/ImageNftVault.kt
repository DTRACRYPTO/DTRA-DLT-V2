package com.example.crypto

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class SealedNftImage(
    val internalPath: String,
    val sha3Digest: String,
    val byteSize: Long
)

object ImageNftVault {

    private const val CAPTURE_DIR = "camera_captures"
    private const val VAULT_DIR = "nft_images"

    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        DeviceAtRestVault.init(app)
    }

    fun createCameraCaptureUri(context: Context): Pair<Uri, File> {
        val dir = File(context.cacheDir, CAPTURE_DIR).apply { mkdirs() }
        val file = File(dir, "item_capture_${UUID.randomUUID().toString().take(8)}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return uri to file
    }

    fun sealCapturedImageToVault(context: Context, sourceFile: File, nftIdHint: String): Result<SealedNftImage> {
        init(context)
        return runCatching {
            require(sourceFile.exists() && sourceFile.length() > 0L) {
                "Captured camera image is empty or missing."
            }
            val rawBitmap = decodeSampledBitmapFromFile(sourceFile.absolutePath, maxDimension = 1080)
                ?: error("Unable to decode captured item picture.")
            val normalized = downscaleIfNeeded(rawBitmap, maxDimension = 1080)
            val result = writeBitmapToVault(context, normalized, nftIdHint)
            if (normalized !== rawBitmap) normalized.recycle()
            rawBitmap.recycle()
            sourceFile.delete()
            result
        }
    }

    fun sealImageUriToVault(context: Context, imageUri: Uri, nftIdHint: String): Result<SealedNftImage> {
        init(context)
        return runCatching {
            val rawBitmap = decodeSampledBitmapFromUri(context, imageUri, maxDimension = 1080)
                ?: error("Unable to decode uploaded product image.")
            val normalized = downscaleIfNeeded(rawBitmap, maxDimension = 1080)
            val result = writeBitmapToVault(context, normalized, nftIdHint)
            if (normalized !== rawBitmap) normalized.recycle()
            rawBitmap.recycle()
            result
        }
    }

    private fun calculateInSampleSize(rawWidth: Int, rawHeight: Int, maxDimension: Int): Int {
        var inSampleSize = 1
        val maxSide = maxOf(rawWidth, rawHeight)
        while (maxSide / inSampleSize > maxDimension * 2) {
            inSampleSize *= 2
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun decodeSampledBitmapFromFile(path: String, maxDimension: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return BitmapFactory.decodeFile(path, opts)
    }

    private fun decodeSampledBitmapFromUri(context: Context, uri: Uri, maxDimension: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, bounds)
        }
        val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, opts)
        }
    }

    fun ensureSeededItemArtwork(
        context: Context,
        fileKey: String,
        title: String,
        subtitle: String,
        accentHex: Int
    ): SealedNftImage {
        init(context)
        val dir = File(context.filesDir, VAULT_DIR).apply { mkdirs() }
        val target = File(dir, "$fileKey.png")
        if (target.exists() && target.length() > 0L) {
            val stored = target.readBytes()
            val plainBytes = runCatching { DeviceAtRestVault.decryptBytes(appContext, stored) }.getOrDefault(stored)
            if (!DeviceAtRestVault.isEncryptedBlob(stored)) {
                runCatching {
                    val encrypted = DeviceAtRestVault.encryptBytes(appContext, plainBytes)
                    FileOutputStream(target).use { it.write(encrypted) }
                }
            }
            return SealedNftImage(
                internalPath = target.absolutePath,
                sha3Digest = QuantumCryptoEngine.sha3_256Hex(plainBytes),
                byteSize = plainBytes.size.toLong()
            )
        }

        val width = 720
        val height = 540
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(0xFF0A111A.toInt(), 0xFF132234.toInt(), accentHex),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(38, 0, 229, 204)
            strokeWidth = 2f
            style = Paint.Style.STROKE
        }
        for (x in 0..width step 60) {
            canvas.drawLine(x.toFloat(), 0f, x.toFloat(), height.toFloat(), gridPaint)
        }
        for (y in 0..height step 60) {
            canvas.drawLine(0f, y.toFloat(), width.toFloat(), y.toFloat(), gridPaint)
        }

        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(170, 0, 229, 204)
            strokeWidth = 4f
            style = Paint.Style.STROKE
        }
        canvas.drawRoundRect(RectF(28f, 28f, width - 28f, height - 28f), 28f, 28f, framePaint)

        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(195, 7, 17, 26)
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(RectF(64f, 150f, width - 64f, height - 120f), 24f, 24f, badgePaint)

        val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF00E5CC.toInt()
            textSize = 26f
            isFakeBoldText = true
        }
        canvas.drawText("© SAFETH MINISTRIES • PRODUCT NFT", 96f, 210f, tagPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 36f
            isFakeBoldText = true
        }
        canvas.drawText(title.take(28), 96f, 276f, titlePaint)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFB5C7D8.toInt()
            textSize = 24f
        }
        canvas.drawText(subtitle.take(40), 96f, 326f, subPaint)
        canvas.drawText("ANTI-SCREENSHOT • ML-DSA + SHA3-256", 96f, 376f, tagPaint)

        val sealed = writeBitmapToVault(context, bmp, fileKey)
        bmp.recycle()
        return sealed
    }

    fun loadFullBitmap(path: String?): Bitmap? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        return runCatching {
            val stored = file.readBytes()
            val plain = DeviceAtRestVault.decryptBytes(appContext, stored)
            BitmapFactory.decodeByteArray(plain, 0, plain.size)
        }.getOrNull()
    }

    fun loadShieldedPreviewBitmap(path: String?): Bitmap? {
        val full = loadFullBitmap(path) ?: return null
        // Heavy pixelation downscale -> upscale so listing preview cannot reveal crisp NFT outside FLAG_SECURE
        val tinyW = 14
        val tinyH = (14f * (full.height.toFloat() / full.width.coerceAtLeast(1))).toInt().coerceIn(10, 18)
        val tiny = Bitmap.createScaledBitmap(full, tinyW, tinyH, true)
        val pixelated = Bitmap.createScaledBitmap(tiny, 220, 165, false)
        tiny.recycle()
        full.recycle()
        return pixelated
    }

    fun encodeFileToCompactBase64(path: String?): String {
        if (path.isNullOrBlank()) return ""
        val src = loadFullBitmap(path) ?: return ""
        return try {
            val scaled = downscaleIfNeeded(src, maxDimension = 480)
            var quality = 74
            var bytes: ByteArray
            do {
                val baos = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                bytes = baos.toByteArray()
                quality -= 12
            } while (bytes.size > 220_000 && quality >= 30)
            if (scaled !== src) scaled.recycle()
            src.recycle()
            android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        } catch (_: Throwable) {
            src.recycle()
            ""
        }
    }

    fun cacheRemoteBase64ToVault(context: Context, keyHint: String, base64: String): String? {
        init(context)
        if (base64.isBlank()) return null
        return runCatching {
            val dir = File(context.filesDir, VAULT_DIR).apply { mkdirs() }
            val safeKey = keyHint.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val target = File(dir, "remote_$safeKey.jpg")
            if (target.exists() && target.length() > 0L) {
                return@runCatching target.absolutePath
            }
            val rawBytes = android.util.Base64.decode(base64, android.util.Base64.DEFAULT)
            val encrypted = DeviceAtRestVault.encryptBytes(appContext, rawBytes)
            FileOutputStream(target).use { it.write(encrypted) }
            target.absolutePath
        }.getOrNull()
    }

    private fun writeBitmapToVault(context: Context, bitmap: Bitmap, fileKey: String): SealedNftImage {
        init(context)
        val dir = File(context.filesDir, VAULT_DIR).apply { mkdirs() }
        val safeKey = fileKey.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val outFile = File(dir, "$safeKey.png")
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 95, baos)
        val plainBytes = baos.toByteArray()
        val encryptedBytes = DeviceAtRestVault.encryptBytes(appContext, plainBytes)
        FileOutputStream(outFile).use { it.write(encryptedBytes) }
        return SealedNftImage(
            internalPath = outFile.absolutePath,
            sha3Digest = QuantumCryptoEngine.sha3_256Hex(plainBytes),
            byteSize = plainBytes.size.toLong()
        )
    }

    private fun downscaleIfNeeded(src: Bitmap, maxDimension: Int): Bitmap {
        val maxSide = maxOf(src.width, src.height)
        if (maxSide <= maxDimension) return src
        val ratio = maxDimension.toFloat() / maxSide.toFloat()
        val targetW = (src.width * ratio).toInt().coerceAtLeast(1)
        val targetH = (src.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, targetW, targetH, true)
    }
}
