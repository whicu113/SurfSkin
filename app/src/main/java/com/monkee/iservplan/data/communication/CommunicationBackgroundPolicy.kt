package com.monkee.iservplan.data.communication

/**
 * Debug-only fault injection mode. It is honoured only in debuggable builds and only for
 * demo-mode sends, so it can never affect a real server delivery.
 */
enum class CommunicationFaultMode(val label: String) {
    NONE("Aus"),
    FAILED("FAILED"),
    UNKNOWN("UNKNOWN")
}

/** One persisted background task that should be (re-)armed with a delay. */
data class PendingCommunicationWork(
    val id: String,
    val delayMillis: Long
)

sealed interface SnoozeWorkerDecision {
    data object Missing : SnoozeWorkerDecision
    data object Restore : SnoozeWorkerDecision
    data class Reschedule(val delayMillis: Long) : SnoozeWorkerDecision
}

sealed interface ReminderWorkerDecision {
    data object Drop : ReminderWorkerDecision
    data object Fire : ReminderWorkerDecision
    data class Reschedule(val delayMillis: Long) : ReminderWorkerDecision
}

/**
 * Pure planning rules for background communication work.
 *
 * Keeping these decisions independent of Android lets unit tests cover clock changes,
 * app restarts, Doze retries and the debug fault-injection paths.
 */
object CommunicationWorkPolicy {

    /**
     * Returns the delay until a scheduled outbox item becomes due, or 0 when it may be sent now.
     * A positive value must prevent sending early (for example after a clock change).
     */
    fun outboxDeferralMillis(item: OutboxItem, nowMillis: Long): Long {
        if (item.status != OutboxStatus.SCHEDULED) return 0L
        return (item.scheduledAtMillis - nowMillis).coerceAtLeast(0L)
    }

    /** All outbox items that need an armed WorkManager job after boot, app start or a clock change. */
    fun outboxWork(items: List<OutboxItem>, nowMillis: Long): List<PendingCommunicationWork> =
        items.mapNotNull { item ->
            when (item.status) {
                OutboxStatus.SCHEDULED -> PendingCommunicationWork(
                    id = item.id,
                    delayMillis = outboxDeferralMillis(item, nowMillis)
                )
                // A worker that finds SENDING recovers it to UNKNOWN immediately.
                OutboxStatus.SENDING -> PendingCommunicationWork(item.id, 0L)
                OutboxStatus.SENT,
                OutboxStatus.FAILED,
                OutboxStatus.UNKNOWN,
                OutboxStatus.CANCELLED -> null
            }
        }

    /** Pending (not yet expired) snoozes that must keep their restore worker. */
    fun snoozeWork(items: List<SnoozeItem>, nowMillis: Long): List<PendingCommunicationWork> =
        items.filter { it.snoozeUntilMillis > nowMillis }
            .sortedBy { it.snoozeUntilMillis }
            .map { PendingCommunicationWork(it.id, it.snoozeUntilMillis - nowMillis) }

    /** All stored reminders; due reminders use delay 0 so they fire as soon as possible. */
    fun reminderWork(items: List<LocalReminder>, nowMillis: Long): List<PendingCommunicationWork> =
        items.map { reminder ->
            PendingCommunicationWork(
                id = reminder.id,
                delayMillis = (reminder.remindAtMillis - nowMillis).coerceAtLeast(0L)
            )
        }

    fun snoozeDecision(snooze: SnoozeItem?, nowMillis: Long): SnoozeWorkerDecision {
        if (snooze == null) return SnoozeWorkerDecision.Missing
        return if (snooze.snoozeUntilMillis <= nowMillis) {
            SnoozeWorkerDecision.Restore
        } else {
            SnoozeWorkerDecision.Reschedule(snooze.snoozeUntilMillis - nowMillis)
        }
    }

    fun reminderDecision(reminder: LocalReminder?, nowMillis: Long): ReminderWorkerDecision {
        if (reminder == null) return ReminderWorkerDecision.Drop
        return if (reminder.remindAtMillis <= nowMillis) {
            ReminderWorkerDecision.Fire
        } else {
            ReminderWorkerDecision.Reschedule(reminder.remindAtMillis - nowMillis)
        }
    }

    /**
     * Applies the debug fault injection to a SENDING item. Returns null when no fault is active.
     * FAILED and UNKNOWN are only accepted from the SENDING state, matching the outbox state machine.
     */
    fun forcedFaultOutcome(sending: OutboxItem, mode: CommunicationFaultMode): OutboxItem? =
        when (mode) {
            CommunicationFaultMode.NONE -> null
            CommunicationFaultMode.FAILED -> OutboxLogic.markFailed(
                sending,
                "Fault-Injection: Versand fehlgeschlagen"
            )
            CommunicationFaultMode.UNKNOWN -> OutboxLogic.markUnknown(
                sending,
                "Fault-Injection: Zustellung unklar"
            )
        }
}
