package com.monkee.iservplan.data.communication

import com.monkee.iservplan.data.AbWeekCalendar
import com.monkee.iservplan.data.HolidayPeriod
import com.monkee.iservplan.data.PlanParser
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.LessonStatus
import com.monkee.iservplan.model.WednesdayAbConfig
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class DigestNotificationKind {
    MAIL,
    CHANNEL
}

data class DigestNotification(
    val id: String,
    val kind: DigestNotificationKind,
    val sender: String,
    val title: String,
    val preview: String,
    val conversationId: String,
    val receivedAtMillis: Long,
    val isUrgent: Boolean = false
)

data class DigestBucket(
    val notifyAtMillis: Long,
    val notifications: List<DigestNotification>
) {
    val count: Int get() = notifications.size
}

private data class TimedLesson(
    val lesson: Lesson,
    val start: LocalDateTime,
    val end: LocalDateTime
)

/**
 * Unterrichtsmodus / Pausen-Digest:
 * During active lessons incoming mail and channel notifications are held and delivered as one
 * grouped notification at the next break. Urgent/security notifications and allow-listed senders
 * are never held.
 */
object DigestLogic {

    val DEFAULT_ZONE: ZoneId = SchedulingLogic.DEFAULT_ZONE
    private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm")

    private fun parseDate(raw: String): LocalDate? {
        val parts = raw.trim().split(".")
        if (parts.size != 3) return null
        return try {
            LocalDate.of(parts[2].toInt(), parts[1].toInt(), parts[0].toInt())
        } catch (_: Exception) {
            null
        }
    }

    private fun timedLessonsForDate(
        lessons: List<Lesson>,
        date: LocalDate,
        wednesdayAbConfig: WednesdayAbConfig,
        holidays: List<HolidayPeriod>
    ): List<TimedLesson> {
        val germanDay = SchedulingLogic.germanDayName(date.dayOfWeek)
        val shortDate = String.format(Locale.GERMAN, "%02d.%02d", date.dayOfMonth, date.monthValue)
        val raw = lessons.filter { lesson ->
            if (lesson.status == LessonStatus.CANCELLED) return@filter false
            val explicit = parseDate(lesson.date)
            if (explicit != null) {
                explicit == date
            } else {
                val d = lesson.day.trim()
                d.equals(germanDay, ignoreCase = true) ||
                    d.startsWith(germanDay, ignoreCase = true) ||
                    d.contains(shortDate)
            }
        }
        val active = if (date.dayOfWeek == DayOfWeek.WEDNESDAY) {
            PlanParser.applyWednesdayAbFilter(raw, date, wednesdayAbConfig, holidays)
        } else {
            raw
        }
        return active.mapNotNull { lesson ->
            val info = PlanParser.resolvePeriodTime(lesson.period)
            if (info.startTime.isBlank()) return@mapNotNull null
            val start = runCatching { LocalTime.parse(info.startTime, TIME_FORMAT) }.getOrNull() ?: return@mapNotNull null
            val end = if (info.endTime.isNotBlank()) {
                runCatching { LocalTime.parse(info.endTime, TIME_FORMAT) }.getOrNull() ?: start.plusMinutes(45)
            } else {
                start.plusMinutes(45)
            }
            TimedLesson(
                lesson = lesson,
                start = LocalDateTime.of(date, start),
                end = LocalDateTime.of(date, end)
            )
        }.sortedBy { it.start }
    }

    /** Finds the lesson that contains [now], or null when the student is in a break/free period. */
    fun currentLesson(
        lessons: List<Lesson>,
        now: ZonedDateTime,
        wednesdayAbConfig: WednesdayAbConfig = WednesdayAbConfig(),
        holidays: List<HolidayPeriod> = AbWeekCalendar.DEFAULT_HOLIDAYS
    ): Lesson? {
        val local = now.toLocalDateTime()
        return timedLessonsForDate(lessons, now.toLocalDate(), wednesdayAbConfig, holidays)
            .firstOrNull { !local.isBefore(it.start) && local.isBefore(it.end) }
            ?.lesson
    }

