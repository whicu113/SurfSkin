package com.monkee.iservplan.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.monkee.iservplan.cases.ItemCatalog
import com.monkee.iservplan.cases.OpenTrade
import com.monkee.iservplan.cases.OpenTradeStatus
import com.monkee.iservplan.cases.SimulatedTradePartner
import com.monkee.iservplan.cases.TradeItemRef
import com.monkee.iservplan.cases.TradeMessageType
import com.monkee.iservplan.cases.TradeMode
import com.monkee.iservplan.cases.TradeProtocol
import com.monkee.iservplan.cases.TradeResult
import com.monkee.iservplan.cases.TradeRole
import com.monkee.iservplan.cases.TradeScreenRoute
import com.monkee.iservplan.cases.TradeUiLogic
import com.monkee.iservplan.cases.TradeWant
import com.monkee.iservplan.cases.TradeableItemGroup
import com.monkee.iservplan.cases.android.CaseViewModel
import com.monkee.iservplan.cases.android.ShareHelper
import com.monkee.iservplan.cases.android.TradeRepoResult
import com.monkee.iservplan.cases.formatCountdown
import com.monkee.iservplan.ui.components.AppStateCard
import com.monkee.iservplan.ui.components.AppStatusPill
import com.monkee.iservplan.ui.components.QrCodeView
import com.monkee.iservplan.ui.components.QrScannerView
import com.monkee.iservplan.ui.theme.AppRadius
import com.monkee.iservplan.ui.theme.AppSizes
import com.monkee.iservplan.ui.theme.AppSpacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun TradeOverlay(
    caseViewModel: CaseViewModel,
    initialRoute: TradeScreenRoute,
    onClose: () -> Unit
) {
    val uiState by caseViewModel.uiState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var route by remember(initialRoute) { mutableStateOf(initialRoute) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        caseViewModel.cleanupExpiredTrades(System.currentTimeMillis())
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    BackHandler {
        if (route is TradeScreenRoute.Hub) {
            onClose()
        } else {
            actionError = null
            route = TradeScreenRoute.Hub
        }
    }

    fun handleIncomingPayload(raw: String) {
        actionError = null
        route = TradeUiLogic.routeDecodedPayload(uiState.data, raw, System.currentTimeMillis())
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .widthIn(max = AppSizes.maxContentWidth)
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (route !is TradeScreenRoute.Hub) {
                    IconButton(onClick = {
                        actionError = null
                        route = TradeScreenRoute.Hub
                    }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Zurück"
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                }
                Text(
                    text = when (route) {
                        is TradeScreenRoute.Hub -> "Tauschen (QR)"
                        is TradeScreenRoute.CreateOffer -> "Angebot erstellen"
                        is TradeScreenRoute.ScanQr -> "Trade-Code scannen"
                        is TradeScreenRoute.IncomingOffer -> "Eingehendes Angebot"
                        is TradeScreenRoute.IncomingQuickOffer -> "Schnelltausch-Angebot"
                        is TradeScreenRoute.ReviewCounter -> "Gegenangebot prüfen"
                        is TradeScreenRoute.ReviewAccept -> "Abschluss prüfen"
                        is TradeScreenRoute.ReviewReceipt -> "Quittung prüfen"
                        is TradeScreenRoute.ReviewQuickReceipt -> "Schnelltausch-Quittung"
                        is TradeScreenRoute.OutgoingQr -> (route as TradeScreenRoute.OutgoingQr).title
                        is TradeScreenRoute.TradeCompleted -> "Tausch abgeschlossen"
                        is TradeScreenRoute.TradeHistory -> "Tauschverlauf"
                        is TradeScreenRoute.ExpiredTrade -> "Angebot abgelaufen"
                        is TradeScreenRoute.InvalidTrade -> "Ungültiger Trade"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(onClick = onClose) {
                    Icon(imageVector = Icons.Rounded.Close, contentDescription = "Schließen")
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (actionError != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                    shape = RoundedCornerShape(AppRadius.md)
                ) {
                    Text(
                        text = actionError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(AppSpacing.md)
                    )
                }
            }

            // Debug-only simulated second player helper bar (in-memory only)
            val simPartner = uiState.simulatedPartnerData
            if (simPartner != null) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(AppRadius.md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs)
                ) {
                    Column(
                        modifier = Modifier.padding(AppSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        Text(
                            text = "DEBUG: Simulierter Zweitspieler aktiv (${simPartner.instances.size} Items)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                            val outgoing = route as? TradeScreenRoute.OutgoingQr
                            if (outgoing != null && !outgoing.isCompletedReceipt) {
                                Button(
                                    onClick = {
                                        val now = System.currentTimeMillis()
                                        SimulatedTradePartner.respondToIncomingPayload(simPartner, outgoing.payload, now)
                                            .onSuccess { (nextPartner, replyPayload) ->
                                                caseViewModel.updateSimulatedPartnerData(nextPartner, now)
                                                handleIncomingPayload(replyPayload)
                                            }
                                            .onFailure { err ->
                                                actionError = err.message ?: "Simulationsfehler"
                                            }
                                    },
                                    shape = RoundedCornerShape(AppRadius.md)
                                ) {
                                    Text("Sim-Partner antworten lassen", style = MaterialTheme.typography.labelMedium)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        val now = System.currentTimeMillis()
                                        when (val res = SimulatedTradePartner.createOfferFromPartner(simPartner, now)) {
                                            is TradeResult.Error -> actionError = TradeUiLogic.tradeErrorMessage(res.error)
                                            is TradeResult.Success -> {
                                                caseViewModel.updateSimulatedPartnerData(res.updatedData, now)
                                                handleIncomingPayload(res.value.second)
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(AppRadius.md)
                                ) {
                                    Text("Sim-OFFER empfangen", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(AppSpacing.md),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
                when (val current = route) {
                    is TradeScreenRoute.Hub -> {
                        TradeHubContent(
                            openTrades = uiState.data.openTrades,
                            historyCount = uiState.data.tradeHistory.size,
                            nowMs = nowMs,
                            isTrading = uiState.isTrading,
                            onCreateOffer = {
                                actionError = null
                                route = TradeScreenRoute.CreateOffer()
                            },
                            onScan = {
                                actionError = null
                                route = TradeScreenRoute.ScanQr()
                            },
                            onHistory = {
                                actionError = null
                                route = TradeScreenRoute.TradeHistory
                            },
                            onShowOutgoing = { open ->
                                val payload = open.lastOutgoingPayload
                                if (payload == null) {
                                    actionError = "Keine gespeicherte Nachricht für diesen offenen Tausch vorhanden."
                                } else {
                                    route = TradeScreenRoute.OutgoingQr(
                                        title = when (open.status) {
                                            OpenTradeStatus.OFFER_SENT -> "Ausgehendes Angebot (OFFER)"
                                            OpenTradeStatus.COUNTER_SENT -> "Gegenangebot (COUNTER)"
                                            OpenTradeStatus.ACCEPT_SENT -> "Bestätigung (ACCEPT)"
                                        },
                                        subtitle = TradeUiLogic.openTradeStatusLabel(open.status),
                                        payload = payload,
                                        tradeId = open.tradeId,
                                        expiresAtEpochMs = open.expiresAtEpochMs
                                    )
                                }
                            },
                            onCancelTrade = { tradeId ->
                                scope.launch {
                                    when (val res = caseViewModel.cancelTrade(tradeId)) {
                                        is TradeRepoResult.TradeFailed -> actionError = res.message
                                        is TradeRepoResult.SaveFailed -> actionError = res.message
                                        else -> actionError = null
                                    }
                                }
                            }
                        )
                    }

                    is TradeScreenRoute.CreateOffer -> {
                        val tradeableGroups = remember(uiState.data.instances) {
                            TradeUiLogic.groupTradeableInventory(uiState.data.instances)
                        }
                        when (current.mode) {
                            null -> {
                                ChooseTradeModeContent(
                                    onSelectMode = { chosenMode ->
                                        actionError = null
                                        route = current.copy(mode = chosenMode)
                                    }
                                )
                            }
                            TradeMode.SECURE -> {
                                CreateOfferContent(
                                    groups = tradeableGroups,
                                    selectedIds = current.selectedInstanceIds,
                                    isTrading = uiState.isTrading,
                                    onSelectionChange = { nextIds ->
                                        route = current.copy(selectedInstanceIds = nextIds)
                                    },
                                    onConfirm = {
                                        scope.launch {
                                            when (val res = caseViewModel.createTradeOffer(current.selectedInstanceIds)) {
                                                null -> Unit
                                                is TradeRepoResult.TradeFailed -> actionError = res.message
                                                is TradeRepoResult.SaveFailed -> actionError = res.message
                                                is TradeRepoResult.Success -> {
                                                    actionError = null
                                                    val (msg, payload) = res.value
                                                    route = TradeScreenRoute.OutgoingQr(
                                                        title = "Angebot (OFFER)",
                                                        subtitle = "Zeige diesen QR-Code deinem Tauschpartner.",
                                                        payload = payload,
                                                        tradeId = msg.tradeId,
                                                        expiresAtEpochMs = msg.expiresAtEpochMs
                                                    )
                                                }
                                            }
                                        }
                                    }
                                )
                            }
                            TradeMode.QUICK -> {
                                CreateQuickOfferContent(
                                    groups = tradeableGroups,
                                    selectedIds = current.selectedInstanceIds,
                                    wants = current.wants,
                                    isTrading = uiState.isTrading,
                                    onSelectionChange = { nextIds ->
                                        route = current.copy(selectedInstanceIds = nextIds)
                                    },
                                    onWantsChange = { nextWants ->
                                        route = current.copy(wants = nextWants)
                                    },
                                    onConfirm = {
                                        scope.launch {
                                            when (val res = caseViewModel.createQuickTradeOffer(current.selectedInstanceIds, current.wants)) {
                                                null -> Unit
                                                is TradeRepoResult.TradeFailed -> actionError = res.message
                                                is TradeRepoResult.SaveFailed -> actionError = res.message
                                                is TradeRepoResult.Success -> {
                                                    actionError = null
                                                    val (msg, payload) = res.value
                                                    route = TradeScreenRoute.OutgoingQr(
                                                        title = "Schnelltausch-Angebot (OFFER)",
                                                        subtitle = "Zeige diesen QR-Code deinem Tauschpartner (Scan 1 von 2).",
                                                        payload = payload,
                                                        tradeId = msg.tradeId,
                                                        expiresAtEpochMs = msg.expiresAtEpochMs
                                                    )
                                                }
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }

                    is TradeScreenRoute.IncomingQuickOffer -> {
                        IncomingQuickOfferContent(
                            route = current,
                            isTrading = uiState.isTrading,
                            onConfirm = {
                                scope.launch {
                                    when (val res = caseViewModel.acceptQuickOffer(current.offer, current.selectedInstanceIds)) {
                                        null -> Unit
                                        is TradeRepoResult.TradeFailed -> actionError = res.message
                                        is TradeRepoResult.SaveFailed -> actionError = res.message
                                        is TradeRepoResult.Success -> {
                                            actionError = null
                                            val (msg, payload) = res.value
                                            route = TradeScreenRoute.OutgoingQr(
                                                title = "Schnelltausch-Quittung (RECEIPT)",
                                                subtitle = "Der Tausch ist bei dir sofort ausgeführt! Zeige diese Quittung Spieler A (Scan 2 von 2).",
                                                payload = payload,
                                                tradeId = msg.tradeId,
                                                expiresAtEpochMs = null,
                                                isCompletedReceipt = true
                                            )
                                        }
                                    }
                                }
                            },
                            onReject = { route = TradeScreenRoute.Hub }
                        )
                    }

                    is TradeScreenRoute.ReviewQuickReceipt -> {
                        BothSidesReviewContent(
                            headline = "Schnelltausch-Quittung bestätigen",
                            description = "Dein Tauschpartner hat die gewünschten Items geliefert und seinen Teil bereits getauscht. Prüfe beide Seiten und schließe den Tausch ab.",
                            giveItems = current.receipt.initiatorItems,
                            receiveItems = current.receipt.responderItems,
                            confirmLabel = "Schnelltausch abschließen",
                            isTrading = uiState.isTrading,
                            onConfirm = {
                                scope.launch {
                                    when (val res = caseViewModel.finalizeQuickAsInitiator(current.receipt)) {
                                        null -> Unit
                                        is TradeRepoResult.TradeFailed -> actionError = res.message
                                        is TradeRepoResult.SaveFailed -> actionError = res.message
                                        is TradeRepoResult.Success -> {
                                            actionError = null
                                            route = TradeScreenRoute.TradeCompleted(
                                                record = res.value,
                                                receiptPayload = null
                                            )
                                        }
                                    }
                                }
                            },
                            onCancel = { route = TradeScreenRoute.Hub }
                        )
                    }

                    is TradeScreenRoute.ScanQr -> {
                        ScanTradeContent(
                            onPayloadReceived = { handleIncomingPayload(it) },
                            onError = { actionError = it }
                        )
                    }

                    is TradeScreenRoute.IncomingOffer -> {
                        val tradeableGroups = remember(uiState.data.instances) {
                            TradeUiLogic.groupTradeableInventory(uiState.data.instances)
                        }
                        IncomingOfferContent(
                            offer = current.offer,
                            groups = tradeableGroups,
                            selectedIds = current.selectedCounterIds,
                            isTrading = uiState.isTrading,
                            onSelectionChange = { nextIds ->
                                route = current.copy(selectedCounterIds = nextIds)
                            },
                            onConfirmCounter = {
                                scope.launch {
                                    when (val res = caseViewModel.createCounterOffer(current.offer, current.selectedCounterIds)) {
                                        null -> Unit
                                        is TradeRepoResult.TradeFailed -> actionError = res.message
                                        is TradeRepoResult.SaveFailed -> actionError = res.message
                                        is TradeRepoResult.Success -> {
                                            actionError = null
                                            val (msg, payload) = res.value
                                            route = TradeScreenRoute.OutgoingQr(
                                                title = "Gegenangebot (COUNTER)",
                                                subtitle = "Zeige diesen QR-Code Spieler A zur Prüfung.",
                                                payload = payload,
                                                tradeId = msg.tradeId,
                                                expiresAtEpochMs = msg.expiresAtEpochMs
                                            )
                                        }
                                    }
                                }
                            }
                        )
                    }

                    is TradeScreenRoute.ReviewCounter -> {
                        BothSidesReviewContent(
                            headline = "Gegenangebot prüfen",
                            description = "Prüfe beide Seiten genau. Nach deiner Bestätigung werden deine Items noch nicht gelöscht – erst nach der abschließenden Quittung.",
                            giveItems = current.counter.initiatorItems,
                            receiveItems = current.counter.responderItems,
                            confirmLabel = "Tausch bestätigen (ACCEPT)",
                            isTrading = uiState.isTrading,
                            onConfirm = {
                                scope.launch {
                                    when (val res = caseViewModel.acceptCounterOffer(current.counter)) {
                                        null -> Unit
                                        is TradeRepoResult.TradeFailed -> actionError = res.message
                                        is TradeRepoResult.SaveFailed -> actionError = res.message
                                        is TradeRepoResult.Success -> {
                                            actionError = null
                                            val (msg, payload) = res.value
                                            route = TradeScreenRoute.OutgoingQr(
                                                title = "Bestätigung (ACCEPT)",
                                                subtitle = "Zeige diesen QR-Code Spieler B für den Abschluss.",
                                                payload = payload,
                                                tradeId = msg.tradeId,
                                                expiresAtEpochMs = msg.expiresAtEpochMs
                                            )
                                        }
                                    }
                                }
                            },
                            onCancel = {
                                scope.launch {
                                    caseViewModel.cancelTrade(current.counter.tradeId)
                                    route = TradeScreenRoute.Hub
                                }
                            }
                        )
                    }

                    is TradeScreenRoute.ReviewAccept -> {
                        BothSidesReviewContent(
                            headline = "Tausch abschließen",
                            description = "Prüfe beide Seiten genau. Mit der Bestätigung wird der Tausch sofort in deinem Inventar ausgeführt und eine Quittung erzeugt.",
                            giveItems = current.accept.responderItems,
                            receiveItems = current.accept.initiatorItems,
                            confirmLabel = "Jetzt tauschen & Quittung erzeugen",
                            isTrading = uiState.isTrading,
                            onConfirm = {
                                scope.launch {
                                    when (val res = caseViewModel.finalizeAsResponder(current.accept)) {
                                        null -> Unit
                                        is TradeRepoResult.TradeFailed -> actionError = res.message
                                        is TradeRepoResult.SaveFailed -> actionError = res.message
                                        is TradeRepoResult.Success -> {
                                            actionError = null
                                            val (msg, payload) = res.value
                                            route = TradeScreenRoute.OutgoingQr(
                                                title = "Quittung (RECEIPT)",
                                                subtitle = "Der Tausch ist bei dir abgeschlossen! Zeige diese Quittung Spieler A, damit er ebenfalls abschließt.",
                                                payload = payload,
                                                tradeId = msg.tradeId,
                                                expiresAtEpochMs = null,
                                                isCompletedReceipt = true
                                            )
                                        }
                                    }
                                }
                            },
                            onCancel = {
                                scope.launch {
                                    caseViewModel.cancelTrade(current.accept.tradeId)
                                    route = TradeScreenRoute.Hub
                                }
                            }
                        )
                    }

                    is TradeScreenRoute.ReviewReceipt -> {
                        BothSidesReviewContent(
                            headline = "Quittung bestätigen",
                            description = "Dein Tauschpartner hat abgeschlossen. Prüfe beide Seiten und schließe den Tausch in deinem Inventar ab.",
                            giveItems = current.receipt.initiatorItems,
                            receiveItems = current.receipt.responderItems,
                            confirmLabel = "Tausch abschließen",
                            isTrading = uiState.isTrading,
                            onConfirm = {
                                scope.launch {
                                    when (val res = caseViewModel.finalizeAsInitiator(current.receipt)) {
                                        null -> Unit
                                        is TradeRepoResult.TradeFailed -> actionError = res.message
                                        is TradeRepoResult.SaveFailed -> actionError = res.message
                                        is TradeRepoResult.Success -> {
                                            actionError = null
                                            route = TradeScreenRoute.TradeCompleted(
                                                record = res.value,
                                                receiptPayload = null
                                            )
                                        }
                                    }
                                }
                            },
                            onCancel = {
                                route = TradeScreenRoute.Hub
                            }
                        )
                    }

                    is TradeScreenRoute.OutgoingQr -> {
                        OutgoingQrContent(
                            route = current,
                            nowMs = nowMs,
                            context = context,
                            onScanNext = { route = TradeScreenRoute.ScanQr() },
                            onDone = { route = TradeScreenRoute.Hub }
                        )
                    }

                    is TradeScreenRoute.TradeCompleted -> {
                        TradeCompletedContent(
                            route = current,
                            onShowReceiptQr = { payload ->
                                route = TradeScreenRoute.OutgoingQr(
                                    title = "Quittung (RECEIPT)",
                                    subtitle = "Gespeicherte Quittung für deinen Tauschpartner.",
                                    payload = payload,
                                    tradeId = current.record.tradeId,
                                    expiresAtEpochMs = null,
                                    isCompletedReceipt = true
                                )
                            },
                            onBackToInventory = onClose
                        )
                    }

                    is TradeScreenRoute.TradeHistory -> {
                        TradeHistoryContent(
                            records = uiState.data.tradeHistory.reversed(),
                            onShowReceipt = { rec ->
                                val payload = rec.receiptPayload ?: return@TradeHistoryContent
                                route = TradeScreenRoute.OutgoingQr(
                                    title = "Quittung (RECEIPT)",
                                    subtitle = "Gespeicherte Quittung erneut anzeigen.",
                                    payload = payload,
                                    tradeId = rec.tradeId,
                                    expiresAtEpochMs = null,
                                    isCompletedReceipt = true
                                )
                            }
                        )
                    }

                    is TradeScreenRoute.ExpiredTrade -> {
                        AppStateCard(
                            icon = Icons.Rounded.Schedule,
                            title = "Angebot abgelaufen",
                            subtitle = current.message,
                            actionLabel = "Zurück",
                            onAction = { route = TradeScreenRoute.Hub }
                        )
                    }

                    is TradeScreenRoute.InvalidTrade -> {
                        AppStateCard(
                            icon = Icons.Rounded.ErrorOutline,
                            title = current.title,
                            subtitle = current.message,
                            actionLabel = "Erneut scannen",
                            onAction = { route = TradeScreenRoute.ScanQr() }
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun HonestTradeNoticeCard() {
    Surface(
        shape = RoundedCornerShape(AppRadius.md),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(AppSizes.borderThin, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(AppSizes.iconMedium)
            )
            Text(
                text = "Kein Server – daher nicht so sicher wie ein Online-Handel. Tausche nur mit Freunden, denen du vertraust. Wer zuletzt bestätigt, trägt das Risiko.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TradeHubContent(
    openTrades: List<OpenTrade>,
    historyCount: Int,
    nowMs: Long,
    isTrading: Boolean,
    onCreateOffer: () -> Unit,
    onScan: () -> Unit,
    onHistory: () -> Unit,
    onShowOutgoing: (OpenTrade) -> Unit,
    onCancelTrade: (String) -> Unit
) {
    HonestTradeNoticeCard()

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
    ) {
        Button(
            onClick = onCreateOffer,
            shape = RoundedCornerShape(AppRadius.md)
        ) {
            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(AppSizes.iconSmall))
            Spacer(modifier = Modifier.width(AppSpacing.xs))
            Text("Angebot erstellen")
        }
        OutlinedButton(
            onClick = onScan,
            shape = RoundedCornerShape(AppRadius.md)
        ) {
            Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(AppSizes.iconSmall))
            Spacer(modifier = Modifier.width(AppSpacing.xs))
            Text("Angebot scannen")
        }
        OutlinedButton(
            onClick = onHistory,
            shape = RoundedCornerShape(AppRadius.md)
        ) {
            Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(AppSizes.iconSmall))
            Spacer(modifier = Modifier.width(AppSpacing.xs))
            Text("Tauschverlauf ($historyCount)")
        }
    }

    Text(
        text = "OFFENE TAUSCHVORGÄNGE (${openTrades.size})",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    if (openTrades.isEmpty()) {
        AppStateCard(
            icon = Icons.Rounded.SwapHoriz,
            title = "Keine offenen Trades",
            subtitle = "Erstelle ein neues Angebot oder scanne den QR-Code eines Freundes."
        )
    } else {
        openTrades.forEach { trade ->
            val remainingMs = (trade.expiresAtEpochMs - nowMs).coerceAtLeast(0L)
            Card(
                shape = RoundedCornerShape(AppRadius.lg),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(AppSizes.borderThin, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    Text(
                        text = (if (trade.mode == TradeMode.QUICK) "[Schnelltausch] " else "") +
                            TradeUiLogic.openTradeStatusLabel(trade.status),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "Restzeit: ${formatCountdown(remainingMs)} · Angebot: ${trade.initiatorItems.size} Item(s)" +
                            if (trade.responderItems.isNotEmpty()) " · Gegenangebot: ${trade.responderItems.size} Item(s)" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                        if (trade.lastOutgoingPayload != null) {
                            OutlinedButton(
                                onClick = { onShowOutgoing(trade) },
                                shape = RoundedCornerShape(AppRadius.md)
                            ) {
                                Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(AppSizes.iconSmall))
                                Spacer(modifier = Modifier.width(AppSpacing.xs))
                                Text("QR zeigen")
                            }
                        }
                        TextButton(
                            onClick = { onCancelTrade(trade.tradeId) },
                            enabled = !isTrading
                        ) {
                            Text("Abbrechen", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChooseTradeModeContent(
    onSelectMode: (TradeMode) -> Unit
) {
    HonestTradeNoticeCard()
    Text(
        text = "Tausch-Modus wählen",
        style = MaterialTheme.typography.titleMedium
    )
    Card(
        shape = RoundedCornerShape(AppRadius.lg),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(AppSizes.borderThin, MaterialTheme.colorScheme.primary)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            Text("Schnelltausch (2 Scans)", style = MaterialTheme.typography.titleSmall)
            Text(
                text = "Du wählst deine Items und deine Wunsch-Items aus dem Katalog. Dein Partner bestätigt sofort beim ersten Scan und zeigt eine Quittung (2 Scans insgesamt).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(AppSpacing.xs))
            Button(
                onClick = { onSelectMode(TradeMode.QUICK) },
                shape = RoundedCornerShape(AppRadius.md),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Schnelltausch wählen")
            }
        }
    }

    Card(
        shape = RoundedCornerShape(AppRadius.lg),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(AppSizes.borderThin, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            Text("Sicher (4 Scans)", style = MaterialTheme.typography.titleSmall)
            Text(
                text = "Klassischer Ablauf mit Gegenangebot und beidseitiger Bestätigung vor dem Abschluss.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(AppSpacing.xs))
            OutlinedButton(
                onClick = { onSelectMode(TradeMode.SECURE) },
                shape = RoundedCornerShape(AppRadius.md),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Sicher (4 Scans) wählen")
            }
        }
    }
}

@Composable
private fun HonestQuickTradeNoticeCard() {
    Surface(
        shape = RoundedCornerShape(AppRadius.md),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(AppSizes.borderThin, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(AppSizes.iconMedium)
            )
            Text(
                text = "Kein Server, nicht atomar: Im Schnelltausch tauscht dein Partner (B) sofort beim ersten Scan und du (A) erst nach dem Scan der Quittung. Tausche deshalb nur mit Freunden, denen du vertraust.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CreateQuickOfferContent(
    groups: List<TradeableItemGroup>,
    selectedIds: List<String>,
    wants: List<TradeWant>,
    isTrading: Boolean,
    onSelectionChange: (List<String>) -> Unit,
    onWantsChange: (List<TradeWant>) -> Unit,
    onConfirm: () -> Unit
) {
    HonestQuickTradeNoticeCard()
    Text(
        text = "1. DEINE ANGEBOTS-ITEMS (MAX. ${TradeProtocol.MAX_ITEMS_PER_SIDE})",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    TradeableSelectionList(
        groups = groups,
        selectedIds = selectedIds,
        onSelectionChange = onSelectionChange
    )

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

    val totalWants = wants.sumOf { it.quantity }
    Text(
        text = "2. WUNSCH-ITEMS AUS DEM KATALOG ($totalWants / ${TradeProtocol.MAX_ITEMS_PER_SIDE})",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    ItemCatalog.ITEMS.forEach { def ->
        val qty = wants.firstOrNull { it.itemId == def.id }?.quantity ?: 0
        val accent = rarityAccentColor(def.rarity)
        Card(
            shape = RoundedCornerShape(AppRadius.md),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(
                AppSizes.borderThin,
                if (qty > 0) accent else MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                ItemSilhouetteArt(
                    type = def.type,
                    accent = accent,
                    modifier = Modifier.size(48.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = def.fullName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = def.rarity.defaultDisplayName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { onWantsChange(TradeUiLogic.removeWantItem(wants, def.id)) },
                    enabled = qty > 0
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Weniger")
                }
                Text(
                    text = "$qty",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = { onWantsChange(TradeUiLogic.addWantItem(wants, def.id)) },
                    enabled = totalWants < TradeProtocol.MAX_ITEMS_PER_SIDE
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Mehr")
                }
            }
        }
    }

    Button(
        onClick = onConfirm,
        enabled = selectedIds.isNotEmpty() && wants.isNotEmpty() && !isTrading,
        shape = RoundedCornerShape(AppRadius.md),
        modifier = Modifier
            .fillMaxWidth()
            .height(AppSizes.buttonHeight)
    ) {
        Text("Schnelltausch-QR erstellen (${selectedIds.size} ↔ $totalWants)")
    }
}

@Composable
private fun IncomingQuickOfferContent(
    route: TradeScreenRoute.IncomingQuickOffer,
    isTrading: Boolean,
    onConfirm: () -> Unit,
    onReject: () -> Unit
) {
    HonestQuickTradeNoticeCard()

    if (route.errorMessage != null) {
        Surface(
            shape = RoundedCornerShape(AppRadius.md),
            color = MaterialTheme.colorScheme.errorContainer
        ) {
            Text(
                text = route.errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(AppSpacing.md)
            )
        }
    }

    Text(
        text = "DU GIBST (GEWÜNSCHT)",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.error
    )
    route.offer.wants.forEach { want ->
        val def = remember(want.itemId) { ItemCatalog.findById(want.itemId) }
        val accent = def?.let { rarityAccentColor(it.rarity) } ?: MaterialTheme.colorScheme.outline
        Card(
            shape = RoundedCornerShape(AppRadius.md),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(AppSizes.borderThin, accent.copy(alpha = 0.5f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                if (def != null) {
                    ItemSilhouetteArt(
                        type = def.type,
                        accent = accent,
                        modifier = Modifier.size(48.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${want.quantity}× ${def?.fullName ?: want.itemId}",
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = def?.rarity?.defaultDisplayName ?: "Unbekanntes Item",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    Text(
        text = "DU ERHÄLTST (${route.offer.initiatorItems.size})",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary
    )
    route.offer.initiatorItems.forEach { TradeItemRefRow(ref = it) }

    Button(
        onClick = onConfirm,
        enabled = route.errorMessage == null && route.selectedInstanceIds.isNotEmpty() && !isTrading,
        shape = RoundedCornerShape(AppRadius.md),
        modifier = Modifier
            .fillMaxWidth()
            .height(AppSizes.buttonHeight)
    ) {
        Text("Jetzt tauschen & Quittung erzeugen")
    }
    OutlinedButton(
        onClick = onReject,
        enabled = !isTrading,
        shape = RoundedCornerShape(AppRadius.md),
        modifier = Modifier
            .fillMaxWidth()
            .height(AppSizes.buttonHeight)
    ) {
        Text("Ablehnen")
    }
}

@Composable
private fun CreateOfferContent(
    groups: List<TradeableItemGroup>,
    selectedIds: List<String>,
    isTrading: Boolean,
    onSelectionChange: (List<String>) -> Unit,
    onConfirm: () -> Unit
) {
    HonestTradeNoticeCard()
    TradeableSelectionList(
        groups = groups,
        selectedIds = selectedIds,
        onSelectionChange = onSelectionChange
    )
    Button(
        onClick = onConfirm,
        enabled = selectedIds.isNotEmpty() && !isTrading,
        shape = RoundedCornerShape(AppRadius.md),
        modifier = Modifier
            .fillMaxWidth()
            .height(AppSizes.buttonHeight)
    ) {
        Text("Angebot erstellen & QR zeigen (${selectedIds.size}/${TradeProtocol.MAX_ITEMS_PER_SIDE})")
    }
}

@Composable
private fun IncomingOfferContent(
    offer: com.monkee.iservplan.cases.TradeMessage,
    groups: List<TradeableItemGroup>,
    selectedIds: List<String>,
    isTrading: Boolean,
    onSelectionChange: (List<String>) -> Unit,
    onConfirmCounter: () -> Unit
) {
    Text(
        text = "DU ERHÄLTST (${offer.initiatorItems.size})",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    offer.initiatorItems.forEach { ref ->
        TradeItemRefRow(ref = ref)
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

    Text(
        text = "DEIN GEGENANGEBOT WÄHLEN (MAX. ${TradeProtocol.MAX_ITEMS_PER_SIDE})",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    TradeableSelectionList(
        groups = groups,
        selectedIds = selectedIds,
        onSelectionChange = onSelectionChange
    )

    Button(
        onClick = onConfirmCounter,
        enabled = selectedIds.isNotEmpty() && !isTrading,
        shape = RoundedCornerShape(AppRadius.md),
        modifier = Modifier
            .fillMaxWidth()
            .height(AppSizes.buttonHeight)
    ) {
        Text("Gegenangebot erstellen (${selectedIds.size}/${TradeProtocol.MAX_ITEMS_PER_SIDE})")
    }
}

@Composable
private fun TradeableSelectionList(
    groups: List<TradeableItemGroup>,
    selectedIds: List<String>,
    onSelectionChange: (List<String>) -> Unit
) {
    if (groups.isEmpty()) {
        AppStateCard(
            icon = Icons.Rounded.SwapHoriz,
            title = "Keine handelbaren Items",
            subtitle = "Alle deine Items sind aktuell bereits in offenen Trades gesperrt."
        )
        return
    }
    Text(
        text = "Ausgewählt: ${selectedIds.size} / ${TradeProtocol.MAX_ITEMS_PER_SIDE}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    groups.forEach { group ->
        val selectedForGroup = selectedIds.count { it in group.availableInstanceIds }
        val accent = rarityAccentColor(group.item.rarity)
        Card(
            shape = RoundedCornerShape(AppRadius.md),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(
                AppSizes.borderThin,
                if (selectedForGroup > 0) accent else MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                ItemSilhouetteArt(
                    type = group.item.type,
                    accent = accent,
                    modifier = Modifier.size(52.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = group.item.fullName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${group.item.rarity.defaultDisplayName} · Verfügbar: ${group.count}×",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = {
                        onSelectionChange(
                            TradeUiLogic.removeOneInstanceOfItem(selectedIds, group.availableInstanceIds)
                        )
                    },
                    enabled = selectedForGroup > 0
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Weniger")
                }
                Text(
                    text = "$selectedForGroup",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = {
                        onSelectionChange(
                            TradeUiLogic.addOneInstanceOfItem(selectedIds, group.availableInstanceIds)
                        )
                    },
                    enabled = selectedForGroup < group.count && selectedIds.size < TradeProtocol.MAX_ITEMS_PER_SIDE
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Mehr")
                }
            }
        }
    }
}

@Composable
private fun BothSidesReviewContent(
    headline: String,
    description: String,
    giveItems: List<TradeItemRef>,
    receiveItems: List<TradeItemRef>,
    confirmLabel: String,
    isTrading: Boolean,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    Text(text = headline, style = MaterialTheme.typography.titleMedium)
    Text(
        text = description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    HonestTradeNoticeCard()

    Text(
        text = "DU GIBST (${giveItems.size})",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.error
    )
    giveItems.forEach { TradeItemRefRow(ref = it) }

    Text(
        text = "DU ERHÄLTST (${receiveItems.size})",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary
    )
    receiveItems.forEach { TradeItemRefRow(ref = it) }

    Button(
        onClick = onConfirm,
        enabled = !isTrading,
        shape = RoundedCornerShape(AppRadius.md),
        modifier = Modifier
            .fillMaxWidth()
            .height(AppSizes.buttonHeight)
    ) {
        Text(confirmLabel)
    }
    OutlinedButton(
        onClick = onCancel,
        enabled = !isTrading,
        shape = RoundedCornerShape(AppRadius.md),
        modifier = Modifier
            .fillMaxWidth()
            .height(AppSizes.buttonHeight)
    ) {
        Text("Abbrechen")
    }
}

@Composable
private fun TradeItemRefRow(ref: TradeItemRef) {
    val def = remember(ref.itemId) { ItemCatalog.findById(ref.itemId) }
    val accent = def?.let { rarityAccentColor(it.rarity) } ?: MaterialTheme.colorScheme.outline
    Card(
        shape = RoundedCornerShape(AppRadius.md),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(AppSizes.borderThin, accent.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            if (def != null) {
                ItemSilhouetteArt(
                    type = def.type,
                    accent = accent,
                    modifier = Modifier.size(48.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = def?.fullName ?: ref.itemId,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = def?.rarity?.defaultDisplayName ?: "Unbekanntes Item",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (def != null) {
                AppStatusPill(label = def.type.displayName, color = accent)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScanTradeContent(
    onPayloadReceived: (String) -> Unit,
    onError: (String) -> Unit
) {
    val context = LocalContext.current
    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            ShareHelper.readTextFromUri(context, uri)
                .onSuccess { onPayloadReceived(it) }
                .onFailure { onError(it.message ?: "Datei konnte nicht gelesen werden.") }
        }
    }

    QrScannerView(
        onResult = onPayloadReceived,
        onError = onError
    )

    Text(
        text = "ALTERNATIVE OHNE KAMERA",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
    ) {
        OutlinedButton(
            onClick = {
                openDocumentLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            },
            shape = RoundedCornerShape(AppRadius.md)
        ) {
            Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(AppSizes.iconSmall))
            Spacer(modifier = Modifier.width(AppSpacing.xs))
            Text("Datei wählen")
        }
        OutlinedButton(
            onClick = {
                ShareHelper.readFromClipboard(context)
                    .onSuccess { onPayloadReceived(it) }
                    .onFailure { onError(it.message ?: "Zwischenablage konnte nicht gelesen werden.") }
            },
            shape = RoundedCornerShape(AppRadius.md)
        ) {
            Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(AppSizes.iconSmall))
            Spacer(modifier = Modifier.width(AppSpacing.xs))
            Text("Aus Zwischenablage")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OutgoingQrContent(
    route: TradeScreenRoute.OutgoingQr,
    nowMs: Long,
    context: Context,
    onScanNext: () -> Unit,
    onDone: () -> Unit
) {
    Text(
        text = route.subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    if (route.expiresAtEpochMs != null) {
        val remaining = (route.expiresAtEpochMs - nowMs).coerceAtLeast(0L)
        Text(
            text = "Gültig noch: ${formatCountdown(remaining)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }

    QrCodeView(text = route.payload)

    HonestTradeNoticeCard()

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
    ) {
        OutlinedButton(
            onClick = { ShareHelper.shareText(context, route.payload) },
            shape = RoundedCornerShape(AppRadius.md)
        ) {
            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(AppSizes.iconSmall))
            Spacer(modifier = Modifier.width(AppSpacing.xs))
            Text("Teilen")
        }
        OutlinedButton(
            onClick = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("SurfSkin Trade", route.payload))
            },
            shape = RoundedCornerShape(AppRadius.md)
        ) {
            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(AppSizes.iconSmall))
            Spacer(modifier = Modifier.width(AppSpacing.xs))
            Text("Kopieren")
        }
    }

    if (!route.isCompletedReceipt) {
        Button(
            onClick = onScanNext,
            shape = RoundedCornerShape(AppRadius.md),
            modifier = Modifier
                .fillMaxWidth()
                .height(AppSizes.buttonHeight)
        ) {
            Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(AppSizes.iconMedium))
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            Text("Antwort-QR scannen")
        }
    }

    OutlinedButton(
        onClick = onDone,
        shape = RoundedCornerShape(AppRadius.md),
        modifier = Modifier
            .fillMaxWidth()
            .height(AppSizes.buttonHeight)
    ) {
        Text(if (route.isCompletedReceipt) "Fertig" else "Zurück zur Übersicht")
    }
}

@Composable
private fun TradeCompletedContent(
    route: TradeScreenRoute.TradeCompleted,
    onShowReceiptQr: (String) -> Unit,
    onBackToInventory: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(AppRadius.lg),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(AppSizes.borderThin, MaterialTheme.colorScheme.primary)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(AppSizes.iconLarge)
            )
            Text("Tausch abgeschlossen!", style = MaterialTheme.typography.titleLarge)
            Text(
                text = "Abgegeben: ${route.record.givenItems.size} · Erhalten: ${route.record.receivedItems.size}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    HonestTradeNoticeCard()

    Text("ABGEGEBEN", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    route.record.givenItems.forEach { TradeItemRefRow(ref = it) }

    Text("ERHALTEN", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    route.record.receivedItems.forEach { TradeItemRefRow(ref = it) }

    if (route.receiptPayload != null) {
        OutlinedButton(
            onClick = { onShowReceiptQr(route.receiptPayload) },
            shape = RoundedCornerShape(AppRadius.md),
            modifier = Modifier
                .fillMaxWidth()
                .height(AppSizes.buttonHeight)
        ) {
            Text("Quittung erneut anzeigen")
        }
    }

    Button(
        onClick = onBackToInventory,
        shape = RoundedCornerShape(AppRadius.md),
        modifier = Modifier
            .fillMaxWidth()
            .height(AppSizes.buttonHeight)
    ) {
        Text("Zurück zum Inventar")
    }
}

@Composable
private fun TradeHistoryContent(
    records: List<com.monkee.iservplan.cases.TradeHistoryRecord>,
    onShowReceipt: (com.monkee.iservplan.cases.TradeHistoryRecord) -> Unit
) {
    if (records.isEmpty()) {
        AppStateCard(
            icon = Icons.Rounded.History,
            title = "Noch keine abgeschlossenen Trades",
            subtitle = "Abgeschlossene QR-Tauschvorgänge erscheinen hier."
        )
        return
    }
    records.forEach { rec ->
        Card(
            shape = RoundedCornerShape(AppRadius.lg),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(AppSizes.borderThin, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.md),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (rec.role == TradeRole.INITIATOR) "Gestartet" else "Beantwortet",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${rec.givenItems.size} ↔ ${rec.receivedItems.size} Items",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = "Abgegeben: " + rec.givenItems.joinToString { ItemCatalog.findById(it.itemId)?.fullName ?: it.itemId },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Erhalten: " + rec.receivedItems.joinToString { ItemCatalog.findById(it.itemId)?.fullName ?: it.itemId },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (rec.receiptPayload != null) {
                    OutlinedButton(
                        onClick = { onShowReceipt(rec) },
                        shape = RoundedCornerShape(AppRadius.md)
                    ) {
                        Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(AppSizes.iconSmall))
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        Text("Quittung (QR)")
                    }
                }
            }
        }
    }
}
