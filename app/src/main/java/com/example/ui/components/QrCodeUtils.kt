package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Color
import androidx.camera.core.ImageProxy
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.net.URI

/**
 * Pure offline QR encoding, CameraX frame decoding, and strict payload parsing helpers.
 * Zero network calls and zero Google Play Services dependencies.
 */
object QrCodeUtils {

    private val dtraAddressRegex = Regex("(?i)\\b(dtra-pq1[0-9A-Za-z]{6,64})\\b")
    private val endpointRegex = Regex("^[A-Za-z0-9.-]{1,253}:([1-9][0-9]{0,4})$")

    private val qrDecodeHints: Map<DecodeHintType, Any> = mapOf(
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.CHARACTER_SET to "UTF-8"
    )

    fun generateQrBitmap(
        content: String,
        sizePx: Int = 512,
        foregroundColor: Int = Color.BLACK,
        backgroundColor: Int = Color.WHITE
    ): Bitmap? {
        val clean = content.trim()
        if (clean.isEmpty() || sizePx <= 0) return null
        return runCatching {
            val hints = mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 2,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val matrix = QRCodeWriter().encode(clean, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val width = matrix.width
            val height = matrix.height
            val pixels = IntArray(width * height)
            for (y in 0 until height) {
                val offset = y * width
                for (x in 0 until width) {
                    pixels[offset + x] = if (matrix.get(x, y)) foregroundColor else backgroundColor
                }
            }
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, width, 0, 0, width, height)
            }
        }.getOrNull()
    }

    fun decodeQrFromBitmap(bitmap: Bitmap): String? {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return null
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val source = RGBLuminanceSource(width, height, pixels)
        val reader = MultiFormatReader().apply { setHints(qrDecodeHints) }
        return decodeWithFallback(reader, source)
    }

    fun decodeQrFromImageProxy(imageProxy: ImageProxy): String? {
        val plane = imageProxy.planes.firstOrNull() ?: return null
        val width = imageProxy.width
        val height = imageProxy.height
        if (width <= 0 || height <= 0) return null

        val yBytes = extractCompactYPlane(
            buffer = plane.buffer,
            width = width,
            height = height,
            rowStride = plane.rowStride,
            pixelStride = plane.pixelStride
        )

        val source = PlanarYUVLuminanceSource(
            yBytes,
            width,
            height,
            0,
            0,
            width,
            height,
            false
        )
        val reader = MultiFormatReader().apply { setHints(qrDecodeHints) }
        return decodeWithFallback(reader, source)
    }

    private fun extractCompactYPlane(
        buffer: java.nio.ByteBuffer,
        width: Int,
        height: Int,
        rowStride: Int,
        pixelStride: Int
    ): ByteArray {
        if (width <= 0 || height <= 0 || rowStride <= 0 || pixelStride <= 0) {
            return ByteArray(0)
        }
        val dup = buffer.duplicate()
        dup.rewind()
        val out = ByteArray(width * height)
        if (pixelStride == 1 && rowStride == width && dup.remaining() >= out.size) {
            dup.get(out, 0, out.size)
            return out
        }
        val rowData = ByteArray(rowStride)
        for (y in 0 until height) {
            val rowStart = y * rowStride
            if (rowStart < 0 || rowStart >= dup.limit()) break
            dup.position(rowStart)
            val copyLen = minOf(rowStride, dup.remaining())
            dup.get(rowData, 0, copyLen)
            val outOffset = y * width
            for (x in 0 until width) {
                val srcIdx = x * pixelStride
                if (srcIdx in 0 until copyLen) {
                    out[outOffset + x] = rowData[srcIdx]
                }
            }
        }
        return out
    }

    private fun decodeWithFallback(
        reader: MultiFormatReader,
        source: com.google.zxing.LuminanceSource
    ): String? {
        val binaryHybrid = BinaryBitmap(HybridBinarizer(source))
        try {
            return reader.decodeWithState(binaryHybrid).text
        } catch (_: NotFoundException) {
            // Try global histogram binarizer for low-contrast or screen-to-screen QRs
        } catch (_: Exception) {
            return null
        } finally {
            reader.reset()
        }

        val binaryGlobal = BinaryBitmap(GlobalHistogramBinarizer(source))
        return try {
            reader.decodeWithState(binaryGlobal).text
        } catch (_: Exception) {
            null
        } finally {
            reader.reset()
        }
    }

    /**
     * Strictly validates and extracts a DTRA post-quantum address (`dtra-pq1...`)
     * from raw text, delimited strings, or URI query parameters.
     */
    fun extractDtraAddress(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        // Check URI query parameters first (e.g., dtra://pay?address=dtra-pq1...)
        if (trimmed.contains("://")) {
            val fromQuery = runCatching {
                val uri = URI(trimmed)
                uri.rawQuery
                    ?.split('&')
                    ?.mapNotNull { param ->
                        val parts = param.split('=', limit = 2)
                        if (parts.size == 2 && (parts[0].equals("address", true) || parts[0].equals("to", true))) {
                            java.net.URLDecoder.decode(parts[1], "UTF-8")
                        } else null
                    }
                    ?.firstNotNullOfOrNull { value ->
                        dtraAddressRegex.find(value)?.groupValues?.getOrNull(1)
                    }
            }.getOrNull()
            if (fromQuery != null) return fromQuery
        }

        return dtraAddressRegex.find(trimmed)?.groupValues?.getOrNull(1)
    }

    /**
     * Strictly validates and extracts a `dtra-peer://` rendezvous invite URI
     * or a `host:port` endpoint string (port 1..65535).
     */
    fun extractPeerInviteOrEndpoint(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("dtra-peer://", ignoreCase = true) && trimmed.length > "dtra-peer://".length + 3) {
            return trimmed
        }
        val match = endpointRegex.matchEntire(trimmed) ?: return null
        val port = match.groupValues[1].toIntOrNull() ?: return null
        return if (port in 1..65535) trimmed else null
    }
}
