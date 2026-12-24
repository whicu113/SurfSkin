package com.monkee.iservplan.ui.screens

import android.Manifest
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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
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
import com.monkee.iservplan.printing.ui.PrinterTestDialog
import com.monkee.iservplan.alarm.BackgroundSyncManager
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
import com.monkee.iservplan.calendar.CalendarSkin
import com.monkee.iservplan.data.JsInjector
import com.monkee.iservplan.data.LessonHistoryStore
import com.monkee.iservplan.data.PlanParser
import com.monkee.iservplan.data.PrefsManager
import com.monkee.iservplan.data.RecapCalculator
import com.monkee.iservplan.data.RecapPeriod
import com.monkee.iservplan.data.RecapStats
import com.monkee.iservplan.data.SchoolWeekType
import com.monkee.iservplan.data.communication.CommunicationCapabilities
import com.monkee.iservplan.data.communication.CommunicationDestinations
import com.monkee.iservplan.data.communication.CommunicationFaultMode
import com.monkee.iservplan.data.communication.CommunicationRuntime
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.LessonStatus
import com.monkee.iservplan.model.UserProfile
import com.monkee.iservplan.model.WednesdayAbConfig
import com.monkee.iservplan.printing.iserv.IservPrintSession
import com.monkee.iservplan.printing.ui.IservPrintScreen
import com.monkee.iservplan.ui.components.AppSegmentedSwitch
import com.monkee.iservplan.ui.components.AppSettingsToggleRow
import com.monkee.iservplan.ui.components.AppSkeletonSchedule
import com.monkee.iservplan.ui.components.AppStateCard
import com.monkee.iservplan.ui.components.AppStatusPill
import com.monkee.iservplan.ui.components.DebugQrTestSection
import com.monkee.iservplan.ui.theme.*
import com.monkee.iservplan.widget.WidgetDemoMode
import com.monkee.iservplan.widget.WidgetDestinations
import com.monkee.iservplan.widget.WidgetUpdateManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.math.roundToInt

