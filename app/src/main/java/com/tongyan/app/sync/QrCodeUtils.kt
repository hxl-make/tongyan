package com.tongyan.app.sync

import android.graphics.Bitmap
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
                gameRoute = params["game"]?.ifEmpty { "games" } ?: "games",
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

    /** Decodes a QR code from any Android Bitmap (e.g. picked from gallery). */
    fun decodeQrFromBitmap(bitmap: Bitmap): String? {
        val scaled = if (bitmap.width > 1200 || bitmap.height > 1200) {
            val ratio = 1200f / maxOf(bitmap.width, bitmap.height)
            Bitmap.createScaledBitmap(bitmap, (bitmap.width * ratio).toInt(), (bitmap.height * ratio).toInt(), true)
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
    fun decodeQrFromYuv(yPlane: ByteArray, width: Int, height: Int): String? {
        val source = PlanarYUVLuminanceSource(yPlane, width, height, 0, 0, width, height, false)
        val hints = mapOf(DecodeHintType.CHARACTER_SET to "UTF-8")
        return runCatching { QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source)), hints).text }.getOrNull()
    }
}
