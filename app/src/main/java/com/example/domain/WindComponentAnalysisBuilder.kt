package com.example.domain

import com.example.model.AirportStation
import com.example.model.DecodedWeather
import com.example.model.WeatherAlertConfig
import com.example.model.WeatherHistoryEntry
import com.example.model.WindData
import com.example.model.WindSpeedUnit
import com.example.model.WindTrendSummary
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class WindComponentTrendPoint(
  val observationTimeUtc: String,
  val observedAtMillis: Long,
  val headwindDisplay: Double,
  val crosswindDisplay: Double,
  val gustCrosswindDisplay: Double?,
  val headwindKt: Double,
  val crosswindKt: Double,
  val gustCrosswindKt: Double?,
  val windSpeedKt: Int,
  val gustKt: Int?,
  val windDirectionDeg: Int?,
  val isVariable: Boolean,
  val isCalm: Boolean,
  val rawWindToken: String,
  val limitExceeded: Boolean,
) {
  val isTailwind: Boolean get() = headwindKt < -0.05
}

data class WindComponentAnalysisSeries(
  val icao: String,
  val runwayDesignator: String,
  val runwayHeadingDeg: Int,
  val unit: WindSpeedUnit,
  val points: List<WindComponentTrendPoint>,
  val maxHeadwindDisplay: Double,
  val minHeadwindDisplay: Double,
  val maxCrosswindDisplay: Double,
  val latestHeadwindDisplay: Double,
  val latestCrosswindDisplay: Double,
  val crosswindLimitDisplay: Double?,
  val crosswindLimitExceededCount: Int,
  val safetyMarginPercent: Int?,
)

object WindComponentAnalysisBuilder {

  fun build(
    station: AirportStation,
    runwayDesignator: String,
    runwayHeadingDeg: Int,
    windTrend: WindTrendSummary,
    weatherHistory24h: List<WeatherHistoryEntry>,
    liveWeather: DecodedWeather?,
    windUnit: WindSpeedUnit,
    alertConfig: WeatherAlertConfig,
  ): WindComponentAnalysisSeries {
    val normHdg = (((runwayHeadingDeg % 360) + 360) % 360).let { if (it == 0) 360 else it }

    val merged = linkedMapOf<String, RawWindObs>()

    // 1. Seed from 24h history for this station (oldest -> newest)
    weatherHistory24h
      .asSequence()
      .filter { it.icao.equals(station.icao, ignoreCase = true) }
      .sortedBy { it.observedAtMillis }
      .forEach { entry ->
        val key = dedupKey(entry.observationTimeUtc, entry.windDirectionDeg, entry.windSpeedKt, entry.gustKt)
        merged[key] = RawWindObs(
          observationTimeUtc = entry.observationTimeUtc,
          observedAtMillis = entry.observedAtMillis,
          speedKt = entry.windSpeedKt.coerceAtLeast(0),
          gustKt = entry.gustKt?.coerceAtLeast(0),
          directionDeg = entry.windDirectionDeg,
          isVariable = entry.windDirectionDeg == null && entry.windSpeedKt > 0,
          isCalm = entry.windSpeedKt == 0 && entry.windDirectionDeg == null,
        )
      }

    // 2. Merge live session wind trend entries
    windTrend.entries
      .asSequence()
      .sortedBy { it.recordedAtMillis }
      .forEach { entry ->
        val isVar = entry.rawMetar.contains("VRB") || (entry.directionDeg == null && entry.speedKt > 0)
        val isCalm = entry.speedKt == 0 && !isVar
        val key = dedupKey(entry.observationTimeUtc, entry.directionDeg, entry.speedKt, entry.gustKt)
        merged[key] = RawWindObs(
          observationTimeUtc = entry.observationTimeUtc,
          observedAtMillis = entry.recordedAtMillis,
          speedKt = entry.speedKt.coerceAtLeast(0),
          gustKt = entry.gustKt?.coerceAtLeast(0),
          directionDeg = entry.directionDeg,
          isVariable = isVar,
          isCalm = isCalm,
        )
      }

    // 3. Ensure live weather observation is included as the newest sample when valid
    if (liveWeather != null &&
      liveWeather.observationTimeUtc != "--:--Z" &&
      !liveWeather.rawMetar.contains("нет данных", ignoreCase = true)
    ) {
      val w = liveWeather.wind
      val key = dedupKey(liveWeather.observationTimeUtc, w.directionDeg, w.speedKt, w.gustKt)
      merged[key] = RawWindObs(
        observationTimeUtc = liveWeather.observationTimeUtc,
        observedAtMillis = System.currentTimeMillis(),
        speedKt = w.speedKt.coerceAtLeast(0),
        gustKt = w.gustKt?.coerceAtLeast(0),
        directionDeg = w.directionDeg,
        isVariable = w.isVariable,
        isCalm = w.isCalm,
      )
    }

    val chronological = merged.values
      .sortedBy { it.observedAtMillis }
      .takeLast(16)

    val activeLimitKt = if (alertConfig.crosswindWarningEnabled) alertConfig.maxCrosswindKt else null
    val limitDisplay = activeLimitKt?.let { UnitConverter.convertWindFromKnots(it.toDouble(), windUnit) }

    val points = chronological.map { obs ->
      val (headKt, crossKt, gustCrossKt) = computeComponentsKt(
        runwayHeadingDeg = normHdg,
        speedKt = obs.speedKt,
        gustKt = obs.gustKt,
        directionDeg = obs.directionDeg,
        isVariable = obs.isVariable,
        isCalm = obs.isCalm,
      )
      val headDisp = UnitConverter.convertWindFromKnots(headKt, windUnit)
      val crossDisp = UnitConverter.convertWindFromKnots(crossKt, windUnit)
      val gustCrossDisp = gustCrossKt?.let { UnitConverter.convertWindFromKnots(it, windUnit) }
      val exceeded = activeLimitKt != null && (
        crossKt > activeLimitKt + 0.05 ||
          (gustCrossKt != null && gustCrossKt > activeLimitKt + 0.05)
        )
      val rawToken = formatWindSummaryToken(obs)
      WindComponentTrendPoint(
        observationTimeUtc = obs.observationTimeUtc,
        observedAtMillis = obs.observedAtMillis,
        headwindDisplay = headDisp,
        crosswindDisplay = crossDisp,
        gustCrosswindDisplay = gustCrossDisp,
        headwindKt = headKt,
        crosswindKt = crossKt,
        gustCrosswindKt = gustCrossKt,
        windSpeedKt = obs.speedKt,
        gustKt = obs.gustKt,
        windDirectionDeg = obs.directionDeg,
        isVariable = obs.isVariable,
        isCalm = obs.isCalm,
        rawWindToken = rawToken,
        limitExceeded = exceeded,
      )
    }

    val maxHead = points.maxOfOrNull { it.headwindDisplay } ?: 0.0
    val minHead = points.minOfOrNull { it.headwindDisplay } ?: 0.0
    val maxCross = points.maxOfOrNull { maxOf(it.crosswindDisplay, it.gustCrosswindDisplay ?: 0.0) } ?: 0.0
    val latest = points.lastOrNull()
    val latestCrossKt = latest?.let { maxOf(it.crosswindKt, it.gustCrosswindKt ?: it.crosswindKt) } ?: 0.0
    val marginPct = activeLimitKt?.takeIf { it > 0 }?.let { lim ->
      (((lim - latestCrossKt) / lim.toDouble()) * 100.0).roundToInt().coerceIn(-100, 100)
    }

    return WindComponentAnalysisSeries(
      icao = station.icao,
      runwayDesignator = runwayDesignator,
      runwayHeadingDeg = normHdg,
      unit = windUnit,
      points = points,
      maxHeadwindDisplay = maxHead,
      minHeadwindDisplay = minHead,
      maxCrosswindDisplay = maxCross,
      latestHeadwindDisplay = latest?.headwindDisplay ?: 0.0,
      latestCrosswindDisplay = latest?.crosswindDisplay ?: 0.0,
      crosswindLimitDisplay = limitDisplay,
      crosswindLimitExceededCount = points.count { it.limitExceeded },
      safetyMarginPercent = marginPct,
    )
  }

