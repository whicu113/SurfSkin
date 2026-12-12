package com.monkee.iservplan.data

import com.monkee.iservplan.model.LessonStatus
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

sealed class RecapPeriod {
    abstract val id: String
    abstract val label: String
    abstract val shortLabel: String

    data class Monthly(
        val yearMonth: YearMonth,
        override val label: String = formatMonthLabel(yearMonth),
        override val shortLabel: String = formatMonthShortLabel(yearMonth)
    ) : RecapPeriod() {
        override val id: String = "month_${yearMonth}"
    }

    data class SchoolYear(
        val schoolYear: String,
        val startDate: LocalDate,
        val endDate: LocalDate,
        override val label: String = "Schuljahr $schoolYear",
        override val shortLabel: String = schoolYear
    ) : RecapPeriod() {
        override val id: String = "year_${schoolYear}"
    }

    companion object {
        private val GERMAN = Locale.GERMAN

        fun formatMonthLabel(ym: YearMonth): String {
            val m = ym.month.getDisplayName(TextStyle.FULL, GERMAN)
                .replaceFirstChar { if (it.isLowerCase()) it.titlecase(GERMAN) else it.toString() }
            return "$m ${ym.year}"
        }

        fun formatMonthShortLabel(ym: YearMonth): String {
            val m = ym.month.getDisplayName(TextStyle.SHORT, GERMAN).trimEnd('.')
            return "$m ${ym.year}"
        }
    }
}

enum class SchoolType(
    val title: String,
    val emoji: String,
    val tagline: String,
    val ruleExplanation: String
) {
    GLUECKSPILZ(
        title = "Glückspilz",
        emoji = "🍀",
        tagline = "Wenn jemand frei hat, dann meistens du.",
        ruleExplanation = "Mind. 15 % Ausfall-Quote oder mind. 2 komplett freie Tage durch Ausfall."
    ),
    NACHMITTAGSMENSCH(
        title = "Nachmittagsmensch",
        emoji = "🌇",
        tagline = "Dein Tag fängt erst richtig an, wenn andere heimgehen.",
        ruleExplanation = "Mind. 25 % deiner Stunden lagen in der Mittagsschule (ab 8. Stunde)."
    ),
    FRUEHSTARTER(
        title = "Frühstarter",
        emoji = "🌅",
        tagline = "07:55 Uhr? Für dich ganz normal.",
        ruleExplanation = "An mind. 70 % deiner Schultage Unterricht in der 1. Stunde (bei mind. 3 Tagen)."
    ),
    DAUERGAST(
        title = "Dauergast",
        emoji = "🏫",
        tagline = "Ausfall kennst du nur aus Erzählungen.",
        ruleExplanation = "Unter 5 % Ausfall-Quote und mind. 5 Schultage am Stück ohne Ausfall."
    ),
    STUNDENPLAN_PROFI(
        title = "Stundenplan-Profi",
        emoji = "⚡",
        tagline = "Solide Mischung aus Frühstart, Pausen und Überraschungen.",
        ruleExplanation = "Ausgewogene Verteilung ohne Extremwerte bei Ausfall oder Mittagsschule."
    )
}

data class RecapStats(
    val period: RecapPeriod,
    val firstRecordedDate: LocalDate,
    val lastRecordedDate: LocalDate,
    val schoolDaysCount: Int,
    val attendedLessons: Int,
    val attendedMinutes: Int,
    val cancelledLessons: Int,
    val totalLessons: Int,
    val cancellationRatePercent: Double,
    val afternoonLessons: Int,
    val sleepInDays: Int,
    val earlyEndDays: Int,
    val freeDaysByCancellation: Int,
    val luckiestWeekday: DayOfWeek?,
    val luckiestWeekdayCancellations: Int,
    val weekdayCancellations: Map<DayOfWeek, Int>,
    val mostLoyalCourse: String?,
    val mostLoyalCourseTotal: Int,
    val mostLoyalCourseCancelled: Int,
    val earlyBirdDays: Int,
    val distinctRoomsCount: Int,
    val homeRoom: String?,
    val homeRoomCount: Int,
    val longestNoCancelStreak: Int,
    val schoolType: SchoolType
)

