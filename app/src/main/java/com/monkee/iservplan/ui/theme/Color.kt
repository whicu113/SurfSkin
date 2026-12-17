package com.monkee.iservplan.ui.theme

import androidx.compose.ui.graphics.Color

// ── Tagesband Core Tokens (Light) ────────────────────────────────────────
val TagesbandBgLight            = Color(0xFFF5F4F0)
val TagesbandInkLight           = Color(0xFF111111)
val TagesbandTextSecondaryLight = Color(0xFF5C5F66)
val TagesbandTextSubtitleLight  = Color(0xFF3A3D44)
val TagesbandRailLight          = Color(0xFFDAD8CF)
val TagesbandTabBarLight        = Color(0xFFFFFFFF)
val TagesbandTabBorderLight     = Color(0xFFE4E2DA)
val TagesbandDayInactiveLight   = Color(0xFFECEAE3)
val TagesbandCancelStripeBgLight = Color(0xFFEEECE5)
val TagesbandCancelStripeFgLight = Color(0xFFDEDBD0)
val TagesbandCancelTextLight    = Color(0xFF4B4E55)
val TagesbandPauseBorderLight   = Color(0xFFBDBAAE)

// ── Tagesband Core Tokens (Dark) ─────────────────────────────────────────
val TagesbandBgDark             = Color(0xFF0E0F12)
val TagesbandInkDark            = Color(0xFFF2F2EE)
val TagesbandTextSecondaryDark  = Color(0xFF9BA0AA)
val TagesbandTextSubtitleDark   = Color(0xFFC4C8D0)
val TagesbandRailDark           = Color(0xFF2C3038)
val TagesbandTabBarDark         = Color(0xFF17191D)
val TagesbandTabBorderDark      = Color(0xFF262930)
val TagesbandDayInactiveDark    = Color(0xFF22252C)
val TagesbandCancelStripeBgDark = Color(0xFF1E2026)
val TagesbandCancelStripeFgDark = Color(0xFF2D313B)
val TagesbandCancelTextDark     = Color(0xFF9BA0AA)
val TagesbandPauseBorderDark    = Color(0xFF4A4E58)
val TagesbandFriendLessonDark   = Color(0xFFD8DADF)

// ── Subject Color Palette (Subway-Line Inspired) ─────────────────────────
val SubjectGreen   = Color(0xFF1FBF75)
val SubjectOrange  = Color(0xFFFF7A1A)
val SubjectViolet  = Color(0xFF6A47FF)
val SubjectPink    = Color(0xFFFF4D8D)
val SubjectBlue    = Color(0xFF2D8CFF)
val SubjectCyan    = Color(0xFF00B8D9)
val SubjectLime    = Color(0xFFA3D900)

val SubjectPalette: List<Color> = listOf(
    SubjectGreen,
    SubjectOrange,
    SubjectViolet,
    SubjectPink,
    SubjectBlue,
    SubjectCyan,
    SubjectLime
)

// Dedicated friend avatar palette (distinct from SubjectPalette)
val FriendColorPalette: List<Color> = listOf(
    Color(0xFF0D9488), // Teal
    Color(0xFFE11D48), // Rose
    Color(0xFF4F46E5), // Indigo
    Color(0xFFD97706), // Amber
    Color(0xFF0284C7), // Sky
    Color(0xFFC026D3), // Fuchsia
    Color(0xFF059669)  // Emerald
)

// Reserved exclusively for "both free" (never assigned to any subject)
val FriendMutualFreeYellow = Color(0xFFFFD84A)

// ── Brand & Semantic Tokens (Shared across Screens) ──────────────────────
val BrandPrimary          = SubjectOrange
val BrandPrimaryDark      = SubjectOrange
val BrandPrimaryContainer = Color(0xFFFFEDE0)
val BrandPrimaryContainerDark = Color(0xFF3A2210)
val BrandOnPrimaryContainer   = Color(0xFF6E2E00)

val LightBackground       = TagesbandBgLight
val LightSurface          = TagesbandTabBarLight
val LightSurfaceElevated  = TagesbandDayInactiveLight
val LightBorder           = TagesbandTabBorderLight
val LightTextPrimary      = TagesbandInkLight
val LightTextSecondary    = TagesbandTextSecondaryLight

val DarkBackground        = TagesbandBgDark
val DarkSurface           = TagesbandTabBarDark
val DarkSurfaceElevated   = TagesbandDayInactiveDark
val DarkBorder            = TagesbandTabBorderDark
val DarkTextPrimary       = TagesbandInkDark
val DarkTextSecondary     = TagesbandTextSecondaryDark

val StatusNormal          = SubjectGreen
val StatusNormalLight     = SubjectGreen
val StatusNormalBgLight   = Color(0xFFEAF9F1)
val StatusNormalBgDark    = Color(0xFF0D2B1D)

val StatusCancelled       = Color(0xFFDC2626)
val StatusCancelledLight  = Color(0xFFF87171)
val StatusCancelledBgLight = Color(0xFFFEF2F2)
val StatusCancelledBgDark = Color(0xFF450A0A)

val StatusSubstitution    = SubjectOrange
val StatusSubstitutionLight = SubjectOrange
val StatusEva             = SubjectBlue
val StatusEvaLight        = SubjectBlue
val StatusRoomChange      = SubjectViolet
val StatusRoomChangeLight = SubjectViolet

// Legacy aliases kept for compatibility
val Primary = BrandPrimary
val Accent  = StatusNormal
