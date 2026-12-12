package com.monkee.iservplan.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.monkee.iservplan.cases.CaseSoundEvents
import com.monkee.iservplan.cases.DailyClaim
import com.monkee.iservplan.cases.DropTable
import com.monkee.iservplan.cases.InventorySortOrder
import com.monkee.iservplan.cases.InventoryTypeFilter
import com.monkee.iservplan.cases.ItemCatalog
import com.monkee.iservplan.cases.ItemDef
import com.monkee.iservplan.cases.ItemTradeability
import com.monkee.iservplan.cases.ItemType
import com.monkee.iservplan.cases.NoOpCaseSoundEvents
import com.monkee.iservplan.cases.OwnedItemGroup
import com.monkee.iservplan.cases.Rarity
import com.monkee.iservplan.cases.TradeScreenRoute
import com.monkee.iservplan.cases.TradeUiLogic
import com.monkee.iservplan.cases.android.CaseViewModel
import com.monkee.iservplan.cases.computeCollectionProgress
import com.monkee.iservplan.cases.formatCountdown
import com.monkee.iservplan.cases.groupAndFilterInventory
import com.monkee.iservplan.ui.components.AppStateCard
import com.monkee.iservplan.ui.components.AppStatusPill
import com.monkee.iservplan.ui.theme.AppRadius
import com.monkee.iservplan.ui.theme.AppSizes
import com.monkee.iservplan.ui.theme.AppSpacing
import com.monkee.iservplan.ui.theme.DarkBackground
import com.monkee.iservplan.ui.theme.DarkSurfaceElevated
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Single source of truth for rarity accent colors across Inventory, Collection, and Case UI.
 */
fun rarityAccentColor(rarity: Rarity): Color = when (rarity) {
    Rarity.CONSUMER -> Color(0xFF94A3B8)
    Rarity.INDUSTRIAL -> Color(0xFF60A5FA)
    Rarity.MIL_SPEC -> Color(0xFF2563EB)
    Rarity.RESTRICTED -> Color(0xFF8B5CF6)
    Rarity.CLASSIFIED -> Color(0xFFEC4899)
    Rarity.COVERT -> Color(0xFFEF4444)
    Rarity.SPECIAL -> Color(0xFFF59E0B)
}

