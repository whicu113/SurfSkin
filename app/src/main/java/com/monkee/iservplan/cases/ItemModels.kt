package com.monkee.iservplan.cases

import java.util.UUID

/**
 * Seven rarity tiers for SurfSkin collectibles.
 * [colorKey] maps to UI rarity colors; [defaultDisplayName] can be overridden via config.
 */
enum class Rarity(
    val colorKey: String,
    val defaultDisplayName: String
) {
    CONSUMER("rarity_consumer", "Basis"),
    INDUSTRIAL("rarity_industrial", "Standard"),
    MIL_SPEC("rarity_mil_spec", "Taktisch"),
    RESTRICTED("rarity_restricted", "Limitiert"),
    CLASSIFIED("rarity_classified", "Klassifiziert"),
    COVERT("rarity_covert", "Verdeckt"),
    SPECIAL("rarity_special", "Außergewöhnlich");

    fun displayName(overrides: Map<Rarity, String> = emptyMap()): String {
        return overrides[this]?.takeIf { it.isNotBlank() } ?: defaultDisplayName
    }
}

enum class ItemType(val displayName: String) {
    WEAPON("Waffe"),
    KNIFE("Messer"),
    GLOVES("Handschuhe"),
    STICKER("Sticker")
}

data class CollectionDef(
    val id: String,
    val displayName: String,
    val description: String
)

data class ItemDef(
    val id: String,
    val weaponName: String,
    val skinName: String,
    val rarity: Rarity,
    val type: ItemType,
    val description: String,
    val collectionId: String,
    val artKey: String
) {
    val fullName: String
        get() = "$weaponName | $skinName"
}

enum class ItemSource {
    DAILY_CASE,
    TRADE,
    IMPORT,
    // Hinweis für spätere Trade-Prüfung: Items mit ItemSource.DEBUG sind nicht handelbar.
    DEBUG
}

data class ItemInstance(
    val instanceId: String,
    val itemId: String,
    val acquiredAtEpochMs: Long,
    val source: ItemSource = ItemSource.DAILY_CASE,
    val reservedByTradeId: String? = null
) {
    companion object {
        fun create(
            itemId: String,
            acquiredAtEpochMs: Long = System.currentTimeMillis(),
            source: ItemSource = ItemSource.DAILY_CASE
        ): ItemInstance = ItemInstance(
            instanceId = UUID.randomUUID().toString(),
            itemId = itemId,
            acquiredAtEpochMs = acquiredAtEpochMs,
            source = source
        )
    }
}
