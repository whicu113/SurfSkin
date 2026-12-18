package com.monkee.iservplan.printing.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.monkee.iservplan.printing.iserv.GroupingStatus
import com.monkee.iservplan.printing.iserv.PrinterProfileGroup
import com.monkee.iservplan.ui.components.AppStatusPill
import com.monkee.iservplan.ui.theme.AppRadius
import com.monkee.iservplan.ui.theme.AppSpacing

/**
 * Compact card representing either a suggested/confirmed printer profile family
 * or a single unresolved IServ print profile.
 */
@Composable
fun IservPrinterGroupCard(
    group: PrinterProfileGroup,
    selectedRuntimeValue: String?,
    hasIppInfo: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containsSelected = group.profiles.any { it.runtimeValue == selectedRuntimeValue && it.runtimeValue.isNotBlank() }
    val allHidden = group.profiles.all { it.isHiddenByIserv }
    val variantLabels = group.profiles
        .flatMap { it.encodedOptions.asLabels() }
        .distinct()

    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppRadius.md),
        color = if (containsSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (containsSelected) 1.5.dp else 1.dp,
            color = if (containsSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                Surface(
                    shape = RoundedCornerShape(AppRadius.sm),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = if (allHidden) 0.08f else 0.14f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Print,
                        contentDescription = null,
                        tint = if (allHidden) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.padding(AppSpacing.xs).size(20.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = group.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(group.room.ifBlank { "Ohne Raum" })
                            append(" · ")
                            append(
                                if (group.profiles.size == 1) "1 IServ-Druckprofil"
                                else "${group.profiles.size} IServ-Druckprofile"
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Details öffnen",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (group.status) {
                    GroupingStatus.SUGGESTED_PROFILE_FAMILY -> AppStatusPill(
                        label = "Profilfamilie – nicht verifiziert",
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    GroupingStatus.USER_CONFIRMED -> AppStatusPill(
                        label = "Vom Nutzer bestätigt",
                        color = MaterialTheme.colorScheme.secondary
                    )
                    GroupingStatus.VERIFIED_DEVICE -> AppStatusPill(
                        label = "Verifiziertes Gerät",
                        color = MaterialTheme.colorScheme.primary
                    )
                    GroupingStatus.UNRESOLVED -> AppStatusPill(
                        label = "Einzelprofil",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (containsSelected) {
                    AppStatusPill(
                        label = "Ausgewählt",
                        color = MaterialTheme.colorScheme.primary,
                        filled = true
                    )
                }

                if (hasIppInfo) {
                    AppStatusPill(
                        label = "IPP-Info",
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                if (allHidden) {
                    AppStatusPill(
                        label = "Ausgeblendet",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (variantLabels.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    variantLabels.take(4).forEach { variant ->
                        Surface(
                            shape = RoundedCornerShape(AppRadius.xs),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                        ) {
                            Text(
                                text = variant,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
