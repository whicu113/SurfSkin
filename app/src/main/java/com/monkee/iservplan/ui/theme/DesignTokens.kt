package com.monkee.iservplan.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.monkee.iservplan.R

@OptIn(ExperimentalTextApi::class)
val SpaceGroteskFontFamily = FontFamily(
    Font(
        resId = R.font.space_grotesk,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500))
    ),
    Font(
        resId = R.font.space_grotesk,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700))
    )
)

@OptIn(ExperimentalTextApi::class)
val InterFontFamily = FontFamily(
    Font(
        resId = R.font.inter,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400))
    ),
    Font(
        resId = R.font.inter,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500))
    ),
    Font(
        resId = R.font.inter,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600))
    ),
    Font(
        resId = R.font.inter,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700))
    )
)

/**
 * Shared design tokens ensuring visual consistency across all screens and components.
 */
object AppSpacing {
    val xxs = 4.dp
    val xs  = 6.dp
    val sm  = 8.dp
    val md  = 12.dp
    val lg  = 16.dp
    val xl  = 20.dp
    val xxl = 24.dp
}

object AppRadius {
    val xs   = 6.dp
    val sm   = 8.dp
    val md   = 12.dp
    val lg   = 16.dp
    val xl   = 24.dp
    val full = 999.dp
}

object AppSizes {
    val buttonHeight       = 50.dp
    val compactButtonHeight = 36.dp
    val iconSmall          = 16.dp
    val iconMedium         = 20.dp
    val iconLarge          = 24.dp
    val borderThin         = 1.dp
    val borderAccent       = 1.5.dp
    val maxContentWidth    = 640.dp
}

object AppAnim {
    const val fastMs   = 150
    const val mediumMs = 240
}

/**
 * Pixel-faithful layout constants for the Tagesband schedule screen (reference width 390 dp).
 */
object TagesbandDimens {
    val sidePadding = 20.dp
    val dayBarGap = 6.dp
    val dayButtonHeight = 60.dp
    val dayButtonRadius = 14.dp
    val dayColorBarWidth = 8.dp
    val dayColorBarHeight = 3.dp
    val dayColorBarRadius = 2.dp
    val dayBarToTitleGap = 18.dp
    val titleToSubtitleGap = 4.dp
    val subtitleToBandGap = 30.dp

    const val pxPerMinute = 1.25f
    val minBlockHeight = 44.dp
    val maxPauseBlockHeight = 160.dp
    val blockRadius = 18.dp
    val currentBlockRadius = 20.dp
    val currentBlockExtraWidthPerSide = 6.dp
    val blockPaddingHorizontal = 16.dp
    val blockPaddingVertical = 12.dp

    val timeAxisWidth = 46.dp
    val railX = 55.dp
    val railWidth = 2.dp
    val blocksStartX = 72.dp
    val friendLaneWidth = 12.dp
    val blockToFriendLaneGap = 10.dp

    val nowPillWidth = 46.dp
    val nowPillHeight = 22.dp
    val nowLineThickness = 2.dp
    val progressTrackHeight = 6.dp
    val progressKnobDiameter = 12.dp
    val progressKnobBorder = 3.dp

    val tabBarHeight = 72.dp
    val tabIndicatorWidth = 28.dp
    val tabIndicatorHeight = 4.dp
    val tabIconSize = 24.dp

    val friendChipHeight = 26.dp
}

@Immutable
data class TagesbandPalette(
    val isDark: Boolean,
    val background: Color,
    val ink: Color,
    val textSecondary: Color,
    val textSubtitle: Color,
    val rail: Color,
    val tabBar: Color,
    val tabBarBorder: Color,
    val dayInactive: Color,
    val cancelStripeBg: Color,
    val cancelStripeFg: Color,
    val cancelText: Color,
    val pauseBorder: Color,
    val friendLesson: Color,
    val mutualFreeYellow: Color,
    val activeTabAccent: Color
)

val LightTagesbandPalette = TagesbandPalette(
    isDark = false,
    background = TagesbandBgLight,
    ink = TagesbandInkLight,
    textSecondary = TagesbandTextSecondaryLight,
    textSubtitle = TagesbandTextSubtitleLight,
    rail = TagesbandRailLight,
    tabBar = TagesbandTabBarLight,
    tabBarBorder = TagesbandTabBorderLight,
    dayInactive = TagesbandDayInactiveLight,
    cancelStripeBg = TagesbandCancelStripeBgLight,
    cancelStripeFg = TagesbandCancelStripeFgLight,
    cancelText = TagesbandCancelTextLight,
    pauseBorder = TagesbandPauseBorderLight,
    friendLesson = TagesbandInkLight,
    mutualFreeYellow = FriendMutualFreeYellow,
    activeTabAccent = SubjectOrange
)

val DarkTagesbandPalette = TagesbandPalette(
    isDark = true,
    background = TagesbandBgDark,
    ink = TagesbandInkDark,
    textSecondary = TagesbandTextSecondaryDark,
    textSubtitle = TagesbandTextSubtitleDark,
    rail = TagesbandRailDark,
    tabBar = TagesbandTabBarDark,
    tabBarBorder = TagesbandTabBorderDark,
    dayInactive = TagesbandDayInactiveDark,
    cancelStripeBg = TagesbandCancelStripeBgDark,
    cancelStripeFg = TagesbandCancelStripeFgDark,
    cancelText = TagesbandCancelTextDark,
    pauseBorder = TagesbandPauseBorderDark,
    friendLesson = TagesbandFriendLessonDark,
    mutualFreeYellow = FriendMutualFreeYellow,
    activeTabAccent = SubjectOrange
)

val LocalTagesbandPalette = staticCompositionLocalOf { LightTagesbandPalette }

object TagesbandTheme {
    val colors: TagesbandPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalTagesbandPalette.current
}

val AppTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.1).sp
    ),
    titleMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp
    ),
    bodySmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 14.sp
    )
)
