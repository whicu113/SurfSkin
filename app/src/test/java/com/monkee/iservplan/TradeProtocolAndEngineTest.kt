package com.monkee.iservplan

import com.monkee.iservplan.cases.ItemCatalog
import com.monkee.iservplan.cases.ItemInstance
import com.monkee.iservplan.cases.ItemSource
import com.monkee.iservplan.cases.OpenTradeStatus
import com.monkee.iservplan.cases.PlayerData
import com.monkee.iservplan.cases.TradeDecodeError
import com.monkee.iservplan.cases.TradeDecodeResult
import com.monkee.iservplan.cases.TradeEngine
import com.monkee.iservplan.cases.TradeError
import com.monkee.iservplan.cases.TradeItemRef
import com.monkee.iservplan.cases.TradeMessage
import com.monkee.iservplan.cases.TradeMessageType
import com.monkee.iservplan.cases.TradeProtocol
import com.monkee.iservplan.cases.TradeResult
import com.monkee.iservplan.cases.TradeRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64
import java.util.UUID

class TradeProtocolAndEngineTest {

    private val t0 = 1_796_600_000_000L

    private fun playerA(vararg extra: ItemInstance): PlayerData = PlayerData(
        playerId = "player-a",
        instances = listOf(
            ItemInstance("a-inst-1", "wk_slate_01", t0 - 10_000L, ItemSource.DAILY_CASE),
            ItemInstance("a-inst-2", "wk_cobalt_09", t0 - 5_000L, ItemSource.DAILY_CASE)
        ) + extra
    )

    private fun playerB(vararg extra: ItemInstance): PlayerData = PlayerData(
        playerId = "player-b",
        instances = listOf(
            ItemInstance("b-inst-1", "wk_crimson_20", t0 - 8_000L, ItemSource.DAILY_CASE),
            ItemInstance("b-inst-2", "kn_glacier_23", t0 - 4_000L, ItemSource.DAILY_CASE)
        ) + extra
    )

