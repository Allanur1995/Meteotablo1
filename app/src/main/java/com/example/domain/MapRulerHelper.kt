package com.example.domain

import com.example.model.AirportStation
import java.util.Locale
import kotlin.math.roundToInt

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
    val eteText = if (eteMinutesAt250Kt <= 0) {
      "0m"
    } else if (eteMinutesAt250Kt >= 60) {
      "${eteMinutesAt250Kt / 60}h${(eteMinutesAt250Kt % 60).toString().padStart(2, '0')}m"
    } else {
      "${eteMinutesAt250Kt}m"
    }
    return "${from.icao} → ${to.icao} · $nmText ($kmText) · $brgText · ETE $eteText"
  }
}

object MapRulerHelper {
  private const val KM_TO_NM = 0.539957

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
    val eteMin = if (distNm < 1.0) 0 else ((distNm / 250.0) * 60.0).roundToInt().coerceAtLeast(1)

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

  private fun normalizeHeading360(rawDeg: Double): Int {
    val rounded = rawDeg.roundToInt()
    val mod = ((rounded % 360) + 360) % 360
    return if (mod == 0) 360 else mod
  }
}
