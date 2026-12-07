package com.monkee.iservplan.cases

enum class InventoryTypeFilter(val label: String) {
    ALL("Alle"),
    WEAPON("Waffen"),
    KNIFE("Messer"),
    GLOVES("Handschuhe"),
    STICKER("Sticker")
}

enum class InventorySortOrder(val label: String) {
    RARITY("Seltenheit"),
    NAME("Name")
}

data class OwnedItemGroup(
    val item: ItemDef,
    val count: Int,
    val latestAcquiredAtMs: Long
)

data class CollectionProgressEntry(
    val collection: CollectionDef,
    val ownedCount: Int,
    val totalCount: Int
) {
    val isComplete: Boolean get() = totalCount > 0 && ownedCount >= totalCount
}

data class CollectionProgress(
    val ownedUniqueCount: Int,
    val totalCount: Int,
    val byRarity: Map<Rarity, Pair<Int, Int>>,
    val byCollection: List<CollectionProgressEntry>
)

/**
 * Pure-Kotlin grouping, filtering, and sorting for owned inventory instances.
 */
fun groupAndFilterInventory(
    instances: List<ItemInstance>,
    typeFilter: InventoryTypeFilter = InventoryTypeFilter.ALL,
    sortOrder: InventorySortOrder = InventorySortOrder.RARITY,
    duplicatesOnly: Boolean = false,
    catalog: List<ItemDef> = ItemCatalog.ITEMS
): List<OwnedItemGroup> {
    val catalogById = catalog.associateBy { it.id }
    val grouped = instances
        .groupBy { it.itemId }
        .mapNotNull { (itemId, list) ->
            val def = catalogById[itemId] ?: return@mapNotNull null
            val latest = list.maxOfOrNull { it.acquiredAtEpochMs } ?: 0L
            OwnedItemGroup(item = def, count = list.size, latestAcquiredAtMs = latest)
        }
        .filter { group ->
            when (typeFilter) {
                InventoryTypeFilter.ALL -> true
                InventoryTypeFilter.WEAPON -> group.item.type == ItemType.WEAPON
                InventoryTypeFilter.KNIFE -> group.item.type == ItemType.KNIFE
                InventoryTypeFilter.GLOVES -> group.item.type == ItemType.GLOVES
                InventoryTypeFilter.STICKER -> group.item.type == ItemType.STICKER
            }
        }
        .filter { group -> !duplicatesOnly || group.count > 1 }

    return when (sortOrder) {
        InventorySortOrder.RARITY -> grouped.sortedWith(
            compareByDescending<OwnedItemGroup> { it.item.rarity.ordinal }
                .thenBy { it.item.weaponName.lowercase() }
                .thenBy { it.item.skinName.lowercase() }
        )
        InventorySortOrder.NAME -> grouped.sortedWith(
            compareBy<OwnedItemGroup> { it.item.weaponName.lowercase() }
                .thenBy { it.item.skinName.lowercase() }
        )
    }
}

/**
 * Pure-Kotlin collection progress across all items, rarities, and collections.
 */
fun computeCollectionProgress(
    instances: List<ItemInstance>,
    catalog: List<ItemDef> = ItemCatalog.ITEMS,
    collections: List<CollectionDef> = ItemCatalog.COLLECTIONS
): CollectionProgress {
    val ownedItemIds = instances.map { it.itemId }.toSet()
    val ownedUniqueCount = catalog.count { it.id in ownedItemIds }

    val byRarity = Rarity.entries.associateWith { rarity ->
        val itemsOfRarity = catalog.filter { it.rarity == rarity }
        val owned = itemsOfRarity.count { it.id in ownedItemIds }
        owned to itemsOfRarity.size
    }

    val byCollection = collections.map { col ->
        val itemsInCol = catalog.filter { it.collectionId == col.id }
        val owned = itemsInCol.count { it.id in ownedItemIds }
        CollectionProgressEntry(
            collection = col,
            ownedCount = owned,
            totalCount = itemsInCol.size
        )
    }

    return CollectionProgress(
        ownedUniqueCount = ownedUniqueCount,
        totalCount = catalog.size,
        byRarity = byRarity,
        byCollection = byCollection
    )
}
