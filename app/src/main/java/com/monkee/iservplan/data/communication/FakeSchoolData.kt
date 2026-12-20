package com.monkee.iservplan.data.communication

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/**
 * Realistic German school sample data for demo mode, Compose previews and unit tests.
 * Nothing in here talks to a server.
 */
object FakeSchoolData {

    fun mailMessages(now: Long = System.currentTimeMillis()): List<MailMessage> {
        val hour = 60L * 60L * 1000L
        val day = 24L * hour
        return listOf(
            MailMessage(
                id = "mail_1",
                threadId = "thread_klausur",
                senderName = "Frau Müller",
                senderEmail = "mueller@amgsnet.de",
                recipientNames = listOf("Kurs M3 (Leistungsfach)"),
                subject = "Klausur am 14.01. – Raum und Hilfsmittel",
                body = "Guten Morgen,\n\nzur Erinnerung: Unsere Klausur im Leistungsfach Mathematik findet am 14.01. in Raum 2.11 statt. Bitte bringt einen Taschenrechner ohne Kommunikationsfunktion sowie ein leeres Blatt Papier mit.\n\nDer Themenbereich umfasst Analysis II und Stochastik. Eine Wiederholung der letzten Stunden findet am Montag in der großen Pause statt.\n\nViele Grüße\nFrau Müller",
                timestampMillis = now - 2 * hour,
                isRead = false,
                isStarred = true,
                isImportant = true,
                isFromTeacher = true,
                attachments = listOf(
                    MailAttachment("att_m3_1", "Themenliste_Klausur.pdf", "application/pdf", 184_320L),
                    MailAttachment("att_m3_2", "Formelsammlung_Hinweise.pdf", "application/pdf", 92_160L)
                )
            ),
            MailMessage(
                id = "mail_2",
                threadId = "thread_praktikum",
                senderName = "Herr Schneider",
                senderEmail = "schneider@amgsnet.de",
                recipientNames = listOf("Kurs PH"),
                subject = "Praktikumsbericht Physik – Abgabe Freitag",
                body = "Liebe Schülerinnen und Schüler,\n\nbitte gebt euren Praktikumsbericht zur Elektromagnetischen Induktion bis Freitag, 18:00 Uhr, im Sekretariat ab.\n\nBei Fragen zur Versuchsauswertung könnt ihr mich in der Mittagspause in Raum 1.03 ansprechen.\n\nMit freundlichen Grüßen\nHerr Schneider",
                timestampMillis = now - 5 * hour,
                isRead = false,
                isFromTeacher = true,
                attachments = listOf(
                    MailAttachment("att_ph_1", "Bewertungsbogen_Praktikum.docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", 48_200L)
                )
            ),
            MailMessage(
                id = "mail_3",
                threadId = "thread_ausflug",
                senderName = "Sekretariat",
                senderEmail = "sekretariat@amgsnet.de",
                recipientNames = listOf("Klassenstufe 12"),
                subject = "Anmeldung Studienfahrt Oberstufe",
                body = "Guten Tag,\n\ndie Anmeldung für die Studienfahrt der Oberstufe ist ab sofort möglich. Bitte gebt die unterschriebene Einverständniserklärung bis zum 22.01. im Sekretariat ab.\n\nDie Kosten betragen voraussichtlich 240 Euro.\n\nFreundliche Grüße\nDas Sekretariat",
                timestampMillis = now - 1 * day - 3 * hour,
                isRead = true,
                isImportant = true,
                attachments = listOf(
                    MailAttachment("att_sf_1", "Einverstaendnis_Studienfahrt.pdf", "application/pdf", 210_000L)
                )
            ),
            MailMessage(
                id = "mail_4",
                threadId = "thread_deutsch",
                senderName = "Frau Becker",
                senderEmail = "becker@amgsnet.de",
                recipientNames = listOf("Kurs d3"),
                subject = "Lektüre für die nächste Stunde",
                body = "Hallo,\n\nfür die nächste Stunde lest bitte das dritte Kapitel von „Effi Briest“ und notiert zwei Stellen, die ihr besprechen möchtet.\n\nViele Grüße\nFrau Becker",
                timestampMillis = now - 1 * day - 7 * hour,
                isRead = true,
                isFromTeacher = true
            ),
            MailMessage(
                id = "mail_5",
                threadId = "thread_bibliothek",
                senderName = "Schülerrat",
                senderEmail = "schuelerrat@amgsnet.de",
                recipientNames = listOf("Alle Schülerinnen und Schüler"),
                subject = "Bücherflohmarkt in der Aula",
                body = "Hi zusammen,\n\nam Mittwoch in der großen Pause findet wieder unser Bücherflohmarkt in der Aula statt. Bringt gelesene Bücher mit und findet neue Lieblingsgeschichten.\n\nEuer Schülerrat",
                timestampMillis = now - 2 * day,
                isRead = true
            ),
            MailMessage(
                id = "mail_6",
                threadId = "thread_klausur",
                senderName = "Frau Müller",
                senderEmail = "mueller@amgsnet.de",
                recipientNames = listOf("Kurs M3 (Leistungsfach)"),
                subject = "Re: Klausur am 14.01. – Raum und Hilfsmittel",
                body = "Nachtrag: Die Klausur beginnt um 07:55 Uhr. Bitte seid zehn Minuten früher da.\n\nViele Grüße\nFrau Müller",
                timestampMillis = now - 3 * hour,
                isRead = true,
                isFromTeacher = true
            )
        )
    }

