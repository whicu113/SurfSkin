package com.monkee.iservplan.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.ReplyAll
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.MarkEmailUnread
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.monkee.iservplan.data.HolidayPeriod
import com.monkee.iservplan.data.communication.CommunicationCapabilities
import com.monkee.iservplan.data.communication.CommunicationRuntime
import com.monkee.iservplan.data.communication.DateDetector
import com.monkee.iservplan.data.communication.FakeMailRepository
import com.monkee.iservplan.data.communication.IservApiMailRepository
import com.monkee.iservplan.data.communication.IservMailboxInfo
import com.monkee.iservplan.data.communication.MailDraft
import com.monkee.iservplan.data.communication.MailFilter
import com.monkee.iservplan.data.communication.MailFolder
import com.monkee.iservplan.data.communication.MailLoadState
import com.monkee.iservplan.data.communication.MailMessage
import com.monkee.iservplan.data.communication.MailRepository
import com.monkee.iservplan.data.communication.OutboxKind
import com.monkee.iservplan.data.communication.OutboxStatus
import com.monkee.iservplan.data.communication.SendRequest
import com.monkee.iservplan.data.communication.SendResult
import com.monkee.iservplan.data.communication.SnoozeKind
import com.monkee.iservplan.data.communication.SnoozeLogic
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.WednesdayAbConfig
import com.monkee.iservplan.ui.components.AppInitialAvatar
import com.monkee.iservplan.ui.components.AppSectionHeader
import com.monkee.iservplan.ui.components.AppStateCard
import com.monkee.iservplan.ui.components.AppStatusPill
import com.monkee.iservplan.ui.components.AppUnreadBadge
import com.monkee.iservplan.ui.components.TagesbandCardPill
import com.monkee.iservplan.ui.components.TagesbandFilterTile
import com.monkee.iservplan.ui.components.TagesbandScreenHeader
import com.monkee.iservplan.ui.components.tagesbandAccentForKey
import com.monkee.iservplan.ui.components.tagesbandAccentsForKeys
import com.monkee.iservplan.ui.components.tagesbandInkOn
import com.monkee.iservplan.ui.theme.AppAnim
import com.monkee.iservplan.ui.theme.AppRadius
import com.monkee.iservplan.ui.theme.AppSizes
import com.monkee.iservplan.ui.theme.AppSpacing
import com.monkee.iservplan.ui.theme.SpaceGroteskFontFamily
import com.monkee.iservplan.ui.theme.StatusNormal
import com.monkee.iservplan.ui.theme.StatusSubstitution
import com.monkee.iservplan.ui.theme.SubjectPalette
import com.monkee.iservplan.ui.theme.TagesbandDimens
import com.monkee.iservplan.ui.theme.TagesbandTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

/**
 * Modern native Mail experience: list, filters, search, detail, composer, snooze and scheduled overview.
 * In production without a verified native backend it shows an honest WebView fallback instead.
 */