sealed class RecapCard(
    val id: String,
    val eyebrow: String,
    val gradientStartHex: Long,
    val gradientEndHex: Long
) {
    data class IntroCard(
        val stats: RecapStats,
        val introTitle: String
    ) : RecapCard("intro", "DEIN RÜCKBLICK", 0xFF0F172AL, 0xFF2563EBL)

    data class StatHighlight(
        val cardId: String,
        val cardEyebrow: String,
        val bigValue: String,
        val numericTarget: Int? = null,
        val unitLabel: String,
        val headline: String,
        val quip: String,
        val startHex: Long,
        val endHex: Long,
        val weekdayCancellations: Map<DayOfWeek, Int> = emptyMap(),
        val highlightWeekday: DayOfWeek? = null,
        val cancellationRatePercent: Double = 0.0
    ) : RecapCard(cardId, cardEyebrow, startHex, endHex)

    data class SchoolTypeCard(
        val stats: RecapStats
    ) : RecapCard("school_type", "DEIN SCHULTYP", 0xFF6D28D9L, 0xFFDB2777L)

    data class SummaryShareCard(
        val stats: RecapStats
    ) : RecapCard("summary_share", "SAMMELKARTE", 0xFF0F172AL, 0xFF1E3A8AL)
}

object RecapCalculator {

    private val GERMAN = Locale.GERMAN

    fun germanDayName(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
        DayOfWeek.MONDAY -> "Montag"
        DayOfWeek.TUESDAY -> "Dienstag"
        DayOfWeek.WEDNESDAY -> "Mittwoch"
        DayOfWeek.THURSDAY -> "Donnerstag"
        DayOfWeek.FRIDAY -> "Freitag"
        DayOfWeek.SATURDAY -> "Samstag"
        DayOfWeek.SUNDAY -> "Sonntag"
    }

    /**
     * Returns all completed [RecapPeriod]s that have recorded entries strictly before [today].
     * - Monthly recap: available from the 1st of the following month.
     * - School-year recap: available from the start of that school year's Sommerferien.
     */
    fun findAvailableRecaps(
        entries: List<HistoryEntry>,
        today: LocalDate = LocalDate.now(),
        holidays: List<HolidayPeriod> = AbWeekCalendar.DEFAULT_HOLIDAYS
    ): List<RecapPeriod> {
        val pastEntries = entries.filter { it.date.isBefore(today) }
        if (pastEntries.isEmpty()) return emptyList()

        val result = mutableListOf<RecapPeriod>()

        val months = pastEntries.map { YearMonth.from(it.date) }.distinct().sortedDescending()
        for (ym in months) {
            val unlockDate = ym.plusMonths(1).atDay(1)
            if (!today.isBefore(unlockDate)) {
                result.add(RecapPeriod.Monthly(ym))
            }
        }

        val schoolYears = holidays.map { it.schoolYear }.distinct()
        for (sy in schoolYears) {
            val summerStart = holidays
                .filter { it.schoolYear == sy && it.kind == HolidayKind.SOMMER }
                .maxByOrNull { it.start }
                ?.start
                ?: continue
            if (today.isBefore(summerStart)) continue

            val startYear = sy.substringBefore("/").toIntOrNull() ?: continue
            val prevSummerEnd = holidays
                .filter { it.kind == HolidayKind.SOMMER && it.start.isBefore(summerStart) }
                .maxByOrNull { it.start }
                ?.end
            val syStart = prevSummerEnd?.plusDays(1) ?: LocalDate.of(startYear, 9, 1)

            val hasSyEntries = pastEntries.any { !it.date.isBefore(syStart) && it.date.isBefore(summerStart) }
            if (hasSyEntries) {
                result.add(RecapPeriod.SchoolYear(sy, syStart, summerStart.minusDays(1)))
            }
        }

        return result
    }

    fun filterEntriesForPeriod(
        entries: List<HistoryEntry>,
        period: RecapPeriod,
        today: LocalDate = LocalDate.now()
    ): List<HistoryEntry> {
        val pastOnly = entries.filter { it.date.isBefore(today) }
        return when (period) {
            is RecapPeriod.Monthly -> pastOnly.filter { YearMonth.from(it.date) == period.yearMonth }
            is RecapPeriod.SchoolYear -> pastOnly.filter {
                !it.date.isBefore(period.startDate) && !it.date.isAfter(period.endDate)
            }
        }
    }

