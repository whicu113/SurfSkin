package com.monkee.iservplan.cases

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.common.BitMatrix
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

    const val DEFAULT_MARGIN_MODULES = 2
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

        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to errorCorrection.zxingLevel,
            EncodeHintType.MARGIN to marginModules.coerceAtLeast(0),
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        return try {
            val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints)
            QrMatrixResult.Success(matrix)
        } catch (_: WriterException) {
            QrMatrixResult.TooLarge(
                byteLength = byteLen,
                maxRecommendedBytes = maxBytes,
                message = "Der Text ist für einen QR-Code zu groß ($byteLen Bytes). Bitte nutze stattdessen die Datei- oder Text-Alternative."
            )
        }
    }
}
