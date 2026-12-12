package com.monkee.iservplan

import com.monkee.iservplan.cases.ItemCatalog
import com.monkee.iservplan.cases.ItemInstance
import com.monkee.iservplan.cases.ItemSource
import com.monkee.iservplan.cases.PlayerData
import com.monkee.iservplan.cases.SimulatedTradePartner
import com.monkee.iservplan.cases.TradeDecodeError
import com.monkee.iservplan.cases.TradeDecodeResult
import com.monkee.iservplan.cases.TradeEngine
import com.monkee.iservplan.cases.TradeError
import com.monkee.iservplan.cases.TradeItemRef
import com.monkee.iservplan.cases.TradeMessage
import com.monkee.iservplan.cases.TradeMessageType
import com.monkee.iservplan.cases.TradeMode
import com.monkee.iservplan.cases.TradeProtocol
import com.monkee.iservplan.cases.TradeResult
import com.monkee.iservplan.cases.TradeRole
import com.monkee.iservplan.cases.TradeScreenRoute
import com.monkee.iservplan.cases.TradeUiLogic
import com.monkee.iservplan.cases.TradeWant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64
import java.util.UUID

class QuickTradeTest {

    private val t0 = 1_796_600_000_000L

    private fun playerA(vararg extra: ItemInstance): PlayerData = PlayerData(
        playerId = "quick-a",
        instances = listOf(
            ItemInstance("qa-1", "wk_slate_01", t0 - 10_000L, ItemSource.DAILY_CASE),
            ItemInstance("qa-2", "wk_cobalt_09", t0 - 5_000L, ItemSource.DAILY_CASE)
        ) + extra
    )

    private fun playerB(vararg extra: ItemInstance): PlayerData = PlayerData(
        playerId = "quick-b",
        instances = listOf(
            ItemInstance("qb-old", "wk_crimson_20", t0 - 20_000L, ItemSource.DAILY_CASE),
            ItemInstance("qb-new", "wk_crimson_20", t0 - 5_000L, ItemSource.DAILY_CASE)
        ) + extra
    )

    @Test
    fun `complete 2-scan QUICK trade swaps items, picks oldest instance on B, and records history`() {
        var dataA = playerA()
        var dataB = playerB()

        // Scan 1: A creates QUICK OFFER
        val offerRes = TradeEngine.createQuickOffer(
            data = dataA,
            offeredInstanceIds = listOf("qa-1"),
            wants = listOf(TradeWant("wk_crimson_20", 1)),
            nowEpochMs = t0,
            tradeId = "quick-1"
        ) as TradeResult.Success
        dataA = offerRes.updatedData
        assertEquals("quick-1", dataA.instances.first { it.instanceId == "qa-1" }.reservedByTradeId)
        assertEquals(TradeMode.QUICK, dataA.openTrades.single().mode)

        val qrOffer = dataA.openTrades.single().lastOutgoingPayload!!
        val decodedOffer = TradeProtocol.decode(qrOffer, t0 + 1_000L) as TradeDecodeResult.Success
        assertEquals(TradeMode.QUICK, decodedOffer.message.mode)

        // B accepts immediately and emits RECEIPT (oldest qb-old selected)
        val acceptRes = TradeEngine.acceptQuickOffer(
            data = dataB,
            offer = decodedOffer.message,
            nowEpochMs = t0 + 2_000L
        ) as TradeResult.Success
        dataB = acceptRes.updatedData
        assertTrue(dataB.instances.none { it.instanceId == "qb-old" })
        assertTrue(dataB.instances.any { it.instanceId == "qb-new" })
        val bReceived = dataB.instances.first { it.instanceId == "qa-1" }
        assertEquals(ItemSource.TRADE, bReceived.source)
        assertTrue("quick-1" in dataB.processedTradeIds)
        assertEquals(TradeMode.QUICK, dataB.tradeHistory.single().mode)
        assertNotNull(dataB.tradeHistory.single().receiptPayload)

        // Scan 2: A decodes RECEIPT and finalizes
        val qrReceipt = TradeProtocol.encode(acceptRes.value)
        val decodedReceipt = TradeProtocol.decode(qrReceipt, t0 + 3_000L) as TradeDecodeResult.Success
        val finishRes = TradeEngine.finalizeQuickAsInitiator(
            data = dataA,
            receipt = decodedReceipt.message,
            nowEpochMs = t0 + 4_000L
        ) as TradeResult.Success
        dataA = finishRes.updatedData
        assertTrue(dataA.openTrades.isEmpty())
        assertTrue(dataA.instances.none { it.instanceId == "qa-1" })
        val aReceived = dataA.instances.first { it.instanceId == "qb-old" }
        assertEquals("wk_crimson_20", aReceived.itemId)
        assertEquals(ItemSource.TRADE, aReceived.source)
        assertTrue("quick-1" in dataA.processedTradeIds)
        assertEquals(TradeRole.INITIATOR, dataA.tradeHistory.single().role)
        assertEquals(TradeMode.QUICK, dataA.tradeHistory.single().mode)
    }

