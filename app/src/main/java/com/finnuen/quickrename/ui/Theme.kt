package com.finnuen.quickrename.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/** How the app decides between the light and dark palettes. Persisted in settings. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

private val LightColors = lightColorScheme(
  primary = Color(0xFF00696F),
  onPrimary = Color(0xFFFFFFFF),
  primaryContainer = Color(0xFF9CF1F6),
  onPrimaryContainer = Color(0xFF002022),
  secondary = Color(0xFF4A6365),
  onSecondary = Color(0xFFFFFFFF),
  secondaryContainer = Color(0xFFCCE8E9),
  onSecondaryContainer = Color(0xFF051F20),
  tertiary = Color(0xFF51606C),
  onTertiary = Color(0xFFFFFFFF),
  background = Color(0xFFF8FBFA),
  onBackground = Color(0xFF171D1D),
  surface = Color(0xFFF8FBFA),
  onSurface = Color(0xFF171D1D),
  surfaceVariant = Color(0xFFDAE4E4),
  onSurfaceVariant = Color(0xFF3F4949),
  outline = Color(0xFF6F797A),
  outlineVariant = Color(0xFFBEC8C8),
  surfaceDim = Color(0xFFD8DBDA),
  surfaceBright = Color(0xFFF8FBFA),
  surfaceContainerLowest = Color(0xFFFFFFFF),
  surfaceContainerLow = Color(0xFFF2F5F4),
  surfaceContainer = Color(0xFFECEFEE),
  surfaceContainerHigh = Color(0xFFE6E9E8),
  surfaceContainerHighest = Color(0xFFE0E3E2),
  error = Color(0xFFBA1A1A),
  onError = Color(0xFFFFFFFF),
  errorContainer = Color(0xFFFFDAD6),
  onErrorContainer = Color(0xFF410002),
)

private val DarkColors = darkColorScheme(
  // Night Owl, using OpenChamber's dark palette as the single hue: every surface is a step
  // of the same navy, so the bars, the list and the tools read as one material rather than
  // as black panels pasted onto blue. Keep new colours on this ramp.
  primary = Color(0xFF82AAFF),
  onPrimary = Color(0xFF04101C),
  primaryContainer = Color(0xFF163A5E),
  onPrimaryContainer = Color(0xFFD6E4FF),
  secondary = Color(0xFF7FDBCA),
  onSecondary = Color(0xFF04101C),
  secondaryContainer = Color(0xFF1A2F44),
  onSecondaryContainer = Color(0xFFD6E4FF),
  tertiary = Color(0xFFC792EA),
  onTertiary = Color(0xFF190B26),
  background = Color(0xFF04101C),
  onBackground = Color(0xFFE5E7EA),
  surface = Color(0xFF061522),
  onSurface = Color(0xFFE5E7EA),
  surfaceVariant = Color(0xFF0A1B2B),
  onSurfaceVariant = Color(0xFF7E8692),
  outline = Color(0xFF1C3347),
  outlineVariant = Color(0xFF142A3D),
  surfaceDim = Color(0xFF030C16),
  surfaceBright = Color(0xFF0E2234),
  surfaceContainerLowest = Color(0xFF030E19),
  surfaceContainerLow = Color(0xFF081827),
  surfaceContainer = Color(0xFF0A1B2B),
  surfaceContainerHigh = Color(0xFF0D2133),
  surfaceContainerHighest = Color(0xFF11273B),
  error = Color(0xFFEF5350),
  onError = Color(0xFF2A0808),
  errorContainer = Color(0xFF3A1E2A),
  onErrorContainer = Color(0xFFFFD9DC),
)

@Composable
fun QuickRenameTheme(mode: ThemeMode, content: @Composable () -> Unit) {
  val dark = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
  }
  // The bars belong to the theme the user picked, not to the system's day/night setting:
  // a dark app in a light system still needs light status-bar icons.
  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = (view.context as? Activity)?.window ?: return@SideEffect
      val controller = WindowCompat.getInsetsController(window, view)
      controller.isAppearanceLightStatusBars = !dark
      controller.isAppearanceLightNavigationBars = !dark
    }
  }
  MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, content = content)
}
