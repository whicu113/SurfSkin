package com.monkee.iservplan.printing

import com.monkee.iservplan.printing.core.PrinterProfileFamilyGrouper
import com.monkee.iservplan.printing.iserv.GroupingStatus
import com.monkee.iservplan.printing.iserv.IservPrintParser
import org.junit.Assert.*
import org.junit.Test

class PrinterProfileFamilyGrouperTest {

    private fun loadFixtureProfiles() =
        IservPrintParser.parseProfilesFixtureJson(
            javaClass.classLoader!!.getResourceAsStream("iserv_print/profiles.json")!!
                .bufferedReader().use { it.readText() }
        ).profiles

    @Test
    fun `groups the 24 fixture profiles into exactly 6 suggested families and 11 single profiles`() {
        val profiles = loadFixtureProfiles()
        val groups = PrinterProfileFamilyGrouper.group(profiles)

        val families = groups.filter { it.status == GroupingStatus.SUGGESTED_PROFILE_FAMILY }
        val singles = groups.filter { it.status == GroupingStatus.UNRESOLVED }

        assertEquals(6, families.size)
        assertEquals(11, singles.size)
        assertEquals(24, groups.sumOf { it.profiles.size })

        // Verify exact family compositions by placeholder order
        val familyMembers = families.associate { f ->
            f.displayName to f.profiles.map { it.runtimeValue }
        }
        assertEquals(listOf("PROFILE_06", "PROFILE_07"), familyMembers["Canon LZ Links"])
        assertEquals(listOf("PROFILE_08", "PROFILE_09", "PROFILE_10"), familyMembers["Canon LZ Rechts"])
        assertEquals(listOf("PROFILE_11", "PROFILE_12"), familyMembers["HP LJPro400 LZ"])
        assertEquals(listOf("PROFILE_13", "PROFILE_14"), familyMembers["HP P2055dn LZ"])
        assertEquals(listOf("PROFILE_15", "PROFILE_16"), familyMembers["OKI 650 LZ"])
        assertEquals(listOf("PROFILE_19", "PROFILE_20"), familyMembers["HP P2055dn Ch"])

        // No automatically derived family may ever be labeled as verified device
        assertTrue(groups.none { it.status == GroupingStatus.VERIFIED_DEVICE })
    }

    @Test
    fun `keeps 3 Oki AirPrint entries and cross-room Brother printers strictly separate`() {
        val profiles = loadFixtureProfiles()
        val groups = PrinterProfileFamilyGrouper.group(profiles)
        val singles = groups.filter { it.status == GroupingStatus.UNRESOLVED }
            .flatMap { it.profiles }
            .map { it.runtimeValue }
            .toSet()

        assertTrue(singles.containsAll(listOf("PROFILE_21", "PROFILE_22", "PROFILE_23")))
        assertTrue(singles.containsAll(listOf("PROFILE_01", "PROFILE_02", "PROFILE_03", "PROFILE_04", "PROFILE_05", "PROFILE_18")))
        assertTrue(singles.contains("PROFILE_17"))
        assertTrue(singles.contains("PROFILE_24"))
    }

    @Test
    fun `user confirmation upgrades a group without losing any profile`() {
        val profiles = loadFixtureProfiles()
        val groups = PrinterProfileFamilyGrouper.group(
            profiles = profiles,
            userConfirmedGroups = mapOf("Canon Rechts (bestätigt)" to setOf("PROFILE_08", "PROFILE_09", "PROFILE_10"))
        )

        val confirmed = groups.firstOrNull { it.status == GroupingStatus.USER_CONFIRMED }
        assertNotNull(confirmed)
        assertEquals("Canon Rechts (bestätigt)", confirmed!!.displayName)
        assertEquals(listOf("PROFILE_08", "PROFILE_09", "PROFILE_10"), confirmed.profiles.map { it.runtimeValue })
        assertEquals(24, groups.sumOf { it.profiles.size })
    }
}
