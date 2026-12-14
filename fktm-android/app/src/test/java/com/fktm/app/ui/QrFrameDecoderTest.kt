package com.fktm.app.ui

import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer

class QrFrameDecoderTest {
    @Test fun handlesPaddingStridesAndReusesDecoderAfterMiss() {
        val decoder = QrFrameDecoder()
        val matrix = QRCodeWriter().encode("test-code", BarcodeFormat.QR_CODE, 160, 160)
        for (step in 1..2) {
            val stride = 160 * step + 7
            val bytes = ByteBuffer.allocate(stride * 160 - 7)
            assertNull(decoder.decode(bytes, 160, 160, stride, step))
            for (y in 0 until 160) for (x in 0 until 160) {
                bytes.put(y * stride + x * step, if (matrix[x,y]) 0 else -1)
            }
            assertEquals("test-code", decoder.decode(bytes, 160, 160, stride, step))
            assertEquals(0, bytes.position())
        }
    }

    @Test fun throttlesAndPeriodicallyReadsWholeFrame() {
        val decoder = QrFrameDecoder()
        assertTrue(decoder.shouldAnalyze(0))
        assertFalse(decoder.shouldAnalyze(1_000_000))
        assertTrue(decoder.shouldAnalyze(150_000_000))
        val matrix = QRCodeWriter().encode("corner", BarcodeFormat.QR_CODE, 100, 100)
        val bytes = ByteBuffer.allocate(640 * 480).apply { array().fill(-1) }
        for (y in 0 until 100) for (x in 0 until 100) if (matrix[x,y]) bytes.put(y * 640 + x, 0)
        assertTrue((1..4).any { decoder.decode(bytes, 640, 480, 640, 1) == "corner" })
    }
}