    fun channels(now: Long = System.currentTimeMillis()): List<Channel> {
        val minute = 60_000L
        return listOf(
            Channel(
                id = "ch_12a",
                name = "Klasse 12a",
                description = "Klassengruppe der 12a",
                memberCount = 28,
                lastMessagePreview = "Lena: Bringt jemand morgen die Kopien für Geschichte mit?",
                lastActivityMillis = now - 4 * minute,
                unreadCount = 3,
                isPinned = true
            ),
            Channel(
                id = "ch_m3",
                name = "Mathematik LF (M3)",
                description = "Leistungsfach Mathematik bei Frau Müller",
                memberCount = 17,
                lastMessagePreview = "Frau Müller: Die Themenliste ist jetzt auch per Mail da.",
                lastActivityMillis = now - 18 * minute,
                unreadCount = 1,
                isPinned = true
            ),
            Channel(
                id = "ch_ph",
                name = "Physik (PH)",
                description = "Kurs Physik bei Herrn Schneider",
                memberCount = 14,
                lastMessagePreview = "Jonas: Hat jemand die Messwerte von Versuch 3?",
                lastActivityMillis = now - 2 * 60 * minute,
                unreadCount = 0
            ),
            Channel(
                id = "ch_info",
                name = "Jahrgangsstufe 12",
                description = "Alle Informationen für die Oberstufe",
                memberCount = 96,
                lastMessagePreview = "Oberstufenleitung: Anmeldung zur Studienfahrt ist offen.",
                lastActivityMillis = now - 1 * 24 * 60 * minute,
                unreadCount = 2,
                isMuted = true,
                mentionCount = 1
            ),
            Channel(
                id = "ch_schuelerrat",
                name = "Schülerrat",
                description = "Austausch der Klassensprecher",
                memberCount = 22,
                lastMessagePreview = "Mia: Bücherflohmarkt am Mittwoch – wer hilft beim Aufbau?",
                lastActivityMillis = now - 2 * 24 * 60 * minute,
                unreadCount = 0
            ),
            Channel(
                id = "ch_klausur",
                name = "Klausurvorbereitung Mathe",
                description = "Gemeinsames Lernen für die Mathe-Klausur",
                memberCount = 11,
                lastMessagePreview = "Du: Ich lade heute Abend noch eine Zusammenfassung hoch.",
                lastActivityMillis = now - 3 * 24 * 60 * minute,
                unreadCount = 0
            )
        )
    }