    fun isLessonActive(
        lessons: List<Lesson>,
        now: ZonedDateTime,
        wednesdayAbConfig: WednesdayAbConfig = WednesdayAbConfig(),
        holidays: List<HolidayPeriod> = AbWeekCalendar.DEFAULT_HOLIDAYS
    ): Boolean = currentLesson(lessons, now, wednesdayAbConfig, holidays) != null

    /**
     * Returns the start of the next break after [now]. If [now] is in a lesson this is the end of
     * the current lesson (or the end of the current block when another lesson starts immediately).
     * If [now] is not in a lesson, the next upcoming break is returned (or null).
     */
    fun nextBreakStart(
        lessons: List<Lesson>,
        now: ZonedDateTime,
        wednesdayAbConfig: WednesdayAbConfig = WednesdayAbConfig(),
        holidays: List<HolidayPeriod> = AbWeekCalendar.DEFAULT_HOLIDAYS
    ): LocalDateTime? {
        val local = now.toLocalDateTime()
        val today = timedLessonsForDate(lessons, now.toLocalDate(), wednesdayAbConfig, holidays)
        val currentIndex = today.indexOfFirst { !local.isBefore(it.start) && local.isBefore(it.end) }
        if (currentIndex >= 0) {
            // If another lesson follows immediately, find the first real gap after it.
            var index = currentIndex
            while (index < today.lastIndex && !today[index + 1].start.isAfter(today[index].end)) {
                index++
            }
            return today[index].end
        }
        // Not in a lesson: find the next gap that starts in the future today.
        for (i in 0 until today.lastIndex) {
            val end = today[i].end
            val nextStart = today[i + 1].start
            if (nextStart.isAfter(end) && end.isAfter(local)) return end
        }
        return null
    }

    fun shouldHold(
        digestEnabled: Boolean,
        isInLesson: Boolean,
        isUrgent: Boolean,
        sender: String,
        allowList: Set<String>
    ): Boolean {
        if (!digestEnabled) return false
        if (!isInLesson) return false
        if (isUrgent) return false
        val normalized = sender.trim().lowercase()
        if (normalized.isNotEmpty() && allowList.any { it.trim().lowercase() == normalized }) return false
        return true
    }

    fun bucketNotifications(
        held: List<DigestNotification>,
        now: ZonedDateTime,
        lessons: List<Lesson>,
        digestEnabled: Boolean,
        allowList: Set<String>,
        wednesdayAbConfig: WednesdayAbConfig = WednesdayAbConfig(),
        holidays: List<HolidayPeriod> = AbWeekCalendar.DEFAULT_HOLIDAYS
    ): List<DigestBucket> {
        if (held.isEmpty()) return emptyList()
        val inLesson = digestEnabled && isLessonActive(lessons, now, wednesdayAbConfig, holidays)
        val deliverImmediately = held.filter {
            !shouldHold(
                digestEnabled = digestEnabled,
                isInLesson = inLesson,
                isUrgent = it.isUrgent,
                sender = it.sender,
                allowList = allowList
            )
        }
        val delayed = held.filter {
            shouldHold(
                digestEnabled = digestEnabled,
                isInLesson = inLesson,
                isUrgent = it.isUrgent,
                sender = it.sender,
                allowList = allowList
            )
        }
        val buckets = ArrayList<DigestBucket>()
        if (deliverImmediately.isNotEmpty()) {
            buckets.add(DigestBucket(now.toInstant().toEpochMilli(), deliverImmediately))
        }
        if (delayed.isNotEmpty()) {
            val breakAt = nextBreakStart(lessons, now, wednesdayAbConfig, holidays)
            val notifyAt = (breakAt ?: now.toLocalDateTime())
                .atZone(now.zone)
                .toInstant()
                .toEpochMilli()
                .coerceAtLeast(now.toInstant().toEpochMilli())
            buckets.add(DigestBucket(notifyAt, delayed))
        }
        return buckets
    }

    fun formatDigestTitle(count: Int): String =
        if (count == 1) "1 neue Nachricht in der Pause" else "$count neue Nachrichten in der Pause"
}
