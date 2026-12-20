package com.monkee.iservplan.printing.core

import com.monkee.iservplan.printing.iserv.IservEncodedOptions

/**
 * Result of analyzing an IServ printer profile label for known suffix options.
 */
data class ParsedProfileLabel(
    val originalLabel: String,
    val normalizedStem: String,
    val displayStem: String,
    val encodedOptions: IservEncodedOptions,
    val hadVariantSuffix: Boolean
)

/**
 * Deterministic extractor for known option suffixes encoded in IServ printer labels.
 * Recognized suffixes: A3, A4, doppelseitig, einseitig, MP-Fach, EinzugVorne.
 *
 * Important: Extracted values are strictly label hints, NOT verified hardware capabilities.
 */
object ProfileLabelHints {

    private data class SuffixRule(
        val regex: Regex,
        val apply: (IservEncodedOptions) -> IservEncodedOptions
    )

    // Ordered from more specific to more general; applied repeatedly from the end of the label.
    private val SUFFIX_RULES = listOf(
        SuffixRule(Regex("""[-_\s]+doppelseitig$""", RegexOption.IGNORE_CASE)) { opts ->
            opts.copy(duplex = opts.duplex ?: "doppelseitig")
        },
        SuffixRule(Regex("""[-_\s]+einseitig$""", RegexOption.IGNORE_CASE)) { opts ->
            opts.copy(duplex = opts.duplex ?: "einseitig")
        },
        SuffixRule(Regex("""[-_\s]+mp[-_\s]?fach$""", RegexOption.IGNORE_CASE)) { opts ->
            opts.copy(tray = opts.tray ?: "MP-Fach")
        },
        SuffixRule(Regex("""[-_\s]+einzugvorne$""", RegexOption.IGNORE_CASE)) { opts ->
            opts.copy(tray = opts.tray ?: "EinzugVorne")
        },
        SuffixRule(Regex("""[-_\s]+a3$""", RegexOption.IGNORE_CASE)) { opts ->
            opts.copy(paperSize = opts.paperSize ?: "A3")
        },
        SuffixRule(Regex("""[-_\s]+a4$""", RegexOption.IGNORE_CASE)) { opts ->
            opts.copy(paperSize = opts.paperSize ?: "A4")
        }
    )

    fun parse(rawLabel: String): ParsedProfileLabel {
        val trimmed = rawLabel.trim()
        var current = trimmed
        var options = IservEncodedOptions()
        var strippedAny = false

        while (true) {
            var matched = false
            for (rule in SUFFIX_RULES) {
                val m = rule.regex.find(current)
                if (m != null && m.range.first > 0) {
                    current = current.substring(0, m.range.first).trimEnd('-', '_', ' ')
                    options = rule.apply(options)
                    strippedAny = true
                    matched = true
                    break
                }
            }
            if (!matched) break
        }

        val displayStem = current
            .replace(Regex("""[-_]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .ifBlank { trimmed }

        val normalizedStem = current
            .lowercase()
            .replace(Regex("""[-_\s]+"""), " ")
            .trim()
            .ifBlank { trimmed.lowercase() }

        return ParsedProfileLabel(
            originalLabel = trimmed,
            normalizedStem = normalizedStem,
            displayStem = displayStem,
            encodedOptions = options,
            hadVariantSuffix = strippedAny
        )
    }

    fun normalizeRoom(room: String): String =
        room.trim().lowercase().replace(Regex("""\s+"""), " ")

    fun formatReadableDisplayName(stem: String): String {
        val words = stem.split(Regex("""\s+""")).filter { it.isNotBlank() }
        return words.joinToString(" ") { w ->
            when {
                w.equals("lz", ignoreCase = true) -> "LZ"
                w.equals("hp", ignoreCase = true) -> "HP"
                w.equals("oki", ignoreCase = true) -> "OKI"
                w.equals("oki650", ignoreCase = true) -> "OKI 650"
                w.equals("canon", ignoreCase = true) -> "Canon"
                w.equals("links", ignoreCase = true) -> "Links"
                w.equals("rechts", ignoreCase = true) -> "Rechts"
                else -> w
            }
        }
    }
}
