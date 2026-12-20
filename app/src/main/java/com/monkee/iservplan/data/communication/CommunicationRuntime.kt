package com.monkee.iservplan.data.communication

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.monkee.iservplan.MainActivity
import com.monkee.iservplan.R
import com.monkee.iservplan.alarm.ReminderNotifyWorker
import com.monkee.iservplan.alarm.ScheduledSendWorker
import com.monkee.iservplan.alarm.SnoozeRestoreWorker
import com.monkee.iservplan.data.PrefsManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

object CommunicationDestinations {
    const val EXTRA_OPEN_DESTINATION = "com.monkee.iservplan.extra.OPEN_DESTINATION"
    const val MAIL = "mail"
    const val CHANNELS = "channels"
    const val SCHEDULED = "scheduled"
}

/**
 * Simple atomic JSON store in app-private storage for outbox, snoozes and local reminders.
 */
class CommunicationStore(context: Context) {
    private val dir: File = context.filesDir
    private val outboxFile = File(dir, "communication_outbox_v1.json")
    private val snoozeFile = File(dir, "communication_snooze_v1.json")
    private val reminderFile = File(dir, "communication_reminders_v1.json")

    private fun readJson(file: File): String {
        if (file.exists()) {
            runCatching { file.readText(Charsets.UTF_8) }.getOrNull()?.takeIf { it.isNotBlank() }?.let { return it }
        }
        val bak = File(file.parentFile, file.name + ".bak")
        if (bak.exists()) {
            runCatching { bak.readText(Charsets.UTF_8) }.getOrNull()?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return ""
    }

    private fun writeJson(file: File, content: String) {
        runCatching {
            if (file.exists()) {
                file.copyTo(File(file.parentFile, file.name + ".bak"), overwrite = true)
            }
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(content, Charsets.UTF_8)
            if (file.exists()) file.delete()
            tmp.renameTo(file)
        }
    }

    fun loadOutbox(): List<OutboxItem> = CommunicationCodec.decodeOutbox(readJson(outboxFile))
    fun saveOutbox(items: List<OutboxItem>) = writeJson(outboxFile, CommunicationCodec.encodeOutbox(items))

    fun loadSnoozes(): List<SnoozeItem> = CommunicationCodec.decodeSnoozes(readJson(snoozeFile))
    fun saveSnoozes(items: List<SnoozeItem>) = writeJson(snoozeFile, CommunicationCodec.encodeSnoozes(items))

    fun loadReminders(): List<LocalReminder> = CommunicationCodec.decodeReminders(readJson(reminderFile))
    fun saveReminders(items: List<LocalReminder>) = writeJson(reminderFile, CommunicationCodec.encodeReminders(items))
}

/**
 * Application-level coordinator for communication state. Holds the fake repositories (demo mode,
 * previews, tests) and the real WebView-fallback repositories, persists the outbox/snoozes/reminders,
 * and schedules background work with WorkManager.
 */
class CommunicationRuntime(
    private val context: Context,
    private val prefs: PrefsManager
) {
    val appContext: Context = context.applicationContext
    private val store = CommunicationStore(appContext)

    val demoMailRepository: FakeMailRepository = FakeMailRepository()
    val demoChatRepository: FakeChatRepository = FakeChatRepository()
    val realMailRepository: IservApiMailRepository = IservApiMailRepository()
    val realChatRepository: IservMatrixChatRepository = IservMatrixChatRepository()

    private val _outbox = MutableStateFlow(store.loadOutbox())
    val outbox: StateFlow<List<OutboxItem>> = _outbox.asStateFlow()

    private val _snoozes = MutableStateFlow(store.loadSnoozes())
    val snoozes: StateFlow<List<SnoozeItem>> = _snoozes.asStateFlow()

    private val _reminders = MutableStateFlow(store.loadReminders())
    val reminders: StateFlow<List<LocalReminder>> = _reminders.asStateFlow()

    val demoMode: Boolean get() = prefs.communicationDemoMode

    companion object {
        // Only the application context is ever stored, so the process-wide instance cannot leak an Activity.
        @SuppressLint("StaticFieldLeak")
        @Volatile
        private var sharedInstance: CommunicationRuntime? = null

        /**
         * Returns the process-wide runtime. WorkManager workers run in the app process and must
         * update the same StateFlows the UI collects, otherwise the "Geplant" screen stays stale.
         */
        fun getInstance(context: Context, prefs: PrefsManager): CommunicationRuntime =
            sharedInstance ?: synchronized(this) {
                sharedInstance ?: CommunicationRuntime(context.applicationContext, prefs).also { sharedInstance = it }
            }
    }

    fun mailRepository(): MailRepository =
        if (demoMode) demoMailRepository else realMailRepository

    fun chatRepository(): ChatRepository =
        if (demoMode) demoChatRepository else realChatRepository

    fun capabilities(): CommunicationCapabilities =
        if (demoMode) CommunicationCapabilities.DEMO_NATIVE else CommunicationCapabilities.READ_ONLY_ISERV_NATIVE

    /** Re-reads persisted state, e.g. after a background worker has changed the outbox. */
    fun refreshFromStore() {
        _outbox.value = store.loadOutbox()
        _snoozes.value = store.loadSnoozes()
        _reminders.value = store.loadReminders()
    }

    /**
     * Re-arms every pending communication job after boot, app start (for example after a
     * force-stop), package update or a clock/timezone change. WorkManager keeps its own work
     * across reboot, but app-level state can otherwise lose a pending job.
     */
    fun rearmPendingWork(nowMillis: Long = System.currentTimeMillis()) {
        restoreDueSnoozes(nowMillis)
        val outboxById = _outbox.value.associateBy { it.id }
        CommunicationWorkPolicy.outboxWork(_outbox.value, nowMillis).forEach { work ->
            val policy = outboxById[work.id]
                ?.let { CommunicationWorkPolicy.outboxRearmPolicy(it) }
                ?: RearmPolicy.REPLACE
            enqueueOutbox(
                work.id,
                work.delayMillis,
                if (policy == RearmPolicy.KEEP_EXISTING) ExistingWorkPolicy.KEEP else ExistingWorkPolicy.REPLACE
            )
        }
        CommunicationWorkPolicy.snoozeWork(_snoozes.value, nowMillis).forEach { work ->
            enqueueSnoozeRestore(work.id, work.delayMillis, ExistingWorkPolicy.REPLACE)
        }
        CommunicationWorkPolicy.reminderWork(_reminders.value, nowMillis).forEach { work ->
            enqueueReminder(work.id, work.delayMillis, ExistingWorkPolicy.REPLACE)
        }
    }

    private fun persistOutbox(items: List<OutboxItem>) {
        _outbox.value = items
        store.saveOutbox(items)
    }

    private fun persistSnoozes(items: List<SnoozeItem>) {
        _snoozes.value = items
        store.saveSnoozes(items)
    }

    private fun persistReminders(items: List<LocalReminder>) {
        _reminders.value = items
        store.saveReminders(items)
    }

    fun replaceOutboxItem(item: OutboxItem) {
        persistOutbox(_outbox.value.map { if (it.id == item.id) item else it })
    }

    // ── Outbox operations ────────────────────────────────────────────────

    fun scheduleMessage(
        kind: OutboxKind,
        targetId: String,
        targetLabel: String,
        subject: String,
        body: String,
        replyToId: String?,
        scheduledAtMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): OutboxItem {
        val item = OutboxLogic.createScheduled(
            id = UUID.randomUUID().toString(),
            kind = kind,
            targetId = targetId,
            targetLabel = targetLabel,
            subject = subject,
            body = body,
            replyToId = replyToId,
            scheduledAtMillis = scheduledAtMillis,
            nowMillis = nowMillis
        )
        persistOutbox(_outbox.value + item)
        enqueueOutbox(item.id, (scheduledAtMillis - nowMillis).coerceAtLeast(0L))
        return item
    }

    fun updateScheduledContent(id: String, targetLabel: String, subject: String, body: String): Boolean {
        val item = _outbox.value.firstOrNull { it.id == id } ?: return false
        if (!OutboxLogic.canEdit(item)) return false
        if (targetLabel.isBlank() || body.isBlank()) return false
        val updated = item.copy(
            targetLabel = targetLabel.trim(),
            subject = subject.trim(),
            body = body
        )
        persistOutbox(_outbox.value.map { if (it.id == id) updated else it })
        return true
    }

    fun cancelScheduled(id: String): Boolean {
        val item = _outbox.value.firstOrNull { it.id == id } ?: return false
        val cancelled = OutboxLogic.cancel(item) ?: return false
        persistOutbox(_outbox.value.map { if (it.id == id) cancelled else it })
        WorkManager.getInstance(appContext).cancelUniqueWork(outboxWorkName(id))
        return true
    }

    fun reschedule(id: String, newScheduledAtMillis: Long): Boolean {
        val item = _outbox.value.firstOrNull { it.id == id } ?: return false
        val updated = OutboxLogic.reschedule(item, newScheduledAtMillis) ?: return false
        persistOutbox(_outbox.value.map { if (it.id == id) updated else it })
        enqueueOutbox(id, (newScheduledAtMillis - System.currentTimeMillis()).coerceAtLeast(0L))
        return true
    }

    fun sendScheduledNow(id: String): Boolean {
        val item = _outbox.value.firstOrNull { it.id == id } ?: return false
        val updated = OutboxLogic.sendNow(item) ?: return false
        persistOutbox(_outbox.value.map { if (it.id == id) updated else it })
        enqueueOutbox(id, 0L)
        return true
    }

    fun retryScheduled(id: String): Boolean {
        val item = _outbox.value.firstOrNull { it.id == id } ?: return false
        val updated = OutboxLogic.retry(item) ?: return false
        persistOutbox(_outbox.value.map { if (it.id == id) updated else it })
        enqueueOutbox(id, 0L)
        return true
    }

    fun resolveUnknownDelivery(id: String, delivered: Boolean): Boolean {
        val item = _outbox.value.firstOrNull { it.id == id } ?: return false
        val updated = OutboxLogic.resolveUnknown(item, delivered) ?: return false
        persistOutbox(_outbox.value.map { if (it.id == id) updated else it })
        return true
    }

    private fun enqueueOutbox(
        id: String,
        delayMillis: Long,
        policy: ExistingWorkPolicy = ExistingWorkPolicy.REPLACE
    ) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<ScheduledSendWorker>()
            .setInputData(Data.Builder().putString(ScheduledSendWorker.KEY_OUTBOX_ID, id).build())
            .setInitialDelay(delayMillis.coerceAtLeast(0L), TimeUnit.MILLISECONDS)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(appContext).enqueueUniqueWork(
            outboxWorkName(id),
            policy,
            request
        )
    }