    fun calculateRecapStats(
        entries: List<HistoryEntry>,
        period: RecapPeriod,
        today: LocalDate = LocalDate.now()
    ): RecapStats? {
        val periodEntries = filterEntriesForPeriod(entries, period, today)
        if (periodEntries.isEmpty()) return null

        val byDate = periodEntries.groupBy { it.date }.toSortedMap()
        val firstDate = byDate.firstKey()
        val lastDate = byDate.lastKey()
        val schoolDaysCount = byDate.size

        val totalLessons = periodEntries.size
        val cancelledLessons = periodEntries.count { it.status == LessonStatus.CANCELLED }
        val attendedLessons = totalLessons - cancelledLessons
        val attendedMinutes = attendedLessons * 45
        val cancellationRate = if (totalLessons > 0) (cancelledLessons * 100.0) / totalLessons else 0.0

        val afternoonLessons = periodEntries.count {
            it.period >= 8 && it.status != LessonStatus.CANCELLED
        }

        var sleepInDays = 0
        var earlyEndDays = 0
        var freeDays = 0
        var earlyBirdDays = 0
        var currentStreak = 0
        var longestStreak = 0

        for ((_, rawDayEntries) in byDate) {
            val dayEntries = rawDayEntries.sortedBy { it.period }
            val p1 = dayEntries.firstOrNull { it.period == 1 }
            val p2 = dayEntries.firstOrNull { it.period == 2 }

            if (p1 != null && p1.status == LessonStatus.CANCELLED &&
                p2 != null && p2.status == LessonStatus.CANCELLED
            ) {
                sleepInDays++
            }

            if (p1 != null && p1.status != LessonStatus.CANCELLED) {
                earlyBirdDays++
            }

            val allCancelled = dayEntries.all { it.status == LessonStatus.CANCELLED }
            if (allCancelled) {
                freeDays++
            } else if (dayEntries.last().status == LessonStatus.CANCELLED) {
                earlyEndDays++
            }

            if (dayEntries.none { it.status == LessonStatus.CANCELLED }) {
                currentStreak++
                if (currentStreak > longestStreak) longestStreak = currentStreak
            } else {
                currentStreak = 0
            }
        }

        val cancelledEntries = periodEntries.filter { it.status == LessonStatus.CANCELLED }
        val schoolWeekdays = listOf(
            DayOfWeek.MONDAY,
            DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY,
            DayOfWeek.FRIDAY
        )
        val rawWeekdayCounts = cancelledEntries.groupingBy { it.date.dayOfWeek }.eachCount()
        val weekdayCancellations = schoolWeekdays.associateWith { rawWeekdayCounts[it] ?: 0 }
        val luckiestEntry = weekdayCancellations.entries
            .filter { it.value > 0 }
            .maxWithOrNull(compareBy<Map.Entry<DayOfWeek, Int>> { it.value }.thenByDescending { it.key.value })

        val byCourse = periodEntries
            .filter { it.course.isNotBlank() }
            .groupBy { it.course }
            .filter { (_, list) -> list.any { it.status != LessonStatus.CANCELLED } }

        val minThreshold = if (byCourse.values.any { it.size >= 2 }) 2 else 1
        val loyalCandidate = byCourse
            .filter { it.value.size >= minThreshold }
            .ifEmpty { byCourse }
            .minWithOrNull(
                compareBy<Map.Entry<String, List<HistoryEntry>>> { (_, list) ->
                    list.count { it.status == LessonStatus.CANCELLED }.toDouble() / list.size.toDouble()
                }.thenByDescending { (_, list) ->
                    list.count { it.status != LessonStatus.CANCELLED }
                }
            )

        val roomCounts = periodEntries
            .filter { it.status != LessonStatus.CANCELLED && it.room.isNotBlank() }
            .groupingBy { it.room }
            .eachCount()
        val homeRoomEntry = roomCounts.maxByOrNull { it.value }

        val schoolType = determineSchoolType(
            cancellationRate = cancellationRate,
            freeDays = freeDays,
            attendedLessons = attendedLessons,
            afternoonLessons = afternoonLessons,
            earlyBirdDays = earlyBirdDays,
            schoolDaysCount = schoolDaysCount,
            longestStreak = longestStreak
        )

        return RecapStats(
            period = period,
            firstRecordedDate = firstDate,
            lastRecordedDate = lastDate,
            schoolDaysCount = schoolDaysCount,
            attendedLessons = attendedLessons,
            attendedMinutes = attendedMinutes,
            cancelledLessons = cancelledLessons,
            totalLessons = totalLessons,
            cancellationRatePercent = cancellationRate,
            afternoonLessons = afternoonLessons,
            sleepInDays = sleepInDays,
            earlyEndDays = earlyEndDays,
            freeDaysByCancellation = freeDays,
            luckiestWeekday = luckiestEntry?.key,
            luckiestWeekdayCancellations = luckiestEntry?.value ?: 0,
            weekdayCancellations = weekdayCancellations,
            mostLoyalCourse = loyalCandidate?.key,
            mostLoyalCourseTotal = loyalCandidate?.value?.size ?: 0,
            mostLoyalCourseCancelled = loyalCandidate?.value?.count { it.status == LessonStatus.CANCELLED } ?: 0,
            earlyBirdDays = earlyBirdDays,
            distinctRoomsCount = roomCounts.size,
            homeRoom = homeRoomEntry?.key,
            homeRoomCount = homeRoomEntry?.value ?: 0,
            longestNoCancelStreak = longestStreak,
            schoolType = schoolType
        )
    }

