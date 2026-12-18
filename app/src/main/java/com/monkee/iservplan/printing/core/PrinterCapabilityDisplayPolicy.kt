package com.monkee.iservplan.printing.core

import com.monkee.iservplan.printing.iserv.IservEncodedOptions

/**
 * Explicit origin tag for every displayed capability row so that IServ profile
 * hints and IPP hardware reports are never confused or silently merged.
 */
enum class CapabilityOrigin(val label: String) {
    REPORTED_BY_PRINTER("Vom Drucker gemeldet"),
    STATED_IN_ISERV_LABEL("Im IServ-Profilnamen angegeben"),
    NOT_REPORTED("Nicht gemeldet"),
    NOT_DETERMINABLE("Nicht ermittelbar"),
    IPP_TARGET_NOT_ASSIGNED("IPP-Ziel nicht zugeordnet")
}

data class CapabilityDisplayRow(
    val title: String,
    val value: String,
    val origin: CapabilityOrigin,
    val hint: String? = null
)

/**
 * Pure policy building honest, source-labeled capability rows for the UI.
 * Never treats [PrinterSupportState.NOT_REPORTED] as "unsupported", and never
 * promotes label hints to [SchoolApprovalState.APPROVED] or hardware facts.
 */
object PrinterCapabilityDisplayPolicy {

    fun buildRows(
        encodedOptions: IservEncodedOptions,
        hasIppTarget: Boolean,
        capabilities: PrinterCapabilities?
    ): List<CapabilityDisplayRow> {
        val rows = mutableListOf<CapabilityDisplayRow>()

        // 1. Paper formats
        rows.add(
            buildListOrHintRow(
                title = "Papierformate",
                hasIppTarget = hasIppTarget,
                assessment = capabilities?.mediaFormats,
                formatList = { list ->
                    val grouped = PrintDisplayFormatter.groupMediaFormats(list)
                    (grouped.common + grouped.others).joinToString(", ")
                },
                labelFallback = encodedOptions.paperSize
            )
        )

        // 2. Media types
        rows.add(
            buildListOrHintRow(
                title = "Papierarten",
                hasIppTarget = hasIppTarget,
                assessment = capabilities?.mediaTypes,
                formatList = { it.joinToString(", ") },
                labelFallback = null
            )
        )

        // 3. Media sources / trays
        rows.add(
            buildListOrHintRow(
                title = "Papierfächer / Einzug",
                hasIppTarget = hasIppTarget,
                assessment = capabilities?.mediaSources,
                formatList = { it.joinToString(", ") },
                labelFallback = encodedOptions.tray
            )
        )

        // 4. Color mode
        rows.add(
            buildListOrHintRow(
                title = "Farbe / Schwarz-Weiß",
                hasIppTarget = hasIppTarget,
                assessment = capabilities?.colorModes,
                formatList = { list -> list.joinToString(", ") { colorModeToGerman(it) } },
                labelFallback = null
            )
        )

        // 5. Duplex
        rows.add(
            buildListOrHintRow(
                title = "Duplex",
                hasIppTarget = hasIppTarget,
                assessment = capabilities?.duplexModes,
                formatList = { list -> list.joinToString(", ") { duplexModeToGerman(it) } },
                labelFallback = encodedOptions.duplex
            )
        )

        // 6. Orientation
        rows.add(
            buildListOrHintRow(
                title = "Ausrichtung",
                hasIppTarget = hasIppTarget,
                assessment = capabilities?.orientations,
                formatList = { list -> list.joinToString(", ") { orientationToGerman(it) } },
                labelFallback = null
            )
        )

        // 7. Print quality
        rows.add(
            buildListOrHintRow(
                title = "Druckqualität",
                hasIppTarget = hasIppTarget,
                assessment = capabilities?.printQualities,
                formatList = { list -> list.joinToString(", ") { qualityToGerman(it) } },
                labelFallback = null
            )
        )

        // 8. Resolution
        rows.add(
            buildListOrHintRow(
                title = "Auflösung",
                hasIppTarget = hasIppTarget,
                assessment = capabilities?.resolutions,
                formatList = { list -> list.joinToString(", ") { it.toDisplayString() } },
                labelFallback = null
            )
        )

        // 9. Finishings (stapling, punching, folding, etc.)
        rows.add(buildFinishingsRow(hasIppTarget, capabilities?.finishings))

        // 10. Output bins
        rows.add(
            buildListOrHintRow(
                title = "Ausgabefächer",
                hasIppTarget = hasIppTarget,
                assessment = capabilities?.outputBins,
                formatList = { it.joinToString(", ") },
                labelFallback = null
            )
        )

        // 11. Copies range reported by printer
        rows.add(buildCopiesRow(hasIppTarget, capabilities?.copiesRange))

        return rows
    }

