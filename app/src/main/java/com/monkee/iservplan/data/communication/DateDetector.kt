package com.monkee.iservplan.data.communication

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class DetectedDate(
    val raw: String,
    val day: Int,
    val month: Int,
    val year: Int?,
    val date: LocalDate?,
    val isAmbiguous: Boolean,
    val startIndex: Int = 0
) {
    val isValid: Boolean get() = date != null
}

data class LocalReminder(
    val id: String,
    val title: String,
    val sourceText: String,
    val date: LocalDate,
    val remindAtMillis: Long,
    val createdAtMillis: Long
)

/**
 * Regex-based German date recognition for message bodies.
 * Recognizes "14.01.", "14.01.2027", "14.01.27" and "14. Januar" / "14. Jan.".
 * Invalid calendar dates are returned with [DetectedDate.date] = null.
 * Dates without a year resolve to the next occurrence (never silently to the past) and are marked ambiguous.
 */
object DateDetector {

    private val NUMERIC_REGEX =
        Regex("""(?<![\d.])(\d{1,2})\.(\d{1,2})\.(\d{4}|\d{2})?(?![\d.])""")

    private val WORD_REGEX = Regex(
        """(?<![\p{L}\d])(\d{1,2})\.\s*(Januar|Jan\.?|Februar|Feb\.?|März|Mrz\.?|Maerz|April|Apr\.?|Mai|Juni|Jun\.?|Juli|Jul\.?|August|Aug\.?|September|Sept\.?|Sep\.?|Oktober|Okt\.?|November|Nov\.?|Dezember|Dez\.?)(?![\p{L}])""",
        RegexOption.IGNORE_CASE
    )

    private val MONTHS: Map<String, Int> = mapOf(
        "januar" to 1, "jan" to 1,
        "februar" to 2, "feb" to 2,
        "märz" to 3, "mrz" to 3, "maerz" to 3,
        "april" to 4, "apr" to 4,
        "mai" to 5,
        "juni" to 6, "jun" to 6,
        "juli" to 7, "jul" to 7,
        "august" to 8, "aug" to 8,
        "september" to 9, "sept" to 9, "sep" to 9,
        "oktober" to 10, "okt" to 10,
        "november" to 11, "nov" to 11,
        "dezember" to 12, "dez" to 12
    )

    private fun resolveDate(day: Int, month: Int, year: Int?, referenceDate: LocalDate): LocalDate? {
        if (month !in 1..12 || day !in 1..31) return null
        if (year != null) {
            return try {
                LocalDate.of(year, month, day)
            } catch (_: Exception) {
                null
            }
        }
        var candidateYear = referenceDate.year
        var candidate = try {
            LocalDate.of(candidateYear, month, day)
        } catch (_: Exception) {
            return null
        }
        if (candidate.isBefore(referenceDate)) {
            candidateYear += 1
            candidate = try {
                LocalDate.of(candidateYear, month, day)
            } catch (_: Exception) {
                return null
            }
        }
        return candidate
    }

    fun detectDates(text: String, referenceDate: LocalDate): List<DetectedDate> {
        if (text.isBlank()) return emptyList()
        val results = ArrayList<DetectedDate>()

        NUMERIC_REGEX.findAll(text).forEach { match ->
            val raw = match.value
            val day = match.groupValues[1].toIntOrNull() ?: return@forEach
            val month = match.groupValues[2].toIntOrNull() ?: return@forEach
            val yearRaw = match.groupValues[3]
            val year = when {
                yearRaw.isEmpty() -> null
                yearRaw.length == 2 -> 2000 + (yearRaw.toIntOrNull() ?: return@forEach)
                else -> yearRaw.toIntOrNull() ?: return@forEach
            }
            val date = resolveDate(day, month, year, referenceDate)
            results.add(
                DetectedDate(
                    raw = raw,
                    day = day,
                    month = month,
                    year = year,
                    date = date,
                    isAmbiguous = year == null,
                    startIndex = match.range.first
                )
            )
        }

        WORD_REGEX.findAll(text).forEach { match ->
            val day = match.groupValues[1].toIntOrNull() ?: return@forEach
            val monthName = match.groupValues[2].lowercase(Locale.GERMAN).trimEnd('.')
            val month = MONTHS[monthName] ?: return@forEach
            val date = resolveDate(day, month, null, referenceDate)
            results.add(
                DetectedDate(
                    raw = match.value,
                    day = day,
                    month = month,
                    year = null,
                    date = date,
                    isAmbiguous = true,
                    startIndex = match.range.first
                )
            )
        }

        return results
            .distinctBy { it.startIndex to it.raw }
            .sortedBy { it.startIndex }
    }

    fun firstValidDate(text: String, referenceDate: LocalDate): DetectedDate? =
        detectDates(text, referenceDate).firstOrNull { it.isValid }

    /**
     * Creates a local reminder for a detected date. Reminders are never created automatically.
     * The reminder fires at 07:30 Europe/Berlin on the detected date. Returns null for invalid
     * dates or dates whose reminder time is already in the past.
     */
    fun createReminder(
        detected: DetectedDate,
        title: String,
        sourceText: String,
        now: ZonedDateTime = ZonedDateTime.now(DEFAULT_ZONE),
        id: String = "rem_${detected.startIndex}_${detected.raw.hashCode()}",
        hour: Int = 7,
        minute: Int = 30
    ): LocalReminder? {
        val date = detected.date ?: return null
        val remindAt = LocalDateTime.of(date, LocalTime.of(hour, minute))
            .atZone(now.zone)
            .toInstant()
            .toEpochMilli()
        if (remindAt <= now.toInstant().toEpochMilli()) return null
        return LocalReminder(
            id = id,
            title = title,
            sourceText = sourceText,
            date = date,
            remindAtMillis = remindAt,
            createdAtMillis = now.toInstant().toEpochMilli()
        )
    }

    fun formatGermanDate(date: LocalDate): String =
        "%02d.%02d.%04d".format(Locale.GERMAN, date.dayOfMonth, date.monthValue, date.year)

    fun formatReminderTime(epochMillis: Long, zone: ZoneId = DEFAULT_ZONE): String {
        val zoned = java.time.Instant.ofEpochMilli(epochMillis).atZone(zone)
        val fmt = DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm")
        return zoned.toLocalDateTime().format(fmt) + " Uhr"
    }

    val DEFAULT_ZONE: ZoneId = SchedulingLogic.DEFAULT_ZONE
}
