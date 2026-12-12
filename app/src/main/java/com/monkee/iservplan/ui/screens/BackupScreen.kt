package com.monkee.iservplan.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.monkee.iservplan.cases.BackupInspectResult
import com.monkee.iservplan.cases.LockerBackup
import com.monkee.iservplan.cases.PlayerDataSerializer
import com.monkee.iservplan.cases.android.CaseViewModel
import com.monkee.iservplan.cases.android.RestoreRepoResult
import com.monkee.iservplan.cases.android.ShareHelper
import com.monkee.iservplan.data.PrefsManager
import com.monkee.iservplan.ui.theme.AppRadius
import com.monkee.iservplan.ui.theme.AppSizes
import com.monkee.iservplan.ui.theme.AppSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackupOverlay(
    caseViewModel: CaseViewModel,
    prefsManager: PrefsManager,
    onClose: () -> Unit
) {
    val uiState by caseViewModel.uiState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pendingExportJson by remember { mutableStateOf<String?>(null) }
    var inspectSuccess by remember { mutableStateOf<BackupInspectResult.Success?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val dateFormatter = remember {
        DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
    }

    val createDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val json = pendingExportJson
        pendingExportJson = null
        if (uri != null && json != null) {
            scope.launch {
                val writeResult = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                        } ?: error("Ausgabedatei konnte nicht geöffnet werden.")
                        Result.success(Unit)
                    } catch (e: Exception) {
                        Result.failure(e)
                    }
                }
                writeResult
                    .onSuccess {
                        prefsManager.lastLockerBackupEpochMs = System.currentTimeMillis()
                        errorMessage = null
                        statusMessage = "Inventar-Sicherung erfolgreich gespeichert."
                    }
                    .onFailure { err ->
                        statusMessage = null
                        errorMessage = "Speichern fehlgeschlagen: ${err.localizedMessage ?: "unbekannt"}"
                    }
            }
        }
    }

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            ShareHelper.readTextFromUri(
                context = context,
                uri = uri,
                maxBytes = PlayerDataSerializer.MAX_JSON_BYTES
            ).onSuccess { raw ->
                when (val inspected = LockerBackup.inspectBackupJson(raw)) {
                    is BackupInspectResult.Error -> {
                        inspectSuccess = null
                        statusMessage = null
                        errorMessage = inspected.message
                    }
                    is BackupInspectResult.Success -> {
                        errorMessage = null
                        statusMessage = null
                        inspectSuccess = inspected
                    }
                }
            }.onFailure { err ->
                inspectSuccess = null
                statusMessage = null
                errorMessage = err.message ?: "Backup-Datei konnte nicht gelesen werden."
            }
        }
    }

    BackHandler { onClose() }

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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Backup,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                    Text(
                        text = "Inventar-Sicherung",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onClose) {
                        Icon(imageVector = Icons.Rounded.Close, contentDescription = "Schließen")
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(AppSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                ) {
                    // Permanent local-only warning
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
                                text = "Alle Truhen- und Inventardaten liegen nur lokal auf diesem Gerät. Beim Löschen der App, bei einem Gerätewechsel oder bei einem Defekt geht dein Inventar verloren, wenn keine Sicherung existiert.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (errorMessage != null) {
                        Surface(
                            shape = RoundedCornerShape(AppRadius.md),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = errorMessage!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(AppSpacing.md)
                            )
                        }
                    }

                    if (statusMessage != null) {
                        Surface(
                            shape = RoundedCornerShape(AppRadius.md),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(AppSpacing.md),
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = statusMessage!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }

                    // Section 1: Export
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
                            Text("Inventar sichern", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Exportiert ausschließlich deine Truhen-, Inventar- und Tauschdaten (niemals IServ-Zugangsdaten, Kurse oder Wecker-Einstellungen).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                            ) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            val now = System.currentTimeMillis()
                                            val res = caseViewModel.exportBackupJson(now) ?: return@launch
                                            res.onSuccess { json ->
                                                pendingExportJson = json
                                                createDocLauncher.launch(
                                                    LockerBackup.defaultBackupFileName(now, ZoneId.systemDefault())
                                                )
                                            }.onFailure { err ->
                                                errorMessage = "Export fehlgeschlagen: ${err.localizedMessage ?: "unbekannt"}"
                                            }
                                        }
                                    },
                                    enabled = !uiState.isBackingUp,
                                    shape = RoundedCornerShape(AppRadius.md)
                                ) {
                                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(AppSizes.iconSmall))
                                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                                    Text("Als Datei speichern")
                                }

                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            val now = System.currentTimeMillis()
                                            val res = caseViewModel.exportBackupJson(now) ?: return@launch
                                            res.onSuccess { json ->
                                                prefsManager.lastLockerBackupEpochMs = now
                                                ShareHelper.shareText(
                                                    context = context,
                                                    text = json,
                                                    chooserTitle = "SurfSkin-Sicherung teilen"
                                                )
                                                statusMessage = "Sicherung über Share-Sheet geöffnet."
                                                errorMessage = null
                                            }.onFailure { err ->
                                                errorMessage = "Teilen fehlgeschlagen: ${err.localizedMessage ?: "unbekannt"}"
                                            }
                                        }
                                    },
                                    enabled = !uiState.isBackingUp,
                                    shape = RoundedCornerShape(AppRadius.md)
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(AppSizes.iconSmall))
                                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                                    Text("Teilen")
                                }
                            }
                        }
                    }

                    // Section 2: Import / Restore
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
                            Text("Inventar wiederherstellen", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Wähle eine gespeicherte JSON-Sicherung aus (Schema 1 bis 4). Vor dem Überschreiben wird automatisch eine lokale Sicherheitskopie angelegt.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            OutlinedButton(
                                onClick = {
                                    openDocLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                enabled = !uiState.isBackingUp,
                                shape = RoundedCornerShape(AppRadius.md)
                            ) {
                                Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(AppSizes.iconSmall))
                                Spacer(modifier = Modifier.width(AppSpacing.xs))
                                Text("Backup-Datei wählen")
                            }

                            val previewResult = inspectSuccess
                            if (previewResult != null) {
                                val p = previewResult.preview
                                val claimLabel = p.lastDailyClaimEpochMs?.let { ms ->
                                    Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(dateFormatter)
                                } ?: "Noch kein Claim"

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Text(
                                    text = "VORSCHAU (Schema v${p.sourceSchemaVersion})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text("• Items gesamt: ${p.totalInstances} (${p.uniqueItemCount} verschiedene)", style = MaterialTheme.typography.bodySmall)
                                Text("• Sammlungsfortschritt: ${p.ownedCatalogCount} / ${p.totalCatalogCount}", style = MaterialTheme.typography.bodySmall)
                                Text("• Letzter Daily-Claim: $claimLabel", style = MaterialTheme.typography.bodySmall)
                                Text("• Offene Trades im Backup: ${p.openTradeCount} (werden verworfen, Sperren gelöst)", style = MaterialTheme.typography.bodySmall)
                                Text("• Tauschverlauf: ${p.historyCount} Einträge (ersetzt deinen bisherigen Verlauf)", style = MaterialTheme.typography.bodySmall)

                                Surface(
                                    shape = RoundedCornerShape(AppRadius.md),
                                    color = MaterialTheme.colorScheme.errorContainer
                                ) {
                                    Text(
                                        text = "Achtung: Das Wiederherstellen überschreibt dein aktuelles Inventar und deinen Tauschverlauf! Verarbeitete Trade-IDs sowie die spätere Daily-Sperrzeit bleiben erhalten.",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(AppSpacing.sm)
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                val res = caseViewModel.restoreBackup(previewResult.importedData) ?: return@launch
                                                when (res) {
                                                    is RestoreRepoResult.Success -> {
                                                        inspectSuccess = null
                                                        errorMessage = null
                                                        statusMessage = "Inventar wiederhergestellt! Automatische Sicherheitskopie gespeichert unter: ${res.safetyBackupFileName}"
                                                    }
                                                    is RestoreRepoResult.Error -> {
                                                        statusMessage = null
                                                        errorMessage = res.message
                                                    }
                                                }
                                            }
                                        },
                                        enabled = !uiState.isBackingUp,
                                        shape = RoundedCornerShape(AppRadius.md)
                                    ) {
                                        Text("Jetzt wiederherstellen")
                                    }
                                    OutlinedButton(
                                        onClick = { inspectSuccess = null },
                                        enabled = !uiState.isBackingUp,
                                        shape = RoundedCornerShape(AppRadius.md)
                                    ) {
                                        Text("Abbrechen")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
