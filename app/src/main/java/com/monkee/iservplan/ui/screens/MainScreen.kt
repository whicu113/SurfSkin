package com.monkee.iservplan.ui.screens

import android.Manifest
import android.provider.Settings
import android.annotation.SuppressLint
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import android.view.ViewGroup
import android.webkit.*
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.zIndex
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.monkee.iservplan.alarm.BackgroundSyncManager
import com.monkee.iservplan.alarm.HeadlessPlanFetcher
import com.monkee.iservplan.alarm.SchoolAlarmScheduler
import com.monkee.iservplan.cases.ItemCatalog
import com.monkee.iservplan.cases.LockerBackup
import com.monkee.iservplan.cases.Rarity
import com.monkee.iservplan.cases.TradeScreenRoute
import com.monkee.iservplan.cases.android.CaseViewModel
import com.monkee.iservplan.cases.android.SoundPoolCaseSounds
import com.monkee.iservplan.data.AbWeekCalendar
import com.monkee.iservplan.data.DayWeekStatus
import com.monkee.iservplan.data.HolidayKind
import com.monkee.iservplan.data.HolidayPeriod
import com.monkee.iservplan.data.HistoryEntry
import com.monkee.iservplan.data.JsInjector
import com.monkee.iservplan.data.LessonHistoryLogic
import com.monkee.iservplan.data.LessonHistoryStore
import com.monkee.iservplan.data.PlanParser
import com.monkee.iservplan.data.PrefsManager
import com.monkee.iservplan.data.RecapCalculator
import com.monkee.iservplan.data.RecapPeriod
import com.monkee.iservplan.data.RecapStats
import com.monkee.iservplan.data.SchoolWeekType
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.LessonStatus
import com.monkee.iservplan.model.WednesdayAbConfig
import com.monkee.iservplan.ui.components.AppSegmentedSwitch
import com.monkee.iservplan.ui.components.AppSettingsToggleRow
import com.monkee.iservplan.ui.components.AppSkeletonSchedule
import com.monkee.iservplan.ui.components.AppStateCard
import com.monkee.iservplan.ui.components.AppStatusPill
import com.monkee.iservplan.ui.components.DebugQrTestSection
import com.monkee.iservplan.ui.theme.*
import kotlinx.coroutines.launch

private const val TAG = "IServPlan"
private const val VIEW_MODE_NATIVE = 0
private const val VIEW_MODE_WEB = 1
private const val VIEW_MODE_FEED = 2
private const val VIEW_MODE_INVENTORY = 3
private const val VIEW_MODE_COLLECTION = 4