    @Test
    fun `B missing wanted item, or having it only reserved or as DEBUG item, is rejected without changes`() {
        val dataA = playerA()
        val offerMissing = (TradeEngine.createQuickOffer(
            dataA, listOf("qa-1"), listOf(TradeWant("kn_glacier_23", 1)), t0, tradeId = "q-miss"
        ) as TradeResult.Success).value

        // B does not own kn_glacier_23
        val bEmpty = PlayerData(playerId = "b-empty")
        val missingRes = TradeEngine.acceptQuickOffer(bEmpty, offerMissing, t0 + 100L) as TradeResult.Error
        assertEquals(TradeError.ITEM_NOT_FOUND, missingRes.error)

        // B owns it only as DEBUG
        val bDebug = PlayerData(
            playerId = "b-dbg",
            instances = listOf(ItemInstance("dbg-k", "kn_glacier_23", t0, ItemSource.DEBUG))
        )
        val debugRes = TradeEngine.acceptQuickOffer(bDebug, offerMissing, t0 + 100L) as TradeResult.Error
        assertEquals(TradeError.DEBUG_ITEM_NOT_TRADEABLE, debugRes.error)

        // B owns it only reserved in another trade
        val bReserved = PlayerData(
            playerId = "b-res",
            instances = listOf(ItemInstance("res-k", "kn_glacier_23", t0, ItemSource.DAILY_CASE, reservedByTradeId = "other"))
        )
        val resErr = TradeEngine.acceptQuickOffer(bReserved, offerMissing, t0 + 100L) as TradeResult.Error
        assertEquals(TradeError.ITEM_ALREADY_RESERVED, resErr.error)
    }

    @Test
    fun `RECEIPT with wrong item, wrong quantity, or wrong prevHash is rejected`() {
        val dataA = playerA()
        val offerRes = TradeEngine.createQuickOffer(
            dataA, listOf("qa-1"), listOf(TradeWant("wk_crimson_20", 1)), t0, tradeId = "q-bad-rcpt"
        ) as TradeResult.Success
        val offer = offerRes.value
        val offerHash = TradeProtocol.messageHash(offer)

        val wrongItemReceipt = TradeMessage(
            type = TradeMessageType.RECEIPT,
            mode = TradeMode.QUICK,
            tradeId = offer.tradeId,
            senderId = "quick-b",
            initiatorItems = offer.initiatorItems,
            responderItems = listOf(TradeItemRef("b-x", "wk_drift_02")),
            createdAtEpochMs = t0 + 100L,
            expiresAtEpochMs = offer.expiresAtEpochMs,
            prevHash = offerHash
        )
        val wrongItemErr = TradeEngine.finalizeQuickAsInitiator(offerRes.updatedData, wrongItemReceipt, t0 + 200L) as TradeResult.Error
        assertEquals(TradeError.ITEM_MISMATCH, wrongItemErr.error)

        val wrongQtyReceipt = wrongItemReceipt.copy(
            responderItems = listOf(
                TradeItemRef("b-1", "wk_crimson_20"),
                TradeItemRef("b-2", "wk_crimson_20")
            )
        )
        val wrongQtyErr = TradeEngine.finalizeQuickAsInitiator(offerRes.updatedData, wrongQtyReceipt, t0 + 200L) as TradeResult.Error
        assertEquals(TradeError.ITEM_MISMATCH, wrongQtyErr.error)

        val wrongHashReceipt = wrongItemReceipt.copy(
            responderItems = listOf(TradeItemRef("b-1", "wk_crimson_20")),
            prevHash = "wrong-hash"
        )
        val wrongHashErr = TradeEngine.finalizeQuickAsInitiator(offerRes.updatedData, wrongHashReceipt, t0 + 200L) as TradeResult.Error
        assertEquals(TradeError.HASH_MISMATCH, wrongHashErr.error)
    }