    fun determineSchoolType(
        cancellationRate: Double,
        freeDays: Int,
        attendedLessons: Int,
        afternoonLessons: Int,
        earlyBirdDays: Int,
        schoolDaysCount: Int,
        longestStreak: Int
    ): SchoolType {
        val afternoonShare = if (attendedLessons > 0) afternoonLessons.toDouble() / attendedLessons else 0.0
        val earlyShare = if (schoolDaysCount > 0) earlyBirdDays.toDouble() / schoolDaysCount else 0.0

        return when {
            cancellationRate >= 15.0 || freeDays >= 2 -> SchoolType.GLUECKSPILZ
            afternoonShare >= 0.25 -> SchoolType.NACHMITTAGSMENSCH
            schoolDaysCount >= 3 && earlyShare >= 0.70 -> SchoolType.FRUEHSTARTER
            cancellationRate < 5.0 && longestStreak >= 5 -> SchoolType.DAUERGAST
            else -> SchoolType.STUNDENPLAN_PROFI
        }
    }

    fun formatClockHours(minutes: Int): String {
        val hours = minutes / 60.0
        return if (minutes % 60 == 0) {
            "${minutes / 60} Zeitstunden"
        } else {
            String.format(GERMAN, "%.1f Zeitstunden", hours)
        }
    }

    fun formatPercent(percent: Double): String {
        val rounded = (percent * 10.0).roundToInt() / 10.0
        return if (rounded % 1.0 == 0.0) {
            "${rounded.toInt()} %"
        } else {
            String.format(GERMAN, "%.1f %%", rounded)
        }
    }

