package com.example.domain

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

object SolarCalculator {

  data class SunTimes(
    val sunriseLocal: String,
    val sunsetLocal: String,
    val daylightDurationFormatted: String = "--:--",
    val daylightMinutes: Int? = null,
    val solarNoonLocal: String = "--:--",
    val civilDawnLocal: String = "--:--",
    val civilDuskLocal: String = "--:--",
  )

  fun calculateSunriseSunset(
    latitude: Double,
    longitude: Double,
    utcOffsetHours: Int,
    calendar: Calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC")),
    appendZuluSuffix: Boolean = false,
  ): SunTimes {
    val year = calendar.get(Calendar.YEAR)
    val month = calendar.get(Calendar.MONTH) + 1
    val day = calendar.get(Calendar.DAY_OF_MONTH)

    val dayOfYear = dayOfYear(year, month, day)
    val sunriseMinutes = calcEventMinutes(dayOfYear, latitude, longitude, utcOffsetHours, isSunrise = true, zenith = 90.833)
    val sunsetMinutes = calcEventMinutes(dayOfYear, latitude, longitude, utcOffsetHours, isSunrise = false, zenith = 90.833)
    val dawnMinutes = calcEventMinutes(dayOfYear, latitude, longitude, utcOffsetHours, isSunrise = true, zenith = 96.0)
    val duskMinutes = calcEventMinutes(dayOfYear, latitude, longitude, utcOffsetHours, isSunrise = false, zenith = 96.0)
    val suffix = if (appendZuluSuffix) "Z" else ""

    val daylightMins = if (sunriseMinutes != null && sunsetMinutes != null) {
      val diff = sunsetMinutes - sunriseMinutes
      if (diff >= 0) diff else diff + 1440
    } else {
      null
    }
    val noonMinutes = if (sunriseMinutes != null && sunsetMinutes != null && daylightMins != null) {
      (sunriseMinutes + daylightMins / 2) % 1440
    } else {
      null
    }
    val daylightFmt = daylightMins?.let { mins ->
      "%02d:%02d".format(mins / 60, mins % 60)
    } ?: "--:--"

    fun fmt(mins: Int?): String = formatMinutes(mins).let { if (it == "--:--") it else "$it$suffix" }

    return SunTimes(
      sunriseLocal = fmt(sunriseMinutes),
      sunsetLocal = fmt(sunsetMinutes),
      daylightDurationFormatted = daylightFmt,
      daylightMinutes = daylightMins,
      solarNoonLocal = fmt(noonMinutes),
      civilDawnLocal = fmt(dawnMinutes),
      civilDuskLocal = fmt(duskMinutes),
    )
  }

