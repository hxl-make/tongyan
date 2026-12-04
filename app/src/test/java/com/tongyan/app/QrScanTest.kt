package com.tongyan.app

import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.tongyan.app.sync.QrCodeUtils
import org.junit.Assert.assertEquals
import org.junit.Test

class QrScanTest {
    @Test fun decodesCameraFramesWithPaddingAtTheEndOfEachRow() {
        val invite = QrCodeUtils.buildInviteUrl("http://192.168.1.2:8765", "lady", "Room")
        val qr = QRCodeWriter().encode(invite, BarcodeFormat.QR_CODE, 240, 240)
        val stride = qr.width + 32
        val bytes = ByteArray(stride * qr.height) { 0xff.toByte() }
        for (y in 0 until qr.height) for (x in 0 until qr.width) {
            if (qr[x, y]) bytes[y * stride + x] = 0
        }
        assertEquals(invite, QrCodeUtils.decodeQrFromYuv(bytes, qr.width, qr.height, stride))
    }

    @Test fun unknownGameOpensTheGamesTab() {
        assertEquals("games", QrCodeUtils.parseInvitePayload("http://192.168.1.2:8765/play?game=removed")?.gameRoute)
    }
}
