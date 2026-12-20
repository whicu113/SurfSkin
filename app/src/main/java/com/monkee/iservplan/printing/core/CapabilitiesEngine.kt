package com.monkee.iservplan.printing.core

import com.monkee.iservplan.printing.ipp.IppResponse
import com.monkee.iservplan.printing.ipp.IppValue

/**
 * Maps decoded IPP printer attributes into [PrinterInfo] and [PrinterCapabilities]
 * with two strictly separated states per option:
 * 1. Printer side: [PrinterSupportState.SUPPORTED] / [PrinterSupportState.NOT_REPORTED] / [PrinterSupportState.UNKNOWN]
 * 2. School/IServ side: always [SchoolApprovalState.UNKNOWN] in Phase 2.
 */
object CapabilitiesEngine {

    fun buildPrinterInfo(
        uri: String,
        fallbackName: String,
        response: IppResponse?
    ): PrinterInfo {
        if (response == null) {
            return PrinterInfo(uri = uri, name = fallbackName)
        }
        val makeAndModel = response.textValues("printer-make-and-model").firstOrNull()
        val stateCode = response.enumOrIntValues("printer-state").firstOrNull()
        val acceptingJobs = response.findAttributes("printer-is-accepting-jobs")
            .filterIsInstance<IppValue.BoolValue>()
            .firstOrNull()?.value
        val uriSecurity = response.textValues("uri-security-supported")
        val docFormats = response.textValues("document-format-supported")

        return PrinterInfo(
            uri = uri,
            name = makeAndModel?.takeIf { it.isNotBlank() } ?: fallbackName,
            makeAndModel = makeAndModel,
            state = stateCode?.let { PrinterState.fromIppCode(it) } ?: PrinterState.UNKNOWN,
            isAcceptingJobs = acceptingJobs,
            uriSecuritySupported = uriSecurity,
            supportedDocumentFormats = docFormats
        )
    }

    fun evaluateCapabilities(response: IppResponse?): PrinterCapabilities {
        if (response == null) {
            return unknownCapabilities()
        }

        val mediaFormats = assessList(response.textValues("media-supported"))
        val mediaTypes = assessList(response.textValues("media-type-supported").distinct())
        val mediaSources = assessList(response.textValues("media-source-supported").distinct())
        val mediaCols = response.findAttributes("media-col-database")
            .filterIsInstance<IppValue.CollectionValue>()
        val mediaColPresent = response.hasAttribute("media-col-database")
        val mediaCollectionCount = assessCount(mediaCols.size, mediaColPresent)
        val mediaCollectionSummary = evaluateMediaCollectionSummary(mediaCols, mediaColPresent)

        val colorModes = assessList(
            response.textValues("print-color-mode-supported")
                .mapNotNull { PrintColorMode.fromIppKeyword(it) }
                .distinct()
        )
        val duplexModes = assessList(
            response.textValues("sides-supported")
                .mapNotNull { DuplexMode.fromIppKeyword(it) }
                .distinct()
        )
        val outputBins = assessList(response.textValues("output-bin-supported"))

        val rawFinishingCodes = response.enumOrIntValues("finishings-supported")
        val knownFinishings = rawFinishingCodes.mapNotNull { FinishingOption.fromIppCode(it) }.distinct()
        val unknownFinishingCodes = rawFinishingCodes.filter { FinishingOption.fromIppCode(it) == null }.distinct()
        val finishings = assessList(knownFinishings)

        val finishingCols = response.findAttributes("finishings-col-database")
            .filterIsInstance<IppValue.CollectionValue>()
        val finishingsCollectionCount = assessCount(
            finishingCols.size,
            response.hasAttribute("finishings-col-database")
        )

        val copiesRange = evaluateCopies(response.findAttributes("copies-supported"))

        val orientations = assessList(
            response.enumOrIntValues("orientation-requested-supported")
                .mapNotNull { PrintOrientation.fromIppCode(it) }
                .distinct()
        )

        val printQualities = assessList(
            response.enumOrIntValues("print-quality-supported")
                .mapNotNull { PrintQuality.fromIppCode(it) }
                .distinct()
        )

        val resolutions = assessList(
            response.findAttributes("printer-resolution-supported")
                .filterIsInstance<IppValue.ResolutionValue>()
                .filter { it.crossFeed > 0 && it.feed > 0 }
                .map { PrinterResolution(it.crossFeed, it.feed, it.unit) }
                .distinct()
        )

        return PrinterCapabilities(
            mediaFormats = mediaFormats,
            mediaCollectionCount = mediaCollectionCount,
            colorModes = colorModes,
            duplexModes = duplexModes,
            outputBins = outputBins,
            finishings = finishings,
            finishingsCollectionCount = finishingsCollectionCount,
            copiesRange = copiesRange,
            orientations = orientations,
            unknownFinishingCodes = unknownFinishingCodes,
            mediaCollectionSummary = mediaCollectionSummary,
            mediaTypes = mediaTypes,
            mediaSources = mediaSources,
            printQualities = printQualities,
            resolutions = resolutions
        )
    }

