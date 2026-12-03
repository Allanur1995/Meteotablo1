package com.example.domain

import com.example.model.AirportStation
import com.example.model.AppLanguage
import com.example.model.DecodedWeather
import com.example.model.WeatherAlertConfig
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

enum class RouteVerdict {
  GO,
  CAUTION,
  NO_GO,
}

data class RouteLegAnalysis(
  val role: String,
  val station: AirportStation,
  val weather: DecodedWeather?,
  val category: FlightCategory,
  val bestRunwayLabel: String,
  val maxCrosswindKt: Double,
  val hazards: List<String>,
)

data class RouteWeatherReport(
  val departure: RouteLegAnalysis,
  val destination: RouteLegAnalysis,
  val alternate: RouteLegAnalysis?,
  val distanceKm: Double,
  val distanceNm: Double,
  val trueCourseDeg: Int,
  val cruiseSpeedKt: Int,
  val estimatedFlightMinutes: Int,
  val enrouteWindComponentKt: Double,
  val groundSpeedKt: Int,
  val verdict: RouteVerdict,
  val advisoryNotes: List<String>,
)

object RouteWeatherAnalyzer {

  fun trueCourseDeg(lat1Deg: Double, lon1Deg: Double, lat2Deg: Double, lon2Deg: Double): Int {
    val phi1 = lat1Deg * PI / 180.0
    val phi2 = lat2Deg * PI / 180.0
    val dLambda = (lon2Deg - lon1Deg) * PI / 180.0
    val y = sin(dLambda) * cos(phi2)
    val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
    val rawDeg = (atan2(y, x) * 180.0 / PI + 360.0) % 360.0
    return rawDeg.roundToInt().let { if (it == 0) 360 else it }
  }

