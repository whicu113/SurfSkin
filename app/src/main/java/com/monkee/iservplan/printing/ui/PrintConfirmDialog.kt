package com.monkee.iservplan.printing.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.monkee.iservplan.printing.core.PrintConfirmationFormatter
import com.monkee.iservplan.printing.iserv.IservPrintProfile
import com.monkee.iservplan.ui.theme.AppSpacing
import com.monkee.iservplan.ui.theme.SpaceGroteskFontFamily
import com.monkee.iservplan.ui.theme.TagesbandDimens
import com.monkee.iservplan.ui.theme.TagesbandTheme
import androidx.compose.foundation.shape.RoundedCornerShape

/**
 * Mandatory confirmation dialog displayed before triggering IServ's native submit button.
 * Submitting requires an explicit tap on "Druckauftrag senden"; dismissing never submits.
 */
@Composable
fun PrintConfirmDialog(
    profile: IservPrintProfile,
    copies: Int,
    pageCount: Int?,
    costText: String,
    externalIpWarning: String?,
    certificateStatus: String?,
    isFixturePreview: Boolean,
    onConfirmSend: () -> Unit,
    onOpenNativeWebView: () -> Unit,
    onDismiss: () -> Unit
) {
    val tb = TagesbandTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tb.tabBar,
        titleContentColor = tb.ink,
        textContentColor = tb.textSubtitle,
        shape = RoundedCornerShape(TagesbandDimens.blockRadius),
        title = {
            Text(
                text = "Druckauftrag bestätigen",
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge,
                color = tb.ink
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                ConfirmRow("IServ-Druckprofil", profile.label)
                ConfirmRow("Raum", profile.room.ifBlank { "Ohne Raum" })
                if (!profile.encodedOptions.isEmpty) {
                    ConfirmRow("Profilvarianten", profile.encodedOptions.asLabels().joinToString(", "))
                }
                ConfirmRow("Seiten pro Kopie", PrintConfirmationFormatter.pagesLabel(pageCount))
                ConfirmRow("Kopien", copies.toString())
                ConfirmRow("Kosten", PrintConfirmationFormatter.costLabel(costText))
                if (!certificateStatus.isNullOrBlank()) {
                    ConfirmRow("Zertifikat", certificateStatus)
                }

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

                TextButton(
                    onClick = onOpenNativeWebView,
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text("IServ öffnen")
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
            TextButton(onClick = onDismiss) {
                Text("Abbrechen")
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
