package com.example.domain

import com.example.model.AirportStation
import com.example.model.AppLanguage
import com.example.model.DecodedWeather
import com.example.model.WindSpeedUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class RulerMeasurement(
  val from: AirportStation,
  val to: AirportStation,
  val distanceKm: Double,
  val distanceNm: Double,
  val bearingTrueDeg: Int,
  val reverseBearingDeg: Int,
  val eteMinutesAt250Kt: Int,
) {
  fun formatCompact(): String {
    val nmText = if (distanceNm >= 100.0) {
      String.format(Locale.US, "%.0f NM", distanceNm)
    } else {
      String.format(Locale.US, "%.1f NM", distanceNm)
    }
    val kmText = String.format(Locale.US, "%.0f km", distanceKm)
    val brgText = String.format(Locale.US, "%03d°/%03d°", bearingTrueDeg, reverseBearingDeg)
    val eteText = formatEte(eteMinutesAt250Kt)
    return "${from.icao} → ${to.icao} · $nmText ($kmText) · $brgText · ETE $eteText"
  }
}

data class MultiLegRoute(
  val waypoints: List<AirportStation>,
  val legs: List<RulerMeasurement>,
  val totalDistanceKm: Double,
  val totalDistanceNm: Double,
  val totalEteMinutesAt250Kt: Int,
) {
  fun formatCompact(): String {
    if (waypoints.isEmpty()) return ""
    if (waypoints.size == 1) return waypoints.first().icao
    if (legs.size == 1) return legs.first().formatCompact()
    val path = waypoints.joinToString(" → ") { it.icao }
    val nmText = if (totalDistanceNm >= 100.0) {
      String.format(Locale.US, "%.0f NM", totalDistanceNm)
    } else {
      String.format(Locale.US, "%.1f NM", totalDistanceNm)
    }
    val kmText = String.format(Locale.US, "%.0f km", totalDistanceKm)
    val eteText = formatEte(totalEteMinutesAt250Kt)
    return "$path (${legs.size}L) · $nmText ($kmText) · ETE $eteText"
  }

  fun formatLegsSummary(): String {
    if (legs.isEmpty()) return ""
    return legs.joinToString(" · ") { leg ->
      String.format(
        Locale.US,
        "%s→%s %.0fNM %03d°",
        leg.from.icao,
        leg.to.icao,
        leg.distanceNm,
        leg.bearingTrueDeg,
      )
    }
  }
}

data class WindAdjustedLeg(
  val base: RulerMeasurement,
  val windDirDeg: Int?,
  val windSpeedKt: Int,
  val headwindKt: Double,
  val crosswindKt: Double,
  val windCorrectionDeg: Int,
  val headingDeg: Int,
  val groundspeedKt: Double,
  val windAdjustedEteMinutes: Int,
  val hasWindData: Boolean,
) {
  fun formatCompact(): String {
    val nmText = if (base.distanceNm >= 100.0) {
      String.format(Locale.US, "%.0f NM", base.distanceNm)
    } else {
      String.format(Locale.US, "%.1f NM", base.distanceNm)
    }
    val kmText = String.format(Locale.US, "%.0f km", base.distanceKm)
    val gsInt = groundspeedKt.roundToInt()
    val eteText = formatEte(windAdjustedEteMinutes)
    val windTag = if (hasWindData && windSpeedKt > 0) {
      val hw = headwindKt.roundToInt()
      val hwStr = if (hw >= 0) "HW$hw" else "TW${abs(hw)}"
      " · GS ${gsInt}kt ($hwStr)"
    } else {
      " · GS ${gsInt}kt"
    }
    return "${base.from.icao} → ${base.to.icao} · $nmText ($kmText) · ${String.format(Locale.US, "%03d°", base.bearingTrueDeg)}$windTag · ETE $eteText"
  }
}

