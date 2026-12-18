package com.monkee.iservplan

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.HybridBinarizer
import com.monkee.iservplan.cases.ItemCatalog
import com.monkee.iservplan.cases.QrCodeGenerator
import com.monkee.iservplan.cases.QrErrorCorrection
import com.monkee.iservplan.cases.QrMatrixResult
import com.monkee.iservplan.cases.TradeDecodeResult
import com.monkee.iservplan.cases.TradeItemRef
import com.monkee.iservplan.cases.TradeMessage
import com.monkee.iservplan.cases.TradeMessageType
import com.monkee.iservplan.cases.TradeProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import java.util.UUID

class QrCodeGeneratorTest {

    private fun decodeMatrixWithZxing(matrix: BitMatrix, scale: Int = 4): String {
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
        // Match production QrScannerView: only QR codes, so a 1D reader cannot
        // false-positive on rendered QR module rows.
        val hints = mapOf(
            DecodeHintType.CHARACTER_SET to "UTF-8",
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)
        )
        return MultiFormatReader().decode(bitmap, hints).text
    }

    private fun deterministicUuid(rng: Random): String =
        UUID(rng.nextLong(), rng.nextLong()).toString()

    private fun runTradeRoundTripForSeed(seed: Long) {
        val rng = Random(seed)
        val now = 1_796_600_000_000L
        val itemsA = ItemCatalog.ITEMS.take(5).map {
            TradeItemRef(deterministicUuid(rng), it.id)
        }
        val itemsB = ItemCatalog.ITEMS.drop(5).take(5).map {
            TradeItemRef(deterministicUuid(rng), it.id)
        }
        val offer = TradeMessage(
            type = TradeMessageType.OFFER,
            tradeId = deterministicUuid(rng),
            senderId = deterministicUuid(rng),
            initiatorItems = itemsA,
            createdAtEpochMs = now,
            expiresAtEpochMs = now + TradeProtocol.DEFAULT_EXPIRY_MS
        )
        val counter = TradeMessage(
            type = TradeMessageType.COUNTER,
            tradeId = offer.tradeId,
            senderId = deterministicUuid(rng),
            initiatorItems = itemsA,
            responderItems = itemsB,
            createdAtEpochMs = now + 1_000L,
            expiresAtEpochMs = offer.expiresAtEpochMs,
            prevHash = TradeProtocol.messageHash(offer)
        )
        val encoded = TradeProtocol.encode(counter)
        val payloadBytes = encoded.toByteArray(Charsets.UTF_8).size
        assertTrue(
            "Unexpected QR payload length for seed=$seed, payloadBytes=$payloadBytes",
            encoded.length in 500..1500
        )
        assertFalse(
            "QR payload unexpectedly flagged TooLarge for seed=$seed, payloadBytes=$payloadBytes",
            QrCodeGenerator.isTooLargeForQr(encoded, QrErrorCorrection.M)
        )

        val matrixResult = QrCodeGenerator.toBitMatrix(encoded, QrErrorCorrection.M)
        assertTrue(
            "QR matrix generation failed for seed=$seed, payloadBytes=$payloadBytes",
            matrixResult is QrMatrixResult.Success
        )
        val matrix = (matrixResult as QrMatrixResult.Success).matrix

        val decodedQrText = try {
            decodeMatrixWithZxing(matrix)
        } catch (e: Exception) {
            throw AssertionError(
                "QR decode failed for seed=$seed, payloadBytes=$payloadBytes: ${e.javaClass.simpleName}",
                e
            )
        }
        assertEquals(
            "QR payload mismatch for seed=$seed, payloadBytes=$payloadBytes",
            encoded,
            decodedQrText
        )

        val decodedTrade = TradeProtocol.decode(decodedQrText, now + 2_000L) as TradeDecodeResult.Success
        assertEquals(
            "QR trade mismatch for seed=$seed, payloadBytes=$payloadBytes",
            counter,
            decodedTrade.message
        )
    }

    @Test
    fun `encode to QR BitMatrix and decode with ZXing MultiFormatReader round-trips 5v5 trade payload`() {
        runTradeRoundTripForSeed(seed = 20261218L)
    }

    @Test
    fun `encode and decode 5v5 trade payload succeeds across 200 seeds`() {
        for (seed in 1L..200L) {
            runTradeRoundTripForSeed(seed)
        }
    }

    @Test
    fun `700-byte text round-trips cleanly through QrCodeGenerator and MultiFormatReader`() {
        val text700 = "A1b2C3d4E5".repeat(70)
        assertEquals(700, text700.toByteArray(Charsets.UTF_8).size)

        val res = QrCodeGenerator.toBitMatrix(text700, QrErrorCorrection.L)
        assertTrue(res is QrMatrixResult.Success)
        val decoded = decodeMatrixWithZxing((res as QrMatrixResult.Success).matrix)
        assertEquals(text700, decoded)
    }

    @Test
    fun `oversized payload is flagged as TooLarge with file-alternative hint`() {
        val huge = "x".repeat(QrCodeGenerator.MAX_QR_BYTES_M + 100)
        assertTrue(QrCodeGenerator.isTooLargeForQr(huge, QrErrorCorrection.M))
        val res = QrCodeGenerator.toBitMatrix(huge, QrErrorCorrection.M)
        assertTrue(res is QrMatrixResult.TooLarge)
        val tooLarge = res as QrMatrixResult.TooLarge
        assertTrue(tooLarge.message.contains("Datei"))
    }

    @Test
    fun `blank input returns Invalid`() {
        val res = QrCodeGenerator.toBitMatrix("   ")
        assertTrue(res is QrMatrixResult.Invalid)
    }
}