    /** Must be called from the running worker: append the follow-up work instead of cancelling itself. */
    fun rescheduleOutboxFromWorker(id: String, delayMillis: Long) {
        enqueueOutbox(id, delayMillis, ExistingWorkPolicy.APPEND_OR_REPLACE)
    }

    private fun outboxWorkName(id: String) = "communication_outbox_$id"

    // ── Snooze operations ────────────────────────────────────────────────

    fun snoozeMail(
        message: MailMessage,
        untilMillis: Long,
        originalPosition: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): SnoozeItem {
        val item = SnoozeLogic.snooze(
            id = UUID.randomUUID().toString(),
            kind = SnoozeKind.MAIL,
            itemId = message.id,
            conversationId = message.threadId,
            title = message.subject,
            preview = message.body.replace('\n', ' ').take(120),
            targetLabel = message.senderName,
            untilMillis = untilMillis,
            originalPosition = originalPosition,
            nowMillis = nowMillis
        )
        persistSnoozes(_snoozes.value + item)
        enqueueSnoozeRestore(item.id, untilMillis - nowMillis)
        return item
    }

    fun snoozeChannel(
        channel: Channel,
        untilMillis: Long,
        originalPosition: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): SnoozeItem {
        val item = SnoozeLogic.snooze(
            id = UUID.randomUUID().toString(),
            kind = SnoozeKind.CHANNEL,
            itemId = channel.id,
            conversationId = channel.id,
            title = channel.name,
            preview = channel.lastMessagePreview,
            targetLabel = channel.name,
            untilMillis = untilMillis,
            originalPosition = originalPosition,
            nowMillis = nowMillis
        )
        persistSnoozes(_snoozes.value + item)
        enqueueSnoozeRestore(item.id, untilMillis - nowMillis)
        return item
    }

