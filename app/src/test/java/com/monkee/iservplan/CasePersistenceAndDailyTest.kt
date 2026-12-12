package com.monkee.iservplan

import com.monkee.iservplan.cases.ClaimLockReason
import com.monkee.iservplan.cases.DailyClaim
import com.monkee.iservplan.cases.DailyClaimResult
import com.monkee.iservplan.cases.ItemInstance
import com.monkee.iservplan.cases.ItemSource
import com.monkee.iservplan.cases.LockerBackup
import com.monkee.iservplan.cases.LockerParseResult
import com.monkee.iservplan.cases.OpenTrade
import com.monkee.iservplan.cases.OpenTradeStatus
import com.monkee.iservplan.cases.PlayerData
import com.monkee.iservplan.cases.PlayerDataSerializer
import com.monkee.iservplan.cases.TradeHistoryRecord
import com.monkee.iservplan.cases.TradeItemRef
import com.monkee.iservplan.cases.TradeRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class CasePersistenceAndDailyTest {

    @Test
    fun `daily claim is locked before 24h and unlocked at exactly 24h`() {
        val t0 = 1_796_600_000_000L
        val first = DailyClaim.claim(t0, PlayerData(playerId = "p1"), Random(1L))
        assertTrue(first is DailyClaimResult.Success)
        val afterFirst = (first as DailyClaimResult.Success).updatedData

        // 1 ms before 24h -> still locked
        val almost = DailyClaim.claim(t0 + DailyClaim.COOLDOWN_MS - 1L, afterFirst, Random(2L))
        assertTrue(almost is DailyClaimResult.Locked)
        val locked = almost as DailyClaimResult.Locked
        assertEquals(ClaimLockReason.COOLDOWN, locked.reason)
        assertEquals(1L, locked.remainingMs)
        assertEquals(t0 + DailyClaim.COOLDOWN_MS, locked.lockedUntilEpochMs)

        // Exactly 24h -> unlocked
        val exact = DailyClaim.claim(t0 + DailyClaim.COOLDOWN_MS, afterFirst, Random(3L))
        assertTrue(exact is DailyClaimResult.Success)
        assertEquals(2, (exact as DailyClaimResult.Success).updatedData.instances.size)
    }

    @Test
    fun `clock rollback returns locked and does not grant extra claim`() {
        val t0 = 1_796_600_000_000L
        val first = DailyClaim.claim(t0, PlayerData(playerId = "p1"), Random(1L)) as DailyClaimResult.Success

        // Clock moved backwards by 2 hours
        val rollback = DailyClaim.claim(t0 - 7_200_000L, first.updatedData, Random(2L))
        assertTrue(rollback is DailyClaimResult.Locked)
        assertEquals(ClaimLockReason.CLOCK_ROLLBACK, (rollback as DailyClaimResult.Locked).reason)
    }

    @Test
    fun `double call at same timestamp returns locked the second time`() {
        val t0 = 1_796_600_000_000L
        val first = DailyClaim.claim(t0, PlayerData(playerId = "p1"), Random(7L)) as DailyClaimResult.Success
        val second = DailyClaim.claim(t0, first.updatedData, Random(8L))
        assertTrue(second is DailyClaimResult.Locked)
        assertEquals(DailyClaim.COOLDOWN_MS, (second as DailyClaimResult.Locked).remainingMs)
    }

    @Test
    fun `pendingReveal is set on claim and cleared afterwards`() {
        val t0 = 1_796_600_000_000L
        val res = DailyClaim.claim(t0, PlayerData(playerId = "p1"), Random(9L)) as DailyClaimResult.Success
        assertEquals(res.awardedInstance.instanceId, res.updatedData.pendingReveal)

        val cleared = DailyClaim.clearPendingReveal(res.updatedData)
        assertNull(cleared.pendingReveal)
        assertEquals(1, cleared.instances.size)
    }

    @Test
    fun `fake v0 payload migrates cleanly to v1`() {
        val v0Json = """
            {
              "schemaVersion": 0,
              "playerId": "legacy-player",
              "lastClaimMs": 1796500000000,
              "items": [
                {
                  "instanceId": "inst-legacy-1",
                  "id": "wk_slate_01",
                  "acquiredAt": 1796500000000
                }
              ]
            }
        """.trimIndent()

        val parsed = PlayerDataSerializer.fromJson(v0Json)
        assertTrue(parsed is LockerParseResult.Success)
        val data = (parsed as LockerParseResult.Success).data
        assertEquals(PlayerData.CURRENT_SCHEMA_VERSION, data.schemaVersion)
        assertEquals("legacy-player", data.playerId)
        assertEquals(1796500000000L, data.lastDailyClaimEpochMs)
        assertEquals(1, data.instances.size)
        assertEquals("inst-legacy-1", data.instances[0].instanceId)
        assertEquals("wk_slate_01", data.instances[0].itemId)
        assertNull(data.instances[0].reservedByTradeId)
    }

    @Test
    fun `v1 payload migrates cleanly to v2 preserving existing locker data`() {
        val v1Json = """
            {
              "schemaVersion": 1,
              "playerId": "v1-player",
              "lastDailyClaimEpochMs": 1796550000000,
              "pendingReveal": "inst-1",
              "instances": [
                {
                  "instanceId": "inst-1",
                  "itemId": "wk_cobalt_09",
                  "acquiredAtEpochMs": 1796550000000,
                  "source": "DAILY_CASE"
                },
                {
                  "instanceId": "inst-2",
                  "itemId": "kn_glacier_23",
                  "acquiredAtEpochMs": 1796560000000,
                  "source": "TRADE"
                }
              ],
              "openingHistory": [
                {
                  "instanceId": "inst-1",
                  "itemId": "wk_cobalt_09",
                  "rarity": "MIL_SPEC",
                  "openedAtEpochMs": 1796550000000,
                  "source": "DAILY_CASE"
                }
              ]
            }
        """.trimIndent()

        val parsed = PlayerDataSerializer.fromJson(v1Json)
        assertTrue(parsed is LockerParseResult.Success)
        val data = (parsed as LockerParseResult.Success).data
        assertEquals(PlayerData.CURRENT_SCHEMA_VERSION, data.schemaVersion)
        assertEquals("v1-player", data.playerId)
        assertEquals(1796550000000L, data.lastDailyClaimEpochMs)
        assertEquals("inst-1", data.pendingReveal)
        assertEquals(2, data.instances.size)
        assertNull(data.instances[0].reservedByTradeId)
        assertNull(data.instances[1].reservedByTradeId)
        assertEquals(ItemSource.TRADE, data.instances[1].source)
        assertEquals(1, data.openingHistory.size)
        assertTrue(data.openTrades.isEmpty())
        assertTrue(data.processedTradeIds.isEmpty())
        assertTrue(data.tradeHistory.isEmpty())
    }

    @Test
    fun `corrupt and oversized json are rejected`() {
        assertTrue(PlayerDataSerializer.fromJson("{not-valid-json") is LockerParseResult.Error)
        assertTrue(PlayerDataSerializer.fromJson("") is LockerParseResult.Error)

        val futureVersion = """{"schemaVersion":99,"playerId":"p1","instances":[]}"""
        assertTrue(PlayerDataSerializer.fromJson(futureVersion) is LockerParseResult.Error)

        val oversized = """{"schemaVersion":1,"playerId":"p1","instances":[]}"""
        assertTrue(PlayerDataSerializer.fromJson(oversized, maxBytes = 10) is LockerParseResult.Error)
    }

    @Test
    fun `duplicate instanceIds are rejected and unknown itemIds do not crash`() {
        val dupJson = """
            {
              "schemaVersion": 1,
              "playerId": "p1",
              "instances": [
                {"instanceId": "dup-1", "itemId": "wk_slate_01", "acquiredAtEpochMs": 100},
                {"instanceId": "dup-1", "itemId": "wk_drift_02", "acquiredAtEpochMs": 200}
              ]
            }
        """.trimIndent()
        assertTrue(PlayerDataSerializer.fromJson(dupJson) is LockerParseResult.Error)

        val unknownItemJson = """
            {
              "schemaVersion": 1,
              "playerId": "p1",
              "instances": [
                {"instanceId": "u-1", "itemId": "future_item_999", "acquiredAtEpochMs": 100}
              ]
            }
        """.trimIndent()
        val res = PlayerDataSerializer.fromJson(unknownItemJson)
        assertTrue(res is LockerParseResult.Success)
        assertEquals("future_item_999", (res as LockerParseResult.Success).data.instances[0].itemId)
    }

    @Test
    fun `export then import round-trip preserves full locker state`() {
        val t0 = 1_796_600_000_000L
        val claim = DailyClaim.claim(t0, PlayerData(playerId = "roundtrip-player"), Random(123L)) as DailyClaimResult.Success
        val original = claim.updatedData.copy(
            instances = claim.updatedData.instances + ItemInstance(
                instanceId = "extra-inst-2",
                itemId = "kn_glacier_23",
                acquiredAtEpochMs = t0 + 1000L,
                source = ItemSource.TRADE
            )
        )

        val exported = LockerBackup.exportJson(original)
        val imported = LockerBackup.importJson(exported)
        assertTrue(imported is LockerParseResult.Success)
        val restored = (imported as LockerParseResult.Success).data
        assertNotNull(restored)
        assertEquals(original, restored)
    }

    @Test
    fun `schema v2 round-trip preserves trade reservations, openTrades, processedTradeIds, and tradeHistory`() {
        val t0 = 1_796_600_000_000L
        val tooManyIds = (1..(PlayerData.MAX_PROCESSED_TRADE_IDS + 25)).map { "done-$it" }.toSet()
        val data = PlayerData(
            playerId = "trader-v2",
            instances = listOf(
                ItemInstance("inst-a", "wk_slate_01", t0, ItemSource.DAILY_CASE, reservedByTradeId = "open-1")
            ),
            openTrades = listOf(
                OpenTrade(
                    tradeId = "open-1",
                    role = TradeRole.INITIATOR,
                    status = OpenTradeStatus.OFFER_SENT,
                    partnerId = null,
                    initiatorItems = listOf(TradeItemRef("inst-a", "wk_slate_01")),
                    responderItems = emptyList(),
                    createdAtEpochMs = t0,
                    expiresAtEpochMs = t0 + 900_000L,
                    lastMessageHash = "hash-123"
                )
            ),
            processedTradeIds = tooManyIds,
            tradeHistory = listOf(
                TradeHistoryRecord(
                    tradeId = "done-525",
                    partnerId = "partner-b",
                    role = TradeRole.RESPONDER,
                    givenItems = listOf(TradeItemRef("old-1", "wk_drift_02")),
                    receivedItems = listOf(TradeItemRef("new-1", "wk_cobalt_09")),
                    completedAtEpochMs = t0 - 5000L
                )
            )
        )

        val json = PlayerDataSerializer.toJson(data)
        val parsed = PlayerDataSerializer.fromJson(json)
        assertTrue(parsed is LockerParseResult.Success)
        val restored = (parsed as LockerParseResult.Success).data
        assertEquals("open-1", restored.instances[0].reservedByTradeId)
        assertEquals(data.openTrades, restored.openTrades)
        assertEquals(PlayerData.MAX_PROCESSED_TRADE_IDS, restored.processedTradeIds.size)
        assertTrue("done-525" in restored.processedTradeIds)
        assertTrue("done-1" !in restored.processedTradeIds)
        assertEquals(data.tradeHistory, restored.tradeHistory)
    }

    @Test
    fun `v2 payload migrates cleanly to v3 preserving openTrades, processedTradeIds, and tradeHistory`() {
        val v2Json = """
            {
              "schemaVersion": 2,
              "playerId": "v2-trader",
              "lastDailyClaimEpochMs": 1796600000000,
              "pendingReveal": null,
              "instances": [
                {
                  "instanceId": "inst-locked",
                  "itemId": "wk_slate_01",
                  "acquiredAtEpochMs": 1796590000000,
                  "source": "DAILY_CASE",
                  "reservedByTradeId": "open-v2-1"
                }
              ],
              "openingHistory": [],
              "openTrades": [
                {
                  "tradeId": "open-v2-1",
                  "role": "INITIATOR",
                  "status": "OFFER_SENT",
                  "partnerId": null,
                  "initiatorItems": [{"instanceId": "inst-locked", "itemId": "wk_slate_01"}],
                  "responderItems": [],
                  "createdAtEpochMs": 1796600000000,
                  "expiresAtEpochMs": 1796600900000,
                  "lastMessageHash": "abc123"
                }
              ],
              "processedTradeIds": ["old-trade-9"],
              "tradeHistory": [
                {
                  "tradeId": "old-trade-9",
                  "partnerId": "friend-1",
                  "role": "RESPONDER",
                  "givenItems": [{"instanceId": "g-1", "itemId": "wk_drift_02"}],
                  "receivedItems": [{"instanceId": "r-1", "itemId": "wk_cobalt_09"}],
                  "completedAtEpochMs": 1796580000000
                }
              ]
            }
        """.trimIndent()

        val parsed = PlayerDataSerializer.fromJson(v2Json)
        assertTrue(parsed is LockerParseResult.Success)
        val data = (parsed as LockerParseResult.Success).data
        assertEquals(PlayerData.CURRENT_SCHEMA_VERSION, data.schemaVersion)
        assertEquals("open-v2-1", data.instances.single().reservedByTradeId)
        assertEquals(1, data.openTrades.size)
        assertNull(data.openTrades.single().lastOutgoingPayload)
        assertEquals(setOf("old-trade-9"), data.processedTradeIds)
        assertEquals(1, data.tradeHistory.size)
        assertNull(data.tradeHistory.single().receiptPayload)
    }

    @Test
    fun `v3 payload migrates cleanly to v4 preserving openTrades, tradeHistory, and adding mode and wants`() {
        val v3Json = """
            {
              "schemaVersion": 3,
              "playerId": "v3-trader",
              "lastDailyClaimEpochMs": 1796600000000,
              "pendingReveal": null,
              "instances": [
                {
                  "instanceId": "inst-3",
                  "itemId": "wk_slate_01",
                  "acquiredAtEpochMs": 1796590000000,
                  "source": "DAILY_CASE",
                  "reservedByTradeId": "open-v3-1"
                }
              ],
              "openingHistory": [],
              "openTrades": [
                {
                  "tradeId": "open-v3-1",
                  "role": "INITIATOR",
                  "status": "OFFER_SENT",
                  "partnerId": null,
                  "initiatorItems": [{"instanceId": "inst-3", "itemId": "wk_slate_01"}],
                  "responderItems": [],
                  "createdAtEpochMs": 1796600000000,
                  "expiresAtEpochMs": 1796600900000,
                  "lastMessageHash": "hash-v3",
                  "lastOutgoingPayload": "payload-v3"
                }
              ],
              "processedTradeIds": ["done-v3"],
              "tradeHistory": [
                {
                  "tradeId": "done-v3",
                  "partnerId": "partner-3",
                  "role": "RESPONDER",
                  "givenItems": [{"instanceId": "g-3", "itemId": "wk_drift_02"}],
                  "receivedItems": [{"instanceId": "r-3", "itemId": "wk_cobalt_09"}],
                  "completedAtEpochMs": 1796580000000,
                  "receiptPayload": "rcpt-v3"
                }
              ]
            }
        """.trimIndent()

        val parsed = PlayerDataSerializer.fromJson(v3Json)
        assertTrue(parsed is LockerParseResult.Success)
        val data = (parsed as LockerParseResult.Success).data
        assertEquals(4, data.schemaVersion)
        assertEquals(1, data.openTrades.size)
        assertEquals("payload-v3", data.openTrades.single().lastOutgoingPayload)
        assertEquals(com.monkee.iservplan.cases.TradeMode.SECURE, data.openTrades.single().mode)
        assertTrue(data.openTrades.single().wants.isEmpty())
        assertEquals(1, data.tradeHistory.size)
        assertEquals("rcpt-v3", data.tradeHistory.single().receiptPayload)
        assertEquals(com.monkee.iservplan.cases.TradeMode.SECURE, data.tradeHistory.single().mode)
        assertTrue(data.tradeHistory.single().wants.isEmpty())
    }
}
