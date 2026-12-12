package com.monkee.iservplan

import com.monkee.iservplan.cases.DailyClaim
import com.monkee.iservplan.cases.DailyClaimResult
import com.monkee.iservplan.cases.DropTable
import com.monkee.iservplan.cases.ItemCatalog
import com.monkee.iservplan.cases.PlayerData
import com.monkee.iservplan.cases.Rarity
import com.monkee.iservplan.cases.RouletteEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.abs

class CaseRouletteTest {

    @Test
    fun `roulette strip always places winner at target index and keeps offset inside card`() {
        val winner = ItemCatalog.findById("kn_glacier_23")!!
        val cardW = 112f
        val gap = 8f
        val pitch = cardW + gap

        repeat(50) { seed ->
            val plan = RouletteEngine.buildStrip(winner, Random(seed.toLong()))
            assertTrue(plan.strip.size in 40..60)
            assertEquals(RouletteEngine.DEFAULT_WINNER_INDEX, plan.winnerIndex)
            assertEquals(winner.id, plan.strip[plan.winnerIndex].id)
            assertTrue(abs(plan.stopOffsetFraction) <= RouletteEngine.MAX_STOP_OFFSET_FRACTION + 1e-6f)

            val targetPx = RouletteEngine.targetScrollPx(plan, cardW, gap)
            val cardLeft = plan.winnerIndex * pitch
            val cardRight = cardLeft + cardW
            assertTrue("targetPx=$targetPx must be strictly inside [$cardLeft, $cardRight]", targetPx > cardLeft && targetPx < cardRight)
        }
    }

    @Test
    fun `roulette filler items follow real DropTable weights`() {
        val table = DropTable()
        val winner = ItemCatalog.ITEMS.first()
        val counts = HashMap<Rarity, Int>()
        var totalFillers = 0
        val rng = Random(1234L)

        repeat(400) {
            val plan = RouletteEngine.buildStrip(winner, rng, dropTable = table)
            plan.strip.forEachIndexed { idx, item ->
                if (idx != plan.winnerIndex) {
                    counts[item.rarity] = (counts[item.rarity] ?: 0) + 1
                    totalFillers++
                }
            }
        }

        val expectedPct = table.rarityPercentages()
        Rarity.entries.forEach { rarity ->
            val actualPct = ((counts[rarity] ?: 0) * 100.0) / totalFillers
            val targetPct = expectedPct.getValue(rarity)
            val tolerance = if (targetPct >= 5.0) 1.5 else 0.6
            assertEquals("Filler $rarity actual=$actualPct expected=$targetPct", targetPct, actualPct, tolerance)
        }
    }

    @Test
    fun `expectedTickCount matches exact number of card boundaries passed`() {
        val winner = ItemCatalog.ITEMS.first()
        val plan = RouletteEngine.buildStrip(winner, Random(7L))
        val cardW = 112f
        val gap = 8f
        val startPx = RouletteEngine.startScrollPx(cardW, gap)
        val targetPx = RouletteEngine.targetScrollPx(plan, cardW, gap)

        val ticks = RouletteEngine.expectedTickCount(startPx, targetPx, cardW, gap)
        assertEquals(RouletteEngine.DEFAULT_WINNER_INDEX - RouletteEngine.DEFAULT_START_INDEX, ticks)
    }

    @Test
    fun `forcedRarity applies only in debug ignoreCooldown path and never in normal claim`() {
        val t0 = 1_796_600_000_000L
        val debugClaim = DailyClaim.claim(
            nowEpochMs = t0,
            data = PlayerData(playerId = "p1"),
            random = Random(99L),
            ignoreCooldown = true,
            forcedRarity = Rarity.SPECIAL
        ) as DailyClaimResult.Success
        assertEquals(Rarity.SPECIAL, debugClaim.awardedItem.rarity)

        // With ignoreCooldown = false, forcedRarity is ignored (seed 1L picks CONSUMER, not SPECIAL)
        val normalClaim = DailyClaim.claim(
            nowEpochMs = t0,
            data = PlayerData(playerId = "p1"),
            random = Random(1L),
            ignoreCooldown = false,
            forcedRarity = Rarity.SPECIAL
        ) as DailyClaimResult.Success
        assertTrue(normalClaim.awardedItem.rarity != Rarity.SPECIAL)
    }
}
