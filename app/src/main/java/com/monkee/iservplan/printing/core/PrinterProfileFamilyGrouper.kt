package com.monkee.iservplan.printing.core

import com.monkee.iservplan.printing.iserv.GroupingStatus
import com.monkee.iservplan.printing.iserv.IservPrintProfile
import com.monkee.iservplan.printing.iserv.PrinterProfileGroup

/**
 * Deterministic grouper for IServ printer profiles.
 *
 * Rules:
 * - Groups only within the same normalized room.
 * - Strips known suffix variants (A3, A4, doppelseitig, einseitig, MP-Fach, EinzugVorne)
 *   to derive a shared normalized stem.
 * - Requires at least two profiles sharing the same room AND stem where at least one
 *   profile carries a recognized variant suffix AND the labels are not all identical.
 *   (Prevents merging identical ambiguous entries such as 3× "Oki AirPrint".)
 * - Never groups across different rooms or purely by manufacturer/model name.
 * - Retains every original [IservPrintProfile] losslessly in original DOM order.
 */
object PrinterProfileFamilyGrouper {

    fun group(
        profiles: List<IservPrintProfile>,
        userConfirmedGroups: Map<String, Set<String>> = emptyMap()
    ): List<PrinterProfileGroup> {
        if (profiles.isEmpty()) return emptyList()

        // Preserve original order inside every group.
        val parsedByOrder = profiles.map { profile ->
            profile to ProfileLabelHints.parse(profile.label)
        }

        // Group key for candidate matching: (normalizedRoom, normalizedStem).
        val buckets = LinkedHashMap<Pair<String, String>, MutableList<Pair<IservPrintProfile, ParsedProfileLabel>>>()
        for (entry in parsedByOrder) {
            val roomKey = ProfileLabelHints.normalizeRoom(entry.first.room)
            val stemKey = entry.second.normalizedStem
            buckets.getOrPut(roomKey to stemKey) { mutableListOf() }.add(entry)
        }

        val result = mutableListOf<PrinterProfileGroup>()
        val assignedValues = mutableSetOf<String>()

        // Apply any explicit user-confirmed groupings first (ephemeral runtime mappings).
        for ((confirmedTitle, memberValues) in userConfirmedGroups) {
            val members = profiles.filter { it.runtimeValue in memberValues && it.runtimeValue !in assignedValues }
            if (members.size >= 2) {
                members.forEach { assignedValues.add(it.runtimeValue) }
                val firstRoom = members.first().room
                val firstParsed = ProfileLabelHints.parse(members.first().label)
                result.add(
                    PrinterProfileGroup(
                        groupKey = "confirmed:${ProfileLabelHints.normalizeRoom(firstRoom)}:${firstParsed.normalizedStem}:${members.first().order}",
                        displayName = confirmedTitle.ifBlank { ProfileLabelHints.formatReadableDisplayName(firstParsed.displayStem) },
                        room = firstRoom,
                        profiles = members.sortedBy { it.order },
                        status = GroupingStatus.USER_CONFIRMED,
                        normalizedStem = firstParsed.normalizedStem
                    )
                )
            }
        }

        // Process remaining profiles in original DOM order.
        val emittedBuckets = mutableSetOf<Pair<String, String>>()
        for ((profile, parsed) in parsedByOrder) {
            if (profile.runtimeValue in assignedValues) continue
            val roomKey = ProfileLabelHints.normalizeRoom(profile.room)
            val bucketKey = roomKey to parsed.normalizedStem
            if (bucketKey in emittedBuckets) continue

            val candidates = buckets[bucketKey]
                .orEmpty()
                .filter { it.first.runtimeValue !in assignedValues }

            val distinctLabels = candidates.map { it.first.label.trim().lowercase() }.toSet()
            val hasVariantEvidence = candidates.any { it.second.hadVariantSuffix }
            val shouldGroup = candidates.size >= 2 && hasVariantEvidence && distinctLabels.size >= 2

            if (shouldGroup) {
                emittedBuckets.add(bucketKey)
                val sortedMembers = candidates.map { it.first }.sortedBy { it.order }
                sortedMembers.forEach { assignedValues.add(it.runtimeValue) }
                val displayName = ProfileLabelHints.formatReadableDisplayName(
                    candidates.first().second.displayStem
                )
                result.add(
                    PrinterProfileGroup(
                        groupKey = "family:$roomKey:${parsed.normalizedStem}",
                        displayName = displayName,
                        room = sortedMembers.first().room,
                        profiles = sortedMembers,
                        status = GroupingStatus.SUGGESTED_PROFILE_FAMILY,
                        normalizedStem = parsed.normalizedStem
                    )
                )
            } else {
                assignedValues.add(profile.runtimeValue)
                result.add(
                    PrinterProfileGroup(
                        groupKey = "single:$roomKey:${profile.order}:${parsed.normalizedStem}",
                        displayName = profile.label,
                        room = profile.room,
                        profiles = listOf(profile),
                        status = GroupingStatus.UNRESOLVED,
                        normalizedStem = parsed.normalizedStem
                    )
                )
            }
        }

        return result.sortedBy { it.profiles.minOfOrNull { p -> p.order } ?: Int.MAX_VALUE }
    }
}
