package com.monkee.iservplan.printing.core

/**
 * Printer-side capability reporting state.
 * Note: [NOT_REPORTED] means the printer did not advertise the option and MUST NOT
 * be presented or treated as "not supported".
 */
enum class PrinterSupportState {
    SUPPORTED,
    NOT_REPORTED,
    UNKNOWN
}

/**
 * School / IServ policy approval state for an option.
 * In Phase 2 (pure IPP/core logic without IServ fixtures), this is always [UNKNOWN].
 */
enum class SchoolApprovalState {
    APPROVED,
    UNKNOWN,
    BLOCKED
}

/**
 * Combines printer-reported support with school/IServ approval as two separate states.
 */
data class CapabilityAssessment<out T>(
    val value: T,
    val printerSupport: PrinterSupportState,
    val schoolApproval: SchoolApprovalState = SchoolApprovalState.UNKNOWN
)

enum class PrinterState(val ippCode: Int) {
    IDLE(3),
    PROCESSING(4),
    STOPPED(5),
    UNKNOWN(-1);

    companion object {
        fun fromIppCode(code: Int): PrinterState =
            entries.firstOrNull { it.ippCode == code } ?: UNKNOWN
    }
}

data class PrinterInfo(
    val uri: String,
    val name: String,
    val makeAndModel: String? = null,
    val state: PrinterState = PrinterState.UNKNOWN,
    val isAcceptingJobs: Boolean? = null,
    val uriSecuritySupported: List<String> = emptyList(),
    val supportedDocumentFormats: List<String> = emptyList()
)

enum class PrintColorMode(val ippKeyword: String) {
    MONOCHROME("monochrome"),
    COLOR("color"),
    AUTO("auto"),
    PROCESS_MONOCHROME("process-monochrome");

    companion object {
        fun fromIppKeyword(keyword: String): PrintColorMode? =
            entries.firstOrNull { it.ippKeyword.equals(keyword.trim(), ignoreCase = true) }
    }
}

enum class DuplexMode(val ippKeyword: String) {
    ONE_SIDED("one-sided"),
    TWO_SIDED_LONG_EDGE("two-sided-long-edge"),
    TWO_SIDED_SHORT_EDGE("two-sided-short-edge");

    companion object {
        fun fromIppKeyword(keyword: String): DuplexMode? =
            entries.firstOrNull { it.ippKeyword.equals(keyword.trim(), ignoreCase = true) }
    }
}

enum class PrintOrientation(val ippCode: Int) {
    PORTRAIT(3),
    LANDSCAPE(4),
    REVERSE_LANDSCAPE(5),
    REVERSE_PORTRAIT(6);

    companion object {
        fun fromIppCode(code: Int): PrintOrientation? =
            entries.firstOrNull { it.ippCode == code }
    }
}

enum class PrintQuality(val ippCode: Int) {
    DRAFT(3),
    NORMAL(4),
    HIGH(5);

    companion object {
        fun fromIppCode(code: Int): PrintQuality? =
            entries.firstOrNull { it.ippCode == code }
    }
}

data class PrinterResolution(
    val crossFeed: Int,
    val feed: Int,
    val unit: Byte
) {
    fun toDisplayString(): String {
        val unitLabel = when (unit.toInt()) {
            3 -> "dpi"
            4 -> "dpcm"
            else -> "einheit-$unit"
        }
        return if (crossFeed == feed) {
            "$crossFeed $unitLabel"
        } else {
            "${crossFeed}×${feed} $unitLabel"
        }
    }
}

/**
 * Standard IPP finishings enum values per RFC 8011 §4.2.6 and PWG 5100.1.
 */
