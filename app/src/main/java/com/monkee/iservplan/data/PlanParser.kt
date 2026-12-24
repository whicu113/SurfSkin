package com.monkee.iservplan.data

import com.monkee.iservplan.model.CourseSuggestion
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.LessonStatus
import com.monkee.iservplan.model.WednesdayAbConfig
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * Parses extracted filter & weekly plan JSON messages coming from JavaScript.
 */
object PlanParser {

    data class FilterStats(
        val total: Int = 0,
        val cancelled: Int = 0,
        val changed: Int = 0,
        val scanned: Int = 0,
        val date: String = ""
    )

    data class PeriodTimeInfo(
        val startTime: String = "",
        val endTime: String = "",
        val periodLabel: String = "",
        val sortMinutes: Int = Int.MAX_VALUE
    )

    data class SchoolStartSummary(
        val startTime: String = "",
        val firstCourse: String = "",
        val firstRoom: String = "",
        val isDelayed: Boolean = false,
        val allCancelled: Boolean = false
    )

    data class WakeAlarmPlan(
        val wakeDateTime: LocalDateTime,
        val wakeEpochMillis: Long,
        val wakeTimeText: String,
        val dayName: String,
        val schoolStartTime: String,
        val firstCourse: String,
        val room: String,
        val isDelayedByCancellation: Boolean
    )

    data class BreakReminderPlan(
        val notifyDateTime: LocalDateTime,
        val notifyEpochMillis: Long,
        val cancelEpochMillis: Long,
        val notifyTimeText: String,
        val dayName: String,
        val nextStartTime: String,
        val nextCourse: String,
        val nextRoom: String,
        val nextStatus: LessonStatus,
        val previousCourse: String
    )

    data class MergedLessonBlock(
        val lesson: Lesson,
        val startTime: String,
        val endTime: String,
        val periodLabel: String,
        val sortMinutes: Int,
        val slots: List<PeriodTimeInfo> = emptyList()
    )

    private val DEFAULT_PERIOD_TIMES: Map<Int, Pair<String, String>> = mapOf(
        1 to ("07:55" to "08:40"),
        2 to ("08:45" to "09:30"),
        3 to ("09:45" to "10:30"),
        4 to ("10:30" to "11:15"),
        5 to ("11:30" to "12:15"),
        6 to ("12:20" to "13:05"),
        7 to ("13:05" to "14:20"),
        8 to ("14:20" to "15:05"),
        9 to ("15:10" to "15:55"),
        10 to ("16:05" to "16:50"),
        11 to ("16:50" to "17:35")
    )

    private val TIME_REGEX = Regex("""\b(\d{1,2}:\d{2})\b""")
    private val PERIOD_NUM_REGEX = Regex("""\b0?(\d{1,2})\b""")

    private fun padTime(raw: String): String {
        val parts = raw.split(":")
        if (parts.size != 2) return raw
        return "${parts[0].padStart(2, '0')}:${parts[1].padStart(2, '0')}"
    }

    private fun toMinutes(hhmm: String): Int {
        val parts = hhmm.split(":")
        if (parts.size != 2) return Int.MAX_VALUE
        val h = parts[0].toIntOrNull() ?: return Int.MAX_VALUE
        val m = parts[1].toIntOrNull() ?: return Int.MAX_VALUE
        return h * 60 + m
    }

    /**
     * Resolves clean start time, end time, and formatted period label from either DOM-extracted
     * timestamps (e.g. "01 07:55 08:40") or plain period numbers (e.g. "1", "3-4") using default bell-schedule times.
     */
    fun resolvePeriodTime(periodRaw: String): PeriodTimeInfo {
        val raw = periodRaw.trim()
        if (raw.isEmpty()) return PeriodTimeInfo()

        val lower = raw.lowercase()
        val explicitTimes = TIME_REGEX.findAll(raw).map { padTime(it.groupValues[1]) }.toList()
        val withoutTimes = TIME_REGEX.replace(raw, " ")
        val nums = PERIOD_NUM_REGEX.findAll(withoutTimes)
            .mapNotNull { it.groupValues[1].toIntOrNull() }
            .filter { it in 1..14 }
            .toList()

        val firstNum = nums.firstOrNull()
        val lastNum = if (nums.size >= 2 && nums.last() > (firstNum ?: 0)) nums.last() else firstNum

        val isLunch = lower.contains("mittagspause") || lower == "pause" || firstNum == 7
        val periodLabel = when {
            isLunch -> "Mittagspause"
            firstNum != null && lastNum != null && lastNum > firstNum -> "$firstNum.–$lastNum. Std."
            firstNum != null -> "$firstNum. Std."
            else -> raw
        }

        val fallbackStart = when {
            lower.contains("mittagspause") -> DEFAULT_PERIOD_TIMES[7]?.first.orEmpty()
            firstNum != null -> DEFAULT_PERIOD_TIMES[firstNum]?.first.orEmpty()
            else -> ""
        }
        val fallbackEnd = when {
            lower.contains("mittagspause") -> DEFAULT_PERIOD_TIMES[7]?.second.orEmpty()
            lastNum != null -> DEFAULT_PERIOD_TIMES[lastNum]?.second.orEmpty()
            else -> ""
        }

        val startTime: String
        val endTime: String
        when {
            explicitTimes.size >= 2 -> {
                startTime = explicitTimes.first()
                val rawEnd = explicitTimes.last()
                endTime = if (
                    lastNum != null && firstNum != null && lastNum > firstNum &&
                    rawEnd == DEFAULT_PERIOD_TIMES[firstNum]?.second && fallbackEnd.isNotBlank()
                ) {
                    fallbackEnd
                } else {
                    rawEnd
                }
            }
            explicitTimes.size == 1 -> {
                val single = explicitTimes.first()
                if (firstNum != null && single == DEFAULT_PERIOD_TIMES[firstNum]?.second && fallbackStart.isNotBlank()) {
                    startTime = fallbackStart
                    endTime = fallbackEnd.ifBlank { single }
                } else {
                    startTime = single
                    endTime = fallbackEnd
                }
            }
            else -> {
                startTime = fallbackStart
                endTime = fallbackEnd
            }
        }

        val sortMins = if (startTime.isNotBlank()) {
            toMinutes(startTime)
        } else {
            (firstNum ?: 99) * 100
        }

        return PeriodTimeInfo(
            startTime = startTime,
            endTime = endTime,
            periodLabel = periodLabel,
            sortMinutes = sortMins
        )
    }

