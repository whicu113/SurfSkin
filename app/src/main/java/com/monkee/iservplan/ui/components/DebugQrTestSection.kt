package com.monkee.iservplan.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.monkee.iservplan.cases.android.ShareHelper
import com.monkee.iservplan.ui.theme.AppRadius
import com.monkee.iservplan.ui.theme.AppSizes
import com.monkee.iservplan.ui.theme.AppSpacing

/**
 * Debug-only QR & Share/Import test section inside Developer Options (`FLAG_DEBUGGABLE`).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DebugQrTestSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var inputText by remember { mutableStateOf("SurfSkin-QR-Test-123") }
    var showQr by remember { mutableStateOf(false) }
    var showScanner by remember { mutableStateOf(false) }
    var scannedText by remember { mutableStateOf<String?>(null) }
    var statusError by remember { mutableStateOf<String?>(null) }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            ShareHelper.readTextFromUri(context, uri)
                .onSuccess { text ->
                    scannedText = text
                    statusError = null
                    showScanner = false
                }
                .onFailure { err ->
                    statusError = err.message ?: "Datei konnte nicht gelesen werden."
                }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "QR-TEST (NUR DEBUG-BUILD)",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(AppSpacing.sm))

        OutlinedTextField(
            value = inputText,
            onValueChange = { inputText = it },
            label = { Text("QR-Text / Trade-Payload") },
            placeholder = { Text("Text eingeben...") },
            singleLine = false,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(AppSpacing.sm))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            Button(
                onClick = {
                    showQr = !showQr
                    if (showQr) showScanner = false
                },
                shape = RoundedCornerShape(AppRadius.md)
            ) {
                Icon(
                    imageVector = Icons.Rounded.QrCode2,
                    contentDescription = null,
                    modifier = Modifier.size(AppSizes.iconSmall)
                )
                Spacer(modifier = Modifier.size(AppSpacing.xs))
                Text(if (showQr) "QR schließen" else "QR anzeigen")
            }

            OutlinedButton(
                onClick = {
                    showScanner = !showScanner
                    if (showScanner) {
                        showQr = false
                        statusError = null
                    }
                },
                shape = RoundedCornerShape(AppRadius.md)
            ) {
                Icon(
                    imageVector = Icons.Rounded.QrCodeScanner,
                    contentDescription = null,
                    modifier = Modifier.size(AppSizes.iconSmall)
                )
                Spacer(modifier = Modifier.size(AppSpacing.xs))
                Text(if (showScanner) "Scanner zu" else "Scanner")
            }

            OutlinedButton(
                onClick = {
                    if (inputText.isNotBlank()) {
                        ShareHelper.shareText(context, inputText)
                    }
                },
                enabled = inputText.isNotBlank(),
                shape = RoundedCornerShape(AppRadius.md)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = null,
                    modifier = Modifier.size(AppSizes.iconSmall)
                )
                Spacer(modifier = Modifier.size(AppSpacing.xs))
                Text("Teilen")
            }

            OutlinedButton(
                onClick = {
                    openDocumentLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                },
                shape = RoundedCornerShape(AppRadius.md)
            ) {
                Icon(
                    imageVector = Icons.Rounded.FileOpen,
                    contentDescription = null,
                    modifier = Modifier.size(AppSizes.iconSmall)
                )
                Spacer(modifier = Modifier.size(AppSpacing.xs))
                Text("Datei")
            }

            OutlinedButton(
                onClick = {
                    ShareHelper.readFromClipboard(context)
                        .onSuccess { text ->
                            scannedText = text
                            statusError = null
                        }
                        .onFailure { err ->
                            statusError = err.message ?: "Zwischenablage konnte nicht gelesen werden."
                        }
                },
                shape = RoundedCornerShape(AppRadius.md)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentPaste,
                    contentDescription = null,
                    modifier = Modifier.size(AppSizes.iconSmall)
                )
                Spacer(modifier = Modifier.size(AppSpacing.xs))
                Text("Einfügen")
            }
        }

        if (showQr) {
            Spacer(modifier = Modifier.height(AppSpacing.sm))
            QrCodeView(text = inputText)
        }

        if (showScanner) {
            Spacer(modifier = Modifier.height(AppSpacing.sm))
            QrScannerView(
                onResult = { text ->
                    scannedText = text
                    statusError = null
                    showScanner = false
                },
                onError = { msg ->
                    statusError = msg
                    showScanner = false
                }
            )
        }

        if (statusError != null) {
            Spacer(modifier = Modifier.height(AppSpacing.sm))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(AppRadius.md),
                color = MaterialTheme.colorScheme.errorContainer
            ) {
                Text(
                    text = statusError!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(AppSpacing.md)
                )
            }
        }

        if (scannedText != null) {
            Spacer(modifier = Modifier.height(AppSpacing.sm))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(AppRadius.md),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Column(modifier = Modifier.padding(AppSpacing.md)) {
                    Text(
                        text = "Gelesener Text (${scannedText!!.toByteArray(Charsets.UTF_8).size} Bytes):",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.xs))
                    Text(
                        text = scannedText!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
