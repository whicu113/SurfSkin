package com.monkee.iservplan.ui.screens

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.monkee.iservplan.data.HolidayPeriod
import com.monkee.iservplan.data.communication.CommunicationCapabilities
import com.monkee.iservplan.data.communication.CommunicationRuntime
import com.monkee.iservplan.data.communication.OutboxItem
import com.monkee.iservplan.data.communication.OutboxKind
import com.monkee.iservplan.data.communication.OutboxLogic
import com.monkee.iservplan.data.communication.OutboxStatus
import com.monkee.iservplan.data.communication.SchedulePreset
import com.monkee.iservplan.data.communication.SchedulingLogic
import com.monkee.iservplan.data.communication.SnoozeLogic
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.WednesdayAbConfig
import com.monkee.iservplan.ui.components.AppInitialAvatar
import com.monkee.iservplan.ui.components.AppSectionHeader
import com.monkee.iservplan.ui.components.AppStateCard
import com.monkee.iservplan.ui.components.AppStatusPill
import com.monkee.iservplan.ui.theme.AppAnim
import com.monkee.iservplan.ui.theme.AppRadius
import com.monkee.iservplan.ui.theme.AppSizes
import com.monkee.iservplan.ui.theme.AppSpacing
import com.monkee.iservplan.ui.theme.StatusCancelled
import com.monkee.iservplan.ui.theme.StatusNormal
import com.monkee.iservplan.ui.theme.StatusSubstitution
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

internal val COMMUNICATION_ZONE: ZoneId = SchedulingLogic.DEFAULT_ZONE

internal fun formatRelativeTime(epochMillis: Long, nowMillis: Long = System.currentTimeMillis(), zone: ZoneId = COMMUNICATION_ZONE): String {
    val diff = nowMillis - epochMillis
    val minute = 60_000L
    val hour = 60 * minute
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val then = Instant.ofEpochMilli(epochMillis).atZone(zone)
    return when {
        diff in 0 until minute -> "gerade eben"
        diff in 0 until hour -> "vor ${diff / minute} Min."
        then.toLocalDate() == today -> "vor ${(diff / hour).coerceAtLeast(1)} Std."
        then.toLocalDate() == today.minusDays(1) -> "Gestern"
        then.year == today.year -> then.format(DateTimeFormatter.ofPattern("dd.MM."))
        else -> then.format(DateTimeFormatter.ofPattern("dd.MM.yy"))
    }
}

internal fun initialsOf(name: String): String {
    val skip = setOf("frau", "herr", "dr.", "prof.")
    val tokens = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() && it.lowercase() !in skip }
    return when {
        tokens.isEmpty() -> name.take(2).uppercase()
        tokens.size == 1 -> tokens[0].take(2).uppercase()
        else -> (tokens[0].take(1) + tokens[1].take(1)).uppercase()
    }
}

/**
 * Swipeable row: swipe left triggers [onSwipeLeft], swipe right triggers [onSwipeRight].
 * Visual feedback follows the finger; the row snaps back after release.
 */
@Composable
internal fun SwipeActionRow(
    modifier: Modifier = Modifier,
    onSwipeLeft: (() -> Unit)? = null,
    onSwipeRight: (() -> Unit)? = null,
    leftLabel: String = "",
    rightLabel: String = "",
    leftIcon: ImageVector = Icons.Rounded.Schedule,
    rightIcon: ImageVector = Icons.Rounded.CheckCircle,
    content: @Composable () -> Unit
) {
    var offsetX by remember { mutableFloatStateOf(0f) }
    val threshold = 150f
    Box(modifier = modifier.fillMaxWidth()) {
        if (offsetX < -8f && onSwipeLeft != null) {
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(AppRadius.lg))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = AppSpacing.xl),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = leftLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Icon(
                    imageVector = leftIcon,
                    contentDescription = leftLabel,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(AppSizes.iconMedium)
                )
            }
        }
        if (offsetX > 8f && onSwipeRight != null) {
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(AppRadius.lg))
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(horizontal = AppSpacing.xl),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = rightIcon,
                    contentDescription = rightLabel,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(AppSizes.iconMedium)
                )
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Text(
                    text = rightLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = offsetX }
                .pointerInput(onSwipeLeft, onSwipeRight) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            when {
                                offsetX <= -threshold && onSwipeLeft != null -> {
                                    offsetX = 0f
                                    onSwipeLeft()
                                }
                                offsetX >= threshold && onSwipeRight != null -> {
                                    offsetX = 0f
                                    onSwipeRight()
                                }
                                else -> offsetX = 0f
                            }
                        },
                        onDragCancel = { offsetX = 0f },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            offsetX = (offsetX + dragAmount).coerceIn(-320f, 320f)
                        }
                    )
                }
        ) {
            content()
        }
    }
}