private const val TAG = "IServPlan"
private const val VIEW_MODE_NATIVE = 0
private const val VIEW_MODE_WEB = 1
private const val VIEW_MODE_FEED = 2
private const val VIEW_MODE_INVENTORY = 3
private const val VIEW_MODE_COLLECTION = 4
private const val VIEW_MODE_PRINT = 5
private const val VIEW_MODE_MAIL = 6
private const val VIEW_MODE_CHANNELS = 7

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
    onNavigateToSetup: () -> Unit,
    initialDestination: String? = null,
    onDestinationConsumed: () -> Unit = {},
    initialPlanDay: String? = null,
    onPlanDayConsumed: () -> Unit = {}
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
    var currentUrl by rememberSaveable { mutableStateOf("") }
    var currentPageTitle by remember { mutableStateOf("") }
    var canGoBack by remember { mutableStateOf(false) }
    var hasAutoNavigated by rememberSaveable { mutableStateOf(false) }
    var autoNavPending by remember { mutableStateOf(false) }
    var activeFocusBlock by remember { mutableStateOf<Triple<com.monkee.iservplan.data.TimelineBlock.LessonBlock, Color, List<com.monkee.iservplan.data.FriendOverlap.CardFriendBadge>>?>(null) }
    var debugPlanTimeOverrideMinutes by rememberSaveable { mutableStateOf<Int?>(null) }
    var debugCardFriendsCount by rememberSaveable { mutableStateOf<Int?>(null) }
    var calendarSkinActive by remember { mutableStateOf(false) }
    var calendarDirectMode by rememberSaveable { mutableStateOf(false) }
    var previousViewModeBeforeCalendar by rememberSaveable { mutableStateOf<Int?>(null) }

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
    var widgetDemoMode by remember { mutableStateOf(WidgetDemoMode.isEnabled(context)) }

    // View mode: VIEW_MODE_NATIVE (default) = Mein Plan, VIEW_MODE_WEB = IServ, VIEW_MODE_FEED = Feed
    var viewMode by rememberSaveable { mutableIntStateOf(VIEW_MODE_NATIVE) }

    // ── Kommunikation (Mail & Kanäle) ────────────────────────────────────
    val communicationRuntime = remember(context) { CommunicationRuntime.getInstance(context, prefsManager) }
    val demoMailMessages by communicationRuntime.demoMailRepository.messages.collectAsState()
    val demoChannels by communicationRuntime.demoChatRepository.channels.collectAsState()
    var commDemoMode by remember { mutableStateOf(prefsManager.communicationDemoMode) }
    var commFaultMode by remember { mutableStateOf(prefsManager.communicationFaultMode) }
    var classroomModeEnabled by remember { mutableStateOf(prefsManager.classroomModeEnabled) }
    var classroomAllowList by remember { mutableStateOf(prefsManager.classroomAllowList) }
    var undoWindowSeconds by remember { mutableIntStateOf(prefsManager.undoWindowSeconds) }
    var scheduledOpenRequest by remember { mutableStateOf(false) }
    var channelsScheduledOpenRequest by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        communicationRuntime.rearmPendingWork()
    }

    LaunchedEffect(viewMode) {
        if (viewMode == VIEW_MODE_MAIL || viewMode == VIEW_MODE_CHANNELS) {
            communicationRuntime.refreshFromStore()
            communicationRuntime.restoreDueSnoozes()
        }
    }
    DisposableEffect(webView, communicationRuntime) {
        val wv = webView
        if (wv != null) {
            communicationRuntime.realChatRepository.attachEvaluator { script, cb ->
                wv.evaluateJavascript(script, cb)
            }
            communicationRuntime.realMailRepository.attachEvaluator { script, cb ->
                wv.evaluateJavascript(script, cb)
            }
        }
        onDispose {
            communicationRuntime.realChatRepository.attachEvaluator(null)
            communicationRuntime.realMailRepository.attachEvaluator(null)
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

    // Profiles (always starts on own profile "Ich") & shared raw IServ lesson cache
    var profilesEnabled by remember { mutableStateOf(prefsManager.profilesEnabled) }
    var profiles by remember { mutableStateOf(prefsManager.profiles) }
    val ownProfile = remember(profiles) {
        profiles.firstOrNull { it.isOwn } ?: prefsManager.getOwnProfile()
    }
    var activeProfileId by remember { mutableStateOf(ownProfile.id) }
    val activeProfile = remember(profiles, activeProfileId, ownProfile) {
        profiles.firstOrNull { it.id == activeProfileId } ?: ownProfile
    }
    var allExtractedLessons by remember { mutableStateOf(prefsManager.getCachedAllLessons()) }
    var allPlanDate by remember { mutableStateOf(prefsManager.cachedAllPlanDate) }
    var allPlanUpdatedMillis by remember { mutableLongStateOf(prefsManager.cachedAllPlanUpdatedMillis) }
    var subjectColorMap by remember {
        mutableStateOf(prefsManager.ensureSubjectColors(weeklyLessons))
    }
    LaunchedEffect(courses, weeklyLessons) {
        subjectColorMap = prefsManager.ensureSubjectColors(weeklyLessons)
    }
    var editingCoursesProfileId by remember { mutableStateOf<String?>(null) }
    var showAddFriendDialog by remember { mutableStateOf(false) }
    var renameProfileTarget by remember { mutableStateOf<UserProfile?>(null) }
    var deleteProfileTarget by remember { mutableStateOf<UserProfile?>(null) }

    var showSettingsSheet by remember { mutableStateOf(false) }
    // Increments only when an alarm widget deep link opens the settings; 0 for normal opening.
    var alarmFocusRequest by remember { mutableIntStateOf(0) }
    var showFriendsSheet by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }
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

    LaunchedEffect(initialDestination) {
        when (initialDestination) {
            CommunicationDestinations.MAIL -> viewMode = VIEW_MODE_MAIL
            CommunicationDestinations.CHANNELS -> viewMode = VIEW_MODE_CHANNELS
            CommunicationDestinations.SCHEDULED -> {
                viewMode = VIEW_MODE_MAIL
                scheduledOpenRequest = true
            }
            WidgetDestinations.PLAN -> {
                // Widget deep link: show the own native timetable without changing the saved IServ mode.
                if (originalIservMode) originalIservMode = false
                calendarDirectMode = false
                previousViewModeBeforeCalendar = null
                activeProfileId = ownProfile.id
                viewMode = VIEW_MODE_NATIVE
            }
            WidgetDestinations.ALARM_SETTINGS -> {
                showFriendsSheet = false
                showMoreSheet = false
                showSettingsSheet = true
                // Scroll to the alarm switch and highlight it briefly; normal openings leave this at 0.
                alarmFocusRequest += 1
            }
        }
        if (initialDestination != null) onDestinationConsumed()
    }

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
    val isTimetableWebPage = !isAuthPage && IservWebPagePolicy.isTimetableUrl(currentUrl)

    // Calendar 2.0: isolated injection only on calendar routes. The self-guarding script is
    // idempotent; a tiny probe avoids re-sending the full script on hash/history updates.
    fun syncCalendarSkin(view: WebView, url: String) {
        val blocked = currentOriginalIservMode || url.contains("/login") || url.contains("/auth/auth")
        if (blocked || !CalendarSkin.isCalendarRoute(url)) {
            if (calendarSkinActive) {
                calendarSkinActive = false
                view.evaluateJavascript(CalendarSkin.buildCleanupScript(), null)
            } else if (currentOriginalIservMode && CalendarSkin.isCalendarRoute(url)) {
                view.evaluateJavascript(CalendarSkin.buildCleanupScript(), null)
            }
            return
        }
        val probe = "(function(){try{var c=window.__surfskinCalendar;if(c&&typeof c.isDestroyed==='function'&&!c.isDestroyed()&&typeof c.sync==='function'){c.sync();return c.version||'';}return '';}catch(e){return '';}})();"
        view.evaluateJavascript(probe) { result ->
            if (result == null || !result.contains(CalendarSkin.VERSION)) {
                view.evaluateJavascript(CalendarSkin.buildScript(), null)
            }
            calendarSkinActive = true
        }
    }
    val showingNativePlan = !originalIservMode && viewMode == VIEW_MODE_NATIVE && !isAuthPage
    val isPrintMode = viewMode == VIEW_MODE_PRINT
    val openCalendarDirect: () -> Unit = {
        if (!calendarDirectMode) {
            previousViewModeBeforeCalendar = viewMode
        }
        calendarDirectMode = true
        showFriendsSheet = false
        showMoreSheet = false
        viewMode = VIEW_MODE_WEB
        val wv = webView
        if (wv != null) {
            if (CalendarSkin.isCalendarRoute(currentUrl)) {
                syncCalendarSkin(wv, currentUrl)
            } else {
                wv.loadUrl("$baseUrl/iserv/calendar/")
            }
        }
    }
    val openIservFiles: () -> Unit = {
        calendarDirectMode = false
        previousViewModeBeforeCalendar = null
        viewMode = VIEW_MODE_WEB
        webView?.evaluateJavascript(JsInjector.buildSmartNavigateToFilesScript()) { res ->
            Log.d(TAG, "FilesNav result: ${res.orEmpty()}")
            val navigated = res?.contains("navigated:") == true ||
                res?.contains("already_on_files") == true ||
                res?.contains("clicked:") == true
            if (!navigated && res?.contains("login") != true) {
                webView?.loadUrl("$baseUrl/iserv/file/-/Files")
            }
        }
        Unit
    }

    BackHandler(enabled = originalIservMode && canGoBack) {
        webView?.goBack()
    }

    BackHandler(
        enabled = !originalIservMode && (
            viewMode == VIEW_MODE_WEB ||
                viewMode == VIEW_MODE_FEED ||
                viewMode == VIEW_MODE_INVENTORY ||
                viewMode == VIEW_MODE_COLLECTION ||
                viewMode == VIEW_MODE_PRINT ||
                viewMode == VIEW_MODE_MAIL ||
                viewMode == VIEW_MODE_CHANNELS
            )
    ) {
        if (viewMode == VIEW_MODE_WEB) {
            val wv = webView
            if (wv != null && !originalIservMode && !isAuthPage && CalendarSkin.isCalendarRoute(currentUrl)) {
                wv.evaluateJavascript(
                    "(function(){try{return !!(window.__surfskinCalendar&&typeof window.__surfskinCalendar.handleBack==='function'&&window.__surfskinCalendar.handleBack());}catch(e){return false;}})();"
                ) { result ->
                    if (result == "true") return@evaluateJavascript
                    if (calendarDirectMode) {
                        if (CalendarSkin.isCalendarFormRoute(currentUrl) && canGoBack) {
                            wv.goBack()
                        } else {
                            viewMode = previousViewModeBeforeCalendar ?: VIEW_MODE_NATIVE
                            calendarDirectMode = false
                            previousViewModeBeforeCalendar = null
                        }
                    } else if (canGoBack) {
                        wv.goBack()
                    } else {
                        viewMode = VIEW_MODE_NATIVE
                    }
                }
            } else if (calendarDirectMode) {
                viewMode = previousViewModeBeforeCalendar ?: VIEW_MODE_NATIVE
                calendarDirectMode = false
                previousViewModeBeforeCalendar = null
            } else if (canGoBack) {
                wv?.goBack()
            } else {
                viewMode = VIEW_MODE_NATIVE
            }
        } else {
            viewMode = VIEW_MODE_NATIVE
        }
    }

    val openCommunicationWeb: (String) -> Unit = { label ->
        viewMode = VIEW_MODE_WEB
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

    Scaffold(
        containerColor = if (showingNativePlan) TagesbandTheme.colors.background else MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            if (activeFocusBlock == null && MainChromePolicy.showBottomTabBar(originalIservMode, isAuthPage, isPrintMode)) {
                val activeBottomTab = when {
                    viewMode == VIEW_MODE_MAIL -> TagesbandTab.MAIL
                    viewMode == VIEW_MODE_CHANNELS -> TagesbandTab.CHANNELS
                    showFriendsSheet -> TagesbandTab.MORE
                    showMoreSheet || viewMode != VIEW_MODE_NATIVE -> TagesbandTab.MORE
                    else -> TagesbandTab.PLAN
                }
                val mailUnread = if (commDemoMode) demoMailMessages.count { !it.isRead } else 0
                val channelUnread = if (commDemoMode) demoChannels.sumOf { it.unreadCount } else 0
                TagesbandBottomTabBar(
                    activeTab = activeBottomTab,
                    onSelectTab = { tab ->
                        when (tab) {
                            TagesbandTab.PLAN -> {
                                calendarDirectMode = false
                                previousViewModeBeforeCalendar = null
                                showFriendsSheet = false
                                showMoreSheet = false
                                if (weeklyLessons.isEmpty()) triggerFilter(false)
                                viewMode = VIEW_MODE_NATIVE
                            }
                            TagesbandTab.MAIL -> {
                                calendarDirectMode = false
                                previousViewModeBeforeCalendar = null
                                showFriendsSheet = false
                                showMoreSheet = false
                                viewMode = VIEW_MODE_MAIL
                            }
                            TagesbandTab.CHANNELS -> {
                                calendarDirectMode = false
                                previousViewModeBeforeCalendar = null
                                showFriendsSheet = false
                                showMoreSheet = false
                                viewMode = VIEW_MODE_CHANNELS
                            }
                            TagesbandTab.MORE -> {
                                showFriendsSheet = false
                                showMoreSheet = true
                            }
                        }
                    },
                    badgeCounts = mapOf(
                        TagesbandTab.MAIL to mailUnread,
                        TagesbandTab.CHANNELS to channelUnread
                    )
                )
            }
        },
        topBar = {
            if (MainChromePolicy.showTopAppBar(originalIservMode, showingNativePlan, isPrintMode) &&
                viewMode != VIEW_MODE_MAIL && viewMode != VIEW_MODE_CHANNELS &&
                !(calendarDirectMode && viewMode == VIEW_MODE_WEB && !isAuthPage)
            ) {
                TopAppBar(
                title = {
                    val showWebPageHeader = viewMode == VIEW_MODE_WEB && !isTimetableWebPage
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (showWebPageHeader) {
                                IservWebPagePolicy.webPageTitle(currentPageTitle, currentUrl)
                            } else {
                                "Mein Stundenplan"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (showWebPageHeader) {
                            Text(
                                text = "IServ",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            if (planDate.isNotBlank()) {
                                Icon(
                                    imageVector = Icons.Rounded.CalendarToday,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = planDate,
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
                                planDate.isBlank() -> {
                                    Text(
                                        text = "IServ",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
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
                    if (viewMode != VIEW_MODE_FEED && (viewMode != VIEW_MODE_WEB || isTimetableWebPage)) {
                        IconButton(onClick = { triggerFilter(true) }) {
                            Icon(
                                imageVector = Icons.Rounded.FilterAlt,
                                contentDescription = "Stundenplan-Filter erneut anwenden"
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            if (viewMode == VIEW_MODE_FEED) {
                                feedState.refresh(scope)
                            } else {
                                loadErrorMessage = null
                                webView?.reload()
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = if (viewMode == VIEW_MODE_FEED) "Feed neu laden" else "Seite neu laden"
                        )
                    }
                    IconButton(onClick = { alarmFocusRequest = 0; showSettingsSheet = true }) {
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
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .let { if (originalIservMode) it.statusBarsPadding().navigationBarsPadding() else it }
        ) {
            // ── Active Courses Strip (shown only on IServ timetable pages) ──
            if (!originalIservMode && viewMode == VIEW_MODE_WEB && isTimetableWebPage) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xxs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            Text(
                                text = "Kurse",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            courses.forEach { c ->
                                InputChip(
                                    selected = true,
                                    onClick = {},
                                    shape = RoundedCornerShape(AppRadius.sm),
                                    label = {
                                        Text(
                                            text = c,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Kurs $c entfernen",
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable {
                                                    prefsManager.removeCourse(c)
                                                    courses = prefsManager.courses
                                                    triggerFilter(false)
                                                    scope.launch {
                                                        snackbarHostState.currentSnackbarData?.dismiss()
                                                        snackbarHostState.showSnackbar(
                                                            message = "Kurs „$c“ entfernt",
                                                            duration = SnackbarDuration.Short
                                                        )
                                                    }
                                                }
                                        )
                                    }
                                )
                            }

                            AssistChip(
                                onClick = onNavigateToSetup,
                                shape = RoundedCornerShape(AppRadius.sm),
                                label = {
                                    Text(
                                        text = "Verwalten",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(AppSizes.iconSmall)
                                    )
                                }
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                    }
                }
            }

            // ── Mode Switch Bar (only shown on non-Plan views) ──
            if (MainChromePolicy.showModeSwitchBar(originalIservMode, isAuthPage, showingNativePlan, isPrintMode) &&
                viewMode != VIEW_MODE_MAIL && viewMode != VIEW_MODE_CHANNELS &&
                !(calendarDirectMode && viewMode == VIEW_MODE_WEB)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val planLabel = if (weeklyLessons.isNotEmpty()) {
                                "Plan (${weeklyLessons.size})"
                            } else {
                                "Mein Plan"
                            }
                            AppSegmentedSwitch(
                                selectedIndex = viewMode,
                                options = listOf(
                                    planLabel to Icons.Rounded.CalendarMonth,
                                    "IServ" to Icons.Rounded.Language,
                                    "Feed" to Icons.Rounded.DynamicFeed,
                                    "Inventar" to Icons.Rounded.Inventory2,
                                    "Sammlung" to Icons.Rounded.CollectionsBookmark
                                ),
                                onSelect = { idx ->
                                    if (idx == VIEW_MODE_NATIVE && weeklyLessons.isEmpty()) {
                                        triggerFilter(false)
                                    }
                                    viewMode = idx
                                },
                                modifier = Modifier.weight(1f)
                            )

                            if (scannedSlots == 0 && viewMode == VIEW_MODE_WEB) {
                                FilledTonalButton(
                                    onClick = { jumpToPlanInWeb() },
                                    shape = RoundedCornerShape(AppRadius.sm),
                                    contentPadding = PaddingValues(
                                        horizontal = AppSpacing.md,
                                        vertical = 0.dp
                                    ),
                                    modifier = Modifier.height(AppSizes.compactButtonHeight)
                                ) {
                                    Text(
                                        text = "Zum Plan",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    Spacer(modifier = Modifier.width(AppSpacing.xxs))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        )
                    }
                }
            }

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
                                fun onAllPlanLessonsExtracted(json: String) {
                                    val parsedAll = PlanParser.parseWeeklyLessons(json)
                                    post {
                                        val onTimetablePage =
                                            currentUrl.contains("/timetable") || currentUrl.contains("/plan")
                                        if (parsedAll.isNotEmpty() && (onTimetablePage || allExtractedLessons.isEmpty())) {
                                            allExtractedLessons = parsedAll
                                            if (planDate.isNotBlank()) {
                                                allPlanDate = planDate
                                            }
                                            allPlanUpdatedMillis = System.currentTimeMillis()
                                            prefsManager.saveAllPlanLessons(parsedAll, planDate)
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
                                            alarmFocusRequest = 0
                                            showSettingsSheet = true
                                        }
                                    }
                                }
                            }, "AndroidBridge")

                            webChromeClient = object : WebChromeClient() {
                                override fun onReceivedTitle(view: WebView, title: String?) {
                                    super.onReceivedTitle(view, title)
                                    if (!title.isNullOrBlank()) {
                                        currentPageTitle = title
                                    }
                                }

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
                                    currentPageTitle = ""
                                    calendarSkinActive = false
                                }

                                override fun onPageFinished(view: WebView, url: String) {
                                    super.onPageFinished(view, url)
                                    isLoading = false
                                    currentUrl = url
                                    canGoBack = view.canGoBack()
                                    Log.i(TAG, "onPageFinished: $url")

                                    val isAuth = url.contains("/login") || url.contains("/auth/auth")
                                    syncCalendarSkin(view, url)
                                    if (!isAuth && !currentOriginalIservMode) {
                                        if (autoNav && !hasAutoNavigated &&
                                            !url.contains("/timetable") && !url.contains("/plan") &&
                                            !CalendarSkin.isCalendarRoute(url)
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
                                    syncCalendarSkin(view, url)
                                    if (!url.contains("/login") && !url.contains("/auth/auth")) {
                                        triggerFilter(false)
                                    }
                                }

                                override fun onPageCommitVisible(view: WebView, url: String) {
                                    super.onPageCommitVisible(view, url)
                                    syncCalendarSkin(view, url)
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

                            loadUrl(IservWebPagePolicy.resolveInitialUrl(currentUrl, baseUrl))
                            webView = this
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                if (!originalIservMode && viewMode == VIEW_MODE_FEED && !isAuthPage) {
                    DoomscrollFeed(
                        state = feedState,
                        listState = feedListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    )
                } else if (!originalIservMode && viewMode == VIEW_MODE_INVENTORY && !isAuthPage) {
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
                } else if (!originalIservMode && viewMode == VIEW_MODE_COLLECTION && !isAuthPage) {
                    CollectionScreen(
                        caseViewModel = caseViewModel,
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (!originalIservMode && viewMode == VIEW_MODE_PRINT && !isAuthPage) {
                    val printSession = remember { IservPrintSession(webViewProvider = { webView }) }
                    IservPrintScreen(
                        session = printSession,
                        currentWebUrl = currentUrl,
                        onOpenIservWeb = { viewMode = VIEW_MODE_WEB },
                        onOpenIservFiles = openIservFiles,
                        onClose = { viewMode = VIEW_MODE_NATIVE },
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    )
                } else if (!originalIservMode && viewMode == VIEW_MODE_MAIL) {
                    MailScreen(
                        repository = if (commDemoMode) communicationRuntime.demoMailRepository
                        else communicationRuntime.realMailRepository,
                        capabilities = if (commDemoMode) CommunicationCapabilities.DEMO_NATIVE
                        else communicationRuntime.realMailRepository.capabilities,
                        runtime = communicationRuntime,
                        lessons = weeklyLessons,
                        wednesdayAbConfig = wednesdayAbConfig,
                        holidays = holidays,
                        undoWindowSeconds = undoWindowSeconds,
                        openScheduledRequest = scheduledOpenRequest,
                        onScheduledRequestConsumed = { scheduledOpenRequest = false },
                        onOpenWeb = { openCommunicationWeb("Mail") }
                    )
                } else if (!originalIservMode && viewMode == VIEW_MODE_CHANNELS) {
                    ChannelsScreen(
                        repository = if (commDemoMode) communicationRuntime.demoChatRepository
                        else communicationRuntime.realChatRepository,
                        capabilities = if (commDemoMode) CommunicationCapabilities.DEMO_NATIVE
                        else communicationRuntime.realChatRepository.capabilities,
                        runtime = communicationRuntime,
                        lessons = weeklyLessons,
                        wednesdayAbConfig = wednesdayAbConfig,
                        holidays = holidays,
                        undoWindowSeconds = undoWindowSeconds,
                        openScheduledRequest = channelsScheduledOpenRequest,
                        onScheduledRequestConsumed = { channelsScheduledOpenRequest = false },
                        onOpenWeb = { openCommunicationWeb("Messenger") }
                    )
                } else if (loadErrorMessage != null && (!showingNativePlan || weeklyLessons.isEmpty())) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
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
                } else if (showingNativePlan) {
                    val displayedLessons = remember(
                        activeProfile,
                        weeklyLessons,
                        allExtractedLessons
                    ) {
                        if (activeProfile.isOwn) {
                            weeklyLessons
                        } else {
                            PlanParser.filterLessonsForCourses(allExtractedLessons, activeProfile.courses)
                        }
                    }
                    val displayedPlanDate = remember(activeProfile, planDate, allPlanDate) {
                        if (activeProfile.isOwn) planDate else allPlanDate.ifBlank { planDate }
                    }
                    val laneFriends = remember(profiles, activeProfile.id) {
                        profiles.filter { !it.isOwn && it.id != activeProfile.id }
                    }
                    val friendColorMap = remember(profiles) {
                        prefsManager.ensureFriendColors()
                    }
                    TagesbandPlanScreen(
                        lessons = displayedLessons,
                        courses = activeProfile.courses,
                        colorAssignments = subjectColorMap,
                        planDate = displayedPlanDate,
                        wednesdayAbConfig = wednesdayAbConfig,
                        holidays = holidays,
                        isLoading = isLoading || autoNavPending,
                        isOfflineError = loadErrorMessage != null,
                        friendProfiles = laneFriends,
                        friendColorMap = friendColorMap,
                        allExtractedLessons = allExtractedLessons,
                        onOpenIserv = {
                            viewMode = VIEW_MODE_WEB
                            jumpToPlanInWeb()
                        },
                        onRetryLoad = {
                            loadErrorMessage = null
                            webView?.reload()
                        },
                        onOpenFocusLesson = { block, color, friends ->
                            activeFocusBlock = Triple(block, color, friends)
                        },
                        nowTimeOverride = if (isDebuggable) debugPlanTimeOverrideMinutes?.let {
                            java.time.LocalTime.of((it / 60).coerceIn(0, 23), (it % 60).coerceIn(0, 59))
                        } else null,
                        debugCardFriendsCount = if (isDebuggable) debugCardFriendsCount else null,
                        initialDayName = initialPlanDay,
                        onInitialDayConsumed = onPlanDayConsumed
                    )
                    if (false) {
                        NativeWeeklyPlanView(
                            lessons = displayedLessons,
                            isLoading = isLoading || autoNavPending,
                            planDate = displayedPlanDate,
                            cancelledCount = 0,
                            courses = activeProfile.courses,
                            profilesEnabled = profilesEnabled,
                            profiles = profiles,
                            activeProfile = activeProfile,
                            ownProfile = ownProfile,
                            hasSharedPlanData = allExtractedLessons.isNotEmpty(),
                            sharedPlanUpdatedMillis = allPlanUpdatedMillis,
                            wednesdayAbConfig = wednesdayAbConfig,
                            holidays = holidays,
                            availableRecaps = if (activeProfile.isOwn) availableRecaps else emptyList(),
                            onSelectProfile = { profile -> activeProfileId = profile.id },
                            onAddFriendProfile = { showAddFriendDialog = true },
                            onRenameProfile = { profile -> renameProfileTarget = profile },
                            onDeleteProfile = { profile -> deleteProfileTarget = profile },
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
                            onEditCourses = {
                                if (activeProfile.isOwn) {
                                    onNavigateToSetup()
                                } else {
                                    editingCoursesProfileId = activeProfile.id
                                }
                            },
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
                                        var btns = document.querySelectorAll('a, button');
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

    activeFocusBlock?.let { (focusBlock, focusColor, focusFriends) ->
        val clockOverride = if (isDebuggable) debugPlanTimeOverrideMinutes else null
        LessonFocusScreen(
            block = focusBlock,
            subjectColor = focusColor,
            cardFriends = focusFriends,
            onExit = { activeFocusBlock = null },
            clockSecondsProvider = if (clockOverride != null) {
                { clockOverride * 60 }
            } else {
                {
                    val t = java.time.LocalTime.now(java.time.ZoneId.systemDefault())
                    t.hour * 3600 + t.minute * 60 + t.second
                }
            }
        )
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

    if (showFriendsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showFriendsSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.xl)
                    .padding(bottom = AppSpacing.xxl),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                Text(
                    text = "Freunde & Profile",
                    style = MaterialTheme.typography.titleLarge
                )
                profiles.forEach { profile ->
                    val isSelected = profile.id == activeProfile.id
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(AppRadius.md))
                            .clickable {
                                activeProfileId = profile.id
                                viewMode = VIEW_MODE_NATIVE
                                showFriendsSheet = false
                            },
                        shape = RoundedCornerShape(AppRadius.md),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (profile.isOwn) Icons.Rounded.Person else Icons.Rounded.Group,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.sm))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.name,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = if (profile.courses.isEmpty()) "Keine Fächer" else profile.courses.joinToString(", "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!profile.isOwn) {
                                IconButton(
                                    onClick = {
                                        showFriendsSheet = false
                                        editingCoursesProfileId = profile.id
                                    }
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Fächer bearbeiten")
                                }
                                IconButton(
                                    onClick = {
                                        showFriendsSheet = false
                                        deleteProfileTarget = profile
                                    }
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Löschen",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
                Button(
                    onClick = {
                        showFriendsSheet = false
                        showAddFriendDialog = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AppRadius.md)
                ) {
                    Icon(Icons.Rounded.PersonAdd, contentDescription = null)
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Text("Freund hinzufügen")
                }
            }
        }
    }

    if (showMoreSheet) {
        val moreSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showMoreSheet = false },
            sheetState = moreSheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = AppSpacing.xl)
                    .padding(bottom = AppSpacing.xxl),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                Text(
                    text = "Mehr",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(bottom = AppSpacing.xs)
                )
                val moreItems = buildList {
                    add(Triple("Kurse", Icons.Rounded.School) {
                        showMoreSheet = false
                        onNavigateToSetup()
                    })
                    add(Triple("Freunde", Icons.Rounded.Group) {
                        showMoreSheet = false
                        showFriendsSheet = true
                    })
                    add(Triple("Kalender", Icons.Rounded.CalendarMonth) {
                        openCalendarDirect()
                    })
                    add(Triple("IServ Web-Ansicht", Icons.Rounded.Language) {
                        calendarDirectMode = false
                        previousViewModeBeforeCalendar = null
                        showMoreSheet = false
                        viewMode = VIEW_MODE_WEB
                    })
                    add(Triple("Feed", Icons.Rounded.DynamicFeed) {
                        calendarDirectMode = false
                        previousViewModeBeforeCalendar = null
                        showMoreSheet = false
                        viewMode = VIEW_MODE_FEED
                    })
                    add(Triple("Inventar", Icons.Rounded.Inventory2) {
                        calendarDirectMode = false
                        previousViewModeBeforeCalendar = null
                        showMoreSheet = false
                        viewMode = VIEW_MODE_INVENTORY
                    })
                    add(Triple("Sammlung", Icons.Rounded.CollectionsBookmark) {
                        calendarDirectMode = false
                        previousViewModeBeforeCalendar = null
                        showMoreSheet = false
                        viewMode = VIEW_MODE_COLLECTION
                    })
                    add(Triple("Drucken", Icons.Rounded.Print) {
                        calendarDirectMode = false
                        previousViewModeBeforeCalendar = null
                        showMoreSheet = false
                        viewMode = VIEW_MODE_PRINT
                    })
                    if (availableRecaps.isNotEmpty()) {
                        val latest = availableRecaps.first()
                        add(Triple("Rückblick (${latest.label})", Icons.Rounded.AutoAwesome) {
                            showMoreSheet = false
                            activeRecapIsSample = false
                            activeRecapStats = RecapCalculator.calculateRecapStats(
                                entries = historyEntries,
                                period = latest,
                                today = java.time.LocalDate.now()
                            )
                        })
                    }
                    add(Triple("Einstellungen", Icons.Rounded.Settings) {
                        showMoreSheet = false
                        alarmFocusRequest = 0
                        showSettingsSheet = true
                    })
                }
                moreItems.forEach { (title, icon, onClick) ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(AppRadius.md))
                            .clickable(onClick = onClick),
                        shape = RoundedCornerShape(AppRadius.md),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.md),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(icon, contentDescription = null)
                            Spacer(modifier = Modifier.width(AppSpacing.md))
                            Text(title, style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
            }
        }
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
            profilesEnabled = profilesEnabled,
            originalIservMode = originalIservMode,
            redditMemesEnabled = redditMemesEnabled,
            redditWordFilterEnabled = redditWordFilterEnabled,
            memeSubreddits = memeSubreddits,
            courses = courses,
            wednesdayAbConfig = wednesdayAbConfig,
            holidays = holidays,
            communicationDemoMode = commDemoMode,
            widgetDemoMode = widgetDemoMode,
            communicationFaultMode = commFaultMode,
            debugPlanTimeOverrideMinutes = if (isDebuggable) debugPlanTimeOverrideMinutes else null,
            onDebugPlanTimeOverrideChange = { debugPlanTimeOverrideMinutes = it },
            debugCardFriendsCount = if (isDebuggable) debugCardFriendsCount else null,
            onDebugCardFriendsCountChange = { debugCardFriendsCount = it },
            classroomModeEnabled = classroomModeEnabled,
            classroomAllowList = classroomAllowList,
            undoWindowSeconds = undoWindowSeconds,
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
            onProfilesEnabledChange = { enabled ->
                profilesEnabled = enabled
                prefsManager.profilesEnabled = enabled
                if (!enabled) {
                    activeProfileId = ownProfile.id
                }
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
            onCommunicationDemoModeChange = { enabled ->
                commDemoMode = enabled
                prefsManager.communicationDemoMode = enabled
                communicationRuntime.refreshFromStore()
            },
            onWidgetDemoModeChange = { enabled ->
                widgetDemoMode = enabled
                WidgetDemoMode.setEnabled(context, enabled)
                WidgetUpdateManager.refreshAll(context)
            },
            onCommunicationFaultModeChange = { mode ->
                commFaultMode = mode
                prefsManager.communicationFaultMode = mode
            },
            onClassroomModeChange = { enabled ->
                classroomModeEnabled = enabled
                prefsManager.classroomModeEnabled = enabled
            },
            onAddClassroomAllow = { raw ->
                val trimmed = raw.trim()
                if (trimmed.isBlank() || classroomAllowList.any { it.equals(trimmed, ignoreCase = true) }) {
                    false
                } else {
                    prefsManager.classroomAllowList = classroomAllowList + trimmed
                    classroomAllowList = prefsManager.classroomAllowList
                    true
                }
            },
            onRemoveClassroomAllow = { sender ->
                prefsManager.classroomAllowList = classroomAllowList.filterNot { it == sender }
                classroomAllowList = prefsManager.classroomAllowList
            },
            onUndoWindowChange = { seconds ->
                val value = seconds.coerceIn(5, 10)
                undoWindowSeconds = value
                prefsManager.undoWindowSeconds = value
            },
            onTestScheduledSend = {
                if (!commDemoMode) {
                    commDemoMode = true
                    prefsManager.communicationDemoMode = true
                    communicationRuntime.refreshFromStore()
                }
                communicationRuntime.scheduleDemoScheduledMessageIn(5L)
                showSettingsSheet = false
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar("Demo: Geplante Nachricht wird in 5 Sekunden zugestellt")
                }
            },
            onTestSnooze = {
                if (!commDemoMode) {
                    commDemoMode = true
                    prefsManager.communicationDemoMode = true
                    communicationRuntime.refreshFromStore()
                }
                val demoMail = communicationRuntime.demoMailRepository.messages.value.firstOrNull()
                if (demoMail != null) {
                    communicationRuntime.snoozeMail(
                        message = demoMail,
                        untilMillis = System.currentTimeMillis() + 5_000L,
                        originalPosition = 0
                    )
                    showSettingsSheet = false
                    scope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar("Demo: Mail wird in 5 Sekunden wieder angezeigt")
                    }
                }
            },
            onTestDigest = {
                if (!classroomModeEnabled) {
                    classroomModeEnabled = true
                    prefsManager.classroomModeEnabled = true
                }
                communicationRuntime.triggerDemoDigestNotification()
                showSettingsSheet = false
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar("Pausen-Digest als Benachrichtigung gesendet")
                }
            },
            onTestBackgroundCommunication = {
                if (!commDemoMode) {
                    commDemoMode = true
                    prefsManager.communicationDemoMode = true
                    communicationRuntime.refreshFromStore()
                }
                communicationRuntime.scheduleDemoBackgroundTestIn(120L)
                showSettingsSheet = false
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar("Hintergrundtest geplant: Senden, Snooze und Erinnerung in 120 Sekunden")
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
            onDismiss = {
                showSettingsSheet = false
                alarmFocusRequest = 0
            },
            onReload = {
                showSettingsSheet = false
                triggerFilter(true)
            },
            onEditCourses = {
                showSettingsSheet = false
                onNavigateToSetup()
            },
            alarmFocusRequest = alarmFocusRequest,
            onAlarmFocusHandled = { handled ->
                // Only the newest request clears the trigger; a cancelled older effect must not
                // swallow a repeated widget tap that arrived during the highlight.
                if (alarmFocusRequest == handled) alarmFocusRequest = 0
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

    val editingProfile = editingCoursesProfileId?.let { id -> profiles.firstOrNull { it.id == id } }
    if (editingProfile != null) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            SetupScreen(
                initialCourses = editingProfile.courses,
                isFirstSetup = false,
                suggestedEntries = prefsManager.getCourseSuggestions(),
                titleOverride = "Kurse: ${editingProfile.name}",
                subtitleOverride = "Fächer für ${editingProfile.name} auswählen",
                allowEmpty = true,
                onCancel = { editingCoursesProfileId = null },
                onComplete = { newCourses ->
                    prefsManager.updateProfileCourses(editingProfile.id, newCourses)
                    profiles = prefsManager.profiles
                    editingCoursesProfileId = null
                }
            )
        }
    }

    if (showAddFriendDialog) {
        var newFriendName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddFriendDialog = false },
            title = { Text("Freundesprofil hinzufügen") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    Text(
                        text = "Lege ein lokales Profil an, um den Stundenplan eines Freundes aus denselben IServ-Daten anzuzeigen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newFriendName,
                        onValueChange = { newFriendName = it },
                        label = { Text("Name (z. B. Max)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val created = prefsManager.addFriendProfile(newFriendName)
                        if (created != null) {
                            profiles = prefsManager.profiles
                            activeProfileId = created.id
                            showAddFriendDialog = false
                            editingCoursesProfileId = created.id
                        }
                    },
                    enabled = newFriendName.trim().isNotEmpty()
                ) {
                    Text("Weiter zu Fächern")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddFriendDialog = false }) {
                    Text("Abbrechen")
                }
            }
        )
    }

    val targetForRename = renameProfileTarget
    if (targetForRename != null) {
        var editedName by remember(targetForRename.id) { mutableStateOf(targetForRename.name) }
        AlertDialog(
            onDismissRequest = { renameProfileTarget = null },
            title = { Text("Profil umbenennen") },
            text = {
                OutlinedTextField(
                    value = editedName,
                    onValueChange = { editedName = it },
                    label = { Text("Profilname") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (prefsManager.renameProfile(targetForRename.id, editedName)) {
                            profiles = prefsManager.profiles
                        }
                        renameProfileTarget = null
                    },
                    enabled = editedName.trim().isNotEmpty()
                ) {
                    Text("Speichern")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameProfileTarget = null }) {
                    Text("Abbrechen")
                }
            }
        )
    }

    val targetForDelete = deleteProfileTarget
    if (targetForDelete != null && !targetForDelete.isOwn) {
        AlertDialog(
            onDismissRequest = { deleteProfileTarget = null },
            title = { Text("Profil löschen?") },
            text = {
                Text("Möchtest du das Freundesprofil „${targetForDelete.name}“ und seine gespeicherten Fächer wirklich löschen?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        val deletedId = targetForDelete.id
                        if (prefsManager.deleteFriendProfile(deletedId)) {
                            profiles = prefsManager.profiles
                            if (activeProfileId == deletedId) {
                                activeProfileId = ownProfile.id
                            }
                        }
                        deleteProfileTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Löschen")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteProfileTarget = null }) {
                    Text("Abbrechen")
                }
            }
        )
    }
}

private fun formatSharedPlanStand(planDate: String, updatedMillis: Long): String {
    val timeText = if (updatedMillis > 0L) {
        java.text.SimpleDateFormat("HH:mm", java.util.Locale.GERMANY)
            .format(java.util.Date(updatedMillis)) + " Uhr"
    } else {
        ""
    }
    return when {
        planDate.isNotBlank() && timeText.isNotBlank() -> "$planDate · $timeText"
        planDate.isNotBlank() -> planDate
        timeText.isNotBlank() -> "Aktualisiert $timeText"
        else -> "Noch nicht geladen"
    }
}

@Composable
private fun NativeWeeklyPlanView(
    lessons: List<Lesson>,
    isLoading: Boolean,
    planDate: String,
    cancelledCount: Int,
    courses: List<String>,
    profilesEnabled: Boolean,
    profiles: List<UserProfile>,
    activeProfile: UserProfile,
    ownProfile: UserProfile,
    hasSharedPlanData: Boolean,
    sharedPlanUpdatedMillis: Long,
    wednesdayAbConfig: WednesdayAbConfig,
    holidays: List<HolidayPeriod>,
    availableRecaps: List<RecapPeriod>,
    onSelectProfile: (UserProfile) -> Unit,
    onAddFriendProfile: () -> Unit,
    onRenameProfile: (UserProfile) -> Unit,
    onDeleteProfile: (UserProfile) -> Unit,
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

    LaunchedEffect(availableDays, preferredDay) {
        if (!hasUserPickedDay || selectedDay !in availableDays) {
            selectedDay = preferredDay
        }
    }

    val dayLessons = remember(
        lessons,
        selectedDay,
        availableDays,
        wednesdayDate,
        wednesdayAbConfig,
        holidays,
        activeProfile.isOwn
    ) {
        val raw = lessons.filter {
            it.day.equals(selectedDay, ignoreCase = true) ||
                it.day.startsWith(selectedDay, ignoreCase = true) ||
                availableDays.size == 1
        }
        val filtered = if (activeProfile.isOwn && selectedDay.startsWith("Mittwoch", ignoreCase = true)) {
            PlanParser.applyWednesdayAbFilter(raw, wednesdayDate, wednesdayAbConfig, holidays)
        } else {
            raw
        }
        filtered.sortedBy { PlanParser.resolvePeriodTime(it.period).sortMinutes }
    }

    val dayStartSummary = remember(dayLessons) {
        PlanParser.summarizeDayStart(dayLessons)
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
            // Profile Selector Bar (only shown when profiles are enabled in Settings)
            var showFriendBanner by remember(activeProfile.id, profilesEnabled) { mutableStateOf(false) }
            if (profilesEnabled) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = AppSpacing.sm)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    profiles.forEach { profile ->
                        val isSelected = profile.id == activeProfile.id
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                if (isSelected && !profile.isOwn) {
                                    showFriendBanner = !showFriendBanner
                                } else {
                                    showFriendBanner = false
                                    onSelectProfile(profile)
                                }
                            },
                            label = {
                                Text(
                                    text = profile.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (profile.isOwn) Icons.Rounded.Person else Icons.Rounded.Group,
                                    contentDescription = null,
                                    modifier = Modifier.size(AppSizes.iconSmall)
                                )
                            },
                            shape = RoundedCornerShape(AppRadius.md)
                        )
                    }
                    AssistChip(
                        onClick = onAddFriendProfile,
                        label = { Text("Freund") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.PersonAdd,
                                contentDescription = "Freund hinzufügen",
                                modifier = Modifier.size(AppSizes.iconSmall)
                            )
                        },
                        shape = RoundedCornerShape(AppRadius.md)
                    )
                }
            }

            // Friend Actions Banner (shown on second tap on an already-selected friend profile)
            if (profilesEnabled && !activeProfile.isOwn && showFriendBanner) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = AppSpacing.sm),
                    shape = RoundedCornerShape(AppRadius.lg),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    border = BorderStroke(
                        AppSizes.borderThin,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Visibility,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(AppSizes.iconMedium)
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.sm))
                            Text(
                                text = "Plan von ${activeProfile.name}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            FilledTonalButton(
                                onClick = {
                                    showFriendBanner = false
                                    onSelectProfile(ownProfile)
                                },
                                contentPadding = PaddingValues(horizontal = AppSpacing.md, vertical = 0.dp),
                                modifier = Modifier.height(AppSizes.compactButtonHeight)
                            ) {
                                Text("Zu ${ownProfile.name}", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = onEditCourses,
                                contentPadding = PaddingValues(horizontal = AppSpacing.sm, vertical = 0.dp),
                                modifier = Modifier.height(AppSizes.compactButtonHeight)
                            ) {
                                Icon(
                                    Icons.Rounded.Edit,
                                    contentDescription = null,
                                    modifier = Modifier.size(AppSizes.iconSmall)
                                )
                                Spacer(modifier = Modifier.width(AppSpacing.xxs))
                                Text("Fächer", style = MaterialTheme.typography.labelMedium)
                            }
                            TextButton(
                                onClick = { onRenameProfile(activeProfile) },
                                contentPadding = PaddingValues(horizontal = AppSpacing.sm, vertical = 0.dp),
                                modifier = Modifier.height(AppSizes.compactButtonHeight)
                            ) {
                                Icon(
                                    Icons.Rounded.DriveFileRenameOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(AppSizes.iconSmall)
                                )
                                Spacer(modifier = Modifier.width(AppSpacing.xxs))
                                Text("Umbenennen", style = MaterialTheme.typography.labelMedium)
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            TextButton(
                                onClick = { onDeleteProfile(activeProfile) },
                                contentPadding = PaddingValues(horizontal = AppSpacing.sm, vertical = 0.dp),
                                modifier = Modifier.height(AppSizes.compactButtonHeight)
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(AppSizes.iconSmall)
                                )
                                Spacer(modifier = Modifier.width(AppSpacing.xxs))
                                Text(
                                    "Löschen",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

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
                Spacer(modifier = Modifier.weight(1f))
                TextButton(
                    onClick = onSwitchToWeb,
                    contentPadding = PaddingValues(horizontal = AppSpacing.sm, vertical = 0.dp),
                    modifier = Modifier.height(AppSizes.compactButtonHeight)
                ) {
                    Text("Web-Ansicht", style = MaterialTheme.typography.labelMedium)
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.sm))

            when {
                isLoading && lessons.isEmpty() && activeProfile.isOwn -> {
                    AppSkeletonSchedule(modifier = Modifier.padding(top = AppSpacing.sm))
                }
                !activeProfile.isOwn && courses.isEmpty() -> {
                    AppStateCard(
                        icon = Icons.Rounded.BookmarkAdd,
                        title = "Keine Fächer für ${activeProfile.name}",
                        subtitle = "Wähle die Kurse von ${activeProfile.name} aus, um den Stundenplan aus deinen IServ-Daten zu filtern.",
                        actionLabel = "Fächer auswählen",
                        onAction = onEditCourses,
                        secondaryActionLabel = "Zurück zu ${ownProfile.name}",
                        onSecondaryAction = { onSelectProfile(ownProfile) },
                        modifier = Modifier.padding(top = AppSpacing.md)
                    )
                }
                !activeProfile.isOwn && !hasSharedPlanData -> {
                    AppStateCard(
                        icon = Icons.AutoMirrored.Rounded.EventNote,
                        title = "Noch keine IServ-Daten geladen",
                        subtitle = "Öffne einmal deinen Stundenplan in IServ, damit die gemeinsamen Daten für ${activeProfile.name} extrahiert werden.",
                        actionLabel = "Stundenplan in IServ öffnen",
                        onAction = onJumpToPlan,
                        secondaryActionLabel = "Zurück zu ${ownProfile.name}",
                        onSecondaryAction = { onSelectProfile(ownProfile) },
                        modifier = Modifier.padding(top = AppSpacing.md)
                    )
                }
                lessons.isEmpty() -> {
                    AppStateCard(
                        icon = Icons.AutoMirrored.Rounded.EventNote,
                        title = if (activeProfile.isOwn) "Noch kein Stundenplan geladen" else "Keine Treffer für ${activeProfile.name}",
                        subtitle = if (activeProfile.isOwn) {
                            "Aktive Kurse: ${courses.joinToString(", ")}. Öffne in IServ den Punkt „Stundenplan“, damit deine Stunden automatisch extrahiert werden."
                        } else {
                            "Aktive Kurse von ${activeProfile.name}: ${courses.joinToString(", ")}. Prüfe die Fächer oder aktualisiere den Plan in IServ."
                        },
                        actionLabel = if (activeProfile.isOwn) "Stundenplan in IServ öffnen" else "Fächer bearbeiten",
                        onAction = if (activeProfile.isOwn) onJumpToPlan else onEditCourses,
                        secondaryActionLabel = if (activeProfile.isOwn) "Kurse bearbeiten" else "Stundenplan in IServ öffnen",
                        onSecondaryAction = if (activeProfile.isOwn) onEditCourses else onJumpToPlan,
                        modifier = Modifier.padding(top = AppSpacing.md)
                    )
                }
                dayLessons.isEmpty() -> {
                    AppStateCard(
                        icon = Icons.Rounded.EventAvailable,
                        title = "Keine Stunden am $selectedDay",
                        subtitle = if (activeProfile.isOwn) {
                            "Für deine ausgewählten Kurse stehen an diesem Wochentag keine Einträge im aktuellen Plan."
                        } else {
                            "Für ${activeProfile.name} stehen am $selectedDay keine Einträge im aktuellen Plan."
                        },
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
                        if (activeProfile.isOwn && selectedDay.startsWith("Mittwoch", ignoreCase = true)) {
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
                        items(dayLessons) { lesson ->
                            NativeLessonCard(lesson)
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
private fun NativeLessonCard(lesson: Lesson) {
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

    val timeInfo = remember(lesson.period) {
        PlanParser.resolvePeriodTime(lesson.period)
    }
    val cleanedRoom = remember(lesson.room) {
        lesson.room.replace("(???)", "").replace("???", "").trim()
    }
    val cleanedInfo = remember(lesson.info) {
        lesson.info.replace("(???)", "")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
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
            Surface(
                modifier = Modifier.width(78.dp),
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
                    if (timeInfo.startTime.isNotBlank()) {
                        Text(
                            text = timeInfo.startTime,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            textDecoration = if (isCancelled) TextDecoration.LineThrough else TextDecoration.None,
                            color = accent,
                            maxLines = 1
                        )
                        if (timeInfo.endTime.isNotBlank()) {
                            Text(
                                text = "bis ${timeInfo.endTime}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        if (timeInfo.periodLabel.isNotBlank()) {
                            Text(
                                text = timeInfo.periodLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = accent.copy(alpha = 0.9f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Text(
                            text = timeInfo.periodLabel.ifBlank { lesson.period.ifBlank { "-" } },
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
    profilesEnabled: Boolean,
    originalIservMode: Boolean,
    redditMemesEnabled: Boolean,
    redditWordFilterEnabled: Boolean,
    memeSubreddits: List<String>,
    courses: List<String>,
    wednesdayAbConfig: WednesdayAbConfig,
    holidays: List<HolidayPeriod>,
    communicationDemoMode: Boolean,
    widgetDemoMode: Boolean,
    communicationFaultMode: CommunicationFaultMode,
    debugPlanTimeOverrideMinutes: Int? = null,
    onDebugPlanTimeOverrideChange: (Int?) -> Unit = {},
    debugCardFriendsCount: Int? = null,
    onDebugCardFriendsCountChange: (Int?) -> Unit = {},
    classroomModeEnabled: Boolean,
    classroomAllowList: List<String>,
    undoWindowSeconds: Int,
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
    onDarkModeChange: (Boolean) -> Unit,
    onHideNavChange: (Boolean) -> Unit,
    onAutoNavChange: (Boolean) -> Unit,
    onProfilesEnabledChange: (Boolean) -> Unit,
    onOriginalIservModeChange: (Boolean) -> Unit,
    onCommunicationDemoModeChange: (Boolean) -> Unit,
    onWidgetDemoModeChange: (Boolean) -> Unit,
    onCommunicationFaultModeChange: (CommunicationFaultMode) -> Unit,
    onClassroomModeChange: (Boolean) -> Unit,
    onAddClassroomAllow: (String) -> Boolean,
    onRemoveClassroomAllow: (String) -> Unit,
    onUndoWindowChange: (Int) -> Unit,
    onTestScheduledSend: () -> Unit,
    onTestSnooze: () -> Unit,
    onTestDigest: () -> Unit,
    onTestBackgroundCommunication: () -> Unit,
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
    onEditCourses: () -> Unit,
    alarmFocusRequest: Int = 0,
    onAlarmFocusHandled: (Int) -> Unit = {}
) {
    val settingsScrollState = rememberScrollState()
    var alarmRowWindowTop by remember { mutableStateOf<Float?>(null) }
    var alarmRowHeightPx by remember { mutableIntStateOf(0) }
    var viewportWindowTop by remember { mutableStateOf<Float?>(null) }
    // Holds the request id currently highlighted, so a cancelled older effect cannot clear
    // the highlight of a newer repeated tap.
    var highlightRequestId by remember { mutableStateOf<Int?>(null) }
    val alarmHighlighted = highlightRequestId != null
    // Widget deep link only (request > 0): wait for the sheet layout (row, viewport and scroll
    // range measured), scroll the alarm row to the vertical middle, highlight it for 1-2 s,
    // then return to normal. Nothing happens on normal open (request stays 0).
    LaunchedEffect(alarmFocusRequest) {
        val requestId = alarmFocusRequest
        if (requestId <= 0) return@LaunchedEffect
        val layout = withTimeoutOrNull(2500) {
            snapshotFlow {
                val rowTop = alarmRowWindowTop
                val viewportTop = viewportWindowTop
                if (
                    rowTop != null && viewportTop != null && alarmRowHeightPx > 0 &&
                    settingsScrollState.viewportSize > 0 && settingsScrollState.maxValue > 0
                ) {
                    AlarmSettingsFocus.FocusLayout(
                        rowWindowTop = rowTop,
                        viewportWindowTop = viewportTop,
                        rowHeight = alarmRowHeightPx,
                        viewportHeight = settingsScrollState.viewportSize,
                        maxScroll = settingsScrollState.maxValue,
                        currentScroll = settingsScrollState.value
                    )
                } else null
            }.first { it != null }
        }
        if (layout != null) {
            val target = AlarmSettingsFocus.targetFor(layout)
            if (settingsScrollState.value != target) settingsScrollState.animateScrollTo(target)
        }
        highlightRequestId = requestId
        try {
            delay(AlarmSettingsFocus.HIGHLIGHT_MILLIS)
        } finally {
            if (highlightRequestId == requestId) highlightRequestId = null
            onAlarmFocusHandled(requestId)
        }
    }
    var inDebugMenu by remember { mutableStateOf(false) }
    var inHolidayMenu by remember { mutableStateOf(false) }
    // A widget tap must always land on the alarm row, even when the sheet was left open on a
    // subpage (Developer Options / holidays). Only a new positive request resets the subpages;
    // clearing the request after the highlight (1 -> 0) never kicks the user out of a subpage.
    LaunchedEffect(alarmFocusRequest) {
        if (alarmFocusRequest > 0) {
            inDebugMenu = false
            inHolidayMenu = false
        }
    }
    var allowListInput by remember { mutableStateOf("") }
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
                    .onGloballyPositioned { coords -> viewportWindowTop = coords.positionInRoot().y }
                    .verticalScroll(settingsScrollState)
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
                        icon = Icons.Rounded.VisibilityOff,
                        title = "IServ-Sidebar ausblenden",
                        subtitle = "Mehr Platz für den Plan auf kleineren Bildschirmen",
                        checked = hideNav,
                        onCheckedChange = onHideNavChange
                    )

                    AppSettingsToggleRow(
                        icon = Icons.AutoMirrored.Rounded.DirectionsRun,
                        title = "Automatisch zum Stundenplan",
                        subtitle = "Nach dem Login direkt zum Plan springen",
                        checked = autoNav,
                        onCheckedChange = onAutoNavChange
                    )

                    AppSettingsToggleRow(
                        icon = Icons.Rounded.Group,
                        title = "Freundesprofile",
                        subtitle = "Profilauswahl in Mein Plan anzeigen, um Pläne von Freunden zu sehen",
                        checked = profilesEnabled,
                        onCheckedChange = onProfilesEnabledChange
                    )

                    Spacer(modifier = Modifier.height(AppSpacing.md))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(AppSpacing.md))

                    Text(
                        text = "KOMMUNIKATION",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.xs))

                    AppSettingsToggleRow(
                        icon = Icons.Rounded.NotificationsActive,
                        title = "Unterrichtsmodus / Pausen-Digest",
                        subtitle = "Hält Mail- und Kanal-Hinweise im Unterricht zurück und bündelt sie in der Pause",
                        checked = classroomModeEnabled,
                        onCheckedChange = onClassroomModeChange
                    )

                    AnimatedVisibility(
                        visible = classroomModeEnabled,
                        enter = expandVertically(tween(AppAnim.fastMs)) + fadeIn(tween(AppAnim.fastMs)),
                        exit = shrinkVertically(tween(AppAnim.fastMs)) + fadeOut(tween(AppAnim.fastMs))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            Text(
                                text = "Absender, die nie zurückgehalten werden (z. B. Sekretariat):",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (classroomAllowList.isNotEmpty()) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                                ) {
                                    classroomAllowList.forEach { sender ->
                                        InputChip(
                                            selected = false,
                                            onClick = { onRemoveClassroomAllow(sender) },
                                            label = { Text(sender) },
                                            trailingIcon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "$sender entfernen",
                                                    modifier = Modifier.size(AppSizes.iconSmall)
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                            ) {
                                OutlinedTextField(
                                    value = allowListInput,
                                    onValueChange = { allowListInput = it },
                                    placeholder = { Text("Absender erlauben") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(AppRadius.md),
                                    modifier = Modifier.weight(1f)
                                )
                                FilledTonalIconButton(onClick = {
                                    if (onAddClassroomAllow(allowListInput)) allowListInput = ""
                                }) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Absender zur Ausnahmeliste hinzufügen")
                                }
                            }
                            Text(
                                text = "Dringende Hinweise (z. B. Sicherheit) werden nie zurückgehalten.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.sm))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Rückgängig-Zeitfenster", style = MaterialTheme.typography.labelLarge)
                        Text("$undoWindowSeconds Sek.", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        (5..10).forEach { sec ->
                            FilterChip(
                                selected = undoWindowSeconds == sec,
                                onClick = { onUndoWindowChange(sec) },
                                shape = RoundedCornerShape(AppRadius.sm),
                                label = { Text("$sec s", style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                    }
                    Text(
                        text = "Die Nachricht bleibt während des Zeitfensters nur auf deinem Gerät. Das ist kein serverseitiges Zurückholen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                    val alarmHighlightShape = RoundedCornerShape(AppRadius.md)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                alarmRowWindowTop = coords.positionInRoot().y
                                alarmRowHeightPx = coords.size.height
                            }
                            .clip(alarmHighlightShape)
                            .background(if (alarmHighlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent)
                            .border(
                                width = if (alarmHighlighted) 1.5.dp else 0.dp,
                                color = if (alarmHighlighted) MaterialTheme.colorScheme.primary else Color.Transparent,
                                shape = alarmHighlightShape
                            )
                    ) {
                        AppSettingsToggleRow(
                            icon = if (alarmEnabled) Icons.Rounded.Alarm else Icons.Rounded.AlarmOff,
                            title = "Schul-Wecker",
                            subtitle = alarmSubtitle,
                            checked = alarmEnabled,
                            onCheckedChange = onAlarmToggle
                        )
                    }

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
                                title = "Abend-Bestätigung (${String.format(Locale.ROOT, "%02d:00", eveningHour)} Uhr)",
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
                            text = "Meine Kurse verwalten",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.sm))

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
                        text = "WIDGET-DEMO",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.xs))

                    AppSettingsToggleRow(
                        icon = Icons.Rounded.Widgets,
                        title = "Widget-Demo-Modus",
                        subtitle = "Füllt nur die Homescreen-Widgets mit Beispieldaten eines vollen Schultags: laufende Stunde, Pause, Entfall, langer Fachname und aktiver Wecker. Echte Kurse, Wecker und Uhrzeit bleiben unberührt. Ausschalten setzt alles zurück.",
                        checked = widgetDemoMode,
                        onCheckedChange = onWidgetDemoModeChange
                    )

                    Spacer(modifier = Modifier.height(AppSpacing.md))

                    Text(
                        text = "KOMMUNIKATION & DEMO",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.xs))

                    AppSettingsToggleRow(
                        icon = Icons.Rounded.Chat,
                        title = "Demo-Modus",
                        subtitle = "Zeigt realistische Beispieldaten für Mail & Kanäle. Es wird nichts an IServ gesendet.",
                        checked = communicationDemoMode,
                        onCheckedChange = onCommunicationDemoModeChange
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

                    var showPrinterTestDialog by remember { mutableStateOf(false) }
                    OutlinedButton(
                        onClick = { showPrinterTestDialog = true },
                        shape = RoundedCornerShape(AppRadius.md),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(AppSizes.buttonHeight)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Print,
                            contentDescription = null,
                            modifier = Modifier.size(AppSizes.iconMedium)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                        Text("Drucker testen (IPP)", style = MaterialTheme.typography.titleSmall)
                    }
                    if (showPrinterTestDialog) {
                        PrinterTestDialog(onDismiss = { showPrinterTestDialog = false })
                    }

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
                            text = "Abend-Bestätigung (${String.format(Locale.ROOT, "%02d:00", eveningHour)}) testen",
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

                    Spacer(modifier = Modifier.height(AppSpacing.sm))

                    if (isDebuggable) {
                        OutlinedButton(
                            onClick = onTestBackgroundCommunication,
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
                            Text("Hintergrund-Test planen (120 s)", style = MaterialTheme.typography.titleSmall)
                        }
                        Text(
                            text = "Plant Demo-Senden, Snooze und Erinnerung gemeinsam in 120 Sekunden.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(AppSpacing.md))
                        Text(
                            text = "FAULT-INJECTION (NUR DEBUG-BUILD, NUR DEMO)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(AppSpacing.xs))
                        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                            CommunicationFaultMode.values().forEach { mode ->
                                FilterChip(
                                    selected = communicationFaultMode == mode,
                                    onClick = { onCommunicationFaultModeChange(mode) },
                                    label = { Text(mode.label) }
                                )
                            }
                        }
                        Text(
                            text = "Gilt für alle geplanten Demo-Versände, bis du wieder Aus wählst. FAILED = sofort fehlgeschlagen, UNKNOWN = Zustellung unklar.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(AppSpacing.md))
                        Text(
                            text = "PLAN-UHRZEIT-OVERRIDE (NUR DEBUG, NUR PLAN-UI)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(AppSpacing.xs))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            listOf(
                                "Aus" to null,
                                "08:15" to (8 * 60 + 15),
                                "10:30" to (10 * 60 + 30),
                                "16:00" to (16 * 60)
                            ).forEach { (label, mins) ->
                                FilterChip(
                                    selected = debugPlanTimeOverrideMinutes == mins,
                                    onClick = { onDebugPlanTimeOverrideChange(mins) },
                                    label = { Text(label) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(AppSpacing.md))
                        Text(
                            text = "FREUNDE-FIXTURE (NUR DEBUG, NUR FACHKARTEN)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(AppSpacing.xs))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            listOf(null, 0, 1, 3, 5, 8, 12).forEach { count ->
                                FilterChip(
                                    selected = debugCardFriendsCount == count,
                                    onClick = { onDebugCardFriendsCountChange(count) },
                                    label = { Text(count?.toString() ?: "Aus") }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.sm))

                    OutlinedButton(
                        onClick = onTestScheduledSend,
                        shape = RoundedCornerShape(AppRadius.md),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(AppSizes.buttonHeight)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(AppSizes.iconMedium)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                        Text("Geplante Nachricht (5 s) testen", style = MaterialTheme.typography.titleSmall)
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.sm))

                    OutlinedButton(
                        onClick = onTestSnooze,
                        shape = RoundedCornerShape(AppRadius.md),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(AppSizes.buttonHeight)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AvTimer,
                            contentDescription = null,
                            modifier = Modifier.size(AppSizes.iconMedium)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                        Text("Snooze (5 s) testen", style = MaterialTheme.typography.titleSmall)
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.sm))

                    OutlinedButton(
                        onClick = onTestDigest,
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
                        Text("Pausen-Digest testen", style = MaterialTheme.typography.titleSmall)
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
