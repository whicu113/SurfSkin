package com.monkee.iservplan.cases

import java.util.Random
import kotlin.math.floor

/**
 * Sound event hook interface for Case Opening and Inventory interactions.
 * [NoOpCaseSoundEvents] is kept for unit tests and Compose previews.
 */
interface CaseSoundEvents {
    fun onButtonClick()
    fun onChestOpen()
    fun onChestMechanical()
    fun onRouletteStart()
    fun onTick(speedNormalized: Float)
    fun onStop()
    fun onReveal(rarity: Rarity)
    fun onItemHover()
    fun stopAll()
}

object NoOpCaseSoundEvents : CaseSoundEvents {
    override fun onButtonClick() {}
    override fun onChestOpen() {}
    override fun onChestMechanical() {}
    override fun onRouletteStart() {}
    override fun onTick(speedNormalized: Float) {}
    override fun onStop() {}
    override fun onReveal(rarity: Rarity) {}
    override fun onItemHover() {}
    override fun stopAll() {}
}

data class RoulettePlan(
    val strip: List<ItemDef>,
    val winnerIndex: Int,
    /**
     * Normalized horizontal landing offset within the winner card in [-MAX_STOP_OFFSET, +MAX_STOP_OFFSET],
     * strictly inside the card (never on the edge ±0.5f).
     */
    val stopOffsetFraction: Float
) {
    val winner: ItemDef get() = strip[winnerIndex]
}

/**
 * Pure-Kotlin roulette strip builder, stop-offset math, and marker-tick calculation.
 */
object RouletteEngine {

    const val DEFAULT_STRIP_SIZE = 56
    const val DEFAULT_WINNER_INDEX = 48
    const val DEFAULT_START_INDEX = 2
    const val MAX_STOP_OFFSET_FRACTION = 0.28f

    /**
     * Builds a deterministic roulette strip of [stripSize] cards (40..60),
     * placing the pre-determined [winner] at [winnerIndex] and filling all other slots
     * using the real [dropTable] weights so odds are represented honestly.
     */
    fun buildStrip(
        winner: ItemDef,
        random: Random,
        dropTable: DropTable = DropTable(),
        catalog: List<ItemDef> = ItemCatalog.ITEMS,
        stripSize: Int = DEFAULT_STRIP_SIZE,
        winnerIndex: Int = DEFAULT_WINNER_INDEX
    ): RoulettePlan {
        require(stripSize in 40..60) { "stripSize must be between 40 and 60." }
        require(winnerIndex in 10 until stripSize - 2) { "winnerIndex out of range." }
        require(catalog.isNotEmpty()) { "Catalog must not be empty." }

        val strip = ArrayList<ItemDef>(stripSize)
        for (i in 0 until stripSize) {
            if (i == winnerIndex) {
                strip.add(winner)
            } else {
                strip.add(dropTable.pickItem(random, catalog))
            }
        }
        val offset = ((random.nextFloat() * 2f) - 1f) * MAX_STOP_OFFSET_FRACTION
        return RoulettePlan(
            strip = strip,
            winnerIndex = winnerIndex,
            stopOffsetFraction = offset.coerceIn(-MAX_STOP_OFFSET_FRACTION, MAX_STOP_OFFSET_FRACTION)
        )
    }

    fun startScrollPx(
        cardWidthPx: Float,
        cardSpacingPx: Float,
        startIndex: Int = DEFAULT_START_INDEX
    ): Float {
        val pitch = cardWidthPx + cardSpacingPx
        return startIndex * pitch + cardWidthPx * 0.5f
    }

    fun targetScrollPx(
        plan: RoulettePlan,
        cardWidthPx: Float,
        cardSpacingPx: Float
    ): Float {
        val pitch = cardWidthPx + cardSpacingPx
        val cardCenter = plan.winnerIndex * pitch + cardWidthPx * 0.5f
        return cardCenter + plan.stopOffsetFraction * cardWidthPx
    }

    /**
     * Returns the slot index currently under the center marker for [scrollOffsetPx].
     * Crossing into a higher index corresponds to one card boundary passing the marker (1 tick).
     */
    fun slotIndexAtScroll(
        scrollOffsetPx: Float,
        cardWidthPx: Float,
        cardSpacingPx: Float
    ): Int {
        val pitch = cardWidthPx + cardSpacingPx
        if (pitch <= 0f) return 0
        return floor(scrollOffsetPx / pitch).toInt()
    }

    /**
     * Computes how many tick crossings occur between [startScrollPx] and [targetScrollPx].
     */
    fun expectedTickCount(
        startScrollPx: Float,
        targetScrollPx: Float,
        cardWidthPx: Float,
        cardSpacingPx: Float
    ): Int {
        val startSlot = slotIndexAtScroll(startScrollPx, cardWidthPx, cardSpacingPx)
        val endSlot = slotIndexAtScroll(targetScrollPx, cardWidthPx, cardSpacingPx)
        return (endSlot - startSlot).coerceAtLeast(0)
    }

    /**
     * Duration in milliseconds for the roulette spin based on rarity (rarer items build slightly more tension).
     */
    fun spinDurationMs(rarity: Rarity): Int = when (rarity) {
        Rarity.CONSUMER, Rarity.INDUSTRIAL, Rarity.MIL_SPEC -> 4200
        Rarity.RESTRICTED, Rarity.CLASSIFIED -> 4800
        Rarity.COVERT -> 5400
        Rarity.SPECIAL -> 6200
    }
}
