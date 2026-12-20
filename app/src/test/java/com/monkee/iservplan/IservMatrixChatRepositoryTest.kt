package com.monkee.iservplan

import com.monkee.iservplan.data.communication.CapabilityLevel
import com.monkee.iservplan.data.communication.IservMatrixChatRepository
import com.monkee.iservplan.data.communication.MatrixJsonParser
import com.monkee.iservplan.data.communication.MatrixLoadState
import com.monkee.iservplan.data.communication.OutboxKind
import com.monkee.iservplan.data.communication.SendRequest
import com.monkee.iservplan.data.communication.SendResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IservMatrixChatRepositoryTest {

    @Test
    fun parseChannelsResponse_parsesReadableAndEncryptedRoomsSorted() {
        val json = """
            {
              "status": "ok",
              "rooms": [
                {
                  "id": "!r1:example.school",
                  "name": "Mathe LK",
                  "topic": "Kursraum 204",
                  "memberCount": 18,
                  "isEncrypted": false,
                  "isDirect": false,
                  "lastMessagePreview": "Morgen Hausaufgaben mitbringen",
                  "lastActivityMillis": 1000,
                  "unreadCount": 2,
                  "mentionCount": 1
                },
                {
                  "id": "!r2:example.school",
                  "name": "Geheim",
                  "topic": "",
                  "memberCount": 2,
                  "isEncrypted": true,
                  "isDirect": true,
                  "lastMessagePreview": "should never leak",
                  "lastActivityMillis": 2000,
                  "unreadCount": 0,
                  "mentionCount": 0
                }
              ]
            }
        """.trimIndent()

        val (state, rooms) = MatrixJsonParser.parseChannelsResponse(json)
        assertEquals(MatrixLoadState.Ready, state)
        assertEquals(2, rooms.size)
        // Sorted descending by lastActivityMillis
        assertEquals("!r2:example.school", rooms[0].id)
        assertTrue(rooms[0].isEncrypted)
        assertTrue(rooms[0].lastMessagePreview.contains("Verschlüsselter Raum"))
        assertFalse(rooms[0].lastMessagePreview.contains("should never leak"))

        assertEquals("!r1:example.school", rooms[1].id)
        assertEquals("Mathe LK", rooms[1].name)
        assertEquals(18, rooms[1].memberCount)
        assertEquals(2, rooms[1].unreadCount)
        assertEquals(1, rooms[1].mentionCount)
    }

    @Test
    fun parseChannelsResponse_handlesSessionExpiredOfflineAndMalformed() {
        val (expiredState, expiredRooms) = MatrixJsonParser.parseChannelsResponse("""{"status":"session_expired"}""")
        assertEquals(MatrixLoadState.SessionExpired, expiredState)
        assertTrue(expiredRooms.isEmpty())

        val (offlineState, _) = MatrixJsonParser.parseChannelsResponse("""{"status":"offline","message":"Offline"}""")
        assertTrue(offlineState is MatrixLoadState.Error && offlineState.isOffline)

        val (badState, badRooms) = MatrixJsonParser.parseChannelsResponse("not-json")
        assertTrue(badState is MatrixLoadState.Error)
        assertTrue(badRooms.isEmpty())
    }

    @Test
    fun parseMessagesResponse_handlesOwnAttachmentsAndEncryptedEvents() {
        val json = """
            {
              "status": "ok",
              "userId": "@me:example.school",
              "messages": [
                {
                  "id": "${'$'}m2",
                  "sender": "@me:example.school",
                  "senderName": "Ich",
                  "body": "Hier ist das Blatt",
                  "attachmentName": "blatt.pdf",
                  "timestampMillis": 2000,
                  "isEncrypted": false,
                  "isSystem": false
                },
                {
                  "id": "${'$'}m1",
                  "sender": "@other:example.school",
                  "senderName": "Lehrkraft",
                  "body": "ciphertext",
                  "timestampMillis": 1000,
                  "isEncrypted": true,
                  "isSystem": false
                }
              ]
            }
        """.trimIndent()

        val (state, messages) = MatrixJsonParser.parseMessagesResponse(json, "!r1:example.school")
        assertEquals(MatrixLoadState.Ready, state)
        assertEquals(2, messages.size)
        // Sorted ascending chronologically
        assertEquals("${'$'}m1", messages[0].id)
        assertTrue(messages[0].isEncrypted)
        assertFalse(messages[0].isOwn)
        assertTrue(messages[0].body.contains("Verschlüsselte Nachricht"))
        assertFalse(messages[0].body.contains("ciphertext"))

        assertEquals("${'$'}m2", messages[1].id)
        assertTrue(messages[1].isOwn)
        assertEquals(listOf("blatt.pdf"), messages[1].attachmentNames)
    }

    @Test
    fun repository_isStrictlyReadOnly() = runBlocking {
        val repo = IservMatrixChatRepository()
        assertEquals(CapabilityLevel.NATIVE, repo.capabilities.channelList)
        assertEquals(CapabilityLevel.UNSUPPORTED, repo.capabilities.channelSend)
        assertEquals(CapabilityLevel.UNSUPPORTED, repo.capabilities.channelReply)
        assertEquals(CapabilityLevel.UNSUPPORTED, repo.capabilities.channelReactions)
        assertEquals(CapabilityLevel.UNSUPPORTED, repo.capabilities.channelMute)

        val result = repo.send(
            SendRequest(
                id = "req1",
                kind = OutboxKind.CHANNEL,
                targetId = "!r1:example.school",
                targetLabel = "Test",
                subject = "",
                body = "Hallo"
            )
        )
        assertTrue(result is SendResult.NotSupported)

        // Ensure scripts never call read receipts, typing, or send endpoints
        val channelsJs = repo.buildLoadChannelsScript()
        val messagesJs = repo.buildLoadMessagesScript("!r1:example.school", 40)
        listOf(channelsJs, messagesJs).forEach { js ->
            assertFalse(js.contains("read_markers"))
            assertFalse(js.contains("/receipt/"))
            assertFalse(js.contains("/typing/"))
            assertFalse(js.contains("/send/"))
        }
    }
}
