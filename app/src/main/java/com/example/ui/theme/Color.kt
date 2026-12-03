package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class MeteoPalette(
  val outerFrame: Color,
  val bezelSurface: Color,
  val panelSurface: Color,
  val fieldBackground: Color,
  val secondaryFieldBackground: Color,
  val buttonBackground: Color,
  val buttonActiveBackground: Color,
  val border: Color,
  val borderStrong: Color,
  val textPrimary: Color,
  val textSecondary: Color,
  val textMuted: Color,
  val metarAmber: Color,
  val windArrow: Color,
  val headwindPositive: Color,
  val tailwindNegative: Color,
  val runwayFill: Color,
  val runwayStroke: Color,
  val compassStroke: Color,
  val statusBarBg: Color,
  val accentCyan: Color = Color(0xFF0284C7),
)

val DayMeteoPalette =
  MeteoPalette(
    outerFrame = Color(0xFF0A0D12),
    bezelSurface = Color(0xFFD5DAE1),
    panelSurface = Color(0xFFF3F5F8),
    fieldBackground = Color(0xFFFFFFFF),
    secondaryFieldBackground = Color(0xFFE7EBF0),
    buttonBackground = Color(0xFFFFFFFF),
    buttonActiveBackground = Color(0xFFDBEAFE),
    border = Color(0xFF8C96A4),
    borderStrong = Color(0xFF525D6B),
    textPrimary = Color(0xFF0D1117),
    textSecondary = Color(0xFF334155),
    textMuted = Color(0xFF64748B),
    metarAmber = Color(0xFFC85A00),
    windArrow = Color(0xFFD95300),
    headwindPositive = Color(0xFF0D7A3E),
    tailwindNegative = Color(0xFFC62828),
    runwayFill = Color(0xFFFCFDFF),
    runwayStroke = Color(0xFF1E293B),
    compassStroke = Color(0xFF1E293B),
    statusBarBg = Color(0xFFE8ECF1),
    accentCyan = Color(0xFF0284C7),
  )

val NightMeteoPalette =
  MeteoPalette(
    outerFrame = Color(0xFF030102),
    bezelSurface = Color(0xFF090304),
    panelSurface = Color(0xFF120709),
    fieldBackground = Color(0xFF1A0B0E),
    secondaryFieldBackground = Color(0xFF0F0507),
    buttonBackground = Color(0xFF220E12),
    buttonActiveBackground = Color(0xFF42141A),
    border = Color(0xFF4B1D23),
    borderStrong = Color(0xFF7D2932),
    textPrimary = Color(0xFFF0C4C4),
    textSecondary = Color(0xFFC47F83),
    textMuted = Color(0xFF8F5258),
    metarAmber = Color(0xFFFF5252),
    windArrow = Color(0xFFFF453A),
    headwindPositive = Color(0xFF4ADE80),
    tailwindNegative = Color(0xFFFF6B6B),
    runwayFill = Color(0xFF1C0C0F),
    runwayStroke = Color(0xFFD67878),
    compassStroke = Color(0xFF8E4148),
    statusBarBg = Color(0xFF0B0405),
    accentCyan = Color(0xFFFF7A59),
  )

val DarkBlueNightMeteoPalette =
  MeteoPalette(
    outerFrame = Color(0xFF030508),
    bezelSurface = Color(0xFF090F18),
    panelSurface = Color(0xFF111A27),
    fieldBackground = Color(0xFF162233),
    secondaryFieldBackground = Color(0xFF0D1521),
    buttonBackground = Color(0xFF192537),
    buttonActiveBackground = Color(0xFF1E3A5F),
    border = Color(0xFF2B3C52),
    borderStrong = Color(0xFF4B6584),
    textPrimary = Color(0xFFEBF2FA),
    textSecondary = Color(0xFFA9B9CC),
    textMuted = Color(0xFF7B8FA6),
    metarAmber = Color(0xFFFF981A),
    windArrow = Color(0xFFFF8C1A),
    headwindPositive = Color(0xFF34D399),
    tailwindNegative = Color(0xFFF87171),
    runwayFill = Color(0xFF1A2536),
    runwayStroke = Color(0xFF94A3B8),
    compassStroke = Color(0xFF64748B),
    statusBarBg = Color(0xFF0C131E),
    accentCyan = Color(0xFF38BDF8),
  )

val LocalMeteoPalette = staticCompositionLocalOf { DayMeteoPalette }

object SplashColors {
  val backgroundTop = Color(0xFF060B12)
  val backgroundCenter = Color(0xFF102036)
  val backgroundBottom = Color(0xFF09101A)
  val radarGrid = Color(0xFF1F334D)
  val radarGlow = Color(0xFF38BDF8)
  val bezelOuter = Color(0xFF334E70)
  val bezelInner = Color(0xFF101C2D)
  val compassTickMajor = Color(0xFFE2ECF8)
  val compassTickMinor = Color(0xFF5D7696)
  val runwayFill = Color(0xFFF1F5F9)
  val runwayEdge = Color(0xFF94A3B8)
  val runwayStripe = Color(0xFF162233)
  val windAmber = Color(0xFFFF981A)
  val windAmberGlow = Color(0xFFFFB74D)
  val skyAccent = Color(0xFF60A5FA)
  val wordmarkPrimary = Color(0xFFF4F8FF)
  val subtitleText = Color(0xFF9FB3C8)
  val telemetryMuted = Color(0xFF6E849E)
  val pillSurface = Color(0xFF101C2C)
  val pillBorder = Color(0xFF233852)
}