    @Test
    fun `full 5-step QR trade swaps items with original instanceIds and records history`() {
        var dataA = playerA()
        var dataB = playerB()

        // Step 1: A creates OFFER
        val offerRes = TradeEngine.createOffer(
            data = dataA,
            offeredInstanceIds = listOf("a-inst-1"),
            nowEpochMs = t0,
            tradeId = "trade-full-1"
        ) as TradeResult.Success
        dataA = offerRes.updatedData
        assertEquals("trade-full-1", dataA.instances.first { it.instanceId == "a-inst-1" }.reservedByTradeId)
        assertNull(dataA.instances.first { it.instanceId == "a-inst-2" }.reservedByTradeId)
        assertEquals(OpenTradeStatus.OFFER_SENT, dataA.openTrades.single().status)

        val qrOffer = TradeProtocol.encode(offerRes.value)

        // Step 2: B decodes OFFER and creates COUNTER
        val decodedOffer = TradeProtocol.decode(qrOffer, t0 + 1_000L) as TradeDecodeResult.Success
        val counterRes = TradeEngine.createCounterOffer(
            data = dataB,
            offer = decodedOffer.message,
            counterInstanceIds = listOf("b-inst-1"),
            nowEpochMs = t0 + 2_000L
        ) as TradeResult.Success
        dataB = counterRes.updatedData
        assertEquals("trade-full-1", dataB.instances.first { it.instanceId == "b-inst-1" }.reservedByTradeId)
        assertEquals(OpenTradeStatus.COUNTER_SENT, dataB.openTrades.single().status)

        val qrCounter = TradeProtocol.encode(counterRes.value)

        // Step 3: A decodes COUNTER and creates ACCEPT (A items stay locked, nothing deleted yet)
        val decodedCounter = TradeProtocol.decode(qrCounter, t0 + 3_000L) as TradeDecodeResult.Success
        val acceptRes = TradeEngine.acceptCounterOffer(
            data = dataA,
            counter = decodedCounter.message,
            nowEpochMs = t0 + 4_000L
        ) as TradeResult.Success
        dataA = acceptRes.updatedData
        assertEquals(2, dataA.instances.size)
        assertEquals("trade-full-1", dataA.instances.first { it.instanceId == "a-inst-1" }.reservedByTradeId)
        assertEquals(OpenTradeStatus.ACCEPT_SENT, dataA.openTrades.single().status)

        val qrAccept = TradeProtocol.encode(acceptRes.value)

        // Step 4: B decodes ACCEPT, applies swap immediately, creates RECEIPT
        val decodedAccept = TradeProtocol.decode(qrAccept, t0 + 5_000L) as TradeDecodeResult.Success
        val receiptRes = TradeEngine.finalizeAsResponder(
            data = dataB,
            accept = decodedAccept.message,
            nowEpochMs = t0 + 6_000L
        ) as TradeResult.Success
        dataB = receiptRes.updatedData
        assertTrue(dataB.openTrades.isEmpty())
        assertTrue("trade-full-1" in dataB.processedTradeIds)
        assertTrue(dataB.instances.none { it.instanceId == "b-inst-1" })
        val bReceived = dataB.instances.first { it.instanceId == "a-inst-1" }
        assertEquals("wk_slate_01", bReceived.itemId)
        assertEquals(ItemSource.TRADE, bReceived.source)
        assertNull(bReceived.reservedByTradeId)
        assertEquals(1, dataB.tradeHistory.size)
        assertEquals(TradeRole.RESPONDER, dataB.tradeHistory.single().role)

        val qrReceipt = TradeProtocol.encode(receiptRes.value)

        // Step 5: A decodes RECEIPT and applies swap locally
        val decodedReceipt = TradeProtocol.decode(qrReceipt, t0 + 7_000L) as TradeDecodeResult.Success
        val finishRes = TradeEngine.finalizeAsInitiator(
            data = dataA,
            receipt = decodedReceipt.message,
            nowEpochMs = t0 + 8_000L
        ) as TradeResult.Success
        dataA = finishRes.updatedData
        assertTrue(dataA.openTrades.isEmpty())
        assertTrue("trade-full-1" in dataA.processedTradeIds)
        assertTrue(dataA.instances.none { it.instanceId == "a-inst-1" })
        val aReceived = dataA.instances.first { it.instanceId == "b-inst-1" }
        assertEquals("wk_crimson_20", aReceived.itemId)
        assertEquals(ItemSource.TRADE, aReceived.source)
        assertNull(aReceived.reservedByTradeId)
        assertEquals(1, dataA.tradeHistory.size)
        assertEquals(TradeRole.INITIATOR, dataA.tradeHistory.single().role)
    }

    @Test
    fun `cancelTrade releases reservations and prevents later finalization`() {
        val dataA = playerA()
        val offerRes = TradeEngine.createOffer(dataA, listOf("a-inst-1"), t0, tradeId = "trade-cancel") as TradeResult.Success
        val lockedA = offerRes.updatedData
        assertEquals("trade-cancel", lockedA.instances.first { it.instanceId == "a-inst-1" }.reservedByTradeId)

        val cancelRes = TradeEngine.cancelTrade(lockedA, "trade-cancel") as TradeResult.Success
        val unlockedA = cancelRes.updatedData
        assertNull(unlockedA.instances.first { it.instanceId == "a-inst-1" }.reservedByTradeId)
        assertTrue(unlockedA.openTrades.isEmpty())

        // Subsequent cancel fails cleanly
        val secondCancel = TradeEngine.cancelTrade(unlockedA, "trade-cancel") as TradeResult.Error
        assertEquals(TradeError.TRADE_NOT_FOUND, secondCancel.error)
    }

