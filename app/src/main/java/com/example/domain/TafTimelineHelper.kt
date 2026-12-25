package com.example.domain

import com.example.model.AppLanguage
import com.example.model.DecodedTaf
import com.example.model.TafChangeType
import com.example.model.TafForecastPeriod
import java.util.Locale

data class TafHourlyBlock(
  val hourLabel: String,
  val category: FlightCategory,
  val description: String,
  val rawToken: String,
  val changeType: TafChangeType = TafChangeType.BASE,
  val isHazardous: Boolean = false,
)

data class TafTimelineSegment(
  val label: String,
  val timeRange: String,
  val category: FlightCategory,
  val changeType: TafChangeType,
  val isHazardous: Boolean,
  val summary: String,
)

object TafTimelineHelper {

  private val CEILING_FEET_REGEX = Regex("""\b(BKN|OVC|VV)(\d{3})\b""")
  private val WINDOW_REGEX = Regex("""(\d{2})(\d{2})/(\d{2})(\d{2})""")
  private val FM_REGEX = Regex("""\bFM(\d{2})(\d{2})(\d{2})\b""")

  fun buildHourlyBlocks(taf: DecodedTaf, language: AppLanguage = AppLanguage.RU): List<TafHourlyBlock> {
    if (taf.isNil || taf.isCancelled || taf.periods.isEmpty()) {
      return emptyList()
    }
    return taf.periods.map { period ->
      val cat = evaluatePeriodCategory(period)
      val compactWindow = formatCompactWindow(period)
      val desc = buildShortSummary(period, cat, language)
      TafHourlyBlock(
        hourLabel = compactWindow,
        category = cat,
        description = desc,
        rawToken = period.badgeLabel.ifBlank { period.type.code },
        changeType = period.type,
        isHazardous = period.isHazardous || period.isWindAlert || period.isVisibilityAlert || cat == FlightCategory.IFR,
      )
    }
  }

  fun buildTimelineSegments(taf: DecodedTaf, language: AppLanguage = AppLanguage.RU): List<TafTimelineSegment> {
    if (taf.isNil || taf.isCancelled || taf.periods.isEmpty()) {
      return emptyList()
    }
    return taf.periods.map { period ->
      val cat = evaluatePeriodCategory(period)
      val label = when (period.type) {
        TafChangeType.BASE -> "BASE"
        TafChangeType.FM -> "FM"
        TafChangeType.BECMG -> "BECMG"
        TafChangeType.TEMPO -> "TEMPO"
        TafChangeType.PROB -> {
          val probMatch = Regex("""PROB\d{2}""").find(period.badgeLabel.uppercase(Locale.US))
            ?: Regex("""PROB\d{2}""").find(period.rawSegment.uppercase(Locale.US))
          probMatch?.value ?: "PROB"
        }
      }
      TafTimelineSegment(
        label = label,
        timeRange = formatCompactWindow(period),
        category = cat,
        changeType = period.type,
        isHazardous = period.isHazardous || period.isWindAlert || period.isVisibilityAlert || cat == FlightCategory.IFR,
        summary = buildShortSummary(period, cat, language),
      )
    }
  }

  fun evaluatePeriodCategory(period: TafForecastPeriod): FlightCategory {
    val upperRaw = period.rawSegment.uppercase(Locale.US)
    val upperPhen = period.phenomenaSummary.uppercase(Locale.US)
    val hasSevere = period.isHazardous ||
      upperRaw.contains("TS") ||
      upperRaw.contains("SQ") ||
      upperRaw.contains("FC") ||
      upperRaw.contains("GR") ||
      upperRaw.contains("FZFG") ||
      Regex("""\b[+]?FG\b""").containsMatchIn(upperRaw) ||
      upperRaw.contains("SS") ||
      upperRaw.contains("DS") ||
      upperPhen.contains("ГРОЗ") ||
      upperPhen.contains("THUNDER") ||
      upperPhen.contains("ÝYLDYRYM") ||
      upperPhen.contains("ТУМАН") ||
      upperPhen.contains("FOG") ||
      upperPhen.contains("DUMAN")

    val vis = period.visibilityMeters
    val ceilingMeters = extractCeilingMeters(period)
    val peakWind = maxOf(period.windSpeedKt ?: 0, period.gustKt ?: 0)

    if (hasSevere || (vis != null && vis < 1500) || (ceilingMeters != null && ceilingMeters < 150)) {
      return FlightCategory.IFR
    }
    if ((vis != null && vis < 5000) || (ceilingMeters != null && ceilingMeters < 450) || peakWind >= 22 || period.isWindAlert || period.isVisibilityAlert) {
      return FlightCategory.MVFR
    }
    return FlightCategory.VFR
  }

  private fun extractCeilingMeters(period: TafForecastPeriod): Int? {
    val text = "${period.rawSegment.uppercase(Locale.US)} ${period.cloudsSummary.uppercase(Locale.US)}"
    val matches = CEILING_FEET_REGEX.findAll(text).toList()
    if (matches.isEmpty()) return null
    val minHundredsFt = matches.mapNotNull { it.groupValues[2].toIntOrNull() }.minOrNull() ?: return null
    return (minHundredsFt * 30.48).toInt()
  }

  private fun formatCompactWindow(period: TafForecastPeriod): String {
    val rawUpper = period.rawSegment.uppercase(Locale.US)
    val winMatch = WINDOW_REGEX.find(rawUpper) ?: WINDOW_REGEX.find(period.validityLabel)
    if (winMatch != null) {
      return "${winMatch.groupValues[2]}–${winMatch.groupValues[4]}Z"
    }
    val fmMatch = FM_REGEX.find(rawUpper)
    if (fmMatch != null) {
      return "${fmMatch.groupValues[2]}:${fmMatch.groupValues[3]}Z+"
    }
    return period.validityLabel.take(9).ifBlank { period.type.code }
  }

  private fun buildShortSummary(
    period: TafForecastPeriod,
    cat: FlightCategory,
    language: AppLanguage,
  ): String {
    val parts = buildList {
      val phen = period.phenomenaSummary.trim()
      if (phen.isNotBlank() && !phen.equals("—", ignoreCase = true) && !phen.equals("нет", ignoreCase = true)) {
        add(phen.take(14))
      }
      if (period.visibilityMeters != null && period.visibilityMeters < 9999) {
        add("${period.visibilityMeters}m")
      }
      if (period.gustKt != null && period.gustKt >= 18) {
        add("G${period.gustKt}kt")
      } else if (period.windSpeedKt != null && period.windSpeedKt >= 20) {
        add("${period.windSpeedKt}kt")
      }
    }
    if (parts.isNotEmpty()) return parts.joinToString(" · ")
    return when (cat) {
      FlightCategory.VFR -> LocalizationManager.pick(language, "Ясно / VFR", "Clear / VFR", "Asuda / VFR")
      FlightCategory.MVFR -> "MVFR"
      FlightCategory.IFR -> "IFR"
      FlightCategory.UNKNOWN -> "--"
    }
  }
}