    fun messages(channelId: String, now: Long = System.currentTimeMillis()): List<ChatMessage> {
        val minute = 60_000L
        val hour = 60 * minute
        return when (channelId) {
            "ch_12a" -> listOf(
                ChatMessage(
                    id = "m_12a_1", channelId = channelId, senderId = "u_lena", senderName = "Lena",
                    body = "Guten Morgen! Denkt ihr an die Unterschrift für die Studienfahrt?",
                    timestampMillis = now - 5 * hour, isPinned = true
                ),
                ChatMessage(
                    id = "m_12a_2", channelId = channelId, senderId = "u_jonas", senderName = "Jonas",
                    body = "Ja, habe ich gestern beim Sekretariat abgegeben.",
                    timestampMillis = now - 5 * hour + 4 * minute,
                    replyToId = "m_12a_1", replyToPreview = "Denkt ihr an die Unterschrift für die Studienfahrt?"
                ),
                ChatMessage(
                    id = "m_12a_3", channelId = channelId, senderId = "system", senderName = "System",
                    body = "Lena hat Jonas' Nachricht mit 👍 markiert.",
                    timestampMillis = now - 5 * hour + 6 * minute, isSystem = true
                ),
                ChatMessage(
                    id = "m_12a_4", channelId = channelId, senderId = "u_me", senderName = "Du",
                    body = "Super, danke! Ich habe meine auch schon fertig gemacht.",
                    timestampMillis = now - 4 * hour, isOwn = true,
                    reactions = listOf(ChatReaction("👍", 2, mine = false))
                ),
                ChatMessage(
                    id = "m_12a_5", channelId = channelId, senderId = "u_mia", senderName = "Mia",
                    body = "Weiß jemand, ob der Raum für die Mathe-Klausur schon feststeht?",
                    timestampMillis = now - 40 * minute
                ),
                ChatMessage(
                    id = "m_12a_6", channelId = channelId, senderId = "u_lena", senderName = "Lena",
                    body = "Laut Mail von Frau Müller ist es Raum 2.11.",
                    timestampMillis = now - 25 * minute,
                    replyToId = "m_12a_5", replyToPreview = "Weiß jemand, ob der Raum für die Mathe-Klausur schon feststeht?",
                    reactions = listOf(ChatReaction("🙏", 1, mine = true))
                ),
                ChatMessage(
                    id = "m_12a_7", channelId = channelId, senderId = "u_lena", senderName = "Lena",
                    body = "Bringt jemand morgen die Kopien für Geschichte mit?",
                    timestampMillis = now - 4 * minute, isImportant = true
                )
            )
            "ch_m3" -> listOf(
                ChatMessage(
                    id = "m_m3_1", channelId = channelId, senderId = "u_mueller", senderName = "Frau Müller",
                    body = "Guten Tag, bitte wiederholt für die Klausur die Kapitel 4 und 5.",
                    timestampMillis = now - 3 * hour
                ),
                ChatMessage(
                    id = "m_m3_2", channelId = channelId, senderId = "u_finn", senderName = "Finn",
                    body = "Gibt es dafür auch Übungsaufgaben?",
                    timestampMillis = now - 2 * hour - 50 * minute,
                    replyToId = "m_m3_1", replyToPreview = "bitte wiederholt für die Klausur die Kapitel 4 und 5."
                ),
                ChatMessage(
                    id = "m_m3_3", channelId = channelId, senderId = "u_mueller", senderName = "Frau Müller",
                    body = "Ja, im Ordner „Klausurvorbereitung“ im IServ. Die Themenliste ist jetzt auch per Mail da.",
                    timestampMillis = now - 18 * minute,
                    reactions = listOf(ChatReaction("👍", 4, mine = false))
                )
            )
            "ch_ph" -> listOf(
                ChatMessage(
                    id = "m_ph_1", channelId = channelId, senderId = "u_schneider", senderName = "Herr Schneider",
                    body = "Bitte bringt für das Praktikum eine Spule und ein Multimeter mit.",
                    timestampMillis = now - 2 * 24 * hour
                ),
                ChatMessage(
                    id = "m_ph_2", channelId = channelId, senderId = "u_jonas", senderName = "Jonas",
                    body = "Hat jemand die Messwerte von Versuch 3?",
                    timestampMillis = now - 2 * 60 * minute
                )
            )
            "ch_info" -> listOf(
                ChatMessage(
                    id = "m_info_1", channelId = channelId, senderId = "u_oberstufe", senderName = "Oberstufenleitung",
                    body = "Die Anmeldung zur Studienfahrt ist ab sofort im IServ möglich.",
                    timestampMillis = now - 1 * 24 * hour - 2 * hour, isPinned = true
                ),
                ChatMessage(
                    id = "m_info_2", channelId = channelId, senderId = "u_oberstufe", senderName = "Oberstufenleitung",
                    body = "@alle Bitte gebt die Einverständniserklärung bis zum 22.01. ab.",
                    timestampMillis = now - 1 * 24 * hour - 30 * minute, isImportant = true
                )
            )
            else -> listOf(
                ChatMessage(
                    id = "m_${channelId}_1", channelId = channelId, senderId = "u_me", senderName = "Du",
                    body = "Ich lade heute Abend noch eine Zusammenfassung hoch.",
                    timestampMillis = now - 3 * 24 * hour, isOwn = true
                )
            )
        }
    }
}

