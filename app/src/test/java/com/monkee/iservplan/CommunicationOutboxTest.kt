package com.monkee.iservplan

import com.monkee.iservplan.data.communication.CommunicationCodec
import com.monkee.iservplan.data.communication.OutboxItem
import com.monkee.iservplan.data.communication.OutboxKind
import com.monkee.iservplan.data.communication.OutboxLogic
import com.monkee.iservplan.data.communication.OutboxStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommunicationOutboxTest {

    private val now = 1_800_000_000_000L

    private fun scheduled(id: String = "out_1"): OutboxItem = OutboxLogic.createScheduled(
        id = id,
        kind = OutboxKind.MAIL,
        targetId = "frau.mueller@amgsnet.de",
        targetLabel = "Frau Müller",
        subject = "Klausur",
        body = "Bitte Taschenrechner mitbringen.",
        replyToId = null,
        scheduledAtMillis = now + 60_000L,
        nowMillis = now
    )

    @Test
    fun `new outbox item is scheduled`() {
        val item = scheduled()
        assertEquals(OutboxStatus.SCHEDULED, item.status)
        assertEquals(0, item.attempts)
    }

    @Test
    fun `beginSend moves scheduled to sending and increments attempts`() {
        val sending = OutboxLogic.beginSend(scheduled(), now)
        assertNotNull(sending)
        assertEquals(OutboxStatus.SENDING, sending!!.status)
        assertEquals(1, sending.attempts)
        assertEquals(now, sending.sendingStartedAtMillis)
    }

    @Test
    fun `duplicate beginSend is rejected`() {
        val sending = OutboxLogic.beginSend(scheduled(), now)!!
        assertNull(OutboxLogic.beginSend(sending, now + 1000L))
        // Simulating two workers that read the same SCHEDULED snapshot: only the persisted SENDING state is sent.
        assertEquals(OutboxStatus.SENDING, OutboxLogic.beginSend(scheduled(), now + 1000L)!!.status)
    }

    @Test
    fun `confirmSent requires sending state`() {
        val sending = OutboxLogic.beginSend(scheduled(), now)!!
        assertEquals(OutboxStatus.SENT, OutboxLogic.confirmSent(sending)!!.status)
        assertNull(OutboxLogic.confirmSent(scheduled()))
        assertNull(OutboxLogic.confirmSent(scheduled().copy(status = OutboxStatus.SENT)))
    }

    @Test
    fun `markFailed moves sending to failed`() {
        val sending = OutboxLogic.beginSend(scheduled(), now)!!
        val failed = OutboxLogic.markFailed(sending, "Server nicht erreichbar")!!
        assertEquals(OutboxStatus.FAILED, failed.status)
        assertEquals("Server nicht erreichbar", failed.lastError)
        assertNull(OutboxLogic.markFailed(scheduled(), "x"))
    }

    @Test
    fun `retry only works for failed items with attempts left`() {
        val failed = OutboxLogic.markFailed(OutboxLogic.beginSend(scheduled(), now)!!, "err")!!
        assertEquals(OutboxStatus.SCHEDULED, OutboxLogic.retry(failed)!!.status)
        assertNull(OutboxLogic.retry(scheduled()))
        val exhausted = failed.copy(attempts = OutboxLogic.MAX_RETRIES)
        assertNull(OutboxLogic.retry(exhausted))
    }

    @Test
    fun `cancel only works before sending started`() {
        assertEquals(OutboxStatus.CANCELLED, OutboxLogic.cancel(scheduled())!!.status)
        val sending = OutboxLogic.beginSend(scheduled(), now)!!
        assertNull(OutboxLogic.cancel(sending))
        val unknown = OutboxLogic.markUnknown(sending, "x")!!
        assertNull(OutboxLogic.cancel(unknown))
        val failed = OutboxLogic.markFailed(sending, "x")!!
        assertEquals(OutboxStatus.CANCELLED, OutboxLogic.cancel(failed)!!.status)
    }

    @Test
    fun `ambiguous send becomes unknown and is never retried automatically`() {
        val sending = OutboxLogic.beginSend(scheduled(), now)!!
        val unknown = OutboxLogic.markUnknown(sending, "Timeout")!!
        assertEquals(OutboxStatus.UNKNOWN, unknown.status)
        assertNull(OutboxLogic.retry(unknown))
        assertNull(OutboxLogic.beginSend(unknown, now + 5000))
        assertFalse(OutboxLogic.isDue(unknown, now + 5000))
    }

    @Test
    fun `resolveUnknown requires user decision and only works on unknown`() {
        val sending = OutboxLogic.beginSend(scheduled(), now)!!
        val unknown = OutboxLogic.markUnknown(sending, "Timeout")!!
        assertEquals(OutboxStatus.SENT, OutboxLogic.resolveUnknown(unknown, true)!!.status)
        assertEquals(OutboxStatus.FAILED, OutboxLogic.resolveUnknown(unknown, false)!!.status)
        assertNull(OutboxLogic.resolveUnknown(sending, true))
    }

    @Test
    fun `stale sending lease becomes unknown but fresh lease stays sending`() {
        val sending = OutboxLogic.beginSend(scheduled(), now)!!
        assertEquals(
            OutboxStatus.SENDING,
            OutboxLogic.recoverStaleSending(sending, now + OutboxLogic.SENDING_LEASE_MS - 1).status
        )
        assertEquals(
            OutboxStatus.UNKNOWN,
            OutboxLogic.recoverStaleSending(sending, now + OutboxLogic.SENDING_LEASE_MS + 1).status
        )
        assertEquals(OutboxStatus.SCHEDULED, OutboxLogic.recoverStaleSending(scheduled(), now + 999_999).status)
    }

    @Test
    fun `interrupted sending is recovered as unknown`() {
        val sending = OutboxLogic.beginSend(scheduled(), now)!!
        assertEquals(OutboxStatus.UNKNOWN, OutboxLogic.recoverInterruptedSending(sending).status)
    }

    @Test
    fun `isDue only for scheduled items at or after their time`() {
        val item = scheduled()
        assertFalse(OutboxLogic.isDue(item, now + 59_999))
        assertTrue(OutboxLogic.isDue(item, now + 60_000))
        assertFalse(OutboxLogic.isDue(item.copy(status = OutboxStatus.SENDING), now + 60_000))
    }

    @Test
    fun `reschedule is only allowed for editable states and clears failure`() {
        val failed = OutboxLogic.markFailed(OutboxLogic.beginSend(scheduled(), now)!!, "err")!!
        val moved = OutboxLogic.reschedule(failed, now + 300_000L)!!
        assertEquals(OutboxStatus.SCHEDULED, moved.status)
        assertNull(moved.lastError)
        assertEquals(now + 300_000L, moved.scheduledAtMillis)
        assertNull(OutboxLogic.reschedule(scheduled().copy(status = OutboxStatus.SENT), now + 1))
        assertNull(OutboxLogic.reschedule(scheduled().copy(status = OutboxStatus.UNKNOWN), now + 1))
    }

    @Test
    fun `sendNow schedules an immediate execution`() {
        val item = OutboxLogic.sendNow(scheduled())!!
        assertEquals(0L, item.scheduledAtMillis)
        assertEquals(OutboxStatus.SCHEDULED, item.status)
        assertNull(OutboxLogic.sendNow(scheduled().copy(status = OutboxStatus.SENDING)))
    }

    @Test
    fun `codec roundtrip preserves outbox fields`() {
        val sending = OutboxLogic.beginSend(scheduled("abc"), now + 123)!!
        val unknown = OutboxLogic.markUnknown(sending, "Timeout")!!
        val items = listOf(scheduled("a"), unknown, scheduled("c").copy(status = OutboxStatus.SENT))
        val decoded = CommunicationCodec.decodeOutbox(CommunicationCodec.encodeOutbox(items))
        assertEquals(items, decoded)
        assertTrue(CommunicationCodec.decodeOutbox("not json").isEmpty())
    }

    @Test
    fun `status labels are German`() {
        assertEquals("Geplant", OutboxLogic.statusLabel(OutboxStatus.SCHEDULED))
        assertEquals("Wird gesendet", OutboxLogic.statusLabel(OutboxStatus.SENDING))
        assertEquals("Gesendet", OutboxLogic.statusLabel(OutboxStatus.SENT))
        assertEquals("Fehlgeschlagen", OutboxLogic.statusLabel(OutboxStatus.FAILED))
        assertEquals("Status unbekannt", OutboxLogic.statusLabel(OutboxStatus.UNKNOWN))
        assertEquals("Abgebrochen", OutboxLogic.statusLabel(OutboxStatus.CANCELLED))
    }

    @Test
    fun `scheduling notice explains device and server dependency`() {
        val notice = OutboxLogic.schedulingNotice()
        assertTrue(notice.contains("eingeschaltet"))
        assertTrue(notice.contains("IServ-Server"))
    }
}
