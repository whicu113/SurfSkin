package com.monkee.iservplan.printing.core

import com.monkee.iservplan.printing.ipp.IppQueryOutcome

data class FormattedMediaGroups(
    val common: List<String>,
    val others: List<String>
)

data class FinishingsDisplay(
    val stateLabel: String,
    val items: List<String>,
    val isNoneOnly: Boolean
)

/**
 * Pure Kotlin formatting helpers for printer capabilities and privacy-safe summary export.
 */
object PrintDisplayFormatter {

    private const val MAX_SUMMARY_TEXT_CHARS = 160
    private const val REDACTED_VALUE = "[ausgeblendet]"

    private val SENSITIVE_PATTERNS = listOf(
        Regex("""(?i)\b[a-z][a-z0-9+.-]*://[^\s,;]+"""),
        Regex("""(?i)\b[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\b"""),
        Regex("""(?i)\b(?:[0-9a-f]{2}[:-]){5}[0-9a-f]{2}\b"""),
        Regex("""(?i)(?:\b(?:[0-9a-f]{1,4}:){2,}[0-9a-f]{1,4}\b|\b(?:[0-9a-f]{1,4}:)*::(?:[0-9a-f]{1,4}:)*[0-9a-f]{1,4}\b)"""),
        Regex("""\b(?:\d{1,3}\.){3}\d{1,3}\b"""),
        Regex("""(?i)\b(?=[a-z0-9.-]*[a-z])[a-z0-9](?:[a-z0-9-]*[a-z0-9])?(?:\.[a-z0-9](?:[a-z0-9-]*[a-z0-9])?)+\b""")
    )

    private val PWG_MEDIA_REGEX = Regex(
        """^([a-z0-9-]+)_([a-z0-9-]+)_(\d+(?:\.\d+)?)x(\d+(?:\.\d+)?)(mm|in)$""",
        RegexOption.IGNORE_CASE
    )

    private val COMMON_ORDER = mapOf(
        "A4" to 0,
        "A3" to 1,
        "A5" to 2,
        "Letter" to 3,
        "Legal" to 4
    )

    fun formatPwgMediaName(raw: String): Pair<String, Int?> {
        val trimmed = raw.trim()
        if (trimmed.equals("custom_min", ignoreCase = true)) {
            return "Benutzerdefiniert (kleinste Größe)" to null
        }
        if (trimmed.equals("custom_max", ignoreCase = true)) {
            return "Benutzerdefiniert (größte Größe)" to null
        }
        val match = PWG_MEDIA_REGEX.matchEntire(trimmed) ?: return trimmed to null
        val rawClass = match.groupValues[1].lowercase()
        val rawName = match.groupValues[2].lowercase()
        val width = match.groupValues[3]
        val height = match.groupValues[4]
        val unit = match.groupValues[5].lowercase()

        val displayName = when {
            rawClass == "custom" && rawName == "min" -> "Benutzerdefiniert (kleinste Größe)"
            rawClass == "custom" && rawName == "max" -> "Benutzerdefiniert (größte Größe)"
            rawName == "a3" -> "A3"
            rawName == "a4" -> "A4"
            rawName == "a5" -> "A5"
            rawName == "letter" -> "Letter"
            rawName == "legal" -> "Legal"
            rawName == "dl" -> "DL"
            rawName == "photo-l" || rawName == "photo_l" -> "Foto L"
            else -> rawName.replace('-', ' ').replaceFirstChar { it.uppercase() }
        }
        val formatted = "$displayName ($width × $height $unit)"
        return formatted to COMMON_ORDER[displayName]
    }

    fun groupMediaFormats(rawFormats: List<String>): FormattedMediaGroups {
        val common = mutableListOf<Pair<Int, String>>()
        val others = mutableListOf<String>()

        for (raw in rawFormats.distinct()) {
            val (formatted, priority) = formatPwgMediaName(raw)
            if (priority != null) {
                common.add(priority to formatted)
            } else {
                others.add(formatted)
            }
        }
        return FormattedMediaGroups(
            common = common.sortedBy { it.first }.map { it.second },
            others = others
        )
    }

