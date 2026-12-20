package com.monkee.iservplan

import com.monkee.iservplan.data.communication.CommunicationFaultMode
import com.monkee.iservplan.data.communication.CommunicationWorkPolicy
import com.monkee.iservplan.data.communication.LocalReminder
import com.monkee.iservplan.data.communication.OutboxItem
import com.monkee.iservplan.data.communication.OutboxKind
import com.monkee.iservplan.data.communication.OutboxLogic
import com.monkee.iservplan.data.communication.OutboxStatus
import com.monkee.iservplan.data.communication.RearmPolicy
import com.monkee.iservplan.data.communication.ReminderWorkerDecision
import com.monkee.iservplan.data.communication.SnoozeItem
import com.monkee.iservplan.data.communication.SnoozeKind
import com.monkee.iservplan.data.communication.SnoozeLogic
import com.monkee.iservplan.data.communication.SnoozeWorkerDecision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CommunicationBackgroundPolicyTest {

    private val now = 1_800_000_000_000L

    private fun scheduled(id: String = "out_1", at: Long = now + 60_000L): OutboxItem =
        OutboxLogic.createScheduled(
            id = id,
            kind = OutboxKind.MAIL,
            targetId = "frau.mueller@amgsnet.de",
            targetLabel = "Frau Müller",
            subject = "Test",
            body = "Demo",
            replyToId = null,
            scheduledAtMillis = at,
            nowMillis = now
        )

    private fun snooze(id: String = "snz_1", until: Long = now + 60_000L): SnoozeItem =
        SnoozeLogic.snooze(
            id = id,
            kind = SnoozeKind.MAIL,
            itemId = "mail_1",
            conversationId = "thread_klausur",
            title = "Klausur",
            preview = "Vorschau",
            targetLabel = "Frau Müller",
            untilMillis = until,
            originalPosition = 0,
            nowMillis = now
        )

    private fun reminder(id: String = "rem_1", at: Long = now + 60_000L): LocalReminder =
        LocalReminder(
            id = id,
            title = "Test-Erinnerung",
            sourceText = "Hintergrundtest",
            date = LocalDate.of(2027, 1, 14),
            remindAtMillis = at,
            createdAtMillis = now
        )

    @Test
    fun `early outbox work is deferred instead of sent before its scheduled time`() {
        val item = scheduled(at = now + 60_000L)
        assertEquals(60_000L, CommunicationWorkPolicy.outboxDeferralMillis(item, now))
        // A worker woken early after a clock change must not send; it re-arms after the delay.
        assertTrue(CommunicationWorkPolicy.outboxDeferralMillis(item, now + 59_999L) > 0L)
        assertEquals(0L, CommunicationWorkPolicy.outboxDeferralMillis(item, now + 60_000L))
        assertEquals(0L, CommunicationWorkPolicy.outboxDeferralMillis(item.copy(status = OutboxStatus.SENDING), now))
    }

    @Test
    fun `rearm policy restores scheduled and sending outbox items only`() {
        val items = listOf(
            scheduled("future", at = now + 120_000L),
            scheduled("due", at = now - 1_000L),
            scheduled("sending", at = now - 5_000L).copy(
                status = OutboxStatus.SENDING,
                sendingStartedAtMillis = now - 5_000L
            ),
            scheduled("failed").copy(status = OutboxStatus.FAILED),
            scheduled("unknown").copy(status = OutboxStatus.UNKNOWN),
            scheduled("sent").copy(status = OutboxStatus.SENT),
            scheduled("cancelled").copy(status = OutboxStatus.CANCELLED)
        )
        val work = CommunicationWorkPolicy.outboxWork(items, now).associate { it.id to it.delayMillis }
        assertEquals(setOf("future", "due", "sending"), work.keys)
        assertEquals(120_000L, work["future"])
        assertEquals(0L, work["due"])
        assertEquals(0L, work["sending"])
    }

    @Test
    fun `snooze worker reschedules instead of creating a reminder when clock moved backwards`() {
        val item = snooze(until = now + 90_000L)
        val decision = CommunicationWorkPolicy.snoozeDecision(item, now)
        assertEquals(SnoozeWorkerDecision.Reschedule(90_000L), decision)
        assertEquals(SnoozeWorkerDecision.Restore, CommunicationWorkPolicy.snoozeDecision(item, now + 90_000L))
        assertEquals(SnoozeWorkerDecision.Missing, CommunicationWorkPolicy.snoozeDecision(null, now))
    }

    @Test
    fun `rearm policy keeps only pending snoozes and gives expired ones no job`() {
        val items = listOf(
            snooze("future", until = now + 30_000L),
            snooze("later", until = now + 60_000L),
            snooze("expired", until = now - 1_000L),
            snooze("exact", until = now)
        )
        val work = CommunicationWorkPolicy.snoozeWork(items, now)
        assertEquals(listOf("future", "later"), work.map { it.id })
        assertEquals(listOf(30_000L, 60_000L), work.map { it.delayMillis })
    }

    @Test
    fun `reminder worker fires when due and reschedules early instead of dropping it`() {
        val item = reminder(at = now + 45_000L)
        assertEquals(
            ReminderWorkerDecision.Reschedule(45_000L),
            CommunicationWorkPolicy.reminderDecision(item, now)
        )
        assertEquals(
            ReminderWorkerDecision.Fire,
            CommunicationWorkPolicy.reminderDecision(item, now + 45_000L)
        )
        assertEquals(
            ReminderWorkerDecision.Drop,
            CommunicationWorkPolicy.reminderDecision(null, now)
        )
    }

    @Test
    fun `rearm policy includes due reminders with zero delay`() {
        val work = CommunicationWorkPolicy.reminderWork(
            listOf(reminder("due", at = now - 500L), reminder("future", at = now + 20_000L)),
            now
        )
        assertEquals(listOf("due", "future"), work.map { it.id })
        assertEquals(listOf(0L, 20_000L), work.map { it.delayMillis })
    }

    @Test
    fun `fault injection FAILED marks item failed with the debug reason`() {
        val sending = OutboxLogic.beginSend(scheduled(), now)!!
        val failed = CommunicationWorkPolicy.forcedFaultOutcome(sending, CommunicationFaultMode.FAILED)
        assertNotNull(failed)
        assertEquals(OutboxStatus.FAILED, failed!!.status)
        assertTrue(failed.lastError!!.startsWith("Fault-Injection"))
        assertNull(CommunicationWorkPolicy.forcedFaultOutcome(scheduled(), CommunicationFaultMode.FAILED))
    }

    @Test
    fun `fault injection UNKNOWN produces an ambiguous state that is never retried automatically`() {
        val sending = OutboxLogic.beginSend(scheduled(), now)!!
        val unknown = CommunicationWorkPolicy.forcedFaultOutcome(sending, CommunicationFaultMode.UNKNOWN)
        assertNotNull(unknown)
        assertEquals(OutboxStatus.UNKNOWN, unknown!!.status)
        assertNull(OutboxLogic.retry(unknown))
        assertNull(OutboxLogic.beginSend(unknown, now + 1_000L))
        assertFalse(OutboxLogic.isDue(unknown, now + 999_999L))
    }

    @Test
    fun `fault injection NONE leaves normal sending untouched`() {
        val sending = OutboxLogic.beginSend(scheduled(), now)!!
        assertNull(CommunicationWorkPolicy.forcedFaultOutcome(sending, CommunicationFaultMode.NONE))
        // Sanity: the normal SENDING state is still valid for confirmation.
        assertEquals(OutboxStatus.SENT, OutboxLogic.confirmSent(sending)!!.status)
    }

    @Test
    fun `rearm keeps existing work for SENDING so an in-flight send is not cancelled`() {
        val sending = scheduled().copy(status = OutboxStatus.SENDING, sendingStartedAtMillis = now)
        assertEquals(RearmPolicy.KEEP_EXISTING, CommunicationWorkPolicy.outboxRearmPolicy(sending))
        assertEquals(RearmPolicy.REPLACE, CommunicationWorkPolicy.outboxRearmPolicy(scheduled()))
    }

    @Test
    fun `snoozes without posted notification stay persisted`() {
        val all = listOf(
            snooze("due_delivered", until = now - 1_000L),
            snooze("due_missing_permission", until = now - 500L),
            snooze("future", until = now + 5_000L)
        )
        val kept = CommunicationWorkPolicy.snoozesToKeepAfterRestore(
            all = all,
            nowMillis = now,
            deliveredIds = setOf("due_delivered")
        )
        assertEquals(setOf("due_missing_permission", "future"), kept.map { it.id }.toSet())
    }

    @Test
    fun `reminder is only removed after a posted notification`() {
        assertFalse(CommunicationWorkPolicy.shouldRemoveReminderAfterNotify(false))
        assertTrue(CommunicationWorkPolicy.shouldRemoveReminderAfterNotify(true))
    }
}