    fun cancelSnooze(snoozeId: String) {
        persistSnoozes(SnoozeLogic.cancel(_snoozes.value, snoozeId))
        WorkManager.getInstance(appContext).cancelUniqueWork(snoozeWorkName(snoozeId))
    }

    /** Restores all expired snoozes. Returns the restored items so the UI can update. */
    fun restoreDueSnoozes(nowMillis: Long = System.currentTimeMillis()): List<SnoozeItem> {
        val (_, due) = SnoozeLogic.restore(_snoozes.value, nowMillis)
        if (due.isEmpty()) return emptyList()
        val delivered = due.filter { CommunicationNotifications.postSnoozeRestored(appContext, it) }
        val deliveredIds = delivered.map { it.id }.toSet()
        val remaining = CommunicationWorkPolicy.snoozesToKeepAfterRestore(_snoozes.value, nowMillis, deliveredIds)
        if (remaining != _snoozes.value) {
            persistSnoozes(remaining)
        }
        return delivered
    }

    private fun enqueueSnoozeRestore(
        snoozeId: String,
        delayMillis: Long,
        policy: ExistingWorkPolicy = ExistingWorkPolicy.REPLACE
    ) {
        val request = OneTimeWorkRequestBuilder<SnoozeRestoreWorker>()
            .setInputData(Data.Builder().putString(SnoozeRestoreWorker.KEY_SNOOZE_ID, snoozeId).build())
            .setInitialDelay(delayMillis.coerceAtLeast(0L), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(appContext).enqueueUniqueWork(
            snoozeWorkName(snoozeId),
            policy,
            request
        )
    }

    /** Must be called from the running worker: append the follow-up work instead of cancelling itself. */
    fun rescheduleSnoozeRestoreFromWorker(snoozeId: String, delayMillis: Long) {
        enqueueSnoozeRestore(snoozeId, delayMillis, ExistingWorkPolicy.APPEND_OR_REPLACE)
    }

    private fun snoozeWorkName(snoozeId: String) = "communication_snooze_$snoozeId"

    // ── Local reminders ──────────────────────────────────────────────────

    fun addReminder(reminder: LocalReminder) {
        persistReminders(_reminders.value.filterNot { it.id == reminder.id } + reminder)
        val delay = (reminder.remindAtMillis - System.currentTimeMillis()).coerceAtLeast(0L)
        enqueueReminder(reminder.id, delay)
    }

    private fun enqueueReminder(
        reminderId: String,
        delayMillis: Long,
        policy: ExistingWorkPolicy = ExistingWorkPolicy.REPLACE
    ) {
        val request = OneTimeWorkRequestBuilder<ReminderNotifyWorker>()
            .setInputData(Data.Builder().putString(ReminderNotifyWorker.KEY_REMINDER_ID, reminderId).build())
            .setInitialDelay(delayMillis.coerceAtLeast(0L), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(appContext).enqueueUniqueWork(
            reminderWorkName(reminderId),
            policy,
            request
        )
    }

    /** Must be called from the running worker: append the follow-up work instead of cancelling itself. */
    fun rescheduleReminderFromWorker(reminderId: String, delayMillis: Long) {
        enqueueReminder(reminderId, delayMillis, ExistingWorkPolicy.APPEND_OR_REPLACE)
    }

    /** Removes a reminder after its notification was posted, without cancelling the running worker. */
    fun removeDeliveredReminder(id: String) {
        persistReminders(_reminders.value.filterNot { it.id == id })
    }

    fun deleteReminder(id: String) {
        persistReminders(_reminders.value.filterNot { it.id == id })
        WorkManager.getInstance(appContext).cancelUniqueWork(reminderWorkName(id))
    }

    private fun reminderWorkName(reminderId: String) = "communication_reminder_$reminderId"

    // ── Demo-mode trigger helpers (Developer Options) ────────────────────

    fun scheduleDemoScheduledMessageIn(seconds: Long = 5L): OutboxItem {
        val now = System.currentTimeMillis()
        return scheduleMessage(
            kind = OutboxKind.MAIL,
            targetId = "frau.mueller@amgsnet.de",
            targetLabel = "Frau Müller",
            subject = "Test: Geplanter Versand",
            body = "Diese Demo-Nachricht wird automatisch in $seconds Sekunden zugestellt. Es wird nichts an einen echten Server gesendet.",
            replyToId = null,
            scheduledAtMillis = now + seconds * 1000L,
            nowMillis = now
        )
    }

    /**
     * Schedules one demo send, one snooze restore and one local reminder for background tests
     * (reboot, force-stop, Doze, clock/timezone changes). Nothing leaves the device.
     */
    fun scheduleDemoBackgroundTestIn(seconds: Long = 120L) {
        val now = System.currentTimeMillis()
        val target = now + seconds * 1000L
        scheduleMessage(
            kind = OutboxKind.MAIL,
            targetId = "frau.mueller@amgsnet.de",
            targetLabel = "Frau Müller",
            subject = "Test: Hintergrund (${seconds}s)",
            body = "Diese Demo-Nachricht plant Senden, Snooze und Erinnerung gemeinsam. Es wird nichts an einen echten Server gesendet.",
            replyToId = null,
            scheduledAtMillis = target,
            nowMillis = now
        )
        demoMailRepository.messages.value.firstOrNull()?.let { mail ->
            snoozeMail(
                message = mail,
                untilMillis = target,
                originalPosition = 0,
                nowMillis = now
            )
        }
        addReminder(
            LocalReminder(
                id = "bg_test_reminder_$now",
                title = "Test-Erinnerung",
                sourceText = "Hintergrundtest: Senden, Snooze und Erinnerung in $seconds Sekunden",
                date = SchedulingLogic.toZoned(target).toLocalDate(),
                remindAtMillis = target,
                createdAtMillis = now
            )
        )
    }

    fun triggerDemoDigestNotification() {
        val prefs = PrefsManager(appContext)
        val now = System.currentTimeMillis()
        val items = listOf(
            DigestNotification(
                id = "digest_demo_1",
                kind = DigestNotificationKind.MAIL,
                sender = "Frau Müller",
                title = "Klausur am 14.01.",
                preview = "Erinnerung an Raum und Hilfsmittel",
                conversationId = "thread_klausur",
                receivedAtMillis = now - 20 * 60_000L
            ),
            DigestNotification(
                id = "digest_demo_2",
                kind = DigestNotificationKind.CHANNEL,
                sender = "Klasse 12a",
                title = "Klasse 12a",
                preview = "Lena: Bringt jemand die Kopien mit?",
                conversationId = "ch_12a",
                receivedAtMillis = now - 5 * 60_000L
            )
        )
        CommunicationNotifications.postDigest(
            context = appContext,
            items = items,
            digestEnabled = prefs.classroomModeEnabled,
            allowList = prefs.classroomAllowList.toSet()
        )
    }
}

/**
 * Notification channels, grouping and deep links for communication events.
 * Never includes message bodies in logs; notifications show only the minimal preview.
 */
object CommunicationNotifications {

    const val CHANNEL_OUTBOX = "communication_outbox"
    const val CHANNEL_SNOOZE = "communication_snooze"
    const val CHANNEL_DIGEST = "communication_digest"
    const val CHANNEL_REMINDER = "communication_reminder"

    private const val NOTIFICATION_OUTBOX_BASE = 5200
    private const val NOTIFICATION_SNOOZE_BASE = 5400
    private const val NOTIFICATION_DIGEST = 5600
    private const val NOTIFICATION_REMINDER_BASE = 5800

    private fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channels = listOf(
            NotificationChannel(
                CHANNEL_OUTBOX,
                "Geplante Nachrichten",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "Status von geplanten Mails und Nachrichten" },
            NotificationChannel(
                CHANNEL_SNOOZE,
                "Erinnerungen an zurückgestellte Nachrichten",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "Zeigt zurückgestellte Mails und Kanäle wieder an" },
            NotificationChannel(
                CHANNEL_DIGEST,
                "Pausen-Digest",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "Gruppierte Benachrichtigungen nach Lessonende" },
            NotificationChannel(
                CHANNEL_REMINDER,
                "Terminerinnerungen",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "Lokale Erinnerungen aus erkannten Terminen" }
        )
        channels.forEach { manager.createNotificationChannel(it) }
    }

    private fun canPost(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        }
        return true
    }