/**
 * In-memory fake Mail repository. It is only used in demo mode, previews and tests.
 */
class FakeMailRepository(
    initialNow: Long = System.currentTimeMillis()
) : MailRepository {
    override val capabilities: CommunicationCapabilities = CommunicationCapabilities.DEMO_NATIVE

    private val _messages = MutableStateFlow(FakeSchoolData.mailMessages(initialNow))
    val messages: StateFlow<List<MailMessage>> = _messages.asStateFlow()

    private val _drafts = MutableStateFlow<List<MailDraft>>(emptyList())
    val drafts: StateFlow<List<MailDraft>> = _drafts.asStateFlow()

    override suspend fun loadMessages(folder: MailFolder): List<MailMessage> =
        _messages.value.filter { it.folder == folder }

    override suspend fun loadMessage(id: String): MailMessage? =
        _messages.value.firstOrNull { it.id == id }

    override suspend fun send(request: SendRequest): SendResult {
        val now = System.currentTimeMillis()
        val sent = MailMessage(
            id = "sent_${request.id}",
            threadId = request.replyToId?.let { replyId -> _messages.value.firstOrNull { it.id == replyId }?.threadId }
                ?: "thread_${request.id}",
            senderName = "Du",
            senderEmail = "ich@amgsnet.de",
            recipientNames = listOf(request.targetLabel.ifBlank { request.targetId }),
            subject = request.subject,
            body = request.body,
            timestampMillis = now,
            isRead = true,
            folder = MailFolder.SENT
        )
        _messages.update { it + sent }
        return SendResult.Success(sent.id)
    }

    override suspend fun saveDraft(draft: MailDraft) {
        _drafts.update { list ->
            list.filterNot { it.id == draft.id } + draft
        }
    }

    override suspend fun loadDrafts(): List<MailDraft> = _drafts.value.sortedByDescending { it.updatedAtMillis }

    override suspend fun deleteDraft(id: String) {
        _drafts.update { list -> list.filterNot { it.id == id } }
    }

    override suspend fun setRead(id: String, read: Boolean) {
        _messages.update { list -> list.map { if (it.id == id) it.copy(isRead = read) else it } }
    }

    override suspend fun setStarred(id: String, starred: Boolean) {
        _messages.update { list -> list.map { if (it.id == id) it.copy(isStarred = starred) else it } }
    }

    override suspend fun setImportant(id: String, important: Boolean) {
        _messages.update { list -> list.map { if (it.id == id) it.copy(isImportant = important) else it } }
    }

    override suspend fun moveToFolder(id: String, folder: MailFolder) {
        _messages.update { list -> list.map { if (it.id == id) it.copy(folder = folder) else it } }
    }
}