    /**
     * Expands a period string (e.g. "01 07:55 08:40", "3-4 09:45 11:15", "07 Mittagspause")
     * into individual school period numbers, excluding period 7 (Mittagspause).
     */
    fun extractPeriodNumbers(periodRaw: String): List<Int> {
        val raw = periodRaw.trim()
        if (raw.isEmpty()) return emptyList()
        val lower = raw.lowercase()
        if (lower.contains("mittagspause") || lower == "pause") return emptyList()

        val withoutTimes = TIME_REGEX.replace(raw, " ")
        val nums = PERIOD_NUM_REGEX.findAll(withoutTimes)
            .mapNotNull { it.groupValues[1].toIntOrNull() }
            .filter { it in 1..14 }
            .toList()
        val firstNum = nums.firstOrNull() ?: return emptyList()
        val lastNum = if (nums.size >= 2 && nums.last() > firstNum) nums.last() else firstNum
        return (firstNum..lastNum).filter { it != 7 }
    }

    /**
     * Merges directly consecutive periods on the same day with identical course, room, status,
     * and info into a single display block (e.g. "07:55".."09:30" · "1.–2. Std.").
     * Only affects UI display; alarms, breaks, and history continue using unmerged lessons.
     */
    fun mergeConsecutiveLessonsForDisplay(dayLessons: List<Lesson>): List<MergedLessonBlock> {
        if (dayLessons.isEmpty()) return emptyList()

        data class Enriched(
            val lesson: Lesson,
            val timeInfo: PeriodTimeInfo,
            val firstPeriod: Int?,
            val lastPeriod: Int?
        )

        val sorted = dayLessons.map { lesson ->
            val t = resolvePeriodTime(lesson.period)
            val nums = extractPeriodNumbers(lesson.period)
            Enriched(
                lesson = lesson,
                timeInfo = t,
                firstPeriod = nums.firstOrNull(),
                lastPeriod = nums.lastOrNull()
            )
        }.sortedBy { it.timeInfo.sortMinutes }

        val result = ArrayList<MergedLessonBlock>(sorted.size)
        var curFirstPeriod: Int? = null
        var curLastPeriod: Int? = null

        for (item in sorted) {
            val prev = result.lastOrNull()
            val canMerge = prev != null &&
                curLastPeriod != null &&
                item.firstPeriod != null &&
                item.firstPeriod == curLastPeriod + 1 &&
                prev.lesson.course.trim() == item.lesson.course.trim() &&
                prev.lesson.room.trim() == item.lesson.room.trim() &&
                prev.lesson.status == item.lesson.status &&
                prev.lesson.info.trim() == item.lesson.info.trim()

            if (canMerge) {
                val mergedLast = item.lastPeriod ?: item.firstPeriod
                curLastPeriod = mergedLast
                val newLabel = if (curFirstPeriod != null && mergedLast != null && mergedLast > curFirstPeriod) {
                    "$curFirstPeriod.–$mergedLast. Std."
                } else {
                    prev!!.periodLabel
                }
                result[result.lastIndex] = prev!!.copy(
                    endTime = item.timeInfo.endTime.ifBlank { prev.endTime },
                    periodLabel = newLabel,
                    slots = prev.slots + item.timeInfo
                )
            } else {
                curFirstPeriod = item.firstPeriod
                curLastPeriod = item.lastPeriod
                result.add(
                    MergedLessonBlock(
                        lesson = item.lesson,
                        startTime = item.timeInfo.startTime,
                        endTime = item.timeInfo.endTime,
                        periodLabel = item.timeInfo.periodLabel.ifBlank { item.lesson.period.ifBlank { "-" } },
                        sortMinutes = item.timeInfo.sortMinutes,
                        slots = listOf(item.timeInfo)
                    )
                )
            }
        }
        return result
    }

    /**
     * Returns true if [lesson.info] merely repeats the grade, course, and room without adding
     * extra information (e.g. "12 s3 SH1" for course "s3", room "SH1").
     */
    fun isRedundantLessonInfo(lesson: Lesson): Boolean {
        val cleaned = lesson.info
            .replace("(???)", "")
            .replace("???", "")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
        if (cleaned.isEmpty()) return true

        val courseClean = lesson.course.substringBefore(" (").trim()
        val subjectClean = lesson.subject.substringBefore(" (").trim()
        val roomClean = lesson.room.replace("(???)", "").replace("???", "").trim()

        val remainingTokens = cleaned.split(Regex("\\s+")).filter { tok ->
            val t = tok.trim(',', ';', '.', ' ')
            if (t.isEmpty()) return@filter false
            if (Regex("^(10|11|12|13|[jkq][12]|ef)$", RegexOption.IGNORE_CASE).matches(t)) return@filter false
            if (courseClean.isNotEmpty() && t.equals(courseClean, ignoreCase = false)) return@filter false
            if (subjectClean.isNotEmpty() && t.equals(subjectClean, ignoreCase = false)) return@filter false
            if (roomClean.isNotEmpty() && t.equals(roomClean, ignoreCase = true)) return@filter false
            true
        }
        return remainingTokens.isEmpty()
    }

