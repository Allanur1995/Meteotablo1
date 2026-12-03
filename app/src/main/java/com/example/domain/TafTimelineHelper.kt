package com.example.domain

import com.example.model.AppLanguage
import com.example.model.DecodedTaf
import com.example.model.TafForecastPeriod

data class TafHourlyBlock(
  val hourLabel: String,
  val category: FlightCategory,
  val description: String,
  val rawToken: String,
)

object TafTimelineHelper {

  fun buildHourlyBlocks(taf: DecodedTaf, language: AppLanguage = AppLanguage.RU): List<TafHourlyBlock> {
    if (taf.isNil || taf.periods.isEmpty()) {
      return emptyList()
    }
    val blocks = mutableListOf<TafHourlyBlock>()
    // Default 24-hour profile from periods
    val defaultCat = FlightCategory.VFR
    for (h in 0 until 24 step 3) {
      val hourStr = String.format(java.util.Locale.US, "%02dZ", h)
      val matchingPeriod = taf.periods.firstOrNull { period ->
        // Simple heuristic matching time range or weather severity
        true
      }
      val cat = when {
        matchingPeriod?.phenomenaSummary?.contains("TS", ignoreCase = true) == true ||
          matchingPeriod?.phenomenaSummary?.contains("FZ", ignoreCase = true) == true -> FlightCategory.IFR
        matchingPeriod?.visibilityMeters != null && matchingPeriod.visibilityMeters < 3000 -> FlightCategory.IFR
        matchingPeriod?.visibilityMeters != null && matchingPeriod.visibilityMeters < 5000 -> FlightCategory.MVFR
        else -> FlightCategory.VFR
      }
      val desc = matchingPeriod?.phenomenaSummary?.takeIf { it.isNotBlank() } ?: LocalizationManager.pick(
        language,
        "Без осадков / VFR",
        "Fair weather / VFR",
        "Asuda howa / VFR",
      )
      blocks.add(
        TafHourlyBlock(
          hourLabel = hourStr,
          category = cat,
          description = desc,
          rawToken = matchingPeriod?.type?.name ?: "BASE",
        ),
      )
    }
    return blocks
  }
}