data class WindAdjustedRoute(
  val waypoints: List<AirportStation>,
  val legs: List<WindAdjustedLeg>,
  val cruiseTasKt: Double,
  val totalDistanceKm: Double,
  val totalDistanceNm: Double,
  val totalEteMinutes: Int,
  val averageGroundspeedKt: Double,
  val usedWindData: Boolean,
) {
  fun formatCompactWithWind(windUnit: WindSpeedUnit = WindSpeedUnit.KT): String {
    if (waypoints.isEmpty()) return ""
    if (waypoints.size == 1) return waypoints.first().icao
    if (legs.size == 1) return legs.first().formatCompact()
    val path = waypoints.joinToString(" → ") { it.icao }
    val nmText = if (totalDistanceNm >= 100.0) {
      String.format(Locale.US, "%.0f NM", totalDistanceNm)
    } else {
      String.format(Locale.US, "%.1f NM", totalDistanceNm)
    }
    val avgGs = UnitConverter.convertWindFromKnots(averageGroundspeedKt, windUnit).roundToInt()
    val gsLbl = windUnit.label
    val eteText = formatEte(totalEteMinutes)
    return "$path (${legs.size}L) · $nmText · GS $avgGs $gsLbl · ETE $eteText"
  }

  fun formatLegsSummaryWithWind(): String {
    if (legs.isEmpty()) return ""
    return legs.joinToString(" · ") { leg ->
      val eteText = formatEte(leg.windAdjustedEteMinutes)
      val gsInt = leg.groundspeedKt.roundToInt()
      String.format(
        Locale.US,
        "%s→%s %.0fNM %03d° GS%d %s",
        leg.base.from.icao,
        leg.base.to.icao,
        leg.base.distanceNm,
        leg.base.bearingTrueDeg,
        gsInt,
        eteText,
      )
    }
  }

  fun formatShareableFlightPlan(
    language: AppLanguage,
    windUnit: WindSpeedUnit = WindSpeedUnit.KT,
  ): String {
    if (waypoints.size < 2 || legs.isEmpty()) return ""
    val title = LocalizationManager.pick(
      language,
      "ПЛАН МАРШРУТА METEOTABLO",
      "METEOTABLO FLIGHT PLAN",
      "METEOTABLO UGUR MEÝILNAMASY",
    )
    val path = waypoints.joinToString(" → ") { it.icao }
    val tasText = "${cruiseTasKt.roundToInt()} kt"
    val distText = String.format(Locale.US, "%.1f NM (%.0f km)", totalDistanceNm, totalDistanceKm)
    val avgGsDisp = UnitConverter.convertWindFromKnots(averageGroundspeedKt, windUnit).roundToInt()
    val eteTotal = formatEte(totalEteMinutes)
    val unitLbl = windUnit.localizedLabel(language)

    return buildString {
      appendLine("══ $title ══")
      appendLine("${LocalizationManager.pick(language, "Маршрут", "Route", "Ugur")}: $path")
      appendLine(
        "${LocalizationManager.pick(language, "Дистанция", "Distance", "Aralyk")}: $distText · TAS $tasText · " +
          "Avg GS $avgGsDisp $unitLbl · ETE $eteTotal",
      )
      if (usedWindData) {
        appendLine(
          LocalizationManager.pick(
            language,
            "Расчёт ветра: по METAR станции вылета каждого участка",
            "Wind correction: departure METAR wind per leg",
            "Şemal hasaby: her bölegiň uçuş METAR şemaly boýunça",
          ),
        )
      }
      appendLine()
      legs.forEachIndexed { idx, leg ->
        val gsDisp = UnitConverter.convertWindFromKnots(leg.groundspeedKt, windUnit).roundToInt()
        val legEte = formatEte(leg.windAdjustedEteMinutes)
        val wInfo = if (leg.hasWindData && leg.windSpeedKt > 0) {
          val dStr = leg.windDirDeg?.let { String.format(Locale.US, "%03d°", it) } ?: "VRB"
          val wVal = UnitConverter.formatWindSpeedValue(leg.windSpeedKt, windUnit)
          val hw = UnitConverter.convertWindFromKnots(leg.headwindKt, windUnit).roundToInt()
          val compStr = if (hw >= 0) "HW $hw" else "TW ${abs(hw)}"
          " | W:$dStr/$wVal $unitLbl ($compStr, WCA ${if (leg.windCorrectionDeg >= 0) "+" else ""}${leg.windCorrectionDeg}°)"
        } else {
          " | W:CALM/N/A"
        }
        appendLine(
          String.format(
            Locale.US,
            "%d. %s → %s | %.1f NM (%.0f km) | TRK %03d° HDG %03d° | GS %d %s | ETE %s%s",
            idx + 1,
            leg.base.from.icao,
            leg.base.to.icao,
            leg.base.distanceNm,
            leg.base.distanceKm,
            leg.base.bearingTrueDeg,
            leg.headingDeg,
            gsDisp,
            unitLbl,
            legEte,
            wInfo,
          ),
        )
      }
    }.trimEnd()
  }
}