    /**
     * Computes when the student actually has to be at school on a day, accounting for cancelled first lessons.
     */
    fun summarizeDayStart(dayLessons: List<Lesson>): SchoolStartSummary? {
        if (dayLessons.isEmpty()) return null
        val enriched = dayLessons.map { it to resolvePeriodTime(it.period) }
            .sortedBy { it.second.sortMinutes }

        val firstActive = enriched.firstOrNull { (lesson, time) ->
            lesson.status != LessonStatus.CANCELLED && time.startTime.isNotBlank()
        }
        if (firstActive == null) {
            val anyCancelled = dayLessons.any { it.status == LessonStatus.CANCELLED }
            return if (anyCancelled && dayLessons.all { it.status == LessonStatus.CANCELLED }) {
                SchoolStartSummary(allCancelled = true)
            } else {
                null
            }
        }

        val activeMins = firstActive.second.sortMinutes
        val cancelledEarlier = enriched.any { (lesson, time) ->
            lesson.status == LessonStatus.CANCELLED && time.sortMinutes < activeMins
        }

        return SchoolStartSummary(
            startTime = firstActive.second.startTime,
            firstCourse = firstActive.first.course.ifBlank { "Unterricht" },
            firstRoom = firstActive.first.room.replace("(???)", "").replace("???", "").trim(),
            isDelayed = cancelledEarlier,
            allCancelled = false
        )
    }

    /**
     * Returns true if [lesson] is on Mittwoch in period 1 or 2 (or 1–2 block).
     */
    fun isWednesdayFirstOrSecondPeriod(lesson: Lesson): Boolean {
        if (!lesson.day.trim().startsWith("Mittwoch", ignoreCase = true)) return false
        val withoutTimes = TIME_REGEX.replace(lesson.period.trim(), " ")
        val firstNum = PERIOD_NUM_REGEX.findAll(withoutTimes)
            .mapNotNull { it.groupValues[1].toIntOrNull() }
            .filter { it in 1..14 }
            .firstOrNull()
        return firstNum == 1 || firstNum == 2
    }

    /**
     * Case-strict match between a lesson's course string and a selected Wednesday A/B course.
     */
    fun courseMatchesAbSelection(lessonCourse: String, selectedCourse: String): Boolean {
        val cleanLesson = lessonCourse.trim()
        val targetSubject = selectedCourse.substringBefore(" (").trim()
        if (cleanLesson.isEmpty() || targetSubject.isEmpty()) return false
        return cleanLesson == targetSubject ||
            cleanLesson.replace(" ", "") == targetSubject.replace(" ", "")
    }

    /**
     * Filters [lessons] for [date] using [AbWeekCalendar] and [config]:
     * - Returns empty list during official school holidays.
     * - When [config.enabled] is true, filters Mittwoch periods 1 & 2 to the A- or B-week course
     *   (or removes them if the student has "Kein Unterricht" in that week).
     */
    fun applyWednesdayAbFilter(
        lessons: List<Lesson>,
        date: LocalDate,
        config: WednesdayAbConfig,
        holidays: List<HolidayPeriod> = AbWeekCalendar.DEFAULT_HOLIDAYS
    ): List<Lesson> {
        if (AbWeekCalendar.isHoliday(date, holidays)) return emptyList()
        if (!config.enabled) return lessons

        val weekType = AbWeekCalendar.getWeekType(date, holidays)
        val allowedCourse = if (weekType == SchoolWeekType.A) config.weekACourse else config.weekBCourse

        return lessons.filter { lesson ->
            if (!isWednesdayFirstOrSecondPeriod(lesson)) {
                true
            } else {
                allowedCourse.isNotBlank() && courseMatchesAbSelection(lesson.course, allowedCourse)
            }
        }
    }

    /**
     * Resolves the calendar [LocalDate] for the Mittwoch shown in the current plan.
     */
    fun resolveWednesdayDateForPlan(
        planDate: String = "",
        today: LocalDate = LocalDate.now()
    ): LocalDate {
        val fullDateMatch = Regex("""(\d{2})\.(\d{2})\.(\d{4})""").find(planDate)
        if (fullDateMatch != null) {
            val d = fullDateMatch.groupValues[1].toIntOrNull()
            val m = fullDateMatch.groupValues[2].toIntOrNull()
            val y = fullDateMatch.groupValues[3].toIntOrNull()
            if (d != null && m != null && y != null) {
                try {
                    val anchor = LocalDate.of(y, m, d)
                    return anchor.with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                        .plusDays(2)
                } catch (_: Exception) {
                }
            }
        }
        val base = if (today.dayOfWeek == DayOfWeek.SATURDAY || today.dayOfWeek == DayOfWeek.SUNDAY) {
            today.with(java.time.temporal.TemporalAdjusters.next(DayOfWeek.MONDAY))
        } else {
            today.with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        }
        return base.plusDays(2)
    }

    /**
     * Returns the German weekday name for [date] (Mon–Sat), or null for Sunday.
     */
    fun germanDayName(date: LocalDate): String? = when (date.dayOfWeek) {
        DayOfWeek.MONDAY -> "Montag"
        DayOfWeek.TUESDAY -> "Dienstag"
        DayOfWeek.WEDNESDAY -> "Mittwoch"
        DayOfWeek.THURSDAY -> "Donnerstag"
        DayOfWeek.FRIDAY -> "Freitag"
        DayOfWeek.SATURDAY -> "Samstag"
        DayOfWeek.SUNDAY -> null
    }

    /**
     * Shared day-resolution for native views, alarms and launcher widgets.
     * Uses explicit lesson dates when present; otherwise matches the German weekday or dd.MM.
     * Applies holiday/A-B filtering exactly like the Plan view.
     */
    fun lessonsForDate(
        lessons: List<Lesson>,
        date: LocalDate,
        wednesdayAbConfig: WednesdayAbConfig = WednesdayAbConfig(),
        holidays: List<HolidayPeriod> = AbWeekCalendar.DEFAULT_HOLIDAYS
    ): List<Lesson> {
        if (lessons.isEmpty() || AbWeekCalendar.isHoliday(date, holidays)) return emptyList()
        val germanDay = germanDayName(date) ?: return emptyList()
        val shortDate = date.format(DateTimeFormatter.ofPattern("dd.MM"))
        val raw = lessons.filter { lesson ->
            val explicitDate = LessonHistoryLogic.parseColumnDate(lesson.date)
            if (explicitDate != null) {
                explicitDate == date
            } else {
                val d = lesson.day.trim()
                d.equals(germanDay, ignoreCase = true) ||
                    d.startsWith(germanDay, ignoreCase = true) ||
                    d.contains(shortDate)
            }
        }
        return applyWednesdayAbFilter(raw, date, wednesdayAbConfig, holidays)
    }

