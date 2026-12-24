package com.monkee.iservplan.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.monkee.iservplan.data.HolidayPeriod
import com.monkee.iservplan.data.communication.CapabilityLevel
import com.monkee.iservplan.data.communication.Channel
import com.monkee.iservplan.data.communication.ChatMessage
import com.monkee.iservplan.data.communication.ChatReaction
import com.monkee.iservplan.data.communication.ChatRepository
import com.monkee.iservplan.data.communication.CommunicationCapabilities
import com.monkee.iservplan.data.communication.CommunicationRuntime
import com.monkee.iservplan.data.communication.FakeChatRepository
import com.monkee.iservplan.data.communication.IservMatrixChatRepository
import com.monkee.iservplan.data.communication.MatrixLoadState
import com.monkee.iservplan.data.communication.OutboxKind
import com.monkee.iservplan.data.communication.OutboxStatus
import com.monkee.iservplan.data.communication.SendRequest
import com.monkee.iservplan.data.communication.SendResult
import com.monkee.iservplan.data.communication.SnoozeKind
import com.monkee.iservplan.data.communication.SnoozeLogic
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.WednesdayAbConfig
import com.monkee.iservplan.ui.components.AppInitialAvatar
import com.monkee.iservplan.ui.components.AppSettingsToggleRow
import com.monkee.iservplan.ui.components.AppSkeletonSchedule
import com.monkee.iservplan.ui.components.AppStateCard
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
import com.monkee.iservplan.ui.theme.StatusSubstitution
import com.monkee.iservplan.ui.theme.SubjectPalette
import com.monkee.iservplan.ui.theme.TagesbandDimens
import com.monkee.iservplan.ui.theme.TagesbandTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

