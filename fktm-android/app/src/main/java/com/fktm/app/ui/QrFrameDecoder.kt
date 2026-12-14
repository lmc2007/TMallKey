package com.fktm.app.ui

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.nio.ByteBuffer

/** 仅在扫码页的单线程分析器上使用。相同尺寸的帧复用灰度缓冲区。 */
internal class QrFrameDecoder {
    private val reader = MultiFormatReader().apply {
        setHints(mapOf(
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
            DecodeHintType.TRY_HARDER to true,
        ))
    }
    private var data = ByteArray(0)
    private var lastTime: Long? = null
    private var frame = 0

    fun shouldAnalyze(timeNs: Long): Boolean {
        val last = lastTime
        if (last != null && timeNs - last in 0L until 100_000_000L) return false
        lastTime = timeNs
        return true
    }

    fun decode(buffer: ByteBuffer, w: Int, h: Int, rowStride: Int, pixelStride: Int): String? {
        // 每三帧完整扫描一次，避免错过靠边的二维码。
        val full = ++frame % 3 == 0 || minOf(w, h) < 240
        val width = if (full) w else w * 3 / 4
        val height = if (full) h else h * 3 / 4
        val offset = buffer.position() + (h - height) / 2 * rowStride + (w - width) / 2 * pixelStride
        if (offset + (height - 1) * rowStride + (width - 1) * pixelStride >= buffer.limit()) return null
        if (data.size < w * h) data = ByteArray(w * h)
        val input = buffer.duplicate()
        for (y in 0 until height) {
            val start = offset + y * rowStride
            if (pixelStride == 1) {
                input.position(start)
                input.get(data, y * width, width)
            } else {
                for (x in 0 until width) data[y * width + x] = input.get(start + x * pixelStride)
            }
        }
        val source = PlanarYUVLuminanceSource(data, width, height, 0, 0, width, height, false)
        return try {
            reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
        } catch (_: com.google.zxing.ReaderException) {
            null
        } finally {
            reader.reset()
        }
    }
}
