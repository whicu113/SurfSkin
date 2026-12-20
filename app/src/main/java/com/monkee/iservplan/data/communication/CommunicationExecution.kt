package com.monkee.iservplan.data.communication

import kotlinx.coroutines.delay

/**
 * Executes one outbox item using the deterministic [OutboxLogic] state machine.
 * Used by [ScheduledSendWorker]; separated from Android worker glue so the logic stays testable.
 */
object CommunicationExecution {

    enum class Outcome {
        Done,
        Retry,
        Missing
    }

    suspend fun processOutbox(
        id: String,
        nowMillis: Long,
        demoMode: Boolean,
        runtime: CommunicationRuntime,
        demoDelayMillis: Long = 350L,
        faultMode: CommunicationFaultMode = CommunicationFaultMode.NONE
    ): Outcome {
        val items = runtime.outbox.value
        val item = items.firstOrNull { it.id == id } ?: return Outcome.Missing
        if (item.status == OutboxStatus.CANCELLED || item.status == OutboxStatus.SENT) return Outcome.Done

        var current = item
        if (current.status == OutboxStatus.SENDING) {
            current = OutboxLogic.recoverInterruptedSending(current)
            runtime.replaceOutboxItem(current)
            CommunicationNotifications.postOutboxStatus(runtime.appContext, current)
            return Outcome.Done
        }
        if (current.status == OutboxStatus.UNKNOWN) return Outcome.Done
        if (current.status == OutboxStatus.FAILED) {
            current = OutboxLogic.retry(current) ?: return Outcome.Done
        }
        if (current.status != OutboxStatus.SCHEDULED) return Outcome.Done

        // Never send before the planned wall-clock time. WorkManager may wake early after a
        // clock change; re-arm from inside the worker (append after the running work).
        val deferMillis = CommunicationWorkPolicy.outboxDeferralMillis(current, nowMillis)
        if (deferMillis > 0L) {
            runtime.rescheduleOutboxFromWorker(current.id, deferMillis)
            return Outcome.Done
        }

        val sending = OutboxLogic.beginSend(current, nowMillis) ?: return Outcome.Done
        runtime.replaceOutboxItem(sending)

        if (!demoMode) {
            val failed = OutboxLogic.markFailed(
                sending,
                "Geplanter Versand ist in diesem IServ-Modus nicht verfügbar."
            ) ?: sending
            runtime.replaceOutboxItem(failed)
            CommunicationNotifications.postOutboxStatus(runtime.appContext, failed)
            return Outcome.Done
        }

        val forcedFault = CommunicationWorkPolicy.forcedFaultOutcome(sending, faultMode)
        if (forcedFault != null) {
            runtime.replaceOutboxItem(forcedFault)
            CommunicationNotifications.postOutboxStatus(runtime.appContext, forcedFault)
            return Outcome.Done
        }

        val request = SendRequest(
            id = sending.id,
            kind = sending.kind,
            targetId = sending.targetId,
            targetLabel = sending.targetLabel,
            subject = sending.subject,
            body = sending.body,
            replyToId = sending.replyToId
        )

        // Local demo transport: no network, no real server. Simulates a short send.
        return try {
            delay(demoDelayMillis)
            val result = if (sending.kind == OutboxKind.MAIL) {
                runtime.demoMailRepository.send(request)
            } else {
                runtime.demoChatRepository.send(request)
            }
            when (result) {
                is SendResult.Success -> {
                    val sent = OutboxLogic.confirmSent(sending) ?: sending
                    runtime.replaceOutboxItem(sent)
                    CommunicationNotifications.postOutboxStatus(runtime.appContext, sent)
                    Outcome.Done
                }
                is SendResult.RetryableFailure -> {
                    val failed = OutboxLogic.markFailed(sending, result.message) ?: sending
                    runtime.replaceOutboxItem(failed)
                    CommunicationNotifications.postOutboxStatus(runtime.appContext, failed)
                    if (sending.attempts < OutboxLogic.MAX_RETRIES) Outcome.Retry else Outcome.Done
                }
                is SendResult.AmbiguousFailure -> {
                    val unknown = OutboxLogic.markUnknown(sending, result.message) ?: sending
                    runtime.replaceOutboxItem(unknown)
                    CommunicationNotifications.postOutboxStatus(runtime.appContext, unknown)
                    Outcome.Done
                }
                is SendResult.NotSupported -> {
                    val failed = OutboxLogic.markFailed(sending, result.message) ?: sending
                    runtime.replaceOutboxItem(failed)
                    CommunicationNotifications.postOutboxStatus(runtime.appContext, failed)
                    Outcome.Done
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // The send may or may not have reached the server. Never resend automatically.
            val unknown = OutboxLogic.markUnknown(sending, "Verbindung während des Sendens unterbrochen") ?: sending
            runtime.replaceOutboxItem(unknown)
            CommunicationNotifications.postOutboxStatus(runtime.appContext, unknown)
            Outcome.Done
        }
    }
}
