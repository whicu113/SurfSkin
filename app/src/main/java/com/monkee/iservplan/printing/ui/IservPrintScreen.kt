package com.monkee.iservplan.printing.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.monkee.iservplan.printing.core.PrintConfirmationFormatter
import com.monkee.iservplan.printing.core.PrinterProfileFamilyGrouper
import com.monkee.iservplan.printing.ipp.IppClient
import com.monkee.iservplan.printing.ipp.IppQueryOutcome
import com.monkee.iservplan.printing.iserv.*
import com.monkee.iservplan.printing.security.SharedPreferencesTofuPinStore
import com.monkee.iservplan.ui.components.AppStateCard
import com.monkee.iservplan.ui.components.TagesbandScreenHeader
import com.monkee.iservplan.ui.components.tagesbandAccentsForKeys
import com.monkee.iservplan.ui.theme.AppRadius
import com.monkee.iservplan.ui.theme.AppSpacing
import com.monkee.iservplan.ui.theme.TagesbandDimens
import com.monkee.iservplan.ui.theme.TagesbandTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Main Jetpack Compose screen for the SurfSkin IServ printer overview.
 *
 * Uses the existing authenticated WebView via [IservPrintSession].
 * Never creates a second WebView, never constructs HTTP POSTs, and never sends
 * IPP print jobs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IservPrintScreen(
    session: IservPrintSession,
    currentWebUrl: String = "",
    onOpenIservWeb: () -> Unit,
    onOpenIservFiles: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDebugBuild = remember(context) {
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }
    val scope = rememberCoroutineScope()

    var pageState by remember { mutableStateOf(IservPrintPageState()) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedRuntimeValue by remember { mutableStateOf<String?>(null) }
    var copies by remember { mutableIntStateOf(1) }
    var activeGroupKey by remember { mutableStateOf<String?>(null) }
    var confirmProfile by remember { mutableStateOf<IservPrintProfile?>(null) }
    var confirmToken by remember { mutableStateOf<SubmitConfirmationToken?>(null) }
    val submitGate = remember { PrintSubmitGate() }
    var showDebugPanel by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var refreshError by remember { mutableStateOf<String?>(null) }
    var userConfirmedGroups by remember { mutableStateOf<Map<String, Set<String>>>(emptyMap()) }

    // Manual IPP URIs/outcomes stay ephemeral; TOFU pins persist per printer host:port
    // so a later certificate change is detected across sessions.
    val pinStore = remember(context) { SharedPreferencesTofuPinStore(context) }
    val ippClient = remember(pinStore) { IppClient(pinStore = pinStore) }
    var manualIppUris by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var ippOutcomes by remember { mutableStateOf<Map<String, IppQueryOutcome>>(emptyMap()) }
    var queryingGroupKey by remember { mutableStateOf<String?>(null) }

    fun refreshFromWebView() {
        if (isRefreshing) return
        isRefreshing = true
        refreshError = null
        session.readPageState { next ->
            submitGate.advanceContextEpoch()
            confirmProfile = null
            confirmToken = null
            pageState = next
            copies = next.copiesValue
            val preselected = next.profiles.firstOrNull { it.isSelected }?.runtimeValue
            selectedRuntimeValue = preselected
            refreshError = when {
                next.extractionError.isNullOrBlank() -> null
                next.extractionError.contains("WebView", ignoreCase = true) ->
                    "Die IServ-Seite ist noch nicht bereit. Bitte versuche es erneut."
                else ->
                    "Der Druckauftrag konnte nicht gelesen werden. Bitte prüfe die IServ-Seite und versuche es erneut."
            }
            isRefreshing = false
        }
    }

    LaunchedEffect(currentWebUrl) {
        refreshFromWebView()
    }

    val groups = remember(pageState.profiles, userConfirmedGroups) {
        PrinterProfileFamilyGrouper.group(pageState.profiles, userConfirmedGroups)
    }

    val filteredGroups = remember(groups, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) groups
        else groups.filter { g ->
            g.displayName.lowercase().contains(q) ||
                g.room.lowercase().contains(q) ||
                g.profiles.any { p ->
                    p.label.lowercase().contains(q) ||
                        p.encodedOptions.asLabels().any { it.lowercase().contains(q) }
                }
        }
    }

    val groupsByRoom = remember(filteredGroups) {
        filteredGroups.groupBy { it.room.ifBlank { "Ohne Raum" } }
    }

    val activeGroup = remember(groups, activeGroupKey) {
        activeGroupKey?.let { key -> groups.firstOrNull { it.groupKey == key } }
    }

    fun buildDiagnostics(): IservPrintDiagnostics {
        val suggested = groups.count { it.status == GroupingStatus.SUGGESTED_PROFILE_FAMILY }
        val singles = groups.count { it.status == GroupingStatus.UNRESOLVED }
        val currentIppKey = activeGroupKey
        val ippMappingStatus = if (currentIppKey != null && !manualIppUris[currentIppKey].isNullOrBlank()) {
            "Manuell zugeordnet"
        } else {
            "Nicht zugeordnet"
        }
        val lastIppStatus = currentIppKey?.let { key ->
            val out = ippOutcomes[key]
            when {
                out == null -> "Keine Abfrage"
                out.isSuccess -> "Erfolgreich (nur lesend)"
                out.pinChallenge != null -> "Zertifikatsprüfung offen"
                !out.errorMessage.isNullOrBlank() -> "Fehlgeschlagen"
                else -> "Unbekannt"
            }
        } ?: "Keine Abfrage"

        return IservPrintDiagnostics(
            dataSource = when {
                pageState.isFixturePreview -> "Fixture-Vorschau (Demo)"
                pageState.hasValidPrintContext -> "Live-IServ"
                else -> "Kein Druckkontext"
            },
            pageType = if (pageState.isPrintPageDetected) "IServ-Druckseite" else "Kein Druckkontext",
            isJobPathDetected = pageState.isPrintPageDetected,
            hasPrinterChoiceTable = pageState.hasPrinterChoiceTable,
            roomCount = pageState.rooms.size,
            totalProfileCount = pageState.profiles.size,
            hiddenProfileCount = pageState.profiles.count { it.isHiddenByIserv },
            ispHideProfileCount = pageState.profiles.count { it.hasIspHide },
            suggestedFamilyCount = suggested,
            singleProfileCount = singles,
            parserStatus = if (pageState.extractionError == null) "OK" else "Fehler",
            extractionError = pageState.extractionError,
            ippMappingStatus = ippMappingStatus,
            lastIppQueryStatus = lastIppStatus,
            isFixturePreview = pageState.isFixturePreview
        )
    }

    fun loadLocalFixturePreview() {
        if (!isDebugBuild) return
        try {
            val json = context.assets.open("iserv_print/profiles.json").bufferedReader().use { it.readText() }
            val preview = IservPrintParser.parseProfilesFixtureJson(json)
            submitGate.advanceContextEpoch()
            confirmProfile = null
            confirmToken = null
            ippOutcomes = emptyMap()
            pageState = preview
            copies = preview.copiesValue
            selectedRuntimeValue = null
            activeGroupKey = null
            refreshError = null
            isRefreshing = false
            Toast.makeText(context, "DEMO – lokale Testdaten geladen", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Fixture-Asset konnte nicht geladen werden", Toast.LENGTH_SHORT).show()
        }
    }

    fun queryIppForGroup(groupKey: String, confirmedFingerprint: String?) {
        if (pageState.isFixturePreview) return
        val rawUri = manualIppUris[groupKey].orEmpty().trim()
        if (rawUri.isBlank()) return
        queryingGroupKey = groupKey
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                ippClient.getPrinterAttributes(rawUri, confirmedFingerprint)
            }
            ippOutcomes = ippOutcomes + (groupKey to outcome)
            queryingGroupKey = null
        }
    }

    // Confirmation dialog (mandatory before triggering IServ's native submit button)
    confirmProfile?.let { profile ->
        val confirmGroupKey = activeGroupKey
        val certificateStatus = PrintConfirmationFormatter.certificateStatus(
            manualIppUri = confirmGroupKey?.let { manualIppUris[it] }.orEmpty(),
            outcome = confirmGroupKey?.let { ippOutcomes[it] }
        )
        PrintConfirmDialog(
            profile = profile,
            copies = copies,
            pageCount = pageState.pageCount,
            costText = pageState.costText,
            externalIpWarning = pageState.externalIpWarning,
            certificateStatus = certificateStatus,
            isFixturePreview = pageState.isFixturePreview,
            onConfirmSend = {
                val token = confirmToken
                confirmProfile = null
                confirmToken = null
                submitGate.requestSubmit(
                    confirmed = true,
                    isFixturePreview = pageState.isFixturePreview,
                    profile = profile,
                    copies = copies,
                    token = token
                ) {
                    session.selectProfile(profile.runtimeValue) { selectedOk ->
                        if (!selectedOk) {
                            submitGate.resetAfterCompletion()
                            Toast.makeText(context, "Druckprofil konnte im IServ-Formular nicht gesetzt werden.", Toast.LENGTH_SHORT).show()
                            return@selectProfile
                        }
                        session.setCopies(copies) { copiesOk ->
                            if (!copiesOk) {
                                submitGate.resetAfterCompletion()
                                Toast.makeText(context, "Kopienanzahl konnte im IServ-Formular nicht gesetzt werden.", Toast.LENGTH_SHORT).show()
                                return@setCopies
                            }
                            session.triggerNativePrintSubmit { submitted ->
                                submitGate.resetAfterCompletion()
                                if (submitted) {
                                    Toast.makeText(context, "IServ-Druckauftrag übermittelt.", Toast.LENGTH_SHORT).show()
                                    onOpenIservWeb()
                                } else {
                                    Toast.makeText(context, "Bitte über die native IServ-Seite drucken.", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                }
            },
            onOpenNativeWebView = {
                submitGate.cancelConfirmation()
                confirmProfile = null
                confirmToken = null
                onOpenIservWeb()
            },
            onDismiss = {
                submitGate.cancelConfirmation()
                confirmProfile = null
                confirmToken = null
            }
        )
    }

    if (activeGroup != null) {
        val groupKey = activeGroup.groupKey
        PrinterProfileDetailScreen(
            group = activeGroup,
            pageState = pageState,
            selectedRuntimeValue = selectedRuntimeValue,
            copies = copies,
            manualIppUri = manualIppUris[groupKey].orEmpty(),
            ippOutcome = ippOutcomes[groupKey],
            isQueryingIpp = queryingGroupKey == groupKey,
            isDebugBuild = isDebugBuild,
            onBack = { activeGroupKey = null },
            onSelectProfile = { profile ->
                submitGate.cancelConfirmation()
                confirmToken = null
                selectedRuntimeValue = profile.runtimeValue
                if (!pageState.isFixturePreview) {
                    session.selectProfile(profile.runtimeValue) { }
                }
            },
            onCopiesChange = { nextCopies ->
                submitGate.cancelConfirmation()
                confirmToken = null
                val clamped = nextCopies.coerceIn(pageState.copiesMin, pageState.copiesMax)
                copies = clamped
                if (!pageState.isFixturePreview) {
                    session.setCopies(clamped) { }
                }
            },
            onConfirmPrintRequest = { profile ->
                confirmToken = submitGate.prepareConfirmation(
                    profile = profile,
                    copies = copies,
                    isFixturePreview = pageState.isFixturePreview
                )
                if (confirmToken != null) {
                    confirmProfile = profile
                }
            },
            onManualIppUriChange = { uri ->
                manualIppUris = manualIppUris + (groupKey to uri)
            },
            onQueryIpp = { fp -> queryIppForGroup(groupKey, fp) },
            onConfirmFamilyGrouping = {
                val values = activeGroup.profiles.map { it.runtimeValue }.toSet()
                userConfirmedGroups = userConfirmedGroups + (activeGroup.displayName to values)
            },
            onOpenNativeWebView = onOpenIservWeb,
            modifier = modifier
        )
        return
    }

    val tb = TagesbandTheme.colors
    Column(modifier = modifier.fillMaxSize().background(tb.background)) {
        // Screen header
        TagesbandScreenHeader(
            title = "Drucken",
            subtitle = when {
                pageState.isFixturePreview -> "Demo-Vorschau · ${groups.size} Gruppen"
                pageState.hasValidPrintContext -> "${groups.size} Druckergruppen"
                else -> "Kein aktiver Druckauftrag"
            },
            leading = {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Zurück", tint = tb.ink)
                }
            },
            actions = {
                if (isDebugBuild) {
                    IconButton(onClick = { showDebugPanel = !showDebugPanel }) {
                        Icon(
                            imageVector = Icons.Rounded.BugReport,
                            contentDescription = "Entwicklerdiagnose umschalten",
                            tint = tb.ink
                        )
                    }
                }
            }
        )

        if (!pageState.hasValidPrintContext) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(AppSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AppStateCard(
                    icon = Icons.Rounded.Print,
                    title = "Kein Dokument zum Drucken",
                    subtitle = "Öffne in IServ ein Dokument und starte dort den Druckvorgang.",
                    actionLabel = "Dokument in IServ öffnen",
                    onAction = onOpenIservFiles,
                    secondaryActionLabel = "Erneut prüfen",
                    onSecondaryAction = { refreshFromWebView() },
                    secondaryActionLoading = isRefreshing
                )

                if (!refreshError.isNullOrBlank()) {
                    Text(
                        text = refreshError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = AppSpacing.lg)
                    )
                }

                if (isDebugBuild && showDebugPanel) {
                    IservPrintDebugPanel(
                        diagnostics = buildDiagnostics(),
                        canQueryIpp = false,
                        onRescanDom = { refreshFromWebView() },
                        onRegroup = { userConfirmedGroups = userConfirmedGroups.toMap() },
                        onShowAllPrinters = {
                            session.showAllPrinters { refreshFromWebView() }
                        },
                        onLoadFixturePreview = { loadLocalFixturePreview() },
                        onQueryIpp = { },
                        onCopyDiagnostics = {
                            copyRedactedDiagnostics(context, buildDiagnostics().toRedactedReport())
                        },
                        onResetView = {
                            pageState = IservPrintPageState()
                            activeGroupKey = null
                            selectedRuntimeValue = null
                        }
                    )
                }
            }
            return
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                horizontal = TagesbandDimens.sidePadding,
                vertical = AppSpacing.sm
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            // Fixture preview banner
            if (pageState.isFixturePreview) {
                item {
                    Surface(
                        shape = RoundedCornerShape(AppRadius.md),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "DEMO – lokale Testdaten. Keine Netzwerkzugriffe, keine IPP-Abfragen, keine Formularübermittlung.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(AppSpacing.sm)
                        )
                    }
                }
            }

            // External IP warning
            if (!pageState.externalIpWarning.isNullOrBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(AppRadius.md),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(AppSpacing.sm),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = pageState.externalIpWarning.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            // Document metadata & cost summary
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val pagesLabel = PrintConfirmationFormatter.pagesLabel(pageState.pageCount)
                    val costLabel = PrintConfirmationFormatter.costLabel(pageState.costText)
                    Text(
                        text = "$pagesLabel · $costLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (pageState.hasAllPrintersButton && pageState.isAllPrintersButtonVisible && !pageState.isFixturePreview) {
                        TextButton(
                            onClick = {
                                session.showAllPrinters { ok ->
                                    if (ok) refreshFromWebView()
                                }
                            }
                        ) {
                            Text("Alle Drucker anzeigen")
                        }
                    }
                }
            }

            // Search bar
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Drucker, Raum oder Variante suchen…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Debug panel (Debug builds only)
            if (isDebugBuild && showDebugPanel) {
                item {
                    IservPrintDebugPanel(
                        diagnostics = buildDiagnostics(),
                        canQueryIpp = false,
                        onRescanDom = { refreshFromWebView() },
                        onRegroup = { userConfirmedGroups = userConfirmedGroups.toMap() },
                        onShowAllPrinters = {
                            if (!pageState.isFixturePreview) {
                                session.showAllPrinters { refreshFromWebView() }
                            }
                        },
                        onLoadFixturePreview = { loadLocalFixturePreview() },
                        onQueryIpp = { },
                        onCopyDiagnostics = {
                            copyRedactedDiagnostics(context, buildDiagnostics().toRedactedReport())
                        },
                        onResetView = {
                            activeGroupKey = null
                            selectedRuntimeValue = null
                            searchQuery = ""
                            refreshFromWebView()
                        }
                    )
                }
            }

            // Room-structured printer family cards
            groupsByRoom.forEach { (roomName, roomGroups) ->
                item(key = "room_$roomName") {
                    Text(
                        text = roomName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = AppSpacing.xs)
                    )
                }
                val roomAccents = tagesbandAccentsForKeys(roomGroups.map { it.displayName })
                items(
                    items = roomGroups.indices.toList(),
                    key = { roomGroups[it].groupKey }
                ) { idx ->
                    val group = roomGroups[idx]
                    IservPrinterGroupCard(
                        group = group,
                        accentColor = roomAccents[idx],
                        selectedRuntimeValue = selectedRuntimeValue,
                        hasIppInfo = ippOutcomes[group.groupKey]?.isSuccess == true,
                        onClick = { activeGroupKey = group.groupKey }
                    )
                }
            }
        }
    }
}

private fun copyRedactedDiagnostics(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText("SurfSkin Druck-Diagnose", text))
    Toast.makeText(context, "Anonymisierte Diagnose kopiert", Toast.LENGTH_SHORT).show()
}
