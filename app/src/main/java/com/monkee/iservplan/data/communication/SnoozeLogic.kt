package com.monkee.iservplan.data.communication

import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

enum class SnoozeKind {
    MAIL,
    CHANNEL
}

data class SnoozeItem(
    val id: String,
    val kind: SnoozeKind,
    val itemId: String,
    val conversationId: String,
    val title: String,
    val preview: String,
    val targetLabel: String,
    val snoozeUntilMillis: Long,
    val originalPosition: Int = 0,
    val createdAtMillis: Long = 0L
) {
    val isMail: Boolean get() = kind == SnoozeKind.MAIL
}

data class SnoozePreset(
    val label: String,
    val epochMillis: Long
)

/**
 * Pure snooze semantics: hides an item, stores its origin, restores it sorted to the top on expiry
 * (newest expiry first), supports cancellation and reply-based cancellation for mail.
 */
object SnoozeLogic {

    val DEFAULT_ZONE: ZoneId = SchedulingLogic.DEFAULT_ZONE

    fun snooze(
        id: String,
        kind: SnoozeKind,
        itemId: String,
        conversationId: String,
        title: String,
        preview: String,
        targetLabel: String,
        untilMillis: Long,
        originalPosition: Int,
        nowMillis: Long
    ): SnoozeItem = SnoozeItem(
        id = id,
        kind = kind,
        itemId = itemId,
        conversationId = conversationId,
        title = title,
        preview = preview,
        targetLabel = targetLabel,
        snoozeUntilMillis = untilMillis,
        originalPosition = originalPosition,
        createdAtMillis = nowMillis
    )

    fun isExpired(item: SnoozeItem, nowMillis: Long): Boolean =
        nowMillis >= item.snoozeUntilMillis

    fun dueItems(items: List<SnoozeItem>, nowMillis: Long): List<SnoozeItem> =
        items.filter { isExpired(it, nowMillis) }.sortedByDescending { it.snoozeUntilMillis }

    fun pendingItems(items: List<SnoozeItem>, nowMillis: Long): List<SnoozeItem> =
        items.filter { !isExpired(it, nowMillis) }.sortedBy { it.snoozeUntilMillis }

    /**
     * Splits into still snoozed items and restored items. Restored items are ordered so that
     * the most recently due item comes first (restored "to the top").
     */
    fun restore(items: List<SnoozeItem>, nowMillis: Long): Pair<List<SnoozeItem>, List<SnoozeItem>> {
        val pending = items.filter { !isExpired(it, nowMillis) }
        val due = items.filter { isExpired(it, nowMillis) }.sortedByDescending { it.snoozeUntilMillis }
        return pending to due
    }

    fun cancel(items: List<SnoozeItem>, snoozeId: String): List<SnoozeItem> =
        items.filterNot { it.id == snoozeId }

    /**
     * Cancels a snoozed mail when a new message arrives in the same conversation.
     * Reply detection is only called with information the backend actually provides.
     */
    fun cancelForIncomingMail(items: List<SnoozeItem>, conversationId: String): Pair<List<SnoozeItem>, List<SnoozeItem>> {
        val cancelled = items.filter { it.kind == SnoozeKind.MAIL && it.conversationId == conversationId }
        val remaining = items.filterNot { it.kind == SnoozeKind.MAIL && it.conversationId == conversationId }
        return remaining to cancelled
    }

    fun computePresets(now: ZonedDateTime): List<SnoozePreset> {
        val zone = now.zone
        val nowLocal = now.toLocalDateTime()

        val laterToday = LocalDateTime.of(
            nowLocal.toLocalDate(),
            if (nowLocal.toLocalTime().isBefore(LocalTime.of(18, 0))) LocalTime.of(18, 0) else LocalTime.of(20, 0)
        ).let { if (it.isAfter(nowLocal)) it else LocalDateTime.of(nowLocal.toLocalDate().plusDays(1), LocalTime.of(8, 0)) }

        val tomorrowMorning = LocalDateTime.of(nowLocal.toLocalDate().plusDays(1), LocalTime.of(8, 0))

        val weekendBase = nowLocal.toLocalDate().with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY))
        var weekendDate = weekendBase
        var monday = LocalDateTime.of(weekendDate, LocalTime.of(8, 0))
        if (!monday.isAfter(nowLocal)) {
            weekendDate = weekendDate.plusWeeks(1)
            monday = LocalDateTime.of(weekendDate, LocalTime.of(8, 0))
        }

        return listOf(
            SnoozePreset("Später heute", laterToday.atZone(zone).toInstant().toEpochMilli()),
            SnoozePreset("Morgen um 08:00", tomorrowMorning.atZone(zone).toInstant().toEpochMilli()),
            SnoozePreset("Montag um 08:00", monday.atZone(zone).toInstant().toEpochMilli())
        )
    }

    fun formatSnoozeUntil(epochMillis: Long, zone: ZoneId = DEFAULT_ZONE): String =
        SchedulingLogic.formatSchedule(epochMillis, zone)
}