    /**
     * Calculates the next future wake-up alarm time based on extracted lessons and desired lead time
     * (e.g. 90 minutes before first active lesson). Automatically skips holidays, fully cancelled days, and weekends,
     * and applies Wednesday A/B filtering.
     */
    fun calculateNextWakeAlarm(
        lessons: List<Lesson>,
        leadMinutes: Int,
        now: LocalDateTime = LocalDateTime.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        wednesdayAbConfig: WednesdayAbConfig = WednesdayAbConfig(),
        holidays: List<HolidayPeriod> = AbWeekCalendar.DEFAULT_HOLIDAYS
    ): WakeAlarmPlan? {
        if (lessons.isEmpty()) return null
        val safeLead = leadMinutes.coerceIn(0, 300)
        val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

        for (offset in 0..21) {
            val date = now.toLocalDate().plusDays(offset.toLong())
            if (date.dayOfWeek == DayOfWeek.SUNDAY) continue
            if (AbWeekCalendar.isHoliday(date, holidays)) continue

            val germanDay = when (date.dayOfWeek) {
                DayOfWeek.MONDAY -> "Montag"
                DayOfWeek.TUESDAY -> "Dienstag"
                DayOfWeek.WEDNESDAY -> "Mittwoch"
                DayOfWeek.THURSDAY -> "Donnerstag"
                DayOfWeek.FRIDAY -> "Freitag"
                DayOfWeek.SATURDAY -> "Samstag"
                DayOfWeek.SUNDAY -> continue
            }

            // Use the same explicit-date, weekday, holiday and A/B resolution as the Plan view.
            val dayLessons = lessonsForDate(lessons, date, wednesdayAbConfig, holidays)
            if (dayLessons.isEmpty()) continue

            val summary = summarizeDayStart(dayLessons) ?: continue
            if (summary.allCancelled || summary.startTime.isBlank()) continue

            val startLocal = try {
                LocalTime.parse(summary.startTime, timeFmt)
            } catch (_: Exception) {
                continue
            }

            val schoolStartDt = LocalDateTime.of(date, startLocal)
            val wakeDt = schoolStartDt.minusMinutes(safeLead.toLong())
            if (!wakeDt.isAfter(now)) continue

            val epochMillis = wakeDt.atZone(zoneId).toInstant().toEpochMilli()
            return WakeAlarmPlan(
                wakeDateTime = wakeDt,
                wakeEpochMillis = epochMillis,
                wakeTimeText = wakeDt.toLocalTime().format(timeFmt),
                dayName = germanDay,
                schoolStartTime = summary.startTime,
                firstCourse = summary.firstCourse,
                room = summary.firstRoom,
                isDelayedByCancellation = summary.isDelayed
            )
        }
        return null
    }

    /**
     * Serializes weekly lessons cleanly so PrefsManager can persist them for offline/boot alarm sync.
     */
    fun lessonsToJson(lessons: List<Lesson>): String {
        val arr = JSONArray()
        lessons.forEach { l ->
            arr.put(
                JSONObject().apply {
                    put("day", l.day)
                    put("period", l.period)
                    put("course", l.course)
                    if (l.subject.isNotBlank()) put("subject", l.subject)
                    if (l.teacher.isNotBlank()) put("teacher", l.teacher)
                    put("room", l.room)
                    put("status", l.status.name)
                    put("info", l.info)
                    put("date", l.date)
                }
            )
        }
        return arr.toString()
    }

    /**
     * Computes the next trigger timestamp (today or tomorrow if already past) for the evening alarm status notification.
     */
    fun calculateNextEveningCheckEpochMillis(
        hour: Int,
        minute: Int,
        now: LocalDateTime = LocalDateTime.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val targetTime = LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
        var targetDt = LocalDateTime.of(now.toLocalDate(), targetTime)
        if (!targetDt.isAfter(now)) {
            targetDt = targetDt.plusDays(1)
        }
        return targetDt.atZone(zoneId).toInstant().toEpochMilli()
    }