  private fun computeComponentsKt(
    runwayHeadingDeg: Int,
    speedKt: Int,
    gustKt: Int?,
    directionDeg: Int?,
    isVariable: Boolean,
    isCalm: Boolean,
  ): Triple<Double, Double, Double?> {
    if (isCalm || speedKt == 0) return Triple(0.0, 0.0, null)
    if (isVariable || directionDeg == null) {
      return Triple(0.0, speedKt.toDouble(), gustKt?.toDouble())
    }
    val signedDelta = (((directionDeg - runwayHeadingDeg) % 360) + 540) % 360 - 180
    val rad = signedDelta * PI / 180.0
    val head = speedKt * cos(rad)
    val cross = abs(speedKt * sin(rad))
    val gustCross = gustKt?.let { abs(it * sin(rad)) }
    return Triple(head, cross, gustCross)
  }

  private fun formatWindSummaryToken(obs: RawWindObs): String {
    if (obs.isCalm || obs.speedKt == 0) return "CALM"
    val gust = obs.gustKt?.let { "G${String.format(Locale.US, "%02d", it)}" }.orEmpty()
    val dir = if (obs.isVariable || obs.directionDeg == null) {
      "VRB"
    } else {
      String.format(Locale.US, "%03d°", obs.directionDeg)
    }
    return "$dir ${String.format(Locale.US, "%02d", obs.speedKt)}${gust}KT"
  }

  private fun dedupKey(obsUtc: String, dir: Int?, speed: Int, gust: Int?): String {
    return "$obsUtc|${dir ?: "VRB"}|$speed|${gust ?: "-"}"
  }

  private data class RawWindObs(
    val observationTimeUtc: String,
    val observedAtMillis: Long,
    val speedKt: Int,
    val gustKt: Int?,
    val directionDeg: Int?,
    val isVariable: Boolean,
    val isCalm: Boolean,
  )
}