@Composable
internal fun OutboxStatusPill(status: OutboxStatus, modifier: Modifier = Modifier) {
    val color: Color = when (status) {
        OutboxStatus.SCHEDULED -> MaterialTheme.colorScheme.primary
        OutboxStatus.SENDING -> StatusSubstitution
        OutboxStatus.SENT -> StatusNormal
        OutboxStatus.FAILED -> MaterialTheme.colorScheme.error
        OutboxStatus.UNKNOWN -> StatusSubstitution
        OutboxStatus.CANCELLED -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val icon: ImageVector = when (status) {
        OutboxStatus.SCHEDULED -> Icons.Rounded.Schedule
        OutboxStatus.SENDING -> Icons.Rounded.Send
        OutboxStatus.SENT -> Icons.Rounded.CheckCircle
        OutboxStatus.FAILED -> Icons.Rounded.ErrorOutline
        OutboxStatus.UNKNOWN -> Icons.Rounded.HelpOutline
        OutboxStatus.CANCELLED -> Icons.Rounded.Block
    }
    AppStatusPill(
        label = OutboxLogic.statusLabel(status),
        color = color,
        icon = icon,
        modifier = modifier
    )
}

/**
 * Honest fallback when no native backend is available. Nothing pretends to work.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CommunicationFallbackScreen(
    title: String,
    capabilities: CommunicationCapabilities,
    onOpenWeb: () -> Unit,
    modifier: Modifier = Modifier,
    onRefresh: (() -> Unit)? = null
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text(title, style = MaterialTheme.typography.titleLarge) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            AppStateCard(
                icon = Icons.Rounded.Language,
                title = "$title läuft über deine IServ-Anmeldung",
                subtitle = "Für diese IServ-Installation ist kein freigegebener nativer Zugriff eingerichtet. " +
                    "Öffne $title in der angemeldeten IServ-Webansicht. Es werden keine Zugangsdaten ausgelesen.",
                actionLabel = "In IServ öffnen",
                onAction = onOpenWeb,
                modifier = Modifier.widthIn(max = AppSizes.maxContentWidth)
            )
            Card(
                shape = RoundedCornerShape(AppRadius.lg),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(AppSizes.borderThin, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(AppSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    AppSectionHeader(
                        title = "Was hier verfügbar ist",
                        subtitle = "Funktionen werden nur angezeigt, wenn sie unterstützt werden"
                    )
                    capabilities.notes.forEach { note ->
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(
                                imageVector = Icons.Rounded.HelpOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(AppSizes.iconSmall)
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.sm))
                            Text(
                                text = note,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            if (onRefresh != null) {
                OutlinedButton(
                    onClick = onRefresh,
                    shape = RoundedCornerShape(AppRadius.md),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(AppSizes.iconMedium))
                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                    Text("Erneut prüfen", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun rememberCustomDateTimeOpener(
    zone: ZoneId,
    onPicked: (Long) -> Unit
): () -> Unit {
    val context = LocalContext.current
    return {
        val now = ZonedDateTime.now(zone)
        val dateDialog = DatePickerDialog(
            context,
            { _, year, monthZeroBased, dayOfMonth ->
                val timeDialog = TimePickerDialog(
                    context,
                    { _, hour, minute ->
                        val epoch = LocalDateTime.of(year, monthZeroBased + 1, dayOfMonth, hour, minute)
                            .atZone(zone)
                            .toInstant()
                            .toEpochMilli()
                        onPicked(epoch)
                    },
                    now.hour,
                    now.minute,
                    true
                )
                timeDialog.show()
            },
            now.year,
            now.monthValue - 1,
            now.dayOfMonth
        )
        dateDialog.datePicker.minDate = System.currentTimeMillis() - 1_000L
        dateDialog.show()
    }
}

/**
 * Modern scheduling sheet with timetable-aware presets and a custom date/time picker.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScheduleSheet(
    title: String,
    lessons: List<Lesson>,
    wednesdayAbConfig: WednesdayAbConfig,
    holidays: List<HolidayPeriod>,
    zone: ZoneId = COMMUNICATION_ZONE,
    onSelect: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val now = remember { ZonedDateTime.now(zone) }
    val presets = remember(now, lessons, wednesdayAbConfig, holidays, zone) {
        SchedulingLogic.computePresets(now, lessons, wednesdayAbConfig, holidays)
    }
    var validationError by remember { mutableStateOf<String?>(null) }
    val openCustomPicker = rememberCustomDateTimeOpener(zone) { picked ->
        val err = SchedulingLogic.validateScheduleMillis(picked, System.currentTimeMillis(), zone)
        if (err != null) {
            validationError = err
        } else {
            validationError = null
            onSelect(picked)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = AppRadius.xl, topEnd = AppRadius.xl),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = AppSizes.maxContentWidth)
                .padding(horizontal = AppSpacing.xxl)
                .padding(bottom = AppSpacing.xxl),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                Surface(
                    modifier = Modifier.size(40.dp),
                    shape = RoundedCornerShape(AppRadius.md),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(AppSizes.iconMedium)
                        )
                    }
                }
                Column {
                    Text(title, style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Senden zum gewünschten Zeitpunkt",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.xs))

            presets.forEach { preset: SchedulePreset ->
                Surface(
                    onClick = {
                        val err = SchedulingLogic.validateScheduleMillis(preset.epochMillis, System.currentTimeMillis(), zone)
                        if (err != null) validationError = err else onSelect(preset.epochMillis)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AppRadius.md),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(AppSizes.borderThin, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccessTime,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(AppSizes.iconMedium)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.md))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(preset.label, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = SchedulingLogic.formatSchedule(preset.epochMillis, zone),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Surface(
                onClick = { openCustomPicker() },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(AppRadius.md),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(AppSizes.borderThin, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Event,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(AppSizes.iconMedium)
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.md))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Eigener Zeitpunkt", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Datum und Uhrzeit wählen (Europe/Berlin)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (validationError != null) {
                Text(
                    text = validationError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = AppSpacing.xs)
                )
            }

            Spacer(modifier = Modifier.height(AppSpacing.sm))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(AppRadius.md),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            ) {
                Text(
                    text = OutboxLogic.schedulingNotice(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(AppSpacing.md)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SnoozeSheet(
    title: String,
    subtitle: String,
    zone: ZoneId = COMMUNICATION_ZONE,
    onSelect: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val now = remember { ZonedDateTime.now(zone) }
    val presets = remember(now, zone) { SnoozeLogic.computePresets(now) }
    val openCustomPicker = rememberCustomDateTimeOpener(zone) { picked ->
        if (picked > System.currentTimeMillis()) onSelect(picked)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = AppRadius.xl, topEnd = AppRadius.xl),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = AppSizes.maxContentWidth)
                .padding(horizontal = AppSpacing.xxl)
                .padding(bottom = AppSpacing.xxl),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                Surface(
                    modifier = Modifier.size(40.dp),
                    shape = RoundedCornerShape(AppRadius.md),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(AppSizes.iconMedium)
                        )
                    }
                }
                Column {
                    Text(title, style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.height(AppSpacing.xs))
            presets.forEach { preset ->
                Surface(
                    onClick = { onSelect(preset.epochMillis) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AppRadius.md),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(AppSizes.borderThin, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccessTime,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(AppSizes.iconMedium)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.md))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(preset.label, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = SnoozeLogic.formatSnoozeUntil(preset.epochMillis, zone),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            Surface(
                onClick = { openCustomPicker() },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(AppRadius.md),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(AppSizes.borderThin, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Event,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(AppSizes.iconMedium)
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.md))
                    Text("Eigener Zeitpunkt", style = MaterialTheme.typography.titleSmall)
                }
            }
            Spacer(modifier = Modifier.height(AppSpacing.xs))
            Text(
                text = "Zurückgestellte Elemente werden ausgeblendet und erscheinen zum gewählten Zeitpunkt wieder oben in der Liste.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Dedicated "Geplant" list with edit, reschedule, cancel, send now and UNKNOWN resolution.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScheduledScreen(
    items: List<OutboxItem>,
    runtime: CommunicationRuntime,
    zone: ZoneId = COMMUNICATION_ZONE,
    lessons: List<Lesson> = emptyList(),
    wednesdayAbConfig: WednesdayAbConfig = WednesdayAbConfig(),
    holidays: List<HolidayPeriod> = emptyList(),
    onClose: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var editItem by remember { mutableStateOf<OutboxItem?>(null) }
    var rescheduleItem by remember { mutableStateOf<OutboxItem?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text("Geplant", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Zurück")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { padding ->
        val sorted = remember(items) {
            items.sortedWith(
                compareBy<OutboxItem> { it.status == OutboxStatus.CANCELLED || it.status == OutboxStatus.SENT }
                    .thenBy { it.scheduledAtMillis }
            )
        }
        if (sorted.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(AppSpacing.xl),
                contentAlignment = Alignment.Center
            ) {
                AppStateCard(
                    icon = Icons.Rounded.Schedule,
                    title = "Keine geplanten Nachrichten",
                    subtitle = "Geplante Mails und Kanal-Nachrichten erscheinen hier mit ihrem Status.",
                    modifier = Modifier.widthIn(max = AppSizes.maxContentWidth)
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
                item(key = "notice") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(AppRadius.md),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ) {
                        Text(
                            text = OutboxLogic.schedulingNotice(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(AppSpacing.md)
                        )
                    }
                }
                items(sorted, key = { it.id }) { item ->
                    ScheduledItemCard(
                        item = item,
                        zone = zone,
                        onEdit = { editItem = item },
                        onReschedule = { rescheduleItem = item },
                        onCancel = {
                            val ok = runtime.cancelScheduled(item.id)
                            scope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                snackbarHostState.showSnackbar(if (ok) "Geplante Nachricht abgebrochen" else "Abbruch nicht möglich")
                            }
                        },
                        onSendNow = {
                            val ok = runtime.sendScheduledNow(item.id)
                            scope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                snackbarHostState.showSnackbar(if (ok) "Wird jetzt gesendet" else "Senden jetzt nicht möglich")
                            }
                        },
                        onRetry = {
                            runtime.retryScheduled(item.id)
                            scope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                snackbarHostState.showSnackbar("Neuer Sendeversuch geplant")
                            }
                        },
                        onResolveUnknown = { delivered ->
                            runtime.resolveUnknownDelivery(item.id, delivered)
                            scope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                snackbarHostState.showSnackbar(
                                    if (delivered) "Als angekommen markiert" else "Als nicht angekommen markiert"
                                )
                            }
                        }
                    )
                }
            }
        }
    }

    editItem?.let { item ->
        OutboxEditDialog(
            item = item,
            onDismiss = { editItem = null },
            onSave = { label, subject, body ->
                runtime.updateScheduledContent(item.id, label, subject, body)
                editItem = null
            }
        )
    }

    rescheduleItem?.let { item ->
        ScheduleSheet(
            title = "Neu planen",
            lessons = lessons,
            wednesdayAbConfig = wednesdayAbConfig,
            holidays = holidays,
            zone = zone,
            onSelect = { newMillis ->
                val ok = runtime.reschedule(item.id, newMillis)
                rescheduleItem = null
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(
                        if (ok) "Neu geplant: ${SchedulingLogic.formatSchedule(newMillis, zone)}" else "Verschieben nicht möglich"
                    )
                }
            },
            onDismiss = { rescheduleItem = null }
        )
    }
}

@Composable
private fun ScheduledItemCard(
    item: OutboxItem,
    zone: ZoneId,
    onEdit: () -> Unit,
    onReschedule: () -> Unit,
    onCancel: () -> Unit,
    onSendNow: () -> Unit,
    onRetry: () -> Unit,
    onResolveUnknown: (Boolean) -> Unit
) {
    Card(
        shape = RoundedCornerShape(AppRadius.lg),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(AppSizes.borderThin, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppInitialAvatar(
                    initials = if (item.kind == OutboxKind.MAIL) "MAIL" else "CHAT",
                    modifier = Modifier.height(32.dp),
                    highlighted = true
                )
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (item.kind == OutboxKind.MAIL) "Mail" else "Kanal",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = item.targetLabel.ifBlank { item.targetId },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutboxStatusPill(item.status)
            }
            if (item.subject.isNotBlank()) {
                Text(
                    text = item.subject,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = item.preview,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.AccessTime,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(AppSizes.iconSmall)
                )
                Spacer(modifier = Modifier.width(AppSpacing.xxs))
                Text(
                    text = when {
                        item.scheduledAtMillis > 0L -> SchedulingLogic.formatSchedule(item.scheduledAtMillis, zone)
                        item.status == OutboxStatus.SENT -> "Sofort gesendet"
                        item.status == OutboxStatus.CANCELLED -> "Abgebrochen"
                        else -> "Sofortversand"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item.lastError?.takeIf { it.isNotBlank() }?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (item.status == OutboxStatus.UNKNOWN) StatusSubstitution else MaterialTheme.colorScheme.error
                )
            }
            if (item.status == OutboxStatus.UNKNOWN) {
                Text(
                    text = OutboxLogic.unknownDeliveryNotice(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    OutlinedButton(
                        onClick = { onResolveUnknown(true) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(AppRadius.md)
                    ) { Text("Angekommen", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    OutlinedButton(
                        onClick = { onResolveUnknown(false) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(AppRadius.md)
                    ) { Text("Nicht angekommen", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
            if (item.status == OutboxStatus.SCHEDULED || item.status == OutboxStatus.FAILED) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = AppSpacing.xs),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    if (item.status == OutboxStatus.SCHEDULED) {
                        TextButton(onClick = onSendNow) { Text("Jetzt senden", maxLines = 1) }
                        TextButton(onClick = onReschedule) { Text("Verschieben", maxLines = 1) }
                        TextButton(onClick = onEdit) { Text("Bearbeiten", maxLines = 1) }
                        TextButton(onClick = onCancel) { Text("Abbrechen", maxLines = 1) }
                    } else {
                        if (item.attempts < OutboxLogic.MAX_RETRIES) {
                            TextButton(onClick = onRetry) { Text("Erneut versuchen", maxLines = 1) }
                        }
                        TextButton(onClick = onSendNow) { Text("Jetzt senden", maxLines = 1) }
                        TextButton(onClick = onReschedule) { Text("Verschieben", maxLines = 1) }
                        TextButton(onClick = onCancel) { Text("Abbrechen", maxLines = 1) }
                    }
                }
            }
        }
    }
}

@Composable
private fun OutboxEditDialog(
    item: OutboxItem,
    onDismiss: () -> Unit,
    onSave: (label: String, subject: String, body: String) -> Unit
) {
    var label by remember(item.id) { mutableStateOf(item.targetLabel) }
    var subject by remember(item.id) { mutableStateOf(item.subject) }
    var body by remember(item.id) { mutableStateOf(item.body) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Geplante Nachricht bearbeiten", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text(if (item.kind == OutboxKind.MAIL) "Empfänger" else "Kanal") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (item.kind == OutboxKind.MAIL) {
                    OutlinedTextField(
                        value = subject,
                        onValueChange = { subject = it },
                        label = { Text("Betreff") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("Nachricht") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(label, subject, body) },
                enabled = label.isNotBlank() && body.isNotBlank(),
                shape = RoundedCornerShape(AppRadius.md)
            ) { Text("Speichern") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}

@Composable
internal fun DateHintRow(
    date: LocalDate,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Rounded.Event,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(AppSizes.iconSmall)
        )
        Spacer(modifier = Modifier.width(AppSpacing.xxs))
        Text(
            text = "Termin erkannt: ${com.monkee.iservplan.data.communication.DateDetector.formatGermanDate(date)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Suppress("unused")
private val unusedIconsKeepImport: ImageVector = Icons.Rounded.Edit
@Suppress("unused")
private val unusedColorKeepImport: Color = Color.Transparent
@Suppress("unused")
private val unusedAnimKeepImport: Int = AppAnim.fastMs
