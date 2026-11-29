package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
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

enum class ThemeMode {
  DARK,
  LIGHT,
  SYSTEM,
}

data class NovaExtendedColors(
  val border: Color,
  val surfaceElevated: Color,
  val accentMuted: Color,
  val warning: Color,
  val codeBackground: Color,
)

val LocalNovaColors = staticCompositionLocalOf {
  NovaExtendedColors(
    border = DarkBorder,
    surfaceElevated = DarkSurfaceElevated,
    accentMuted = DarkAccentMuted,
    warning = DarkWarning,
    codeBackground = Color(0xFF0D0E10),
  )
}

private val NovaDarkColorScheme = darkColorScheme(
  primary = DarkAccent,
  onPrimary = Color(0xFF0A1714),
  primaryContainer = DarkAccentMuted,
  onPrimaryContainer = DarkTextPrimary,
  secondary = DarkTextSecondary,
  onSecondary = DarkBackground,
  secondaryContainer = DarkSurfaceElevated,
  onSecondaryContainer = DarkTextPrimary,
  tertiary = DarkAccent,
  background = DarkBackground,
  onBackground = DarkTextPrimary,
  surface = DarkSurface,
  onSurface = DarkTextPrimary,
  surfaceVariant = DarkSurfaceElevated,
  onSurfaceVariant = DarkTextSecondary,
  surfaceContainerLowest = DarkBackground,
  surfaceContainerLow = DarkSurface,
  surfaceContainer = DarkSurfaceElevated,
  surfaceContainerHigh = DarkSurfaceHigh,
  outline = DarkBorder,
  outlineVariant = DarkBorder,
  error = DarkError,
  onError = Color(0xFF1E0B0B),
)

private val NovaLightColorScheme = lightColorScheme(
  primary = LightAccent,
  onPrimary = Color.White,
  primaryContainer = LightAccentMuted,
  onPrimaryContainer = LightTextPrimary,
  secondary = LightTextSecondary,
  onSecondary = Color.White,
  secondaryContainer = LightSurfaceElevated,
  onSecondaryContainer = LightTextPrimary,
  tertiary = LightAccent,
  background = LightBackground,
  onBackground = LightTextPrimary,
  surface = LightSurface,
  onSurface = LightTextPrimary,
  surfaceVariant = LightSurfaceElevated,
  onSurfaceVariant = LightTextSecondary,
  surfaceContainerLowest = LightSurface,
  surfaceContainerLow = LightBackground,
  surfaceContainer = LightSurfaceElevated,
  surfaceContainerHigh = LightSurfaceHigh,
  outline = LightBorder,
  outlineVariant = LightBorder,
  error = LightError,
  onError = Color.White,
)

private val NovaShapes = Shapes(
  extraSmall = RoundedCornerShape(6.dp),
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(12.dp),
  large = RoundedCornerShape(16.dp),
  extraLarge = RoundedCornerShape(20.dp),
)

@Composable
fun NovaTheme(
  themeMode: ThemeMode = ThemeMode.DARK,
  content: @Composable () -> Unit,
) {
  val isDark = when (themeMode) {
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
  }

  val colorScheme = if (isDark) NovaDarkColorScheme else NovaLightColorScheme
  val extendedColors = if (isDark) {
    NovaExtendedColors(
      border = DarkBorder,
      surfaceElevated = DarkSurfaceElevated,
      accentMuted = DarkAccentMuted,
      warning = DarkWarning,
      codeBackground = Color(0xFF0D0E10),
    )
  } else {
    NovaExtendedColors(
      border = LightBorder,
      surfaceElevated = LightSurfaceElevated,
      accentMuted = LightAccentMuted,
      warning = LightWarning,
      codeBackground = Color(0xFFF1F2F4),
    )
  }

  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = (view.context as? Activity)?.window
      if (window != null) {
        WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !isDark
        WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !isDark
      }
    }
  }

  CompositionLocalProvider(LocalNovaColors provides extendedColors) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = NovaTypography,
      shapes = NovaShapes,
      content = content,
    )
  }
}
