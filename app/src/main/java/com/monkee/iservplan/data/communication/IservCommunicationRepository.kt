package com.monkee.iservplan.data.communication

/**
 * Real Mail/Chat repositories for an authenticated IServ installation.
 *
 * No external IMAP/SMTP server settings were verified for this installation, and the IServ
 * Messenger is not assumed to be a Matrix server. Therefore all native inbox and send
 * capabilities are reported as WEBVIEW/UNSUPPORTED. Reading and sending happens exclusively
 * through the already-authenticated IServ WebView session. No API endpoint is guessed or invented.
 */
class IservMailRepository : MailRepository {
    override val capabilities: CommunicationCapabilities = CommunicationCapabilities.WEBVIEW_FALLBACK

    override suspend fun loadMessages(folder: MailFolder): List<MailMessage> = emptyList()

    override suspend fun loadMessage(id: String): MailMessage? = null

    override suspend fun send(request: SendRequest): SendResult =
        SendResult.NotSupported("Mail wird über die angemeldete IServ-Webansicht gesendet.")

    override suspend fun saveDraft(draft: MailDraft) = Unit

    override suspend fun loadDrafts(): List<MailDraft> = emptyList()

    override suspend fun deleteDraft(id: String) = Unit

    override suspend fun setRead(id: String, read: Boolean): Unit = Unit

    override suspend fun setStarred(id: String, starred: Boolean): Unit = Unit

    override suspend fun setImportant(id: String, important: Boolean): Unit = Unit

    override suspend fun moveToFolder(id: String, folder: MailFolder): Unit = Unit
}

class IservChatRepository : ChatRepository {
    override val capabilities: CommunicationCapabilities = CommunicationCapabilities.WEBVIEW_FALLBACK

    override suspend fun loadChannels(): List<Channel> = emptyList()

    override suspend fun loadMessages(channelId: String): List<ChatMessage> = emptyList()

    override suspend fun send(request: SendRequest): SendResult =
        SendResult.NotSupported("Nachrichten werden über die angemeldete IServ-Webansicht gesendet.")

    override suspend fun setMuted(channelId: String, muted: Boolean): Unit = Unit

    override suspend fun setPinned(channelId: String, pinned: Boolean): Unit = Unit

    override suspend fun toggleReaction(channelId: String, messageId: String, emoji: String): Unit = Unit

    override suspend fun setMessagePinned(channelId: String, messageId: String, pinned: Boolean): Unit = Unit

    override suspend fun markRead(channelId: String): Unit = Unit
}