@Composable
internal fun ItemSilhouetteArt(
    type: ItemType,
    accent: Color,
    dimmed: Boolean = false,
    modifier: Modifier = Modifier
) {
    val effectiveAccent = if (dimmed) Color(0xFF64748B) else accent
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(AppRadius.md))
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        DarkSurfaceElevated,
                        DarkBackground
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(AppSpacing.md)
                .alpha(if (dimmed) 0.35f else 0.95f)
        ) {
            val w = size.width
            val h = size.height
            when (type) {
                ItemType.WEAPON -> {
                    // Stylized rifle/carbine silhouette
                    drawRoundRect(
                        color = effectiveAccent.copy(alpha = 0.25f),
                        topLeft = Offset(w * 0.08f, h * 0.36f),
                        size = Size(w * 0.84f, h * 0.16f),
                        cornerRadius = CornerRadius(8f, 8f)
                    )
                    drawRoundRect(
                        color = effectiveAccent,
                        topLeft = Offset(w * 0.16f, h * 0.38f),
                        size = Size(w * 0.52f, h * 0.14f),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                    drawRoundRect(
                        color = effectiveAccent.copy(alpha = 0.85f),
                        topLeft = Offset(w * 0.68f, h * 0.41f),
                        size = Size(w * 0.24f, h * 0.06f),
                        cornerRadius = CornerRadius(3f, 3f)
                    )
                    // Stock & grip
                    drawRoundRect(
                        color = effectiveAccent.copy(alpha = 0.75f),
                        topLeft = Offset(w * 0.08f, h * 0.40f),
                        size = Size(w * 0.12f, h * 0.24f),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                    drawRoundRect(
                        color = effectiveAccent.copy(alpha = 0.8f),
                        topLeft = Offset(w * 0.36f, h * 0.50f),
                        size = Size(w * 0.09f, h * 0.26f),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                }
                ItemType.KNIFE -> {
                    val blade = Path().apply {
                        moveTo(w * 0.18f, h * 0.62f)
                        lineTo(w * 0.72f, h * 0.22f)
                        lineTo(w * 0.86f, h * 0.28f)
                        lineTo(w * 0.34f, h * 0.72f)
                        close()
                    }
                    drawPath(blade, color = effectiveAccent)
                    drawRoundRect(
                        color = effectiveAccent.copy(alpha = 0.7f),
                        topLeft = Offset(w * 0.12f, h * 0.64f),
                        size = Size(w * 0.20f, h * 0.12f),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                }
                ItemType.GLOVES -> {
                    drawRoundRect(
                        color = effectiveAccent.copy(alpha = 0.9f),
                        topLeft = Offset(w * 0.20f, h * 0.28f),
                        size = Size(w * 0.24f, h * 0.48f),
                        cornerRadius = CornerRadius(14f, 14f)
                    )
                    drawRoundRect(
                        color = effectiveAccent.copy(alpha = 0.75f),
                        topLeft = Offset(w * 0.54f, h * 0.28f),
                        size = Size(w * 0.24f, h * 0.48f),
                        cornerRadius = CornerRadius(14f, 14f)
                    )
                }
                ItemType.STICKER -> {
                    val cx = w * 0.5f
                    val cy = h * 0.5f
                    val r = minOf(w, h) * 0.34f
                    drawCircle(color = effectiveAccent.copy(alpha = 0.22f), radius = r * 1.15f, center = Offset(cx, cy))
                    drawCircle(color = effectiveAccent, radius = r, center = Offset(cx, cy))
                    drawCircle(color = DarkBackground, radius = r * 0.45f, center = Offset(cx, cy))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InventoryScreen(
    caseViewModel: CaseViewModel,
    soundEvents: CaseSoundEvents = NoOpCaseSoundEvents,
    onOpenTrade: (TradeScreenRoute) -> Unit = {},
    onOpenBackup: () -> Unit = {},
    showBackupReminder: Boolean = false,
    onDismissBackupReminder: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by caseViewModel.uiState.collectAsState()
    val scope = rememberCoroutineScope()

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(uiState.data.lastDailyClaimEpochMs) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    val remainingMs = remember(nowMs, uiState.data) {
        DailyClaim.remainingCooldownMs(nowMs, uiState.data)
    }
    val canClaimNow = (remainingMs == 0L || uiState.debugUnlimitedMode) && !uiState.isClaiming

    var typeFilter by remember { mutableStateOf(InventoryTypeFilter.ALL) }
    var sortOrder by remember { mutableStateOf(InventorySortOrder.RARITY) }
    var duplicatesOnly by remember { mutableStateOf(false) }
    var selectedGroup by remember { mutableStateOf<OwnedItemGroup?>(null) }
    var showChancesSheet by remember { mutableStateOf(false) }

    val groupedItems = remember(uiState.data.instances, typeFilter, sortOrder, duplicatesOnly) {
        groupAndFilterInventory(
            instances = uiState.data.instances,
            typeFilter = typeFilter,
            sortOrder = sortOrder,
            duplicatesOnly = duplicatesOnly
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 154.dp),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = AppSizes.maxContentWidth),
            contentPadding = PaddingValues(AppSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            if (showBackupReminder) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "backup_reminder_banner") {
                    Surface(
                        shape = RoundedCornerShape(AppRadius.md),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        border = BorderStroke(AppSizes.borderThin, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Backup,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(AppSizes.iconMedium)
                            )
                            Text(
                                text = "Inventar lokal sichern? Seit über 14 Tagen keine Sicherung erstellt.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onOpenBackup) {
                                Text("Sichern")
                            }
                            androidx.compose.material3.IconButton(onClick = onDismissBackupReminder) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Hinweis ausblenden",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(AppSizes.iconSmall)
                                )
                            }
                        }
                    }
                }
            }

            item(span = { GridItemSpan(maxLineSpan) }, key = "daily_case_card") {
                DailyCaseCard(
                    canClaim = canClaimNow,
                    remainingMs = remainingMs,
                    isClaiming = uiState.isClaiming,
                    debugUnlimitedMode = uiState.debugUnlimitedMode,
                    onClaim = {
                        soundEvents.onButtonClick()
                        scope.launch {
                            if (uiState.debugUnlimitedMode) {
                                caseViewModel.debugClaimUnlimited(System.currentTimeMillis())
                            } else {
                                caseViewModel.claimDaily(System.currentTimeMillis())
                            }
                        }
                    },
                    onShowChances = { showChancesSheet = true }
                )
            }

            item(span = { GridItemSpan(maxLineSpan) }, key = "trade_entry_bar") {
                TradeActionBar(
                    openTradeCount = uiState.data.openTrades.size,
                    onOpenHub = {
                        soundEvents.onButtonClick()
                        onOpenTrade(TradeScreenRoute.Hub)
                    },
                    onCreateOffer = {
                        soundEvents.onButtonClick()
                        onOpenTrade(TradeScreenRoute.CreateOffer())
                    },
                    onScanOffer = {
                        soundEvents.onButtonClick()
                        onOpenTrade(TradeScreenRoute.ScanQr())
                    },
                    onOpenHistory = {
                        soundEvents.onButtonClick()
                        onOpenTrade(TradeScreenRoute.TradeHistory)
                    },
                    onOpenBackup = {
                        soundEvents.onButtonClick()
                        onOpenBackup()
                    }
                )
            }

            item(span = { GridItemSpan(maxLineSpan) }, key = "inventory_filters") {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        InventoryTypeFilter.entries.forEach { f ->
                            FilterChip(
                                selected = typeFilter == f,
                                onClick = { typeFilter = f },
                                label = { Text(f.label) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        InventorySortOrder.entries.forEach { s ->
                            FilterChip(
                                selected = sortOrder == s,
                                onClick = { sortOrder = s },
                                label = { Text("Sort: ${s.label}") }
                            )
                        }
                        FilterChip(
                            selected = duplicatesOnly,
                            onClick = { duplicatesOnly = !duplicatesOnly },
                            label = { Text("Nur Duplikate") }
                        )
                    }
                }
            }

            if (groupedItems.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "empty_inventory") {
                    AppStateCard(
                        icon = Icons.Rounded.Inventory2,
                        title = if (uiState.data.instances.isEmpty()) {
                            "Dein Inventar ist noch leer"
                        } else {
                            "Keine passenden Items"
                        },
                        subtitle = if (uiState.data.instances.isEmpty()) {
                            "Öffne oben deine kostenlose tägliche Truhe, um dein erstes Item zu erhalten."
                        } else {
                            "Passe deine Filter an, um weitere Items anzuzeigen."
                        },
                        modifier = Modifier.padding(top = AppSpacing.sm)
                    )
                }
            } else {
                items(groupedItems, key = { it.item.id }) { group ->
                    InventoryItemCard(
                        group = group,
                        onTouchDown = { soundEvents.onItemHover() },
                        onClick = { selectedGroup = group }
                    )
                }
            }
        }
    }

    selectedGroup?.let { group ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val accent = rarityAccentColor(group.item.rarity)
        val collectionName = ItemCatalog.COLLECTIONS
            .firstOrNull { it.id == group.item.collectionId }?.displayName ?: group.item.collectionId

        ModalBottomSheet(
            onDismissRequest = { selectedGroup = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.xxl)
                    .padding(bottom = AppSpacing.xxl),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
                ItemSilhouetteArt(
                    type = group.item.type,
                    accent = accent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = group.item.weaponName,
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = group.item.skinName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    AppStatusPill(
                        label = group.item.rarity.defaultDisplayName,
                        color = accent,
                        filled = true
                    )
                }

                Text(
                    text = group.item.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Anzahl im Inventar",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${group.count}×",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Sammlung",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = collectionName,
                        style = MaterialTheme.typography.titleSmall
                    )
                }

                val tradeAvailability = remember(uiState.data.instances, group.item.id) {
                    TradeUiLogic.evaluateItemTradeAvailability(uiState.data.instances, group.item.id)
                }
                val isTradeable = tradeAvailability.status == ItemTradeability.TRADEABLE

                Button(
                    onClick = {
                        soundEvents.onButtonClick()
                        val instanceId = TradeUiLogic.firstTradeableInstanceId(uiState.data.instances, group.item.id)
                        selectedGroup = null
                        if (instanceId != null) {
                            onOpenTrade(TradeScreenRoute.CreateOffer(listOf(instanceId)))
                        } else {
                            onOpenTrade(TradeScreenRoute.Hub)
                        }
                    },
                    enabled = isTradeable,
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
                    Text(if (isTradeable) "Tauschen" else "Nicht handelbar")
                }
                if (tradeAvailability.disabledReason != null) {
                    Text(
                        text = tradeAvailability.disabledReason!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showChancesSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val chances = remember { DropTable().rarityPercentages() }
        ModalBottomSheet(
            onDismissRequest = { showChancesSheet = false },
            sheetState = sheetState,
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
                    text = "Drop-Wahrscheinlichkeiten",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "Alle Truhen sind kostenlos. Die Ziehung erfolgt lokal vor der Darstellung.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(AppSpacing.xs))
                Rarity.entries.forEach { rarity ->
                    val pct = chances[rarity] ?: 0.0
                    val accent = rarityAccentColor(rarity)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(RoundedCornerShape(AppRadius.full))
                                .background(accent)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                        Text(
                            text = rarity.defaultDisplayName,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "%.1f %%".format(pct),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TradeActionBar(
    openTradeCount: Int,
    onOpenHub: () -> Unit,
    onCreateOffer: () -> Unit,
    onScanOffer: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenBackup: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(AppRadius.lg),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(AppSizes.borderThin, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Tausch",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
                )
                if (openTradeCount > 0) {
                    TextButton(onClick = onOpenHub) {
                        Text("Offen ($openTradeCount)")
                    }
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                OutlinedButton(
                    onClick = onCreateOffer,
                    shape = RoundedCornerShape(AppRadius.md)
                ) {
                    Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(AppSizes.iconSmall))
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Text("Angebot erstellen")
                }
                OutlinedButton(
                    onClick = onScanOffer,
                    shape = RoundedCornerShape(AppRadius.md)
                ) {
                    Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(AppSizes.iconSmall))
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Text("Angebot scannen")
                }
                OutlinedButton(
                    onClick = onOpenHistory,
                    shape = RoundedCornerShape(AppRadius.md)
                ) {
                    Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(AppSizes.iconSmall))
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Text("Tauschverlauf")
                }
                OutlinedButton(
                    onClick = onOpenBackup,
                    shape = RoundedCornerShape(AppRadius.md)
                ) {
                    Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(AppSizes.iconSmall))
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Text("Sicherung")
                }
            }
        }
    }
}

@Composable
private fun DailyCaseCard(
    canClaim: Boolean,
    remainingMs: Long,
    isClaiming: Boolean,
    debugUnlimitedMode: Boolean,
    onClaim: () -> Unit,
    onShowChances: () -> Unit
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
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(AppRadius.md),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CardGiftcard,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(AppSpacing.sm)
                    )
                }
                Spacer(modifier = Modifier.width(AppSpacing.md))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tägliche SurfSkin-Truhe",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = when {
                            debugUnlimitedMode -> "Debug ohne Limit aktiv (echter Timer unberührt)"
                            canClaim -> "Kostenlose Ziehung bereit!"
                            else -> "Nächste Truhe in ${formatCountdown(remainingMs)}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onShowChances) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        modifier = Modifier.size(AppSizes.iconSmall)
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.xxs))
                    Text("Chancen")
                }
            }

            Button(
                onClick = onClaim,
                enabled = canClaim && !isClaiming,
                shape = RoundedCornerShape(AppRadius.md),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(AppSizes.buttonHeight)
            ) {
                Icon(
                    imageVector = if (canClaim) Icons.Rounded.AutoAwesome else Icons.Rounded.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(AppSizes.iconMedium)
                )
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Text(
                    text = if (canClaim) "Truhe öffnen" else "Gesperrt (${formatCountdown(remainingMs)})",
                    style = MaterialTheme.typography.titleSmall
                )
            }
        }
    }
}