    /**
     * Builds the Wrapped card deck from [stats], omitting any card without matching data.
     */
    fun buildRecapCards(stats: RecapStats): List<RecapCard> {
        val cards = mutableListOf<RecapCard>()

        val introTitle = when (val p = stats.period) {
            is RecapPeriod.Monthly -> {
                val monthName = p.yearMonth.month.getDisplayName(TextStyle.FULL, GERMAN)
                    .replaceFirstChar { if (it.isLowerCase()) it.titlecase(GERMAN) else it.toString() }
                "Dein $monthName"
            }
            is RecapPeriod.SchoolYear -> "Dein Schuljahr"
        }
        cards.add(RecapCard.IntroCard(stats = stats, introTitle = introTitle))

        if (stats.attendedLessons > 0) {
            cards.add(
                RecapCard.StatHighlight(
                    cardId = "attended",
                    cardEyebrow = "DEIN PENSUM",
                    bigValue = "${stats.attendedLessons}",
                    numericTarget = stats.attendedLessons,
                    unitLabel = "Schulstunden (${formatClockHours(stats.attendedMinutes)})",
                    headline = "So oft saßt du wirklich im Unterricht",
                    quip = if (stats.attendedLessons >= 80) {
                        "Respekt — das war ein ordentlicher Marathon."
                    } else {
                        "Jede Stunde mitgenommen, die stattfand."
                    },
                    startHex = 0xFF1D4ED8L,
                    endHex = 0xFF0EA5E9L
                )
            )
        }

        if (stats.cancelledLessons > 0) {
            val pctText = formatPercent(stats.cancellationRatePercent)
            cards.add(
                RecapCard.StatHighlight(
                    cardId = "cancelled",
                    cardEyebrow = "AUSFALL-BILANZ",
                    bigValue = "${stats.cancelledLessons}",
                    numericTarget = stats.cancelledLessons,
                    unitLabel = "ausgefallene Stunden ($pctText)",
                    headline = "Freizeit statt Tafelanschrieb",
                    quip = if (stats.cancellationRatePercent >= 15.0) {
                        "Der Vertretungsplan war eindeutig dein bester Freund."
                    } else {
                        "Ein paar Extraschnäppchen waren auf jeden Fall drin."
                    },
                    startHex = 0xFFDC2626L,
                    endHex = 0xFFF97316L,
                    cancellationRatePercent = stats.cancellationRatePercent
                )
            )
        }

        if (stats.afternoonLessons > 0) {
            cards.add(
                RecapCard.StatHighlight(
                    cardId = "afternoon",
                    cardEyebrow = "MITTAGSSCHULE",
                    bigValue = "${stats.afternoonLessons}",
                    numericTarget = stats.afternoonLessons,
                    unitLabel = "Stunden ab der 8. Stunde",
                    headline = "Spätschicht im Klassenzimmer",
                    quip = "Während andere schon Feierabend hatten, ging es bei dir erst weiter.",
                    startHex = 0xFF7C3AEDL,
                    endHex = 0xFF2563EBL
                )
            )
        }

        if (stats.sleepInDays > 0) {
            cards.add(
                RecapCard.StatHighlight(
                    cardId = "sleep_in",
                    cardEyebrow = "AUSSCHLAFEN",
                    bigValue = "${stats.sleepInDays}",
                    numericTarget = stats.sleepInDays,
                    unitLabel = if (stats.sleepInDays == 1) "Tag länger geschlafen" else "Tage länger geschlafen",
                    headline = "1. und 2. Stunde ausgefallen",
                    quip = "Wecker später klingeln lassen: bestes Gefühl.",
                    startHex = 0xFF0F766EL,
                    endHex = 0xFF10B981L
                )
            )
        }

        if (stats.earlyEndDays > 0) {
            cards.add(
                RecapCard.StatHighlight(
                    cardId = "early_end",
                    cardEyebrow = "FRÜHER SCHLUSS",
                    bigValue = "${stats.earlyEndDays}",
                    numericTarget = stats.earlyEndDays,
                    unitLabel = if (stats.earlyEndDays == 1) "Tag früher heim" else "Tage früher heim",
                    headline = "Randstunden hinten raus gestrichen",
                    quip = "Tasche zu, ab nach Hause.",
                    startHex = 0xFFD97706L,
                    endHex = 0xFFF59E0BL
                )
            )
        }

        if (stats.freeDaysByCancellation > 0) {
            cards.add(
                RecapCard.StatHighlight(
                    cardId = "free_days",
                    cardEyebrow = "JACKPOT",
                    bigValue = "${stats.freeDaysByCancellation}",
                    numericTarget = stats.freeDaysByCancellation,
                    unitLabel = if (stats.freeDaysByCancellation == 1) "komplett freier Tag" else "komplett freie Tage",
                    headline = "Alles ausgefallen",
                    quip = "Schulranzen konnte an diesen Tagen komplett stehen bleiben.",
                    startHex = 0xFF059669L,
                    endHex = 0xFF22C55EL
                )
            )
        }

        if (stats.luckiestWeekday != null && stats.luckiestWeekdayCancellations > 0) {
            val dayName = germanDayName(stats.luckiestWeekday)
            cards.add(
                RecapCard.StatHighlight(
                    cardId = "luckiest_day",
                    cardEyebrow = "DEIN GLÜCKSTAG",
                    bigValue = dayName,
                    unitLabel = "${stats.luckiestWeekdayCancellations} Ausfälle an diesem Wochentag",
                    headline = "Hier fiel am meisten aus",
                    quip = "Auf den $dayName konntest du dich in Sachen Ausfall verlassen.",
                    startHex = 0xFFBE185DL,
                    endHex = 0xFFF43F5EL,
                    weekdayCancellations = stats.weekdayCancellations,
                    highlightWeekday = stats.luckiestWeekday
                )
            )
        }

        if (stats.mostLoyalCourse != null) {
            val cancelHint = if (stats.mostLoyalCourseCancelled == 0) {
                "0 Ausfälle bei ${stats.mostLoyalCourseTotal} Stunden"
            } else {
                "Nur ${stats.mostLoyalCourseCancelled} von ${stats.mostLoyalCourseTotal} Stunden ausgefallen"
            }
            cards.add(
                RecapCard.StatHighlight(
                    cardId = "loyal_course",
                    cardEyebrow = "DAS TREUESTE FACH",
                    bigValue = stats.mostLoyalCourse,
                    unitLabel = cancelHint,
                    headline = "Unkaputtbar im Stundenplan",
                    quip = "${stats.mostLoyalCourse} zieht gnadenlos durch.",
                    startHex = 0xFF0369A1L,
                    endHex = 0xFF38BDF8L
                )
            )
        }

        if (stats.earlyBirdDays > 0) {
            cards.add(
                RecapCard.StatHighlight(
                    cardId = "early_bird",
                    cardEyebrow = "FRÜHAUFSTEHER",
                    bigValue = "${stats.earlyBirdDays}",
                    numericTarget = stats.earlyBirdDays,
                    unitLabel = "Morgen ab 07:55 Uhr",
                    headline = "1. Stunde pünktlich gestartet",
                    quip = "Kaffee oder Schlafmütze — Hauptsache um 07:55 Uhr am Platz.",
                    startHex = 0xFF4338CAL,
                    endHex = 0xFF6366F1L
                )
            )
        }

        if (stats.distinctRoomsCount > 0 && stats.homeRoom != null) {
            cards.add(
                RecapCard.StatHighlight(
                    cardId = "rooms",
                    cardEyebrow = "RAUMWANDERER",
                    bigValue = "${stats.distinctRoomsCount}",
                    numericTarget = stats.distinctRoomsCount,
                    unitLabel = "verschiedene Räume · Stammraum ${stats.homeRoom} (${stats.homeRoomCount}×)",
                    headline = "Kilometergeld im Schulhaus",
                    quip = "Dein zweites Zuhause war ganz klar Raum ${stats.homeRoom}.",
                    startHex = 0xFF0D9488L,
                    endHex = 0xFF0284C7L
                )
            )
        }

        if (stats.longestNoCancelStreak > 0) {
            cards.add(
                RecapCard.StatHighlight(
                    cardId = "streak",
                    cardEyebrow = "LÄNGSTE SERIE",
                    bigValue = "${stats.longestNoCancelStreak}",
                    numericTarget = stats.longestNoCancelStreak,
                    unitLabel = if (stats.longestNoCancelStreak == 1) "Schultag ohne Ausfall" else "Schultage am Stück ohne Ausfall",
                    headline = "Durchmarsch ohne Lücke",
                    quip = "Keine einzige Stunde geschenkt bekommen — pure Ausdauer.",
                    startHex = 0xFF1E293BL,
                    endHex = 0xFF475569L
                )
            )
        }

        cards.add(RecapCard.SchoolTypeCard(stats))
        cards.add(RecapCard.SummaryShareCard(stats))
        return cards
    }