@Composable
fun MailScreen(
    repository: MailRepository,
    capabilities: CommunicationCapabilities,
    runtime: CommunicationRuntime,
    lessons: List<Lesson>,
    wednesdayAbConfig: WednesdayAbConfig,
    holidays: List<HolidayPeriod>,
    undoWindowSeconds: Int = 7,
    openScheduledRequest: Boolean = false,
    onScheduledRequestConsumed: () -> Unit = {},
    onOpenWeb: () -> Unit = {}
) {
    if (!capabilities.isNative(capabilities.mailInbox)) {
        CommunicationFallbackScreen(title = "Mail", capabilities = capabilities, onOpenWeb = onOpenWeb)
        return
    }

    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val fakeRepo = repository as? FakeMailRepository
    val apiRepo = repository as? IservApiMailRepository
    val isReadOnlyMail = !capabilities.isNative(capabilities.mailSend)

    var messages by remember { mutableStateOf<List<MailMessage>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var mailLoadState by remember { mutableStateOf<MailLoadState>(MailLoadState.Idle) }
    var mailboxes by remember { mutableStateOf<List<IservMailboxInfo>>(emptyList()) }
    var activeFolder by remember { mutableStateOf(MailFolder.INBOX) }
    var totalInFolder by remember { mutableStateOf(0) }
    var unreadConfirmTarget by remember { mutableStateOf<MailMessage?>(null) }

    LaunchedEffect(repository) {
        loading = true
        if (apiRepo != null) {
            apiRepo.loadMailboxes()
            apiRepo.loadMessagesPage(activeFolder, offset = 0, limit = 30, append = false)
        } else {
            messages = runCatching { repository.loadMessages(MailFolder.INBOX) }
                .getOrDefault(emptyList())
                .filter { it.folder == MailFolder.INBOX }
        }
        loading = false
    }
    LaunchedEffect(fakeRepo) {
        fakeRepo?.messages?.collect { list ->
            messages = list.filter { it.folder == MailFolder.INBOX }
            loading = false
        }
    }
    LaunchedEffect(apiRepo) {
        apiRepo?.messages?.collect { list -> messages = list }
    }
    LaunchedEffect(apiRepo) {
        apiRepo?.mailboxes?.collect { list -> mailboxes = list }
    }
    LaunchedEffect(apiRepo) {
        apiRepo?.totalInFolder?.collect { total -> totalInFolder = total }
    }
    LaunchedEffect(apiRepo) {
        apiRepo?.activeFolder?.collect { f -> activeFolder = f }
    }
    LaunchedEffect(apiRepo) {
        apiRepo?.loadState?.collect { st ->
            mailLoadState = st
            loading = st is MailLoadState.Loading
        }
    }

    val outbox by runtime.outbox.collectAsState()
    val snoozes by runtime.snoozes.collectAsState()
    val snoozedMailIds = remember(snoozes) {
        snoozes.filter { it.kind == SnoozeKind.MAIL }.map { it.itemId }.toSet()
    }
    val scheduledCount = remember(outbox) {
        outbox.count { it.kind == OutboxKind.MAIL && (it.status == OutboxStatus.SCHEDULED || it.status == OutboxStatus.SENDING) }
    }

    var searchActive by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(MailFilter.ALL) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var composerDraft by remember { mutableStateOf<MailDraft?>(null) }
    var showScheduled by remember { mutableStateOf(false) }
    var snoozeTarget by remember { mutableStateOf<MailMessage?>(null) }
    var pendingUndoJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(openScheduledRequest) {
        if (openScheduledRequest) {
            showScheduled = true
            onScheduledRequestConsumed()
        }
    }

    LaunchedEffect(selectedId, messages) {
        if (selectedId != null && messages.none { it.id == selectedId }) {
            selectedId = null
        }
    }

    val selectedMessage = selectedId?.let { id -> messages.firstOrNull { it.id == id } }
    val unreadCount = messages.count { !it.isRead }
    val visibleMessages = remember(messages, snoozedMailIds, filter, query) {
        messages
            .filter { it.id !in snoozedMailIds }
            .filter { message ->
                when (filter) {
                    MailFilter.ALL -> true
                    MailFilter.UNREAD -> !message.isRead
                    MailFilter.ATTACHMENTS -> message.attachments.isNotEmpty() || message.attachmentCountHint > 0
                    MailFilter.TEACHERS -> message.isFromTeacher
                    MailFilter.STARRED -> message.isStarred
                }
            }
            .filter { message ->
                val q = query.trim().lowercase()
                q.isEmpty() ||
                    message.senderName.lowercase().contains(q) ||
                    message.senderEmail.lowercase().contains(q) ||
                    message.subject.lowercase().contains(q) ||
                    message.body.lowercase().contains(q)
            }
            .sortedByDescending { it.timestampMillis }
    }

    fun showMessage(text: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(text)
        }
    }

    fun sendWithUndo(draft: MailDraft) {
        composerDraft = null
        val seconds = undoWindowSeconds.coerceIn(5, 10)
        pendingUndoJob?.cancel()
        pendingUndoJob = scope.launch {
            val result = withTimeoutOrNull(seconds * 1000L) {
                snackbarHostState.showSnackbar(
                    message = "Wird in $seconds s gesendet …",
                    actionLabel = "Rückgängig",
                    duration = SnackbarDuration.Indefinite
                )
            }
            snackbarHostState.currentSnackbarData?.dismiss()
            if (result == SnackbarResult.ActionPerformed) {
                composerDraft = draft
            } else {
                val request = SendRequest(
                    id = UUID.randomUUID().toString(),
                    kind = OutboxKind.MAIL,
                    targetId = draft.to,
                    targetLabel = draft.to,
                    subject = draft.subject,
                    body = draft.body,
                    replyToId = draft.replyToId
                )
                val sendResult = runCatching { repository.send(request) }
                    .getOrElse { SendResult.RetryableFailure("Mail konnte nicht gesendet werden.") }
                if (sendResult is SendResult.Success) {
                    runCatching { repository.deleteDraft(draft.id) }
                    snackbarHostState.showSnackbar("Mail gesendet")
                } else {
                    runCatching { repository.saveDraft(draft) }
                    composerDraft = draft
                    snackbarHostState.showSnackbar("Mail konnte nicht gesendet werden.")
                }
            }
        }
    }

    fun scheduleMail(draft: MailDraft, epochMillis: Long) {
        runtime.scheduleMessage(
            kind = OutboxKind.MAIL,
            targetId = draft.to,
            targetLabel = draft.to,
            subject = draft.subject,
            body = draft.body,
            replyToId = draft.replyToId,
            scheduledAtMillis = epochMillis
        )
        scope.launch { runCatching { repository.deleteDraft(draft.id) } }
        composerDraft = null
        showMessage("Geplant für ${com.monkee.iservplan.data.communication.SchedulingLogic.formatSchedule(epochMillis, COMMUNICATION_ZONE)}")
    }

    val draftToReply: (MailMessage, Boolean, Boolean) -> Unit = { message, all, forward ->
        val subject = when {
            forward -> if (message.subject.startsWith("Fwd:", ignoreCase = true)) message.subject else "Fwd: ${message.subject}"
            else -> if (message.subject.startsWith("Re:", ignoreCase = true)) message.subject else "Re: ${message.subject}"
        }
        val recipients = when {
            forward -> ""
            all -> (listOf(message.senderEmail) + message.recipientNames).distinct().joinToString(", ")
            else -> message.senderEmail
        }
        val quoted = if (forward) {
            "\n\n--- Ursprüngliche Nachricht ---\nVon: ${message.senderName} <${message.senderEmail}>\nGesendet: ${formatMessageDate(message.timestampMillis)}\nBetreff: ${message.subject}\n\n${message.body}"
        } else {
            ""
        }
        composerDraft = MailDraft(
            id = "draft_${UUID.randomUUID()}",
            to = recipients,
            subject = subject,
            body = quoted,
            replyToId = if (forward) null else message.id
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = TagesbandTheme.colors.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
        when {
            showScheduled -> {
                ScheduledScreen(
                    items = outbox,
                    runtime = runtime,
                    zone = COMMUNICATION_ZONE,
                    lessons = lessons,
                    wednesdayAbConfig = wednesdayAbConfig,
                    holidays = holidays,
                    onClose = { showScheduled = false }
                )
            }
            composerDraft != null -> {
                val draft = composerDraft!!
                MailComposerScreen(
                    draft = draft,
                    repository = repository,
                    lessons = lessons,
                    wednesdayAbConfig = wednesdayAbConfig,
                    holidays = holidays,
                    zone = COMMUNICATION_ZONE,
                    onBack = { composerDraft = null },
                    onSend = { updated -> sendWithUndo(updated) },
                    onSchedule = { updated, epoch -> scheduleMail(updated, epoch) }
                )
            }
            selectedMessage != null -> {
                MailDetailScreen(
                    message = selectedMessage,
                    repository = repository,
                    runtime = runtime,
                    zone = COMMUNICATION_ZONE,
                    onBack = { selectedId = null },
                    onReply = { message, all, forward ->
                        if (isReadOnlyMail) onOpenWeb() else draftToReply(message, all, forward)
                    },
                    onSnooze = { snoozeTarget = it }
                )
            }
            else -> {
                val hasMorePages = apiRepo != null && messages.size < totalInFolder
                val apiUnread = mailboxes.firstOrNull { it.folder == activeFolder }?.unreadCount ?: unreadCount
                MailListContent(
                    messages = visibleMessages,
                    totalCount = if (apiRepo != null) totalInFolder else messages.size,
                    unreadCount = if (apiRepo != null) apiUnread else unreadCount,
                    loading = loading,
                    isReadOnly = isReadOnlyMail,
                    mailLoadState = mailLoadState,
                    mailboxes = mailboxes,
                    activeFolder = activeFolder,
                    hasMorePages = hasMorePages,
                    filter = filter,
                    searchActive = searchActive,
                    query = query,
                    scheduledCount = if (isReadOnlyMail) 0 else scheduledCount,
                    onFolderChange = { folder ->
                        activeFolder = folder
                        scope.launch {
                            apiRepo?.loadMessagesPage(folder, offset = 0, limit = 30, append = false)
                        }
                    },
                    onRefresh = {
                        scope.launch {
                            apiRepo?.loadMailboxes()
                            apiRepo?.loadMessagesPage(activeFolder, offset = 0, limit = 30, append = false)
                        }
                    },
                    onLoadMore = {
                        scope.launch {
                            apiRepo?.loadMessagesPage(activeFolder, offset = messages.size, limit = 30, append = true)
                        }
                    },
                    onOpenWeb = onOpenWeb,
                    onFilterChange = { filter = it },
                    onSearchToggle = {
                        searchActive = !searchActive
                        if (!searchActive) query = ""
                    },
                    onQueryChange = { query = it },
                    onOpenScheduled = { showScheduled = true },
                    onOpenMessage = { msg ->
                        if (apiRepo != null && !msg.isRead && !msg.bodyLoaded) {
                            unreadConfirmTarget = msg
                        } else {
                            selectedId = msg.id
                            if (apiRepo != null && !msg.bodyLoaded) {
                                scope.launch { apiRepo.loadMessage(msg.id) }
                            }
                        }
                    },
                    onCompose = {
                        if (isReadOnlyMail) {
                            onOpenWeb()
                        } else {
                            composerDraft = MailDraft(
                                id = "draft_${UUID.randomUUID()}",
                                updatedAtMillis = System.currentTimeMillis()
                            )
                        }
                    },
                    onToggleRead = { message ->
                        scope.launch { runCatching { repository.setRead(message.id, !message.isRead) } }
                    },
                    onToggleStar = { message ->
                        scope.launch {
                            runCatching { repository.setStarred(message.id, !message.isStarred) }
                            showMessage(if (message.isStarred) "Markierung entfernt" else "Mail markiert")
                        }
                    },
                    onMoveToTrash = { message ->
                        scope.launch { runCatching { repository.moveToFolder(message.id, MailFolder.TRASH) } }
                        showMessage("In den Papierkorb verschoben")
                    },
                    onSnoozeRequest = { snoozeTarget = it }
                )
            }
        }
        }
    }

    unreadConfirmTarget?.let { target ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { unreadConfirmTarget = null },
            containerColor = TagesbandTheme.colors.tabBar,
            titleContentColor = TagesbandTheme.colors.ink,
            textContentColor = TagesbandTheme.colors.textSubtitle,
            title = {
                Text(
                    text = "Ungelesene Mail öffnen?",
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text("Beim Öffnen wird die Mail in IServ als gelesen markiert.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        unreadConfirmTarget = null
                        selectedId = target.id
                        if (apiRepo != null && !target.bodyLoaded) {
                            scope.launch { apiRepo.loadMessage(target.id) }
                        }
                    }
                ) {
                    Text("Öffnen")
                }
            },
            dismissButton = {
                TextButton(onClick = { unreadConfirmTarget = null }) {
                    Text("Abbrechen")
                }
            }
        )
    }

    snoozeTarget?.let { target ->
        SnoozeSheet(
            title = "Mail zurückstellen",
            subtitle = target.subject.ifBlank { target.senderName },
            zone = COMMUNICATION_ZONE,
            onSelect = { untilMillis ->
                val item = runtime.snoozeMail(
                    message = target,
                    untilMillis = untilMillis,
                    originalPosition = messages.indexOfFirst { it.id == target.id }
                )
                snoozeTarget = null
                selectedId = null
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    val result = snackbarHostState.showSnackbar(
                        message = "Zurückgestellt bis ${SnoozeLogic.formatSnoozeUntil(untilMillis, COMMUNICATION_ZONE)}",
                        actionLabel = "Rückgängig",
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        runtime.cancelSnooze(item.id)
                    }
                }
            },
            onDismiss = { snoozeTarget = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MailListContent(
    messages: List<MailMessage>,
    totalCount: Int,
    unreadCount: Int,
    loading: Boolean,
    isReadOnly: Boolean = false,
    mailLoadState: MailLoadState = MailLoadState.Idle,
    mailboxes: List<IservMailboxInfo> = emptyList(),
    activeFolder: MailFolder = MailFolder.INBOX,
    hasMorePages: Boolean = false,
    filter: MailFilter,
    searchActive: Boolean,
    query: String,
    scheduledCount: Int,
    onFolderChange: (MailFolder) -> Unit = {},
    onRefresh: () -> Unit = {},
    onLoadMore: () -> Unit = {},
    onOpenWeb: () -> Unit = {},
    onFilterChange: (MailFilter) -> Unit,
    onSearchToggle: () -> Unit,
    onQueryChange: (String) -> Unit,
    onOpenScheduled: () -> Unit,
    onOpenMessage: (MailMessage) -> Unit,
    onCompose: () -> Unit,
    onToggleRead: (MailMessage) -> Unit,
    onToggleStar: (MailMessage) -> Unit,
    onMoveToTrash: (MailMessage) -> Unit,
    onSnoozeRequest: (MailMessage) -> Unit
) {
    val nowMillis = remember { System.currentTimeMillis() }
    val tb = TagesbandTheme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(tb.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TagesbandScreenHeader(
                title = "Mail",
                subtitle = when {
                    isReadOnly && mailLoadState is MailLoadState.Loading -> "Lade aus IServ …"
                    isReadOnly && unreadCount > 0 -> "Nur Lesen · $unreadCount ungelesen"
                    isReadOnly -> "Nur Lesen · $totalCount Mails"
                    unreadCount > 0 -> "$unreadCount ungelesen"
                    else -> "Alles gelesen"
                },
                actions = {
                    if (isReadOnly) {
                        IconButton(onClick = onRefresh) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Mails aktualisieren", tint = tb.ink)
                        }
                    }
                    IconButton(onClick = onSearchToggle) {
                        Icon(
                            imageVector = if (searchActive) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = if (searchActive) "Suche schließen" else "Mail durchsuchen",
                            tint = tb.ink
                        )
                    }
                    if (!isReadOnly) {
                        IconButton(onClick = onOpenScheduled) {
                            Box {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = "Geplante Nachrichten",
                                    tint = tb.ink
                                )
                                if (scheduledCount > 0) {
                                    AppUnreadBadge(
                                        count = scheduledCount,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(top = 6.dp, end = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            )

            AnimatedVisibility(
                visible = searchActive,
                enter = expandVertically(tween(AppAnim.fastMs)) + fadeIn(tween(AppAnim.fastMs)),
                exit = shrinkVertically(tween(AppAnim.fastMs)) + fadeOut(tween(AppAnim.fastMs))
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Absender, Betreff oder Inhalt") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(TagesbandDimens.dayButtonRadius),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = TagesbandDimens.sidePadding, vertical = AppSpacing.xs)
                )
            }

            if (mailboxes.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = TagesbandDimens.sidePadding, vertical = AppSpacing.xxs),
                    horizontalArrangement = Arrangement.spacedBy(TagesbandDimens.dayBarGap)
                ) {
                    mailboxes.forEachIndexed { idx, mb ->
                        TagesbandFilterTile(
                            label = mb.name,
                            selected = activeFolder == mb.folder,
                            accentColor = SubjectPalette[(idx + 2) % SubjectPalette.size],
                            count = if (mb.unreadCount > 0) mb.unreadCount else null,
                            onClick = { onFolderChange(mb.folder) }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = TagesbandDimens.sidePadding, vertical = AppSpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(TagesbandDimens.dayBarGap)
            ) {
                MailFilter.entries.forEachIndexed { idx, option ->
                    TagesbandFilterTile(
                        label = option.label,
                        selected = filter == option,
                        accentColor = SubjectPalette[idx % SubjectPalette.size],
                        count = if (option == MailFilter.UNREAD) unreadCount else null,
                        onClick = { onFilterChange(option) }
                    )
                }
            }

            when {
                loading && messages.isEmpty() -> {
                    com.monkee.iservplan.ui.components.AppSkeletonSchedule(
                        modifier = Modifier.padding(horizontal = TagesbandDimens.sidePadding)
                    )
                }
                mailLoadState is MailLoadState.SessionExpired && messages.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(AppSpacing.xl),
                        contentAlignment = Alignment.Center
                    ) {
                        AppStateCard(
                            icon = Icons.Rounded.Lock,
                            title = "IServ-Sitzung abgelaufen",
                            subtitle = "Bitte melde dich kurz in IServ an, damit deine Mails geladen werden können.",
                            actionLabel = "In IServ anmelden",
                            onAction = onOpenWeb,
                            modifier = Modifier.widthIn(max = AppSizes.maxContentWidth)
                        )
                    }
                }
                mailLoadState is MailLoadState.Error && messages.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(AppSpacing.xl),
                        contentAlignment = Alignment.Center
                    ) {
                        AppStateCard(
                            icon = Icons.Rounded.Inbox,
                            title = if (mailLoadState.isOffline) "Offline" else "Mails nicht ladbar",
                            subtitle = mailLoadState.message,
                            actionLabel = "Erneut versuchen",
                            onAction = onRefresh,
                            secondaryActionLabel = "In IServ öffnen",
                            onSecondaryAction = onOpenWeb,
                            modifier = Modifier.widthIn(max = AppSizes.maxContentWidth)
                        )
                    }
                }
                messages.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(AppSpacing.xl),
                        contentAlignment = Alignment.Center
                    ) {
                        AppStateCard(
                            icon = Icons.Rounded.Inbox,
                            title = if (totalCount == 0) "Keine Mails" else "Keine Treffer",
                            subtitle = if (totalCount == 0) {
                                "Neue Nachrichten erscheinen hier. Tippe auf „Schreiben“, um eine Mail zu verfassen."
                            } else if (query.isNotBlank()) {
                                "Für „$query“ gibt es in diesem Filter keine Mail."
                            } else {
                                "In diesem Filter gibt es gerade keine Nachrichten."
                            },
                            modifier = Modifier.widthIn(max = AppSizes.maxContentWidth)
                        )
                    }
                }
                else -> {
                    val mailAccents = remember(messages) {
                        tagesbandAccentsForKeys(messages.map { it.senderName })
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = TagesbandDimens.sidePadding,
                            end = TagesbandDimens.sidePadding,
                            top = AppSpacing.xs,
                            bottom = 96.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                    ) {
                        items(messages.indices.toList(), key = { messages[it].id }) { idx ->
                            val message = messages[idx]
                            MailRow(
                                message = message,
                                accentColor = mailAccents[idx],
                                nowMillis = nowMillis,
                                onClick = { onOpenMessage(message) },
                                onToggleRead = { onToggleRead(message) },
                                onToggleStar = { onToggleStar(message) },
                                onMoveToTrash = { onMoveToTrash(message) },
                                onSnooze = { onSnoozeRequest(message) }
                            )
                        }
                        if (hasMorePages) {
                            item(key = "load_more") {
                                OutlinedButton(
                                    onClick = onLoadMore,
                                    enabled = !loading,
                                    shape = RoundedCornerShape(TagesbandDimens.dayButtonRadius),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = AppSpacing.xs)
                                ) {
                                    Text(if (loading) "Lade …" else "Ältere Mails laden")
                                }
                            }
                        }
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = onCompose,
            icon = {
                Icon(
                    imageVector = if (isReadOnly) Icons.Rounded.Language else Icons.Rounded.Edit,
                    contentDescription = null
                )
            },
            text = {
                Text(
                    if (isReadOnly) "In IServ öffnen" else "Schreiben",
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold
                )
            },
            shape = RoundedCornerShape(TagesbandDimens.blockRadius),
            containerColor = tb.activeTabAccent,
            contentColor = tagesbandInkOn(tb.activeTabAccent),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(TagesbandDimens.sidePadding)
        )
    }
}

@Composable
private fun MailRow(
    message: MailMessage,
    accentColor: androidx.compose.ui.graphics.Color = tagesbandAccentForKey(message.senderName),
    nowMillis: Long,
    onClick: () -> Unit,
    onToggleRead: () -> Unit,
    onToggleStar: () -> Unit,
    onMoveToTrash: () -> Unit,
    onSnooze: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val tb = TagesbandTheme.colors
    val cardBg = if (!message.isRead) accentColor else tb.tabBar
    val cardInk = if (!message.isRead) tagesbandInkOn(cardBg) else tb.ink
    val cardMutedInk = if (!message.isRead) cardInk.copy(alpha = 0.78f) else tb.textSecondary
    val cardShape = RoundedCornerShape(TagesbandDimens.blockRadius)
    SwipeActionRow(
        onSwipeLeft = onSnooze,
        onSwipeRight = onToggleRead,
        leftLabel = "Zurückstellen",
        leftIcon = Icons.Rounded.Schedule,
        rightLabel = if (message.isRead) "Ungelesen" else "Gelesen",
        rightIcon = if (message.isRead) Icons.Rounded.MarkEmailUnread else Icons.Rounded.MarkEmailRead
    ) {
        Card(
            shape = cardShape,
            colors = CardDefaults.cardColors(containerColor = cardBg),
            border = if (message.isRead) BorderStroke(AppSizes.borderThin, tb.tabBarBorder) else null,
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .clickable(onClick = onClick)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = TagesbandDimens.blockPaddingHorizontal,
                        vertical = TagesbandDimens.blockPaddingVertical + 2.dp
                    ),
                verticalAlignment = Alignment.Top
            ) {
                if (message.isRead) {
                    Box(
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .size(6.dp)
                            .clip(RoundedCornerShape(AppRadius.full))
                            .background(accentColor)
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = message.senderName,
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = if (!message.isRead) FontWeight.Bold else FontWeight.SemiBold,
                            style = MaterialTheme.typography.titleSmall,
                            color = cardInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        Text(
                            text = formatRelativeTime(message.timestampMillis, nowMillis),
                            style = MaterialTheme.typography.labelSmall,
                            color = cardMutedInk,
                            maxLines = 1
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = message.subject.ifBlank { "(Kein Betreff)" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = if (!message.isRead) FontWeight.Bold else FontWeight.Medium,
                            color = cardInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (message.isStarred) {
                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = "Markiert",
                                tint = cardInk,
                                modifier = Modifier.size(AppSizes.iconSmall)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = message.body.replace('\n', ' ').trim(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = cardMutedInk,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (message.attachments.isNotEmpty() || message.isFromTeacher) {
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            if (message.attachments.isNotEmpty()) {
                                TagesbandCardPill(
                                    label = if (message.attachments.size == 1) "1 Anhang"
                                    else "${message.attachments.size} Anhänge",
                                    onColor = cardInk
                                )
                            }
                            if (message.isFromTeacher) {
                                TagesbandCardPill(
                                    label = "Lehrkraft",
                                    onColor = cardInk
                                )
                            }
                        }
                    }
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Aktionen für ${message.subject.ifBlank { message.senderName }}",
                            tint = cardInk
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (message.isRead) "Als ungelesen" else "Als gelesen") },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (message.isRead) Icons.Rounded.MarkEmailUnread else Icons.Rounded.MarkEmailRead,
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onToggleRead()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (message.isStarred) "Markierung entfernen" else "Markieren") },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (message.isStarred) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onToggleStar()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Zurückstellen") },
                            leadingIcon = { Icon(Icons.Rounded.Schedule, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onSnooze()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("In Papierkorb") },
                            leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onMoveToTrash()
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun MailDetailScreen(
    message: MailMessage,
    repository: MailRepository,
    runtime: CommunicationRuntime,
    zone: ZoneId,
    onBack: () -> Unit,
    onReply: (MailMessage, Boolean, Boolean) -> Unit,
    onSnooze: (MailMessage) -> Unit
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var menuOpen by remember { mutableStateOf(false) }
    var reminderCreated by remember(message.id) { mutableStateOf(false) }

    LaunchedEffect(message.id, message.isRead) {
        if (!message.isRead) {
            runCatching { repository.setRead(message.id, true) }
        }
    }

    val detected = remember(message.id, message.body) {
        DateDetector.firstValidDate(message.body, LocalDate.now(zone))
    }

    BackHandler(onBack = onBack)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text("Mail", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Zurück")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        scope.launch {
                            runCatching { repository.setStarred(message.id, !message.isStarred) }
                            snackbarHostState.currentSnackbarData?.dismiss()
                            snackbarHostState.showSnackbar(
                                if (message.isStarred) "Markierung entfernt" else "Mail markiert"
                            )
                        }
                    }) {
                        Icon(
                            imageVector = if (message.isStarred) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            contentDescription = if (message.isStarred) "Markierung entfernen" else "Mail markieren",
                            tint = if (message.isStarred) StatusSubstitution else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Weitere Aktionen")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Weiterleiten") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Forward, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    onReply(message, false, true)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Zurückstellen") },
                                leadingIcon = { Icon(Icons.Rounded.Schedule, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    onSnooze(message)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("In Papierkorb") },
                                leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    scope.launch {
                                        runCatching { repository.moveToFolder(message.id, MailFolder.TRASH) }
                                        onBack()
                                    }
                                }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
                Text(
                    text = message.subject.ifBlank { "(Kein Betreff)" },
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppInitialAvatar(
                        initials = initialsOf(message.senderName),
                        modifier = Modifier.size(44.dp),
                        highlighted = true
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.md))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(message.senderName, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = message.senderEmail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = formatRelativeTime(message.timestampMillis),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "An: ${message.recipientNames.joinToString(", ").ifBlank { "–" }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (message.ccNames.isNotEmpty()) {
                    Text(
                        text = "Cc: ${message.ccNames.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = formatMessageDate(message.timestampMillis),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = message.body.ifBlank { "(Leere Nachricht)" },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (message.attachments.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(AppSpacing.xs))
                    AppSectionHeader(title = "Anhänge (${message.attachments.size})")
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        message.attachments.forEach { attachment ->
                            Surface(
                                shape = RoundedCornerShape(AppRadius.md),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                border = BorderStroke(AppSizes.borderThin, MaterialTheme.colorScheme.outline)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.sm),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AttachFile,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(AppSizes.iconMedium)
                                    )
                                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                                    Column {
                                        Text(
                                            text = attachment.name,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.widthIn(max = 200.dp)
                                        )
                                        Text(
                                            text = attachment.sizeLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (detected != null && detected.date != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(AppRadius.md),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                        border = BorderStroke(AppSizes.borderThin, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                    ) {
                        Column(modifier = Modifier.padding(AppSpacing.md)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Event,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(AppSizes.iconMedium)
                                )
                                Spacer(modifier = Modifier.width(AppSpacing.sm))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Termin erkannt", style = MaterialTheme.typography.labelLarge)
                                    Text(
                                        text = DateDetector.formatGermanDate(detected.date) +
                                            if (detected.isAmbiguous) " (Jahr nicht angegeben)" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (reminderCreated) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Erinnerung erstellt",
                                        tint = StatusNormal,
                                        modifier = Modifier.size(AppSizes.iconMedium)
                                    )
                                }
                            }
                            if (!reminderCreated) {
                                TextButton(onClick = {
                                    val reminder = DateDetector.createReminder(
                                        detected = detected,
                                        title = message.subject.ifBlank { "Termin" },
                                        sourceText = detected.raw.take(80),
                                        now = ZonedDateTime.now(zone)
                                    )
                                    if (reminder != null) {
                                        runtime.addReminder(reminder)
                                        reminderCreated = true
                                        scope.launch {
                                            snackbarHostState.currentSnackbarData?.dismiss()
                                            snackbarHostState.showSnackbar(
                                                "Erinnerung erstellt: ${DateDetector.formatReminderTime(reminder.remindAtMillis, zone)}"
                                            )
                                        }
                                    } else {
                                        scope.launch {
                                            snackbarHostState.currentSnackbarData?.dismiss()
                                            snackbarHostState.showSnackbar("Der Termin liegt in der Vergangenheit.")
                                        }
                                    }
                                }) {
                                    Text("Erinnerung erstellen")
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(AppSpacing.xl))
            }

            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 4.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppSpacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { onReply(message, false, false) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(AppRadius.md)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Reply,
                            contentDescription = null,
                            modifier = Modifier.size(AppSizes.iconMedium)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        Text("Antworten", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (message.recipientNames.size > 1) {
                        OutlinedButton(
                            onClick = { onReply(message, true, false) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(AppRadius.md)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ReplyAll,
                                contentDescription = null,
                                modifier = Modifier.size(AppSizes.iconMedium)
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                            Text("Allen", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MailComposerScreen(
    draft: MailDraft,
    repository: MailRepository,
    lessons: List<Lesson>,
    wednesdayAbConfig: WednesdayAbConfig,
    holidays: List<HolidayPeriod>,
    zone: ZoneId,
    onBack: () -> Unit,
    onSend: (MailDraft) -> Unit,
    onSchedule: (MailDraft, Long) -> Unit
) {
    val scope = rememberCoroutineScope()
    var to by remember(draft.id) { mutableStateOf(draft.to) }
    var subject by remember(draft.id) { mutableStateOf(draft.subject) }
    var body by remember(draft.id) { mutableStateOf(draft.body) }
    var error by remember(draft.id) { mutableStateOf<String?>(null) }
    var savedAt by remember(draft.id) { mutableLongStateOf(0L) }
    var showSchedule by remember { mutableStateOf(false) }

    fun saveDraftNow() {
        if (to.isBlank() && subject.isBlank() && body.isBlank()) return
        scope.launch {
            runCatching {
                repository.saveDraft(
                    draft.copy(
                        to = to,
                        subject = subject,
                        body = body,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                )
            }
            savedAt = System.currentTimeMillis()
        }
    }

    LaunchedEffect(draft.id, to, subject, body) {
        if (to.isNotBlank() || subject.isNotBlank() || body.isNotBlank()) {
            delay(650)
            runCatching {
                repository.saveDraft(
                    draft.copy(
                        to = to,
                        subject = subject,
                        body = body,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                )
            }
            savedAt = System.currentTimeMillis()
        }
    }

    BackHandler {
        saveDraftNow()
        onBack()
    }

    val updatedDraft = {
        draft.copy(
            to = to.trim(),
            subject = subject.trim(),
            body = body,
            updatedAtMillis = System.currentTimeMillis()
        )
    }

    val submitSend = {
        when {
            to.isBlank() -> error = "Bitte gib einen Empfänger an."
            body.isBlank() -> error = "Bitte schreibe eine Nachricht."
            else -> {
                error = null
                onSend(updatedDraft())
            }
        }
        Unit
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Column {
                        Text("Neue Mail", style = MaterialTheme.typography.titleLarge)
                        if (savedAt > 0L) {
                            Text(
                                text = "Entwurf gespeichert",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        saveDraftNow()
                        onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Zurück")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 4.dp,
                modifier = Modifier.imePadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppSpacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = submitSend,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = AppSizes.buttonHeight),
                        shape = RoundedCornerShape(AppRadius.md)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Send,
                            contentDescription = null,
                            modifier = Modifier.size(AppSizes.iconMedium)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                        Text("Senden", style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = {
                            if (to.isBlank()) error = "Bitte gib einen Empfänger an."
                            else if (body.isBlank()) error = "Bitte schreibe eine Nachricht."
                            else {
                                error = null
                                showSchedule = true
                            }
                        },
                        modifier = Modifier.heightIn(min = AppSizes.buttonHeight),
                        shape = RoundedCornerShape(AppRadius.md),
                        contentPadding = PaddingValues(horizontal = AppSpacing.md)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = "Geplant senden",
                            modifier = Modifier.size(AppSizes.iconMedium)
                        )
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            OutlinedTextField(
                value = to,
                onValueChange = {
                    to = it
                    error = null
                },
                label = { Text("An") },
                placeholder = { Text("z. B. frau.mueller@amgsnet.de") },
                singleLine = true,
                isError = error != null && to.isBlank(),
                shape = RoundedCornerShape(AppRadius.md),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = subject,
                onValueChange = { subject = it },
                label = { Text("Betreff") },
                singleLine = true,
                shape = RoundedCornerShape(AppRadius.md),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = body,
                onValueChange = {
                    body = it
                    error = null
                },
                label = { Text("Nachricht") },
                isError = error != null && body.isBlank(),
                minLines = 8,
                shape = RoundedCornerShape(AppRadius.md),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 220.dp)
            )
            if (error != null) {
                Text(
                    text = error.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Text(
                text = "Entwürfe werden automatisch gespeichert. Beim Senden bleibt die Mail für kurze Zeit lokal und kann noch zurückgehalten werden.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (showSchedule) {
        ScheduleSheet(
            title = "Mail planen",
            lessons = lessons,
            wednesdayAbConfig = wednesdayAbConfig,
            holidays = holidays,
            zone = zone,
            onSelect = { epochMillis ->
                val err = com.monkee.iservplan.data.communication.SchedulingLogic.validateScheduleMillis(
                    epochMillis,
                    System.currentTimeMillis(),
                    zone
                )
                if (err != null) {
                    error = err
                } else {
                    showSchedule = false
                    onSchedule(updatedDraft(), epochMillis)
                }
            },
            onDismiss = { showSchedule = false }
        )
    }
}

internal fun formatMessageDate(epochMillis: Long, zone: ZoneId = COMMUNICATION_ZONE): String =
    java.time.Instant.ofEpochMilli(epochMillis)
        .atZone(zone)
        .format(DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm")) + " Uhr"
