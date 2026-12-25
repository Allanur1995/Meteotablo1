package com.example.domain

import com.example.model.AppLanguage
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

enum class MetarFreshness {
  FRESH,
  AGING,
  STALE,
  UNKNOWN,
}

data class MetarStalenessInfo(
  val ageMinutes: Int?,
  val freshness: MetarFreshness,
) {
  fun shortLabel(language: AppLanguage): String {
    val age = ageMinutes ?: return "--"
    val formatted = if (age < 60) {
      String.format(Locale.US, "%dm", age)
    } else {
      val h = age / 60
      val m = age % 60
      if (m == 0) String.format(Locale.US, "%dh", h)
      else String.format(Locale.US, "%dh%02dm", h, m)
    }
    return when (freshness) {
      MetarFreshness.FRESH -> formatted
      MetarFreshness.AGING -> "$formatted · ${LocalizationManager.pick(language, "Уст.", "Aging", "Köne")}"
      MetarFreshness.STALE -> "$formatted · ${LocalizationManager.pick(language, "СТАР.", "STALE", "KÖNE!")}"
      MetarFreshness.UNKNOWN -> "--"
    }
  }
}

object MetarStalenessHelper {
  const val FRESH_MAX_MINUTES = 34
  const val AGING_MAX_MINUTES = 64

  private val DDHHMMZ_REGEX = Regex("""\b(\d{2})(\d{2})(\d{2})Z\b""")
  private val HHMMZ_REGEX = Regex("""\b(\d{2}):(\d{2})Z\b""")

  fun evaluate(
    observationTimeUtc: String,
    rawMetar: String = "",
    nowMillis: Long = System.currentTimeMillis(),
  ): MetarStalenessInfo {
    val age = computeAgeMinutes(observationTimeUtc, rawMetar, nowMillis)
      ?: return MetarStalenessInfo(ageMinutes = null, freshness = MetarFreshness.UNKNOWN)
    val freshness = when {
      age <= FRESH_MAX_MINUTES -> MetarFreshness.FRESH
      age <= AGING_MAX_MINUTES -> MetarFreshness.AGING
      else -> MetarFreshness.STALE
    }
    return MetarStalenessInfo(ageMinutes = age, freshness = freshness)
  }

  fun computeAgeMinutes(
    observationTimeUtc: String,
    rawMetar: String = "",
    nowMillis: Long = System.currentTimeMillis(),
  ): Int? {
    val nowCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
      timeInMillis = nowMillis
    }
    val nowDay = nowCal.get(Calendar.DAY_OF_MONTH)
    val nowHour = nowCal.get(Calendar.HOUR_OF_DAY)
    val nowMin = nowCal.get(Calendar.MINUTE)
    val nowMinutesInMonth = ((nowDay - 1) * 1440) + (nowHour * 60) + nowMin

    // Prefer exact DDHHMMZ from raw METAR when available (handles >24h wrap safely)
    val fullMatch = DDHHMMZ_REGEX.find(rawMetar) ?: DDHHMMZ_REGEX.find(observationTimeUtc)
    if (fullMatch != null) {
      val day = fullMatch.groupValues[1].toIntOrNull() ?: return null
      val hour = fullMatch.groupValues[2].toIntOrNull() ?: return null
      val min = fullMatch.groupValues[3].toIntOrNull() ?: return null
      if (day !in 1..31 || hour !in 0..23 || min !in 0..59) return null
      val obsMinutesInMonth = ((day - 1) * 1440) + (hour * 60) + min
      var diff = nowMinutesInMonth - obsMinutesInMonth
      if (diff < -120) {
        // Previous month wrap-around (e.g., obs on 31st, now on 1st)
        val prevMonthCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
          timeInMillis = nowMillis
          add(Calendar.MONTH, -1)
        }
        val daysInPrevMonth = prevMonthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
        diff += daysInPrevMonth * 1440
      }
      return diff.coerceAtLeast(0).takeIf { it <= 7 * 1440 }
    }

    // Fallback to HH:MMZ
    val hmMatch = HHMMZ_REGEX.find(observationTimeUtc) ?: return null
    val hour = hmMatch.groupValues[1].toIntOrNull() ?: return null
    val min = hmMatch.groupValues[2].toIntOrNull() ?: return null
    if (hour !in 0..23 || min !in 0..59) return null
    val nowMinutesInDay = nowHour * 60 + nowMin
    val obsMinutesInDay = hour * 60 + min
    var diff = nowMinutesInDay - obsMinutesInDay
    if (diff < -60) {
      // Yesterday wrap-around (e.g. obs 23:50Z, now 00:10Z)
      diff += 1440
    }
    return diff.coerceAtLeast(0)
  }
}