    /**
     * Generates realistic in-memory sample data for the Developer Options preview
     * without touching the real history file.
     */
    fun generateSampleHistory(today: LocalDate = LocalDate.now()): Pair<List<HistoryEntry>, RecapPeriod.Monthly> {
        val sampleYm = YearMonth.from(today.minusMonths(1))
        val entries = mutableListOf<HistoryEntry>()
        var day = sampleYm.atDay(1)
        val end = sampleYm.atEndOfMonth()
        var dayIndex = 0

        while (!day.isAfter(end)) {
            if (day.dayOfWeek != DayOfWeek.SATURDAY && day.dayOfWeek != DayOfWeek.SUNDAY) {
                when (dayIndex % 7) {
                    0 -> {
                        // Sleep-in day (1 & 2 cancelled), active 3-6
                        entries.add(HistoryEntry(day, 1, "s3", "SH1", LessonStatus.CANCELLED))
                        entries.add(HistoryEntry(day, 2, "s3", "SH1", LessonStatus.CANCELLED))
                        entries.add(HistoryEntry(day, 3, "ph", "2.26", LessonStatus.NORMAL))
                        entries.add(HistoryEntry(day, 4, "ph", "2.26", LessonStatus.NORMAL))
                        entries.add(HistoryEntry(day, 5, "E1", "1.32", LessonStatus.NORMAL))
                        entries.add(HistoryEntry(day, 6, "E1", "1.32", LessonStatus.NORMAL))
                    }
                    1 -> {
                        // Normal day with afternoon class (8 & 9)
                        entries.add(HistoryEntry(day, 1, "EK", "2.11", LessonStatus.NORMAL))
                        entries.add(HistoryEntry(day, 2, "EK", "2.11", LessonStatus.NORMAL))
                        entries.add(HistoryEntry(day, 3, "M3", "1.32", LessonStatus.NORMAL))
                        entries.add(HistoryEntry(day, 4, "M3", "1.32", LessonStatus.NORMAL))
                        entries.add(HistoryEntry(day, 8, "ch2", "2.22", LessonStatus.NORMAL))
                        entries.add(HistoryEntry(day, 9, "ch2", "2.22", LessonStatus.NORMAL))
                    }
                    2 -> {
                        // Early end day (5 & 6 cancelled)
                        entries.add(HistoryEntry(day, 1, "M3", "1.32", LessonStatus.NORMAL))
                        entries.add(HistoryEntry(day, 2, "M3", "1.32", LessonStatus.NORMAL))
                        entries.add(HistoryEntry(day, 3, "g1", "2.10", LessonStatus.NORMAL))
                        entries.add(HistoryEntry(day, 4, "g1", "2.10", LessonStatus.NORMAL))
                        entries.add(HistoryEntry(day, 5, "d3", "1.27", LessonStatus.CANCELLED))
                        entries.add(HistoryEntry(day, 6, "d3", "1.27", LessonStatus.CANCELLED))
                    }
                    3 -> {
                        // Completely free day by cancellation (once in month)
                        if (dayIndex == 3) {
                            entries.add(HistoryEntry(day, 1, "d3", "1.27", LessonStatus.CANCELLED))
                            entries.add(HistoryEntry(day, 2, "d3", "1.27", LessonStatus.CANCELLED))
                            entries.add(HistoryEntry(day, 3, "E1", "1.32", LessonStatus.CANCELLED))
                            entries.add(HistoryEntry(day, 4, "E1", "1.32", LessonStatus.CANCELLED))
                        } else {
                            entries.add(HistoryEntry(day, 1, "E1", "1.32", LessonStatus.NORMAL))
                            entries.add(HistoryEntry(day, 2, "E1", "1.32", LessonStatus.NORMAL))
                            entries.add(HistoryEntry(day, 3, "mu", "1.02", LessonStatus.NORMAL))
                            entries.add(HistoryEntry(day, 4, "mu", "1.02", LessonStatus.NORMAL))
                        }
                    }
                    else -> {
                        entries.add(HistoryEntry(day, 1, "EK", "2.11", LessonStatus.NORMAL))
                        entries.add(HistoryEntry(day, 2, "EK", "2.11", LessonStatus.NORMAL))
                        entries.add(HistoryEntry(day, 3, "M3", "1.32", LessonStatus.NORMAL))
                        entries.add(HistoryEntry(day, 4, "M3", "1.32", LessonStatus.NORMAL))
                        entries.add(HistoryEntry(day, 5, "d3", "1.27", LessonStatus.NORMAL))
                        entries.add(HistoryEntry(day, 8, "ch2", "2.22", LessonStatus.NORMAL))
                    }
                }
                dayIndex++
            }
            day = day.plusDays(1)
        }
        return entries to RecapPeriod.Monthly(sampleYm)
    }
}