    @Test
    fun `expired offer fails decode and cleanupExpired releases locks`() {
        val dataA = playerA()
        val offerRes = TradeEngine.createOffer(dataA, listOf("a-inst-1"), t0, tradeId = "trade-exp") as TradeResult.Success
        val lockedA = offerRes.updatedData
        val encodedOffer = TradeProtocol.encode(offerRes.value)

        val expiredTime = t0 + TradeProtocol.DEFAULT_EXPIRY_MS
        val decoded = TradeProtocol.decode(encodedOffer, expiredTime) as TradeDecodeResult.Error
        assertEquals(TradeDecodeError.EXPIRED, decoded.error)

        // Before expiry, cleanup keeps trade & lock
        val beforeCleanup = TradeEngine.cleanupExpired(lockedA, expiredTime - 1L)
        assertEquals(1, beforeCleanup.openTrades.size)
        assertEquals("trade-exp", beforeCleanup.instances.first { it.instanceId == "a-inst-1" }.reservedByTradeId)

        // At/after expiry, cleanup removes openTrade and releases lock
        val afterCleanup = TradeEngine.cleanupExpired(lockedA, expiredTime)
        assertTrue(afterCleanup.openTrades.isEmpty())
        assertNull(afterCleanup.instances.first { it.instanceId == "a-inst-1" }.reservedByTradeId)
    }

    @Test
    fun `replaying same ACCEPT or RECEIPT QR twice is rejected`() {
        var dataA = playerA()
        var dataB = playerB()

        val offerRes = TradeEngine.createOffer(dataA, listOf("a-inst-1"), t0, tradeId = "trade-replay") as TradeResult.Success
        dataA = offerRes.updatedData
        val counterRes = TradeEngine.createCounterOffer(dataB, offerRes.value, listOf("b-inst-1"), t0 + 100L) as TradeResult.Success
        dataB = counterRes.updatedData
        val acceptRes = TradeEngine.acceptCounterOffer(dataA, counterRes.value, t0 + 200L) as TradeResult.Success
        dataA = acceptRes.updatedData
        val receiptRes = TradeEngine.finalizeAsResponder(dataB, acceptRes.value, t0 + 300L) as TradeResult.Success
        dataB = receiptRes.updatedData
        val finishRes = TradeEngine.finalizeAsInitiator(dataA, receiptRes.value, t0 + 400L) as TradeResult.Success
        dataA = finishRes.updatedData

        val replayB = TradeEngine.finalizeAsResponder(dataB, acceptRes.value, t0 + 500L) as TradeResult.Error
        assertEquals(TradeError.ALREADY_PROCESSED, replayB.error)

        val replayA = TradeEngine.finalizeAsInitiator(dataA, receiptRes.value, t0 + 500L) as TradeResult.Error
        assertEquals(TradeError.ALREADY_PROCESSED, replayA.error)
    }

    @Test
    fun `tampered checksum and oversized QR payload are rejected`() {
        val msg = TradeMessage(
            type = TradeMessageType.OFFER,
            tradeId = "trade-cs",
            senderId = "player-a",
            initiatorItems = listOf(TradeItemRef("a-inst-1", "wk_slate_01")),
            createdAtEpochMs = t0,
            expiresAtEpochMs = t0 + TradeProtocol.DEFAULT_EXPIRY_MS
        )
        val encoded = TradeProtocol.encode(msg)

        // Corrupt last byte in wire payload
        val bytes = Base64.getUrlDecoder().decode(encoded)
        bytes[bytes.size - 1] = (bytes[bytes.size - 1].toInt() xor 0xFF).toByte()
        val tampered = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

        val csErr = TradeProtocol.decode(tampered, t0 + 100L) as TradeDecodeResult.Error
        assertEquals(TradeDecodeError.CHECKSUM_MISMATCH, csErr.error)

        val sizeErr = TradeProtocol.decode(encoded, t0 + 100L, maxEncodedBytes = 16) as TradeDecodeResult.Error
        assertEquals(TradeDecodeError.TOO_LARGE, sizeErr.error)
    }

