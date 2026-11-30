package com.example.windows

import java.awt.Color

data class DesktopPalette(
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
  val accentCyan: Color,
  val headerGradientTop: Color,
  val headerGradientBottom: Color,
)

val DayDesktopPalette = DesktopPalette(
  outerFrame = Color(0x0A, 0x0D, 0x12),
  bezelSurface = Color(0xDC, 0xE2, 0xEA),
  panelSurface = Color(0xF6, 0xF8, 0xFB),
  fieldBackground = Color(0xFF, 0xFF, 0xFF),
  secondaryFieldBackground = Color(0xEA, 0xEE, 0xF4),
  buttonBackground = Color(0xFF, 0xFF, 0xFF),
  buttonActiveBackground = Color(0xD9, 0xE8, 0xFC),
  border = Color(0x9A, 0xA5, 0xB4),
  borderStrong = Color(0x47, 0x55, 0x69),
  textPrimary = Color(0x0D, 0x13, 0x1F),
  textSecondary = Color(0x33, 0x41, 0x55),
  textMuted = Color(0x64, 0x74, 0x8B),
  metarAmber = Color(0xD0, 0x60, 0x00),
  windArrow = Color(0xDF, 0x58, 0x00),
  headwindPositive = Color(0x0D, 0x7A, 0x3E),
  tailwindNegative = Color(0xC6, 0x28, 0x28),
  runwayFill = Color(0xFC, 0xFD, 0xFF),
  runwayStroke = Color(0x1E, 0x29, 0x3B),
  compassStroke = Color(0x1E, 0x29, 0x3B),
  statusBarBg = Color(0xE8, 0xEC, 0xF2),
  accentCyan = Color(0x02, 0x84, 0xC7),
  headerGradientTop = Color(0xFC, 0xFD, 0xFF),
  headerGradientBottom = Color(0xED, 0xF2, 0xF7),
)

val NightDesktopPalette = DesktopPalette(
  outerFrame = Color(0x03, 0x05, 0x08),
  bezelSurface = Color(0x09, 0x0F, 0x18),
  panelSurface = Color(0x11, 0x1A, 0x27),
  fieldBackground = Color(0x16, 0x22, 0x33),
  secondaryFieldBackground = Color(0x0D, 0x15, 0x21),
  buttonBackground = Color(0x19, 0x25, 0x37),
  buttonActiveBackground = Color(0x1E, 0x3A, 0x5F),
  border = Color(0x2B, 0x3C, 0x52),
  borderStrong = Color(0x4B, 0x65, 0x84),
  textPrimary = Color(0xEB, 0xF2, 0xFA),
  textSecondary = Color(0xA9, 0xB9, 0xCC),
  textMuted = Color(0x7B, 0x8F, 0xA6),
  metarAmber = Color(0xFF, 0x98, 0x1A),
  windArrow = Color(0xFF, 0x8C, 0x1A),
  headwindPositive = Color(0x34, 0xD3, 0x99),
  tailwindNegative = Color(0xF8, 0x71, 0x71),
  runwayFill = Color(0x1A, 0x25, 0x36),
  runwayStroke = Color(0x94, 0xA3, 0xB8),
  compassStroke = Color(0x64, 0x74, 0x8B),
  statusBarBg = Color(0x0C, 0x13, 0x1E),
  accentCyan = Color(0x38, 0xBD, 0xF8),
  headerGradientTop = Color(0x16, 0x21, 0x31),
  headerGradientBottom = Color(0x0F, 0x17, 0x24),
)

val NightRedDesktopPalette = DesktopPalette(
  outerFrame = Color(0x03, 0x01, 0x02),
  bezelSurface = Color(0x09, 0x03, 0x04),
  panelSurface = Color(0x12, 0x07, 0x09),
  fieldBackground = Color(0x1A, 0x0B, 0x0E),
  secondaryFieldBackground = Color(0x0F, 0x05, 0x07),
  buttonBackground = Color(0x22, 0x0E, 0x12),
  buttonActiveBackground = Color(0x42, 0x14, 0x1A),
  border = Color(0x4B, 0x1D, 0x23),
  borderStrong = Color(0x7D, 0x29, 0x32),
  textPrimary = Color(0xF0, 0xC4, 0xC4),
  textSecondary = Color(0xC4, 0x7F, 0x83),
  textMuted = Color(0x8F, 0x52, 0x58),
  metarAmber = Color(0xFF, 0x52, 0x52),
  windArrow = Color(0xFF, 0x45, 0x3A),
  headwindPositive = Color(0x4A, 0xDE, 0x80),
  tailwindNegative = Color(0xFF, 0x6B, 0x6B),
  runwayFill = Color(0x1C, 0x0C, 0x0F),
  runwayStroke = Color(0xD6, 0x78, 0x78),
  compassStroke = Color(0x8E, 0x41, 0x48),
  statusBarBg = Color(0x0B, 0x04, 0x05),
  accentCyan = Color(0xFF, 0x7A, 0x59),
  headerGradientTop = Color(0x18, 0x09, 0x0B),
  headerGradientBottom = Color(0x0E, 0x05, 0x07),
)

fun desktopPaletteFor(mode: com.example.model.CockpitThemeMode): DesktopPalette = when (mode) {
  com.example.model.CockpitThemeMode.DAY -> DayDesktopPalette
  com.example.model.CockpitThemeMode.NIGHT_DARK_BLUE -> NightDesktopPalette
  com.example.model.CockpitThemeMode.NIGHT_RED -> NightRedDesktopPalette
}

