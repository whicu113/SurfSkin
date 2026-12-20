package com.monkee.iservplan.data.communication

enum class OutboxKind {
    MAIL,
    CHANNEL
}

enum class OutboxStatus {
    SCHEDULED,
    SENDING,
    SENT,
    FAILED,
    UNKNOWN,
    CANCELLED
}

data class OutboxItem(
    val id: String,
    val kind: OutboxKind,
    val targetId: String,
    val targetLabel: String,
    val subject: String,
    val body: String,
    val replyToId: String? = null,
    val scheduledAtMillis: Long,
    val createdAtMillis: Long,
    val status: OutboxStatus = OutboxStatus.SCHEDULED,
    val attempts: Int = 0,
    val lastAttemptAtMillis: Long? = null,
    val sendingStartedAtMillis: Long? = null,
    val lastError: String? = null,
    val resolvedNote: String? = null
) {
    val preview: String
        get() = body.replace('\n', ' ').trim().take(100)
}

/**
 * Pure state machine for the persistent outbox.
 *
 * Delivery guarantee: at-most-once local retry. A send that fails after the message may have
 * reached the server is moved to UNKNOWN and never resent automatically.
 */
object OutboxLogic {

    const val MAX_RETRIES = 3
    const val SENDING_LEASE_MS = 2L * 60L * 1000L

    fun createScheduled(
        id: String,
        kind: OutboxKind,
        targetId: String,
        targetLabel: String,
        subject: String,
        body: String,
        replyToId: String?,
        scheduledAtMillis: Long,
        nowMillis: Long
    ): OutboxItem = OutboxItem(
        id = id,
        kind = kind,
        targetId = targetId,
        targetLabel = targetLabel,
        subject = subject,
        body = body,
        replyToId = replyToId,
        scheduledAtMillis = scheduledAtMillis,
        createdAtMillis = nowMillis,
        status = OutboxStatus.SCHEDULED
    )

    fun isDue(item: OutboxItem, nowMillis: Long): Boolean =
        item.status == OutboxStatus.SCHEDULED && item.scheduledAtMillis <= nowMillis

    fun canEdit(item: OutboxItem): Boolean =
        item.status == OutboxStatus.SCHEDULED || item.status == OutboxStatus.FAILED

    fun canCancel(item: OutboxItem): Boolean =
        item.status == OutboxStatus.SCHEDULED || item.status == OutboxStatus.FAILED

    /** SCHEDULED -> SENDING. Returns null for any other state (prevents duplicate workers). */
    fun beginSend(item: OutboxItem, nowMillis: Long): OutboxItem? {
        if (item.status != OutboxStatus.SCHEDULED) return null
        return item.copy(
            status = OutboxStatus.SENDING,
            attempts = item.attempts + 1,
            lastAttemptAtMillis = nowMillis,
            sendingStartedAtMillis = nowMillis,
            lastError = null
        )
    }

    /** SENDING -> SENT, only after explicit server confirmation. */
    fun confirmSent(item: OutboxItem): OutboxItem? {
        if (item.status != OutboxStatus.SENDING) return null
        return item.copy(status = OutboxStatus.SENT, sendingStartedAtMillis = null, lastError = null)
    }

    /** SENDING -> FAILED for a confirmed, retryable failure before any data reached the server. */
    fun markFailed(item: OutboxItem, error: String?): OutboxItem? {
        if (item.status != OutboxStatus.SENDING) return null
        return item.copy(
            status = OutboxStatus.FAILED,
            sendingStartedAtMillis = null,
            lastError = error ?: "Senden fehlgeschlagen"
        )
    }

    /** SENDING -> UNKNOWN when the connection dropped after data may have been sent. */
    fun markUnknown(item: OutboxItem, reason: String?): OutboxItem? {
        if (item.status != OutboxStatus.SENDING) return null
        return item.copy(
            status = OutboxStatus.UNKNOWN,
            sendingStartedAtMillis = null,
            lastError = reason ?: "Zustellung unklar"
        )
    }