    @Test
    fun `decode rejects unsupported version, unknown type, unknown itemId, duplicate instanceId, and invalid fields`() {
        val validItem = """[{"i":"inst-1","d":"wk_slate_01"}]"""
        val ca = t0
        val ea = t0 + 60_000L

        val wrongVersion = TradeProtocol.encodeJsonString(
            """{"v":99,"t":"OFFER","tid":"t1","sid":"p1","it":$validItem,"ca":$ca,"ea":$ea}"""
        )
        assertEquals(
            TradeDecodeError.UNSUPPORTED_VERSION,
            (TradeProtocol.decode(wrongVersion, t0 + 1L) as TradeDecodeResult.Error).error
        )

        val unknownType = TradeProtocol.encodeJsonString(
            """{"v":1,"t":"GIFT","tid":"t1","sid":"p1","it":$validItem,"ca":$ca,"ea":$ea}"""
        )
        assertEquals(
            TradeDecodeError.UNKNOWN_TYPE,
            (TradeProtocol.decode(unknownType, t0 + 1L) as TradeDecodeResult.Error).error
        )

        val unknownItem = TradeProtocol.encodeJsonString(
            """{"v":1,"t":"OFFER","tid":"t1","sid":"p1","it":[{"i":"inst-1","d":"does_not_exist"}],"ca":$ca,"ea":$ea}"""
        )
        assertEquals(
            TradeDecodeError.UNKNOWN_ITEM,
            (TradeProtocol.decode(unknownItem, t0 + 1L) as TradeDecodeResult.Error).error
        )

        val dupInstance = TradeProtocol.encodeJsonString(
            """{"v":1,"t":"OFFER","tid":"t1","sid":"p1","it":[{"i":"same","d":"wk_slate_01"},{"i":"same","d":"wk_cobalt_09"}],"ca":$ca,"ea":$ea}"""
        )
        assertEquals(
            TradeDecodeError.DUPLICATE_INSTANCE_ID,
            (TradeProtocol.decode(dupInstance, t0 + 1L) as TradeDecodeResult.Error).error
        )

        val missingPrevHashCounter = TradeProtocol.encodeJsonString(
            """{"v":1,"t":"COUNTER","tid":"t1","sid":"p1","it":$validItem,"cit":[{"i":"inst-2","d":"wk_cobalt_09"}],"ca":$ca,"ea":$ea}"""
        )
        assertEquals(
            TradeDecodeError.INVALID_FIELDS,
            (TradeProtocol.decode(missingPrevHashCounter, t0 + 1L) as TradeDecodeResult.Error).error
        )
    }

    @Test
    fun `missing local item and already reserved item are rejected, while debug items are tradeable`() {
        val debugInst = ItemInstance("dbg-1", "kn_glacier_23", t0, ItemSource.DEBUG)
        val dataA = playerA(debugInst)

        // Missing item
        val missingRes = TradeEngine.createOffer(dataA, listOf("non-existent"), t0) as TradeResult.Error
        assertEquals(TradeError.ITEM_NOT_FOUND, missingRes.error)

        // Debug item is tradeable
        val debugOffer = TradeEngine.createOffer(dataA, listOf("dbg-1"), t0, tradeId = "t-dbg")
        assertTrue(debugOffer is TradeResult.Success)
        val debugOfferSuccess = debugOffer as TradeResult.Success

        // Same instance cannot be locked in two open trades
        val firstOffer = TradeEngine.createOffer(debugOfferSuccess.updatedData, listOf("a-inst-1"), t0, tradeId = "t-one") as TradeResult.Success
        val secondOffer = TradeEngine.createOffer(firstOffer.updatedData, listOf("a-inst-1"), t0 + 10L, tradeId = "t-two") as TradeResult.Error
        assertEquals(TradeError.ITEM_ALREADY_RESERVED, secondOffer.error)

        // Debug item also tradeable on counter-offer side
        val dataBWithDebug = playerB(ItemInstance("b-dbg", "wk_drift_02", t0, ItemSource.DEBUG))
        val counterDebugRes = TradeEngine.createCounterOffer(
            data = dataBWithDebug,
            offer = debugOfferSuccess.value,
            counterInstanceIds = listOf("b-dbg"),
            nowEpochMs = t0 + 20L
        )
        assertTrue(counterDebugRes is TradeResult.Success)
    }

