package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.domain.model.AppThemeMode

val LocalFridayPalette = staticCompositionLocalOf { LightFridayPalette }

private val FridayLightColorScheme = lightColorScheme(
    primary = LightFridayPalette.electricCyan,
    onPrimary = Color.White,
    primaryContainer = LightFridayPalette.panelElevated,
    onPrimaryContainer = LightFridayPalette.frostText,
    secondary = LightFridayPalette.steelBlue,
    onSecondary = Color.White,
    secondaryContainer = LightFridayPalette.panelSurface,
    onSecondaryContainer = LightFridayPalette.frostText,
    tertiary = LightFridayPalette.verifiedEmerald,
    onTertiary = Color.White,
    background = LightFridayPalette.voidNavy,
    onBackground = LightFridayPalette.frostText,
    surface = LightFridayPalette.panelSurface,
    onSurface = LightFridayPalette.frostText,
    surfaceVariant = LightFridayPalette.panelElevated,
    onSurfaceVariant = LightFridayPalette.mutedBlueGrey,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = LightFridayPalette.voidNavy,
    surfaceContainer = LightFridayPalette.panelSurface,
    surfaceContainerHigh = LightFridayPalette.panelElevated,
    outline = LightFridayPalette.hairlineSlate,
    outlineVariant = LightFridayPalette.steelDim,
    error = LightFridayPalette.crimsonDenied,
    onError = Color.White
)

private val FridayDarkColorScheme = darkColorScheme(
    primary = DarkFridayPalette.electricCyan,
    onPrimary = DarkFridayPalette.voidNavy,
    primaryContainer = DarkFridayPalette.panelElevated,
    onPrimaryContainer = DarkFridayPalette.iceBlue,
    secondary = DarkFridayPalette.steelBlue,
    onSecondary = DarkFridayPalette.frostText,
    secondaryContainer = DarkFridayPalette.panelSurface,
    onSecondaryContainer = DarkFridayPalette.frostText,
    tertiary = DarkFridayPalette.verifiedEmerald,
    onTertiary = DarkFridayPalette.voidNavy,
    background = DarkFridayPalette.voidNavy,
    onBackground = DarkFridayPalette.frostText,
    surface = DarkFridayPalette.panelSurface,
    onSurface = DarkFridayPalette.frostText,
    surfaceVariant = DarkFridayPalette.panelElevated,
    onSurfaceVariant = DarkFridayPalette.mutedBlueGrey,
    surfaceContainerLowest = DarkFridayPalette.voidNavy,
    surfaceContainerLow = DarkFridayPalette.deepSpace,
    surfaceContainer = DarkFridayPalette.panelSurface,
    surfaceContainerHigh = DarkFridayPalette.panelElevated,
    outline = DarkFridayPalette.hairlineSlate,
    outlineVariant = DarkFridayPalette.steelDim,
    error = DarkFridayPalette.crimsonDenied,
    onError = DarkFridayPalette.voidNavy
)

// Precision angular instrumentation geometry
val FridayShapes = Shapes(
    small = CutCornerShape(4.dp),
    medium = CutCornerShape(topEnd = 10.dp, bottomStart = 10.dp),
    large = CutCornerShape(topEnd = 14.dp, bottomStart = 14.dp),
    extraLarge = RoundedCornerShape(4.dp)
)

@Composable
fun FridayTheme(
    themeMode: AppThemeMode = AppThemeMode.LIGHT,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val palette = if (useDark) DarkFridayPalette else LightFridayPalette
    if (activeFridayPalette != palette) {
        activeFridayPalette = palette
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !useDark
            controller.isAppearanceLightNavigationBars = !useDark
        }
    }

    CompositionLocalProvider(LocalFridayPalette provides palette) {
        MaterialTheme(
            colorScheme = if (useDark) FridayDarkColorScheme else FridayLightColorScheme,
            typography = FridayTypography,
            shapes = FridayShapes,
            content = content
        )
    }
}
