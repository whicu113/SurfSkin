package com.monkee.iservplan

import com.monkee.iservplan.cases.DropTable
import com.monkee.iservplan.cases.ItemCatalog
import com.monkee.iservplan.cases.ItemInstance
import com.monkee.iservplan.cases.ItemSource
import com.monkee.iservplan.cases.ItemType
import com.monkee.iservplan.cases.Rarity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class CaseItemSystemTest {

    @Test
    fun `catalog item ids are unique and all fields are non-blank`() {
        val items = ItemCatalog.ITEMS
        assertTrue(items.size >= 24)
        val ids = items.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        items.forEach { item ->
            assertTrue(item.id.isNotBlank())
            assertTrue(item.weaponName.isNotBlank())
            assertTrue(item.skinName.isNotBlank())
            assertTrue(item.description.isNotBlank())
            assertTrue(item.artKey.isNotBlank())
        }
    }

    @Test
    fun `every rarity and item type has at least one item`() {
        val presentRarities = ItemCatalog.ITEMS.map { it.rarity }.toSet()
        assertEquals(Rarity.entries.toSet(), presentRarities)

        val presentTypes = ItemCatalog.ITEMS.map { it.type }.toSet()
        assertEquals(ItemType.entries.toSet(), presentTypes)
    }

    @Test
    fun `all collectionIds in catalog are valid`() {
        assertTrue(ItemCatalog.COLLECTIONS.isNotEmpty())
        ItemCatalog.ITEMS.forEach { item ->
            assertTrue(
                "Invalid collectionId '${item.collectionId}' for item '${item.id}'",
                ItemCatalog.isValidCollection(item.collectionId)
            )
        }
    }

    @Test
    fun `rarity supports colorKey and configurable display names`() {
        assertEquals(7, Rarity.entries.size)
        Rarity.entries.forEach { r ->
            assertTrue(r.colorKey.isNotBlank())
            assertTrue(r.defaultDisplayName.isNotBlank())
        }
        val custom = Rarity.SPECIAL.displayName(mapOf(Rarity.SPECIAL to "Mythisch"))
        assertEquals("Mythisch", custom)
        assertEquals(Rarity.COVERT.defaultDisplayName, Rarity.COVERT.displayName(mapOf(Rarity.SPECIAL to "Mythisch")))
    }

    @Test
    fun `default drop table weights and percentages sum to 100 percent`() {
        val table = DropTable()
        assertEquals(100.0, table.totalWeight(), 1e-6)
        val percentages = table.rarityPercentages()
        assertEquals(Rarity.entries.toSet(), percentages.keys)
        assertEquals(100.0, percentages.values.sum(), 1e-6)
    }

    @Test
    fun `seeded drop distribution matches configured weights over many draws`() {
        val table = DropTable()
        val random = Random(42L)
        val draws = 20_000
        val counts = HashMap<Rarity, Int>()

        repeat(draws) {
            val item = table.pickItem(random)
            counts[item.rarity] = (counts[item.rarity] ?: 0) + 1
        }

        val expectedPct = table.rarityPercentages()
        Rarity.entries.forEach { rarity ->
            val actualPct = ((counts[rarity] ?: 0) * 100.0) / draws
            val targetPct = expectedPct.getValue(rarity)
            val tolerance = if (targetPct >= 5.0) 1.5 else 0.5
            assertEquals(
                "Rarity $rarity actual=$actualPct% expected=$targetPct%",
                targetPct,
                actualPct,
                tolerance
            )
        }
    }

    @Test
    fun `generated ItemInstance ids do not collide`() {
        val count = 1_000
        val instances = (1..count).map { idx ->
            ItemInstance.create(
                itemId = ItemCatalog.ITEMS[idx % ItemCatalog.ITEMS.size].id,
                acquiredAtEpochMs = 1_700_000_000_000L + idx,
                source = ItemSource.DAILY_CASE
            )
        }
        val uniqueIds = instances.map { it.instanceId }.toSet()
        assertEquals(count, uniqueIds.size)
    }
}
