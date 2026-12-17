package com.monkee.iservplan.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
    primary              = BrandPrimaryDark,
    onPrimary            = DarkBackground,
    primaryContainer     = BrandPrimaryContainerDark,
    onPrimaryContainer   = BrandPrimaryContainer,
    secondary            = StatusNormalLight,
    onSecondary          = DarkBackground,
    background           = DarkBackground,
    onBackground         = DarkTextPrimary,
    surface              = DarkSurface,
    onSurface            = DarkTextPrimary,
    surfaceVariant       = DarkSurfaceElevated,
    onSurfaceVariant     = DarkTextSecondary,
    outline              = DarkBorder,
    outlineVariant       = Color(0xFF1F2937),
    error                = StatusCancelledLight,
    onError              = DarkBackground
)

private val LightColorScheme = lightColorScheme(
    primary              = BrandPrimary,
    onPrimary            = LightSurface,
    primaryContainer     = BrandPrimaryContainer,
    onPrimaryContainer   = BrandOnPrimaryContainer,
    secondary            = StatusNormal,
    onSecondary          = LightSurface,
    background           = LightBackground,
    onBackground         = LightTextPrimary,
    surface              = LightSurface,
    onSurface            = LightTextPrimary,
    surfaceVariant       = LightSurfaceElevated,
    onSurfaceVariant     = LightTextSecondary,
    outline              = LightBorder,
    outlineVariant       = Color(0xFFE2E8F0),
    error                = StatusCancelled,
    onError              = LightSurface
)

@Composable
fun IServPlanTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    val palette = if (darkTheme) DarkTagesbandPalette else LightTagesbandPalette
    CompositionLocalProvider(LocalTagesbandPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography  = AppTypography,
            content     = content
        )
    }
}
