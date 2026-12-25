package com.example.domain

import com.example.model.AppLanguage
import com.example.model.DecodedWeather
import com.example.model.PressureUnit
import com.example.model.QnhTrendSummary
import java.util.Locale
import kotlin.math.roundToInt

data class PressureFogAlert(
  val isAlert: Boolean,
  val isCritical: Boolean = false,
  val hasRapidQnhDrop: Boolean = false,
  val qnhDropHpa: Int? = null,
  val qnhWindowMinutes: Int? = null,
  val hasDewpointFogRisk: Boolean = false,
  val isSevereFogRisk: Boolean = false,
  val dewpointSpreadC: Int? = null,
) {
  fun formatSummary(language: AppLanguage, pressureUnit: PressureUnit): String {
    val parts = mutableListOf<String>()
    if (hasRapidQnhDrop && qnhDropHpa != null) {
      val dropText = when (pressureUnit) {
        PressureUnit.HPA -> "-$qnhDropHpa ${pressureUnit.localizedLabel(language)}"
        PressureUnit.INHG -> String.format(
          Locale.US,
          "-%.2f %s",
          qnhDropHpa * 0.02953,
          pressureUnit.localizedLabel(language),
        )
      }
      val winSuffix = qnhWindowMinutes?.let { mins ->
        when {
          mins >= 60 -> {
            val h = mins / 60
            val m = mins % 60
            if (m == 0) {
              when (language) {
                AppLanguage.RU -> " за ${h}ч"
                AppLanguage.EN -> " / ${h}h"
                AppLanguage.TK -> " (${h}s)"
              }
            } else {
              when (language) {
                AppLanguage.RU -> " за ${h}ч${m}м"
                AppLanguage.EN -> " / ${h}h${m}m"
                AppLanguage.TK -> " (${h}s${m}m)"
              }
            }
          }
          else -> when (language) {
            AppLanguage.RU -> " за ${mins}м"
            AppLanguage.EN -> " / ${mins}m"
            AppLanguage.TK -> " (${mins}m)"
          }
        }
      }.orEmpty()
      parts += when (language) {
        AppLanguage.RU -> "Падение QNH $dropText$winSuffix"
        AppLanguage.EN -> "QNH drop $dropText$winSuffix"
        AppLanguage.TK -> "QNH peseldi $dropText$winSuffix"
      }
    }
    if (hasDewpointFogRisk && dewpointSpreadC != null) {
      parts += when (language) {
        AppLanguage.RU -> if (isSevereFogRisk) {
          "Риск тумана! ΔT=${dewpointSpreadC}°C"
        } else {
          "Близко к туману: ΔT=${dewpointSpreadC}°C"
        }
        AppLanguage.EN -> if (isSevereFogRisk) {
          "Fog risk! Spread ${dewpointSpreadC}°C"
        } else {
          "Fog watch: spread ${dewpointSpreadC}°C"
        }
        AppLanguage.TK -> if (isSevereFogRisk) {
          "Duman howpy! ΔT=${dewpointSpreadC}°C"
        } else {
          "Duman ähtimallygy: ΔT=${dewpointSpreadC}°C"
        }
      }
    }
    return parts.joinToString(" · ")
  }
}

object PressureFogAlertAnalyzer {
  const val RAPID_QNH_DROP_3H_HPA = 3
  const val CRITICAL_QNH_DROP_HPA = 4
  const val RAPID_QNH_RATE_HPA_PER_HOUR = 2.0
  const val FOG_WATCH_SPREAD_C = 2
  const val FOG_SEVERE_SPREAD_C = 1
  private const val MAX_WINDOW_MINUTES = 180L
  private const val MIN_RATE_WINDOW_MINUTES = 20L

  fun evaluate(
    weather: DecodedWeather,
    qnhTrend: QnhTrendSummary,
    qnhDropThresholdHpa: Int = RAPID_QNH_DROP_3H_HPA,
  ): PressureFogAlert {
    val safeDropThreshold = qnhDropThresholdHpa.coerceIn(2, 8)
    val safeRateDropFloor = (safeDropThreshold - 1).coerceAtLeast(2)
    val safeCriticalDrop = maxOf(safeDropThreshold + 1, CRITICAL_QNH_DROP_HPA)

    // 1. Rapid QNH drop evaluation across recent points (up to 3 hours)
    val sorted = qnhTrend.points.sortedBy { it.observedAtMillis }
    var bestDrop = 0
    var bestWindowMin: Int? = null
    var rapidDrop = false

    val latestMillis = sorted.lastOrNull()?.observedAtMillis
    val latestHpa = sorted.lastOrNull()?.qnhHpa ?: weather.qnhHpa

    if (sorted.size >= 2 && latestMillis != null && latestHpa != null) {
      for (i in sorted.lastIndex - 1 downTo 0) {
        val earlier = sorted[i]
        val diffMs = latestMillis - earlier.observedAtMillis
        val diffMin = (diffMs / 60_000L).coerceAtLeast(0L)
        if (diffMin > MAX_WINDOW_MINUTES) break
        val drop = earlier.qnhHpa - latestHpa
        if (drop > 0) {
          val ratePerHour = if (diffMin >= MIN_RATE_WINDOW_MINUTES) {
            drop.toDouble() / (diffMin.toDouble() / 60.0)
          } else {
            0.0
          }
          val isRapidHere = drop >= safeDropThreshold ||
            (drop >= safeRateDropFloor && ratePerHour >= RAPID_QNH_RATE_HPA_PER_HOUR)
          if (isRapidHere && drop > bestDrop) {
            bestDrop = drop
            bestWindowMin = diffMin.toInt().coerceAtLeast(1)
            rapidDrop = true
          }
        }
      }
    }

    // 2. Temperature / dewpoint spread fog risk
    val temp = weather.temperatureC
    val dew = weather.dewPointC
    val spread = if (temp != null && dew != null) (temp - dew).coerceAtLeast(0) else null
    val hasFogRisk = spread != null && spread <= FOG_WATCH_SPREAD_C
    val severeFog = spread != null && spread <= FOG_SEVERE_SPREAD_C

    val isCritical = (rapidDrop && bestDrop >= safeCriticalDrop) ||
      (severeFog && (weather.visibilityMeters ?: 9999) <= 1500) ||
      (rapidDrop && severeFog)

    return PressureFogAlert(
      isAlert = rapidDrop || hasFogRisk,
      isCritical = isCritical,
      hasRapidQnhDrop = rapidDrop,
      qnhDropHpa = if (rapidDrop) bestDrop else null,
      qnhWindowMinutes = if (rapidDrop) bestWindowMin else null,
      hasDewpointFogRisk = hasFogRisk,
      isSevereFogRisk = severeFog,
      dewpointSpreadC = if (hasFogRisk) spread else null,
    )
  }
}
