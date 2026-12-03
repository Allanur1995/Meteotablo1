package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.domain.LocalizationManager
import com.example.model.AppLanguage
import com.example.model.CockpitThemeMode

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.RU }

data class CockpitThemeController(
  val isNightMode: Boolean,
  val themeMode: CockpitThemeMode,
  val toggleCockpitMode: () -> Unit = {},
  val setCockpitMode: (CockpitThemeMode) -> Unit = {},
)

val LocalCockpitTheme = staticCompositionLocalOf {
  CockpitThemeController(
    isNightMode = false,
    themeMode = CockpitThemeMode.DAY,
  )
}

@Composable
fun tr(ru: String, en: String): String =
  LocalizationManager.translateFallback(LocalAppLanguage.current, ru, en)

@Composable
fun tr(ru: String, en: String, tk: String): String =
  LocalizationManager.pick(LocalAppLanguage.current, ru, en, tk)

private val MeteoDayColorScheme =
  lightColorScheme(
    primary = Color(0xFF1E40AF),
    onPrimary = Color.White,
    secondary = Color(0xFFC85A00),
    onSecondary = Color.White,
    background = DayMeteoPalette.bezelSurface,
    onBackground = DayMeteoPalette.textPrimary,
    surface = DayMeteoPalette.panelSurface,
    onSurface = DayMeteoPalette.textPrimary,
    surfaceVariant = DayMeteoPalette.secondaryFieldBackground,
    onSurfaceVariant = DayMeteoPalette.textSecondary,
    outline = DayMeteoPalette.border,
  )

private val MeteoNightColorScheme =
  darkColorScheme(
    primary = Color(0xFFFF5252),
    onPrimary = Color(0xFF1F0406),
    secondary = Color(0xFFFF7A59),
    onSecondary = Color(0xFF1A0505),
    background = NightMeteoPalette.bezelSurface,
    onBackground = NightMeteoPalette.textPrimary,
    surface = NightMeteoPalette.panelSurface,
    onSurface = NightMeteoPalette.textPrimary,
    surfaceVariant = NightMeteoPalette.secondaryFieldBackground,
    onSurfaceVariant = NightMeteoPalette.textSecondary,
    outline = NightMeteoPalette.border,
  )

private val MeteoDarkBlueNightColorScheme =
  darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF061224),
    secondary = Color(0xFFFF981A),
    onSecondary = Color(0xFF1C0E00),
    background = DarkBlueNightMeteoPalette.bezelSurface,
    onBackground = DarkBlueNightMeteoPalette.textPrimary,
    surface = DarkBlueNightMeteoPalette.panelSurface,
    onSurface = DarkBlueNightMeteoPalette.textPrimary,
    surfaceVariant = DarkBlueNightMeteoPalette.secondaryFieldBackground,
    onSurfaceVariant = DarkBlueNightMeteoPalette.textSecondary,
    outline = DarkBlueNightMeteoPalette.border,
  )

@Composable
fun CockpitThemeProvider(
  isNightMode: Boolean = false,
  themeMode: CockpitThemeMode = if (isNightMode) CockpitThemeMode.NIGHT_RED else CockpitThemeMode.DAY,
  appLanguage: AppLanguage = AppLanguage.RU,
  onToggleNight: () -> Unit = {},
  onSelectThemeMode: (CockpitThemeMode) -> Unit = {},
  content: @Composable () -> Unit,
) {
  val controller = remember(isNightMode, themeMode, onToggleNight, onSelectThemeMode) {
    CockpitThemeController(
      isNightMode = isNightMode,
      themeMode = themeMode,
      toggleCockpitMode = onToggleNight,
      setCockpitMode = onSelectThemeMode,
    )
  }

  val palette = when (themeMode) {
    CockpitThemeMode.DAY -> DayMeteoPalette
    CockpitThemeMode.NIGHT_DARK_BLUE -> DarkBlueNightMeteoPalette
    CockpitThemeMode.NIGHT_RED -> NightMeteoPalette
  }
  val colorScheme = when (themeMode) {
    CockpitThemeMode.DAY -> MeteoDayColorScheme
    CockpitThemeMode.NIGHT_DARK_BLUE -> MeteoDarkBlueNightColorScheme
    CockpitThemeMode.NIGHT_RED -> MeteoNightColorScheme
  }

  CompositionLocalProvider(
    LocalMeteoPalette provides palette,
    LocalAppLanguage provides appLanguage,
    LocalCockpitTheme provides controller,
  ) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = Typography,
      content = content,
    )
  }
}

@Composable
fun MeteoTabloTheme(
  isNightMode: Boolean = false,
  themeMode: CockpitThemeMode = if (isNightMode) CockpitThemeMode.NIGHT_RED else CockpitThemeMode.DAY,
  appLanguage: AppLanguage = AppLanguage.RU,
  onToggleNight: () -> Unit = {},
  onSelectThemeMode: (CockpitThemeMode) -> Unit = {},
  content: @Composable () -> Unit,
) {
  CockpitThemeProvider(
    isNightMode = isNightMode,
    themeMode = themeMode,
    appLanguage = appLanguage,
    onToggleNight = onToggleNight,
    onSelectThemeMode = onSelectThemeMode,
    content = content,
  )
}
