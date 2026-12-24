package com.monkee.iservplan.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.monkee.iservplan.ui.theme.AppRadius
import com.monkee.iservplan.ui.theme.AppSpacing
import com.monkee.iservplan.ui.theme.InterFontFamily
import com.monkee.iservplan.ui.theme.SpaceGroteskFontFamily
import com.monkee.iservplan.ui.theme.SubjectPalette
import com.monkee.iservplan.ui.theme.TagesbandDimens
import com.monkee.iservplan.ui.theme.TagesbandInkDark
import com.monkee.iservplan.ui.theme.TagesbandInkLight
import com.monkee.iservplan.ui.theme.TagesbandTheme
import kotlin.math.abs

/**
 * Pure index resolver for [tagesbandAccentForKey] and [tagesbandAccentIndicesForKeys].
 */
fun tagesbandPreferredPaletteIndex(key: String, paletteSize: Int = SubjectPalette.size): Int {
    if (paletteSize <= 1) return 0
    if (key.isBlank()) return 0
    return abs(key.trim().lowercase().hashCode()) % paletteSize
}

/**
 * Assigns a deterministic palette index for every item in [keys] such that no two adjacent
 * items (index `i - 1` and `i`, or `i` and `i + 1`) ever share the same color when
 * `paletteSize >= 2`. Each entry starts from its preferred hash index and advances to the
 * next palette index if it collides with its previous or next neighbor.
 */
fun tagesbandAccentIndicesForKeys(
    keys: List<String>,
    paletteSize: Int = SubjectPalette.size
): List<Int> {
    if (keys.isEmpty()) return emptyList()
    if (paletteSize <= 1) return List(keys.size) { 0 }
    val preferred = keys.map { tagesbandPreferredPaletteIndex(it, paletteSize) }
    val result = IntArray(keys.size)
    for (i in keys.indices) {
        val prev = if (i > 0) result[i - 1] else -1
        val nextPreferred = if (i + 1 < keys.size) preferred[i + 1] else -1
        var idx = preferred[i]
        var attempts = 0
        while (attempts < paletteSize && (idx == prev || (paletteSize >= 3 && idx == nextPreferred))) {
            idx = (idx + 1) % paletteSize
            attempts++
        }
        // Fallback for 2-color palettes: only enforce difference from previous neighbor
        if (idx == prev) {
            idx = (prev + 1) % paletteSize
        }
        result[i] = idx
    }
    return result.toList()
}

/**
 * Returns a deterministic list of accent colors from [SubjectPalette] where no two adjacent
 * entries share the same color.
 */
fun tagesbandAccentsForKeys(keys: List<String>): List<Color> =
    tagesbandAccentIndicesForKeys(keys, SubjectPalette.size).map { SubjectPalette[it] }

/**
 * Returns a stable neon subject color from [SubjectPalette] for a single key.
 * For stacked lists, prefer [tagesbandAccentsForKeys] to prevent adjacent duplicates.
 */
fun tagesbandAccentForKey(key: String): Color =
    SubjectPalette[tagesbandPreferredPaletteIndex(key, SubjectPalette.size)]

/**
 * Returns high-contrast ink (near-black on bright palette cards, near-white on dark ones).
 */
fun tagesbandInkOn(background: Color): Color =
    if (background.luminance() > 0.34f) TagesbandInkLight else TagesbandInkDark

/**
 * Big bold Tagesband-style header used across Mail, Kanäle, and Drucken.
 */
@Composable
fun TagesbandScreenHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val colors = TagesbandTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = TagesbandDimens.sidePadding,
                end = AppSpacing.sm,
                top = AppSpacing.lg,
                bottom = AppSpacing.sm
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) {
            leading()
            Spacer(modifier = Modifier.width(AppSpacing.xs))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 30.sp,
                lineHeight = 34.sp,
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() }
            )
            if (subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            content = actions
        )
    }
}

/**
 * Horizontal rounded filter tile matching the Plan tab's weekday selector tiles.
 */
@Composable
fun TagesbandFilterTile(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    count: Int? = null
) {
    val colors = TagesbandTheme.colors
    val shape = RoundedCornerShape(TagesbandDimens.dayButtonRadius)
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 72.dp)
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = if (selected) colors.tabBar else colors.dayInactive,
        border = if (selected) BorderStroke(1.5.dp, colors.ink) else null
    ) {
        Column(
            modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = if (count != null && count > 0) "$label · $count" else label,
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 13.sp,
                color = if (selected) colors.ink else colors.textSubtitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .width(TagesbandDimens.dayColorBarWidth * 2)
                    .height(TagesbandDimens.dayColorBarHeight)
                    .clip(RoundedCornerShape(TagesbandDimens.dayColorBarRadius))
                    .background(if (selected) accentColor else accentColor.copy(alpha = 0.45f))
            )
        }
    }
}

/**
 * Subtle high-contrast pill placed inside colorful Tagesband cards.
 */
@Composable
fun TagesbandCardPill(
    label: String,
    onColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(AppRadius.full),
        color = onColor.copy(alpha = 0.14f)
    ) {
        Text(
            text = label,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            color = onColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = 2.dp)
        )
    }
}