    /**
     * Finds the next upcoming school break notification.
     * Fires only when the student already had an active lesson earlier that same day,
     * either at break start (for breaks <= 20 min) or 15 min before next lesson (for long breaks/Freistunden),
     * and sets auto-cancel to 5 minutes after the upcoming lesson begins.
     */
    fun calculateNextBreakNotification(
        lessons: List<Lesson>,
        now: LocalDateTime = LocalDateTime.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        wednesdayAbConfig: WednesdayAbConfig = WednesdayAbConfig(),
        holidays: List<HolidayPeriod> = AbWeekCalendar.DEFAULT_HOLIDAYS
    ): BreakReminderPlan? {
        if (lessons.isEmpty()) return null
        val timeFmt = DateTimeFormatter.ofPattern("HH:mm")
        val shortDateFmt = DateTimeFormatter.ofPattern("dd.MM")

        for (offset in 0..21) {
            val date = now.toLocalDate().plusDays(offset.toLong())
            if (date.dayOfWeek == DayOfWeek.SUNDAY) continue
            if (AbWeekCalendar.isHoliday(date, holidays)) continue

            val germanDay = when (date.dayOfWeek) {
                DayOfWeek.MONDAY -> "Montag"
                DayOfWeek.TUESDAY -> "Dienstag"
                DayOfWeek.WEDNESDAY -> "Mittwoch"
                DayOfWeek.THURSDAY -> "Donnerstag"
                DayOfWeek.FRIDAY -> "Freitag"
                DayOfWeek.SATURDAY -> "Samstag"
                DayOfWeek.SUNDAY -> continue
            }

            if (date.dayOfWeek == DayOfWeek.SATURDAY &&
                lessons.none { it.day.startsWith("Samstag", ignoreCase = true) }
            ) {
                continue
            }

            val shortDate = date.format(shortDateFmt)
            val rawActiveDayLessons = lessons
                .filter { lesson ->
                    val d = lesson.day.trim()
                    val explicitDate = LessonHistoryLogic.parseColumnDate(lesson.date)
                    val dateMatches = if (explicitDate != null) {
                        explicitDate == date
                    } else {
                        d.equals(germanDay, ignoreCase = true) ||
                            d.startsWith(germanDay, ignoreCase = true) ||
                            d.contains(shortDate)
                    }
                    lesson.status != LessonStatus.CANCELLED && dateMatches
                }
            val activeDayLessons = applyWednesdayAbFilter(rawActiveDayLessons, date, wednesdayAbConfig, holidays)
                .map { it to resolvePeriodTime(it.period) }
                .filter { it.second.startTime.isNotBlank() }
                .sortedBy { it.second.sortMinutes }
                .distinctBy { "${it.first.course}|${it.second.startTime}" }

            if (activeDayLessons.size < 2) continue

            for (i in 1 until activeDayLessons.size) {
                val (prevLesson, prevTime) = activeDayLessons[i - 1]
                val (nextLesson, nextTime) = activeDayLessons[i]

                val prevStartLocal = try {
                    LocalTime.parse(prevTime.startTime, timeFmt)
                } catch (_: Exception) {
                    continue
                }
                val prevEndLocal = if (prevTime.endTime.isNotBlank()) {
                    try {
                        LocalTime.parse(prevTime.endTime, timeFmt)
                    } catch (_: Exception) {
                        prevStartLocal.plusMinutes(45)
                    }
                } else {
                    prevStartLocal.plusMinutes(45)
                }
                val nextStartLocal = try {
                    LocalTime.parse(nextTime.startTime, timeFmt)
                } catch (_: Exception) {
                    continue
                }

                val prevEndDt = LocalDateTime.of(date, prevEndLocal)
                val nextStartDt = LocalDateTime.of(date, nextStartLocal)
                val gapMinutes = ChronoUnit.MINUTES.between(prevEndDt, nextStartDt)
                if (gapMinutes <= 0) continue

                val notifyDt = if (gapMinutes <= 20) {
                    prevEndDt
                } else {
                    nextStartDt.minusMinutes(15)
                }
                if (!notifyDt.isAfter(now)) continue

                val cancelDt = nextStartDt.plusMinutes(5)
                val cleanedRoom = nextLesson.room
                    .replace("(???)", "")
                    .replace("???", "")
                    .trim()

                return BreakReminderPlan(
                    notifyDateTime = notifyDt,
                    notifyEpochMillis = notifyDt.atZone(zoneId).toInstant().toEpochMilli(),
                    cancelEpochMillis = cancelDt.atZone(zoneId).toInstant().toEpochMilli(),
                    notifyTimeText = notifyDt.toLocalTime().format(timeFmt),
                    dayName = germanDay,
                    nextStartTime = nextTime.startTime,
                    nextCourse = nextLesson.course.ifBlank { "Unterricht" },
                    nextRoom = cleanedRoom,
                    nextStatus = nextLesson.status,
                    previousCourse = prevLesson.course.ifBlank { "Unterricht" }
                )
            }
        }
        return null
    }

    /**
     * Checks whether a previously scheduled break target ([nextStartTime], [nextCourse]) is now
     * cancelled (or falls on a holiday) in [lessons] for [now]'s date.
     */
    fun isBreakTargetCancelled(
        lessons: List<Lesson>,
        nextStartTime: String,
        nextCourse: String,
        now: LocalDateTime = LocalDateTime.now(),
        wednesdayAbConfig: WednesdayAbConfig = WednesdayAbConfig(),
        holidays: List<HolidayPeriod> = AbWeekCalendar.DEFAULT_HOLIDAYS
    ): Boolean {
        val date = now.toLocalDate()
        if (AbWeekCalendar.isHoliday(date, holidays)) return true
        if (lessons.isEmpty()) return false

        val germanDay = when (date.dayOfWeek) {
            DayOfWeek.MONDAY -> "Montag"
            DayOfWeek.TUESDAY -> "Dienstag"
            DayOfWeek.WEDNESDAY -> "Mittwoch"
            DayOfWeek.THURSDAY -> "Donnerstag"
            DayOfWeek.FRIDAY -> "Freitag"
            DayOfWeek.SATURDAY -> "Samstag"
            DayOfWeek.SUNDAY -> return false
        }
        val shortDate = date.format(DateTimeFormatter.ofPattern("dd.MM"))

        val dayLessons = lessons.filter { lesson ->
            val explicitDate = LessonHistoryLogic.parseColumnDate(lesson.date)
            if (explicitDate != null) {
                explicitDate == date
            } else {
                val d = lesson.day.trim()
                d.equals(germanDay, ignoreCase = true) ||
                    d.startsWith(germanDay, ignoreCase = true) ||
                    d.contains(shortDate)
            }
        }
        val filtered = applyWednesdayAbFilter(dayLessons, date, wednesdayAbConfig, holidays)
        val matching = filtered.filter { lesson ->
            resolvePeriodTime(lesson.period).startTime == nextStartTime &&
                lesson.course.ifBlank { "Unterricht" } == nextCourse
        }
        return matching.isNotEmpty() && matching.all { it.status == LessonStatus.CANCELLED }
    }

    private val CORE_WEEKDAYS = listOf("Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag")
    private val ORDERED_WEEKDAYS = CORE_WEEKDAYS + "Samstag"

    /**
     * Builds the ordered day tabs for "Mein Plan".
     * Always keeps all 5 core school weekdays whenever standard weekdays exist so a day with 0 filtered
     * courses never disappears and the current weekday remains selectable.
     */
    fun buildAvailableDays(lessons: List<Lesson>): List<String> {
        val distinct = lessons.map { it.day.trim() }.filter { it.isNotEmpty() }.distinct()
        if (distinct.isEmpty()) return CORE_WEEKDAYS

        val hasStandardWeekdays = distinct.any { d ->
            ORDERED_WEEKDAYS.any { w -> d.equals(w, ignoreCase = true) || d.startsWith(w, ignoreCase = true) }
        }
        if (hasStandardWeekdays) {
            val extraNonWeekdays = distinct.filter { d ->
                ORDERED_WEEKDAYS.none { w -> d.equals(w, ignoreCase = true) || d.startsWith(w, ignoreCase = true) }
            }
            val withSaturday = if (distinct.any { it.startsWith("Samstag", ignoreCase = true) }) {
                ORDERED_WEEKDAYS
            } else {
                CORE_WEEKDAYS
            }
            return withSaturday + extraNonWeekdays
        }

        return distinct.sortedBy { d ->
            val idx = ORDERED_WEEKDAYS.indexOfFirst { w -> d.startsWith(w, ignoreCase = true) }
            if (idx >= 0) idx else 99
        }
    }

