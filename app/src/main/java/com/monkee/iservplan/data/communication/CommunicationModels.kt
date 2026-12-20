package com.monkee.iservplan.data.communication

/**
 * Explicit capability for every communication function. UI hides actions that are not
 * available instead of showing broken buttons.
 */
enum class CapabilityLevel {
    NATIVE,
    WEBVIEW,
    LOCAL_ONLY,
    UNSUPPORTED
}

data class CommunicationCapabilities(
    val mailInbox: CapabilityLevel = CapabilityLevel.UNSUPPORTED,
    val mailSend: CapabilityLevel = CapabilityLevel.UNSUPPORTED,
    val mailScheduledSend: CapabilityLevel = CapabilityLevel.UNSUPPORTED,
    val mailSnooze: CapabilityLevel = CapabilityLevel.UNSUPPORTED,
    val mailSearch: CapabilityLevel = CapabilityLevel.UNSUPPORTED,
    val channelList: CapabilityLevel = CapabilityLevel.UNSUPPORTED,
    val channelSend: CapabilityLevel = CapabilityLevel.UNSUPPORTED,
    val channelScheduledSend: CapabilityLevel = CapabilityLevel.UNSUPPORTED,
    val channelReply: CapabilityLevel = CapabilityLevel.UNSUPPORTED,
    val channelReactions: CapabilityLevel = CapabilityLevel.UNSUPPORTED,
    val channelPinned: CapabilityLevel = CapabilityLevel.UNSUPPORTED,
    val channelMute: CapabilityLevel = CapabilityLevel.UNSUPPORTED,
    val channelSearch: CapabilityLevel = CapabilityLevel.UNSUPPORTED,
    val notes: List<String> = emptyList()
) {
    fun isNative(level: CapabilityLevel): Boolean =
        level == CapabilityLevel.NATIVE || level == CapabilityLevel.LOCAL_ONLY

    companion object {
        val DEMO_NATIVE = CommunicationCapabilities(
            mailInbox = CapabilityLevel.NATIVE,
            mailSend = CapabilityLevel.NATIVE,
            mailScheduledSend = CapabilityLevel.NATIVE,
            mailSnooze = CapabilityLevel.NATIVE,
            mailSearch = CapabilityLevel.NATIVE,
            channelList = CapabilityLevel.NATIVE,
            channelSend = CapabilityLevel.NATIVE,
            channelScheduledSend = CapabilityLevel.NATIVE,
            channelReply = CapabilityLevel.NATIVE,
            channelReactions = CapabilityLevel.NATIVE,
            channelPinned = CapabilityLevel.NATIVE,
            channelMute = CapabilityLevel.NATIVE,
            channelSearch = CapabilityLevel.NATIVE,
            notes = listOf("Demo-Modus: Beispieldaten aus einer deutschen Schule. Es wird nichts gesendet.")
        )

        val WEBVIEW_FALLBACK = CommunicationCapabilities(
            mailInbox = CapabilityLevel.WEBVIEW,
            mailSend = CapabilityLevel.WEBVIEW,
            mailScheduledSend = CapabilityLevel.UNSUPPORTED,
            mailSnooze = CapabilityLevel.LOCAL_ONLY,
            mailSearch = CapabilityLevel.UNSUPPORTED,
            channelList = CapabilityLevel.WEBVIEW,
            channelSend = CapabilityLevel.WEBVIEW,
            channelScheduledSend = CapabilityLevel.UNSUPPORTED,
            channelReply = CapabilityLevel.WEBVIEW,
            channelReactions = CapabilityLevel.UNSUPPORTED,
            channelPinned = CapabilityLevel.UNSUPPORTED,
            channelMute = CapabilityLevel.UNSUPPORTED,
            channelSearch = CapabilityLevel.UNSUPPORTED,
            notes = listOf(
                "Kein freigegebener externer Zugriff (IMAP/SMTP oder Matrix) gefunden.",
                "Mail und Kanäle laufen über die angemeldete IServ-Sitzung in einer WebView.",
                "Geplanter Versand und native Zusatzfunktionen sind deshalb nicht verfügbar."
            )
        )

        val READ_ONLY_MATRIX = CommunicationCapabilities(
            mailInbox = CapabilityLevel.WEBVIEW,
            mailSend = CapabilityLevel.WEBVIEW,
            mailScheduledSend = CapabilityLevel.UNSUPPORTED,
            mailSnooze = CapabilityLevel.LOCAL_ONLY,
            mailSearch = CapabilityLevel.UNSUPPORTED,
            channelList = CapabilityLevel.NATIVE,
            channelSend = CapabilityLevel.UNSUPPORTED,
            channelScheduledSend = CapabilityLevel.UNSUPPORTED,
            channelReply = CapabilityLevel.UNSUPPORTED,
            channelReactions = CapabilityLevel.UNSUPPORTED,
            channelPinned = CapabilityLevel.UNSUPPORTED,
            channelMute = CapabilityLevel.UNSUPPORTED,
            channelSearch = CapabilityLevel.NATIVE,
            notes = listOf(
                "Echte Kanäle werden nur lesend über die bestehende IServ-Sitzung geladen (Matrix-API, keine Lesebestätigungen).",
                "Senden, Antworten, Reaktionen und Stummschalten erfolgen weiterhin in IServ.",
                "Verschlüsselte Räume und Nachrichten werden als gesperrter Platzhalter angezeigt."
            )
        )

        val READ_ONLY_ISERV_NATIVE = CommunicationCapabilities(
            mailInbox = CapabilityLevel.NATIVE,
            mailSend = CapabilityLevel.UNSUPPORTED,
            mailScheduledSend = CapabilityLevel.UNSUPPORTED,
            mailSnooze = CapabilityLevel.LOCAL_ONLY,
            mailSearch = CapabilityLevel.NATIVE,
            channelList = CapabilityLevel.NATIVE,
            channelSend = CapabilityLevel.UNSUPPORTED,
            channelScheduledSend = CapabilityLevel.UNSUPPORTED,
            channelReply = CapabilityLevel.UNSUPPORTED,
            channelReactions = CapabilityLevel.UNSUPPORTED,
            channelPinned = CapabilityLevel.UNSUPPORTED,
            channelMute = CapabilityLevel.UNSUPPORTED,
            channelSearch = CapabilityLevel.NATIVE,
            notes = listOf(
                "Echte Mails und Kanäle werden über die bestehende IServ-Sitzung nativ angezeigt (nur lesen).",
                "Senden, Löschen, Verschieben und geplanter Versand bleiben in IServ bzw. im Demo-Modus.",
                "Beim Öffnen einer ungelesenen Mail wird ein Hinweis angezeigt."
            )
        )
    }
}

