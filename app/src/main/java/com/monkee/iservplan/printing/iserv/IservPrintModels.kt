package com.monkee.iservplan.printing.iserv

import com.monkee.iservplan.printing.core.PrintJob

/**
 * Known option hints extracted strictly from an IServ profile label.
 * These are profile name hints, NOT independently verified hardware capabilities.
 */
data class IservEncodedOptions(
    val paperSize: String? = null,
    val duplex: String? = null,
    val tray: String? = null
) {
    fun asLabels(): List<String> = buildList {
        paperSize?.let { add(it) }
        duplex?.let { add(it) }
        tray?.let { add(it) }
    }

    val isEmpty: Boolean
        get() = paperSize == null && duplex == null && tray == null
}

/**
 * Explicit grouping status distinguishing unverified name-based families
 * from user-confirmed links and verified physical devices.
 */
enum class GroupingStatus(val displayBadge: String) {
    SUGGESTED_PROFILE_FAMILY("Profilfamilie – nicht verifiziert"),
    USER_CONFIRMED("Vom Nutzer bestätigt"),
    UNRESOLVED("Einzelprofil"),
    VERIFIED_DEVICE("Verifiziertes Gerät")
}

/**
 * Single IServ print profile extracted from `table.printerchoice`.
 * [runtimeValue] is the ephemeral DOM radio value kept only in memory for synchronizing
 * with the live WebView form. It MUST NOT be logged, persisted, or copied into diagnostics.
 */
data class IservPrintProfile(
    val runtimeValue: String,
    val order: Int,
    val room: String,
    val label: String,
    val isDisabled: Boolean = false,
    val isSelected: Boolean = false,
    val isHiddenByIserv: Boolean = false,
    val hasIspHide: Boolean = false,
    val encodedOptions: IservEncodedOptions = IservEncodedOptions()
)

/**
 * Logical card group containing either one unresolved profile or multiple profiles
 * belonging to the same suggested/confirmed profile family.
 * Every original [IservPrintProfile] is retained losslessly.
 */
data class PrinterProfileGroup(
    val groupKey: String,
    val displayName: String,
    val room: String,
    val profiles: List<IservPrintProfile>,
    val status: GroupingStatus,
    val normalizedStem: String
) {
    val isFamily: Boolean
        get() = profiles.size > 1

    val visibleProfileCount: Int
        get() = profiles.count { !it.isHiddenByIserv }

    val availableProfileCount: Int
        get() = profiles.count { !it.isDisabled }
}

/**
 * Snapshot of the currently loaded IServ `/iserv/job/...` print page.
 * Deliberately excludes CSRF tokens, cookies, document filenames, and user identities.
 */
data class IservPrintPageState(
    val isPrintPageDetected: Boolean = false,
    val hasPrinterChoiceTable: Boolean = false,
    val hasAllPrintersButton: Boolean = false,
    val isAllPrintersButtonVisible: Boolean = false,
    val hasPrintSubmitButton: Boolean = false,
    val hasDownloadButton: Boolean = false,
    val pageCount: Int? = null,
    val dataUnknownFlag: String? = null,
    val copiesMin: Int = 1,
    val copiesMax: Int = 100,
    val copiesValue: Int = 1,
    val copiesHelpText: String = "",
    val externalIpWarning: String? = null,
    val costAndCreditPresent: Boolean = false,
    val costText: String = PrintJob.COST_UNKNOWN_LABEL,
    val rooms: List<String> = emptyList(),
    val profiles: List<IservPrintProfile> = emptyList(),
    val extractionError: String? = null,
    val isFixturePreview: Boolean = false
) {
    val hasValidPrintContext: Boolean
        get() = isPrintPageDetected && hasPrinterChoiceTable && profiles.isNotEmpty()
}

/**
 * Privacy-redacted diagnostic summary for the developer panel and clipboard export.
 * Contains NO profile IDs, UUIDs, serial numbers, IPs, hostnames, URIs, cookies,
 * tokens, filenames, document contents, or usernames.
 */
data class IservPrintDiagnostics(
    val dataSource: String,
    val pageType: String,
    val isJobPathDetected: Boolean,
    val hasPrinterChoiceTable: Boolean,
    val roomCount: Int,
    val totalProfileCount: Int,
    val hiddenProfileCount: Int,
    val ispHideProfileCount: Int,
    val suggestedFamilyCount: Int,
    val singleProfileCount: Int,
    val parserStatus: String,
    val extractionError: String?,
    val ippMappingStatus: String,
    val lastIppQueryStatus: String,
    val isFixturePreview: Boolean
) {
    fun toRedactedReport(): String = buildString {
        appendLine("SurfSkin Druck-Diagnose (anonymisiert)")
        appendLine("Datenquelle: $dataSource")
        appendLine("Seitentyp: $pageType")
        appendLine("Job-Pfad erkannt: ${if (isJobPathDetected) "ja" else "nein"}")
        appendLine("Druckertabelle vorhanden: ${if (hasPrinterChoiceTable) "ja" else "nein"}")
        appendLine("Fixture-Vorschau: ${if (isFixturePreview) "ja" else "nein"}")
        appendLine("Räume: $roomCount")
        appendLine("Profile gesamt: $totalProfileCount")
        appendLine("Von IServ verborgen: $hiddenProfileCount")
        appendLine("Mit isp-hide markiert: $ispHideProfileCount")
        appendLine("Vorgeschlagene Profilfamilien: $suggestedFamilyCount")
        appendLine("Einzelne Profile: $singleProfileCount")
        appendLine("Parserstatus: $parserStatus")
        if (!extractionError.isNullOrBlank()) {
            appendLine("Extraktionsfehler: $extractionError")
        }
        appendLine("IPP-Zuordnung: $ippMappingStatus")
        appendLine("Letzte IPP-Abfrage: $lastIppQueryStatus")
    }.trimEnd()
}