@Composable
private fun InventoryItemCard(
    group: OwnedItemGroup,
    onTouchDown: () -> Unit,
    onClick: () -> Unit
) {
    val accent = rarityAccentColor(group.item.rarity)
    Card(
        shape = RoundedCornerShape(AppRadius.lg),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(AppSizes.borderThin, accent.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.lg))
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    onTouchDown()
                }
            }
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(AppSpacing.sm)) {
            Box {
                ItemSilhouetteArt(
                    type = group.item.type,
                    accent = accent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                )
                if (group.count > 1) {
                    Surface(
                        shape = RoundedCornerShape(AppRadius.xs),
                        color = DarkBackground.copy(alpha = 0.85f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(AppSpacing.xs)
                    ) {
                        Text(
                            text = "×${group.count}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(AppSpacing.xs))
            Text(
                text = group.item.weaponName,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = group.item.skinName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(AppSpacing.xxs))
            AppStatusPill(
                label = group.item.rarity.defaultDisplayName,
                color = accent
            )
        }
    }
}

@Composable
fun CollectionScreen(
    caseViewModel: CaseViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by caseViewModel.uiState.collectAsState()
    val instances = uiState.data.instances
    val ownedCounts = remember(instances) {
        instances.groupingBy { it.itemId }.eachCount()
    }
    val progress = remember(instances) {
        computeCollectionProgress(instances)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 154.dp),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = AppSizes.maxContentWidth),
            contentPadding = PaddingValues(AppSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "collection_summary") {
                Card(
                    shape = RoundedCornerShape(AppRadius.lg),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(AppSizes.borderThin, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        Text(
                            text = "Sammlungsfortschritt: ${progress.ownedUniqueCount} / ${progress.totalCount} Items",
                            style = MaterialTheme.typography.titleMedium
                        )
                        LinearProgressIndicator(
                            progress = {
                                if (progress.totalCount == 0) 0f
                                else progress.ownedUniqueCount.toFloat() / progress.totalCount
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(AppRadius.full))
                        )

                        Spacer(modifier = Modifier.height(AppSpacing.xs))
                        Text(
                            text = "SAMMLUNGEN",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        progress.byCollection.forEach { entry ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = entry.collection.displayName,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                if (entry.isComplete) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Vollständig",
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(AppSizes.iconSmall)
                                    )
                                    Spacer(modifier = Modifier.width(AppSpacing.xxs))
                                }
                                Text(
                                    text = "${entry.ownedCount} / ${entry.totalCount}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (entry.isComplete) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                            LinearProgressIndicator(
                                progress = {
                                    if (entry.totalCount == 0) 0f
                                    else entry.ownedCount.toFloat() / entry.totalCount
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(AppRadius.full))
                            )
                        }

                        Spacer(modifier = Modifier.height(AppSpacing.xs))
                        Text(
                            text = "SELTENHEITEN",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Rarity.entries.forEach { rarity ->
                            val (owned, total) = progress.byRarity[rarity] ?: (0 to 0)
                            val accent = rarityAccentColor(rarity)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(RoundedCornerShape(AppRadius.full))
                                        .background(accent)
                                )
                                Spacer(modifier = Modifier.width(AppSpacing.xs))
                                Text(
                                    text = rarity.defaultDisplayName,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "$owned / $total",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
            }

            items(ItemCatalog.ITEMS, key = { it.id }) { item ->
                val count = ownedCounts[item.id] ?: 0
                CollectionItemCard(item = item, ownedCount = count)
            }
        }
    }
}

@Composable
private fun CollectionItemCard(
    item: ItemDef,
    ownedCount: Int
) {
    val owned = ownedCount > 0
    val accent = rarityAccentColor(item.rarity)
    Card(
        shape = RoundedCornerShape(AppRadius.lg),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            AppSizes.borderThin,
            if (owned) accent.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (owned) 1f else 0.72f)
    ) {
        Column(modifier = Modifier.padding(AppSpacing.sm)) {
            Box {
                ItemSilhouetteArt(
                    type = item.type,
                    accent = accent,
                    dimmed = !owned,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(96.dp)
                )
                if (owned) {
                    Surface(
                        shape = RoundedCornerShape(AppRadius.xs),
                        color = DarkBackground.copy(alpha = 0.85f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(AppSpacing.xs)
                    ) {
                        Text(
                            text = "${ownedCount}×",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(AppSpacing.xs))
            Text(
                text = item.weaponName,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.skinName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(AppSpacing.xxs))
            if (owned) {
                AppStatusPill(
                    label = item.rarity.defaultDisplayName,
                    color = accent
                )
            } else {
                Text(
                    text = "Noch nicht gefunden",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
