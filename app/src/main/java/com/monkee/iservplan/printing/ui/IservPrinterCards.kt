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
import com.monkee.iservplan.ui.components.TagesbandCardPill
import com.monkee.iservplan.ui.components.tagesbandAccentForKey
import com.monkee.iservplan.ui.components.tagesbandAccentsForKeys
import com.monkee.iservplan.ui.components.tagesbandInkOn
import com.monkee.iservplan.ui.theme.AppRadius
import com.monkee.iservplan.ui.theme.AppSpacing
import com.monkee.iservplan.ui.theme.SpaceGroteskFontFamily
import com.monkee.iservplan.ui.theme.TagesbandDimens
import com.monkee.iservplan.ui.theme.TagesbandTheme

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
    modifier: Modifier = Modifier,
    accentColor: androidx.compose.ui.graphics.Color = tagesbandAccentForKey(group.displayName)
) {
    val containsSelected = group.profiles.any { it.runtimeValue == selectedRuntimeValue && it.runtimeValue.isNotBlank() }
    val allHidden = group.profiles.all { it.isHiddenByIserv }
    val variantLabels = group.profiles
        .flatMap { it.encodedOptions.asLabels() }
        .distinct()

    val tb = TagesbandTheme.colors
    val cardBg = if (allHidden) tb.dayInactive else accentColor
    val cardInk = if (allHidden) tb.ink else tagesbandInkOn(cardBg)
    val cardMutedInk = if (allHidden) tb.textSecondary else cardInk.copy(alpha = 0.78f)
    val cardShape = RoundedCornerShape(TagesbandDimens.blockRadius)

    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = cardShape,
        color = cardBg,
        border = if (containsSelected) {
            BorderStroke(2.dp, tb.ink)
        } else if (allHidden) {
            BorderStroke(1.dp, tb.tabBarBorder)
        } else null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = TagesbandDimens.blockPaddingHorizontal,
                    vertical = TagesbandDimens.blockPaddingVertical + 2.dp
                ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                Surface(
                    shape = RoundedCornerShape(TagesbandDimens.dayButtonRadius),
                    color = cardInk.copy(alpha = 0.14f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Print,
                        contentDescription = null,
                        tint = cardInk,
                        modifier = Modifier.padding(AppSpacing.sm).size(20.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = group.displayName,
                        fontFamily = SpaceGroteskFontFamily,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = cardInk,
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
                        color = cardMutedInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Details öffnen",
                    tint = cardInk
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (group.status) {
                    GroupingStatus.SUGGESTED_PROFILE_FAMILY -> TagesbandCardPill(
                        label = "Gruppe (ungeprüft)",
                        onColor = cardInk
                    )
                    GroupingStatus.USER_CONFIRMED -> TagesbandCardPill(
                        label = "Bestätigt",
                        onColor = cardInk
                    )
                    GroupingStatus.VERIFIED_DEVICE -> TagesbandCardPill(
                        label = "Verifiziert",
                        onColor = cardInk
                    )
                    GroupingStatus.UNRESOLVED -> TagesbandCardPill(
                        label = "Einzeldrucker",
                        onColor = cardInk
                    )
                }

                if (containsSelected) {
                    TagesbandCardPill(
                        label = "Ausgewählt",
                        onColor = cardInk
                    )
                }

                if (hasIppInfo) {
                    TagesbandCardPill(
                        label = "IPP-Info",
                        onColor = cardInk
                    )
                }

                if (allHidden) {
                    TagesbandCardPill(
                        label = "Ausgeblendet",
                        onColor = cardInk
                    )
                }
            }

            if (variantLabels.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    variantLabels.take(4).forEach { variant ->
                        TagesbandCardPill(
                            label = variant,
                            onColor = cardInk
                        )
                    }
                }
            }
        }
    }
}
