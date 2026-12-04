package com.tongyan.app.sync

import android.graphics.Bitmap
import android.content.ContentResolver
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

data class ParsedGameInvite(
    val baseUrl: String,
    val gameRoute: String,
    val dormLabel: String = "",
)

object QrCodeUtils {
    private const val MAX_IMAGE_SIZE = 1200
    private val gameRoutes = setOf("home", "games", "draw", "lady", "zhajinhua", "dice", "roulette", "bomb", "tipsy", "rhythm", "undercover", "mostlikely")

    fun buildInviteUrl(hostBaseUrl: String, gameRoute: String, dormName: String): String {
        val cleanBase = hostBaseUrl.trim().trimEnd('/')
        val g = URLEncoder.encode(gameRoute.ifEmpty { "games" }, "UTF-8")
        val d = URLEncoder.encode(dormName.ifEmpty { "同檐房间" }, "UTF-8")
        return "$cleanBase/play?game=$g&dorm=$d"
    }

    fun parseInvitePayload(raw: String): ParsedGameInvite? {
        val t = raw.trim()
        if (t.isEmpty()) return null
        val normalized = if (t.startsWith("http://") || t.startsWith("https://")) t else "http://$t"
        return runCatching {
            val uri = URI(normalized)
            val host = uri.host ?: return null
            val port = if (uri.port > 0) uri.port else 8765
            val base = "http://$host:$port"
            val params = (uri.rawQuery ?: "")
                .split("&")
                .mapNotNull { kv ->
                    val idx = kv.indexOf('=')
                    if (idx <= 0) null
                    else URLDecoder.decode(kv.substring(0, idx), "UTF-8") to URLDecoder.decode(kv.substring(idx + 1), "UTF-8")
                }.toMap()
            ParsedGameInvite(
                baseUrl = base,
                gameRoute = params["game"]?.takeIf { it in gameRoutes } ?: "games",
                dormLabel = params["dorm"] ?: "",
            )
        }.getOrNull()
    }

    /** Generates a crisp Meta-styled QR code Bitmap offline via ZXing Core. */
    fun encodeQrBitmap(content: String, sizePx: Int = 512, fgColor: Int = 0xFF050505.toInt(), bgColor: Int = 0xFFFFFFFF.toInt()): Bitmap {
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 2,
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val w = matrix.width
        val h = matrix.height
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                pixels[row + x] = if (matrix.get(x, y)) fgColor else bgColor
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, w, 0, 0, w, h)
        }
    }

    fun decodeGalleryQr(resolver: ContentResolver, uri: Uri): String? {
        val bitmap = if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                val w = info.size.width
                val h = info.size.height
                if (maxOf(w, h) > MAX_IMAGE_SIZE) {
                    val ratio = MAX_IMAGE_SIZE.toDouble() / maxOf(w, h)
                    decoder.setTargetSize((w * ratio).toInt().coerceAtLeast(1), (h * ratio).toInt().coerceAtLeast(1))
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val opts = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
                inSampleSize = 1
            }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            opts.inJustDecodeBounds = false
            while (maxOf(opts.outWidth, opts.outHeight) / opts.inSampleSize > MAX_IMAGE_SIZE * 2) {
                opts.inSampleSize *= 2
            }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        }
        return decodeQrFromBitmap(bitmap)
    }

    fun decodeQrFromBitmap(bitmap: Bitmap): String? {
        val scaled = if (bitmap.width > MAX_IMAGE_SIZE || bitmap.height > MAX_IMAGE_SIZE) {
            val ratio = MAX_IMAGE_SIZE.toFloat() / maxOf(bitmap.width, bitmap.height)
            Bitmap.createScaledBitmap(bitmap, (bitmap.width * ratio).toInt().coerceAtLeast(1), (bitmap.height * ratio).toInt().coerceAtLeast(1), true)
        } else bitmap
        val w = scaled.width
        val h = scaled.height
        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)
        val source = RGBLuminanceSource(w, h, pixels)
        val hints = mapOf(DecodeHintType.TRY_HARDER to true, DecodeHintType.CHARACTER_SET to "UTF-8")
        return runCatching { QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source)), hints).text }.getOrNull()
    }

    /** Decodes a QR code from CameraX Y-plane grayscale buffer. */
    fun decodeQrFromYuv(yPlane: ByteArray, width: Int, height: Int, rowStride: Int = width): String? {
        val source = PlanarYUVLuminanceSource(yPlane, rowStride, height, 0, 0, width, height, false)
        val hints = mapOf(DecodeHintType.CHARACTER_SET to "UTF-8")
        return runCatching { QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source)), hints).text }.getOrNull()
    }
}
