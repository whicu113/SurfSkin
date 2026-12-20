package com.monkee.iservplan

import com.monkee.iservplan.data.communication.CommunicationCodec
import com.monkee.iservplan.data.communication.DateDetector
import com.monkee.iservplan.data.communication.DetectedDate
import com.monkee.iservplan.data.communication.DigestLogic
import com.monkee.iservplan.data.communication.DigestNotification
import com.monkee.iservplan.data.communication.DigestNotificationKind
import com.monkee.iservplan.data.communication.SnoozeItem
import com.monkee.iservplan.data.communication.SnoozeKind
import com.monkee.iservplan.data.communication.SnoozeLogic
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.LessonStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class CommunicationSnoozeDigestDateTest {

    private val berlin: ZoneId = ZoneId.of("Europe/Berlin")
    private val nowMillis = 1_800_000_000_000L

    private fun lesson(day: String, period: String, status: LessonStatus = LessonStatus.NORMAL, course: String = "M3") =
        Lesson(day = day, period = period, course = course, subject = "Mathematik", teacher = "Mü", room = "2.11", status = status)

    private fun snooze(
        id: String,
        kind: SnoozeKind = SnoozeKind.MAIL,
        itemId: String = "mail_1",
        conversationId: String = "thread_1",
        until: Long = nowMillis + 60_000L
    ) = SnoozeLogic.snooze(
        id = id,
        kind = kind,
        itemId = itemId,
        conversationId = conversationId,
        title = "Klausur am 14.01.",
        preview = "Bitte Taschenrechner mitbringen.",
        targetLabel = "Frau Müller",
        untilMillis = until,
        originalPosition = 2,
        nowMillis = nowMillis
    )

    private fun notification(
        id: String,
        sender: String = "Frau Müller",
        kind: DigestNotificationKind = DigestNotificationKind.MAIL,
        urgent: Boolean = false
    ) = DigestNotification(
        id = id,
        kind = kind,
        sender = sender,
        title = "Titel",
        preview = "Vorschau",
        conversationId = "conv_$id",
        receivedAtMillis = nowMillis,
        isUrgent = urgent
    )

    // ── Snooze ──────────────────────────────────────────────────────────

    @Test
    fun `pending snoozed item is hidden from due list`() {
        val item = snooze("s1")
        assertFalse(SnoozeLogic.isExpired(item, nowMillis))
        assertTrue(SnoozeLogic.dueItems(listOf(item), nowMillis).isEmpty())
        assertEquals(1, SnoozeLogic.pendingItems(listOf(item), nowMillis).size)
    }

    @Test
    fun `snooze expires exactly at its target time`() {
        val item = snooze("s1")
        assertFalse(SnoozeLogic.isExpired(item, nowMillis + 59_999L))
        assertTrue(SnoozeLogic.isExpired(item, nowMillis + 60_000L))
    }

    @Test
    fun `restore splits pending and due and puts most recent expiry on top`() {
        val pending = snooze("s_pending", until = nowMillis + 500_000L)
        val older = snooze("s_old", until = nowMillis + 10_000L)
        val newer = snooze("s_new", until = nowMillis + 40_000L)
        val (stillPending, restored) = SnoozeLogic.restore(listOf(pending, older, newer), nowMillis + 60_000L)
        assertEquals(listOf("s_pending"), stillPending.map { it.id })
        assertEquals(listOf("s_new", "s_old"), restored.map { it.id })
    }

    @Test
    fun `cancel removes only the matching snooze`() {
        val a = snooze("s1")
        val b = snooze("s2", itemId = "mail_2")
        assertEquals(listOf("s2"), SnoozeLogic.cancel(listOf(a, b), "s1").map { it.id })
    }

    @Test
    fun `incoming mail in same conversation cancels snooze but channel snooze stays`() {
        val mailSnooze = snooze("s1", kind = SnoozeKind.MAIL, conversationId = "thread_klausur")
        val otherMail = snooze("s2", kind = SnoozeKind.MAIL, conversationId = "thread_other")
        val channelSnooze = snooze("s3", kind = SnoozeKind.CHANNEL, conversationId = "ch_12a")
        val (remaining, cancelled) = SnoozeLogic.cancelForIncomingMail(
            listOf(mailSnooze, otherMail, channelSnooze),
            "thread_klausur"
        )
        assertEquals(listOf("s1"), cancelled.map { it.id })
        assertEquals(listOf("s2", "s3"), remaining.map { it.id })
    }

    @Test
    fun `snooze presets are all in the future`() {
        val now = ZonedDateTime.of(2026, 11, 10, 14, 0, 0, 0, berlin)
        val presets = SnoozeLogic.computePresets(now)
        assertEquals(3, presets.size)
        presets.forEach { preset ->
            assertTrue(preset.epochMillis > now.toInstant().toEpochMilli())
        }
        assertTrue(presets.any { it.label == "Morgen um 08:00" })
        assertTrue(presets.any { it.label == "Montag um 08:00" })
    }

    @Test
    fun `snooze codec roundtrip preserves fields`() {
        val items = listOf(
            snooze("s1"),
            snooze("s2", kind = SnoozeKind.CHANNEL, itemId = "ch_12a", conversationId = "ch_12a", until = nowMillis + 999_000L)
        )
        assertEquals(items, CommunicationCodec.decodeSnoozes(CommunicationCodec.encodeSnoozes(items)))
    }

    // ── Unterrichtsmodus / Digest ───────────────────────────────────────

    @Test
    fun `lesson is active between start and end`() {
        val lessons = listOf(lesson("Dienstag", "1"))
        val tuesday = LocalDate.of(2026, 11, 10)
        val inLesson = ZonedDateTime.of(tuesday.atTime(8, 0), berlin)
        val beforeLesson = ZonedDateTime.of(tuesday.atTime(7, 30), berlin)
        val afterLesson = ZonedDateTime.of(tuesday.atTime(8, 40), berlin)
        assertNotNull(DigestLogic.currentLesson(lessons, inLesson, holidays = emptyList()))
        assertTrue(DigestLogic.isLessonActive(lessons, inLesson, holidays = emptyList()))
        assertFalse(DigestLogic.isLessonActive(lessons, beforeLesson, holidays = emptyList()))
        assertFalse(DigestLogic.isLessonActive(lessons, afterLesson, holidays = emptyList()))
    }

    @Test
    fun `cancelled lesson does not activate Unterrichtsmodus`() {
        val lessons = listOf(lesson("Dienstag", "1", status = LessonStatus.CANCELLED))
        val tuesday = LocalDate.of(2026, 11, 10)
        val inLesson = ZonedDateTime.of(tuesday.atTime(8, 0), berlin)
        assertFalse(DigestLogic.isLessonActive(lessons, inLesson, holidays = emptyList()))
    }

    @Test
    fun `next break is the end of the current lesson`() {
        val lessons = listOf(lesson("Dienstag", "1"), lesson("Dienstag", "3"))
        val inLesson = ZonedDateTime.of(LocalDate.of(2026, 11, 10).atTime(8, 0), berlin)
        val breakAt = DigestLogic.nextBreakStart(lessons, inLesson, holidays = emptyList())
        assertEquals(LocalDateTime.of(2026, 11, 10, 8, 40), breakAt)
    }

    @Test
    fun `double period break is detected after the block`() {
        val lessons = listOf(lesson("Dienstag", "3-4"), lesson("Dienstag", "5"))
        val inLesson = ZonedDateTime.of(LocalDate.of(2026, 11, 10).atTime(10, 0), berlin)
        val breakAt = DigestLogic.nextBreakStart(lessons, inLesson, holidays = emptyList())
        assertEquals(LocalDateTime.of(2026, 11, 10, 11, 15), breakAt)
    }

    @Test
    fun `shouldHold blocks urgent notifications and allow-listed senders`() {
        assertTrue(DigestLogic.shouldHold(true, true, false, "Frau Müller", emptySet()))
        assertFalse(DigestLogic.shouldHold(false, true, false, "Frau Müller", emptySet()))
        assertFalse(DigestLogic.shouldHold(true, false, false, "Frau Müller", emptySet()))
        assertFalse(DigestLogic.shouldHold(true, true, true, "Frau Müller", emptySet()))
        assertFalse(DigestLogic.shouldHold(true, true, false, "Sekretariat", setOf("sekretariat")))
    }

    @Test
    fun `digest buckets group held notifications until the next break`() {
        val lessons = listOf(lesson("Dienstag", "1"), lesson("Dienstag", "3"))
        val inLesson = ZonedDateTime.of(LocalDate.of(2026, 11, 10).atTime(8, 0), berlin)
        val held = listOf(notification("n1"), notification("n2", kind = DigestNotificationKind.CHANNEL))
        val buckets = DigestLogic.bucketNotifications(
            held = held,
            now = inLesson,
            lessons = lessons,
            digestEnabled = true,
            allowList = emptySet(),
            holidays = emptyList()
        )
        assertEquals(1, buckets.size)
        assertEquals(2, buckets[0].count)
        assertEquals(
            ZonedDateTime.of(LocalDateTime.of(2026, 11, 10, 8, 40), berlin).toInstant().toEpochMilli(),
            buckets[0].notifyAtMillis
        )
    }

    @Test
    fun `urgent and allow-listed notifications bypass the digest bucket`() {
        val lessons = listOf(lesson("Dienstag", "1"), lesson("Dienstag", "3"))
        val inLesson = ZonedDateTime.of(LocalDate.of(2026, 11, 10).atTime(8, 0), berlin)
        val held = listOf(
            notification("n1"),
            notification("n2", urgent = true),
            notification("n3", sender = "Sekretariat")
        )
        val buckets = DigestLogic.bucketNotifications(
            held = held,
            now = inLesson,
            lessons = lessons,
            digestEnabled = true,
            allowList = setOf("Sekretariat"),
            holidays = emptyList()
        )
        assertEquals(2, buckets.size)
        val immediate = buckets.first { it.notifyAtMillis == inLesson.toInstant().toEpochMilli() }
        val delayed = buckets.first { it.notifyAtMillis != inLesson.toInstant().toEpochMilli() }
        assertEquals(setOf("n2", "n3"), immediate.notifications.map { it.id }.toSet())
        assertEquals(setOf("n1"), delayed.notifications.map { it.id }.toSet())
    }

    @Test
    fun `notifications outside lessons are delivered immediately`() {
        val lessons = listOf(lesson("Dienstag", "1"))
        val breakTime = ZonedDateTime.of(LocalDate.of(2026, 11, 10).atTime(9, 0), berlin)
        val buckets = DigestLogic.bucketNotifications(
            held = listOf(notification("n1"), notification("n2")),
            now = breakTime,
            lessons = lessons,
            digestEnabled = true,
            allowList = emptySet(),
            holidays = emptyList()
        )
        assertEquals(1, buckets.size)
        assertEquals(2, buckets[0].count)
        assertEquals(breakTime.toInstant().toEpochMilli(), buckets[0].notifyAtMillis)
    }

    @Test
    fun `digest title is singular and plural in German`() {
        assertEquals("1 neue Nachricht in der Pause", DigestLogic.formatDigestTitle(1))
        assertEquals("3 neue Nachrichten in der Pause", DigestLogic.formatDigestTitle(3))
    }

    // ── Date detection ──────────────────────────────────────────────────

    @Test
    fun `detects numeric date without year as next occurrence`() {
        val result = DateDetector.detectDates("Klausur am 14.01.", LocalDate.of(2026, 12, 19))
        assertEquals(1, result.size)
        assertEquals(LocalDate.of(2027, 1, 14), result[0].date)
        assertTrue(result[0].isAmbiguous)
        assertEquals("14.01.", result[0].raw)
    }

    @Test
    fun `detects numeric date with four digit year as unambiguous`() {
        val result = DateDetector.detectDates("Abgabe bis 14.01.2027", LocalDate.of(2026, 12, 19))
        assertEquals(1, result.size)
        assertEquals(LocalDate.of(2027, 1, 14), result[0].date)
        assertFalse(result[0].isAmbiguous)
        assertEquals(2027, result[0].year)
    }

    @Test
    fun `detects two digit year`() {
        val result = DateDetector.detectDates("Termin: 03.02.27", LocalDate.of(2026, 12, 19))
        assertEquals(LocalDate.of(2027, 2, 3), result[0].date)
        assertEquals(2027, result[0].year)
    }

    @Test
    fun `detects German month names and abbreviations`() {
        val ref = LocalDate.of(2026, 11, 10)
        val result = DateDetector.detectDates("Am 14. Januar und am 3. März", ref)
        assertEquals(2, result.size)
        assertEquals(LocalDate.of(2027, 1, 14), result[0].date)
        assertEquals(LocalDate.of(2027, 3, 3), result[1].date)
        val abbrev = DateDetector.detectDates("Bis 5. Dez.", ref)
        assertEquals(LocalDate.of(2026, 12, 5), abbrev[0].date)
    }

    @Test
    fun `invalid calendar dates are marked invalid`() {
        val result = DateDetector.detectDates("Am 31.02. und am 32.01.", LocalDate.of(2026, 11, 10))
        assertEquals(2, result.size)
        assertTrue(result.all { it.date == null && !it.isValid })
        val badMonth = DateDetector.detectDates("Am 14.13.", LocalDate.of(2026, 11, 10))
        assertTrue(badMonth.all { !it.isValid })
    }

    @Test
    fun `date without year is ambiguous around the turn of the year`() {
        val early = DateDetector.detectDates("14.01.", LocalDate.of(2026, 1, 10))
        assertEquals(LocalDate.of(2026, 1, 14), early[0].date)
        assertTrue(early[0].isAmbiguous)

        val late = DateDetector.detectDates("14.01.", LocalDate.of(2026, 1, 20))
        assertEquals(LocalDate.of(2027, 1, 14), late[0].date)
        assertTrue(late[0].isAmbiguous)
    }

    @Test
    fun `date boundaries first January and last December are valid`() {
        val ref = LocalDate.of(2026, 11, 10)
        val result = DateDetector.detectDates("1.1. und 31.12.", ref)
        assertEquals(LocalDate.of(2027, 1, 1), result[0].date)
        assertEquals(LocalDate.of(2026, 12, 31), result[1].date)
    }

    @Test
    fun `multiple dates are returned in text order`() {
        val result = DateDetector.detectDates(
            "Klausur am 14.01.2027, Abgabe am 20.01.2027",
            LocalDate.of(2026, 11, 10)
        )
        assertEquals(2, result.size)
        assertEquals(LocalDate.of(2027, 1, 14), result[0].date)
        assertEquals(LocalDate.of(2027, 1, 20), result[1].date)
    }

    @Test
    fun `reminder is created for valid future date at 07_30 Berlin`() {
        val now = ZonedDateTime.of(2026, 12, 19, 12, 0, 0, 0, berlin)
        val detected = DateDetector.detectDates("Klausur am 14.01.", now.toLocalDate()).first()
        val reminder = DateDetector.createReminder(detected, "Klausur M3", "Klausur am 14.01.", now)
        assertNotNull(reminder)
        val expected = ZonedDateTime.of(LocalDateTime.of(2027, 1, 14, 7, 30), berlin).toInstant().toEpochMilli()
        assertEquals(expected, reminder!!.remindAtMillis)
        assertEquals(LocalDate.of(2027, 1, 14), reminder.date)
    }

    @Test
    fun `no reminder for invalid date or past date`() {
        val now = ZonedDateTime.of(2026, 12, 19, 12, 0, 0, 0, berlin)
        val invalid = DetectedDate("31.02.", 31, 2, null, null, true)
        assertNull(DateDetector.createReminder(invalid, "Test", "31.02.", now))
        val today = DetectedDate("19.12.2026", 19, 12, 2026, LocalDate.of(2026, 12, 19), false)
        assertNull(DateDetector.createReminder(today, "Test", "19.12.2026", now))
        val futureToday = DetectedDate("19.12.2026", 19, 12, 2026, LocalDate.of(2026, 12, 19), false)
        // 07:30 has already passed at noon, so no reminder can fire.
        assertNull(DateDetector.createReminder(futureToday, "Test", "19.12.2026", now))
    }

    @Test
    fun `reminder codec roundtrip and German date formatting`() {
        val now = ZonedDateTime.of(2026, 12, 19, 12, 0, 0, 0, berlin)
        val detected = DateDetector.detectDates("14.01.2027", now.toLocalDate()).first()
        val reminder = DateDetector.createReminder(detected, "Klausur", "14.01.2027", now)!!
        val decoded = CommunicationCodec.decodeReminders(CommunicationCodec.encodeReminders(listOf(reminder)))
        assertEquals(listOf(reminder), decoded)
        assertEquals("14.01.2027", DateDetector.formatGermanDate(LocalDate.of(2027, 1, 14)))
        assertTrue(DateDetector.formatReminderTime(reminder.remindAtMillis, berlin).contains("14.01.2027"))
    }

    @Test
    fun `text without dates returns empty list`() {
        assertTrue(DateDetector.detectDates("Guten Morgen, bis morgen!", LocalDate.of(2026, 11, 10)).isEmpty())
        assertTrue(DateDetector.detectDates("", LocalDate.of(2026, 11, 10)).isEmpty())
    }
}
