package com.monkee.iservplan.printing.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.monkee.iservplan.printing.core.CapabilityOrigin
import com.monkee.iservplan.printing.core.PrintConfirmationFormatter
import com.monkee.iservplan.printing.core.PrinterCapabilityDisplayPolicy
import com.monkee.iservplan.printing.core.PrinterCapabilities
import com.monkee.iservplan.printing.ipp.IppQueryOutcome
import com.monkee.iservplan.printing.iserv.GroupingStatus
import com.monkee.iservplan.printing.iserv.IservPrintPageState
import com.monkee.iservplan.printing.iserv.IservPrintProfile
import com.monkee.iservplan.printing.iserv.PrinterProfileGroup
import com.monkee.iservplan.printing.security.PinChallenge
import com.monkee.iservplan.ui.components.AppStatusPill
import com.monkee.iservplan.ui.theme.AppRadius
import com.monkee.iservplan.ui.theme.AppSpacing

/**
 * Detail view for a single [PrinterProfileGroup] (1 profile or suggested/confirmed family).
 * Lets the user select an exact IServ radio profile, inspect source-labeled capabilities,
 * optionally attach a manual read-only IPP URI, adjust copies, and proceed to confirmation.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PrinterProfileDetailScreen(
    group: PrinterProfileGroup,
    pageState: IservPrintPageState,
    selectedRuntimeValue: String?,
    copies: Int,
    manualIppUri: String,
    ippOutcome: IppQueryOutcome?,
    isQueryingIpp: Boolean,
    isDebugBuild: Boolean,
    onBack: () -> Unit,
    onSelectProfile: (IservPrintProfile) -> Unit,
    onCopiesChange: (Int) -> Unit,
    onConfirmPrintRequest: (IservPrintProfile) -> Unit,
    onManualIppUriChange: (String) -> Unit,
    onQueryIpp: (confirmedFingerprint: String?) -> Unit,
    onConfirmFamilyGrouping: () -> Unit,
    onOpenNativeWebView: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val activeProfile = group.profiles.firstOrNull { it.runtimeValue == selectedRuntimeValue }
        ?: group.profiles.firstOrNull { !it.isDisabled }
        ?: group.profiles.first()
    val selectedProfile = group.profiles.firstOrNull { it.runtimeValue == selectedRuntimeValue }
    var technicalExpanded by remember { mutableStateOf(false) }
    var expandedIpp by remember { mutableStateOf(false) }

    val capabilities: PrinterCapabilities? = ippOutcome?.takeIf { it.isSuccess }?.capabilities
    val capabilityRows = remember(activeProfile.encodedOptions, manualIppUri, capabilities) {
        PrinterCapabilityDisplayPolicy.buildRows(
            encodedOptions = activeProfile.encodedOptions,
            hasIppTarget = manualIppUri.isNotBlank(),
            capabilities = capabilities
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Inline detail header
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.xs, vertical = AppSpacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Zurück zur Übersicht")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = group.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = group.room.ifBlank { "Ohne Raum" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        HorizontalDivider()

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            // Grouping honesty banner
            item {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppStatusPill(
                            label = group.status.displayBadge,
                            color = when (group.status) {
                                GroupingStatus.SUGGESTED_PROFILE_FAMILY -> MaterialTheme.colorScheme.tertiary
                                GroupingStatus.USER_CONFIRMED -> MaterialTheme.colorScheme.secondary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    if (group.status == GroupingStatus.SUGGESTED_PROFILE_FAMILY) {
                        Text(
                            text = "Diese Profile haben denselben Raum und ähnliche Namen. Es ist nicht sicher, ob sie dasselbe Gerät sind.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (isDebugBuild) {
                            TextButton(
                                onClick = onConfirmFamilyGrouping,
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("Zusammengehörigkeit für diese Sitzung bestätigen")
                            }
                        }
                    }
                }
            }

            // External IP warning if present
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
                                text = pageState.externalIpWarning,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            // Section 1: IServ profiles (individual radio selection)
            item {
                Text(
                    text = "IServ-Druckprofile",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            group.profiles.forEach { profile ->
                item(key = "profile_${profile.order}_${profile.runtimeValue}") {
                    val isChecked = profile.runtimeValue == selectedRuntimeValue
                    Surface(
                        onClick = { if (!profile.isDisabled) onSelectProfile(profile) },
                        shape = RoundedCornerShape(AppRadius.md),
                        color = if (isChecked) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(
                            width = if (isChecked) 1.5.dp else 1.dp,
                            color = if (isChecked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isChecked,
                                onClick = { if (!profile.isDisabled) onSelectProfile(profile) },
                                enabled = !profile.isDisabled
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = if (profile.isDisabled) "Deaktiviert" else "Verfügbar",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val variants = profile.encodedOptions.asLabels()
                                if (variants.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
                                        modifier = Modifier.padding(top = 4.dp)
                                    ) {
                                        variants.forEach { v ->
                                            Surface(
                                                shape = RoundedCornerShape(AppRadius.xs),
                                                color = MaterialTheme.colorScheme.surfaceVariant
                                            ) {
                                                Text(
                                                    text = v,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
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

            item {
                Surface(
                    shape = RoundedCornerShape(AppRadius.md),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.30f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(AppSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Ausgewählter Drucker",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (selectedProfile != null) {
                            Text(
                                text = selectedProfile.label,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = group.room.ifBlank { "Ohne Raum" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val capabilityLabels = selectedProfile.encodedOptions.asLabels()
                            if (capabilityLabels.isNotEmpty()) {
                                Text(
                                    text = "Fähigkeiten: ${capabilityLabels.joinToString(" · ")}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        } else {
                            Text(
                                text = "Noch kein Drucker ausgewählt",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Tippe oben auf einen Drucker.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Section 2: Copies, page count, cost
            item {
                Surface(
                    shape = RoundedCornerShape(AppRadius.md),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(AppSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        Text(
                            text = "Auftragsangaben (IServ)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Kopien (${pageState.copiesMin}–${pageState.copiesMax})")
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onCopiesChange((copies - 1).coerceAtLeast(pageState.copiesMin)) },
                                    enabled = copies > pageState.copiesMin
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Weniger Kopien")
                                }
                                Text(
                                    text = copies.toString(),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.widthIn(min = 28.dp)
                                )
                                IconButton(
                                    onClick = { onCopiesChange((copies + 1).coerceAtMost(pageState.copiesMax)) },
                                    enabled = copies < pageState.copiesMax
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Mehr Kopien")
                                }
                            }
                        }
                        Text(
                            text = "Seiten: ${PrintConfirmationFormatter.pagesLabel(pageState.pageCount)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Kosten: ${PrintConfirmationFormatter.costLabel(pageState.costText)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Collapsed technical section: IPP capabilities, manual IPP assignment and raw diagnostics
            item {
                Surface(
                    onClick = { technicalExpanded = !technicalExpanded },
                    shape = RoundedCornerShape(AppRadius.md),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Technische Details",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "IPP-Informationen und manuelle Zuordnung",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = if (technicalExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (technicalExpanded) "Technische Details ausblenden" else "Technische Details anzeigen"
                        )
                    }
                }
            }

            if (technicalExpanded) {
            if (isDebugBuild && !pageState.dataUnknownFlag.isNullOrBlank()) {
                item {
                    Text(
                        text = "Diagnose (Debug): data-unknown=${pageState.dataUnknownFlag}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    Text(
                        text = "Technische Druckerfähigkeiten (nur Info)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (manualIppUri.isBlank()) {
                        Text(
                            text = "IPP-Ziel nicht zugeordnet – technische Fähigkeiten nicht ermittelbar.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(AppRadius.md),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(AppSpacing.sm)) {
                            capabilityRows.forEachIndexed { idx, row ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = row.title,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.weight(0.45f)
                                        )
                                        Text(
                                            text = row.value,
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.weight(0.55f)
                                        )
                                    }
                                    val originColor = when (row.origin) {
                                        CapabilityOrigin.REPORTED_BY_PRINTER -> MaterialTheme.colorScheme.primary
                                        CapabilityOrigin.STATED_IN_ISERV_LABEL -> MaterialTheme.colorScheme.tertiary
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                    Text(
                                        text = if (row.hint != null) "${row.origin.label} · ${row.hint}" else row.origin.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = originColor
                                    )
                                }
                                if (idx < capabilityRows.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                }
                            }
                        }
                    }
                }
            }

            // Optional manual IPP assignment (read-only Get-Printer-Attributes, explicit tap only)
            item {
                Surface(
                    shape = RoundedCornerShape(AppRadius.md),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(AppSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Manuelle IPP-Zuordnung (nur lesend)",
                                style = MaterialTheme.typography.labelLarge
                            )
                            TextButton(onClick = { expandedIpp = !expandedIpp }) {
                                Text(if (expandedIpp) "Ausblenden" else "Konfigurieren")
                            }
                        }
                        if (expandedIpp) {
                            Text(
                                text = "Bevorzugt ipps:// (TLS mit TOFU-Pinning). Bei ipp:// erfolgt ein Klartext-Hinweis. Es werden niemals IPP-Druckaufträge gesendet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = manualIppUri,
                                onValueChange = onManualIppUriChange,
                                label = { Text("IPP-/IPPS-URI") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (manualIppUri.trim().startsWith("ipp://", ignoreCase = true)) {
                                Text(
                                    text = "Hinweis: Unverschlüsselte ipp://-Verbindung überträgt Daten im Klartext.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            Button(
                                onClick = { onQueryIpp(null) },
                                enabled = !pageState.isFixturePreview && manualIppUri.isNotBlank() && !isQueryingIpp
                            ) {
                                Text(if (isQueryingIpp) "Frage ab…" else "IPP-Fähigkeiten abfragen")
                            }
                            if (pageState.isFixturePreview) {
                                Text(
                                    text = "DEMO – lokale Testdaten: IPP-Abfragen sind im Demo-Modus deaktiviert.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            ippOutcome?.let { outcome ->
                                val challenge = outcome.pinChallenge
                                if (challenge is PinChallenge.ConfirmationRequired) {
                                    Text(
                                        text = "Zertifikat unbekannt (SHA-256). Bitte Fingerabdruck mit dem Drucker vergleichen und erst dann bestätigen.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.tertiary
                                    )
                                    Text(
                                        text = "Host: ${challenge.hostPort}\nSubjekt: ${challenge.subject}\nSHA-256:\n${challenge.actualFingerprint}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedButton(onClick = { onQueryIpp(challenge.actualFingerprint) }) {
                                        Text("Zertifikat bestätigen & erneut abfragen")
                                    }
                                } else if (challenge is PinChallenge.Mismatch) {
                                    Text(
                                        text = "WARNUNG: Zertifikats-Fingerabdruck hat sich geändert. Verbindung abgebrochen, gespeicherter Pin bleibt erhalten.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                    Text(
                                        text = "Erwartet: ${challenge.expectedFingerprint}\nErhalten: ${challenge.actualFingerprint}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                        color = MaterialTheme.colorScheme.error
                                    )
                                } else if (!outcome.errorMessage.isNullOrBlank()) {
                                    Text(
                                        text = outcome.errorMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                } else if (outcome.isSuccess) {
                                    Text(
                                        text = "Abfrage erfolgreich (${outcome.printerInfo.makeAndModel ?: outcome.printerInfo.name}).",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }
        }

        // Bottom action bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.md),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onOpenNativeWebView,
                    modifier = Modifier.weight(0.4f)
                ) {
                    Text("IServ-Seite")
                }
                Button(
                    onClick = { onConfirmPrintRequest(activeProfile) },
                    enabled = !pageState.isFixturePreview && !activeProfile.isDisabled && selectedRuntimeValue != null,
                    modifier = Modifier.weight(0.6f)
                ) {
                    Text(
                        text = if (pageState.isFixturePreview) "Demo deaktiviert" else "Weiter zur Bestätigung",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
