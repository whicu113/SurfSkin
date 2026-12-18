package com.monkee.iservplan.printing.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.monkee.iservplan.printing.iserv.IservPrintProfile
import com.monkee.iservplan.ui.theme.AppSpacing

/**
 * Mandatory confirmation dialog displayed before triggering IServ's native submit button.
 * Submitting requires an explicit tap on "Druckauftrag senden"; dismissing never submits.
 */
@Composable
fun PrintConfirmDialog(
    profile: IservPrintProfile,
    copies: Int,
    pageCount: Int?,
    dataUnknownFlag: String?,
    costText: String,
    externalIpWarning: String?,
    isFixturePreview: Boolean,
    onConfirmSend: () -> Unit,
    onOpenNativeWebView: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Druckauftrag bestätigen",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                ConfirmRow("IServ-Druckprofil", profile.label)
                ConfirmRow("Raum", profile.room.ifBlank { "Ohne Raum" })
                if (!profile.encodedOptions.isEmpty) {
                    ConfirmRow("Profilvarianten", profile.encodedOptions.asLabels().joinToString(", "))
                }
                val pageSummary = when {
                    pageCount != null && dataUnknownFlag != null ->
                        "$pageCount Seiten (Zusatzangabe data-unknown=$dataUnknownFlag)"
                    pageCount != null -> "$pageCount Seiten"
                    else -> "Nicht ermittelbar"
                }
                ConfirmRow("Seiten pro Kopie", pageSummary)
                ConfirmRow("Kopien", copies.toString())
                ConfirmRow("Kosten", costText)

                if (!externalIpWarning.isNullOrBlank()) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = AppSpacing.xxs))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = externalIpWarning,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                if (isFixturePreview) {
                    Text(
                        text = "Fixture-Vorschau aktiv: Es wird kein echter Druckauftrag ausgelöst.",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Text(
                        text = "Die Übermittlung erfolgt ausschließlich über das bestehende IServ-Formular.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmSend,
                enabled = !isFixturePreview && !profile.isDisabled
            ) {
                Text("Druckauftrag senden")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                TextButton(onClick = onOpenNativeWebView) {
                    Text("IServ öffnen")
                }
                TextButton(onClick = onDismiss) {
                    Text("Abbrechen")
                }
            }
        }
    )
}

@Composable
private fun ConfirmRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.42f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(0.58f)
        )
    }
}