    fun finishingToGerman(option: FinishingOption): String = when (option) {
        FinishingOption.NONE -> "Keine"
        FinishingOption.STAPLE -> "Heften"
        FinishingOption.PUNCH -> "Lochen"
        FinishingOption.COVER -> "Umschlag"
        FinishingOption.BIND -> "Binden"
        FinishingOption.SADDLE_STITCH -> "Rückstichheftung"
        FinishingOption.EDGE_STITCH -> "Randheftung"
        FinishingOption.FOLD -> "Falzen"
        FinishingOption.TRIM -> "Schneiden"
        FinishingOption.BALE -> "Bündeln"
        FinishingOption.BOOKLET_MAKER -> "Broschürenerstellung"
        FinishingOption.JOG_OFFSET -> "Versetzen"
        FinishingOption.COAT -> "Beschichten"
        FinishingOption.LAMINATE -> "Laminieren"
        FinishingOption.STAPLE_TOP_LEFT -> "Heften (oben links)"
        FinishingOption.STAPLE_BOTTOM_LEFT -> "Heften (unten links)"
        FinishingOption.STAPLE_TOP_RIGHT -> "Heften (oben rechts)"
        FinishingOption.STAPLE_BOTTOM_RIGHT -> "Heften (unten rechts)"
        FinishingOption.EDGE_STITCH_LEFT -> "Randheftung (links)"
        FinishingOption.EDGE_STITCH_TOP -> "Randheftung (oben)"
        FinishingOption.EDGE_STITCH_RIGHT -> "Randheftung (rechts)"
        FinishingOption.EDGE_STITCH_BOTTOM -> "Randheftung (unten)"
        FinishingOption.STAPLE_DUAL_LEFT -> "Doppelheftung (links)"
        FinishingOption.STAPLE_DUAL_TOP -> "Doppelheftung (oben)"
        FinishingOption.STAPLE_DUAL_RIGHT -> "Doppelheftung (rechts)"
        FinishingOption.STAPLE_DUAL_BOTTOM -> "Doppelheftung (unten)"
        FinishingOption.BIND_LEFT -> "Binden (links)"
        FinishingOption.BIND_TOP -> "Binden (oben)"
        FinishingOption.BIND_RIGHT -> "Binden (rechts)"
        FinishingOption.BIND_BOTTOM -> "Binden (unten)"
        FinishingOption.PUNCH_DUAL_LEFT -> "2-fach-Lochen (links)"
        FinishingOption.PUNCH_DUAL_TOP -> "2-fach-Lochen (oben)"
        FinishingOption.PUNCH_DUAL_RIGHT -> "2-fach-Lochen (rechts)"
        FinishingOption.PUNCH_DUAL_BOTTOM -> "2-fach-Lochen (unten)"
        FinishingOption.PUNCH_TRIPLE_LEFT -> "3-fach-Lochen (links)"
        FinishingOption.PUNCH_TRIPLE_TOP -> "3-fach-Lochen (oben)"
        FinishingOption.PUNCH_TRIPLE_RIGHT -> "3-fach-Lochen (rechts)"
        FinishingOption.PUNCH_TRIPLE_BOTTOM -> "3-fach-Lochen (unten)"
        FinishingOption.PUNCH_QUAD_LEFT -> "4-fach-Lochen (links)"
        FinishingOption.PUNCH_QUAD_TOP -> "4-fach-Lochen (oben)"
        FinishingOption.PUNCH_QUAD_RIGHT -> "4-fach-Lochen (rechts)"
        FinishingOption.PUNCH_QUAD_BOTTOM -> "4-fach-Lochen (unten)"
        FinishingOption.FOLD_ACCORDION -> "Leporellofalz"
        FinishingOption.FOLD_DOUBLE_GATE -> "Doppel-Altarfalz"
        FinishingOption.FOLD_GATE -> "Altarfalz"
        FinishingOption.FOLD_HALF -> "Halbfalz"
        FinishingOption.FOLD_HALF_Z -> "Halb-Z-Falz"
        FinishingOption.FOLD_LEFT_GATE -> "Altarfalz (links)"
        FinishingOption.FOLD_LETTER -> "Wickelfalz (Brief)"
        FinishingOption.FOLD_PARALLEL -> "Parallelfalz"
        FinishingOption.FOLD_POSTER -> "Kreuzfalz"
        FinishingOption.FOLD_RIGHT_GATE -> "Altarfalz (rechts)"
        FinishingOption.FOLD_Z -> "Z-Falz"
        FinishingOption.FOLD_ENGINEERING_Z -> "Bauplan-Z-Falz"
    }

    fun formatFinishings(assessment: CapabilityAssessment<List<FinishingOption>>): FinishingsDisplay {
        return when (assessment.printerSupport) {
            PrinterSupportState.UNKNOWN -> FinishingsDisplay(
                stateLabel = "Nicht ermittelbar",
                items = emptyList(),
                isNoneOnly = false
            )
            PrinterSupportState.NOT_REPORTED -> FinishingsDisplay(
                stateLabel = "Nicht gemeldet",
                items = emptyList(),
                isNoneOnly = false
            )
            PrinterSupportState.SUPPORTED -> {
                val active = assessment.value.filter { it != FinishingOption.NONE }
                if (active.isEmpty()) {
                    FinishingsDisplay(
                        stateLabel = "Keine Endverarbeitung verfügbar",
                        items = emptyList(),
                        isNoneOnly = true
                    )
                } else {
                    FinishingsDisplay(
                        stateLabel = "Unterstützt",
                        items = active.map { finishingToGerman(it) }.distinct(),
                        isNoneOnly = false
                    )
                }
            }
        }
    }