private fun formatEte(minutes: Int): String = when {
  minutes <= 0 -> "0m"
  minutes >= 60 -> "${minutes / 60}h${(minutes % 60).toString().padStart(2, '0')}m"
  else -> "${minutes}m"
}

object MapRulerHelper {
  private const val KM_TO_NM = 0.539957
  private const val DEFAULT_CRUISE_TAS_KT = 250.0
  private const val MIN_GROUNDSPEED_KT = 40.0

  fun measure(from: AirportStation, to: AirportStation): RulerMeasurement {
    val distKm = AirportMapProjection.haversineKm(
      from.latitude,
      from.longitude,
      to.latitude,
      to.longitude,
    ).toDouble().coerceAtLeast(0.0)
    val distNm = distKm * KM_TO_NM
    val rawBearing = AirportMapProjection.bearingDeg(
      from.latitude,
      from.longitude,
      to.latitude,
      to.longitude,
    ).toDouble()
    val bearingInt = normalizeHeading360(rawBearing)
    val reverseInt = normalizeHeading360(rawBearing + 180.0)
    val eteMin = if (distNm < 1.0) 0 else ((distNm / DEFAULT_CRUISE_TAS_KT) * 60.0).roundToInt().coerceAtLeast(1)

    return RulerMeasurement(
      from = from,
      to = to,
      distanceKm = distKm,
      distanceNm = distNm,
      bearingTrueDeg = bearingInt,
      reverseBearingDeg = reverseInt,
      eteMinutesAt250Kt = eteMin,
    )
  }

  fun measureRoute(waypoints: List<AirportStation>): MultiLegRoute {
    if (waypoints.size < 2) {
      return MultiLegRoute(
        waypoints = waypoints,
        legs = emptyList(),
        totalDistanceKm = 0.0,
        totalDistanceNm = 0.0,
        totalEteMinutesAt250Kt = 0,
      )
    }
    val legs = waypoints.zipWithNext { a, b -> measure(a, b) }
    val totalKm = legs.sumOf { it.distanceKm }
    val totalNm = legs.sumOf { it.distanceNm }
    val totalEte = if (totalNm < 1.0) 0 else ((totalNm / DEFAULT_CRUISE_TAS_KT) * 60.0).roundToInt().coerceAtLeast(1)
    return MultiLegRoute(
      waypoints = waypoints,
      legs = legs,
      totalDistanceKm = totalKm,
      totalDistanceNm = totalNm,
      totalEteMinutesAt250Kt = totalEte,
    )
  }

