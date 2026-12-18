package com.monkee.iservplan.printing.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.monkee.iservplan.printing.core.CapabilityAssessment
import com.monkee.iservplan.printing.core.PrinterSupportState
import com.monkee.iservplan.printing.core.SchoolApprovalState
import com.monkee.iservplan.printing.ipp.IppClient
import com.monkee.iservplan.printing.ipp.IppQueryOutcome
import com.monkee.iservplan.printing.security.PinChallenge
import com.monkee.iservplan.printing.security.SharedPreferencesTofuPinStore
import com.monkee.iservplan.ui.theme.AppRadius
import com.monkee.iservplan.ui.theme.AppSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrinterTestDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pinStore = remember(context) { SharedPreferencesTofuPinStore(context) }
    val client = remember(pinStore) { IppClient(pinStore = pinStore) }

    var addressInput by remember { mutableStateOf("") }
    var showConnectConfirm by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf<IppQueryOutcome?>(null) }
    var pendingPinChallenge by remember { mutableStateOf<PinChallenge.ConfirmationRequired?>(null) }
    var pinRefreshTick by remember { mutableStateOf(0) }
    val activeHostPort = remember(outcome, addressInput, pinRefreshTick) {
        outcome?.resolvedHostPort ?: run {
            val trimmed = addressInput.trim()
            if (trimmed.isEmpty()) null
            else {
                val withoutScheme = trimmed.substringAfter("://", trimmed)
                val hostPart = withoutScheme.substringBefore("/")
                if (hostPart.contains(":")) hostPart else "$hostPart:631"
            }
        }
    }
    val hasStoredPin = remember(activeHostPort, pinRefreshTick) {
        activeHostPort != null && pinStore.getPin(activeHostPort) != null
    }

    fun runQuery(confirmedFingerprint: String? = null) {
        val target = addressInput.trim()
        if (target.isEmpty()) return
        scope.launch {
            isLoading = true
            val result = withContext(Dispatchers.IO) {
                client.getPrinterAttributes(
                    rawAddress = target,
                    confirmedFingerprint = confirmedFingerprint
                )
            }
            isLoading = false
            outcome = result
            pinRefreshTick++
            val challenge = result.pinChallenge
            pendingPinChallenge = challenge as? PinChallenge.ConfirmationRequired
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Drucker testen") },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Schließen")
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = AppSpacing.md)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    ),
                    shape = RoundedCornerShape(AppRadius.md)
                ) {
                    Text(
                        text = "Nur lesende IPP-Abfrage (Get-Printer-Attributes). Es werden keine Druckaufträge gesendet. " +
                            "Direktdruck im Schulnetz muss von deiner Schule erlaubt sein.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(AppSpacing.md)
                    )
                }

                OutlinedTextField(
                    value = addressInput,
                    onValueChange = { addressInput = it },
                    label = { Text("Drucker-Adresse oder URI") },
                    placeholder = { Text("ipps://192.168.1.50:631/ipp/print") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = { showConnectConfirm = true },
                    enabled = addressInput.isNotBlank() && !isLoading,
                    shape = RoundedCornerShape(AppRadius.md),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.height(18.dp).width(18.dp)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                        Text("Frage Drucker ab…")
                    } else {
                        Icon(Icons.Rounded.Print, contentDescription = null)
                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                        Text("Drucker-Funktionen abfragen")
                    }
                }

                val current = outcome
                if (current != null) {
                    QueryResultSection(current)
                }

                if (hasStoredPin && activeHostPort != null) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        shape = RoundedCornerShape(AppRadius.md)
                    ) {
                        Column(
                            modifier = Modifier.padding(AppSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                        ) {
                            Text(
                                text = "Für $activeHostPort ist ein Zertifikats-Fingerabdruck gespeichert. " +
                                    "Warnung: Lösche ihn nur, wenn der Drucker bewusst neu eingerichtet wurde.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            OutlinedButton(
                                onClick = {
                                    pinStore.clearPin(activeHostPort)
                                    pinRefreshTick++
                                },
                                shape = RoundedCornerShape(AppRadius.md),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Gespeicherten Fingerabdruck löschen")
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(AppSpacing.lg))
            }
        }
    }

    if (showConnectConfirm) {
        val targetLabel = addressInput.trim()
        AlertDialog(
            onDismissRequest = { showConnectConfirm = false },
            title = { Text("Verbindung bestätigen") },
            text = {
                Text(
                    "Es wird eine Verbindung zu $targetLabel aufgebaut. " +
                        "Nutze nur Drucker, die du verwenden darfst."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConnectConfirm = false
                        runQuery(confirmedFingerprint = null)
                    }
                ) {
                    Text("Verbinden")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConnectConfirm = false }) {
                    Text("Abbrechen")
                }
            }
        )
    }

    val pinReq = pendingPinChallenge
    if (pinReq != null) {
        AlertDialog(
            onDismissRequest = { pendingPinChallenge = null },
            title = { Text("Zertifikat prüfen (TOFU)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    Text("Unbekanntes oder selbstsigniertes Zertifikat für ${pinReq.hostPort}:")
                    Text("Ausgestellt für: ${pinReq.subject}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        text = "SHA-256:\n${pinReq.actualFingerprint}",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = "Speichern nur, wenn du diesem Drucker vertraust.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val fp = pinReq.actualFingerprint
                        pendingPinChallenge = null
                        runQuery(confirmedFingerprint = fp)
                    }
                ) {
                    Text("Fingerabdruck bestätigen")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPinChallenge = null }) {
                    Text("Abbrechen")
                }
            }
        )
    }
}