/**
 * Main screen:
 *  - Shows the live IServ WebView (skinned & filtered to hide other parallel Oberstufe courses)
 *  - Also extracts weekly/daily lessons so the student can view a clean native "Mein Plan" schedule
 */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MainScreen(
    prefsManager: PrefsManager,
    caseViewModel: CaseViewModel,
    onNavigateToSetup: () -> Unit
) {
    val context = LocalContext.current
    val isDebuggable = remember(context) {
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }

    var courses by remember { mutableStateOf(prefsManager.courses) }
    var darkMode by remember { mutableStateOf(prefsManager.darkModeSkin) }
    var hideNav by remember { mutableStateOf(prefsManager.hideNavigation) }
    var autoNav by remember { mutableStateOf(prefsManager.autoNavigateToPlan) }
    val baseUrl = prefsManager.iservBaseUrl

    var webView by remember { mutableStateOf<WebView?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var loadErrorMessage by remember { mutableStateOf<String?>(null) }
    var currentUrl by remember { mutableStateOf("") }
    var canGoBack by remember { mutableStateOf(false) }
    var hasAutoNavigated by remember { mutableStateOf(false) }
    var autoNavPending by remember { mutableStateOf(false) }

    var redditMemesEnabled by remember { mutableStateOf(prefsManager.redditMemesEnabled) }
    var redditWordFilterEnabled by remember { mutableStateOf(prefsManager.redditWordFilterEnabled) }
    var originalIservMode by remember { mutableStateOf(prefsManager.originalIservMode) }
    var caseReducedMotion by remember { mutableStateOf(prefsManager.caseReducedMotion) }
    var caseSoundEnabled by remember { mutableStateOf(prefsManager.caseSoundEnabled) }
    var caseSoundVolume by remember { mutableFloatStateOf(prefsManager.caseSoundVolume) }
    val caseSoundEvents = remember(prefsManager) { SoundPoolCaseSounds(context, prefsManager) }
    DisposableEffect(caseSoundEvents) {
        onDispose { caseSoundEvents.release() }
    }
    val currentOriginalIservMode by rememberUpdatedState(originalIservMode)
    val caseUiState by caseViewModel.uiState.collectAsState()
    var activeTradeRoute by remember { mutableStateOf<TradeScreenRoute?>(null) }
    var showBackupOverlay by remember { mutableStateOf(false) }
    var backupReminderRefreshTick by remember { mutableIntStateOf(0) }
    var memeSubreddits by remember { mutableStateOf(prefsManager.memeSubreddits) }
    var wednesdayAbConfig by remember { mutableStateOf(prefsManager.wednesdayAbConfig) }
    var holidays by remember { mutableStateOf(prefsManager.holidays) }

    // View mode: VIEW_MODE_NATIVE (default) = Mein Plan, VIEW_MODE_WEB = IServ, VIEW_MODE_FEED = Feed
    var viewMode by remember { mutableIntStateOf(VIEW_MODE_NATIVE) }
    val animationsDisabled = remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        } catch (_: Exception) {
            false
        }
    }
    val feedState = remember {
        DoomscrollFeedState(
            initialRedditMemesEnabled = redditMemesEnabled,
            initialSubreddits = memeSubreddits,
            initialWordFilterEnabled = redditWordFilterEnabled
        )
    }
    val feedListState = rememberLazyListState()

    // Live counts, extracted date & lessons from JavaScript
    var totalEntries by remember { mutableIntStateOf(0) }
    var cancelledEntries by remember { mutableIntStateOf(0) }
    var changedEntries by remember { mutableIntStateOf(0) }
    var scannedSlots by remember { mutableIntStateOf(0) }
    var planDate by remember { mutableStateOf(prefsManager.cachedPlanDate) }
    var weeklyLessons by remember {
        mutableStateOf(
            if (courses.isNotEmpty()) prefsManager.getCachedWeeklyLessons() else emptyList()
        )
    }

    var showSettingsSheet by remember { mutableStateOf(false) }
    var alarmEnabled by remember { mutableStateOf(prefsManager.alarmEnabled) }
    var alarmLeadMinutes by remember { mutableIntStateOf(prefsManager.alarmLeadMinutes) }
    var eveningNoticeEnabled by remember { mutableStateOf(prefsManager.alarmEveningNoticeEnabled) }
    var eveningHour by remember { mutableIntStateOf(prefsManager.alarmEveningHour) }
    var breakNotificationsEnabled by remember { mutableStateOf(prefsManager.breakNotificationsEnabled) }
    var nextBreakPlan by remember {
        mutableStateOf(SchoolAlarmScheduler.syncBreakReminder(context, prefsManager))
    }
    var alarmSyncState by remember {
        mutableStateOf(SchoolAlarmScheduler.syncAlarm(context, prefsManager))
    }
    var pendingNotificationTarget by remember { mutableStateOf<String?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    val historyStore = remember(context) { LessonHistoryStore(context) }
    var historyEntries by remember { mutableStateOf(historyStore.loadEntries()) }
    val availableRecaps = remember(historyEntries, holidays) {
        RecapCalculator.findAvailableRecaps(
            entries = historyEntries,
            today = java.time.LocalDate.now(),
            holidays = holidays
        )
    }
    var activeRecapStats by remember { mutableStateOf<RecapStats?>(null) }
    var activeRecapIsSample by remember { mutableStateOf(false) }
    var lastHistoryBackupEpochMs by remember { mutableLongStateOf(prefsManager.lastHistoryBackupEpochMs) }

    val exportHistoryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val json = historyStore.exportBackupJson()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                } ?: error("Ausgabedatei konnte nicht geöffnet werden")
            }.onSuccess {
                val nowMs = System.currentTimeMillis()
                prefsManager.lastHistoryBackupEpochMs = nowMs
                lastHistoryBackupEpochMs = nowMs
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar("Verlauf gesichert")
                }
            }.onFailure { err ->
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar("Sicherung fehlgeschlagen: ${err.message ?: "Fehler"}")
                }
            }
        }
    }

    val importHistoryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val maxBytes = LessonHistoryLogic.MAX_BACKUP_BYTES
                val rawBytes = context.contentResolver.openInputStream(uri)?.use { input ->
                    val buffer = ByteArray(maxBytes + 1)
                    var total = 0
                    while (total < buffer.size) {
                        val read = input.read(buffer, total, buffer.size - total)
                        if (read <= 0) break
                        total += read
                    }
                    if (total > maxBytes) {
                        error("Datei ist größer als 2 MB")
                    }
                    buffer.copyOf(total)
                } ?: error("Datei konnte nicht gelesen werden")

                val rawJson = rawBytes.toString(Charsets.UTF_8)
                historyStore.importBackupJson(rawJson).getOrThrow()
            }.onSuccess { result ->
                historyEntries = result.entries
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    val msg = if (result.addedDaysCount > 0) {
                        "Verlauf wiederhergestellt (+${result.addedDaysCount} Tage, +${result.addedEntriesCount} Std.)"
                    } else {
                        "Verlauf geprüft – keine neuen Tage hinzuzufügen"
                    }
                    snackbarHostState.showSnackbar(msg)
                }
            }.onFailure { err ->
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar("Wiederherstellen fehlgeschlagen: ${err.message ?: "ungültige Datei"}")
                }
            }
        }
    }

    LaunchedEffect(courses) {
        if (courses.isNotEmpty()) {
            BackgroundSyncManager.syncPeriodicSchedule(context, prefsManager)
        }
    }

    val updateBreakConfig: (Boolean, List<Lesson>?) -> Unit = { enabled, lessonsOverride ->
        breakNotificationsEnabled = enabled
        prefsManager.breakNotificationsEnabled = enabled
        nextBreakPlan = SchoolAlarmScheduler.syncBreakReminder(
            context = context,
            prefsManager = prefsManager,
            lessonsOverride = lessonsOverride ?: weeklyLessons.takeIf { it.isNotEmpty() }
        )
    }

    val updateAlarmConfig: (Boolean, Int, Boolean, Int, List<Lesson>?) -> Unit =
        { enabled, leadMins, eveningOn, evHour, lessonsOverride ->
            val wasEnabled = alarmEnabled
            alarmEnabled = enabled
            alarmLeadMinutes = leadMins.coerceIn(0, 300)
            eveningNoticeEnabled = eveningOn
            eveningHour = evHour.coerceIn(17, 23)
            prefsManager.alarmEnabled = enabled
            prefsManager.alarmLeadMinutes = alarmLeadMinutes
            prefsManager.alarmEveningNoticeEnabled = eveningNoticeEnabled
            prefsManager.alarmEveningHour = eveningHour
            prefsManager.alarmEveningMinute = 0
            alarmSyncState = SchoolAlarmScheduler.syncAlarm(
                context = context,
                prefsManager = prefsManager,
                lessonsOverride = lessonsOverride ?: weeklyLessons.takeIf { it.isNotEmpty() }
            )
            // If enabled in the evening after configured check hour, send immediate reassurance notification too
            if (enabled && !wasEnabled && eveningOn && java.time.LocalTime.now().hour >= eveningHour) {
                SchoolAlarmScheduler.postEveningConfirmationNotification(context, prefsManager)
            }
        }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        when (pendingNotificationTarget) {
            "break" -> updateBreakConfig(true, null)
            else -> updateAlarmConfig(true, alarmLeadMinutes, eveningNoticeEnabled, eveningHour, null)
        }
        pendingNotificationTarget = null
    }

    val exactAlarmLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        val currentLessons = weeklyLessons.takeIf { it.isNotEmpty() }
        alarmSyncState = SchoolAlarmScheduler.syncAlarm(
            context = context,
            prefsManager = prefsManager,
            lessonsOverride = currentLessons
        )
        nextBreakPlan = SchoolAlarmScheduler.syncBreakReminder(
            context = context,
            prefsManager = prefsManager,
            lessonsOverride = currentLessons
        )
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val currentLessons = weeklyLessons.takeIf { it.isNotEmpty() }
                alarmSyncState = SchoolAlarmScheduler.syncAlarm(
                    context = context,
                    prefsManager = prefsManager,
                    lessonsOverride = currentLessons
                )
                nextBreakPlan = SchoolAlarmScheduler.syncBreakReminder(
                    context = context,
                    prefsManager = prefsManager,
                    lessonsOverride = currentLessons
                )
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val triggerFilter: (Boolean) -> Unit = { showToast ->
        if (!currentOriginalIservMode && courses.isNotEmpty()) {
            val script = JsInjector.buildFilterScript(
                courses = courses,
                darkMode = darkMode,
                hideNav = hideNav
            )
            webView?.evaluateJavascript(script, null)
            if (showToast) {
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(
                        message = "Filter aktualisiert",
                        duration = SnackbarDuration.Short
                    )
                }
            }
        }
    }

    val jumpToPlanInWeb = {
        webView?.evaluateJavascript(JsInjector.buildSmartNavigateToPlanScript()) { res ->
            Log.d(TAG, "SmartNav result: $res")
        }
        Unit
    }

    val isAuthPage = currentUrl.contains("/login") || currentUrl.contains("/auth/auth")
    val showingNativePlan = !originalIservMode && viewMode == VIEW_MODE_NATIVE && !isAuthPage

    BackHandler(enabled = originalIservMode && canGoBack) {
        webView?.goBack()
    }

    BackHandler(
        enabled = !originalIservMode && (
            viewMode == VIEW_MODE_WEB ||
                viewMode == VIEW_MODE_FEED ||
                viewMode == VIEW_MODE_INVENTORY ||
                viewMode == VIEW_MODE_COLLECTION
            )
    ) {
        if (viewMode == VIEW_MODE_WEB && canGoBack) {
            webView?.goBack()
        } else {
            viewMode = VIEW_MODE_NATIVE
        }
    }

    val weekDateRange = remember(weeklyLessons, planDate) {
        PlanParser.formatWeekDateRange(weeklyLessons, planDate)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            if (!originalIservMode) {
                val topBarTitle = when (viewMode) {
                    VIEW_MODE_NATIVE -> "Mein Stundenplan"
                    VIEW_MODE_WEB -> "IServ"
                    VIEW_MODE_FEED -> "Feed"
                    VIEW_MODE_INVENTORY -> "Inventar"
                    VIEW_MODE_COLLECTION -> "Sammlung"
                    else -> "Mein Stundenplan"
                }
                TopAppBar(
                title = {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = topBarTitle,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            if (weekDateRange.isNotBlank()) {
                                Icon(
                                    imageVector = Icons.Rounded.CalendarToday,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = weekDateRange,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                            when {
                                cancelledEntries > 0 -> {
                                    AppStatusPill(
                                        label = "$cancelledEntries Ausfall",
                                        color = StatusCancelled,
                                        icon = Icons.Rounded.Warning,
                                        filled = true
                                    )
                                }
                                changedEntries > 0 -> {
                                    AppStatusPill(
                                        label = "$changedEntries Änderung${if (changedEntries > 1) "en" else ""}",
                                        color = StatusSubstitution,
                                        icon = Icons.Rounded.SwapHoriz
                                    )
                                }
                                totalEntries > 0 -> {
                                    AppStatusPill(
                                        label = "$totalEntries Stunden",
                                        color = StatusNormal,
                                        icon = Icons.Rounded.CheckCircle
                                    )
                                }
                                weekDateRange.isBlank() -> {
                                    Text(
                                        text = "IServ amgsnet.de",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                },
                navigationIcon = {
                    if (viewMode == VIEW_MODE_WEB || viewMode == VIEW_MODE_FEED) {
                        IconButton(
                            onClick = {
                                if (viewMode == VIEW_MODE_WEB && canGoBack) {
                                    webView?.goBack()
                                } else {
                                    viewMode = VIEW_MODE_NATIVE
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Zurück"
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            if (viewMode == VIEW_MODE_FEED) {
                                feedState.refresh(scope)
                            } else {
                                loadErrorMessage = null
                                webView?.reload()
                                triggerFilter(true)
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = if (viewMode == VIEW_MODE_FEED) "Feed neu laden" else "Seite neu laden"
                        )
                    }
                    IconButton(onClick = { showSettingsSheet = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Einstellungen öffnen"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
            }
        },
        bottomBar = {
            if (!originalIservMode && !isAuthPage) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    val navItems = listOf(
                        Triple(VIEW_MODE_NATIVE, "Plan", Icons.Rounded.CalendarMonth),
                        Triple(VIEW_MODE_WEB, "IServ", Icons.Rounded.Language),
                        Triple(VIEW_MODE_FEED, "Feed", Icons.Rounded.DynamicFeed),
                        Triple(VIEW_MODE_INVENTORY, "Inventar", Icons.Rounded.Inventory2),
                        Triple(VIEW_MODE_COLLECTION, "Sammlung", Icons.Rounded.CollectionsBookmark)
                    )
                    navItems.forEach { (mode, label, icon) ->
                        NavigationBarItem(
                            selected = viewMode == mode,
                            onClick = {
                                if (mode == VIEW_MODE_NATIVE && weeklyLessons.isEmpty()) {
                                    triggerFilter(false)
                                }
                                viewMode = mode
                            },
                            icon = {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = label
                                )
                            },
                            label = {
                                Text(
                                    text = label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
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
                .let { if (originalIservMode) it.statusBarsPadding().navigationBarsPadding() else it }
        ) {

            // ── Loading Indicator ──
            AnimatedVisibility(
                visible = isLoading && (viewMode == VIEW_MODE_NATIVE || viewMode == VIEW_MODE_WEB),
                enter = fadeIn(tween(AppAnim.fastMs)),
                exit = fadeOut(tween(AppAnim.fastMs))
            ) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }

            // ── Main Content Area ──
            Box(modifier = Modifier.weight(1f)) {
                // Keep WebView mounted so session cookies, AJAX & state stay alive
                AndroidView(
                    factory = { ctx ->
                        if (isDebuggable) {
                            WebView.setWebContentsDebuggingEnabled(true)
                        }
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )

                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                setSupportZoom(true)
                                builtInZoomControls = true
                                displayZoomControls = false
                                loadWithOverviewMode = true
                                useWideViewPort = true
                                cacheMode = WebSettings.LOAD_DEFAULT
                                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                userAgentString = HeadlessPlanFetcher.sanitizeUserAgent(userAgentString)
                            }

                            val cookieManager = CookieManager.getInstance()
                            cookieManager.setAcceptCookie(true)
                            cookieManager.setAcceptThirdPartyCookies(this, true)

                            addJavascriptInterface(object {
                                @JavascriptInterface
                                fun onFilterResult(json: String) {
                                    val stats = PlanParser.parseFilterStats(json)
                                    Log.i(
                                        TAG,
                                        "FilterResult url=$currentUrl total=${stats.total} " +
                                            "cancelled=${stats.cancelled} changed=${stats.changed} " +
                                            "scanned=${stats.scanned} date=${stats.date}"
                                    )
                                    post {
                                        val onTimetablePage =
                                            currentUrl.contains("/timetable") || currentUrl.contains("/plan")
                                        if (onTimetablePage || weeklyLessons.isEmpty()) {
                                            totalEntries = stats.total
                                            cancelledEntries = stats.cancelled
                                            changedEntries = stats.changed
                                            scannedSlots = stats.scanned
                                            if (stats.date.isNotBlank()) {
                                                planDate = stats.date
                                            }
                                        }
                                    }
                                }

                                @JavascriptInterface
                                fun onWeeklyPlanExtracted(json: String) {
                                    val parsed = PlanParser.parseWeeklyLessons(json)
                                    Log.i(TAG, "Extracted ${parsed.size} filtered lessons")
                                    post {
                                        val onTimetablePage =
                                            currentUrl.contains("/timetable") || currentUrl.contains("/plan")
                                        if (parsed.isNotEmpty()) {
                                            if (!onTimetablePage && weeklyLessons.isNotEmpty()) {
                                                // Do not overwrite a full /timetable plan with partial iDesk widget entries
                                                return@post
                                            }
                                            autoNavPending = false
                                            val recorded = historyStore.recordLessons(parsed, prefsManager)
                                            historyEntries = recorded
                                            val sampleDate = parsed.firstOrNull { it.date.isNotBlank() }?.date.orEmpty()
                                            Log.i(
                                                TAG,
                                                "History sync: entries=${recorded.size}, dated=${parsed.count { it.date.isNotBlank() }}, sampleDate=$sampleDate"
                                            )
                                            if (parsed != weeklyLessons) {
                                                weeklyLessons = parsed
                                                prefsManager.saveWeeklyPlan(parsed, planDate)
                                                alarmSyncState = SchoolAlarmScheduler.syncAlarm(
                                                    context = context,
                                                    prefsManager = prefsManager,
                                                    lessonsOverride = parsed
                                                )
                                                nextBreakPlan = SchoolAlarmScheduler.syncBreakReminder(
                                                    context = context,
                                                    prefsManager = prefsManager,
                                                    lessonsOverride = parsed
                                                )
                                            }
                                        } else if (courses.isEmpty()) {
                                            weeklyLessons = emptyList()
                                        }
                                    }
                                }

                                @JavascriptInterface
                                fun onDiscoveredCourses(json: String) {
                                    val list = PlanParser.parseDiscoveredCourses(json)
                                    if (list.isNotEmpty()) {
                                        prefsManager.discoveredCourses = list
                                    }
                                }

                                @JavascriptInterface
                                fun onRichCoursesDiscovered(json: String) {
                                    if (json.isNotBlank() && json != "[]") {
                                        prefsManager.discoveredSuggestionsJson = json
                                    }
                                }

                                @JavascriptInterface
                                fun onDiagnostic(json: String) {
                                    Log.i(TAG, "Diagnostic: $json")
                                }

                                @JavascriptInterface
                                fun onBannerClick() {
                                    post {
                                        if (weeklyLessons.isNotEmpty()) {
                                            viewMode = if (viewMode == VIEW_MODE_WEB) VIEW_MODE_NATIVE else VIEW_MODE_WEB
                                        } else {
                                            showSettingsSheet = true
                                        }
                                    }
                                }
                            }, "AndroidBridge")

                            webChromeClient = object : WebChromeClient() {
                                override fun onConsoleMessage(msg: ConsoleMessage): Boolean {
                                    if (msg.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                                        Log.e(TAG, "WebConsole: ${msg.message()} (${msg.lineNumber()})")
                                    }
                                    return super.onConsoleMessage(msg)
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                                    super.onPageStarted(view, url, favicon)
                                    isLoading = true
                                    loadErrorMessage = null
                                    currentUrl = url
                                }

                                override fun onPageFinished(view: WebView, url: String) {
                                    super.onPageFinished(view, url)
                                    CookieManager.getInstance().flush()
                                    isLoading = false
                                    currentUrl = url
                                    canGoBack = view.canGoBack()
                                    Log.i(TAG, "onPageFinished: $url")

                                    val isAuth = url.contains("/login") || url.contains("/auth/auth")
                                    if (!isAuth && !currentOriginalIservMode) {
                                        if (autoNav && !hasAutoNavigated &&
                                            !url.contains("/timetable") && !url.contains("/plan")
                                        ) {
                                            autoNavPending = true
                                            view.evaluateJavascript(
                                                JsInjector.buildSmartNavigateToPlanScript()
                                            ) { navResult ->
                                                Log.i(TAG, "AutoNav: $navResult")
                                                val navigated = navResult?.contains("navigated:") == true
                                                if (navigated) {
                                                    hasAutoNavigated = true
                                                } else {
                                                    autoNavPending = false
                                                }
                                            }
                                        } else if (url.contains("/timetable") || url.contains("/plan")) {
                                            hasAutoNavigated = true
                                            autoNavPending = false
                                        }
                                        triggerFilter(false)
                                    } else {
                                        autoNavPending = false
                                    }
                                }

                                override fun doUpdateVisitedHistory(
                                    view: WebView,
                                    url: String,
                                    isReload: Boolean
                                ) {
                                    super.doUpdateVisitedHistory(view, url, isReload)
                                    currentUrl = url
                                    canGoBack = view.canGoBack()
                                    if (!url.contains("/login") && !url.contains("/auth/auth")) {
                                        triggerFilter(false)
                                    }
                                }

                                override fun onPageCommitVisible(view: WebView, url: String) {
                                    super.onPageCommitVisible(view, url)
                                    if (!url.contains("/login") && !url.contains("/auth/auth")) {
                                        triggerFilter(false)
                                    }
                                }

                                override fun onReceivedError(
                                    view: WebView,
                                    request: WebResourceRequest,
                                    error: WebResourceError
                                ) {
                                    super.onReceivedError(view, request, error)
                                    if (request.isForMainFrame) {
                                        isLoading = false
                                        autoNavPending = false
                                        val desc = error.description?.toString().orEmpty()
                                        loadErrorMessage = if (desc.isNotBlank()) {
                                            "Verbindung zu IServ fehlgeschlagen ($desc)."
                                        } else {
                                            "Verbindung zu IServ fehlgeschlagen. Bitte prüfe deine Internetverbindung."
                                        }
                                    }
                                }
                            }

                            loadUrl("$baseUrl/iserv/")
                            webView = this
                        }
                    },
                    update = { wv ->
                        wv.visibility = if (originalIservMode || isAuthPage || viewMode == VIEW_MODE_WEB) {
                            android.view.View.VISIBLE
                        } else {
                            android.view.View.INVISIBLE
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                val overlayTab = if (originalIservMode || isAuthPage) VIEW_MODE_WEB else viewMode
                val tabFadeMs = if (animationsDisabled) 0 else 180

                @Composable
                fun SmoothTabLayer(
                    tabMode: Int,
                    content: @Composable () -> Unit
                ) {
                    val isSelected = overlayTab == tabMode
                    var hasBeenOpened by remember { mutableStateOf(isSelected) }
                    if (isSelected) hasBeenOpened = true
                    if (!hasBeenOpened) return

                    val tabAlpha by animateFloatAsState(
                        targetValue = if (isSelected) 1f else 0f,
                        animationSpec = tween(durationMillis = tabFadeMs),
                        label = "TabAlpha_$tabMode"
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(if (isSelected) 2f else 1f)
                            .layout { measurable, constraints ->
                                if (tabAlpha <= 0.001f) {
                                    layout(0, 0) {}
                                } else {
                                    val placeable = measurable.measure(constraints)
                                    layout(placeable.width, placeable.height) {
                                        placeable.place(0, 0)
                                    }
                                }
                            }
                            .graphicsLayer { alpha = tabAlpha }
                    ) {
                        content()
                    }
                }

                if (loadErrorMessage != null && overlayTab == VIEW_MODE_WEB && !originalIservMode && !isAuthPage) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(3f)
                            .background(MaterialTheme.colorScheme.background)
                            .padding(AppSpacing.xl),
                        contentAlignment = Alignment.Center
                    ) {
                        AppStateCard(
                            icon = Icons.Rounded.WifiOff,
                            title = "IServ konnte nicht geladen werden",
                            subtitle = loadErrorMessage.orEmpty(),
                            actionLabel = "Erneut versuchen",
                            onAction = {
                                loadErrorMessage = null
                                webView?.reload()
                            },
                            secondaryActionLabel = if (weeklyLessons.isNotEmpty()) {
                                "Zu Mein Plan"
                            } else {
                                null
                            },
                            onSecondaryAction = if (weeklyLessons.isNotEmpty()) {
                                { viewMode = VIEW_MODE_NATIVE }
                            } else {
                                null
                            },
                            isError = true,
                            modifier = Modifier.widthIn(max = AppSizes.maxContentWidth)
                        )
                    }
                }

                SmoothTabLayer(VIEW_MODE_NATIVE) {
                    NativeWeeklyPlanView(
                        lessons = weeklyLessons,
                        isLoading = isLoading || autoNavPending,
                        planDate = planDate,
                        cancelledCount = cancelledEntries,
                        courses = courses,
                        wednesdayAbConfig = wednesdayAbConfig,
                        holidays = holidays,
                        availableRecaps = availableRecaps,
                        animationsDisabled = animationsDisabled,
                        onOpenRecap = { period ->
                            activeRecapIsSample = false
                            activeRecapStats = RecapCalculator.calculateRecapStats(
                                entries = historyEntries,
                                period = period,
                                today = java.time.LocalDate.now()
                            )
                        },
                        onSwitchToWeb = { viewMode = VIEW_MODE_WEB },
                        onJumpToPlan = {
                            viewMode = VIEW_MODE_WEB
                            jumpToPlanInWeb()
                        },
                        onEditCourses = onNavigateToSetup,
                        onClickWebButton = { label ->
                            scope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                snackbarHostState.showSnackbar(
                                    message = "Lade „$label“...",
                                    duration = SnackbarDuration.Short
                                )
                            }
                            webView?.evaluateJavascript(
                                """
                                (function(){
                                    var btns = document.querySelectorAll('a, button, label');
                                    for (var i = 0; i < btns.length; i++) {
                                        if ((btns[i].textContent || '').trim().toLowerCase().indexOf('${label.lowercase()}') !== -1) {
                                            btns[i].click();
                                            return true;
                                        }
                                    }
                                    return false;
                                })();
                                """.trimIndent(),
                                null
                            )
                        }
                    )
                }

                SmoothTabLayer(VIEW_MODE_FEED) {
                    DoomscrollFeed(
                        state = feedState,
                        listState = feedListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    )
                }

                SmoothTabLayer(VIEW_MODE_INVENTORY) {
                    val showBackupReminder = remember(
                        backupReminderRefreshTick,
                        caseUiState.data.instances.size
                    ) {
                        caseUiState.data.instances.isNotEmpty() &&
                            LockerBackup.shouldShowBackupReminder(
                                nowEpochMs = System.currentTimeMillis(),
                                lastBackupEpochMs = prefsManager.lastLockerBackupEpochMs,
                                dismissedUntilEpochMs = prefsManager.backupReminderDismissedUntilMs
                            )
                    }
                    InventoryScreen(
                        caseViewModel = caseViewModel,
                        soundEvents = caseSoundEvents,
                        onOpenTrade = { route -> activeTradeRoute = route },
                        onOpenBackup = { showBackupOverlay = true },
                        showBackupReminder = showBackupReminder,
                        onDismissBackupReminder = {
                            prefsManager.backupReminderDismissedUntilMs =
                                System.currentTimeMillis() + LockerBackup.BACKUP_REMINDER_INTERVAL_MS
                            backupReminderRefreshTick++
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                SmoothTabLayer(VIEW_MODE_COLLECTION) {
                    CollectionScreen(
                        caseViewModel = caseViewModel,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                if (!originalIservMode && !isAuthPage && viewMode == VIEW_MODE_WEB && scannedSlots == 0) {
                    ExtendedFloatingActionButton(
                        onClick = { jumpToPlanInWeb() },
                        icon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null
                            )
                        },
                        text = { Text("Zum Plan") },
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(AppSpacing.lg)
                    )
                }

                if (originalIservMode) {
                    ExtendedFloatingActionButton(
                        onClick = {
                            originalIservMode = false
                            prefsManager.originalIservMode = false
                            webView?.reload()
                        },
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = null
                            )
                        },
                        text = { Text("Mein Design") },
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(AppSpacing.lg)
                    )
                }
            }
        }
    }

    val pendingRevealInstance = caseUiState.pendingReveal
    if (!originalIservMode && pendingRevealInstance != null) {
        val pendingDef = remember(pendingRevealInstance.itemId) {
            ItemCatalog.findById(pendingRevealInstance.itemId)
        }
        if (pendingDef != null) {
            CaseOpeningScreen(
                awardedInstance = pendingRevealInstance,
                awardedItem = pendingDef,
                reducedMotion = caseReducedMotion,
                soundEvents = caseSoundEvents,
                onAcknowledge = { caseViewModel.acknowledgeReveal() }
            )
        } else {
            LaunchedEffect(pendingRevealInstance.instanceId) {
                caseViewModel.acknowledgeReveal()
            }
        }
    }

    val tradeRouteToShow = activeTradeRoute
    if (!originalIservMode && tradeRouteToShow != null) {
        TradeOverlay(
            caseViewModel = caseViewModel,
            initialRoute = tradeRouteToShow,
            onClose = { activeTradeRoute = null }
        )
    }

    if (!originalIservMode && showBackupOverlay) {
        BackupOverlay(
            caseViewModel = caseViewModel,
            prefsManager = prefsManager,
            onClose = {
                showBackupOverlay = false
                backupReminderRefreshTick++
            }
        )
    }

    if (showSettingsSheet) {
        val effectiveLessons = remember(weeklyLessons) {
            weeklyLessons.ifEmpty { prefsManager.getCachedWeeklyLessons() }
        }
        val alarmPreview = remember(effectiveLessons, alarmLeadMinutes, wednesdayAbConfig, holidays) {
            PlanParser.calculateNextWakeAlarm(
                lessons = effectiveLessons,
                leadMinutes = alarmLeadMinutes,
                wednesdayAbConfig = wednesdayAbConfig,
                holidays = holidays
            )
        }
        val breakPreview = remember(effectiveLessons, nextBreakPlan, wednesdayAbConfig, holidays) {
            nextBreakPlan ?: PlanParser.calculateNextBreakNotification(
                lessons = effectiveLessons,
                wednesdayAbConfig = wednesdayAbConfig,
                holidays = holidays
            )
        }
        val bgSyncLabel = remember(
            prefsManager.lastBackgroundSyncMillis,
            prefsManager.lastBackgroundSyncStatus
        ) {
            val status = prefsManager.lastBackgroundSyncStatus
            val ts = prefsManager.lastBackgroundSyncMillis
            if (ts <= 0L || status.isBlank()) {
                "Noch nicht gelaufen"
            } else {
                val timeStr = java.time.Instant.ofEpochMilli(ts)
                    .atZone(java.time.ZoneId.systemDefault())
                    .toLocalTime()
                    .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
                "$timeStr Uhr · $status"
            }
        }

        LaunchedEffect(redditMemesEnabled, memeSubreddits, redditWordFilterEnabled) {
            feedState.updateFeedConfig(
                scope = scope,
                enableRedditMemes = redditMemesEnabled,
                subreddits = memeSubreddits,
                enableWordFilter = redditWordFilterEnabled
            )
        }

        SettingsSheet(
            isDebuggable = isDebuggable,
            debugUnlimitedMode = caseUiState.debugUnlimitedMode,
            debugForcedRarity = caseUiState.debugForcedRarity,
            debugSimulatedPartnerActive = caseUiState.simulatedPartnerData != null,
            caseReducedMotion = caseReducedMotion,
            caseSoundEnabled = caseSoundEnabled,
            caseSoundVolume = caseSoundVolume,
            darkMode = darkMode,
            hideNav = hideNav,
            autoNav = autoNav,
            originalIservMode = originalIservMode,
            redditMemesEnabled = redditMemesEnabled,
            redditWordFilterEnabled = redditWordFilterEnabled,
            memeSubreddits = memeSubreddits,
            courses = courses,
            wednesdayAbConfig = wednesdayAbConfig,
            holidays = holidays,
            alarmEnabled = alarmEnabled,
            alarmLeadMinutes = alarmLeadMinutes,
            eveningNoticeEnabled = eveningNoticeEnabled,
            eveningHour = eveningHour,
            alarmSyncState = alarmSyncState,
            alarmPreview = alarmPreview,
            breakNotificationsEnabled = breakNotificationsEnabled,
            nextBreakPlan = breakPreview,
            cachedLessonCount = effectiveLessons.size,
            exactAlarmsAllowed = SchoolAlarmScheduler.canScheduleExactAlarms(context),
            fullScreenAllowed = SchoolAlarmScheduler.canUseFullScreenIntent(context),
            batteryUnrestricted = SchoolAlarmScheduler.isIgnoringBatteryOptimizations(context),
            lastBgSyncLabel = bgSyncLabel,
            lastHistoryBackupEpochMs = lastHistoryBackupEpochMs,
            onExportHistory = {
                exportHistoryLauncher.launch("surfskin_verlauf_${java.time.LocalDate.now()}.json")
            },
            onImportHistory = {
                importHistoryLauncher.launch(arrayOf("application/json", "*/*"))
            },
            onDarkModeChange = {
                darkMode = it
                prefsManager.darkModeSkin = it
                triggerFilter(false)
            },
            onHideNavChange = {
                hideNav = it
                prefsManager.hideNavigation = it
                triggerFilter(false)
            },
            onAutoNavChange = {
                autoNav = it
                prefsManager.autoNavigateToPlan = it
            },
            onOriginalIservModeChange = { enabled ->
                originalIservMode = enabled
                prefsManager.originalIservMode = enabled
                if (enabled) {
                    showSettingsSheet = false
                    webView?.reload()
                } else {
                    webView?.reload()
                }
            },
            onRedditMemesToggle = { enabled ->
                redditMemesEnabled = enabled
                prefsManager.redditMemesEnabled = enabled
            },
            onRedditWordFilterToggle = { enabled ->
                redditWordFilterEnabled = enabled
                prefsManager.redditWordFilterEnabled = enabled
            },
            onAddSubreddit = { raw ->
                val added = prefsManager.addMemeSubreddit(raw)
                if (added) {
                    memeSubreddits = prefsManager.memeSubreddits
                }
                added
            },
            onRemoveSubreddit = { sub ->
                prefsManager.removeMemeSubreddit(sub)
                memeSubreddits = prefsManager.memeSubreddits
            },
            onWednesdayAbConfigChange = { updated ->
                wednesdayAbConfig = updated
                prefsManager.wednesdayAbConfig = updated
                alarmSyncState = SchoolAlarmScheduler.syncAlarm(context, prefsManager, effectiveLessons)
                nextBreakPlan = SchoolAlarmScheduler.syncBreakReminder(context, prefsManager, effectiveLessons)
            },
            onHolidaysChange = { updated ->
                holidays = updated
                prefsManager.holidays = updated
                alarmSyncState = SchoolAlarmScheduler.syncAlarm(context, prefsManager, effectiveLessons)
                nextBreakPlan = SchoolAlarmScheduler.syncBreakReminder(context, prefsManager, effectiveLessons)
            },
            onResetHolidays = {
                prefsManager.resetHolidaysToDefault()
                holidays = prefsManager.holidays
                alarmSyncState = SchoolAlarmScheduler.syncAlarm(context, prefsManager, effectiveLessons)
                nextBreakPlan = SchoolAlarmScheduler.syncBreakReminder(context, prefsManager, effectiveLessons)
            },
            onAlarmToggle = { enable ->
                if (enable) {
                    val needsNotif = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) != PackageManager.PERMISSION_GRANTED
                    if (needsNotif) {
                        pendingNotificationTarget = "alarm"
                        notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        updateAlarmConfig(true, alarmLeadMinutes, eveningNoticeEnabled, eveningHour, null)
                    }
                    if (!SchoolAlarmScheduler.canScheduleExactAlarms(context)) {
                        exactAlarmLauncher.launch(
                            SchoolAlarmScheduler.buildExactAlarmSettingsIntent(context)
                        )
                    }
                } else {
                    updateAlarmConfig(false, alarmLeadMinutes, eveningNoticeEnabled, eveningHour, null)
                }
            },
            onAlarmLeadChange = { newLead ->
                updateAlarmConfig(alarmEnabled, newLead, eveningNoticeEnabled, eveningHour, null)
            },
            onEveningNoticeChange = { enabled, hour ->
                updateAlarmConfig(alarmEnabled, alarmLeadMinutes, enabled, hour, null)
            },
            onBreakToggle = { enable ->
                if (enable) {
                    val needsNotif = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) != PackageManager.PERMISSION_GRANTED
                    if (needsNotif) {
                        pendingNotificationTarget = "break"
                        notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        updateBreakConfig(true, null)
                    }
                    if (!SchoolAlarmScheduler.canScheduleExactAlarms(context)) {
                        exactAlarmLauncher.launch(
                            SchoolAlarmScheduler.buildExactAlarmSettingsIntent(context)
                        )
                    }
                } else {
                    updateBreakConfig(false, null)
                }
            },
            onRequestExactAlarmPermission = {
                exactAlarmLauncher.launch(
                    SchoolAlarmScheduler.buildExactAlarmSettingsIntent(context)
                )
            },
            onRequestFullScreenPermission = {
                try {
                    exactAlarmLauncher.launch(
                        SchoolAlarmScheduler.buildFullScreenIntentSettingsIntent(context)
                    )
                } catch (_: Exception) {
                }
            },
            onRequestBatteryUnrestricted = {
                try {
                    exactAlarmLauncher.launch(
                        SchoolAlarmScheduler.buildIgnoreBatteryOptimizationsIntent(context)
                    )
                } catch (_: Exception) {
                }
            },
            onTriggerBackgroundSync = {
                BackgroundSyncManager.enqueueImmediateSync(context)
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar("Hintergrund-Sync geplant (läuft per WorkManager)")
                }
            },
            onOpenSystemClock = { plan ->
                try {
                    context.startActivity(SchoolAlarmScheduler.buildSystemClockIntent(plan))
                } catch (_: Exception) {
                    scope.launch {
                        snackbarHostState.showSnackbar("Keine System-Uhren-App gefunden")
                    }
                }
            },
            onTestRingAlarm = {
                val ok = SchoolAlarmScheduler.scheduleTestAlarmInSeconds(
                    context = context,
                    seconds = 5,
                    lessons = effectiveLessons,
                    leadMinutes = alarmLeadMinutes
                )
                showSettingsSheet = false
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(
                        if (ok) "Test-Wecker klingelt in 5 Sekunden" else "Bitte zuerst exakte Alarme erlauben"
                    )
                }
            },
            onSendStatusNotificationNow = {
                if (!alarmEnabled) {
                    updateAlarmConfig(true, alarmLeadMinutes, true, eveningHour, null)
                }
                SchoolAlarmScheduler.postEveningConfirmationNotification(context, prefsManager)
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar("Abend-Bestätigung wurde als Benachrichtigung gesendet")
                }
            },
            onTestBreakNotification = {
                if (!breakNotificationsEnabled) {
                    updateBreakConfig(true, null)
                }
                val sample = breakPreview
                SchoolAlarmScheduler.postBreakNotification(
                    context = context,
                    prefsManager = prefsManager,
                    nextStart = sample?.nextStartTime ?: "09:45",
                    nextCourse = sample?.nextCourse ?: (courses.firstOrNull() ?: "E1"),
                    nextRoom = sample?.nextRoom ?: "2.11",
                    statusName = (sample?.nextStatus ?: LessonStatus.NORMAL).name,
                    cancelAtMillis = System.currentTimeMillis() + 30_000L
                )
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar("Test-Pausen-Info gesendet")
                }
            },
            onDebugUnlimitedModeChange = { enabled ->
                caseViewModel.setDebugUnlimitedMode(enabled)
            },
            onDebugForcedRarityChange = { rarity ->
                caseViewModel.setDebugForcedRarity(rarity)
            },
            onCaseReducedMotionChange = { reduced ->
                caseReducedMotion = reduced
                prefsManager.caseReducedMotion = reduced
            },
            onCaseSoundEnabledChange = { enabled ->
                caseSoundEnabled = enabled
                prefsManager.caseSoundEnabled = enabled
                if (!enabled) caseSoundEvents.stopAll()
            },
            onCaseSoundVolumeChange = { vol ->
                caseSoundVolume = vol
                prefsManager.caseSoundVolume = vol
            },
            onDebugResetTimer = {
                caseViewModel.resetDailyTimer()
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar("Täglicher Truhen-Timer zurückgesetzt")
                }
            },
            onDebugDeleteItems = {
                caseViewModel.deleteDebugItems()
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar("Debug-Items gelöscht")
                }
            },
            onDebugToggleSimulatedPartner = {
                val active = caseViewModel.toggleSimulatedPartner()
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(
                        if (active) "Simulierter Zweitspieler im Speicher aktiv"
                        else "Simulierter Zweitspieler beendet"
                    )
                }
            },
            onTestRecapWithSampleData = {
                val (sampleEntries, samplePeriod) = RecapCalculator.generateSampleHistory()
                val sampleStats = RecapCalculator.calculateRecapStats(
                    entries = sampleEntries,
                    period = samplePeriod,
                    today = java.time.LocalDate.now()
                )
                if (sampleStats != null) {
                    showSettingsSheet = false
                    activeRecapIsSample = true
                    activeRecapStats = sampleStats
                }
            },
            onDismiss = { showSettingsSheet = false },
            onReload = {
                showSettingsSheet = false
                triggerFilter(true)
            },
            onEditCourses = {
                showSettingsSheet = false
                onNavigateToSetup()
            }
        )
    }

    val currentRecapStats = activeRecapStats
    if (currentRecapStats != null) {
        RecapFullScreenOverlay(
            stats = currentRecapStats,
            availablePeriods = availableRecaps,
            isSampleMode = activeRecapIsSample,
            onSelectPeriod = { period ->
                if (!activeRecapIsSample) {
                    activeRecapStats = RecapCalculator.calculateRecapStats(
                        entries = historyEntries,
                        period = period,
                        today = java.time.LocalDate.now()
                    )
                }
            },
            onClose = {
                activeRecapStats = null
                activeRecapIsSample = false
            }
        )
    }
}

@Composable
private fun NativeWeeklyPlanView(
    lessons: List<Lesson>,
    isLoading: Boolean,
    planDate: String,
    cancelledCount: Int,
    courses: List<String>,
    wednesdayAbConfig: WednesdayAbConfig,
    holidays: List<HolidayPeriod>,
    availableRecaps: List<RecapPeriod>,
    animationsDisabled: Boolean,
    onOpenRecap: (RecapPeriod) -> Unit,
    onSwitchToWeb: () -> Unit,
    onJumpToPlan: () -> Unit,
    onEditCourses: () -> Unit,
    onClickWebButton: (String) -> Unit
) {
    val wednesdayDate = remember(planDate) {
        PlanParser.resolveWednesdayDateForPlan(planDate)
    }
    val wednesdayStatus = remember(wednesdayDate, holidays) {
        AbWeekCalendar.getDayStatus(wednesdayDate, holidays)
    }

    val availableDays = remember(lessons) {
        PlanParser.buildAvailableDays(lessons)
    }

    val preferredDay = remember(availableDays, planDate) {
        PlanParser.resolvePreferredDay(availableDays, planDate)
    }

    var hasUserPickedDay by remember { mutableStateOf(false) }
    var selectedDay by remember { mutableStateOf(preferredDay) }
    var daySlideDirection by remember { mutableIntStateOf(1) }

    LaunchedEffect(availableDays, preferredDay) {
        if (!hasUserPickedDay || selectedDay !in availableDays) {
            selectedDay = preferredDay
        }
    }

    val dayLessons = remember(lessons, selectedDay, availableDays, wednesdayDate, wednesdayAbConfig, holidays) {
        val raw = lessons.filter {
            it.day.equals(selectedDay, ignoreCase = true) ||
                it.day.startsWith(selectedDay, ignoreCase = true) ||
                availableDays.size == 1
        }
        val filtered = if (selectedDay.startsWith("Mittwoch", ignoreCase = true)) {
            PlanParser.applyWednesdayAbFilter(raw, wednesdayDate, wednesdayAbConfig, holidays)
        } else {
            raw
        }
        filtered.sortedBy { PlanParser.resolvePeriodTime(it.period).sortMinutes }
    }

    val dayStartSummary = remember(dayLessons) {
        PlanParser.summarizeDayStart(dayLessons)
    }
    val mergedDayBlocks = remember(dayLessons) {
        PlanParser.mergeConsecutiveLessonsForDisplay(dayLessons)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = AppSizes.maxContentWidth)
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md)
        ) {
            // Recap Callout Card (when monthly or school-year recap is available)
            if (availableRecaps.isNotEmpty()) {
                val latestRecap = availableRecaps.first()
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = AppSpacing.sm)
                        .clip(RoundedCornerShape(AppRadius.lg))
                        .clickable { onOpenRecap(latestRecap) },
                    shape = RoundedCornerShape(AppRadius.lg),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(AppSizes.borderThin, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(AppSizes.iconMedium)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Rückblick: ${latestRecap.label} ist da!",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = if (availableRecaps.size > 1) {
                                    "Tippen zum Ansehen · ${availableRecaps.size} Rückblicke verfügbar"
                                } else {
                                    "Tippen für deine persönliche Schul-Bilanz"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            // Weekday Selector Tabs (Equal width up to 5 days, scrollable if more)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(AppRadius.md),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(AppSizes.borderThin, MaterialTheme.colorScheme.outlineVariant)
            ) {
                val useEqualWidth = availableDays.size <= 5
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (useEqualWidth) Modifier else Modifier.horizontalScroll(rememberScrollState())
                        )
                        .padding(AppSpacing.xxs),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xxs)
                ) {
                    availableDays.forEach { day ->
                        val shortLabel = when (day) {
                            "Montag" -> "Mo"
                            "Dienstag" -> "Di"
                            "Mittwoch" -> "Mi"
                            "Donnerstag" -> "Do"
                            "Freitag" -> "Fr"
                            "Samstag" -> "Sa"
                            else -> day
                        }
                        val isSelected = selectedDay == day
                        val hasDayCancel = lessons.any {
                            it.day == day && it.status == LessonStatus.CANCELLED
                        }
                        Surface(
                            modifier = (if (useEqualWidth) Modifier.weight(1f) else Modifier.widthIn(min = 56.dp))
                                .clip(RoundedCornerShape(AppRadius.sm))
                                .clickable {
                                    val oldIdx = availableDays.indexOf(selectedDay)
                                    val newIdx = availableDays.indexOf(day)
                                    daySlideDirection = if (newIdx >= oldIdx) 1 else -1
                                    hasUserPickedDay = true
                                    selectedDay = day
                                }
                                .semantics {
                                    contentDescription = if (hasDayCancel) {
                                        "$day, enthält Ausfall"
                                    } else {
                                        day
                                    }
                                },
                            shape = RoundedCornerShape(AppRadius.sm),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                Color.Transparent
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(
                                    horizontal = AppSpacing.sm,
                                    vertical = AppSpacing.sm
                                ),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = shortLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                if (hasDayCancel) {
                                    Spacer(modifier = Modifier.width(AppSpacing.xxs))
                                    Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = if (isSelected) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            StatusCancelled
                                        },
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.sm))

            // Week Switchers Mirroring IServ Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { onClickWebButton("Diese Woche") },
                    shape = RoundedCornerShape(AppRadius.sm),
                    contentPadding = PaddingValues(horizontal = AppSpacing.md, vertical = 0.dp),
                    modifier = Modifier.height(AppSizes.compactButtonHeight)
                ) {
                    Text("Diese Woche", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = { onClickWebButton("Nächste Woche") },
                    shape = RoundedCornerShape(AppRadius.sm),
                    contentPadding = PaddingValues(horizontal = AppSpacing.md, vertical = 0.dp),
                    modifier = Modifier.height(AppSizes.compactButtonHeight)
                ) {
                    Text("Nächste Woche", style = MaterialTheme.typography.labelMedium)
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.sm))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(availableDays, selectedDay) {
                        var totalDragX = 0f
                        var handled = false
                        detectHorizontalDragGestures(
                            onDragStart = {
                                totalDragX = 0f
                                handled = false
                            },
                            onHorizontalDrag = { _, dragAmount ->
                                totalDragX += dragAmount
                                if (!handled && kotlin.math.abs(totalDragX) > 90f) {
                                    val curIdx = availableDays.indexOf(selectedDay)
                                    if (curIdx >= 0) {
                                        if (totalDragX < 0 && curIdx < availableDays.lastIndex) {
                                            daySlideDirection = 1
                                            hasUserPickedDay = true
                                            selectedDay = availableDays[curIdx + 1]
                                            handled = true
                                        } else if (totalDragX > 0 && curIdx > 0) {
                                            daySlideDirection = -1
                                            hasUserPickedDay = true
                                            selectedDay = availableDays[curIdx - 1]
                                            handled = true
                                        }
                                    }
                                }
                            }
                        )
                    }
            ) {
                AnimatedContent(
                    targetState = selectedDay,
                    transitionSpec = {
                        if (animationsDisabled) {
                            fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                        } else {
                            (slideInHorizontally(tween(220)) { w -> daySlideDirection * (w / 4) } + fadeIn(tween(200)))
                                .togetherWith(
                                    slideOutHorizontally(tween(180)) { w -> -daySlideDirection * (w / 4) } + fadeOut(tween(150))
                                )
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    label = "DaySlideTransition"
                ) { activeDay ->
                    val _unused = activeDay
                    when {
                        isLoading && lessons.isEmpty() -> {
                            AppSkeletonSchedule(modifier = Modifier.padding(top = AppSpacing.sm))
                        }
                        lessons.isEmpty() -> {
                            AppStateCard(
                                icon = Icons.AutoMirrored.Rounded.EventNote,
                                title = "Noch kein Stundenplan geladen",
                                subtitle = "Aktive Kurse: ${courses.joinToString(", ")}. Öffne in IServ den Punkt „Stundenplan“, damit deine Stunden automatisch extrahiert werden.",
                                actionLabel = "Stundenplan in IServ öffnen",
                                onAction = onJumpToPlan,
                                secondaryActionLabel = "Kurse bearbeiten",
                                onSecondaryAction = onEditCourses,
                                modifier = Modifier.padding(top = AppSpacing.md)
                            )
                        }
                        dayLessons.isEmpty() -> {
                            AppStateCard(
                                icon = Icons.Rounded.EventAvailable,
                                title = "Keine Stunden am $selectedDay",
                                subtitle = "Für deine ausgewählten Kurse stehen an diesem Wochentag keine Einträge im aktuellen Plan.",
                                actionLabel = "In IServ-Ansicht prüfen",
                                onAction = onSwitchToWeb,
                                modifier = Modifier.padding(top = AppSpacing.md)
                            )
                        }
                        else -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                                contentPadding = PaddingValues(bottom = AppSpacing.lg)
                            ) {
                                if (selectedDay.startsWith("Mittwoch", ignoreCase = true)) {
                                    item(key = "wednesday_ab_badge") {
                                        val badgeText = when (wednesdayStatus) {
                                            is DayWeekStatus.Holiday ->
                                                "Ferien (${wednesdayStatus.period.kind.label}) · kein regulärer Unterricht"
                                            is DayWeekStatus.SchoolWeek -> {
                                                val weekLabel = "Woche ${wednesdayStatus.weekType.name}"
                                                if (wednesdayAbConfig.enabled) {
                                                    val course = if (wednesdayStatus.weekType == SchoolWeekType.A) {
                                                        wednesdayAbConfig.weekACourse.ifBlank { "Kein Unterricht" }
                                                    } else {
                                                        wednesdayAbConfig.weekBCourse.ifBlank { "Kein Unterricht" }
                                                    }
                                                    "$weekLabel · 1./2. Std.: $course"
                                                } else {
                                                    "$weekLabel (A/B-Filter in Einstellungen konfigurierbar)"
                                                }
                                            }
                                        }
                                        Surface(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(AppRadius.md),
                                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                                        ) {
                                            Text(
                                                text = badgeText,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs)
                                            )
                                        }
                                    }
                                }
                                if (dayStartSummary != null) {
                                    item(key = "day_start_summary") {
                                        DayStartSummaryCard(
                                            day = selectedDay,
                                            summary = dayStartSummary
                                        )
                                    }
                                }
                                items(mergedDayBlocks.size) { index ->
                                    NativeLessonCard(
                                        block = mergedDayBlocks[index],
                                        index = index,
                                        animationsDisabled = animationsDisabled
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

@Composable
private fun DayStartSummaryCard(
    day: String,
    summary: PlanParser.SchoolStartSummary
) {
    val accent = when {
        summary.allCancelled -> StatusCancelled
        summary.isDelayed -> MaterialTheme.colorScheme.primary
        else -> StatusNormal
    }
    val icon = when {
        summary.allCancelled -> Icons.Rounded.EventBusy
        else -> Icons.Rounded.Schedule
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppRadius.md),
        color = accent.copy(alpha = if (summary.isDelayed || summary.allCancelled) 0.12f else 0.08f),
        border = BorderStroke(
            width = if (summary.isDelayed || summary.allCancelled) AppSizes.borderAccent else AppSizes.borderThin,
            color = accent.copy(alpha = if (summary.isDelayed || summary.allCancelled) 0.55f else 0.35f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(AppSizes.iconMedium)
            )
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        summary.allCancelled -> "$day: Kein Unterricht (alles entfällt)"
                        summary.isDelayed -> "Späterer Beginn: ab ${summary.startTime} Uhr (${summary.firstCourse})"
                        else -> "Schulbeginn: ab ${summary.startTime} Uhr (${summary.firstCourse})"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = accent
                )
                if (summary.isDelayed) {
                    Text(
                        text = "Erste Stunde entfällt – Anwesenheit erst ab ${summary.startTime} Uhr nötig.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun formatLeadTimeLabel(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h} Std."
        else -> "$m Min."
    }
}

@Composable
private fun NativeLessonCard(
    block: PlanParser.MergedLessonBlock,
    index: Int = 0,
    animationsDisabled: Boolean = false
) {
    val lesson = block.lesson
    val reveal = remember(lesson, index, animationsDisabled) {
        Animatable(if (animationsDisabled) 1f else 0f)
    }
    LaunchedEffect(lesson, index, animationsDisabled) {
        if (animationsDisabled) {
            reveal.snapTo(1f)
        } else {
            reveal.snapTo(0f)
            reveal.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 150,
                    delayMillis = (index * 20).coerceAtMost(90)
                )
            )
        }
    }
    val isCancelled = lesson.status == LessonStatus.CANCELLED
    val isSubst = lesson.status == LessonStatus.SUBSTITUTION
    val isEva = lesson.status == LessonStatus.EVA
    val isRoom = lesson.status == LessonStatus.ROOM_CHANGE || lesson.status == LessonStatus.SHIFTED

    val bg = when {
        isCancelled -> StatusCancelled.copy(alpha = 0.10f)
        isSubst -> StatusSubstitution.copy(alpha = 0.10f)
        isEva -> StatusEva.copy(alpha = 0.10f)
        isRoom -> StatusRoomChange.copy(alpha = 0.10f)
        else -> MaterialTheme.colorScheme.surface
    }

    val accent = when {
        isCancelled -> StatusCancelled
        isSubst -> StatusSubstitution
        isEva -> StatusEva
        isRoom -> StatusRoomChange
        else -> StatusNormal
    }

    val borderColor = if (lesson.status == LessonStatus.NORMAL) {
        MaterialTheme.colorScheme.outlineVariant
    } else {
        accent.copy(alpha = 0.55f)
    }

    val cleanedRoom = remember(lesson.room) {
        lesson.room.replace("(???)", "").replace("???", "").trim()
    }
    val cleanedInfo = remember(lesson) {
        if (PlanParser.isRedundantLessonInfo(lesson)) {
            ""
        } else {
            lesson.info.replace("(???)", "")
                .replace(Regex("\\s{2,}"), " ")
                .trim()
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(reveal.value)
            .graphicsLayer {
                translationY = (1f - reveal.value) * 14f
            },
        shape = RoundedCornerShape(AppRadius.md),
        color = bg,
        border = BorderStroke(
            width = if (isCancelled) AppSizes.borderAccent else AppSizes.borderThin,
            color = borderColor
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val slots = remember(block) {
                block.slots.ifEmpty {
                    listOf(
                        PlanParser.PeriodTimeInfo(
                            startTime = block.startTime,
                            endTime = block.endTime,
                            periodLabel = block.periodLabel,
                            sortMinutes = block.sortMinutes
                        )
                    )
                }
            }
            Column(
                modifier = Modifier.width(78.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                slots.forEachIndexed { slotIdx, slot ->
                    if (slotIdx > 0) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(10.dp)
                                .background(accent.copy(alpha = 0.65f))
                        )
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(AppRadius.sm),
                        color = accent.copy(alpha = 0.14f)
                    ) {
                        Column(
                            modifier = Modifier.padding(
                                horizontal = AppSpacing.xs,
                                vertical = AppSpacing.sm
                            ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            if (slot.startTime.isNotBlank()) {
                                Text(
                                    text = slot.startTime,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    textDecoration = if (isCancelled) TextDecoration.LineThrough else TextDecoration.None,
                                    color = accent,
                                    maxLines = 1
                                )
                                if (slot.endTime.isNotBlank()) {
                                    Text(
                                        text = "bis ${slot.endTime}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                if (slot.periodLabel.isNotBlank()) {
                                    Text(
                                        text = slot.periodLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = accent.copy(alpha = 0.9f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            } else {
                                Text(
                                    text = slot.periodLabel.ifBlank { lesson.period.ifBlank { "-" } },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = accent,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(AppSpacing.md))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    Text(
                        text = lesson.course.ifBlank { "Kurs" },
                        style = MaterialTheme.typography.titleMedium,
                        textDecoration = if (isCancelled) TextDecoration.LineThrough else TextDecoration.None,
                        color = if (isCancelled) StatusCancelled else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (cleanedRoom.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Room,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = cleanedRoom,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (cleanedInfo.isNotBlank()) {
                    Text(
                        text = cleanedInfo,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (lesson.status != LessonStatus.NORMAL) {
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                val (label, icon) = when (lesson.status) {
                    LessonStatus.CANCELLED -> "Ausfall" to Icons.Rounded.Cancel
                    LessonStatus.SUBSTITUTION -> "Vertretung" to Icons.Rounded.SwapHoriz
                    LessonStatus.EVA -> "EVA" to Icons.AutoMirrored.Rounded.Assignment
                    LessonStatus.ROOM_CHANGE -> "Raum" to Icons.Rounded.MeetingRoom
                    LessonStatus.SHIFTED -> "Verlegt" to Icons.Rounded.Schedule
                    else -> "" to null
                }
                AppStatusPill(
                    label = label,
                    color = accent,
                    icon = icon,
                    filled = isCancelled
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SettingsSheet(
    isDebuggable: Boolean,
    debugUnlimitedMode: Boolean,
    debugForcedRarity: Rarity?,
    debugSimulatedPartnerActive: Boolean,
    caseReducedMotion: Boolean,
    caseSoundEnabled: Boolean,
    caseSoundVolume: Float,
    darkMode: Boolean,
    hideNav: Boolean,
    autoNav: Boolean,
    originalIservMode: Boolean,
    redditMemesEnabled: Boolean,
    redditWordFilterEnabled: Boolean,
    memeSubreddits: List<String>,
    courses: List<String>,
    wednesdayAbConfig: WednesdayAbConfig,
    holidays: List<HolidayPeriod>,
    alarmEnabled: Boolean,
    alarmLeadMinutes: Int,
    eveningNoticeEnabled: Boolean,
    eveningHour: Int,
    alarmSyncState: SchoolAlarmScheduler.AlarmSyncState,
    alarmPreview: PlanParser.WakeAlarmPlan?,
    breakNotificationsEnabled: Boolean,
    nextBreakPlan: PlanParser.BreakReminderPlan?,
    cachedLessonCount: Int,
    exactAlarmsAllowed: Boolean,
    fullScreenAllowed: Boolean,
    batteryUnrestricted: Boolean,
    lastBgSyncLabel: String,
    lastHistoryBackupEpochMs: Long,
    onExportHistory: () -> Unit,
    onImportHistory: () -> Unit,
    onDarkModeChange: (Boolean) -> Unit,
    onHideNavChange: (Boolean) -> Unit,
    onAutoNavChange: (Boolean) -> Unit,
    onOriginalIservModeChange: (Boolean) -> Unit,
    onRedditMemesToggle: (Boolean) -> Unit,
    onRedditWordFilterToggle: (Boolean) -> Unit,
    onAddSubreddit: (String) -> Boolean,
    onRemoveSubreddit: (String) -> Unit,
    onWednesdayAbConfigChange: (WednesdayAbConfig) -> Unit,
    onHolidaysChange: (List<HolidayPeriod>) -> Unit,
    onResetHolidays: () -> Unit,
    onAlarmToggle: (Boolean) -> Unit,
    onAlarmLeadChange: (Int) -> Unit,
    onEveningNoticeChange: (Boolean, Int) -> Unit,
    onBreakToggle: (Boolean) -> Unit,
    onRequestExactAlarmPermission: () -> Unit,
    onRequestFullScreenPermission: () -> Unit,
    onRequestBatteryUnrestricted: () -> Unit,
    onTriggerBackgroundSync: () -> Unit,
    onOpenSystemClock: (PlanParser.WakeAlarmPlan) -> Unit,
    onTestRingAlarm: () -> Unit,
    onSendStatusNotificationNow: () -> Unit,
    onTestBreakNotification: () -> Unit,
    onDebugUnlimitedModeChange: (Boolean) -> Unit,
    onDebugForcedRarityChange: (Rarity?) -> Unit,
    onCaseReducedMotionChange: (Boolean) -> Unit,
    onCaseSoundEnabledChange: (Boolean) -> Unit,
    onCaseSoundVolumeChange: (Float) -> Unit,
    onDebugResetTimer: () -> Unit,
    onDebugDeleteItems: () -> Unit,
    onDebugToggleSimulatedPartner: () -> Unit,
    onTestRecapWithSampleData: () -> Unit,
    onDismiss: () -> Unit,
    onReload: () -> Unit,
    onEditCourses: () -> Unit
) {
    var inDebugMenu by remember { mutableStateOf(false) }
    var inHolidayMenu by remember { mutableStateOf(false) }
    val todayStatus = remember(holidays) {
        AbWeekCalendar.getDayStatus(java.time.LocalDate.now(), holidays)
    }
    val todayStatusLabel = when (todayStatus) {
        is DayWeekStatus.Holiday -> "Ferien: ${todayStatus.period.kind.label}"
        is DayWeekStatus.SchoolWeek -> "Aktuell: ${todayStatus.weekType.name}-Woche"
    }
    val activeAlarmPlan = when (alarmSyncState) {
        is SchoolAlarmScheduler.AlarmSyncState.Scheduled -> alarmSyncState.plan
        is SchoolAlarmScheduler.AlarmSyncState.NeedsExactAlarmPermission -> alarmSyncState.plan
        else -> alarmPreview
    }
    val needsAlarmPerm = alarmSyncState is SchoolAlarmScheduler.AlarmSyncState.NeedsExactAlarmPermission
    val verifiedInSystem = (alarmSyncState as? SchoolAlarmScheduler.AlarmSyncState.Scheduled)?.verifiedInSystem == true

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = AppRadius.xl, topEnd = AppRadius.xl),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = AppSizes.maxContentWidth)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = AppSpacing.xxl)
                    .padding(bottom = AppSpacing.xxl)
            ) {
                if (!inDebugMenu && !inHolidayMenu) {
                    // ── Main Settings Header ──
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
                    ) {
                        Surface(
                            modifier = Modifier.size(40.dp),
                            shape = RoundedCornerShape(AppRadius.md),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(AppSizes.iconMedium)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Einstellungen",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "Darstellung, Wecker & Pausen anpassen",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.lg))

                    OutlinedButton(
                        onClick = onEditCourses,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(AppSizes.buttonHeight),
                        shape = RoundedCornerShape(AppRadius.md)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(AppSizes.iconMedium)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                        Text(
                            text = "Meine Kurse verwalten (${courses.size})",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.lg))

                    Text(
                        text = "DARSTELLUNG & NAVIGATION",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.xs))

                    AppSettingsToggleRow(
                        icon = Icons.Rounded.DarkMode,
                        title = "Dark Mode Skin",
                        subtitle = "Dunkler Hintergrund für die IServ-Website",
                        checked = darkMode,
                        onCheckedChange = onDarkModeChange
                    )

                    AppSettingsToggleRow(
                        icon = Icons.AutoMirrored.Rounded.DirectionsRun,
                        title = "Automatisch zum Stundenplan",
                        subtitle = "Nach dem Login direkt zum Plan springen",
                        checked = autoNav,
                        onCheckedChange = onAutoNavChange
                    )

                    Spacer(modifier = Modifier.height(AppSpacing.md))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(AppSpacing.md))

                    Text(
                        text = "WECKER & ERINNERUNGEN",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.xs))

                    // School Alarm Toggle
                    val alarmSubtitle = when {
                        alarmEnabled && needsAlarmPerm -> "Berechtigung für exakte Alarme erforderlich"
                        alarmEnabled && activeAlarmPlan != null ->
                            "${activeAlarmPlan.dayName}, ${activeAlarmPlan.wakeTimeText} Uhr (${formatLeadTimeLabel(alarmLeadMinutes)} vor ${activeAlarmPlan.firstCourse} ${activeAlarmPlan.schoolStartTime})"
                        alarmEnabled -> "Aktiv · kein anstehender Unterricht gefunden"
                        activeAlarmPlan != null ->
                            "Mit ${formatLeadTimeLabel(alarmLeadMinutes)} Vorlauf: ${activeAlarmPlan.dayName} ${activeAlarmPlan.wakeTimeText} Uhr"
                        else -> "Weckt automatisch passend zum Schulbeginn"
                    }
                    AppSettingsToggleRow(
                        icon = if (alarmEnabled) Icons.Rounded.Alarm else Icons.Rounded.AlarmOff,
                        title = "Schul-Wecker",
                        subtitle = alarmSubtitle,
                        checked = alarmEnabled,
                        onCheckedChange = onAlarmToggle
                    )

                    if (alarmEnabled && verifiedInSystem) {
                        Row(
                            modifier = Modifier.padding(start = 34.dp, bottom = AppSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            AppStatusPill(
                                label = "Im System aktiv",
                                color = StatusNormal,
                                icon = Icons.Rounded.Verified
                            )
                        }
                    }

                    if (alarmEnabled && needsAlarmPerm) {
                        OutlinedButton(
                            onClick = onRequestExactAlarmPermission,
                            shape = RoundedCornerShape(AppRadius.sm),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = AppSpacing.xs)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                modifier = Modifier.size(AppSizes.iconSmall)
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                            Text("Exakte Alarme in Android erlauben")
                        }
                    }

                    // Lead Time Controls (shown neatly when alarm is enabled or configuring)
                    AnimatedVisibility(
                        visible = alarmEnabled,
                        enter = expandVertically(tween(AppAnim.fastMs)) + fadeIn(tween(AppAnim.fastMs)),
                        exit = shrinkVertically(tween(AppAnim.fastMs)) + fadeOut(tween(AppAnim.fastMs))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = AppSpacing.xs)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Vorlauf vor Schulbeginn",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = "${formatLeadTimeLabel(alarmLeadMinutes)} ($alarmLeadMinutes Min.)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(modifier = Modifier.height(AppSpacing.xs))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf(45 to "45m", 60 to "1 Std.", 90 to "1,5 Std.", 120 to "2 Std.").forEach { (mins, label) ->
                                    FilterChip(
                                        selected = alarmLeadMinutes == mins,
                                        onClick = { onAlarmLeadChange(mins) },
                                        shape = RoundedCornerShape(AppRadius.sm),
                                        label = { Text(label, style = MaterialTheme.typography.labelMedium) }
                                    )
                                }
                                FilledTonalIconButton(
                                    onClick = { onAlarmLeadChange((alarmLeadMinutes - 5).coerceAtLeast(10)) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Remove,
                                        contentDescription = "5 Minuten weniger Vorlauf",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                FilledTonalIconButton(
                                    onClick = { onAlarmLeadChange((alarmLeadMinutes + 5).coerceAtMost(240)) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "5 Minuten mehr Vorlauf",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(AppSpacing.sm))

                            AppSettingsToggleRow(
                                icon = Icons.Rounded.MarkEmailRead,
                                title = "Abend-Bestätigung (${String.format("%02d:00", eveningHour)} Uhr)",
                                subtitle = "Benachrichtigt abends mit Weckzeit & Schulbeginn",
                                checked = eveningNoticeEnabled,
                                onCheckedChange = { onEveningNoticeChange(it, eveningHour) }
                            )

                            if (eveningNoticeEnabled) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                                ) {
                                    listOf(20, 21, 22, 23).forEach { hr ->
                                        FilterChip(
                                            selected = eveningHour == hr,
                                            onClick = { onEveningNoticeChange(true, hr) },
                                            shape = RoundedCornerShape(AppRadius.sm),
                                            label = { Text("${hr}:00", style = MaterialTheme.typography.labelMedium) }
                                        )
                                    }
                                }
                            }

                            if (activeAlarmPlan != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(
                                        onClick = { onOpenSystemClock(activeAlarmPlan) },
                                        contentPadding = PaddingValues(horizontal = AppSpacing.sm, vertical = 0.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                            contentDescription = null,
                                            modifier = Modifier.size(AppSizes.iconSmall)
                                        )
                                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                                        Text("In System-Uhr anlegen", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }

                    // Break Reminder Toggle
                    val breakSubtitle = when {
                        breakNotificationsEnabled && nextBreakPlan != null -> {
                            val roomText = if (nextBreakPlan.nextRoom.isNotBlank()) " · Raum ${nextBreakPlan.nextRoom}" else ""
                            "Nächste (${nextBreakPlan.dayName} ${nextBreakPlan.notifyTimeText}): ${nextBreakPlan.nextCourse}$roomText"
                        }
                        breakNotificationsEnabled -> "Aktiv · zeigt in Pausen Fach & Raum (löscht nach 5m)"
                        else -> "In Pausen nächstes Fach & Raum melden (nur nach vorheriger Stunde)"
                    }
                    AppSettingsToggleRow(
                        icon = if (breakNotificationsEnabled) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
                        title = "Pausen-Erinnerung",
                        subtitle = breakSubtitle,
                        checked = breakNotificationsEnabled,
                        onCheckedChange = onBreakToggle
                    )

                    if (alarmEnabled || breakNotificationsEnabled) {
                        val allBgReady = exactAlarmsAllowed && batteryUnrestricted && (!alarmEnabled || fullScreenAllowed)
                        if (allBgReady) {
                            Row(
                                modifier = Modifier.padding(start = 34.dp, top = AppSpacing.xs),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AppStatusPill(
                                    label = "Hintergrund & Sperrbildschirm bereit",
                                    color = StatusNormal,
                                    icon = Icons.Rounded.Verified
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.height(AppSpacing.xs))
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(AppRadius.md),
                                color = StatusSubstitution.copy(alpha = 0.10f),
                                border = BorderStroke(AppSizes.borderThin, StatusSubstitution.copy(alpha = 0.45f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(AppSpacing.md),
                                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                                ) {
                                    Text(
                                        text = "Für zuverlässigen Betrieb im gesperrten Zustand:",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = StatusSubstitution
                                    )
                                    if (!exactAlarmsAllowed) {
                                        OutlinedButton(
                                            onClick = onRequestExactAlarmPermission,
                                            shape = RoundedCornerShape(AppRadius.sm),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("Exakte Alarme erlauben")
                                        }
                                    }
                                    if (alarmEnabled && !fullScreenAllowed) {
                                        OutlinedButton(
                                            onClick = onRequestFullScreenPermission,
                                            shape = RoundedCornerShape(AppRadius.sm),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("Vollbild-Wecker über Sperrbildschirm erlauben")
                                        }
                                    }
                                    if (!batteryUnrestricted) {
                                        OutlinedButton(
                                            onClick = onRequestBatteryUnrestricted,
                                            shape = RoundedCornerShape(AppRadius.sm),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("Akku-Optimierung deaktivieren (Uneingeschränkt)")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.md))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(AppSpacing.lg))

                    Text(
                        text = "MITTWOCH A/B-WOCHE (1./2. STD.)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.xs))

                    AppSettingsToggleRow(
                        icon = Icons.Rounded.EventRepeat,
                        title = "Mittwoch A/B-Filter",
                        subtitle = "Ordnet 1./2. Std. am Mittwoch der A- oder B-Woche zu",
                        checked = wednesdayAbConfig.enabled,
                        onCheckedChange = { enabled ->
                            onWednesdayAbConfigChange(wednesdayAbConfig.copy(enabled = enabled))
                        }
                    )

                    AppSettingsToggleRow(
                        icon = Icons.Rounded.Animation,
                        title = "Reduzierte Truhen-Animation",
                        subtitle = "Zeigt beim Öffnen einer Truhe eine kurze Ansicht ohne Roulette/Partikel",
                        checked = caseReducedMotion,
                        onCheckedChange = onCaseReducedMotionChange
                    )

                    AppSettingsToggleRow(
                        icon = Icons.Rounded.VolumeUp,
                        title = "Truhen-Sounds",
                        subtitle = "Spielt Soundeffekte beim Öffnen, Roulette und Inventar",
                        checked = caseSoundEnabled,
                        onCheckedChange = onCaseSoundEnabledChange
                    )

                    AnimatedVisibility(visible = caseSoundEnabled) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Sound-Lautstärke",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${(caseSoundVolume * 100).toInt()} %",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            Slider(
                                value = caseSoundVolume,
                                onValueChange = onCaseSoundVolumeChange,
                                valueRange = 0f..1f
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = wednesdayAbConfig.enabled,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = AppSpacing.xs),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                        ) {
                            val courseOptions = listOf("") + courses
                            Text(
                                text = "A-Woche (1./2. Std.)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                            ) {
                                courseOptions.forEach { option ->
                                    val label = option.ifBlank { "Kein Unterricht" }
                                    FilterChip(
                                        selected = wednesdayAbConfig.weekACourse == option,
                                        onClick = {
                                            onWednesdayAbConfigChange(wednesdayAbConfig.copy(weekACourse = option))
                                        },
                                        label = { Text(label) }
                                    )
                                }
                            }

                            Text(
                                text = "B-Woche (1./2. Std.)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                            ) {
                                courseOptions.forEach { option ->
                                    val label = option.ifBlank { "Kein Unterricht" }
                                    FilterChip(
                                        selected = wednesdayAbConfig.weekBCourse == option,
                                        onClick = {
                                            onWednesdayAbConfigChange(wednesdayAbConfig.copy(weekBCourse = option))
                                        },
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.xs))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(AppRadius.sm))
                            .clickable { inHolidayMenu = true }
                            .padding(vertical = AppSpacing.sm, horizontal = AppSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarMonth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(AppSizes.iconMedium)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.md))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Ferien & A/B-Kalender",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "$todayStatusLabel · Ferien pro Schuljahr verwalten",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.md))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(AppSpacing.lg))

                    Text(
                        text = "SICHERUNG",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.xs))
                    val lastBackupText = remember(lastHistoryBackupEpochMs) {
                        if (lastHistoryBackupEpochMs <= 0L) {
                            "Noch nie"
                        } else {
                            java.time.Instant.ofEpochMilli(lastHistoryBackupEpochMs)
                                .atZone(java.time.ZoneId.systemDefault())
                                .toLocalDateTime()
                                .format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm")) + " Uhr"
                        }
                    }
                    Text(
                        text = "Zuletzt gesichert: $lastBackupText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.sm))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        OutlinedButton(
                            onClick = onExportHistory,
                            modifier = Modifier
                                .weight(1f)
                                .height(AppSizes.buttonHeight),
                            shape = RoundedCornerShape(AppRadius.md)
                        ) {
                            Text("Verlauf sichern", style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onImportHistory,
                            modifier = Modifier
                                .weight(1f)
                                .height(AppSizes.buttonHeight),
                            shape = RoundedCornerShape(AppRadius.md)
                        ) {
                            Text("Verlauf wiederherstellen", style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.lg))

                    Button(
                        onClick = onReload,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(AppSizes.buttonHeight),
                        shape = RoundedCornerShape(AppRadius.md)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(AppSizes.iconMedium)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                        Text(
                            text = "Neu filtern & anwenden",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.md))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    Spacer(modifier = Modifier.height(AppSpacing.xs))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(AppRadius.sm))
                            .clickable { inDebugMenu = true }
                            .padding(vertical = AppSpacing.sm, horizontal = AppSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BugReport,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(AppSizes.iconMedium)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.md))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Developer Options",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Feed-Quellen, Test-Wecker & Diagnose",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else if (inHolidayMenu) {
                    // ── Holiday & A/B Calendar Management ──
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { inHolidayMenu = false }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Zurück zu den Einstellungen"
                            )
                        }
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        Surface(
                            modifier = Modifier.size(36.dp),
                            shape = RoundedCornerShape(AppRadius.sm),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.CalendarMonth,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(AppSizes.iconMedium)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(AppSpacing.md))
                        Column {
                            Text(
                                text = "Ferien & A/B-Kalender",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "Nach jeder Ferienzeit startet A-Woche neu",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.md))

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(AppRadius.md),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                    ) {
                        Column(modifier = Modifier.padding(AppSpacing.md)) {
                            Text(
                                text = todayStatusLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            if (todayStatus is DayWeekStatus.Holiday) {
                                val nextStart = AbWeekCalendar.firstSchoolDayAfter(todayStatus.period, holidays)
                                Text(
                                    text = "Nächster Unterricht (A-Woche): $nextStart",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.lg))

                    var schoolYearInput by remember { mutableStateOf("2027/28") }
                    var selectedKind by remember { mutableStateOf(HolidayKind.HERBST) }
                    var startInput by remember { mutableStateOf("") }
                    var endInput by remember { mutableStateOf("") }
                    var holidayError by remember { mutableStateOf<String?>(null) }

                    Text(
                        text = "FERIENZEIT HINZUFÜGEN",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.xs))

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        HolidayKind.entries.forEach { kind ->
                            FilterChip(
                                selected = selectedKind == kind,
                                onClick = { selectedKind = kind },
                                label = { Text(kind.label) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.xs))

                    OutlinedTextField(
                        value = schoolYearInput,
                        onValueChange = { schoolYearInput = it },
                        label = { Text("Schuljahr (z.B. 2027/28)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(AppSpacing.xs))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        OutlinedTextField(
                            value = startInput,
                            onValueChange = {
                                startInput = it
                                holidayError = null
                            },
                            label = { Text("Start (JJJJ-MM-TT)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = endInput,
                            onValueChange = {
                                endInput = it
                                holidayError = null
                            },
                            label = { Text("Ende (JJJJ-MM-TT)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (holidayError != null) {
                        Text(
                            text = holidayError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = AppSpacing.xxs)
                        )
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.sm))

                    Button(
                        onClick = {
                            try {
                                val start = java.time.LocalDate.parse(startInput.trim())
                                val end = java.time.LocalDate.parse(endInput.trim())
                                val sy = schoolYearInput.trim()
                                if (sy.isEmpty()) {
                                    holidayError = "Bitte Schuljahr angeben"
                                } else if (end.isBefore(start)) {
                                    holidayError = "Enddatum darf nicht vor Startdatum liegen"
                                } else {
                                    val updated = (holidays + HolidayPeriod(sy, selectedKind, start, end))
                                        .sortedBy { it.start }
                                    onHolidaysChange(updated)
                                    startInput = ""
                                    endInput = ""
                                    holidayError = null
                                }
                            } catch (_: Exception) {
                                holidayError = "Ungültiges Datum (Format: JJJJ-MM-TT)"
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(AppRadius.md)
                    ) {
                        Text("Ferienzeit speichern")
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.lg))

                    val grouped = holidays.groupBy { it.schoolYear }
                    grouped.forEach { (sy, list) ->
                        Text(
                            text = "SCHULJAHR $sy",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = AppSpacing.xs)
                        )
                        list.forEach { period ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = AppSpacing.xxs),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = period.kind.label,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        text = "${period.start} bis ${period.end}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        onHolidaysChange(holidays.filterNot { it == period })
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "${period.kind.label} entfernen"
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.md))

                    OutlinedButton(
                        onClick = onResetHolidays,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(AppRadius.md)
                    ) {
                        Text("Standard-Ferien wiederherstellen")
                    }
                } else {
                    // ── Separate Debug Menu ──
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { inDebugMenu = false }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Zurück zu den Einstellungen"
                            )
                        }
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        Surface(
                            modifier = Modifier.size(36.dp),
                            shape = RoundedCornerShape(AppRadius.sm),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.BugReport,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(AppSizes.iconMedium)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(AppSpacing.md))
                        Column {
                            Text(
                                text = "Developer Options",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "Feed-Optionen, Wecker-Tests & Systemstatus",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.lg))

                    Text(
                        text = "ISERV-ANSICHT",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.xs))

                    AppSettingsToggleRow(
                        icon = Icons.Rounded.Language,
                        title = "Original IServ (ohne Skin)",
                        subtitle = "Blendet das Redesign aus und zeigt normales IServ (alle Daten bleiben erhalten)",
                        checked = originalIservMode,
                        onCheckedChange = onOriginalIservModeChange
                    )

                    Spacer(modifier = Modifier.height(AppSpacing.md))

                    Text(
                        text = "FEED & REDDIT MEMES",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.xs))

                    AppSettingsToggleRow(
                        icon = Icons.Rounded.DynamicFeed,
                        title = "Reddit-Memes im Feed",
                        subtitle = "Mischt Bilder aus deinen Subreddits in den Wikipedia-Feed",
                        checked = redditMemesEnabled,
                        onCheckedChange = onRedditMemesToggle
                    )

                    AppSettingsToggleRow(
                        icon = Icons.Rounded.FilterAlt,
                        title = "Wortfilter für Meme-Titel",
                        subtitle = "Filtert Kraftausdrücke im Titel (NSFW bleibt immer blockiert)",
                        checked = redditWordFilterEnabled,
                        onCheckedChange = onRedditWordFilterToggle
                    )

                    Spacer(modifier = Modifier.height(AppSpacing.xs))

                    var subredditInput by remember { mutableStateOf("") }
                    var subredditError by remember { mutableStateOf(false) }

                    val submitSubreddit = {
                        if (onAddSubreddit(subredditInput)) {
                            subredditInput = ""
                            subredditError = false
                        } else if (subredditInput.isNotBlank()) {
                            subredditError = true
                        }
                    }

                    if (memeSubreddits.isNotEmpty()) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            memeSubreddits.forEach { sub ->
                                InputChip(
                                    selected = redditMemesEnabled,
                                    onClick = { onRemoveSubreddit(sub) },
                                    label = { Text("r/$sub") },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "r/$sub entfernen",
                                            modifier = Modifier.size(AppSizes.iconSmall)
                                        )
                                    }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(AppSpacing.xs))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        OutlinedTextField(
                            value = subredditInput,
                            onValueChange = {
                                subredditInput = it
                                subredditError = false
                            },
                            placeholder = { Text("Subreddit (z.B. dankmemes)") },
                            singleLine = true,
                            isError = subredditError,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submitSubreddit() }),
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalIconButton(onClick = submitSubreddit) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Subreddit hinzufügen"
                            )
                        }
                    }
                    if (subredditError) {
                        Text(
                            text = "Ungültiger oder bereits vorhandener Subreddit-Name",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = AppSpacing.xxs)
                        )
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.lg))

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(AppRadius.md),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(AppSizes.borderThin, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(AppSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            Text(
                                text = "LIVE-DIAGNOSE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            DebugStatRow(
                                label = "Exakte Alarme erlaubt",
                                value = if (exactAlarmsAllowed) "Ja" else "Nein"
                            )
                            DebugStatRow(
                                label = "Sperrbildschirm-Vollbild",
                                value = if (fullScreenAllowed) "Ja" else "Nein"
                            )
                            DebugStatRow(
                                label = "Akku uneingeschränkt",
                                value = if (batteryUnrestricted) "Ja" else "Nein"
                            )
                            DebugStatRow(
                                label = "Letzter Hintergrund-Sync",
                                value = lastBgSyncLabel
                            )
                            DebugStatRow(
                                label = "System-Wecker aktiv",
                                value = if (alarmEnabled && verifiedInSystem) "Ja" else "Nein"
                            )
                            DebugStatRow(
                                label = "Nächster Wecker",
                                value = if (alarmEnabled && activeAlarmPlan != null) {
                                    "${activeAlarmPlan.dayName} ${activeAlarmPlan.wakeTimeText} (Start ${activeAlarmPlan.schoolStartTime})"
                                } else {
                                    "Deaktiviert / kein Termin"
                                }
                            )
                            DebugStatRow(
                                label = "Pausen-Erinnerung",
                                value = if (breakNotificationsEnabled && nextBreakPlan != null) {
                                    "${nextBreakPlan.dayName} ${nextBreakPlan.notifyTimeText} -> ${nextBreakPlan.nextCourse} (${nextBreakPlan.nextRoom.ifBlank { "-" }})"
                                } else if (breakNotificationsEnabled) {
                                    "Aktiv (kein Pausen-Termin)"
                                } else {
                                    "Deaktiviert"
                                }
                            )
                            DebugStatRow(
                                label = "Gecachte Stunden",
                                value = "$cachedLessonCount Einträge"
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.lg))

                    if (isDebuggable) {
                        var showDeleteDebugDialog by remember { mutableStateOf(false) }

                        Text(
                            text = "TRUHE-DEBUG (NUR DEBUG-BUILD)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(AppSpacing.sm))

                        AppSettingsToggleRow(
                            icon = Icons.Rounded.CardGiftcard,
                            title = "Truhen ohne Limit (Debug)",
                            subtitle = "Hebt die 24h-Sperre im Inventar-Tab auf (echter Timer bleibt unberührt)",
                            checked = debugUnlimitedMode,
                            onCheckedChange = onDebugUnlimitedModeChange
                        )

                        AppSettingsToggleRow(
                            icon = Icons.Rounded.AutoAwesome,
                            title = "Seltenheit erzwingen",
                            subtitle = "Zieht im Debug-Claim-Pfad gezielt eine bestimmte Seltenheit",
                            checked = debugForcedRarity != null,
                            onCheckedChange = { enabled ->
                                onDebugForcedRarityChange(if (enabled) Rarity.SPECIAL else null)
                            }
                        )

                        AnimatedVisibility(visible = debugForcedRarity != null) {
                            FlowRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = AppSpacing.xs),
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                            ) {
                                Rarity.entries.forEach { rarity ->
                                    FilterChip(
                                        selected = debugForcedRarity == rarity,
                                        onClick = { onDebugForcedRarityChange(rarity) },
                                        label = { Text(rarity.defaultDisplayName) }
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(AppSpacing.sm))

                        OutlinedButton(
                            onClick = onDebugResetTimer,
                            shape = RoundedCornerShape(AppRadius.md),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(AppSizes.buttonHeight)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = null,
                                modifier = Modifier.size(AppSizes.iconMedium)
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.sm))
                            Text("Täglichen Timer zurücksetzen", style = MaterialTheme.typography.titleSmall)
                        }

                        Spacer(modifier = Modifier.height(AppSpacing.sm))

                        OutlinedButton(
                            onClick = { showDeleteDebugDialog = true },
                            shape = RoundedCornerShape(AppRadius.md),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(AppSizes.buttonHeight)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(AppSizes.iconMedium)
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.sm))
                            Text("Debug-Items löschen", style = MaterialTheme.typography.titleSmall)
                        }

                        if (showDeleteDebugDialog) {
                            AlertDialog(
                                onDismissRequest = { showDeleteDebugDialog = false },
                                title = { Text("Debug-Items löschen?") },
                                text = {
                                    Text("Alle im Debug-Modus gezogenen Items werden entfernt. Normale Items bleiben erhalten.")
                                },
                                confirmButton = {
                                    Button(
                                        onClick = {
                                            showDeleteDebugDialog = false
                                            onDebugDeleteItems()
                                        }
                                    ) {
                                        Text("Löschen")
                                    }
                                },
                                dismissButton = {
                                    TextButton(onClick = { showDeleteDebugDialog = false }) {
                                        Text("Abbrechen")
                                    }
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(AppSpacing.lg))

                        OutlinedButton(
                            onClick = onDebugToggleSimulatedPartner,
                            shape = RoundedCornerShape(AppRadius.md),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(AppSizes.buttonHeight)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapHoriz,
                                contentDescription = null,
                                modifier = Modifier.size(AppSizes.iconMedium)
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.sm))
                            Text(
                                text = if (debugSimulatedPartnerActive) {
                                    "Zweiten Spieler beenden (Debug)"
                                } else {
                                    "Zweiten Spieler simulieren"
                                },
                                style = MaterialTheme.typography.titleSmall
                            )
                        }

                        Spacer(modifier = Modifier.height(AppSpacing.lg))

                        DebugQrTestSection()

                        Spacer(modifier = Modifier.height(AppSpacing.lg))
                    }

                    Text(
                        text = "TEST-AUSLÖSER",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.sm))

                    Button(
                        onClick = onTestRingAlarm,
                        shape = RoundedCornerShape(AppRadius.md),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(AppSizes.buttonHeight)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Alarm,
                            contentDescription = null,
                            modifier = Modifier.size(AppSizes.iconMedium)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                        Text("5s Test-Wecker starten", style = MaterialTheme.typography.titleSmall)
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.sm))

                    OutlinedButton(
                        onClick = onSendStatusNotificationNow,
                        shape = RoundedCornerShape(AppRadius.md),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(AppSizes.buttonHeight)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MarkEmailRead,
                            contentDescription = null,
                            modifier = Modifier.size(AppSizes.iconMedium)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                        Text(
                            text = "Abend-Bestätigung (${String.format("%02d:00", eveningHour)}) testen",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.sm))

                    OutlinedButton(
                        onClick = onTestBreakNotification,
                        shape = RoundedCornerShape(AppRadius.md),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(AppSizes.buttonHeight)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            modifier = Modifier.size(AppSizes.iconMedium)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                        Text("Pausen-Erinnerung jetzt testen", style = MaterialTheme.typography.titleSmall)
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.sm))

                    OutlinedButton(
                        onClick = onTestRecapWithSampleData,
                        shape = RoundedCornerShape(AppRadius.md),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(AppSizes.buttonHeight)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(AppSizes.iconMedium)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                        Text("Rückblick mit Beispieldaten", style = MaterialTheme.typography.titleSmall)
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.sm))

                    OutlinedButton(
                        onClick = onTriggerBackgroundSync,
                        shape = RoundedCornerShape(AppRadius.md),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(AppSizes.buttonHeight)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = null,
                            modifier = Modifier.size(AppSizes.iconMedium)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                        Text("Hintergrund-Plan-Sync jetzt starten", style = MaterialTheme.typography.titleSmall)
                    }

                    if (!exactAlarmsAllowed || !fullScreenAllowed || !batteryUnrestricted) {
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        if (!exactAlarmsAllowed) {
                            TextButton(
                                onClick = onRequestExactAlarmPermission,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("System-Berechtigung „Exakte Alarme“ öffnen")
                            }
                        }
                        if (!fullScreenAllowed) {
                            TextButton(
                                onClick = onRequestFullScreenPermission,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Sperrbildschirm-Vollbild für Wecker erlauben")
                            }
                        }
                        if (!batteryUnrestricted) {
                            TextButton(
                                onClick = onRequestBatteryUnrestricted,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Akku-Optimierung aufheben")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DebugStatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