/**
 * In-memory fake Chat repository for demo mode, previews and tests.
 */
class FakeChatRepository(
    initialNow: Long = System.currentTimeMillis()
) : ChatRepository {
    override val capabilities: CommunicationCapabilities = CommunicationCapabilities.DEMO_NATIVE

    private val _channels = MutableStateFlow(FakeSchoolData.channels(initialNow))
    val channels: StateFlow<List<Channel>> = _channels.asStateFlow()

    private val _messages = MutableStateFlow(
        FakeSchoolData.channels(initialNow).associate { it.id to FakeSchoolData.messages(it.id, initialNow) }
    )
    val messages: StateFlow<Map<String, List<ChatMessage>>> = _messages.asStateFlow()

    override suspend fun loadChannels(): List<Channel> =
        _channels.value.sortedWith(compareByDescending<Channel> { it.isPinned }.thenByDescending { it.lastActivityMillis })

    override suspend fun loadMessages(channelId: String): List<ChatMessage> =
        _messages.value[channelId].orEmpty()

    override suspend fun send(request: SendRequest): SendResult {
        val now = System.currentTimeMillis()
        val msg = ChatMessage(
            id = "new_${UUID.randomUUID()}",
            channelId = request.targetId,
            senderId = "u_me",
            senderName = "Du",
            body = request.body,
            timestampMillis = now,
            isOwn = true,
            replyToId = request.replyToId
        )
        _messages.update { map ->
            map + (request.targetId to ((map[request.targetId] ?: emptyList()) + msg))
        }
        _channels.update { list ->
            list.map {
                if (it.id == request.targetId) {
                    it.copy(lastMessagePreview = "Du: ${request.body.take(80)}", lastActivityMillis = now)
                } else {
                    it
                }
            }
        }
        return SendResult.Success(msg.id)
    }

    override suspend fun setMuted(channelId: String, muted: Boolean) {
        _channels.update { list -> list.map { if (it.id == channelId) it.copy(isMuted = muted) else it } }
    }

    override suspend fun setPinned(channelId: String, pinned: Boolean) {
        _channels.update { list -> list.map { if (it.id == channelId) it.copy(isPinned = pinned) else it } }
    }

    override suspend fun toggleReaction(channelId: String, messageId: String, emoji: String) {
        _messages.update { map ->
            val channelMessages = map[channelId] ?: return@update map
            val updated = channelMessages.map { msg ->
                if (msg.id != messageId) return@map msg
                val existing = msg.reactions.firstOrNull { it.emoji == emoji }
                val reactions = when {
                    existing == null -> msg.reactions + ChatReaction(emoji, 1, true)
                    existing.mine -> msg.reactions.mapNotNull {
                        if (it.emoji != emoji) it
                        else if (existing.count - 1 <= 0) null
                        else it.copy(count = existing.count - 1, mine = false)
                    }
                    else -> msg.reactions.map {
                        if (it.emoji == emoji) it.copy(count = it.count + 1, mine = true) else it
                    }
                }
                msg.copy(reactions = reactions)
            }
            map + (channelId to updated)
        }
    }

    override suspend fun setMessagePinned(channelId: String, messageId: String, pinned: Boolean) {
        _messages.update { map ->
            val channelMessages = map[channelId] ?: return@update map
            map + (channelId to channelMessages.map { if (it.id == messageId) it.copy(isPinned = pinned) else it })
        }
    }

    override suspend fun markRead(channelId: String) {
        _channels.update { list -> list.map { if (it.id == channelId) it.copy(unreadCount = 0, mentionCount = 0) else it } }
    }
}