    /**
     * Picks the best initial tab in "Mein Plan": matches today's German weekday (Mon-Fri, weekend -> Montag),
     * a weekday in [planDate], or today's date (dd.MM.).
     */
    fun resolvePreferredDay(
        availableDays: List<String>,
        planDate: String = "",
        today: LocalDate = LocalDate.now()
    ): String {
        if (availableDays.isEmpty()) return "Montag"

        val targetWeekday = when (today.dayOfWeek) {
            DayOfWeek.MONDAY -> "Montag"
            DayOfWeek.TUESDAY -> "Dienstag"
            DayOfWeek.WEDNESDAY -> "Mittwoch"
            DayOfWeek.THURSDAY -> "Donnerstag"
            DayOfWeek.FRIDAY -> "Freitag"
            else -> "Montag"
        }

        availableDays.firstOrNull {
            it.equals(targetWeekday, ignoreCase = true) || it.startsWith(targetWeekday, ignoreCase = true)
        }?.let { return it }

        val todayDateShort = today.format(DateTimeFormatter.ofPattern("dd.MM"))
        availableDays.firstOrNull { it.contains(todayDateShort) }?.let { return it }

        val planWeekday = ORDERED_WEEKDAYS.firstOrNull { planDate.contains(it, ignoreCase = true) }
        if (planWeekday != null) {
            availableDays.firstOrNull {
                it.equals(planWeekday, ignoreCase = true) || it.startsWith(planWeekday, ignoreCase = true)
            }?.let { return it }
        }

        return availableDays.first()
    }

    /**
     * Formats the week date range from extracted lesson dates (e.g. "07.12.–11.12.2026"),
     * falling back to [fallbackPlanDate] if no lesson carries an explicit date.
     */
    fun formatWeekDateRange(
        lessons: List<Lesson>,
        fallbackPlanDate: String = ""
    ): String {
        val dates = lessons.mapNotNull { LessonHistoryLogic.parseColumnDate(it.date) }.distinct().sorted()
        if (dates.isEmpty()) return fallbackPlanDate
        val minDate = dates.first()
        val maxDate = dates.last()
        val fullFmt = DateTimeFormatter.ofPattern("dd.MM.yyyy")
        if (minDate == maxDate) return minDate.format(fullFmt)
        return if (minDate.year == maxDate.year) {
            val shortFmt = DateTimeFormatter.ofPattern("dd.MM.")
            "${minDate.format(shortFmt)}–${maxDate.format(fullFmt)}"
        } else {
            "${minDate.format(fullFmt)}–${maxDate.format(fullFmt)}"
        }
    }

    fun parseFilterStats(json: String): FilterStats {
        return try {
            val obj = JSONObject(json)
            FilterStats(
                total = obj.optInt("total", 0),
                cancelled = obj.optInt("cancelled", 0),
                changed = obj.optInt("changed", 0),
                scanned = obj.optInt("scanned", 0),
                date = obj.optString("date", "")
            )
        } catch (_: Exception) {
            FilterStats()
        }
    }