enum class MailFolder {
    INBOX,
    SENT,
    DRAFTS,
    SCHEDULED,
    ARCHIVE,
    TRASH
}

enum class MailFilter(val label: String) {
    ALL("Alle"),
    UNREAD("Ungelesen"),
    ATTACHMENTS("Anhänge"),
    TEACHERS("Lehrkräfte"),
    STARRED("Markiert")
}

data class MailAttachment(
    val id: String,
    val name: String,
    val mimeType: String = "application/octet-stream",
    val sizeBytes: Long = 0L
) {
    val sizeLabel: String
        get() = when {
            sizeBytes >= 1_000_000L -> String.format(java.util.Locale.GERMAN, "%.1f MB", sizeBytes / 1_000_000.0)
            sizeBytes >= 1_000L -> "${sizeBytes / 1000L} KB"
            else -> "$sizeBytes B"
        }
}

data class MailMessage(
    val id: String,
    val threadId: String,
    val senderName: String,
    val senderEmail: String,
    val recipientNames: List<String>,
    val ccNames: List<String> = emptyList(),
    val subject: String,
    val body: String,
    val timestampMillis: Long,
    val isRead: Boolean = false,
    val isStarred: Boolean = false,
    val isImportant: Boolean = false,
    val isFromTeacher: Boolean = false,
    val attachments: List<MailAttachment> = emptyList(),
    val folder: MailFolder = MailFolder.INBOX,
    val scheduledAtMillis: Long? = null,
    val bodyLoaded: Boolean = true,
    val mailboxId: String? = null,
    val attachmentCountHint: Int = 0
)

