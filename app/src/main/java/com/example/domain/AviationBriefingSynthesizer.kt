package com.example.domain

import com.example.model.AirportStation
import com.example.model.AppLanguage
import com.example.model.DecodedWeather
import com.example.model.RunwayCalculation
import com.example.model.WindSpeedUnit
import java.util.Locale

object AviationBriefingSynthesizer {

  fun buildPilotBriefing(
    station: AirportStation,
    weather: DecodedWeather,
    runwayCalc: RunwayCalculation?,
    language: AppLanguage,
    windUnit: WindSpeedUnit = WindSpeedUnit.KT,
  ): String {
    val category = AirportMapProjection.evaluateFlightCategory(weather)
    val catBadge = when (category) {
      FlightCategory.VFR -> "🟢 VFR (ПВП)"
      FlightCategory.MVFR -> "🔵 MVFR (Маргинальный ПВП)"
      FlightCategory.IFR -> "🟡 IFR (ППП)"
      FlightCategory.UNKNOWN -> "⚪ UNKNOWN"
    }

    val catBadgeEn = when (category) {
      FlightCategory.VFR -> "🟢 VFR (Visual Flight Rules)"
      FlightCategory.MVFR -> "🔵 MVFR (Marginal VFR)"
      FlightCategory.IFR -> "🟡 IFR (Instrument Flight Rules)"
      FlightCategory.UNKNOWN -> "⚪ UNKNOWN"
    }

    val catBadgeTk = when (category) {
      FlightCategory.VFR -> "🟢 VFR (Gözegçilikli uçuş)"
      FlightCategory.MVFR -> "🔵 MVFR (Çäkli VFR)"
      FlightCategory.IFR -> "🟡 IFR (Gural boýunça uçuş)"
      FlightCategory.UNKNOWN -> "⚪ UNKNOWN"
    }

    val visStr = weather.visibilityMeters?.let {
      if (it >= 10000) ">10 км" else "${it} м"
    } ?: "не ограничена / CAVOK"

    val visStrEn = weather.visibilityMeters?.let {
      if (it >= 10000) ">10 km (6+ SM)" else "${it} m"
    } ?: "Unrestricted / CAVOK"

    val visStrTk = weather.visibilityMeters?.let {
      if (it >= 10000) ">10 km" else "${it} m"
    } ?: "çäklendirilmedik / CAVOK"

    val ceilingStr = weather.ceilingMeters?.let {
      "${it} м (${weather.ceilingFeet ?: (it * 3.28084).toInt()} ft)"
    } ?: "без существенной облачности"

    val ceilingStrEn = weather.ceilingMeters?.let {
      "${weather.ceilingFeet ?: (it * 3.28084).toInt()} ft (${it} m)"
    } ?: "No significant ceiling"

    val ceilingStrTk = weather.ceilingMeters?.let {
      "${it} m (${weather.ceilingFeet ?: (it * 3.28084).toInt()} ft)"
    } ?: "düýpli bulutlylyk ýok"

    val wind = weather.wind
    val windDescRu = if (wind.isCalm) {
      "Штиль"
    } else {
      val dir = wind.directionDeg?.let { String.format(Locale.US, "%03d°", it) } ?: "VRB"
      val spd = "${wind.speedKt} kt" + (wind.gustKt?.let { " (порывы $it kt)" } ?: "")
      "$dir $spd"
    }

    val windDescEn = if (wind.isCalm) {
      "Calm"
    } else {
      val dir = wind.directionDeg?.let { String.format(Locale.US, "%03d°", it) } ?: "VRB"
      val spd = "${wind.speedKt} kt" + (wind.gustKt?.let { " (gusts $it kt)" } ?: "")
      "$dir $spd"
    }

    val windDescTk = if (wind.isCalm) {
      "Ýelsiz (Ştil)"
    } else {
      val dir = wind.directionDeg?.let { String.format(Locale.US, "%03d°", it) } ?: "VRB"
      val spd = "${wind.speedKt} kt" + (wind.gustKt?.let { " (öwüsginler $it kt)" } ?: "")
      "$dir $spd"
    }

    val rwyInfoRu = if (runwayCalc != null) {
      val hw = if (runwayCalc.headwindKt >= 0) "встречная ${String.format(Locale.US, "%.1f", runwayCalc.headwindKt)} kt" else "попутная ${String.format(Locale.US, "%.1f", -runwayCalc.headwindKt)} kt"
      val xw = "боковая ${String.format(Locale.US, "%.1f", runwayCalc.crosswindKt)} kt"
      "ВПП ${runwayCalc.designator} (${runwayCalc.headingDeg}°): $hw, $xw."
    } else ""

    val rwyInfoEn = if (runwayCalc != null) {
      val hw = if (runwayCalc.headwindKt >= 0) "headwind ${String.format(Locale.US, "%.1f", runwayCalc.headwindKt)} kt" else "tailwind ${String.format(Locale.US, "%.1f", -runwayCalc.headwindKt)} kt"
      val xw = "crosswind ${String.format(Locale.US, "%.1f", runwayCalc.crosswindKt)} kt"
      "Runway ${runwayCalc.designator} (${runwayCalc.headingDeg}°): $hw, $xw."
    } else ""

    val rwyInfoTk = if (runwayCalc != null) {
      val hw = if (runwayCalc.headwindKt >= 0) "garşylykly ýel ${String.format(Locale.US, "%.1f", runwayCalc.headwindKt)} kt" else "ugurdaş ýel ${String.format(Locale.US, "%.1f", -runwayCalc.headwindKt)} kt"
      val xw = "gapdal ýel ${String.format(Locale.US, "%.1f", runwayCalc.crosswindKt)} kt"
      "Uçuş zolagy ${runwayCalc.designator} (${runwayCalc.headingDeg}°): $hw, $xw."
    } else ""

    val wxHazardRu = if (weather.weatherPhenomena.isNotBlank()) {
      "Опасные явления: ${weather.weatherPhenomena}."
    } else {
      "Опасных метеоявлений (TS/GR/FZ) не зафиксировано."
    }

    val wxHazardEn = if (weather.weatherPhenomena.isNotBlank()) {
      "Weather phenomena: ${weather.weatherPhenomena}."
    } else {
      "No hazardous phenomena (TS/GR/FZ) detected."
    }

    val wxHazardTk = if (weather.weatherPhenomena.isNotBlank()) {
      "Howply hadysalar: ${weather.weatherPhenomena}."
    } else {
      "Howply howa hadysalary (TS/GR/FZ) ýüze çykarylmady."
    }

    val tafTrendRu = if (weather.rawTaf.isNotBlank() && !weather.rawTaf.contains("NIL")) {
      if (weather.rawTaf.contains("TEMPO")) "Прогноз TAF содержит временные изменения (TEMPO)."
      else if (weather.rawTaf.contains("BECMG")) "Прогноз TAF указывает на устойчивое изменение условий (BECMG)."
      else "По TAF условия стабильны без критических ухудшений."
    } else {
      "Прогноз TAF: текущие условия сохраняются."
    }

    val tafTrendEn = if (weather.rawTaf.isNotBlank() && !weather.rawTaf.contains("NIL")) {
      if (weather.rawTaf.contains("TEMPO")) "TAF includes temporary fluctuations (TEMPO)."
      else if (weather.rawTaf.contains("BECMG")) "TAF indicates steady evolution of conditions (BECMG)."
      else "TAF forecast projects stable conditions."
    } else {
      "TAF forecast: current conditions expected to persist."
    }

    val tafTrendTk = if (weather.rawTaf.isNotBlank() && !weather.rawTaf.contains("NIL")) {
      if (weather.rawTaf.contains("TEMPO")) "TAF çaklamasynda wagtlaýyn üýtgeşmeler bar (TEMPO)."
      else if (weather.rawTaf.contains("BECMG")) "TAF çaklamasy durnukly geçişi görkezýär (BECMG)."
      else "TAF boýunça howa şertleri durnukly."
    } else {
      "TAF çaklamasy: häzirki şertleriň dowam etmegine garaşylýar."
    }

    return when (language) {
      AppLanguage.RU -> """
        • Категория полётов: $catBadge · Видимость: $visStr · Нижняя кромка: $ceilingStr.
        • Ветер: $windDescRu. $rwyInfoRu
        • Давление: QNH ${weather.qnhHpa ?: 1013} гПа (QFE ${weather.qfeHpa ?: "--"} гПа) · Температура: ${weather.temperatureC ?: "--"}°C (T-Td: ${(weather.temperatureC ?: 0) - (weather.dewPointC ?: 0)}°C).
        • $wxHazardRu $tafTrendRu
      """.trimIndent()
      AppLanguage.EN -> """
        • Flight Category: $catBadgeEn · Visibility: $visStrEn · Ceiling: $ceilingStrEn.
        • Wind: $windDescEn. $rwyInfoEn
        • Altimeter: QNH ${weather.qnhHpa ?: 1013} hPa (QFE ${weather.qfeHpa ?: "--"} hPa) · Temp: ${weather.temperatureC ?: "--"}°C (Spread: ${(weather.temperatureC ?: 0) - (weather.dewPointC ?: 0)}°C).
        • $wxHazardEn $tafTrendEn
      """.trimIndent()
      AppLanguage.TK -> """
        • Uçuş kategoriýasy: $catBadgeTk · Görüş: $visStrTk · Bulut aşagy: $ceilingStrTk.
        • Şemal: $windDescTk. $rwyInfoTk
        • Basyş: QNH ${weather.qnhHpa ?: 1013} gPa (QFE ${weather.qfeHpa ?: "--"} gPa) · Temperatura: ${weather.temperatureC ?: "--"}°C.
        • $wxHazardTk $tafTrendTk
      """.trimIndent()
    }
  }
}
