package com.monkee.iservplan

import com.monkee.iservplan.cases.InventorySortOrder
import com.monkee.iservplan.cases.InventoryTypeFilter
import com.monkee.iservplan.cases.ItemCatalog
import com.monkee.iservplan.cases.ItemInstance
import com.monkee.iservplan.cases.Rarity
import com.monkee.iservplan.cases.computeCollectionProgress
import com.monkee.iservplan.cases.groupAndFilterInventory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaseInventoryAndCollectionTest {

    @Test
    fun `groupAndFilterInventory groups by itemId and filters by type and duplicates`() {
        val instances = listOf(
            ItemInstance("i1", "wk_slate_01", 100L),
            ItemInstance("i2", "wk_slate_01", 200L),
            ItemInstance("i3", "kn_glacier_23", 300L),
            ItemInstance("i4", "st_buoy_03", 400L)
        )

        val all = groupAndFilterInventory(instances, InventoryTypeFilter.ALL, InventorySortOrder.RARITY)
        assertEquals(3, all.size)
        assertEquals("kn_glacier_23", all.first().item.id)
        assertEquals(2, all.first { it.item.id == "wk_slate_01" }.count)

        val knivesOnly = groupAndFilterInventory(instances, InventoryTypeFilter.KNIFE)
        assertEquals(1, knivesOnly.size)
        assertEquals("kn_glacier_23", knivesOnly[0].item.id)

        val dupsOnly = groupAndFilterInventory(instances, duplicatesOnly = true)
        assertEquals(1, dupsOnly.size)
        assertEquals("wk_slate_01", dupsOnly[0].item.id)
    }

    @Test
    fun `groupAndFilterInventory sorts alphabetically by weapon and skin name`() {
        val instances = listOf(
            ItemInstance("i1", "wk_slate_01", 100L),   // Vektor-9
            ItemInstance("i2", "wk_hull_04", 200L),    // Boreas-4
            ItemInstance("i3", "wk_drift_02", 300L)    // Kestrel-12
        )

        val sorted = groupAndFilterInventory(instances, sortOrder = InventorySortOrder.NAME)
        assertEquals(listOf("Boreas-4", "Kestrel-12", "Vektor-9"), sorted.map { it.item.weaponName })
    }

    @Test
    fun `computeCollectionProgress tracks overall, per-rarity, and complete collections`() {
        val coreItems = ItemCatalog.ITEMS.filter { it.collectionId == "surf_core" }
        // Own every item in surf_core (with a duplicate) to mark surf_core complete
        val instances = coreItems.mapIndexed { idx, item ->
            ItemInstance("c-$idx", item.id, 1000L + idx)
        } + ItemInstance("c-dup", coreItems.first().id, 2000L)

        val progress = computeCollectionProgress(instances)
        assertEquals(coreItems.size, progress.ownedUniqueCount)
        assertEquals(ItemCatalog.ITEMS.size, progress.totalCount)

        val coreEntry = progress.byCollection.first { it.collection.id == "surf_core" }
        assertTrue(coreEntry.isComplete)
        assertEquals(coreItems.size, coreEntry.ownedCount)

        val tideEntry = progress.byCollection.first { it.collection.id == "surf_tide" }
        assertFalse(tideEntry.isComplete)
        assertEquals(0, tideEntry.ownedCount)

        val (ownedConsumer, totalConsumer) = progress.byRarity.getValue(Rarity.CONSUMER)
        assertTrue(ownedConsumer > 0 && ownedConsumer <= totalConsumer)
    }
}
