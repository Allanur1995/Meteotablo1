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
    bezelSurface = Color(0xFFD2D8E0),
    panelSurface = Color(0xFFF5F7FA),
    fieldBackground = Color(0xFFFFFFFF),
    secondaryFieldBackground = Color(0xFFE5EAF0),
    buttonBackground = Color(0xFFFFFFFF),
    buttonActiveBackground = Color(0xFFDBEAFE),
    border = Color(0xFF7B8797),
    borderStrong = Color(0xFF3E4B5B),
    textPrimary = Color(0xFF090D14),
    textSecondary = Color(0xFF283548),
    textMuted = Color(0xFF526378),
    metarAmber = Color(0xFFC25100),
    windArrow = Color(0xFFD94A00),
    headwindPositive = Color(0xFF0A7336),
    tailwindNegative = Color(0xFFB91C1C),
    runwayFill = Color(0xFFFCFDFF),
    runwayStroke = Color(0xFF0F172A),
    compassStroke = Color(0xFF0F172A),
    statusBarBg = Color(0xFFE6EBF1),
    accentCyan = Color(0xFF0369A1),
  )

val NightMeteoPalette =
  MeteoPalette(
    outerFrame = Color(0xFF020102),
    bezelSurface = Color(0xFF080203),
    panelSurface = Color(0xFF130608),
    fieldBackground = Color(0xFF1C0A0D),
    secondaryFieldBackground = Color(0xFF0E0406),
    buttonBackground = Color(0xFF240C10),
    buttonActiveBackground = Color(0xFF47131A),
    border = Color(0xFF5B222A),
    borderStrong = Color(0xFF94303B),
    textPrimary = Color(0xFFF6D2D2),
    textSecondary = Color(0xFFD18A8E),
    textMuted = Color(0xFF9E5A60),
    metarAmber = Color(0xFFFF6659),
    windArrow = Color(0xFFFF453A),
    headwindPositive = Color(0xFF4ADE80),
    tailwindNegative = Color(0xFFFF5252),
    runwayFill = Color(0xFF1F0B0E),
    runwayStroke = Color(0xFFE88A8A),
    compassStroke = Color(0xFFB0545C),
    statusBarBg = Color(0xFF0A0304),
    accentCyan = Color(0xFFFF8A65),
  )

val DarkBlueNightMeteoPalette =
  MeteoPalette(
    outerFrame = Color(0xFF020407),
    bezelSurface = Color(0xFF070D15),
    panelSurface = Color(0xFF0F1825),
    fieldBackground = Color(0xFF162336),
    secondaryFieldBackground = Color(0xFF0B131E),
    buttonBackground = Color(0xFF1A283C),
    buttonActiveBackground = Color(0xFF1D4068),
    border = Color(0xFF334863),
    borderStrong = Color(0xFF5C7BA0),
    textPrimary = Color(0xFFF1F6FC),
    textSecondary = Color(0xFFB4C5D8),
    textMuted = Color(0xFF8399B2),
    metarAmber = Color(0xFFFFA31A),
    windArrow = Color(0xFFFF9100),
    headwindPositive = Color(0xFF22E59B),
    tailwindNegative = Color(0xFFFF5C5C),
    runwayFill = Color(0xFF1B283B),
    runwayStroke = Color(0xFFCBD5E1),
    compassStroke = Color(0xFF7B93B2),
    statusBarBg = Color(0xFF0A111B),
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
