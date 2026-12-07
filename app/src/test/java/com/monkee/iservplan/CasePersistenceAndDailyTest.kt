package com.monkee.iservplan

import com.monkee.iservplan.cases.ClaimLockReason
import com.monkee.iservplan.cases.DailyClaim
import com.monkee.iservplan.cases.DailyClaimResult
import com.monkee.iservplan.cases.ItemInstance
import com.monkee.iservplan.cases.ItemSource
import com.monkee.iservplan.cases.LockerBackup
import com.monkee.iservplan.cases.LockerParseResult
import com.monkee.iservplan.cases.PlayerData
import com.monkee.iservplan.cases.PlayerDataSerializer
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
        assertEquals(1, data.schemaVersion)
        assertEquals("legacy-player", data.playerId)
        assertEquals(1796500000000L, data.lastDailyClaimEpochMs)
        assertEquals(1, data.instances.size)
        assertEquals("inst-legacy-1", data.instances[0].instanceId)
        assertEquals("wk_slate_01", data.instances[0].itemId)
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
}
