package com.rk3326.carlauncher.core.remote

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

data class QrMatrix(
    val width: Int,
    val height: Int,
    val bits: BooleanArray,
)

object QrCodeGenerator {
    fun encodeMatrix(content: String, size: Int = 256): QrMatrix {
        val hints = mapOf(
            EncodeHintType.MARGIN to 2,
            EncodeHintType.CHARACTER_SET to "UTF-8",
        )
        val bitMatrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints)
        val w = bitMatrix.width
        val h = bitMatrix.height
        val bits = BooleanArray(w * h)
        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                bits[rowOffset + x] = bitMatrix.get(x, y)
            }
        }
        return QrMatrix(width = w, height = h, bits = bits)
    }

    fun toBitmap(content: String, sizePx: Int = 512): Bitmap {
        val matrix = encodeMatrix(content, sizePx)
        val pixels = IntArray(matrix.width * matrix.height) { idx ->
            if (matrix.bits[idx]) Color.BLACK else Color.WHITE
        }
        return Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, matrix.width, 0, 0, matrix.width, matrix.height)
        }
    }
}