  fun measureRouteWithWind(
    waypoints: List<AirportStation>,
    weatherByIcao: Map<String, DecodedWeather>,
    cruiseTasKt: Double = DEFAULT_CRUISE_TAS_KT,
  ): WindAdjustedRoute {
    val safeTas = cruiseTasKt.coerceAtLeast(60.0)
    if (waypoints.size < 2) {
      return WindAdjustedRoute(
        waypoints = waypoints,
        legs = emptyList(),
        cruiseTasKt = safeTas,
        totalDistanceKm = 0.0,
        totalDistanceNm = 0.0,
        totalEteMinutes = 0,
        averageGroundspeedKt = safeTas,
        usedWindData = false,
      )
    }

    var anyWind = false
    val adjustedLegs = waypoints.zipWithNext { from, to ->
      val base = measure(from, to)
      val wx = weatherByIcao[from.icao] ?: weatherByIcao[to.icao]
      val wind = wx?.wind
      val wDir = wind?.directionDeg
      val wSpd = wind?.speedKt ?: 0
      val hasDirectionalWind = wind != null && !wind.isCalm && !wind.isVariable && wDir != null && wSpd > 0

      if (hasDirectionalWind && wDir != null) {
        anyWind = true
        val diffRad = Math.toRadians((wDir - base.bearingTrueDeg).toDouble())
        // Positive headwind means wind blowing from ahead (slows GS)
        val headwindKt = wSpd * cos(diffRad)
        val crosswindKt = wSpd * sin(diffRad)
        val sinWca = (crosswindKt / safeTas).coerceIn(-0.98, 0.98)
        val wcaRad = asin(sinWca)
        val wcaDeg = Math.toDegrees(wcaRad).roundToInt()
        val gsKt = (safeTas * cos(wcaRad) - headwindKt).coerceAtLeast(MIN_GROUNDSPEED_KT)
        val eteMin = if (base.distanceNm < 1.0) 0 else ((base.distanceNm / gsKt) * 60.0).roundToInt().coerceAtLeast(1)
        val headingDeg = normalizeHeading360((base.bearingTrueDeg + wcaDeg).toDouble())

        WindAdjustedLeg(
          base = base,
          windDirDeg = wDir,
          windSpeedKt = wSpd,
          headwindKt = headwindKt,
          crosswindKt = crosswindKt,
          windCorrectionDeg = wcaDeg,
          headingDeg = headingDeg,
          groundspeedKt = gsKt,
          windAdjustedEteMinutes = eteMin,
          hasWindData = true,
        )
      } else {
        val eteMin = if (base.distanceNm < 1.0) 0 else ((base.distanceNm / safeTas) * 60.0).roundToInt().coerceAtLeast(1)
        WindAdjustedLeg(
          base = base,
          windDirDeg = wDir,
          windSpeedKt = wSpd,
          headwindKt = 0.0,
          crosswindKt = 0.0,
          windCorrectionDeg = 0,
          headingDeg = base.bearingTrueDeg,
          groundspeedKt = safeTas,
          windAdjustedEteMinutes = eteMin,
          hasWindData = false,
        )
      }
    }

    val totalKm = adjustedLegs.sumOf { it.base.distanceKm }
    val totalNm = adjustedLegs.sumOf { it.base.distanceNm }
    val totalEte = adjustedLegs.sumOf { it.windAdjustedEteMinutes }
    val avgGs = if (totalEte > 0 && totalNm >= 1.0) {
      (totalNm / (totalEte / 60.0)).coerceAtLeast(MIN_GROUNDSPEED_KT)
    } else {
      safeTas
    }

    return WindAdjustedRoute(
      waypoints = waypoints,
      legs = adjustedLegs,
      cruiseTasKt = safeTas,
      totalDistanceKm = totalKm,
      totalDistanceNm = totalNm,
      totalEteMinutes = totalEte,
      averageGroundspeedKt = avgGs,
      usedWindData = anyWind,
    )
  }

  private fun normalizeHeading360(rawDeg: Double): Int {
    val rounded = rawDeg.roundToInt()
    val mod = ((rounded % 360) + 360) % 360
    return if (mod == 0) 360 else mod
  }
}
