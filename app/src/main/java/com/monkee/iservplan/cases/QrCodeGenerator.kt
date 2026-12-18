package com.monkee.iservplan.cases

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.WriterException
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

enum class QrErrorCorrection(val zxingLevel: ErrorCorrectionLevel) {
    L(ErrorCorrectionLevel.L),
    M(ErrorCorrectionLevel.M)
}

sealed class QrMatrixResult {
    data class Success(val matrix: BitMatrix) : QrMatrixResult()
    data class TooLarge(
        val byteLength: Int,
        val maxRecommendedBytes: Int,
        val message: String
    ) : QrMatrixResult()
    data class Invalid(val message: String) : QrMatrixResult()
}

/**
 * Pure-Kotlin QR matrix generator and size guard backed by ZXing core (no android.* imports).
 */
object QrCodeGenerator {

    const val DEFAULT_MARGIN_MODULES = 4
    const val MAX_QR_BYTES_L = 2200
    const val MAX_QR_BYTES_M = 1800

    fun maxRecommendedBytes(errorCorrection: QrErrorCorrection): Int = when (errorCorrection) {
        QrErrorCorrection.L -> MAX_QR_BYTES_L
        QrErrorCorrection.M -> MAX_QR_BYTES_M
    }

    fun isTooLargeForQr(
        text: String,
        errorCorrection: QrErrorCorrection = QrErrorCorrection.M
    ): Boolean {
        val byteLen = text.toByteArray(Charsets.UTF_8).size
        return byteLen > maxRecommendedBytes(errorCorrection)
    }

    fun toBitMatrix(
        text: String,
        errorCorrection: QrErrorCorrection = QrErrorCorrection.M,
        marginModules: Int = DEFAULT_MARGIN_MODULES
    ): QrMatrixResult {
        if (text.isBlank()) {
            return QrMatrixResult.Invalid("Kein Text für den QR-Code vorhanden.")
        }
        val byteLen = text.toByteArray(Charsets.UTF_8).size
        val maxBytes = maxRecommendedBytes(errorCorrection)
        if (byteLen > maxBytes) {
            return QrMatrixResult.TooLarge(
                byteLength = byteLen,
                maxRecommendedBytes = maxBytes,
                message = "Der Text ist für einen QR-Code zu groß ($byteLen Bytes, max. $maxBytes Bytes). Bitte nutze stattdessen die Datei- oder Text-Alternative."
            )
        }

        val baseHints = mapOf(
            EncodeHintType.ERROR_CORRECTION to errorCorrection.zxingLevel,
            EncodeHintType.MARGIN to marginModules.coerceAtLeast(0),
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        return try {
            val writer = QRCodeWriter()
            var matrix = writer.encode(text, BarcodeFormat.QR_CODE, 0, 0, baseHints)
            if (!isDecodableWithZxing(matrix, text)) {
                // ZXing's detector can mis-sample its own auto-selected mask for large,
                // dense QR codes. Any RFC-compliant mask is valid, so try explicit masks
                // until the standard ZXing decode path recovers the exact payload.
                for (mask in 0..7) {
                    val maskedHints = baseHints + (EncodeHintType.QR_MASK_PATTERN to mask)
                    val candidate = writer.encode(text, BarcodeFormat.QR_CODE, 0, 0, maskedHints)
                    if (isDecodableWithZxing(candidate, text)) {
                        matrix = candidate
                        break
                    }
                }
            }
            QrMatrixResult.Success(matrix)
        } catch (_: WriterException) {
            QrMatrixResult.TooLarge(
                byteLength = byteLen,
                maxRecommendedBytes = maxBytes,
                message = "Der Text ist für einen QR-Code zu groß ($byteLen Bytes). Bitte nutze stattdessen die Datei- oder Text-Alternative."
            )
        }
    }

    private fun isDecodableWithZxing(matrix: BitMatrix, expectedText: String): Boolean {
        val scale = 4
        val w = matrix.width * scale
        val h = matrix.height * scale
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            val my = y / scale
            for (x in 0 until w) {
                val mx = x / scale
                pixels[y * w + x] = if (matrix[mx, my]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
            }
        }
        val source = RGBLuminanceSource(w, h, pixels)
        val bitmap = BinaryBitmap(HybridBinarizer(source))
        val hints = mapOf(
            DecodeHintType.CHARACTER_SET to "UTF-8",
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)
        )
        return try {
            MultiFormatReader().decode(bitmap, hints).text == expectedText
        } catch (_: ReaderException) {
            false
        }
    }
}