    fun supportLabel(state: PrinterSupportState): String = when (state) {
        PrinterSupportState.SUPPORTED -> "Unterstützt"
        PrinterSupportState.NOT_REPORTED -> "Nicht gemeldet"
        PrinterSupportState.UNKNOWN -> "Nicht ermittelbar"
    }

    fun schoolLabel(state: SchoolApprovalState): String = when (state) {
        SchoolApprovalState.APPROVED -> "Freigegeben"
        SchoolApprovalState.UNKNOWN -> "Unbekannt"
        SchoolApprovalState.BLOCKED -> "Gesperrt"
    }

    fun orientationToGerman(orientation: PrintOrientation): String = when (orientation) {
        PrintOrientation.PORTRAIT -> "Hochformat"
        PrintOrientation.LANDSCAPE -> "Querformat"
        PrintOrientation.REVERSE_LANDSCAPE -> "Querformat (gedreht)"
        PrintOrientation.REVERSE_PORTRAIT -> "Hochformat (gedreht)"
    }

    /**
     * Generates a capability summary without any sensitive or identifying metadata
     * (never includes IP, hostname, serial, MAC, UUID, location, or user device name).
     */
    private fun sanitizeDisplayText(raw: String, maxChars: Int = MAX_SUMMARY_TEXT_CHARS): String {
        val normalized = buildString(raw.length) {
            raw.forEach { ch ->
                append(if (ch.isISOControl() || ch == '\n' || ch == '\r' || ch == '\t') ' ' else ch)
            }
        }.trim().replace(Regex("""\s+"""), " ")
        var sanitized = normalized
        for (pattern in SENSITIVE_PATTERNS) {
            sanitized = pattern.replace(sanitized, REDACTED_VALUE)
        }
        return if (sanitized.length > maxChars) {
            sanitized.take(maxChars).trimEnd() + "…"
        } else {
            sanitized
        }
    }

    fun formatCapabilitySummary(outcome: IppQueryOutcome): String {
        val caps = outcome.capabilities
        val media = groupMediaFormats(caps.mediaFormats.value)
        val allMedia = (media.common + media.others).map { sanitizeDisplayText(it) }
        val finishings = formatFinishings(caps.finishings)
        val modelText = outcome.printerInfo.makeAndModel
            ?.let { sanitizeDisplayText(it) }
            ?.takeIf { it.isNotBlank() }
            ?: "Nicht gemeldet"
        val outputBinText = caps.outputBins.value
            .map { sanitizeDisplayText(it) }
            .filter { it.isNotBlank() }

        return buildString {
            appendLine("Drucker-Fähigkeiten (IPP-Abfrage)")
            appendLine("Modell: $modelText")
            appendLine("Verbindung: ${if (outcome.encrypted) "Verschlüsselt (ipps)" else "Unverschlüsselt (ipp)"}")
            appendLine("Medienformate: ${supportLabel(caps.mediaFormats.printerSupport)}" +
                if (allMedia.isNotEmpty()) " (${allMedia.joinToString(", ")})" else "")
            val colSummary = caps.mediaCollectionSummary.value
            appendLine("Media-Collections: ${supportLabel(caps.mediaCollectionSummary.printerSupport)}" +
                if (colSummary != null) " (${colSummary.totalEntries} Einträge, ${colSummary.formatNames.size} Formate, ${colSummary.mediaTypes.size} Papierarten, ${colSummary.mediaSources.size} Fächer)" else "")
            appendLine("Farbmodi: ${supportLabel(caps.colorModes.printerSupport)}" +
                if (caps.colorModes.value.isNotEmpty()) " (${caps.colorModes.value.joinToString(", ") { it.ippKeyword }})" else "")
            appendLine("Duplex: ${supportLabel(caps.duplexModes.printerSupport)}" +
                if (caps.duplexModes.value.isNotEmpty()) " (${caps.duplexModes.value.joinToString(", ") { it.ippKeyword }})" else "")
            appendLine("Ausgabefächer: ${supportLabel(caps.outputBins.printerSupport)}" +
                if (outputBinText.isNotEmpty()) " (${outputBinText.joinToString(", ")})" else "")
            appendLine("Endverarbeitung: ${finishings.stateLabel}" +
                if (finishings.items.isNotEmpty()) " (${finishings.items.joinToString(", ")})" else "")
            appendLine("Kopien: ${supportLabel(caps.copiesRange.printerSupport)}" +
                (caps.copiesRange.value?.let { " (${it.min}–${it.max})" } ?: ""))
            appendLine("Ausrichtung: ${supportLabel(caps.orientations.printerSupport)}" +
                if (caps.orientations.value.isNotEmpty()) " (${caps.orientations.value.joinToString(", ") { orientationToGerman(it) }})" else "")
        }.trim()
    }
}
