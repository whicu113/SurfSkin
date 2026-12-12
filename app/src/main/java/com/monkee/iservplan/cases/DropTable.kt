package com.monkee.iservplan.cases

import java.util.Random

/**
 * Central, configurable drop-weight table for Daily Case rolls.
 * Accepts an injected [Random] (pass [java.security.SecureRandom] in production,
 * or a seeded [Random] in deterministic JVM unit tests).
 */
class DropTable(
    val weights: Map<Rarity, Double> = DEFAULT_WEIGHTS
) {
    init {
        require(weights.isNotEmpty()) { "DropTable weights must not be empty." }
        weights.forEach { (rarity, w) ->
            require(w >= 0.0 && w.isFinite()) { "Invalid weight $w for $rarity." }
        }
        require(totalWeight() > 0.0) { "Total drop weight must be > 0." }
    }

    fun totalWeight(): Double = weights.values.sum()

    /**
     * Returns normalized percentages (0.0..100.0) per rarity for transparency UI.
     */
    fun rarityPercentages(): Map<Rarity, Double> {
        val total = totalWeight()
        return Rarity.entries.associateWith { rarity ->
            ((weights[rarity] ?: 0.0) / total) * 100.0
        }
    }

    fun pickRarity(random: Random): Rarity {
        val total = totalWeight()
        var roll = random.nextDouble() * total
        for (rarity in Rarity.entries) {
            val w = weights[rarity] ?: 0.0
            if (w <= 0.0) continue
            roll -= w
            if (roll < 0.0) return rarity
        }
        return weights.entries.last { it.value > 0.0 }.key
    }

    fun pickItem(
        random: Random,
        catalog: List<ItemDef> = ItemCatalog.ITEMS
    ): ItemDef {
        require(catalog.isNotEmpty()) { "Catalog must not be empty." }
        val targetRarity = pickRarity(random)
        val pool = catalog.filter { it.rarity == targetRarity }
        val effectivePool = pool.ifEmpty { catalog }
        return effectivePool[random.nextInt(effectivePool.size)]
    }

    companion object {
        val DEFAULT_WEIGHTS: Map<Rarity, Double> = mapOf(
            Rarity.CONSUMER to 40.0,
            Rarity.INDUSTRIAL to 28.0,
            Rarity.MIL_SPEC to 17.0,
            Rarity.RESTRICTED to 9.0,
            Rarity.CLASSIFIED to 4.0,
            Rarity.COVERT to 1.5,
            Rarity.SPECIAL to 0.5
        )
    }
}
