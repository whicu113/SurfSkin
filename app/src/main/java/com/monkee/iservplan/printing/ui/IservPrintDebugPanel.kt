package com.monkee.iservplan.printing.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.monkee.iservplan.printing.iserv.IservPrintDiagnostics
import com.monkee.iservplan.ui.theme.AppRadius
import com.monkee.iservplan.ui.theme.AppSpacing

/**
 * Debug-only diagnostic panel showing strictly redacted metadata and safe actions.
 * Never displays profile IDs, UUIDs, serials, IPs, hostnames, URIs, cookies, tokens,
 * filenames, document contents, or usernames.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IservPrintDebugPanel(
    diagnostics: IservPrintDiagnostics,
    canQueryIpp: Boolean,
    onRescanDom: () -> Unit,
    onRegroup: () -> Unit,
    onShowAllPrinters: () -> Unit,
    onLoadFixturePreview: () -> Unit,
    onQueryIpp: () -> Unit,
    onCopyDiagnostics: () -> Unit,
    onResetView: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppRadius.md),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Text(
                text = "Entwicklerdiagnose (Debug-Build)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )

            Surface(
                shape = RoundedCornerShape(AppRadius.sm),
                color = MaterialTheme.colorScheme.surface
            ) {
                Text(
                    text = diagnostics.toRedactedReport(),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppSpacing.sm)
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                OutlinedButton(onClick = onRescanDom) {
                    Text("DOM erneut einlesen")
                }
                OutlinedButton(onClick = onRegroup) {
                    Text("Gruppierung neu berechnen")
                }
                OutlinedButton(onClick = onShowAllPrinters) {
                    Text("Alle Drucker anzeigen")
                }
                OutlinedButton(onClick = onLoadFixturePreview) {
                    Text("Fixture-Vorschau laden")
                }
                OutlinedButton(
                    onClick = onQueryIpp,
                    enabled = canQueryIpp
                ) {
                    Text("IPP-Fähigkeiten abfragen")
                }
                OutlinedButton(onClick = onCopyDiagnostics) {
                    Text("Diagnose kopieren")
                }
                TextButton(onClick = onResetView) {
                    Text("Ansicht zurücksetzen")
                }
            }
        }
    }
}