    @Test
    fun `duplicate instanceId already owned locally is rejected on receive`() {
        val dataA = playerA()
        val offerRes = TradeEngine.createOffer(dataA, listOf("a-inst-1"), t0, tradeId = "trade-dup-local") as TradeResult.Success

        // B already happens to have an instance with id "a-inst-1"
        val dataBWithCollision = playerB(ItemInstance("a-inst-1", "wk_slate_01", t0 - 100L, ItemSource.IMPORT))
        val err = TradeEngine.createCounterOffer(
            data = dataBWithCollision,
            offer = offerRes.value,
            counterInstanceIds = listOf("b-inst-1"),
            nowEpochMs = t0 + 50L
        ) as TradeResult.Error
        assertEquals(TradeError.DUPLICATE_INSTANCE_ID, err.error)
    }

    @Test
    fun `counter offer with wrong prevHash is rejected`() {
        val dataA = playerA()
        val dataB = playerB()
        val offerRes = TradeEngine.createOffer(dataA, listOf("a-inst-1"), t0, tradeId = "trade-hash") as TradeResult.Success
        val counterRes = TradeEngine.createCounterOffer(dataB, offerRes.value, listOf("b-inst-1"), t0 + 100L) as TradeResult.Success
        val forgedCounter = counterRes.value.copy(prevHash = "tampered-hash")

        val err = TradeEngine.acceptCounterOffer(offerRes.updatedData, forgedCounter, t0 + 200L) as TradeResult.Error
        assertEquals(TradeError.HASH_MISMATCH, err.error)
    }

    @Test
    fun `5-vs-5 message with full UUIDv4s stays well below 1500 bytes`() {
        val itemsA = ItemCatalog.ITEMS.take(5).map {
            TradeItemRef(instanceId = UUID.randomUUID().toString(), itemId = it.id)
        }
        val itemsB = ItemCatalog.ITEMS.drop(5).take(5).map {
            TradeItemRef(instanceId = UUID.randomUUID().toString(), itemId = it.id)
        }
        val offerForHash = TradeMessage(
            type = TradeMessageType.OFFER,
            tradeId = UUID.randomUUID().toString(),
            senderId = UUID.randomUUID().toString(),
            initiatorItems = itemsA,
            createdAtEpochMs = t0,
            expiresAtEpochMs = t0 + TradeProtocol.DEFAULT_EXPIRY_MS
        )
        val fiveVsFive = TradeMessage(
            type = TradeMessageType.COUNTER,
            tradeId = offerForHash.tradeId,
            senderId = UUID.randomUUID().toString(),
            initiatorItems = itemsA,
            responderItems = itemsB,
            createdAtEpochMs = t0 + 1_000L,
            expiresAtEpochMs = offerForHash.expiresAtEpochMs,
            prevHash = TradeProtocol.messageHash(offerForHash)
        )
        val encoded = TradeProtocol.encode(fiveVsFive)
        val byteLen = encoded.toByteArray(Charsets.UTF_8).size
        println("Measured 5v5 QR payload size: $byteLen bytes")
        assertTrue("Expected 5v5 encoded payload < 1500 bytes, got $byteLen", byteLen < 1500)

        val decoded = TradeProtocol.decode(encoded, t0 + 2_000L) as TradeDecodeResult.Success
        assertEquals(fiveVsFive, decoded.message)
    }
}