    private fun destinationIntent(
        context: Context,
        destination: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(CommunicationDestinations.EXTRA_OPEN_DESTINATION, destination)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun post(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        text: String,
        destination: String,
        groupKey: String? = null
    ): Boolean {
        if (!canPost(context)) return false
        return runCatching {
            ensureChannels(context)
            val builder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setContentIntent(destinationIntent(context, destination, notificationId))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            if (groupKey != null) builder.setGroup(groupKey).setGroupSummary(false)
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.notify(notificationId, builder.build())
        }.isSuccess
    }

    fun postOutboxStatus(context: Context, item: OutboxItem) {
        val title = when (item.status) {
            OutboxStatus.SENT -> "Geplant gesendet"
            OutboxStatus.FAILED -> "Geplant fehlgeschlagen"
            OutboxStatus.UNKNOWN -> "Zustellung unklar"
            OutboxStatus.CANCELLED -> "Geplant abgebrochen"
            OutboxStatus.SENDING -> "Wird gesendet"
            OutboxStatus.SCHEDULED -> "Geplant"
        }
        val text = buildString {
            append(item.targetLabel)
            if (item.subject.isNotBlank()) append(" · ${item.subject}")
            item.lastError?.takeIf { it.isNotBlank() }?.let { append(" – $it") }
        }
        val destination = if (item.status == OutboxStatus.SENT) {
            if (item.kind == OutboxKind.MAIL) CommunicationDestinations.MAIL else CommunicationDestinations.CHANNELS
        } else {
            CommunicationDestinations.SCHEDULED
        }
        post(
            context = context,
            channelId = CHANNEL_OUTBOX,
            notificationId = NOTIFICATION_OUTBOX_BASE + (item.id.hashCode() and 0x3FF),
            title = title,
            text = text,
            destination = destination
        )
    }

    fun postSnoozeRestored(context: Context, item: SnoozeItem): Boolean {
        val destination = if (item.kind == SnoozeKind.MAIL) CommunicationDestinations.MAIL else CommunicationDestinations.CHANNELS
        return post(
            context = context,
            channelId = CHANNEL_SNOOZE,
            notificationId = NOTIFICATION_SNOOZE_BASE + (item.id.hashCode() and 0x3FF),
            title = "Zurückgestellt: ${item.title.ifBlank { item.targetLabel }}",
            text = item.preview.ifBlank { "Erinnerung ist fällig." },
            destination = destination
        )
    }

    fun postDigest(
        context: Context,
        items: List<DigestNotification>,
        digestEnabled: Boolean,
        allowList: Set<String>
    ) {
        if (items.isEmpty()) return
        if (!digestEnabled) {
            items.forEach { n ->
                post(
                    context = context,
                    channelId = CHANNEL_DIGEST,
                    notificationId = NOTIFICATION_DIGEST + (n.id.hashCode() and 0x3FF),
                    title = n.sender,
                    text = "${n.title}: ${n.preview}",
                    destination = if (n.kind == DigestNotificationKind.MAIL) CommunicationDestinations.MAIL else CommunicationDestinations.CHANNELS
                )
            }
            return
        }
        ensureChannels(context)
        val lines = items.joinToString("\n") { "${it.sender}: ${it.preview}" }
        val summaryTitle = DigestLogic.formatDigestTitle(items.size)
        if (!canPost(context)) return
        val builder = NotificationCompat.Builder(context, CHANNEL_DIGEST)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(summaryTitle)
            .setContentText("${items.size} Nachrichten gesammelt")
            .setStyle(NotificationCompat.InboxStyle().setBigContentTitle(summaryTitle).also { style ->
                items.take(5).forEach { style.addLine("${it.sender}: ${it.preview.take(60)}") }
            })
            .setAutoCancel(true)
            .setContentIntent(destinationIntent(context, CommunicationDestinations.MAIL, NOTIFICATION_DIGEST))
            .setGroup("communication_digest_group")
            .setGroupSummary(true)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_DIGEST, builder.build())
        items.forEach { n ->
            val itemBuilder = NotificationCompat.Builder(context, CHANNEL_DIGEST)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(n.sender)
                .setContentText("${n.title}: ${n.preview}")
                .setAutoCancel(true)
                .setContentIntent(
                    destinationIntent(
                        context,
                        if (n.kind == DigestNotificationKind.MAIL) CommunicationDestinations.MAIL else CommunicationDestinations.CHANNELS,
                        NOTIFICATION_DIGEST + (n.id.hashCode() and 0x3FF)
                    )
                )
                .setGroup("communication_digest_group")
            manager.notify(NOTIFICATION_DIGEST + 1 + (n.id.hashCode() and 0x3FF), itemBuilder.build())
        }
        if (allowList.isNotEmpty()) {
            // Allow-list is applied before grouping; kept in signature for callers that filter early.
        }
    }

    fun postReminder(context: Context, reminder: LocalReminder): Boolean {
        return post(
            context = context,
            channelId = CHANNEL_REMINDER,
            notificationId = NOTIFICATION_REMINDER_BASE + (reminder.id.hashCode() and 0x3FF),
            title = "Termin: ${reminder.title}",
            text = "Erkannt aus einer Nachricht: ${reminder.sourceText.take(120)}",
            destination = CommunicationDestinations.MAIL
        )
    }
}