enum class FinishingOption(val ippCode: Int, val keyword: String) {
    NONE(3, "none"),
    STAPLE(4, "staple"),
    PUNCH(5, "punch"),
    COVER(6, "cover"),
    BIND(7, "bind"),
    SADDLE_STITCH(8, "saddle-stitch"),
    EDGE_STITCH(9, "edge-stitch"),
    FOLD(10, "fold"),
    TRIM(11, "trim"),
    BALE(12, "bale"),
    BOOKLET_MAKER(13, "booklet-maker"),
    JOG_OFFSET(14, "jog-offset"),
    COAT(15, "coat"),
    LAMINATE(16, "laminate"),
    STAPLE_TOP_LEFT(20, "staple-top-left"),
    STAPLE_BOTTOM_LEFT(21, "staple-bottom-left"),
    STAPLE_TOP_RIGHT(22, "staple-top-right"),
    STAPLE_BOTTOM_RIGHT(23, "staple-bottom-right"),
    EDGE_STITCH_LEFT(24, "edge-stitch-left"),
    EDGE_STITCH_TOP(25, "edge-stitch-top"),
    EDGE_STITCH_RIGHT(26, "edge-stitch-right"),
    EDGE_STITCH_BOTTOM(27, "edge-stitch-bottom"),
    STAPLE_DUAL_LEFT(28, "staple-dual-left"),
    STAPLE_DUAL_TOP(29, "staple-dual-top"),
    STAPLE_DUAL_RIGHT(30, "staple-dual-right"),
    STAPLE_DUAL_BOTTOM(31, "staple-dual-bottom"),
    BIND_LEFT(50, "bind-left"),
    BIND_TOP(51, "bind-top"),
    BIND_RIGHT(52, "bind-right"),
    BIND_BOTTOM(53, "bind-bottom"),
    PUNCH_DUAL_LEFT(70, "punch-dual-left"),
    PUNCH_DUAL_TOP(71, "punch-dual-top"),
    PUNCH_DUAL_RIGHT(72, "punch-dual-right"),
    PUNCH_DUAL_BOTTOM(73, "punch-dual-bottom"),
    PUNCH_TRIPLE_LEFT(74, "punch-triple-left"),
    PUNCH_TRIPLE_TOP(75, "punch-triple-top"),
    PUNCH_TRIPLE_RIGHT(76, "punch-triple-right"),
    PUNCH_TRIPLE_BOTTOM(77, "punch-triple-bottom"),
    PUNCH_QUAD_LEFT(78, "punch-quad-left"),
    PUNCH_QUAD_TOP(79, "punch-quad-top"),
    PUNCH_QUAD_RIGHT(80, "punch-quad-right"),
    PUNCH_QUAD_BOTTOM(81, "punch-quad-bottom"),
    FOLD_ACCORDION(90, "fold-accordion"),
    FOLD_DOUBLE_GATE(91, "fold-double-gate"),
    FOLD_GATE(92, "fold-gate"),
    FOLD_HALF(93, "fold-half"),
    FOLD_HALF_Z(94, "fold-half-z"),
    FOLD_LEFT_GATE(95, "fold-left-gate"),
    FOLD_LETTER(96, "fold-letter"),
    FOLD_PARALLEL(97, "fold-parallel"),
    FOLD_POSTER(98, "fold-poster"),
    FOLD_RIGHT_GATE(99, "fold-right-gate"),
    FOLD_Z(100, "fold-z"),
    FOLD_ENGINEERING_Z(101, "fold-engineering-z");

    companion object {
        fun fromIppCode(code: Int): FinishingOption? =
            entries.firstOrNull { it.ippCode == code }
    }
}

data class CopiesRange(
    val min: Int,
    val max: Int
)

data class MediaCollectionSummary(
    val totalEntries: Int,
    val formatNames: List<String>,
    val mediaTypes: List<String>,
    val mediaSources: List<String>,
    val rawDescriptions: List<String>
)

data class PrinterCapabilities(
    val mediaFormats: CapabilityAssessment<List<String>>,
    val mediaCollectionCount: CapabilityAssessment<Int>,
    val colorModes: CapabilityAssessment<List<PrintColorMode>>,
    val duplexModes: CapabilityAssessment<List<DuplexMode>>,
    val outputBins: CapabilityAssessment<List<String>>,
    val finishings: CapabilityAssessment<List<FinishingOption>>,
    val finishingsCollectionCount: CapabilityAssessment<Int>,
    val copiesRange: CapabilityAssessment<CopiesRange?>,
    val orientations: CapabilityAssessment<List<PrintOrientation>>,
    val unknownFinishingCodes: List<Int> = emptyList(),
    val mediaCollectionSummary: CapabilityAssessment<MediaCollectionSummary?> = CapabilityAssessment(
        value = null,
        printerSupport = PrinterSupportState.UNKNOWN,
        schoolApproval = SchoolApprovalState.UNKNOWN
    ),
    val mediaTypes: CapabilityAssessment<List<String>> = CapabilityAssessment(
        value = emptyList(),
        printerSupport = PrinterSupportState.UNKNOWN,
        schoolApproval = SchoolApprovalState.UNKNOWN
    ),
    val mediaSources: CapabilityAssessment<List<String>> = CapabilityAssessment(
        value = emptyList(),
        printerSupport = PrinterSupportState.UNKNOWN,
        schoolApproval = SchoolApprovalState.UNKNOWN
    ),
    val printQualities: CapabilityAssessment<List<PrintQuality>> = CapabilityAssessment(
        value = emptyList(),
        printerSupport = PrinterSupportState.UNKNOWN,
        schoolApproval = SchoolApprovalState.UNKNOWN
    ),
    val resolutions: CapabilityAssessment<List<PrinterResolution>> = CapabilityAssessment(
        value = emptyList(),
        printerSupport = PrinterSupportState.UNKNOWN,
        schoolApproval = SchoolApprovalState.UNKNOWN
    )
)

data class PrintSettings(
    val mediaFormat: String? = null,
    val colorMode: PrintColorMode? = null,
    val duplexMode: DuplexMode? = null,
    val copies: Int = 1,
    val orientation: PrintOrientation? = null,
    val outputBin: String? = null,
    val finishings: List<FinishingOption> = emptyList()
)

data class PrintJob(
    val jobId: String,
    val printer: PrinterInfo,
    val documentName: String,
    val mimeType: String,
    val pageCount: Int?,
    val settings: PrintSettings,
    val estimatedCostText: String = COST_UNKNOWN_LABEL,
    val userConfirmed: Boolean = false
) {
    companion object {
        const val COST_UNKNOWN_LABEL = "Kosten nicht ermittelbar"
    }
}
