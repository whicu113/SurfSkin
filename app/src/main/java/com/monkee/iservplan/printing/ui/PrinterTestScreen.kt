package com.monkee.iservplan.printing.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.monkee.iservplan.printing.core.CapabilityAssessment
import com.monkee.iservplan.printing.core.MediaCollectionSummary
import com.monkee.iservplan.printing.core.PrintDisplayFormatter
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
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val pinStore = remember(context) { SharedPreferencesTofuPinStore(context) }
    val client = remember(pinStore) { IppClient(pinStore = pinStore) }

    var addressInput by remember { mutableStateOf("") }
    var showConnectConfirm by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf<IppQueryOutcome?>(null) }
    var pendingPinChallenge by remember { mutableStateOf<PinChallenge.ConfirmationRequired?>(null) }
    var pinRefreshTick by remember { mutableStateOf(0) }
    var copiedNotice by remember { mutableStateOf(false) }
    var diagnosticCopiedNotice by remember { mutableStateOf(false) }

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
            copiedNotice = false
            diagnosticCopiedNotice = false
            val result = withContext(Dispatchers.IO) {
                client.getPrinterAttributes(
                    rawAddress = target,
                    confirmedFingerprint = confirmedFingerprint
                )
            }
            isLoading = false
            outcome = result
            pinRefreshTick++
            pendingPinChallenge = result.pinChallenge as? PinChallenge.ConfirmationRequired
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopAppBar(
                    title = { Text("Drucker testen") },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Schließen")
                        }
                    },
                    windowInsets = WindowInsets(0)
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = AppSpacing.md)
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                ) {
                    Spacer(modifier = Modifier.height(AppSpacing.xs))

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
                                modifier = Modifier
                                    .height(18.dp)
                                    .width(18.dp)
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
                        QueryResultSection(
                            outcome = current,
                            copiedNotice = copiedNotice,
                            diagnosticCopiedNotice = diagnosticCopiedNotice,
                            onCopySummary = {
                                val summary = PrintDisplayFormatter.formatCapabilitySummary(current)
                                clipboard.setText(AnnotatedString(summary))
                                copiedNotice = true
                            },
                            onCopyDiagnostic = {
                                val diagnostic = PrintDisplayFormatter.formatDiagnostic(current)
                                clipboard.setText(AnnotatedString(diagnostic))
                                diagnosticCopiedNotice = true
                            }
                        )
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

                    Spacer(modifier = Modifier.height(AppSpacing.xl))
                }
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
private fun QueryResultSection(
    outcome: IppQueryOutcome,
    copiedNotice: Boolean,
    diagnosticCopiedNotice: Boolean,
    onCopySummary: () -> Unit,
    onCopyDiagnostic: () -> Unit
) {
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

        OutlinedButton(
            onClick = onCopySummary,
            shape = RoundedCornerShape(AppRadius.md),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.ContentCopy, contentDescription = null)
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            Text(if (copiedNotice) "Ergebnis kopiert" else "Ergebnis kopieren")
        }

        OutlinedButton(
            onClick = onCopyDiagnostic,
            shape = RoundedCornerShape(AppRadius.md),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.ContentCopy, contentDescription = null)
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            Text(if (diagnosticCopiedNotice) "Diagnose kopiert" else "Diagnose kopieren")
        }

        val caps = outcome.capabilities
        MediaFormatsRow(caps.mediaFormats)
        MediaCollectionsRow(caps.mediaCollectionSummary)
        CapabilityRow("Farbmodi", caps.colorModes) { list -> list.joinToString(", ") { it.ippKeyword } }
        CapabilityRow("Duplex / Seiten", caps.duplexModes) { list -> list.joinToString(", ") { it.ippKeyword } }
        CapabilityRow("Ausgabefächer", caps.outputBins) { list -> list.joinToString(", ") }
        FinishingsSection(caps.finishings)
        CapabilityRow("Kopienbereich", caps.copiesRange) { range -> range?.let { "${it.min}–${it.max}" } ?: "-" }
        CapabilityRow("Ausrichtung", caps.orientations) { list ->
            list.joinToString(", ") { PrintDisplayFormatter.orientationToGerman(it) }
        }
    }
}