    fun unknownCapabilities(): PrinterCapabilities = PrinterCapabilities(
        mediaFormats = CapabilityAssessment(emptyList(), PrinterSupportState.UNKNOWN, SchoolApprovalState.UNKNOWN),
        mediaCollectionCount = CapabilityAssessment(0, PrinterSupportState.UNKNOWN, SchoolApprovalState.UNKNOWN),
        colorModes = CapabilityAssessment(emptyList(), PrinterSupportState.UNKNOWN, SchoolApprovalState.UNKNOWN),
        duplexModes = CapabilityAssessment(emptyList(), PrinterSupportState.UNKNOWN, SchoolApprovalState.UNKNOWN),
        outputBins = CapabilityAssessment(emptyList(), PrinterSupportState.UNKNOWN, SchoolApprovalState.UNKNOWN),
        finishings = CapabilityAssessment(emptyList(), PrinterSupportState.UNKNOWN, SchoolApprovalState.UNKNOWN),
        finishingsCollectionCount = CapabilityAssessment(0, PrinterSupportState.UNKNOWN, SchoolApprovalState.UNKNOWN),
        copiesRange = CapabilityAssessment(null, PrinterSupportState.UNKNOWN, SchoolApprovalState.UNKNOWN),
        orientations = CapabilityAssessment(emptyList(), PrinterSupportState.UNKNOWN, SchoolApprovalState.UNKNOWN)
    )

    private fun evaluateMediaCollectionSummary(
        collections: List<IppValue.CollectionValue>,
        attributePresent: Boolean
    ): CapabilityAssessment<MediaCollectionSummary?> {
        if (!attributePresent || collections.isEmpty()) {
            return CapabilityAssessment(
                value = null,
                printerSupport = PrinterSupportState.NOT_REPORTED,
                schoolApproval = SchoolApprovalState.UNKNOWN
            )
        }
        val formats = LinkedHashSet<String>()
        val types = LinkedHashSet<String>()
        val sources = LinkedHashSet<String>()
        val raw = mutableListOf<String>()

        for (col in collections) {
            val parts = mutableListOf<String>()
            for (member in col.members) {
                val textVals = member.values.filterIsInstance<IppValue.TextValue>().map { it.text }.filter { it.isNotBlank() }
                when (member.name.lowercase()) {
                    "media-size-name", "media-name" -> formats.addAll(textVals)
                    "media-type" -> types.addAll(textVals)
                    "media-source" -> sources.addAll(textVals)
                }
                if (textVals.isNotEmpty()) {
                    parts.add("${member.name}=${textVals.joinToString(",")}")
                } else if (member.values.any { it is IppValue.CollectionValue }) {
                    val nested = member.values.filterIsInstance<IppValue.CollectionValue>()
                        .flatMap { it.members }
                        .joinToString(", ") { m ->
                            val v = m.values.joinToString(",") { iv ->
                                when (iv) {
                                    is IppValue.IntValue -> iv.value.toString()
                                    is IppValue.TextValue -> iv.text
                                    else -> iv.toString()
                                }
                            }
                            "${m.name}=$v"
                        }
                    if (nested.isNotBlank()) parts.add("${member.name}={$nested}")
                }
            }
            if (parts.isNotEmpty()) {
                raw.add(parts.joinToString(" · "))
            }
        }

        return CapabilityAssessment(
            value = MediaCollectionSummary(
                totalEntries = collections.size,
                formatNames = formats.toList(),
                mediaTypes = types.toList(),
                mediaSources = sources.toList(),
                rawDescriptions = raw
            ),
            printerSupport = PrinterSupportState.SUPPORTED,
            schoolApproval = SchoolApprovalState.UNKNOWN
        )
    }

    private fun <T> assessList(values: List<T>): CapabilityAssessment<List<T>> {
        val state = if (values.isNotEmpty()) {
            PrinterSupportState.SUPPORTED
        } else {
            PrinterSupportState.NOT_REPORTED
        }
        return CapabilityAssessment(
            value = values,
            printerSupport = state,
            schoolApproval = SchoolApprovalState.UNKNOWN
        )
    }

    private fun assessCount(count: Int, attributePresent: Boolean): CapabilityAssessment<Int> {
        val state = if (attributePresent && count > 0) {
            PrinterSupportState.SUPPORTED
        } else {
            PrinterSupportState.NOT_REPORTED
        }
        return CapabilityAssessment(
            value = count,
            printerSupport = state,
            schoolApproval = SchoolApprovalState.UNKNOWN
        )
    }

    private fun evaluateCopies(values: List<IppValue>): CapabilityAssessment<CopiesRange?> {
        val range = values.filterIsInstance<IppValue.RangeValue>().firstOrNull()
        if (range != null && range.lower <= range.upper) {
            return CapabilityAssessment(
                value = CopiesRange(range.lower, range.upper),
                printerSupport = PrinterSupportState.SUPPORTED,
                schoolApproval = SchoolApprovalState.UNKNOWN
            )
        }
        val singleInt = values.filterIsInstance<IppValue.IntValue>().firstOrNull()?.value
        if (singleInt != null && singleInt > 0) {
            return CapabilityAssessment(
                value = CopiesRange(1, singleInt),
                printerSupport = PrinterSupportState.SUPPORTED,
                schoolApproval = SchoolApprovalState.UNKNOWN
            )
        }
        return CapabilityAssessment(
            value = null,
            printerSupport = PrinterSupportState.NOT_REPORTED,
            schoolApproval = SchoolApprovalState.UNKNOWN
        )
    }

    private fun IppResponse.hasAttribute(name: String): Boolean =
        groups.any { group ->
            group.attributes.any { it.name.equals(name, ignoreCase = true) }
        }

    private fun IppResponse.textValues(name: String): List<String> =
        findAttributes(name)
            .filterIsInstance<IppValue.TextValue>()
            .map { it.text }
            .filter { it.isNotBlank() }

    private fun IppResponse.enumOrIntValues(name: String): List<Int> =
        findAttributes(name).mapNotNull { value ->
            when (value) {
                is IppValue.EnumValue -> value.value
                is IppValue.IntValue -> value.value
                else -> null
            }
        }
}