    private fun <T> buildListOrHintRow(
        title: String,
        hasIppTarget: Boolean,
        assessment: CapabilityAssessment<List<T>>?,
        formatList: (List<T>) -> String,
        labelFallback: String?
    ): CapabilityDisplayRow {
        if (assessment != null && assessment.printerSupport == PrinterSupportState.SUPPORTED && assessment.value.isNotEmpty()) {
            val hint = if (labelFallback != null) {
                "IServ-Profilhinweis: $labelFallback"
            } else null
            return CapabilityDisplayRow(
                title = title,
                value = formatList(assessment.value),
                origin = CapabilityOrigin.REPORTED_BY_PRINTER,
                hint = hint
            )
        }
        if (labelFallback != null) {
            val note = when {
                !hasIppTarget -> "IPP-Ziel nicht zugeordnet"
                assessment?.printerSupport == PrinterSupportState.NOT_REPORTED -> "Vom Drucker nicht gemeldet"
                else -> "Technisch nicht ermittelbar"
            }
            return CapabilityDisplayRow(
                title = title,
                value = labelFallback,
                origin = CapabilityOrigin.STATED_IN_ISERV_LABEL,
                hint = note
            )
        }
        return when {
            !hasIppTarget -> CapabilityDisplayRow(
                title = title,
                value = CapabilityOrigin.IPP_TARGET_NOT_ASSIGNED.label,
                origin = CapabilityOrigin.IPP_TARGET_NOT_ASSIGNED
            )
            assessment == null || assessment.printerSupport == PrinterSupportState.UNKNOWN -> CapabilityDisplayRow(
                title = title,
                value = CapabilityOrigin.NOT_DETERMINABLE.label,
                origin = CapabilityOrigin.NOT_DETERMINABLE
            )
            else -> CapabilityDisplayRow(
                title = title,
                value = CapabilityOrigin.NOT_REPORTED.label,
                origin = CapabilityOrigin.NOT_REPORTED
            )
        }
    }

    private fun buildFinishingsRow(
        hasIppTarget: Boolean,
        assessment: CapabilityAssessment<List<FinishingOption>>?
    ): CapabilityDisplayRow {
        if (!hasIppTarget) {
            return CapabilityDisplayRow(
                title = "Heften / Lochen / Finishings",
                value = CapabilityOrigin.IPP_TARGET_NOT_ASSIGNED.label,
                origin = CapabilityOrigin.IPP_TARGET_NOT_ASSIGNED
            )
        }
        if (assessment == null || assessment.printerSupport == PrinterSupportState.UNKNOWN) {
            return CapabilityDisplayRow(
                title = "Heften / Lochen / Finishings",
                value = CapabilityOrigin.NOT_DETERMINABLE.label,
                origin = CapabilityOrigin.NOT_DETERMINABLE
            )
        }
        if (assessment.printerSupport == PrinterSupportState.NOT_REPORTED) {
            return CapabilityDisplayRow(
                title = "Heften / Lochen / Finishings",
                value = CapabilityOrigin.NOT_REPORTED.label,
                origin = CapabilityOrigin.NOT_REPORTED
            )
        }
        val formatted = PrintDisplayFormatter.formatFinishings(assessment)
        val valText = if (formatted.items.isNotEmpty()) {
            formatted.items.joinToString(", ")
        } else {
            formatted.stateLabel
        }
        return CapabilityDisplayRow(
            title = "Heften / Lochen / Finishings",
            value = valText,
            origin = CapabilityOrigin.REPORTED_BY_PRINTER
        )
    }

    private fun buildCopiesRow(
        hasIppTarget: Boolean,
        assessment: CapabilityAssessment<CopiesRange?>?
    ): CapabilityDisplayRow {
        if (!hasIppTarget) {
            return CapabilityDisplayRow(
                title = "Kopienbereich (Drucker)",
                value = CapabilityOrigin.IPP_TARGET_NOT_ASSIGNED.label,
                origin = CapabilityOrigin.IPP_TARGET_NOT_ASSIGNED
            )
        }
        val range = assessment?.value
        return when {
            assessment?.printerSupport == PrinterSupportState.SUPPORTED && range != null -> CapabilityDisplayRow(
                title = "Kopienbereich (Drucker)",
                value = "${range.min}–${range.max}",
                origin = CapabilityOrigin.REPORTED_BY_PRINTER
            )
            assessment?.printerSupport == PrinterSupportState.NOT_REPORTED -> CapabilityDisplayRow(
                title = "Kopienbereich (Drucker)",
                value = CapabilityOrigin.NOT_REPORTED.label,
                origin = CapabilityOrigin.NOT_REPORTED
            )
            else -> CapabilityDisplayRow(
                title = "Kopienbereich (Drucker)",
                value = CapabilityOrigin.NOT_DETERMINABLE.label,
                origin = CapabilityOrigin.NOT_DETERMINABLE
            )
        }
    }

    fun colorModeToGerman(mode: PrintColorMode): String = when (mode) {
        PrintColorMode.COLOR -> "Farbe"
        PrintColorMode.MONOCHROME -> "Schwarz-Weiß"
        PrintColorMode.AUTO -> "Automatisch"
        PrintColorMode.PROCESS_MONOCHROME -> "Prozess-Graustufen"
    }

    fun duplexModeToGerman(mode: DuplexMode): String = when (mode) {
        DuplexMode.ONE_SIDED -> "Einseitig"
        DuplexMode.TWO_SIDED_LONG_EDGE -> "Doppelseitig (lange Kante)"
        DuplexMode.TWO_SIDED_SHORT_EDGE -> "Doppelseitig (kurze Kante)"
    }

    fun orientationToGerman(orientation: PrintOrientation): String = when (orientation) {
        PrintOrientation.PORTRAIT -> "Hochformat"
        PrintOrientation.LANDSCAPE -> "Querformat"
        PrintOrientation.REVERSE_LANDSCAPE -> "Querformat (gedreht)"
        PrintOrientation.REVERSE_PORTRAIT -> "Hochformat (gedreht)"
    }

    fun qualityToGerman(quality: PrintQuality): String = when (quality) {
        PrintQuality.DRAFT -> "Entwurf"
        PrintQuality.NORMAL -> "Normal"
        PrintQuality.HIGH -> "Hoch"
    }
}
