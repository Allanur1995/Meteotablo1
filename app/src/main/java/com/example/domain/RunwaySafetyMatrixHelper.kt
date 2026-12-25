package com.example.domain

import com.example.model.AirportStation
import com.example.model.DecodedWeather
import com.example.model.RunwayEndOption
import com.example.model.WeatherAlertConfig
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

enum class RunwaySafetyStatus {
  SAFE,
  CAUTION,
  EXCEEDED,
}

data class RunwaySafetyMatrixRow(
  val rank: Int,
  val endIndex: Int,
  val option: RunwayEndOption,
  val crosswindKt: Double,
  val gustCrosswindKt: Double?,
  val headwindKt: Double, // positive = headwind, negative = tailwind
  val peakCrosswindKt: Double,
  val safetyMarginKt: Double, // limitKt - peakCrosswindKt (negative means exceeded)
  val status: RunwaySafetyStatus,
  val isBest: Boolean,
)

object RunwaySafetyMatrixHelper {

  fun rankRunwayEnds(
    station: AirportStation,
    weather: DecodedWeather,
    alertConfig: WeatherAlertConfig,
  ): List<RunwaySafetyMatrixRow> {
    val ends = station.allRunwayEnds()
    if (ends.isEmpty()) return emptyList()

    val limitKt = alertConfig.effectiveMaxCrosswindKt()
    val wind = weather.wind

    val rawRows = ends.mapIndexed { idx, opt ->
      val (crosswindKt, gustCrosswindKt, headwindKt) = when {
        wind.isCalm || wind.speedKt <= 0 -> Triple(0.0, null, 0.0)
        wind.isVariable || wind.directionDeg == null -> {
          val steady = wind.speedKt.toDouble()
          val gust = wind.gustKt?.toDouble()
          Triple(steady, gust, 0.0)
        }
        else -> {
          val rad = Math.toRadians((wind.directionDeg - opt.headingDeg).toDouble())
          val steadyCross = abs(wind.speedKt * sin(rad))
          val gustCross = wind.gustKt?.let { abs(it * sin(rad)) }
          val head = wind.speedKt * cos(rad)
          Triple(steadyCross, gustCross, head)
        }
      }
      val peakCross = maxOf(crosswindKt, gustCrosswindKt ?: 0.0)
      val marginKt = limitKt - peakCross
      val exceeded = alertConfig.isCrosswindExceeded(crosswindKt, gustCrosswindKt)
      val status = when {
        exceeded -> RunwaySafetyStatus.EXCEEDED
        headwindKt < -5.0 || marginKt <= limitKt * 0.25 -> RunwaySafetyStatus.CAUTION
        else -> RunwaySafetyStatus.SAFE
      }
      RunwaySafetyMatrixRow(
        rank = 0,
        endIndex = idx,
        option = opt,
        crosswindKt = crosswindKt,
        gustCrosswindKt = gustCrosswindKt,
        headwindKt = headwindKt,
        peakCrosswindKt = peakCross,
        safetyMarginKt = marginKt,
        status = status,
        isBest = false,
      )
    }

    val sorted = rawRows.sortedWith(
      compareBy<RunwaySafetyMatrixRow> {
        when (it.status) {
          RunwaySafetyStatus.SAFE -> 0
          RunwaySafetyStatus.CAUTION -> 1
          RunwaySafetyStatus.EXCEEDED -> 2
        }
      }
        .thenByDescending { it.headwindKt >= 0.0 } // prefer headwind over tailwind
        .thenBy { it.peakCrosswindKt } // lowest crosswind
        .thenByDescending { it.headwindKt }, // strongest headwind (least tailwind)
    )

    return sorted.mapIndexed { idx, row ->
      row.copy(
        rank = idx + 1,
        isBest = idx == 0,
      )
    }
  }

  fun bestRunway(
    station: AirportStation,
    weather: DecodedWeather,
    alertConfig: WeatherAlertConfig,
  ): RunwaySafetyMatrixRow? = rankRunwayEnds(station, weather, alertConfig).firstOrNull()
}