@Composable
private fun MediaFormatsRow(assessment: CapabilityAssessment<List<String>>) {
    var expanded by remember { mutableStateOf(false) }
    val groups = remember(assessment.value) { PrintDisplayFormatter.groupMediaFormats(assessment.value) }
    val printerLabel = PrintDisplayFormatter.supportLabel(assessment.printerSupport)
    val schoolLabel = PrintDisplayFormatter.schoolLabel(assessment.schoolApproval)

    Surface(
        tonalElevation = 1.dp,
        shape = RoundedCornerShape(AppRadius.sm),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(AppSpacing.sm)) {
            Text("Medienformate", style = MaterialTheme.typography.titleSmall)
            Text(
                text = "Druckerseite: $printerLabel · Schule/IServ: $schoolLabel",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (assessment.printerSupport == PrinterSupportState.SUPPORTED) {
                if (groups.common.isNotEmpty()) {
                    Text(groups.common.joinToString(", "), style = MaterialTheme.typography.bodySmall)
                }
                if (groups.others.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expanded = !expanded }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Weitere Formate (${groups.others.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Icon(
                            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (expanded) {
                        Text(groups.others.joinToString(", "), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaCollectionsRow(assessment: CapabilityAssessment<MediaCollectionSummary?>) {
    var showRaw by remember { mutableStateOf(false) }
    val printerLabel = PrintDisplayFormatter.supportLabel(assessment.printerSupport)
    val schoolLabel = PrintDisplayFormatter.schoolLabel(assessment.schoolApproval)
    val summary = assessment.value

    Surface(
        tonalElevation = 1.dp,
        shape = RoundedCornerShape(AppRadius.sm),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(AppSpacing.sm)) {
            Text("Media-Collections", style = MaterialTheme.typography.titleSmall)
            Text(
                text = "Druckerseite: $printerLabel · Schule/IServ: $schoolLabel",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (assessment.printerSupport == PrinterSupportState.SUPPORTED && summary != null) {
                Text(
                    text = "${summary.formatNames.size} Formate, ${summary.mediaTypes.size} Papierarten, ${summary.mediaSources.size} Fächer/Quellen (${summary.totalEntries} Einträge)",
                    style = MaterialTheme.typography.bodySmall
                )
                if (summary.rawDescriptions.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showRaw = !showRaw }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (showRaw) "Rohliste ausblenden" else "Rohliste anzeigen (${summary.rawDescriptions.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Icon(
                            imageVector = if (showRaw) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (showRaw) {
                        summary.rawDescriptions.forEach { line ->
                            Text("• $line", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FinishingsSection(assessment: CapabilityAssessment<List<com.monkee.iservplan.printing.core.FinishingOption>>) {
    val display = remember(assessment) { PrintDisplayFormatter.formatFinishings(assessment) }
    val schoolLabel = PrintDisplayFormatter.schoolLabel(assessment.schoolApproval)

    Surface(
        tonalElevation = 1.dp,
        shape = RoundedCornerShape(AppRadius.sm),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(AppSpacing.sm)) {
            Text("Endverarbeitung (Finishings)", style = MaterialTheme.typography.titleSmall)
            Text(
                text = "Druckerseite: ${display.stateLabel} · Schule/IServ: $schoolLabel",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (display.items.isNotEmpty()) {
                Text(display.items.joinToString(", "), style = MaterialTheme.typography.bodySmall)
            }
            Text(
                text = "Hinweis: „Nicht gemeldet“ bedeutet nicht, dass eine Funktion fehlt — manche Drucker melden Optionen nicht über IPP.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
private fun <T> CapabilityRow(
    label: String,
    assessment: CapabilityAssessment<T>,
    formatter: (T) -> String
) {
    val printerLabel = PrintDisplayFormatter.supportLabel(assessment.printerSupport)
    val schoolLabel = PrintDisplayFormatter.schoolLabel(assessment.schoolApproval)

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