/**
 * Modern messenger experience for IServ channels: channel list, conversation with grouping,
 * date separators, unread divider, replies, reactions, pinned messages, mute, search,
 * draft autosave, undo send and scheduled sending through the persistent outbox.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelsScreen(
    repository: ChatRepository,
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
    if (!capabilities.isNative(capabilities.channelList)) {
        CommunicationFallbackScreen(title = "Kanäle", capabilities = capabilities, onOpenWeb = onOpenWeb)
        return
    }

    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val fakeRepo = repository as? FakeChatRepository
    val matrixRepo = repository as? IservMatrixChatRepository

    var channels by remember { mutableStateOf<List<Channel>>(emptyList()) }
    var messagesByChannel by remember { mutableStateOf<Map<String, List<ChatMessage>>>(emptyMap()) }
    var loading by remember { mutableStateOf(true) }
    var matrixLoadState by remember { mutableStateOf<MatrixLoadState>(MatrixLoadState.Idle) }

    LaunchedEffect(repository) {
        loading = true
        channels = runCatching { repository.loadChannels() }.getOrDefault(emptyList())
        loading = false
    }
    LaunchedEffect(fakeRepo) {
        fakeRepo?.channels?.collect { list ->
            channels = list.sortedWith(
                compareByDescending<Channel> { it.isPinned }.thenByDescending { it.lastActivityMillis }
            )
            loading = false
        }
    }
    LaunchedEffect(fakeRepo) {
        fakeRepo?.messages?.collect { map -> messagesByChannel = map }
    }
    LaunchedEffect(matrixRepo) {
        matrixRepo?.channels?.collect { list -> channels = list }
    }
    LaunchedEffect(matrixRepo) {
        matrixRepo?.messagesByChannel?.collect { map -> messagesByChannel = map }
    }
    LaunchedEffect(matrixRepo) {
        matrixRepo?.loadState?.collect { st ->
            matrixLoadState = st
            loading = st is MatrixLoadState.Loading
        }
    }

    val outbox by runtime.outbox.collectAsState()
    val snoozes by runtime.snoozes.collectAsState()
    val snoozedChannelIds = remember(snoozes) {
        snoozes.filter { it.kind == SnoozeKind.CHANNEL }.map { it.itemId }.toSet()
    }
    val scheduledCount = remember(outbox) {
        outbox.count { it.kind == OutboxKind.CHANNEL && (it.status == OutboxStatus.SCHEDULED || it.status == OutboxStatus.SENDING) }
    }

    var searchActive by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var unreadOnly by remember { mutableStateOf(false) }
    var selectedChannelId by remember { mutableStateOf<String?>(null) }
    var openedUnreadCount by remember { mutableIntStateOf(0) }
    var showScheduled by remember { mutableStateOf(false) }
    var snoozeTarget by remember { mutableStateOf<Channel?>(null) }

    LaunchedEffect(openScheduledRequest) {
        if (openScheduledRequest) {
            showScheduled = true
            onScheduledRequestConsumed()
        }
    }

    val selectedChannel = selectedChannelId?.let { id -> channels.firstOrNull { it.id == id } }
    LaunchedEffect(selectedChannelId, channels) {
        if (selectedChannelId != null && channels.isNotEmpty() && selectedChannel == null) {
            selectedChannelId = null
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = TagesbandTheme.colors.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
    Box(modifier = Modifier.fillMaxSize().padding(padding)) {
    if (showScheduled) {
        ScheduledScreen(
            items = outbox,
            runtime = runtime,
            zone = COMMUNICATION_ZONE,
            lessons = lessons,
            wednesdayAbConfig = wednesdayAbConfig,
            holidays = holidays,
            onClose = { showScheduled = false }
        )
    } else if (selectedChannel != null) {
        ChannelConversationScreen(
            channel = selectedChannel,
            messages = messagesByChannel[selectedChannel.id].orEmpty(),
            initialUnreadCount = openedUnreadCount,
            capabilities = capabilities,
            repository = repository,
            runtime = runtime,
            lessons = lessons,
            wednesdayAbConfig = wednesdayAbConfig,
            holidays = holidays,
            undoWindowSeconds = undoWindowSeconds,
            onBack = {
                selectedChannelId = null
            },
            onShowScheduled = { showScheduled = true },
            onSnoozeRequest = { snoozeTarget = selectedChannel },
            onOpenWeb = onOpenWeb
        )
    } else {
        val nowMillis = remember { System.currentTimeMillis() }
        val unreadTotal = channels.sumOf { it.unreadCount }
        val visibleChannels = remember(channels, snoozedChannelIds, query, unreadOnly) {
            channels
                .filter { it.id !in snoozedChannelIds }
                .filter { if (unreadOnly) it.unreadCount > 0 || it.mentionCount > 0 else true }
                .filter { channel ->
                    val q = query.trim().lowercase()
                    q.isEmpty() ||
                        channel.name.lowercase().contains(q) ||
                        channel.description.lowercase().contains(q) ||
                        channel.lastMessagePreview.lowercase().contains(q)
                }
                .sortedWith(compareByDescending<Channel> { it.isPinned }.thenByDescending { it.lastActivityMillis })
        }

        val tb = TagesbandTheme.colors
        val isReadOnly = !capabilities.isNative(capabilities.channelSend)
        Box(modifier = Modifier.fillMaxSize().background(tb.background)) {
            Column(modifier = Modifier.fillMaxSize()) {
                TagesbandScreenHeader(
                    title = "Kanäle",
                    subtitle = when {
                        isReadOnly && matrixLoadState is MatrixLoadState.Loading -> "Lade aus IServ …"
                        isReadOnly -> "Nur Lesen · ${channels.size} Räume"
                        unreadTotal > 0 -> "$unreadTotal ungelesen"
                        else -> "Alles gelesen"
                    },
                    actions = {
                        if (matrixRepo != null) {
                            IconButton(onClick = { scope.launch { matrixRepo.loadChannels() } }) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Kanäle aktualisieren", tint = tb.ink)
                            }
                        }
                        IconButton(onClick = {
                            searchActive = !searchActive
                            if (!searchActive) query = ""
                        }) {
                            Icon(
                                imageVector = if (searchActive) Icons.Rounded.Close else Icons.Rounded.Search,
                                contentDescription = if (searchActive) "Suche schließen" else "Kanäle durchsuchen",
                                tint = tb.ink
                            )
                        }
                        if (capabilities.isNative(capabilities.channelScheduledSend)) {
                            IconButton(onClick = { showScheduled = true }) {
                                Box {
                                    Icon(Icons.Rounded.Schedule, contentDescription = "Geplante Nachrichten", tint = tb.ink)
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
                        onValueChange = { query = it },
                        placeholder = { Text("Kanal oder Nachricht suchen") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(TagesbandDimens.dayButtonRadius),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = TagesbandDimens.sidePadding, vertical = AppSpacing.xs)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = TagesbandDimens.sidePadding, vertical = AppSpacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(TagesbandDimens.dayBarGap)
                ) {
                    TagesbandFilterTile(
                        label = "Alle",
                        selected = !unreadOnly,
                        accentColor = SubjectPalette[0],
                        count = channels.size,
                        onClick = { unreadOnly = false }
                    )
                    TagesbandFilterTile(
                        label = "Ungelesen",
                        selected = unreadOnly,
                        accentColor = SubjectPalette[1],
                        count = unreadTotal,
                        onClick = { unreadOnly = true }
                    )
                }

                when {
                    loading && visibleChannels.isEmpty() -> {
                        AppSkeletonSchedule(modifier = Modifier.padding(horizontal = TagesbandDimens.sidePadding))
                    }
                    matrixLoadState is MatrixLoadState.SessionExpired && visibleChannels.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(AppSpacing.xl),
                            contentAlignment = Alignment.Center
                        ) {
                            AppStateCard(
                                icon = Icons.Rounded.Lock,
                                title = "IServ-Sitzung abgelaufen",
                                subtitle = "Bitte melde dich kurz in IServ an, damit deine echten Kanäle geladen werden können.",
                                actionLabel = "In IServ anmelden",
                                onAction = onOpenWeb,
                                modifier = Modifier.widthIn(max = AppSizes.maxContentWidth)
                            )
                        }
                    }
                    matrixLoadState is MatrixLoadState.Error && visibleChannels.isEmpty() -> {
                        val err = matrixLoadState as MatrixLoadState.Error
                        Box(
                            modifier = Modifier.fillMaxSize().padding(AppSpacing.xl),
                            contentAlignment = Alignment.Center
                        ) {
                            AppStateCard(
                                icon = Icons.Rounded.Info,
                                title = if (err.isOffline) "Offline" else "Kanäle nicht ladbar",
                                subtitle = err.message,
                                actionLabel = "Erneut versuchen",
                                onAction = { scope.launch { matrixRepo?.loadChannels() } },
                                secondaryActionLabel = "In IServ öffnen",
                                onSecondaryAction = onOpenWeb,
                                modifier = Modifier.widthIn(max = AppSizes.maxContentWidth)
                            )
                        }
                    }
                    visibleChannels.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(AppSpacing.xl),
                            contentAlignment = Alignment.Center
                        ) {
                            AppStateCard(
                                icon = Icons.Rounded.Chat,
                                title = if (channels.isEmpty()) "Keine Kanäle" else "Keine Treffer",
                                subtitle = if (channels.isEmpty()) {
                                    "Kanäle aus deiner IServ-Schulgruppe erscheinen hier."
                                } else {
                                    "In diesem Filter gibt es gerade keine Kanäle."
                                },
                                modifier = Modifier.widthIn(max = AppSizes.maxContentWidth)
                            )
                        }
                    }
                    else -> {
                        val channelAccents = remember(visibleChannels) {
                            tagesbandAccentsForKeys(visibleChannels.map { it.name })
                        }
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = TagesbandDimens.sidePadding,
                                end = TagesbandDimens.sidePadding,
                                top = AppSpacing.xs,
                                bottom = AppSpacing.xl
                            ),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                        ) {
                            items(visibleChannels.indices.toList(), key = { visibleChannels[it].id }) { idx ->
                                val channel = visibleChannels[idx]
                                ChannelRow(
                                    channel = channel,
                                    accentColor = channelAccents[idx],
                                    nowMillis = nowMillis,
                                    capabilities = capabilities,
                                    onClick = {
                                        openedUnreadCount = channel.unreadCount
                                        selectedChannelId = channel.id
                                        if (matrixRepo != null) {
                                            scope.launch { matrixRepo.loadMessages(channel.id) }
                                        } else if (channel.unreadCount > 0) {
                                            scope.launch { runCatching { repository.markRead(channel.id) } }
                                        }
                                    },
                                    onToggleMute = {
                                        scope.launch { runCatching { repository.setMuted(channel.id, !channel.isMuted) } }
                                    },
                                    onTogglePin = {
                                        scope.launch { runCatching { repository.setPinned(channel.id, !channel.isPinned) } }
                                    },
                                    onSnoozeRequest = { snoozeTarget = channel }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    }
    }

    snoozeTarget?.let { target ->
        SnoozeSheet(
            title = "Kanal zurückstellen",
            subtitle = target.name,
            zone = COMMUNICATION_ZONE,
            onSelect = { untilMillis ->
                val item = runtime.snoozeChannel(
                    channel = target,
                    untilMillis = untilMillis,
                    originalPosition = channels.indexOfFirst { it.id == target.id }
                )
                snoozeTarget = null
                selectedChannelId = null
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    val result = snackbarHostState.showSnackbar(
                        message = "Zurückgestellt bis ${SnoozeLogic.formatSnoozeUntil(untilMillis, COMMUNICATION_ZONE)}",
                        actionLabel = "Rückgängig",
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed) runtime.cancelSnooze(item.id)
                }
            },
            onDismiss = { snoozeTarget = null }
        )
    }
}

@Composable
private fun ChannelRow(
    channel: Channel,
    accentColor: androidx.compose.ui.graphics.Color = tagesbandAccentForKey(channel.name),
    nowMillis: Long,
    capabilities: CommunicationCapabilities,
    onClick: () -> Unit,
    onToggleMute: () -> Unit,
    onTogglePin: () -> Unit,
    onSnoozeRequest: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val hasUnread = channel.unreadCount > 0 || channel.mentionCount > 0
    val tb = TagesbandTheme.colors
    val cardBg = if (channel.isEncrypted) tb.dayInactive else accentColor
    val cardInk = if (channel.isEncrypted) tb.ink else tagesbandInkOn(cardBg)
    val cardMutedInk = if (channel.isEncrypted) tb.textSecondary else cardInk.copy(alpha = 0.78f)
    val cardShape = RoundedCornerShape(TagesbandDimens.blockRadius)
    SwipeActionRow(
        onSwipeLeft = onSnoozeRequest,
        onSwipeRight = if (capabilities.isNative(capabilities.channelMute)) onToggleMute else null,
        leftLabel = "Zurückstellen",
        leftIcon = Icons.Rounded.Schedule,
        rightLabel = if (channel.isMuted) "Ton an" else "Stumm",
        rightIcon = if (channel.isMuted) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff
    ) {
        Card(
            shape = cardShape,
            colors = CardDefaults.cardColors(containerColor = cardBg),
            border = if (channel.isEncrypted) BorderStroke(AppSizes.borderThin, tb.tabBarBorder)
            else if (hasUnread && !channel.isMuted) BorderStroke(1.5.dp, tb.ink)
            else null,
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
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(TagesbandDimens.dayButtonRadius),
                    color = cardInk.copy(alpha = 0.14f),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (channel.isEncrypted) {
                            Icon(Icons.Rounded.Lock, contentDescription = "Verschlüsselt", tint = cardInk, modifier = Modifier.size(20.dp))
                        } else {
                            Text(
                                text = channel.initials,
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = cardInk,
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(AppSpacing.md))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = channel.name,
                            fontFamily = SpaceGroteskFontFamily,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = cardInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (channel.isPinned && capabilities.isNative(capabilities.channelPinned)) {
                            Spacer(modifier = Modifier.width(AppSpacing.xxs))
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = "Angeheftet",
                                tint = cardInk,
                                modifier = Modifier.size(AppSizes.iconSmall)
                            )
                        }
                        if (channel.isMuted) {
                            Spacer(modifier = Modifier.width(AppSpacing.xxs))
                            Icon(
                                imageVector = Icons.Rounded.NotificationsOff,
                                contentDescription = "Stummgeschaltet",
                                tint = cardMutedInk,
                                modifier = Modifier.size(AppSizes.iconSmall)
                            )
                        }
                        if (channel.lastActivityMillis > 0L) {
                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                            Text(
                                text = formatRelativeTime(channel.lastActivityMillis, nowMillis),
                                style = MaterialTheme.typography.labelSmall,
                                color = cardMutedInk,
                                maxLines = 1
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = channel.lastMessagePreview,
                            style = MaterialTheme.typography.bodyMedium,
                            color = cardMutedInk,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (channel.isEncrypted) {
                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                            TagesbandCardPill(label = "E2EE", onColor = cardInk)
                        } else if (channel.mentionCount > 0) {
                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                            TagesbandCardPill(label = "@${channel.mentionCount}", onColor = cardInk)
                        } else if (channel.unreadCount > 0) {
                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                            TagesbandCardPill(label = "${channel.unreadCount}", onColor = cardInk)
                        }
                    }
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Kanalaktionen für ${channel.name}",
                            tint = cardInk
                        )
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text(if (channel.isMuted) "Stummschaltung aufheben" else "Kanal stummschalten") },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (channel.isMuted) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onToggleMute()
                            }
                        )
                        if (capabilities.isNative(capabilities.channelPinned)) {
                            DropdownMenuItem(
                                text = { Text(if (channel.isPinned) "Anheftung lösen" else "Kanal anheften") },
                                leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onTogglePin()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Zurückstellen") },
                            leadingIcon = { Icon(Icons.Rounded.Schedule, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onSnoozeRequest()
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChannelConversationScreen(
    channel: Channel,
    messages: List<ChatMessage>,
    initialUnreadCount: Int,
    capabilities: CommunicationCapabilities,
    repository: ChatRepository,
    runtime: CommunicationRuntime,
    lessons: List<Lesson>,
    wednesdayAbConfig: WednesdayAbConfig,
    holidays: List<HolidayPeriod>,
    undoWindowSeconds: Int,
    onBack: () -> Unit,
    onShowScheduled: () -> Unit,
    onSnoozeRequest: () -> Unit,
    onOpenWeb: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()

    var text by rememberSaveable(channel.id) { mutableStateOf("") }
    var replyToId by rememberSaveable(channel.id) { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var searchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var actionMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var showInfo by remember { mutableStateOf(false) }
    var showSchedule by remember { mutableStateOf(false) }
    var pendingSendJob by remember { mutableStateOf<Job?>(null) }

    val canReact = capabilities.isNative(capabilities.channelReactions)
    val canPin = capabilities.isNative(capabilities.channelPinned)
    val canSearch = capabilities.isNative(capabilities.channelSearch)

    val replyMessage = replyToId?.let { id -> messages.firstOrNull { it.id == id } }
    val sorted = remember(messages) { messages.sortedBy { it.timestampMillis } }
    val filtered = remember(sorted, searchQuery, searchActive) {
        if (!searchActive || searchQuery.isBlank()) sorted
        else sorted.filter {
            it.body.lowercase().contains(searchQuery.trim().lowercase()) ||
                it.senderName.lowercase().contains(searchQuery.trim().lowercase())
        }
    }
    val unreadMarkerId = remember(sorted, initialUnreadCount) {
        if (initialUnreadCount <= 0) null
        else sorted.getOrNull((sorted.size - initialUnreadCount).coerceIn(0, sorted.lastIndex.coerceAtLeast(0)))?.id
    }
    val entries = remember(filtered, unreadMarkerId) {
        buildChatEntries(filtered, COMMUNICATION_ZONE, unreadMarkerId)
    }
    val pinned = remember(sorted) { sorted.filter { it.isPinned } }

    LaunchedEffect(entries.size, channel.id) {
        if (entries.isNotEmpty()) {
            runCatching { listState.animateScrollToItem(entries.lastIndex) }
        }
    }

    BackHandler(onBack = onBack)

    val sendNow: () -> Unit = {
        val body = text.trim()
        val replyId = replyToId
        when {
            body.isBlank() -> error = "Bitte schreibe eine Nachricht."
            sending -> Unit
            else -> {
                error = null
                text = ""
                replyToId = null
                val seconds = undoWindowSeconds.coerceIn(5, 10)
                pendingSendJob?.cancel()
                                    pendingSendJob = scope.launch {
                    val result = withTimeoutOrNull(seconds * 1000L) {
                        snackbarHostState.showSnackbar(
                            message = "Wird in $seconds s gesendet …",
                            actionLabel = "Rückgängig",
                            duration = SnackbarDuration.Indefinite
                        )
                    }
                    snackbarHostState.currentSnackbarData?.dismiss()
                    if (result == SnackbarResult.ActionPerformed) {
                        text = body
                        replyToId = replyId
                    } else {
                        sending = true
                        val request = SendRequest(
                            id = UUID.randomUUID().toString(),
                            kind = OutboxKind.CHANNEL,
                            targetId = channel.id,
                            targetLabel = channel.name,
                            subject = "",
                            body = body,
                            replyToId = replyId
                        )
                        val res = runCatching { repository.send(request) }
                            .getOrElse { SendResult.RetryableFailure("Nachricht konnte nicht gesendet werden.") }
                        sending = false
                        if (res !is SendResult.Success) {
                            text = body
                            replyToId = replyId
                            snackbarHostState.currentSnackbarData?.dismiss()
                            snackbarHostState.showSnackbar("Nachricht konnte nicht gesendet werden.")
                        }
                    }
                }
            }
        }
        Unit
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Column {
                        Text(
                            text = channel.name,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (channel.isDirect) "Direktnachricht"
                            else "${channel.memberCount} Mitglieder · ${channel.description}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Zurück")
                    }
                },
                actions = {
                    if (canSearch) {
                        IconButton(onClick = {
                            searchActive = !searchActive
                            if (!searchActive) searchQuery = ""
                        }) {
                            Icon(
                                imageVector = if (searchActive) Icons.Rounded.Close else Icons.Rounded.Search,
                                contentDescription = if (searchActive) "Suche schließen" else "Im Kanal suchen"
                            )
                        }
                    }
                    IconButton(onClick = { showInfo = true }) {
                        Icon(Icons.Rounded.Info, contentDescription = "Kanalinfo")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 8.dp,
                modifier = Modifier.imePadding()
            ) {
                Column {
                    if (replyMessage != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(32.dp)
                                    .clip(RoundedCornerShape(AppRadius.xs))
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.sm))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Antwort an ${replyMessage.senderName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = replyMessage.body.replace('\n', ' ').take(90),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { replyToId = null }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Antwort verwerfen")
                            }
                        }
                    }
                    if (error != null) {
                        Text(
                            text = error.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.xxs)
                        )
                    }
                    if (!capabilities.isNative(capabilities.channelSend)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = TagesbandDimens.sidePadding, vertical = AppSpacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = TagesbandTheme.colors.textSecondary,
                                modifier = Modifier.size(AppSizes.iconMedium)
                            )
                            Text(
                                text = "Nur-Lesen-Modus – Senden nur in IServ.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TagesbandTheme.colors.textSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onOpenWeb) {
                                Text("In IServ öffnen")
                            }
                        }
                    } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.sm),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        OutlinedTextField(
                            value = text,
                            onValueChange = {
                                text = it
                                error = null
                            },
                            placeholder = { Text("Nachricht schreiben") },
                            maxLines = 5,
                            shape = RoundedCornerShape(AppRadius.lg),
                            modifier = Modifier.weight(1f)
                        )
                        if (sending) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .padding(AppSpacing.md),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(AppSizes.iconMedium),
                                    strokeWidth = 2.dp
                                )
                            }
                        }
                        IconButton(
                            onClick = sendNow,
                            enabled = text.isNotBlank() && !sending,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Send, contentDescription = "Nachricht senden")
                        }
                        IconButton(
                            onClick = {
                                if (text.isBlank()) error = "Bitte schreibe eine Nachricht."
                                else {
                                    error = null
                                    showSchedule = true
                                }
                            },
                            enabled = text.isNotBlank() && !sending,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Schedule, contentDescription = "Geplant senden")
                        }
                    }
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (searchActive) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Nachrichten in diesem Kanal durchsuchen") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(AppRadius.md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs)
                )
            }
            if (pinned.isNotEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(AppSizes.iconSmall)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        Text(
                            text = "Angeheftet: ${pinned.last().body.replace('\n', ' ')}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (entries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(AppSpacing.xl),
                    contentAlignment = Alignment.Center
                ) {
                    AppStateCard(
                        icon = Icons.Rounded.Chat,
                        title = if (searchActive && searchQuery.isNotBlank()) "Keine Treffer" else "Noch keine Nachrichten",
                        subtitle = if (searchActive && searchQuery.isNotBlank()) {
                            "In diesem Kanal gibt es keine passende Nachricht."
                        } else {
                            "Schreibe die erste Nachricht in ${channel.name}."
                        },
                        modifier = Modifier.widthIn(max = AppSizes.maxContentWidth)
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)
                ) {
                    items(
                        items = entries,
                        key = { entry ->
                            when (entry) {
                                is ChatEntry.Day -> "day_${entry.label}"
                                ChatEntry.Unread -> "unread"
                                is ChatEntry.Msg -> entry.message.id
                            }
                        }
                    ) { entry ->
                        when (entry) {
                            is ChatEntry.Day -> DaySeparator(entry.label)
                            ChatEntry.Unread -> UnreadDivider()
                            is ChatEntry.Msg -> ChatMessageItem(
                                message = entry.message,
                                showHeader = entry.showHeader,
                                canReact = canReact,
                                onReact = { emoji ->
                                    scope.launch {
                                        runCatching { repository.toggleReaction(channel.id, entry.message.id, emoji) }
                                    }
                                },
                                onLongPress = { actionMessage = entry.message }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSchedule) {
        val body = text.trim()
        val replyId = replyToId
        ScheduleSheet(
            title = "Nachricht planen",
            lessons = lessons,
            wednesdayAbConfig = wednesdayAbConfig,
            holidays = holidays,
            zone = COMMUNICATION_ZONE,
            onSelect = { epochMillis ->
                val err = com.monkee.iservplan.data.communication.SchedulingLogic.validateScheduleMillis(
                    epochMillis,
                    System.currentTimeMillis(),
                    COMMUNICATION_ZONE
                )
                if (err != null) {
                    error = err
                } else {
                    showSchedule = false
                    runtime.scheduleMessage(
                        kind = OutboxKind.CHANNEL,
                        targetId = channel.id,
                        targetLabel = channel.name,
                        subject = "",
                        body = body,
                        replyToId = replyId,
                        scheduledAtMillis = epochMillis
                    )
                    text = ""
                    replyToId = null
                    scope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(
                            "Geplant für ${com.monkee.iservplan.data.communication.SchedulingLogic.formatSchedule(epochMillis, COMMUNICATION_ZONE)}"
                        )
                    }
                }
            },
            onDismiss = { showSchedule = false }
        )
    }

    actionMessage?.let { msg ->
        MessageActionsSheet(
            message = msg,
            canReact = canReact,
            canPin = canPin,
            onReact = { emoji ->
                scope.launch { runCatching { repository.toggleReaction(channel.id, msg.id, emoji) } }
                actionMessage = null
            },
            onReply = {
                replyToId = msg.id
                actionMessage = null
            },
            onCopy = {
                clipboard.setText(AnnotatedString(msg.body))
                actionMessage = null
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar("Nachricht kopiert")
                }
            },
            onTogglePin = {
                scope.launch { runCatching { repository.setMessagePinned(channel.id, msg.id, !msg.isPinned) } }
                actionMessage = null
            },
            onDismiss = { actionMessage = null }
        )
    }

    if (showInfo) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showInfo = false },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = AppRadius.xl, topEnd = AppRadius.xl),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.xxl)
                    .padding(bottom = AppSpacing.xxl),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                    AppInitialAvatar(
                        initials = channel.initials,
                        modifier = Modifier.size(48.dp),
                        highlighted = true
                    )
                    Column {
                        Text(channel.name, style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = if (channel.isDirect) "Direktnachricht"
                            else "${channel.memberCount} Mitglieder",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (channel.description.isNotBlank()) {
                    Text(
                        text = channel.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                if (capabilities.isNative(capabilities.channelMute) || capabilities.channelMute == CapabilityLevel.WEBVIEW) {
                    AppSettingsToggleRow(
                        icon = if (channel.isMuted) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                        title = "Kanal stummschalten",
                        subtitle = "Unterdrückt Hinweise für diesen Kanal",
                        checked = channel.isMuted,
                        onCheckedChange = { muted ->
                            scope.launch { runCatching { repository.setMuted(channel.id, muted) } }
                        }
                    )
                }
                TextButton(
                    onClick = {
                        showInfo = false
                        onSnoozeRequest()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(AppSizes.iconMedium))
                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                    Text("Kanal zurückstellen")
                }
                TextButton(
                    onClick = {
                        showInfo = false
                        onShowScheduled()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(AppSizes.iconMedium))
                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                    Text("Geplante Nachrichten")
                }
            }
        }
    }
}

private sealed interface ChatEntry {
    data class Day(val label: String) : ChatEntry
    data object Unread : ChatEntry
    data class Msg(val message: ChatMessage, val showHeader: Boolean) : ChatEntry
}

private fun dayLabel(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "Heute"
    today.minusDays(1) -> "Gestern"
    else -> {
        val dayName = when (date.dayOfWeek) {
            DayOfWeek.MONDAY -> "Montag"
            DayOfWeek.TUESDAY -> "Dienstag"
            DayOfWeek.WEDNESDAY -> "Mittwoch"
            DayOfWeek.THURSDAY -> "Donnerstag"
            DayOfWeek.FRIDAY -> "Freitag"
            DayOfWeek.SATURDAY -> "Samstag"
            DayOfWeek.SUNDAY -> "Sonntag"
        }
        "$dayName, ${date.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))}"
    }
}

private fun buildChatEntries(
    messages: List<ChatMessage>,
    zone: ZoneId,
    unreadMarkerId: String?
): List<ChatEntry> {
    val entries = ArrayList<ChatEntry>()
    val today = LocalDate.now(zone)
    var lastDate: LocalDate? = null
    var previous: ChatMessage? = null
    messages.forEach { message ->
        val date = Instant.ofEpochMilli(message.timestampMillis).atZone(zone).toLocalDate()
        val newDay = date != lastDate
        if (newDay) {
            entries.add(ChatEntry.Day(dayLabel(date, today)))
            lastDate = date
        }
        if (unreadMarkerId != null && message.id == unreadMarkerId) {
            entries.add(ChatEntry.Unread)
        }
        val showHeader = message.isSystem ||
            newDay ||
            previous == null ||
            previous.isSystem ||
            previous.senderId != message.senderId ||
            (message.timestampMillis - previous.timestampMillis) > 5 * 60_000L
        entries.add(ChatEntry.Msg(message = message, showHeader = showHeader))
        previous = message
    }
    return entries
}

@Composable
private fun DaySeparator(label: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = RoundedCornerShape(AppRadius.full),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.xxs)
            )
        }
    }
}

@Composable
private fun UnreadDivider() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
        )
        Text(
            text = "Neu",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = AppSpacing.sm)
        )
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatMessageItem(
    message: ChatMessage,
    showHeader: Boolean,
    canReact: Boolean,
    onReact: (String) -> Unit,
    onLongPress: () -> Unit
) {
    if (message.isSystem) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = AppSpacing.xs),
            horizontalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = RoundedCornerShape(AppRadius.full),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
            ) {
                Text(
                    text = message.body,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.xxs)
                )
            }
        }
        return
    }

    val own = message.isOwn
    val timeText = Instant.ofEpochMilli(message.timestampMillis)
        .atZone(COMMUNICATION_ZONE)
        .format(DateTimeFormatter.ofPattern("HH:mm"))
    val bubbleShape = if (own) {
        RoundedCornerShape(
            topStart = AppRadius.lg,
            topEnd = AppRadius.lg,
            bottomStart = AppRadius.lg,
            bottomEnd = AppRadius.xs
        )
    } else {
        RoundedCornerShape(
            topStart = AppRadius.xs,
            topEnd = AppRadius.lg,
            bottomStart = AppRadius.lg,
            bottomEnd = AppRadius.lg
        )
    }
    val bubbleColor = if (own) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val contentColor = if (own) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (showHeader) AppSpacing.sm else 0.dp),
        horizontalAlignment = if (own) Alignment.End else Alignment.Start
    ) {
        if (!own && showHeader) {
            Text(
                text = message.senderName,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = AppSpacing.xs, bottom = 2.dp)
            )
        }
        Surface(
            shape = bubbleShape,
            color = bubbleColor,
            contentColor = contentColor,
            border = if (own) null else BorderStroke(AppSizes.borderThin, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(bubbleShape)
                .combinedClickable(onClick = {}, onLongClick = onLongPress)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)
            ) {
                if (message.isPinned || message.isImportant) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (message.isPinned) Icons.Rounded.PushPin else Icons.Rounded.PriorityHigh,
                            contentDescription = null,
                            tint = if (own) contentColor else if (message.isPinned) MaterialTheme.colorScheme.primary else StatusSubstitution,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.xxs))
                        Text(
                            text = when {
                                message.isPinned && message.isImportant -> "Angeheftet · Wichtig"
                                message.isPinned -> "Angeheftet"
                                else -> "Wichtig"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (own) contentColor else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (!message.replyToPreview.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(AppRadius.sm),
                        color = if (own) contentColor.copy(alpha = 0.16f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)
                    ) {
                        Row(modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs)) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(30.dp)
                                    .clip(RoundedCornerShape(AppRadius.xs))
                                    .background(if (own) contentColor else MaterialTheme.colorScheme.primary)
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.sm))
                            Column {
                                Text(
                                    text = "Antwort",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (own) contentColor.copy(alpha = 0.85f)
                                    else MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = message.replyToPreview,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (own) contentColor.copy(alpha = 0.85f)
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                Text(
                    text = message.body,
                    style = MaterialTheme.typography.bodyLarge,
                    color = contentColor
                )
                if (message.attachmentNames.isNotEmpty()) {
                    message.attachmentNames.forEach { name ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.AttachFile,
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(AppSizes.iconSmall)
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.xxs))
                            Text(
                                text = name,
                                style = MaterialTheme.typography.labelMedium,
                                color = contentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (own) contentColor.copy(alpha = 0.75f) else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.End)
                )
            }
        }
        if (message.reactions.isNotEmpty()) {
            Row(
                modifier = Modifier.padding(top = AppSpacing.xxs),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xxs)
            ) {
                message.reactions.forEach { reaction: ChatReaction ->
                    Surface(
                        shape = RoundedCornerShape(AppRadius.full),
                        color = if (reaction.mine) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            AppSizes.borderThin,
                            if (reaction.mine) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                        ),
                        modifier = if (canReact) {
                            Modifier
                                .clip(RoundedCornerShape(AppRadius.full))
                                .clickable { onReact(reaction.emoji) }
                        } else {
                            Modifier
                        }
                    ) {
                        Text(
                            text = "${reaction.emoji} ${reaction.count}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (reaction.mine) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MessageActionsSheet(
    message: ChatMessage,
    canReact: Boolean,
    canPin: Boolean,
    onReact: (String) -> Unit,
    onReply: () -> Unit,
    onCopy: () -> Unit,
    onTogglePin: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = AppRadius.xl, topEnd = AppRadius.xl),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.xxl)
                .padding(bottom = AppSpacing.xxl),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Text(
                text = message.senderName,
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = message.body.replace('\n', ' ').take(120),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (canReact) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    listOf("👍", "✅", "❤️", "😂", "🙏").forEach { emoji ->
                        Surface(
                            onClick = { onReact(emoji) },
                            shape = RoundedCornerShape(AppRadius.full),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(AppSizes.borderThin, MaterialTheme.colorScheme.outline)
                        ) {
                            Text(
                                text = emoji,
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs)
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Surface(
                onClick = onReply,
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(AppRadius.md)
            ) {
                Row(
                    modifier = Modifier.padding(AppSpacing.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(AppSizes.iconMedium))
                    Spacer(modifier = Modifier.width(AppSpacing.md))
                    Text("Antworten", style = MaterialTheme.typography.titleSmall)
                }
            }
            Surface(
                onClick = onCopy,
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(AppRadius.md)
            ) {
                Row(
                    modifier = Modifier.padding(AppSpacing.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(AppSizes.iconMedium))
                    Spacer(modifier = Modifier.width(AppSpacing.md))
                    Text("Kopieren", style = MaterialTheme.typography.titleSmall)
                }
            }
            if (canPin) {
                Surface(
                    onClick = onTogglePin,
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(AppRadius.md)
                ) {
                    Row(
                        modifier = Modifier.padding(AppSpacing.md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.PushPin, contentDescription = null, modifier = Modifier.size(AppSizes.iconMedium))
                        Spacer(modifier = Modifier.width(AppSpacing.md))
                        Text(
                            text = if (message.isPinned) "Anheftung lösen" else "Nachricht anheften",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                }
            }
        }
    }
}