  fun analyze(
    depStation: AirportStation,
    depWeather: DecodedWeather?,
    destStation: AirportStation,
    destWeather: DecodedWeather?,
    altStation: AirportStation?,
    altWeather: DecodedWeather?,
    cruiseSpeedKt: Int = 450,
    alertConfig: WeatherAlertConfig = WeatherAlertConfig(),
    language: AppLanguage = AppLanguage.RU,
  ): RouteWeatherReport {
    val distanceKm = AirportMapProjection.haversineKm(
      depStation.latitude,
      depStation.longitude,
      destStation.latitude,
      destStation.longitude,
    )
    val distanceNm = distanceKm * 0.539957
    val courseDeg = if (depStation.icao.equals(destStation.icao, ignoreCase = true)) {
      depStation.runways.firstOrNull()?.primaryHeadingDeg ?: 360
    } else {
      trueCourseDeg(depStation.latitude, depStation.longitude, destStation.latitude, destStation.longitude)
    }

    val safeCruise = cruiseSpeedKt.coerceIn(70, 580)
    // Approximate enroute wind vector by averaging surface/lower-level wind along track
    val windSamples = listOfNotNull(depWeather?.wind, destWeather?.wind).filter { !it.isCalm && it.directionDeg != null }
    val avgHeadwindKt = if (windSamples.isEmpty()) {
      0.0
    } else {
      windSamples.map { w ->
        val angleRad = ((w.directionDeg ?: 0) - courseDeg) * PI / 180.0
        w.speedKt * cos(angleRad) // positive = headwind, negative = tailwind
      }.average()
    }
    // Positive enrouteWindComponentKt means tailwind boost; negative means headwind penalty
    val enrouteTailwindKt = -avgHeadwindKt
    val effectiveGs = (safeCruise + enrouteTailwindKt).roundToInt().coerceAtLeast(50)
    val eteMinutes = if (distanceNm < 1.0) 0 else max(5, ((distanceNm / effectiveGs.toDouble()) * 60.0).roundToInt())

    val depLeg = analyzeLeg(
      role = LocalizationManager.pick(language, "Вылет", "Departure", "Uçuş"),
      station = depStation,
      weather = depWeather,
      alertConfig = alertConfig,
      language = language,
    )
    val destLeg = analyzeLeg(
      role = LocalizationManager.pick(language, "Назначение", "Destination", "Barmaly"),
      station = destStation,
      weather = destWeather,
      alertConfig = alertConfig,
      language = language,
    )
    val altLeg = altStation?.let { alt ->
      analyzeLeg(
        role = LocalizationManager.pick(language, "Запасной", "Alternate", "Ätiýaçlyk"),
        station = alt,
        weather = altWeather,
        alertConfig = alertConfig,
        language = language,
      )
    }

    val notes = mutableListOf<String>()
    val allLegs = listOfNotNull(depLeg, destLeg, altLeg)
    val hasCriticalHazards = allLegs.any { leg ->
      val wx = leg.weather?.weatherPhenomena.orEmpty().uppercase(Locale.US)
      val metar = leg.weather?.rawMetar.orEmpty().uppercase(Locale.US)
      wx.contains("TS") || wx.contains("GR") || wx.contains("FZ") || metar.contains("CB") || metar.contains("+RA") || metar.contains("+SN")
    }
    val hasCrosswindViolation = allLegs.any {
      alertConfig.crosswindWarningEnabled && it.maxCrosswindKt > alertConfig.maxCrosswindKt + 0.05
    }
    val destIfr = destLeg.category == FlightCategory.IFR
    val depIfr = depLeg.category == FlightCategory.IFR
    val missingWx = depWeather == null || destWeather == null ||
      depWeather.observationTimeUtc == "--:--Z" || destWeather.observationTimeUtc == "--:--Z"

    val verdict = when {
      hasCriticalHazards && (destIfr || hasCrosswindViolation) -> RouteVerdict.NO_GO
      hasCrosswindViolation && (altLeg == null || altLeg.category == FlightCategory.IFR) -> RouteVerdict.NO_GO
      hasCriticalHazards || hasCrosswindViolation || destIfr || depIfr ||
        depLeg.category == FlightCategory.MVFR || destLeg.category == FlightCategory.MVFR -> RouteVerdict.CAUTION
      else -> RouteVerdict.GO
    }

    if (missingWx) {
      notes += LocalizationManager.pick(
        language,
        "Нажмите «Запросить маршрут», чтобы загрузить актуальные METAR/TAF по всем пунктам.",
        "Tap 'Fetch Route' to download live METAR/TAF along the route corridor.",
        "Ugur boýunça täze METAR/TAF almak üçin «Ugry ýükle» düwmesine basyň.",
      )
    }
    allLegs.forEach { leg ->
      if (leg.hazards.isNotEmpty()) {
        notes += "${leg.station.icao}: ${leg.hazards.joinToString(", ")}"
      }
      if (alertConfig.crosswindWarningEnabled && leg.maxCrosswindKt > alertConfig.maxCrosswindKt + 0.05) {
        notes += LocalizationManager.pick(
          language,
          "${leg.station.icao}: боковой ветер ${String.format(Locale.US, "%.1f", leg.maxCrosswindKt)} kt > лимита ${alertConfig.maxCrosswindKt} kt",
          "${leg.station.icao}: crosswind ${String.format(Locale.US, "%.1f", leg.maxCrosswindKt)} kt > limit ${alertConfig.maxCrosswindKt} kt",
          "${leg.station.icao}: gapdal şemal ${String.format(Locale.US, "%.1f", leg.maxCrosswindKt)} kt > çäk ${alertConfig.maxCrosswindKt} kt",
        )
      }
    }
    val freezingLegs = allLegs.filter { leg ->
      val t = leg.weather?.temperatureC
      val vis = leg.weather?.visibilityMeters
      val cloudsPresent = leg.weather?.clouds?.isNotEmpty() == true
      t != null && t <= 2 && (cloudsPresent || (vis != null && vis < 8000))
    }
    if (freezingLegs.isNotEmpty()) {
      notes += LocalizationManager.pick(
        language,
        "Риск обледенения на снижении/вылете (${freezingLegs.joinToString { "${it.station.icao} ${it.weather?.temperatureC}°C" }}).",
        "Potential icing in clouds/precip (${freezingLegs.joinToString { "${it.station.icao} ${it.weather?.temperatureC}°C" }}).",
        "Bulutda/ygallarda buzlanma howpy (${freezingLegs.joinToString { "${it.station.icao} ${it.weather?.temperatureC}°C" }}).",
      )
    }
    if (notes.isEmpty()) {
      notes += LocalizationManager.pick(
        language,
        "Коридор маршрута благоприятен: существенных метеоугроз и превышений бокового ветра не выявлено.",
        "Route corridor clear: no convective hazards or crosswind limit exceedances detected.",
        "Uçuş geçelgesi amatly: howply hadysa we gapdal şemal çäginden geçme ýok.",
      )
    }

    return RouteWeatherReport(
      departure = depLeg,
      destination = destLeg,
      alternate = altLeg,
      distanceKm = distanceKm.toDouble(),
      distanceNm = distanceNm,
      trueCourseDeg = courseDeg,
      cruiseSpeedKt = safeCruise,
      estimatedFlightMinutes = eteMinutes,
      enrouteWindComponentKt = enrouteTailwindKt,
      groundSpeedKt = effectiveGs,
      verdict = verdict,
      advisoryNotes = notes,
    )
  }

  private fun analyzeLeg(
    role: String,
    station: AirportStation,
    weather: DecodedWeather?,
    alertConfig: WeatherAlertConfig,
    language: AppLanguage,
  ): RouteLegAnalysis {
    if (weather == null || weather.observationTimeUtc == "--:--Z") {
      return RouteLegAnalysis(
        role = role,
        station = station,
        weather = weather,
        category = FlightCategory.UNKNOWN,
        bestRunwayLabel = station.runways.firstOrNull()?.primaryDesignator ?: "--",
        maxCrosswindKt = 0.0,
        hazards = emptyList(),
      )
    }
    val category = AirportMapProjection.evaluateFlightCategory(weather)
    val briefing = DispatcherBriefingHelper.evaluate(
      station = station,
      weather = weather,
      alertConfig = alertConfig,
      language = language,
    )
    val best = briefing.recommendedRunway
    return RouteLegAnalysis(
      role = role,
      station = station,
      weather = weather,
      category = category,
      bestRunwayLabel = best?.designator ?: station.runways.firstOrNull()?.primaryDesignator ?: "--",
      maxCrosswindKt = best?.crosswindKt ?: 0.0,
      hazards = briefing.hazards,
    )
  }
}
