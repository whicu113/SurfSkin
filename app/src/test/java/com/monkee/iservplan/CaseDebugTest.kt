package com.monkee.iservplan

import com.monkee.iservplan.cases.DailyClaim
import com.monkee.iservplan.cases.DailyClaimResult
import com.monkee.iservplan.cases.ItemInstance
import com.monkee.iservplan.cases.ItemSource
import com.monkee.iservplan.cases.PlayerData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class CaseDebugTest {

    @Test
    fun `ignoreCooldown grants debug item despite active 24h lock`() {
        val t0 = 1_796_600_000_000L
        val first = DailyClaim.claim(t0, PlayerData(playerId = "p1"), Random(1L)) as DailyClaimResult.Success

        // 10 seconds later: normal claim is locked, ignoreCooldown succeeds with ItemSource.DEBUG
        val debugRes = DailyClaim.claim(
            nowEpochMs = t0 + 10_000L,
            data = first.updatedData,
            random = Random(2L),
            ignoreCooldown = true
        )
        assertTrue(debugRes is DailyClaimResult.Success)
        val success = debugRes as DailyClaimResult.Success
        assertEquals(ItemSource.DEBUG, success.awardedInstance.source)
        assertEquals(2, success.updatedData.instances.size)
    }

    @Test
    fun `ignoreCooldown leaves lastDailyClaimEpochMs unchanged`() {
        val t0 = 1_796_600_000_000L
        val first = DailyClaim.claim(t0, PlayerData(playerId = "p1"), Random(1L)) as DailyClaimResult.Success

        val debugRes = DailyClaim.claim(
            nowEpochMs = t0 + 60_000L,
            data = first.updatedData,
            random = Random(3L),
            ignoreCooldown = true
        ) as DailyClaimResult.Success

        assertEquals(t0, debugRes.updatedData.lastDailyClaimEpochMs)
    }

    @Test
    fun `deleteDebugItems removes debug instances and preserves normal items`() {
        val normal = ItemInstance("norm-1", "wk_slate_01", 100L, ItemSource.DAILY_CASE)
        val debug1 = ItemInstance("dbg-1", "wk_drift_02", 200L, ItemSource.DEBUG)
        val debug2 = ItemInstance("dbg-2", "kn_glacier_23", 300L, ItemSource.DEBUG)

        val data = PlayerData(
            playerId = "p1",
            instances = listOf(normal, debug1, debug2),
            pendingReveal = "dbg-2"
        )

        val cleaned = DailyClaim.deleteDebugItems(data)
        assertEquals(listOf(normal), cleaned.instances)
        assertEquals(null, cleaned.pendingReveal)
    }
}