  fun isDaytimeUtc(
    latitude: Double,
    longitude: Double,
    nowMillis: Long = System.currentTimeMillis(),
  ): Boolean {
    val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
      timeInMillis = nowMillis
    }
    val dayOfYear = dayOfYear(
      utcCal.get(Calendar.YEAR),
      utcCal.get(Calendar.MONTH) + 1,
      utcCal.get(Calendar.DAY_OF_MONTH),
    )
    val sunriseUtcMin = calcEventMinutes(dayOfYear, latitude, longitude, 0, isSunrise = true, zenith = 90.833)
    val sunsetUtcMin = calcEventMinutes(dayOfYear, latitude, longitude, 0, isSunrise = false, zenith = 90.833)
    if (sunriseUtcMin == null || sunsetUtcMin == null) {
      val month = utcCal.get(Calendar.MONTH) + 1
      val isNorthernSummer = month in 4..9
      return if (latitude >= 0.0) isNorthernSummer else !isNorthernSummer
    }
    val nowMin = utcCal.get(Calendar.HOUR_OF_DAY) * 60 + utcCal.get(Calendar.MINUTE)
    return if (sunriseUtcMin <= sunsetUtcMin) {
      nowMin in sunriseUtcMin until sunsetUtcMin
    } else {
      // Sunset wraps past midnight UTC (e.g., Americas)
      nowMin >= sunriseUtcMin || nowMin < sunsetUtcMin
    }
  }

  data class DaylightProgress(
    val progress: Float,
    val isDaytime: Boolean,
    val sunriseUtc: String,
    val sunsetUtc: String,
    val remainingMinutes: Int,
    val totalMinutes: Int,
  ) {
    fun remainingFormatted(): String {
      val clamped = remainingMinutes.coerceAtLeast(0)
      val h = clamped / 60
      val m = clamped % 60
      return if (h > 0) "${h}h ${m}m" else "${m}m"
    }
  }

  fun computeDaylightProgress(
    latitude: Double,
    longitude: Double,
    nowMillis: Long = System.currentTimeMillis(),
  ): DaylightProgress {
    val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
      timeInMillis = nowMillis
    }
    val dayOfYear = dayOfYear(
      utcCal.get(Calendar.YEAR),
      utcCal.get(Calendar.MONTH) + 1,
      utcCal.get(Calendar.DAY_OF_MONTH),
    )
    val sunriseUtcMin = calcEventMinutes(dayOfYear, latitude, longitude, 0, isSunrise = true, zenith = 90.833)
    val sunsetUtcMin = calcEventMinutes(dayOfYear, latitude, longitude, 0, isSunrise = false, zenith = 90.833)
    if (sunriseUtcMin == null || sunsetUtcMin == null) {
      val month = utcCal.get(Calendar.MONTH) + 1
      val isNorthernSummer = month in 4..9
      val polarDay = if (latitude >= 0.0) isNorthernSummer else !isNorthernSummer
      return DaylightProgress(
        progress = if (polarDay) 0.5f else 0f,
        isDaytime = polarDay,
        sunriseUtc = if (polarDay) "00:00Z" else "--:--Z",
        sunsetUtc = if (polarDay) "24:00Z" else "--:--Z",
        remainingMinutes = if (polarDay) 1440 else 0,
        totalMinutes = if (polarDay) 1440 else 0,
      )
    }
    val nowMin = utcCal.get(Calendar.HOUR_OF_DAY) * 60 + utcCal.get(Calendar.MINUTE)
    val dayLength = ((sunsetUtcMin - sunriseUtcMin) + 1440) % 1440
    val nightLength = 1440 - dayLength
    val elapsedSinceSunrise = ((nowMin - sunriseUtcMin) + 1440) % 1440
    val isDaytime = elapsedSinceSunrise < dayLength
    val progress = if (isDaytime && dayLength > 0) {
      (elapsedSinceSunrise.toFloat() / dayLength.toFloat()).coerceIn(0f, 1f)
    } else if (!isDaytime && nightLength > 0) {
      ((elapsedSinceSunrise - dayLength).toFloat() / nightLength.toFloat()).coerceIn(0f, 1f)
    } else {
      0f
    }
    val remaining = if (isDaytime) {
      (dayLength - elapsedSinceSunrise).coerceAtLeast(0)
    } else {
      (1440 - elapsedSinceSunrise).coerceAtLeast(0)
    }
    return DaylightProgress(
      progress = progress,
      isDaytime = isDaytime,
      sunriseUtc = "${formatMinutes(sunriseUtcMin)}Z",
      sunsetUtc = "${formatMinutes(sunsetUtcMin)}Z",
      remainingMinutes = remaining,
      totalMinutes = if (isDaytime) dayLength else nightLength,
    )
  }

  private fun dayOfYear(year: Int, month: Int, day: Int): Int {
    val n1 = floor(275.0 * month / 9.0).toInt()
    val n2 = floor((month + 9.0) / 12.0).toInt()
    val n3 = 1 + floor((year - 4.0 * floor(year / 4.0) + 2.0) / 3.0).toInt()
    return n1 - (n2 * n3) + day - 30
  }

  private fun calcEventMinutes(
    n: Int,
    lat: Double,
    lon: Double,
    utcOffsetHours: Int,
    isSunrise: Boolean,
    zenith: Double = 90.833,
  ): Int? {
    val lngHour = lon / 15.0
    val t = if (isSunrise) n + ((6.0 - lngHour) / 24.0) else n + ((18.0 - lngHour) / 24.0)

    val m = (0.9856 * t) - 3.289
    var l = m + (1.916 * sin(deg2rad(m))) + (0.020 * sin(2 * deg2rad(m))) + 282.634
    l = normalizeDeg(l)

    var ra = rad2deg(kotlin.math.atan(0.91764 * tan(deg2rad(l))))
    ra = normalizeDeg(ra)
    val lQuadrant = floor(l / 90.0) * 90.0
    val raQuadrant = floor(ra / 90.0) * 90.0
    ra = (ra + (lQuadrant - raQuadrant)) / 15.0

    val sinDec = 0.39782 * sin(deg2rad(l))
    val cosDec = cos(asin(sinDec))

    val cosH = (cos(deg2rad(zenith)) - (sinDec * sin(deg2rad(lat)))) / (cosDec * cos(deg2rad(lat)))
    if (cosH > 1.0 || cosH < -1.0) return null

    var h = if (isSunrise) 360.0 - rad2deg(acos(cosH)) else rad2deg(acos(cosH))
    h /= 15.0

    val tLocal = h + ra - (0.06571 * t) - 6.622
    var ut = tLocal - lngHour
    ut = ((ut % 24.0) + 24.0) % 24.0
    val localHours = ((ut + utcOffsetHours) % 24.0 + 24.0) % 24.0
    return (localHours * 60.0).toInt()
  }

  private fun formatMinutes(totalMinutes: Int?): String {
    if (totalMinutes == null) return "--:--"
    val clamped = ((totalMinutes % 1440) + 1440) % 1440
    val hh = clamped / 60
    val mm = clamped % 60
    return "%02d:%02d".format(hh, mm)
  }

  private fun normalizeDeg(deg: Double): Double = ((deg % 360.0) + 360.0) % 360.0
  private fun deg2rad(deg: Double): Double = deg * PI / 180.0
  private fun rad2deg(rad: Double): Double = rad * 180.0 / PI
}
