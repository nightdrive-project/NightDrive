package org.nightdrive.unitinfo

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

object Qr {
    private const val QUIET = 4

    /** One cell per module, with the white border scanners need. */
    fun matrix(text: String): BitMatrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0,
        mapOf(EncodeHintType.CHARACTER_SET to "UTF-8", EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L, EncodeHintType.MARGIN to QUIET))

    /** Whole pixels per module (uneven ones do not scan), as large as fits [size]; null when the screen is too small for it. */
    fun bitmap(text: String, size: Int): Bitmap? {
        val m = matrix(text); val scale = size / m.width
        if (scale < 2) return null
        val side = m.width * scale
        val px = IntArray(side * side) { i -> if (m.get(i % side / scale, i / side / scale)) Color.BLACK else Color.WHITE }
        return Bitmap.createBitmap(px, side, side, Bitmap.Config.RGB_565)
    }
}