    fun parseWeeklyLessons(json: String): List<Lesson> {
        return try {
            val arr = JSONArray(json)
            val result = ArrayList<Lesson>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val statusStr = obj.optString("status", "NORMAL").uppercase()
                val status = when (statusStr) {
                    "CANCELLED" -> LessonStatus.CANCELLED
                    "SUBSTITUTION" -> LessonStatus.SUBSTITUTION
                    "EVA" -> LessonStatus.EVA
                    "ROOM-CHANGE", "ROOM_CHANGE" -> LessonStatus.ROOM_CHANGE
                    "SHIFTED" -> LessonStatus.SHIFTED
                    else -> LessonStatus.NORMAL
                }
                val courseStr = obj.optString("course", "")
                val subjectStr = obj.optString("subject", "").ifBlank { courseStr }
                result.add(
                    Lesson(
                        day = obj.optString("day", ""),
                        period = obj.optString("period", ""),
                        course = courseStr,
                        subject = subjectStr,
                        teacher = obj.optString("teacher", "").trim(),
                        room = obj.optString("room", ""),
                        status = status,
                        info = obj.optString("info", ""),
                        date = obj.optString("date", "").trim()
                    )
                )
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseDiscoveredCourses(json: String): List<String> {
        return try {
            val arr = JSONArray(json)
            val result = ArrayList<String>(arr.length())
            for (i in 0 until arr.length()) {
                val value = arr.optString(i, "").trim()
                if (value.isNotEmpty()) {
                    result.add(value)
                }
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseCourseSuggestions(json: String): List<CourseSuggestion> {
        return try {
            val arr = JSONArray(json)
            val result = ArrayList<CourseSuggestion>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val subject = obj.optString("subject", "").trim()
                if (subject.isEmpty()) continue
                val teacher = obj.optString("teacher", "").trim()
                    .removePrefix("(").removeSuffix(")").trim()
                val rooms = obj.optString("rooms", "").trim()
                val id = if (teacher.isNotEmpty()) "$subject ($teacher)" else subject
                val letters = subject.filter { it.isLetter() }
                val isLf = letters.isNotEmpty() && letters.all { it.isUpperCase() }
                result.add(
                    CourseSuggestion(
                        id = id,
                        subject = subject,
                        teacher = teacher,
                        rooms = rooms,
                        isLeistungsfach = isLf
                    )
                )
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Ranks & filters discovered courses for live autocomplete:
     * 1. Exact-case prefix match (so typing "M" puts M1, M2, M3 ahead of m1, m2)
     * 2. Case-insensitive prefix match
     * 3. Substring match on subject or teacher (so typing "Mr" or "s3" shows both "s3 (Hr)" and "s3 (Mr)")
     */
    fun filterCourseSuggestions(
        query: String,
        allSuggestions: List<CourseSuggestion>
    ): List<CourseSuggestion> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val qNoSpace = q.replace(" ", "")

        return allSuggestions.mapNotNull { s ->
            val sub = s.subject.trim()
            val subNoSpace = sub.replace(" ", "")
            val rank = when {
                sub.startsWith(q) || subNoSpace.startsWith(qNoSpace) -> 0
                sub.startsWith(q, ignoreCase = true) || subNoSpace.startsWith(qNoSpace, ignoreCase = true) -> 1
                q.length >= 2 && (s.id.contains(q, ignoreCase = true) ||
                    s.teacher.contains(q, ignoreCase = true) ||
                    subNoSpace.contains(qNoSpace, ignoreCase = true)) -> 2
                else -> -1
            }
            if (rank >= 0) rank to s else null
        }.sortedWith(
            compareBy<Pair<Int, CourseSuggestion>>(
                { it.first },
                { it.second.subject.lowercase() },
                { it.second.teacher.lowercase() }
            )
        ).map { it.second }
    }

    // ── Profile Course Filtering (mirrors JsInjector.kt) ─────────────────

    private data class NormalizedCourseToken(
        val raw: String,
        val base: String,
        val num: String
    )

    data class ParsedCourseEntry(
        val subjectPart: String,
        val teacherPart: String
    )

    private val ABSENT_MARKER_PAREN_RE = Regex("""\([a-zA-Z]\)""")
    private val ABSENT_WORDS_RE = Regex("""\b(fehlt|entfall|ausfall|fällt aus|faellt aus|entfällt|abwesend)\b""", RegexOption.IGNORE_CASE)
    private val ROOM_CODE_CLEAN_RE = Regex("""(^|[^0-9])[rR]?\d{1,2}\.\d{2}[a-zA-Z]?(?=[^0-9]|$)""")
    private val TIME_SPAN_CLEAN_RE = Regex("""\b\d{1,2}:\d{2}\b""")
    private val PUNCT_CLEAN_RE = Regex("""[,;()\[\]|]""")
    private val WHITESPACE_RE = Regex("""\s+""")
    private val PURE_DIGITS_RE = Regex("""^\d+$""")
    private val SINGLE_DIGIT_RE = Regex("""^\d$""")
    private val SHORT_ALPHA_RE = Regex("""^[a-zA-Zäöüß]{1,5}$""")
    private val GRADE_PREFIX_TOKEN_RE = Regex("""^(?:10|11|12|13|[jkqJKQ][12]|ef|EF)([a-zA-Zäöüß]+\d*)$""")
    private val GRADE_PREFIX_JOINED_RE = Regex("""^(?:10|11|12|13|[jkqJKQ][12]|ef|EF)([a-zA-Zäöüß]+)""")
    private val GRADE_PREFIX_LEAD_RE = Regex("""^(?:10|11|12|13|[jkqJKQ][12]|ef|EF)\s+""")
    private val PAREN_TEACHER_RE = Regex("""^(.+?)\s*\(([^)]+)\)\s*$""")
    private val NORM_SPLIT_RE = Regex("""^([a-zA-Zäöüß]+?)(\d+)?$""")

    private fun canonicalizeBase(base: String): String = when (base) {
        "m", "mat", "math", "mathe", "mathematik" -> "m"
        "d", "deu", "deutsch" -> "d"
        "e", "eng", "engl", "englisch" -> "e"
        "f", "franz", "französisch", "franzoesisch" -> "f"
        "l", "lat", "latein" -> "l"
        "spa", "span", "spanisch" -> "spa"
        "ph", "phy", "phys", "physik" -> "ph"
        "ch", "che", "chem", "chemie" -> "ch"
        "bio", "biol", "biologie" -> "bio"
        "g", "ges", "gesch", "geschichte" -> "g"
        "gk", "gem", "gemeinschaftskunde", "pol", "politik" -> "gk"
        "geo", "ek", "erd", "erdkunde", "geographie" -> "geo"
        "bk", "ku", "kunst", "bildendekunst" -> "bk"
        "mu", "mus", "musik" -> "mu"
        "s", "sp", "spo", "sport" -> "spo"
        "et", "eth", "ethik" -> "eth"
        "re", "ev", "evr", "rk", "rkr", "rel", "religion" -> "rel"
        "inf", "info", "informatik" -> "inf"
        "nwt" -> "nwt"
        "wbs", "wir", "wipö", "wirtschaft" -> "wir"
        "ast", "astro", "astronomie" -> "ast"
        "psy", "psych", "psychologie" -> "psy"
        "lit", "literatur" -> "lit"
        "phil", "philosophie" -> "phil"
        else -> base
    }

    private fun normalizeCourseToken(str: String): NormalizedCourseToken {
        if (str.isBlank()) return NormalizedCourseToken("", "", "")
        var s = str.trim().lowercase()
            .replace("-", "")
            .replace("_", "")
            .replace(".", "")
            .replace("/", "")
        s = GRADE_PREFIX_JOINED_RE.replace(s) { it.groupValues[1] }
        val m = NORM_SPLIT_RE.matchEntire(s) ?: return NormalizedCourseToken(s, s, "")
        val base = m.groupValues[1]
        val num = m.groupValues[2]
        return NormalizedCourseToken(raw = s, base = canonicalizeBase(base), num = num)
    }

    fun tokenizeCandidateText(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val cleaned = text
            .replace(ABSENT_MARKER_PAREN_RE, " ")
            .replace(ABSENT_WORDS_RE, " ")
            .replace(ROOM_CODE_CLEAN_RE) { "${it.groupValues[1]} " }
            .replace(TIME_SPAN_CLEAN_RE, " ")
            .replace(PUNCT_CLEAN_RE, " ")
            .trim()
        if (cleaned.isEmpty()) return emptyList()

        val rawParts = cleaned.split(WHITESPACE_RE)
        val tokens = ArrayList<String>(rawParts.size * 2)
        for (i in rawParts.indices) {
            val part = rawParts[i]
            if (part.isEmpty()) continue
            if (i + 1 < rawParts.size &&
                SHORT_ALPHA_RE.matches(part) &&
                SINGLE_DIGIT_RE.matches(rawParts[i + 1])
            ) {
                tokens.add(part + rawParts[i + 1])
            }
            val sub = part.split('-', '/')
            for (s in sub) {
                if (s.isEmpty()) continue
                tokens.add(s)
                val gm = GRADE_PREFIX_TOKEN_RE.matchEntire(s)
                if (gm != null && gm.groupValues[1].isNotEmpty()) {
                    tokens.add(gm.groupValues[1])
                }
            }
        }
        return tokens
    }

    fun checkSubjectMatch(candidateToken: String, courseInput: String): Boolean {
        val cTrim = candidateToken.trim()
        val uTrim = courseInput.trim()
        if (cTrim.isEmpty() || uTrim.isEmpty()) return false
        if (PURE_DIGITS_RE.matches(cTrim)) return false

        // Enforce Leistungsfach (UPPERCASE, e.g. E1/M3/PH/EK) vs Basisfach (lowercase, e.g. e1/e 1/ph/d3)
        val cLetters = cTrim.filter { it.isLetter() }
        val uLetters = uTrim.filter { it.isLetter() }
        if (cLetters.isNotEmpty() && uLetters.isNotEmpty()) {
            val cAllUpper = cLetters == cLetters.uppercase()
            val cAllLower = cLetters == cLetters.lowercase()
            val uAllUpper = uLetters == uLetters.uppercase()
            val uAllLower = uLetters == uLetters.lowercase()
            if ((uAllUpper || uAllLower) && (cAllUpper || cAllLower)) {
                if (uAllUpper != cAllUpper) return false
            }
        }

        val cRaw = cTrim.lowercase()
        val uRaw = uTrim.lowercase()
        if (cRaw == uRaw) return true

        val uClean = uRaw.replace(Regex("""[-_\s]+"""), "")
        val cClean = cRaw.replace(Regex("""[-_\s]+"""), "")
        if (cClean == uClean) return true

        val cNorm = normalizeCourseToken(cTrim)
        val uNorm = normalizeCourseToken(uTrim)
        if (cNorm.base.isEmpty() || uNorm.base.isEmpty() || PURE_DIGITS_RE.matches(cNorm.base)) return false
        if (cNorm.base != uNorm.base) return false

        return if (uNorm.num.isNotEmpty()) cNorm.num == uNorm.num else cNorm.num.isEmpty()
    }

    fun parseUserCourseEntry(courseStr: String): ParsedCourseEntry {
        val s = courseStr.trim()
        if (s.isEmpty()) return ParsedCourseEntry("", "")

        val paren = PAREN_TEACHER_RE.matchEntire(s)
        if (paren != null) {
            val sub1 = GRADE_PREFIX_LEAD_RE.replace(paren.groupValues[1].trim(), "")
            return ParsedCourseEntry(sub1, paren.groupValues[2].trim())
        }

        val cleaned = GRADE_PREFIX_LEAD_RE.replace(s, "")
        val parts = cleaned.split(WHITESPACE_RE)
        if (parts.size >= 2) {
            if (SINGLE_DIGIT_RE.matches(parts[1])) {
                val subJoined = parts[0] + parts[1]
                val restTeacher = parts.drop(2).joinToString(" ").trim()
                return ParsedCourseEntry(subJoined, restTeacher)
            }
            return ParsedCourseEntry(parts[0], parts.drop(1).joinToString(" ").trim())
        }
        return ParsedCourseEntry(cleaned, "")
    }

    private fun textMatchesCourses(
        text: String,
        courses: List<String>,
        cardTeacher: String
    ): Boolean {
        if (courses.isEmpty() || text.isBlank()) return false
        val tokens = tokenizeCandidateText(text)
        if (tokens.isEmpty()) return false

        for (course in courses) {
            val parsed = parseUserCourseEntry(course)
            if (parsed.subjectPart.isEmpty()) continue
            val hit = tokens.any { checkSubjectMatch(it, parsed.subjectPart) }
            if (!hit) continue

            if (parsed.teacherPart.isNotEmpty() && cardTeacher.isNotBlank()) {
                val wantT = parsed.teacherPart.lowercase()
                val actualT = cardTeacher.lowercase()
                if (actualT != wantT && !actualT.contains(wantT)) {
                    continue
                }
            }
            return true
        }
        return false
    }

    private fun extractMatchedCourseName(text: String, courses: List<String>): String {
        val tokens = tokenizeCandidateText(text)
        for (course in courses) {
            val parsed = parseUserCourseEntry(course)
            if (parsed.subjectPart.isEmpty()) continue
            for (tok in tokens) {
                if (checkSubjectMatch(tok, parsed.subjectPart)) {
                    return if (parsed.teacherPart.isNotEmpty()) {
                        "$tok (${parsed.teacherPart})"
                    } else {
                        tok
                    }
                }
            }
        }
        return ""
    }

    /**
     * Filters raw extracted IServ lessons for any profile's [courses] using the exact same
     * case-strict subject & teacher matching rules as [JsInjector].
     */
    fun filterLessonsForCourses(
        allLessons: List<Lesson>,
        courses: List<String>
    ): List<Lesson> {
        if (courses.isEmpty() || allLessons.isEmpty()) return emptyList()
        return allLessons.mapNotNull { lesson ->
            val candidateText = lesson.subject.ifBlank {
                lesson.info.ifBlank { lesson.course }
            }
            val displayText = lesson.info.ifBlank { lesson.course }
            if (!textMatchesCourses(candidateText, courses, lesson.teacher)) {
                return@mapNotNull null
            }
            val matchedName = extractMatchedCourseName(displayText, courses)
                .ifBlank { extractMatchedCourseName(candidateText, courses) }
                .ifBlank { lesson.course }
            lesson.copy(course = matchedName)
        }
    }
}
