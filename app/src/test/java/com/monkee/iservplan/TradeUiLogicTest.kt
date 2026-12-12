package com.monkee.iservplan

import com.monkee.iservplan.cases.ItemInstance
import com.monkee.iservplan.cases.ItemSource
import com.monkee.iservplan.cases.ItemTradeability
import com.monkee.iservplan.cases.PlayerData
import com.monkee.iservplan.cases.SimulatedTradePartner
import com.monkee.iservplan.cases.TradeDecodeError
import com.monkee.iservplan.cases.TradeEngine
import com.monkee.iservplan.cases.TradeError
import com.monkee.iservplan.cases.TradeProtocol
import com.monkee.iservplan.cases.TradeResult
import com.monkee.iservplan.cases.TradeScreenRoute
import com.monkee.iservplan.cases.TradeUiLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TradeUiLogicTest {

    private val t0 = 1_796_600_000_000L

    @Test
    fun `evaluateItemTradeAvailability distinguishes tradeable, debug-only, reserved, and missing`() {
        val instances = listOf(
            ItemInstance("i1", "wk_slate_01", t0, ItemSource.DAILY_CASE, reservedByTradeId = null),
            ItemInstance("i2", "wk_cobalt_09", t0, ItemSource.DEBUG, reservedByTradeId = null),
            ItemInstance("i3", "wk_crimson_20", t0, ItemSource.DAILY_CASE, reservedByTradeId = "t-1")
        )

        val ok = TradeUiLogic.evaluateItemTradeAvailability(instances, "wk_slate_01")
        assertEquals(ItemTradeability.TRADEABLE, ok.status)
        assertNull(ok.disabledReason)

        val dbg = TradeUiLogic.evaluateItemTradeAvailability(instances, "wk_cobalt_09")
        assertEquals(ItemTradeability.TRADEABLE, dbg.status)
        assertNull(dbg.disabledReason)

        val res = TradeUiLogic.evaluateItemTradeAvailability(instances, "wk_crimson_20")
        assertEquals(ItemTradeability.ALL_RESERVED, res.status)
        assertNotNull(res.disabledReason)

        val missing = TradeUiLogic.evaluateItemTradeAvailability(instances, "kn_glacier_23")
        assertEquals(ItemTradeability.NOT_OWNED, missing.status)
        assertNotNull(missing.disabledReason)
    }

    @Test
    fun `groupTradeableInventory includes debug items, excludes reserved items, and enforces max 5 selection`() {
        val instances = (1..7).map { idx ->
            ItemInstance("inst-$idx", "wk_slate_01", t0 + idx, ItemSource.DAILY_CASE)
        } + listOf(
            ItemInstance("dbg-1", "wk_drift_02", t0, ItemSource.DEBUG),
            ItemInstance("res-1", "wk_cobalt_09", t0, ItemSource.DAILY_CASE, reservedByTradeId = "open-1")
        )

        val groups = TradeUiLogic.groupTradeableInventory(instances)
        assertEquals(2, groups.size)
        val slateGroup = groups.first { it.item.id == "wk_slate_01" }
        assertEquals(7, slateGroup.count)
        assertTrue(groups.any { it.item.id == "wk_drift_02" })

        var selected = emptyList<String>()
        repeat(7) {
            selected = TradeUiLogic.addOneInstanceOfItem(selected, slateGroup.availableInstanceIds)
        }
        assertEquals(TradeProtocol.MAX_ITEMS_PER_SIDE, selected.size)

        selected = TradeUiLogic.removeOneInstanceOfItem(selected, slateGroup.availableInstanceIds)
        assertEquals(TradeProtocol.MAX_ITEMS_PER_SIDE - 1, selected.size)
    }

    @Test
    fun `every TradeDecodeError and TradeError maps to non-blank German message`() {
        TradeDecodeError.entries.forEach { err ->
            assertTrue(TradeUiLogic.decodeErrorMessage(err).isNotBlank())
        }
        TradeError.entries.forEach { err ->
            assertTrue(TradeUiLogic.tradeErrorMessage(err).isNotBlank())
        }
    }

    @Test
    fun `routeDecodedPayload routes full simulated 5-step flow and stores re-displayable payloads`() {
        var dataA = PlayerData(
            playerId = "player-a",
            instances = listOf(ItemInstance("a-1", "wk_slate_01", t0, ItemSource.DAILY_CASE))
        )
        var simB = SimulatedTradePartner.createInitialData(t0)

        // Step 1: A creates OFFER -> openTrade stores lastOutgoingPayload
        val offerRes = TradeEngine.createOffer(dataA, listOf("a-1"), t0, tradeId = "sim-trade-1") as TradeResult.Success
        dataA = offerRes.updatedData
        val offerPayload = dataA.openTrades.single().lastOutgoingPayload!!
        assertEquals(TradeProtocol.encode(offerRes.value), offerPayload)

        // Step 2: Sim B responds with COUNTER
        val (simB2, counterPayload) = SimulatedTradePartner.respondToIncomingPayload(simB, offerPayload, t0 + 1_000L).getOrThrow()
        simB = simB2

        // Step 3: A routes COUNTER -> ReviewCounter, confirms ACCEPT
        val routeCounter = TradeUiLogic.routeDecodedPayload(dataA, counterPayload, t0 + 2_000L)
        assertTrue(routeCounter is TradeScreenRoute.ReviewCounter)
        val acceptRes = TradeEngine.acceptCounterOffer(dataA, (routeCounter as TradeScreenRoute.ReviewCounter).counter, t0 + 3_000L) as TradeResult.Success
        dataA = acceptRes.updatedData
        val acceptPayload = dataA.openTrades.single().lastOutgoingPayload!!
        assertEquals(TradeProtocol.encode(acceptRes.value), acceptPayload)

        // Step 4: Sim B finalizes and produces RECEIPT
        val (simB3, receiptPayload) = SimulatedTradePartner.respondToIncomingPayload(simB, acceptPayload, t0 + 4_000L).getOrThrow()
        simB = simB3
        assertNotNull(simB.tradeHistory.single().receiptPayload)

        // Step 5: A routes RECEIPT -> ReviewReceipt, finalizes
        val routeReceipt = TradeUiLogic.routeDecodedPayload(dataA, receiptPayload, t0 + 5_000L)
        assertTrue(routeReceipt is TradeScreenRoute.ReviewReceipt)
        val finishRes = TradeEngine.finalizeAsInitiator(dataA, (routeReceipt as TradeScreenRoute.ReviewReceipt).receipt, t0 + 6_000L) as TradeResult.Success
        dataA = finishRes.updatedData
        assertTrue(dataA.openTrades.isEmpty())
        assertEquals(1, dataA.tradeHistory.size)

        // Re-scanning RECEIPT routes to InvalidTrade (Already processed)
        val replayRoute = TradeUiLogic.routeDecodedPayload(dataA, receiptPayload, t0 + 7_000L)
        assertTrue(replayRoute is TradeScreenRoute.InvalidTrade)
    }

    @Test
    fun `routeDecodedPayload routes expired payload to ExpiredTrade and corrupt payload to InvalidTrade`() {
        val dataA = PlayerData(playerId = "player-a")
        val offer = TradeEngine.createOffer(
            PlayerData(playerId = "player-b", instances = listOf(ItemInstance("b-1", "wk_slate_01", t0))),
            listOf("b-1"),
            t0
        ) as TradeResult.Success
        val payload = TradeProtocol.encode(offer.value)

        val expired = TradeUiLogic.routeDecodedPayload(dataA, payload, t0 + TradeProtocol.DEFAULT_EXPIRY_MS)
        assertTrue(expired is TradeScreenRoute.ExpiredTrade)

        val invalid = TradeUiLogic.routeDecodedPayload(dataA, "not-a-valid-qr", t0 + 1_000L)
        assertTrue(invalid is TradeScreenRoute.InvalidTrade)
    }
}