data class MailDraft(
    val id: String,
    val to: String = "",
    val subject: String = "",
    val body: String = "",
    val replyToId: String? = null,
    val updatedAtMillis: Long = 0L
)

data class Channel(
    val id: String,
    val name: String,
    val description: String,
    val memberCount: Int,
    val lastMessagePreview: String,
    val lastActivityMillis: Long,
    val unreadCount: Int = 0,
    val isMuted: Boolean = false,
    val isPinned: Boolean = false,
    val mentionCount: Int = 0,
    val isDirect: Boolean = false,
    val isEncrypted: Boolean = false
) {
    val initials: String
        get() {
            val words = name.split(' ', '-', '(', ')').filter { it.isNotBlank() }
            return when {
                words.isEmpty() -> name.take(2).uppercase()
                words.size == 1 -> words[0].take(2).uppercase()
                else -> (words[0].take(1) + words[1].take(1)).uppercase()
            }
        }
}

data class ChatReaction(
    val emoji: String,
    val count: Int,
    val mine: Boolean = false
)

data class ChatMessage(
    val id: String,
    val channelId: String,
    val senderId: String,
    val senderName: String,
    val body: String,
    val timestampMillis: Long,
    val isOwn: Boolean = false,
    val isSystem: Boolean = false,
    val isPinned: Boolean = false,
    val isImportant: Boolean = false,
    val replyToId: String? = null,
    val replyToPreview: String? = null,
    val reactions: List<ChatReaction> = emptyList(),
    val attachmentNames: List<String> = emptyList(),
    val isEncrypted: Boolean = false
)

data class MessageDraft(
    val text: String = "",
    val replyToId: String? = null,
    val replyToPreview: String? = null,
    val updatedAtMillis: Long = 0L
)

data class SendRequest(
    val id: String,
    val kind: OutboxKind,
    val targetId: String,
    val targetLabel: String,
    val subject: String,
    val body: String,
    val replyToId: String? = null,
    val idempotencyKey: String = id
)

sealed interface SendResult {
    data class Success(val serverId: String) : SendResult
    data class RetryableFailure(val message: String) : SendResult
    data class AmbiguousFailure(val message: String) : SendResult
    data class NotSupported(val message: String) : SendResult
}

interface MailRepository {
    val capabilities: CommunicationCapabilities

    suspend fun loadMessages(folder: MailFolder = MailFolder.INBOX): List<MailMessage>
    suspend fun loadMessage(id: String): MailMessage?
    suspend fun send(request: SendRequest): SendResult
    suspend fun saveDraft(draft: MailDraft)
    suspend fun loadDrafts(): List<MailDraft>
    suspend fun deleteDraft(id: String)
    suspend fun setRead(id: String, read: Boolean)
    suspend fun setStarred(id: String, starred: Boolean)
    suspend fun setImportant(id: String, important: Boolean)
    suspend fun moveToFolder(id: String, folder: MailFolder)
}

interface ChatRepository {
    val capabilities: CommunicationCapabilities

    suspend fun loadChannels(): List<Channel>
    suspend fun loadMessages(channelId: String): List<ChatMessage>
    suspend fun send(request: SendRequest): SendResult
    suspend fun setMuted(channelId: String, muted: Boolean)
    suspend fun setPinned(channelId: String, pinned: Boolean)
    suspend fun toggleReaction(channelId: String, messageId: String, emoji: String)
    suspend fun setMessagePinned(channelId: String, messageId: String, pinned: Boolean)
    suspend fun markRead(channelId: String)
}