    @Test
    fun `QUICK replay, tampered checksum, expiry, cancel, and duplicate instanceId are handled cleanly`() {
        var dataA = playerA()
        var dataB = playerB()

        val offerRes = TradeEngine.createQuickOffer(
            dataA, listOf("qa-1"), listOf(TradeWant("wk_crimson_20", 1)), t0, tradeId = "q-edge"
        ) as TradeResult.Success
        dataA = offerRes.updatedData
        val encodedOffer = dataA.openTrades.single().lastOutgoingPayload!!

        // Tampered checksum
        val bytes = Base64.getUrlDecoder().decode(encodedOffer)
        bytes[bytes.size - 1] = (bytes[bytes.size - 1].toInt() xor 0xFF).toByte()
        val tampered = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        assertEquals(
            TradeDecodeError.CHECKSUM_MISMATCH,
            (TradeProtocol.decode(tampered, t0 + 50L) as TradeDecodeResult.Error).error
        )

        // Expired decode & cleanupExpired
        assertEquals(
            TradeDecodeError.EXPIRED,
            (TradeProtocol.decode(encodedOffer, t0 + TradeProtocol.DEFAULT_EXPIRY_MS) as TradeDecodeResult.Error).error
        )
        val cleaned = TradeEngine.cleanupExpired(dataA, t0 + TradeProtocol.DEFAULT_EXPIRY_MS)
        assertTrue(cleaned.openTrades.isEmpty())
        assertNull(cleaned.instances.first { it.instanceId == "qa-1" }.reservedByTradeId)

        // Cancel before RECEIPT frees lock
        val canceled = (TradeEngine.cancelTrade(dataA, "q-edge") as TradeResult.Success).updatedData
        assertNull(canceled.instances.first { it.instanceId == "qa-1" }.reservedByTradeId)

        // Duplicate instanceId collision on B
        val bDup = playerB(ItemInstance("qa-1", "wk_slate_01", t0, ItemSource.IMPORT))
        val dupErr = TradeEngine.acceptQuickOffer(bDup, offerRes.value, t0 + 50L) as TradeResult.Error
        assertEquals(TradeError.DUPLICATE_INSTANCE_ID, dupErr.error)

        // Replay of OFFER on B & RECEIPT on A
        val receiptRes = TradeEngine.acceptQuickOffer(dataB, offerRes.value, t0 + 100L) as TradeResult.Success
        dataB = receiptRes.updatedData
        assertEquals(
            TradeError.ALREADY_PROCESSED,
            (TradeEngine.acceptQuickOffer(dataB, offerRes.value, t0 + 200L) as TradeResult.Error).error
        )

        val finA = TradeEngine.finalizeQuickAsInitiator(dataA, receiptRes.value, t0 + 300L) as TradeResult.Success
        dataA = finA.updatedData
        assertEquals(
            TradeError.ALREADY_PROCESSED,
            (TradeEngine.finalizeQuickAsInitiator(dataA, receiptRes.value, t0 + 400L) as TradeResult.Error).error
        )
    }

    @Test
    fun `5-vs-5 QUICK OFFER and RECEIPT stay under 1500 bytes and SimulatedTradePartner completes QUICK flow`() {
        val itemsA = ItemCatalog.ITEMS.take(5).map {
            TradeItemRef(UUID.randomUUID().toString(), it.id)
        }
        val wants5 = ItemCatalog.ITEMS.drop(5).take(5).map {
            TradeWant(it.id, 1)
        }
        val quickOffer = TradeMessage(
            type = TradeMessageType.OFFER,
            mode = TradeMode.QUICK,
            tradeId = UUID.randomUUID().toString(),
            senderId = UUID.randomUUID().toString(),
            initiatorItems = itemsA,
            wants = wants5,
            createdAtEpochMs = t0,
            expiresAtEpochMs = t0 + TradeProtocol.DEFAULT_EXPIRY_MS
        )
        val encodedOffer = TradeProtocol.encode(quickOffer)
        val offerBytes = encodedOffer.toByteArray(Charsets.UTF_8).size

        val quickReceipt = TradeMessage(
            type = TradeMessageType.RECEIPT,
            mode = TradeMode.QUICK,
            tradeId = quickOffer.tradeId,
            senderId = UUID.randomUUID().toString(),
            initiatorItems = itemsA,
            responderItems = wants5.map { TradeItemRef(UUID.randomUUID().toString(), it.itemId) },
            createdAtEpochMs = t0 + 1_000L,
            expiresAtEpochMs = quickOffer.expiresAtEpochMs,
            prevHash = TradeProtocol.messageHash(quickOffer)
        )
        val encodedReceipt = TradeProtocol.encode(quickReceipt)
        val receiptBytes = encodedReceipt.toByteArray(Charsets.UTF_8).size

        println("Measured 5v5 QUICK OFFER size: $offerBytes bytes")
        println("Measured 5v5 QUICK RECEIPT size: $receiptBytes bytes")
        assertTrue("Expected QUICK OFFER < 1500 bytes, got $offerBytes", offerBytes < 1500)
        assertTrue("Expected QUICK RECEIPT < 1500 bytes, got $receiptBytes", receiptBytes < 1500)

        // SimulatedTradePartner full 2-scan QUICK flow
        var dataA = playerA()
        var simB = SimulatedTradePartner.createInitialData(t0)
        val simOffer = TradeEngine.createQuickOffer(
            dataA, listOf("qa-1"), listOf(TradeWant("wk_crimson_20", 1)), t0, tradeId = "sim-quick-1"
        ) as TradeResult.Success
        dataA = simOffer.updatedData

        val (simB2, rcptPayload) = SimulatedTradePartner.respondToIncomingPayload(
            simB, dataA.openTrades.single().lastOutgoingPayload!!, t0 + 100L
        ).getOrThrow()
        assertEquals(1, simB2.tradeHistory.size)

        val routed = TradeUiLogic.routeDecodedPayload(dataA, rcptPayload, t0 + 200L)
        assertTrue(routed is TradeScreenRoute.ReviewQuickReceipt)
        val doneA = TradeEngine.finalizeQuickAsInitiator(
            dataA, (routed as TradeScreenRoute.ReviewQuickReceipt).receipt, t0 + 300L
        ) as TradeResult.Success
        assertEquals(1, doneA.updatedData.tradeHistory.size)
    }
}
