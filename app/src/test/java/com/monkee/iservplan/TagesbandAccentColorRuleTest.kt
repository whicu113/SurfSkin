package com.monkee.iservplan

import com.monkee.iservplan.ui.components.tagesbandAccentIndicesForKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import kotlin.random.Random

class TagesbandAccentColorRuleTest {

    @Test
    fun adjacentEntriesNeverShareColor_forSizes2To200() {
        val rng = Random(42)
        val pool = listOf("Mathe", "Deutsch", "Physik", "Englisch", "Informatik", "Frau Müller", "Herr Schneider", "Sekretariat", "Klasse 12a", "A")
        for (size in 2..200) {
            val keys = List(size) {
                when (rng.nextInt(4)) {
                    0 -> "same-key" // worst case: all identical
                    1 -> pool[rng.nextInt(pool.size)]
                    2 -> "item_${rng.nextInt(3)}"
                    else -> "unique_$it"
                }
            }
            val result = tagesbandAccentIndicesForKeys(keys, paletteSize = 7)
            assertEquals("Size mismatch for n=$size", size, result.size)
            for (i in 0 until result.size - 1) {
                assertNotEquals("Adjacent collision at $i for n=$size", result[i], result[i + 1])
            }
            // Deterministic check
            assertEquals(result, tagesbandAccentIndicesForKeys(keys, paletteSize = 7))
        }
    }

    @Test
    fun allIdenticalKeys_stillNoAdjacentCollisions() {
        val keys = List(50) { "identical" }
        val result = tagesbandAccentIndicesForKeys(keys, paletteSize = 7)
        for (i in 0 until result.size - 1) {
            assertNotEquals("Collision at $i", result[i], result[i + 1])
        }
    }

    @Test
    fun emptyAndSingleItemListsHandledCleanly() {
        assertEquals(emptyList<Int>(), tagesbandAccentIndicesForKeys(emptyList(), paletteSize = 7))
        assertEquals(1, tagesbandAccentIndicesForKeys(listOf("only"), paletteSize = 7).size)
    }

    @Test
    fun twoColorPalette_alternatesWithoutCollisions() {
        val keys = List(20) { "k${it % 3}" }
        val result = tagesbandAccentIndicesForKeys(keys, paletteSize = 2)
        for (i in 0 until result.size - 1) {
            assertNotEquals("2-color collision at $i", result[i], result[i + 1])
        }
    }
}