    /** Cancels a message that has not started sending. UNKNOWN and SENDING can never be cancelled silently. */
    fun cancel(item: OutboxItem): OutboxItem? {
        if (!canCancel(item)) return null
        return item.copy(status = OutboxStatus.CANCELLED, sendingStartedAtMillis = null)
    }

    /** FAILED -> SCHEDULED only while retries are left. */
    fun retry(item: OutboxItem): OutboxItem? {
        if (item.status != OutboxStatus.FAILED) return null
        if (item.attempts >= MAX_RETRIES) return null
        return item.copy(status = OutboxStatus.SCHEDULED, lastError = null, sendingStartedAtMillis = null)
    }

    /** Reschedules an editable message. Rescheduling clears FAILED state and error text. */
    fun reschedule(item: OutboxItem, newScheduledAtMillis: Long): OutboxItem? {
        if (!canEdit(item)) return null
        return item.copy(
            scheduledAtMillis = newScheduledAtMillis,
            status = OutboxStatus.SCHEDULED,
            lastError = null,
            resolvedNote = null
        )
    }

    /** User resolves an UNKNOWN delivery. Never automatic. */
    fun resolveUnknown(item: OutboxItem, delivered: Boolean, note: String? = null): OutboxItem? {
        if (item.status != OutboxStatus.UNKNOWN) return null
        return item.copy(
            status = if (delivered) OutboxStatus.SENT else OutboxStatus.FAILED,
            lastError = if (delivered) null else (note ?: "Vom Nutzer als nicht gesendet markiert"),
            resolvedNote = note
        )
    }

    /**
     * Recovers a SENDING item whose lease expired (process death, force-stop, duplicate worker).
     * The message may already have reached the server, so it becomes UNKNOWN and is never resent blindly.
     */
    fun recoverStaleSending(item: OutboxItem, nowMillis: Long): OutboxItem {
        if (item.status != OutboxStatus.SENDING) return item
        val started = item.sendingStartedAtMillis ?: 0L
        if (nowMillis - started < SENDING_LEASE_MS) return item
        return item.copy(
            status = OutboxStatus.UNKNOWN,
            sendingStartedAtMillis = null,
            lastError = "Sendevorgang wurde unterbrochen"
        )
    }

    /** Recovers a SENDING item immediately, e.g. when a worker (re)starts and finds a previous SENDING item. */
    fun recoverInterruptedSending(item: OutboxItem): OutboxItem {
        if (item.status != OutboxStatus.SENDING) return item
        return item.copy(
            status = OutboxStatus.UNKNOWN,
            sendingStartedAtMillis = null,
            lastError = "Sendevorgang wurde unterbrochen"
        )
    }

    /** Manual "send now" for a SCHEDULED or FAILED item. */
    fun sendNow(item: OutboxItem): OutboxItem? {
        if (!canEdit(item)) return null
        return item.copy(status = OutboxStatus.SCHEDULED, scheduledAtMillis = 0L, lastError = null)
    }

    fun statusLabel(status: OutboxStatus): String = when (status) {
        OutboxStatus.SCHEDULED -> "Geplant"
        OutboxStatus.SENDING -> "Wird gesendet"
        OutboxStatus.SENT -> "Gesendet"
        OutboxStatus.FAILED -> "Fehlgeschlagen"
        OutboxStatus.UNKNOWN -> "Status unbekannt"
        OutboxStatus.CANCELLED -> "Abgebrochen"
    }

    fun schedulingNotice(): String =
        "Dein Gerät muss zum geplanten Versandzeitpunkt eingeschaltet und mit dem Internet verbunden sein. " +
            "Die tatsächliche Zustellung hängt außerdem vom IServ-Server ab."

    fun unknownDeliveryNotice(): String =
        "Die Verbindung wurde unterbrochen, nachdem das Senden begonnen hat. " +
            "Die Nachricht wurde deshalb nicht erneut gesendet. Prüfe den Ausgang und lege fest, ob sie angekommen ist."
}
