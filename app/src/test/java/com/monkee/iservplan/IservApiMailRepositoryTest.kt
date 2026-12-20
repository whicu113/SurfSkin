package com.monkee.iservplan

import com.monkee.iservplan.data.communication.CapabilityLevel
import com.monkee.iservplan.data.communication.IservApiMailRepository
import com.monkee.iservplan.data.communication.IservMailJsonParser
import com.monkee.iservplan.data.communication.MailFolder
import com.monkee.iservplan.data.communication.MailLoadState
import com.monkee.iservplan.data.communication.OutboxKind
import com.monkee.iservplan.data.communication.SendRequest
import com.monkee.iservplan.data.communication.SendResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IservApiMailRepositoryTest {

    @Test
    fun parseMailboxesResponse_parsesFoldersAndUnreadCounts() {
        val json = """
            {
              "status": "ok",
              "mailboxes": {
                "inbox": { "mailboxId": "SU5CT1g", "name": "Posteingang", "unreadCount": 3, "totalCount": 144 },
                "sent": { "mailboxId": "U2VudA", "name": "Gesendet", "unreadCount": 0, "totalCount": 20 },
                "drafts": { "mailboxId": "RHJhZnRz", "name": "Entwürfe", "unreadCount": 0, "totalCount": 1 },
                "trash": { "mailboxId": "VHJhc2g", "name": "Papierkorb", "unreadCount": 0, "totalCount": 5 }
              }
            }
        """.trimIndent()

        val (state, list) = IservMailJsonParser.parseMailboxesResponse(json)
        assertEquals(MailLoadState.Ready, state)
        assertEquals(4, list.size)
        assertEquals(MailFolder.INBOX, list[0].folder)
        assertEquals("SU5CT1g", list[0].mailboxId)
        assertEquals(3, list[0].unreadCount)
        assertEquals(144, list[0].totalCount)
    }

    @Test
    fun parseListResponse_parsesItemsWithFlagsAndAttachmentHints() {
        val json = """
            {
              "status": "ok",
              "total": 144,
              "items": [
                {
                  "date": "2026-12-20T10:15:00+01:00",
                  "id": { "accountId": "me@example.school", "mailboxId": "SU5CT1g", "uid": 42 },
                  "from": [{ "personal": "Frau Muster", "bare_address": "muster@example.school" }],
                  "to": [{ "personal": "Ich", "bare_address": "me@example.school" }],
                  "subject": "Sehr langer Betreff für den Test",
                  "attachmentCount": 2,
                  "read": false,
                  "flagged": true,
                  "messageId": "<msg-42@example.school>"
                }
              ]
            }
        """.trimIndent()

        val (state, items, total) = IservMailJsonParser.parseListResponse(json, MailFolder.INBOX)
        assertEquals(MailLoadState.Ready, state)
        assertEquals(144, total)
        assertEquals(1, items.size)
        val m = items[0]
        assertEquals("SU5CT1g::42", m.id)
        assertEquals("Frau Muster", m.senderName)
        assertFalse(m.isRead)
        assertTrue(m.isStarred)
        assertFalse(m.bodyLoaded)
        assertEquals(2, m.attachmentCountHint)
        assertTrue(m.timestampMillis > 0L)
    }

    @Test
    fun parseDetailResponse_parsesPlainBodyAndAttachments() {
        val json = """
            {
              "status": "ok",
              "envelope": {
                "subject": "Test",
                "read": true,
                "flagged": false,
                "date": "2026-12-20T10:15:00+01:00",
                "id": { "accountId": "me@example.school", "mailboxId": "SU5CT1g", "uid": 42 },
                "from": [{ "personal": "Frau Muster", "bare_address": "muster@example.school" }],
                "to": [{ "personal": "Ich", "bare_address": "me@example.school" }],
                "cc": []
              },
              "content": {
                "plain": [{ "type": "text/plain", "partId": "1", "content": "Hallo Welt\n\nViele Grüße" }],
                "rich": []
              },
              "attachments": [
                { "data": { "filename": "plan.pdf", "mimetype": "application/pdf", "size": 2048, "partId": "2" } }
              ]
            }
        """.trimIndent()

        val (state, msg) = IservMailJsonParser.parseDetailResponse(json)
        assertEquals(MailLoadState.Ready, state)
        assertNotNull(msg)
        assertTrue(msg!!.bodyLoaded)
        assertEquals("Hallo Welt\n\nViele Grüße", msg.body)
        assertEquals(1, msg.attachments.size)
        assertEquals("plan.pdf", msg.attachments[0].name)
    }

    @Test
    fun stripHtmlSafely_removesScriptsAndStyles() {
        val html = """<html><head><style>body{color:red}</style><script>alert(1)</script></head><body><p>Hallo&nbsp;<b>Welt</b></p><p>Zweite Zeile</p></body></html>"""
        val text = IservMailJsonParser.stripHtmlSafely(html)
        assertFalse(text.contains("alert(1)"))
        assertFalse(text.contains("color:red"))
        assertTrue(text.contains("Hallo Welt"))
        assertTrue(text.contains("Zweite Zeile"))
    }

    @Test
    fun handlesSessionExpiredOfflineAndMalformed() {
        assertEquals(MailLoadState.SessionExpired, IservMailJsonParser.parseListResponse("""{"status":"session_expired"}""").first)
        val offline = IservMailJsonParser.parseListResponse("""{"status":"offline","message":"Offline"}""").first
        assertTrue(offline is MailLoadState.Error && offline.isOffline)
        assertTrue(IservMailJsonParser.parseMailboxesResponse("invalid-json").first is MailLoadState.Error)
    }

    @Test
    fun repository_isReadOnlyByDefault() = runBlocking {
        val repo = IservApiMailRepository()
        assertEquals(CapabilityLevel.NATIVE, repo.capabilities.mailInbox)
        assertEquals(CapabilityLevel.UNSUPPORTED, repo.capabilities.mailSend)
        val res = repo.send(SendRequest("1", OutboxKind.MAIL, "a@b.de", "a@b.de", "Sub", "Body"))
        assertTrue(res is SendResult.NotSupported)
    }
}
