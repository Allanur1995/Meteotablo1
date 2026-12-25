package com.example.domain

import com.example.model.AppLanguage
import com.example.model.DecodedWeather
import com.example.model.WindSpeedUnit
import com.example.model.WindTrendSummary
import java.util.Locale
import kotlin.math.abs

data class WindShiftAlert(
  val isAlert: Boolean,
  val hasDirectionShift: Boolean = false,
  val hasWideVariableSector: Boolean = false,
  val hasGustSpread: Boolean = false,
  val shiftDeg: Int? = null,
  val previousDirDeg: Int? = null,
  val currentDirDeg: Int? = null,
  val variableFromDeg: Int? = null,
  val variableToDeg: Int? = null,
  val variableSpreadDeg: Int? = null,
  val gustSpreadKt: Int? = null,
) {
  fun formatSummary(language: AppLanguage, windUnit: WindSpeedUnit): String {
    val parts = mutableListOf<String>()
    if (hasDirectionShift && shiftDeg != null && previousDirDeg != null && currentDirDeg != null) {
      parts += when (language) {
        AppLanguage.RU -> String.format(Locale.US, "Сдвиг %03d°→%03d° (Δ%d°)", previousDirDeg, currentDirDeg, shiftDeg)
        AppLanguage.EN -> String.format(Locale.US, "Shift %03d°→%03d° (Δ%d°)", previousDirDeg, currentDirDeg, shiftDeg)
        AppLanguage.TK -> String.format(Locale.US, "Ugur üýtgedi %03d°→%03d° (Δ%d°)", previousDirDeg, currentDirDeg, shiftDeg)
      }
    }
    if (hasWideVariableSector && variableFromDeg != null && variableToDeg != null && variableSpreadDeg != null) {
      parts += when (language) {
        AppLanguage.RU -> String.format(Locale.US, "Сектор %03d°V%03d° (%d°)", variableFromDeg, variableToDeg, variableSpreadDeg)
        AppLanguage.EN -> String.format(Locale.US, "Sector %03d°V%03d° (%d°)", variableFromDeg, variableToDeg, variableSpreadDeg)
        AppLanguage.TK -> String.format(Locale.US, "Sektor %03d°V%03d° (%d°)", variableFromDeg, variableToDeg, variableSpreadDeg)
      }
    }
    if (hasGustSpread && gustSpreadKt != null) {
      val spreadDisp = UnitConverter.convertWindFromKnots(gustSpreadKt.toDouble(), windUnit)
      val unitLbl = windUnit.localizedLabel(language)
      parts += when (language) {
        AppLanguage.RU -> String.format(Locale.US, "Разброс порывов +%.1f %s", spreadDisp, unitLbl)
        AppLanguage.EN -> String.format(Locale.US, "Gust spread +%.1f %s", spreadDisp, unitLbl)
        AppLanguage.TK -> String.format(Locale.US, "Güýçl. tapawut +%.1f %s", spreadDisp, unitLbl)
      }
    }
    return parts.joinToString(" · ")
  }
}

object WindShiftAnalyzer {
  const val MIN_SHIFT_DEG = 45
  const val MIN_VARIABLE_SECTOR_DEG = 60
  const val MIN_GUST_SPREAD_KT = 10
  private const val MIN_WIND_KT_FOR_DIR_ALERT = 5

  fun evaluate(
    weather: DecodedWeather,
    windTrend: WindTrendSummary,
    minShiftDeg: Int = MIN_SHIFT_DEG,
    minGustSpreadKt: Int = MIN_GUST_SPREAD_KT,
  ): WindShiftAlert {
    val safeMinShift = minShiftDeg.coerceIn(20, 90)
    val safeMinGustSpread = minGustSpreadKt.coerceIn(5, 25)
    val wind = weather.wind
    var hasShift = false
    var shiftDeg: Int? = null
    var prevDir: Int? = null
    var curDir: Int? = null

    val entries = windTrend.entries
    if (entries.size >= 2) {
      val cur = entries.last()
      val prev = entries[entries.lastIndex - 1]
      val d1 = prev.directionDeg
      val d2 = cur.directionDeg
      if (d1 != null && d2 != null && maxOf(prev.speedKt, cur.speedKt) >= MIN_WIND_KT_FOR_DIR_ALERT) {
        val delta = circularAngleDiffDeg(d1, d2)
        if (delta >= safeMinShift) {
          hasShift = true
          shiftDeg = delta
          prevDir = d1
          curDir = d2
        }
      }
    }

    var hasWideSector = false
    var varSpread: Int? = null
    val vFrom = wind.variableFromDeg
    val vTo = wind.variableToDeg
    if (vFrom != null && vTo != null && wind.speedKt >= MIN_WIND_KT_FOR_DIR_ALERT) {
      val arc = ((vTo - vFrom) + 360) % 360
      val spread = if (arc == 0) 360 else arc
      if (spread >= MIN_VARIABLE_SECTOR_DEG) {
        hasWideSector = true
        varSpread = spread
      }
    }

    val gustSpreadKt = wind.gustKt?.let { (it - wind.speedKt).coerceAtLeast(0) }
    val hasGustSpread = gustSpreadKt != null && gustSpreadKt >= safeMinGustSpread

    return WindShiftAlert(
      isAlert = hasShift || hasWideSector || hasGustSpread,
      hasDirectionShift = hasShift,
      hasWideVariableSector = hasWideSector,
      hasGustSpread = hasGustSpread,
      shiftDeg = shiftDeg,
      previousDirDeg = prevDir,
      currentDirDeg = curDir,
      variableFromDeg = vFrom,
      variableToDeg = vTo,
      variableSpreadDeg = varSpread,
      gustSpreadKt = if (hasGustSpread) gustSpreadKt else null,
    )
  }

  fun circularAngleDiffDeg(aDeg: Int, bDeg: Int): Int {
    val raw = abs(((aDeg - bDeg) % 360 + 540) % 360 - 180)
    return raw.coerceIn(0, 180)
  }
}