@Composable
private fun QueryResultSection(outcome: IppQueryOutcome) {
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (outcome.encrypted) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                contentDescription = null
            )
            Spacer(modifier = Modifier.width(AppSpacing.xs))
            Text(
                text = if (outcome.encrypted) "Verschlüsselte Verbindung (ipps://)" else "Unverschlüsselte Verbindung (ipp://)",
                style = MaterialTheme.typography.labelLarge
            )
        }

        outcome.warnings.forEach { warning ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                shape = RoundedCornerShape(AppRadius.md)
            ) {
                Row(
                    modifier = Modifier.padding(AppSpacing.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                    Text(warning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                }
            }
        }

        if (outcome.errorMessage != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                shape = RoundedCornerShape(AppRadius.md)
            ) {
                Text(
                    text = outcome.errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(AppSpacing.md)
                )
            }
        }

        val challenge = outcome.pinChallenge
        if (challenge is PinChallenge.Mismatch) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                shape = RoundedCornerShape(AppRadius.md)
            ) {
                Column(modifier = Modifier.padding(AppSpacing.md)) {
                    Text("Zertifikat geändert — Verbindung abgebrochen", fontWeight = FontWeight.Bold)
                    Text("Erwartet: ${challenge.expectedFingerprint}", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                    Text("Erhalten: ${challenge.actualFingerprint}", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        Surface(
            tonalElevation = 1.dp,
            shape = RoundedCornerShape(AppRadius.md),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(AppSpacing.md),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                Text("Drucker: ${outcome.printerInfo.name}", style = MaterialTheme.typography.titleMedium)
                Text("Status: ${outcome.printerInfo.state.name}", style = MaterialTheme.typography.bodySmall)
                val formats = outcome.printerInfo.supportedDocumentFormats
                Text(
                    text = "Dokumentformate: ${if (formats.isEmpty()) "Nicht gemeldet" else formats.joinToString(", ")}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        val caps = outcome.capabilities
        CapabilityRow("Medienformate", caps.mediaFormats) { it.joinToString(", ").ifBlank { "-" } }
        CapabilityRow("Media-Collections", caps.mediaCollectionCount) { "$it Einträge" }
        CapabilityRow("Farbmodi", caps.colorModes) { list -> list.joinToString(", ") { it.ippKeyword }.ifBlank { "-" } }
        CapabilityRow("Duplex / Seiten", caps.duplexModes) { list -> list.joinToString(", ") { it.ippKeyword }.ifBlank { "-" } }
        CapabilityRow("Ausgabefächer", caps.outputBins) { it.joinToString(", ").ifBlank { "-" } }
        CapabilityRow("Endverarbeitung (Finishings)", caps.finishings) { list -> list.joinToString(", ") { it.keyword }.ifBlank { "-" } }
        CapabilityRow("Finishings-Collections", caps.finishingsCollectionCount) { "$it Einträge" }
        CapabilityRow("Kopienbereich", caps.copiesRange) { range -> range?.let { "${it.min}–${it.max}" } ?: "-" }
        CapabilityRow("Ausrichtung", caps.orientations) { list -> list.joinToString(", ") { it.name }.ifBlank { "-" } }
    }
}

@Composable
private fun <T> CapabilityRow(
    label: String,
    assessment: CapabilityAssessment<T>,
    formatter: (T) -> String
) {
    val printerLabel = when (assessment.printerSupport) {
        PrinterSupportState.SUPPORTED -> "Unterstützt"
        PrinterSupportState.NOT_REPORTED -> "Nicht gemeldet"
        PrinterSupportState.UNKNOWN -> "Nicht ermittelbar"
    }
    val schoolLabel = when (assessment.schoolApproval) {
        SchoolApprovalState.APPROVED -> "Freigegeben"
        SchoolApprovalState.UNKNOWN -> "Unbekannt"
        SchoolApprovalState.BLOCKED -> "Gesperrt"
    }

    Surface(
        tonalElevation = 1.dp,
        shape = RoundedCornerShape(AppRadius.sm),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(AppSpacing.sm)) {
            Text(label, style = MaterialTheme.typography.titleSmall)
            Text(
                text = "Druckerseite: $printerLabel · Schule/IServ: $schoolLabel",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (assessment.printerSupport == PrinterSupportState.SUPPORTED) {
                Text(
                    text = formatter(assessment.value),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
