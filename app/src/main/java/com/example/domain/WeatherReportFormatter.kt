package com.example.domain

import com.example.domain.LocalizationManager.pick
import com.example.model.AirportStation
import com.example.model.AppLanguage
import com.example.model.AuthorBrand
import com.example.model.DecodedWeather
import com.example.model.PressureUnit
import com.example.model.QnhTrendSummary
import com.example.model.RunwayCalculation
import com.example.model.RunwaySurfaceCondition
import com.example.model.WeatherHistoryEntry
import com.example.model.WindSpeedUnit
import com.example.model.WindTrendDirection
import com.example.model.WindTrendSummary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt

data class WeatherExportPayload(
  val station: AirportStation,
  val weather: DecodedWeather,
  val primaryRunwayCalc: RunwayCalculation,
  val reciprocalRunwayCalc: RunwayCalculation,
  val windUnit: WindSpeedUnit,
  val pressureUnit: PressureUnit,
  val windTrend: WindTrendSummary,
  val qnhTrend24h: QnhTrendSummary,
  val weatherHistory24h: List<WeatherHistoryEntry>,
  val surfaceCondition: RunwaySurfaceCondition = RunwaySurfaceCondition.DRY,
)

object WeatherReportFormatter {

  private val motneTokenRegex = Regex("^R\\d{2}[LRC]?/(?:CLRD|[\\d/]{4})(?:\\d{2}|//)$")
  private val rwyccTokenRegex = Regex("^[0-6]/[0-6]/[0-6]$")

  fun extractRunwayBrakingSummary(
    rawMetar: String,
    surfaceCondition: RunwaySurfaceCondition = RunwaySurfaceCondition.DRY,
    language: AppLanguage = AppLanguage.RU,
  ): String {
    val tokens = rawMetar.uppercase(Locale.US).split(Regex("\\s+")).filter { it.isNotBlank() }
    val brakingCodes = buildList {
      tokens.forEach { t ->
        if (motneTokenRegex.matches(t) || rwyccTokenRegex.matches(t) || t == "SNOCLO") {
          add(t)
        }
      }
    }.distinct()

    val surfText = surfaceCondition.localizedLabel(language)

    return if (brakingCodes.isNotEmpty()) {
      "${brakingCodes.joinToString(", ")} · $surfText"
    } else {
      val noCode = pick(language, "код не передан", "no code reported", "kod berilmedi")
      "$noCode · $surfText"
    }
  }

  fun suggestedFileBaseName(
    station: AirportStation,
    weather: DecodedWeather,
  ): String {
    val cleanIcao = station.icao.trim().uppercase().replace(Regex("[^A-Z0-9]"), "")
    val cleanTime = weather.observationTimeUtc
      .trim()
      .uppercase()
      .replace(":", "")
      .replace(Regex("[^A-Z0-9_-]"), "")
      .ifBlank { "CURRENT" }
    return "Meteotablo_${cleanIcao}_$cleanTime"
  }

  fun buildTextSummary(
    payload: WeatherExportPayload,
    generatedAtMillis: Long = System.currentTimeMillis(),
    language: AppLanguage = AppLanguage.RU,
  ): String {
    val station = payload.station
    val weather = payload.weather
    val windUnit = payload.windUnit
    val pressureUnit = payload.pressureUnit
    val category = AirportMapProjection.evaluateFlightCategory(weather)
    val naStr = if (language == AppLanguage.RU) "Н/Д" else "N/A"
    val mU = if (language == AppLanguage.RU) "м" else "m"
    val kmU = if (language == AppLanguage.RU) "км" else "km"

    val latDir = if (station.latitude >= 0) "N" else "S"
    val lonDir = if (station.longitude >= 0) "E" else "W"
    val elevWord = pick(language, "превышение", "elevation", "beýiklik")
    val coords = String.format(
      Locale.US,
      "%.4f°%s, %.4f°%s · $elevWord %d $mU",
      abs(station.latitude),
      latDir,
      abs(station.longitude),
      lonDir,
      station.elevationMeters,
    )

    val windStr = formatWind(weather, windUnit, language)
    val visStr = when {
      weather.isCavok -> "CAVOK (> 10 $kmU)"
      weather.visibilityMeters != null && weather.visibilityMeters >= 1000 ->
        "${weather.visibilityMeters} $mU (${weather.visibilityMeters / 1000} $kmU)"
      weather.visibilityMeters != null -> "${weather.visibilityMeters} $mU"
      else -> naStr
    }
    val cloudsStr = if (weather.clouds.isNotEmpty()) {
      weather.clouds.joinToString(", ") { "${it.cover} ${it.baseFeet} ft (${it.baseMeters} $mU)" }
    } else if (weather.isCavok) {
      pick(language, "CAVOK (существенной облачности нет)", "CAVOK (no significant clouds)", "CAVOK (möhim bulut ýok)")
    } else {
      pick(language, "NSC / без существенной облачности", "NSC / no significant cloud", "NSC / möhim bulut ýok")
    }

    val (qnhPrimary, _) = UnitConverter.formatPressurePrimary(
      hpa = weather.qnhHpa,
      inHg = weather.qnhInHg,
      unit = pressureUnit,
      locale = Locale.US,
    )
    val qnhPrimaryUnit = pressureUnit.localizedLabel(language)
    val qnhMm = weather.qnhMmHg ?: weather.qnhHpa?.let { UnitConverter.convertHpaToMmHg(it) }
    val qnhIn = weather.qnhInHg ?: weather.qnhHpa?.let { UnitConverter.convertHpaToInHg(it) }
    val hpaU = pick(language, "гПа", "hPa", "gPa")
    val mmU = pick(language, "мм рт. ст.", "mmHg", "mm s.s.")
    val qnhSecondary = buildList {
      weather.qnhHpa?.let { add("$it $hpaU") }
      qnhMm?.let { add("$it $mmU") }
      qnhIn?.let { add(String.format(Locale.US, "%.2f inHg", it)) }
    }.joinToString(" · ").ifBlank { naStr }

    val (qfePrimary, _) = UnitConverter.formatPressurePrimary(
      hpa = weather.qfeHpa,
      inHg = weather.qfeInHg,
      unit = pressureUnit,
      locale = Locale.US,
    )
    val qfePrimaryUnit = pressureUnit.localizedLabel(language)

    val tempStr = weather.temperatureC?.let { "$it °C" } ?: naStr
    val dewStr = weather.dewPointC?.let { "$it °C" } ?: naStr
    val perf = AviationPerformanceCalculator.calculate(station, weather)
    val paStr = perf.pressureAltitudeFeet?.let { "$it ft" } ?: naStr
    val daStr = perf.densityAltitudeFeet?.let { "$it ft" } ?: naStr
    val isaPrefix = if (language == AppLanguage.RU) "МСА" else "ISA"
    val isaStr = perf.isaDeviationC?.let { if (it >= 0) "$isaPrefix +$it°C" else "$isaPrefix $it°C" } ?: naStr
    val rhStr = perf.relativeHumidityPercent?.let { "$it%" } ?: naStr

    val windTrendLine = formatWindTrend(payload.windTrend, windUnit, language)
    val qnhTrendLine = formatQnhTrend(payload.qnhTrend24h, pressureUnit, language)
    val tempTrendLine = formatTempTrend(payload.qnhTrend24h, language)
    val generatedUtc = formatUtcTimestamp(generatedAtMillis)
    val windUnitLbl = windUnit.localizedLabel(language)

    return buildString {
      appendLine("============================================================")
      appendLine("${AuthorBrand.APP_TITLE.uppercase(Locale.US)} — ${pick(language, "МЕТЕОСВОДКА АЭРОДРОМА", "AERODROME WEATHER REPORT", "AERODROM HOWA MAGLUMATY")} (${station.icao})")
      appendLine("============================================================")
      appendLine("${pick(language, "Аэродром      :", "Aerodrome     :", "Aerodrom      :")} ${station.icao} — ${station.name} (${station.localizedCity(language)})")
      appendLine("${pick(language, "Координаты    :", "Coordinates   :", "Koordinatlar  :")} $coords")
      appendLine("${pick(language, "Наблюдение    :", "Observation   :", "Gözegçilik    :")} ${weather.observationTimeUtc} (${pick(language, "местн.", "local", "ýerli")} ${weather.localObsTime} ${station.timezoneLabel})")
      appendLine("${pick(language, "Категория     :", "Category      :", "Kategoriýa    :")} ${category.localizedCode(language)} (${category.localizedDescription(language)})")
      appendLine("${pick(language, "Источник      :", "Source        :", "Çeşme         :")} ${weather.sourceLabel}")
      appendLine("${pick(language, "Сформировано  :", "Generated     :", "Döredildi     :")} $generatedUtc")
      appendLine()
      appendLine("--- ${pick(language, "ТЕКУЩАЯ ПОГОДА (METAR)", "CURRENT WEATHER (METAR)", "HÄZIRKI HOWA (METAR)")} ---")
      appendLine("${pick(language, "Ветер         :", "Wind          :", "Şemal         :")} $windStr")
      appendLine("${pick(language, "Видимость     :", "Visibility    :", "Görüş         :")} $visStr")
      appendLine("${pick(language, "Облачность    :", "Clouds        :", "Bulutlylyk    :")} $cloudsStr")
      appendLine("${pick(language, "Явления       :", "Phenomena     :", "Hadysalar     :")} ${weather.weatherPhenomena}")
      appendLine("${pick(language, "Темп. / Роса  :", "Temp / Dew    :", "Temp / Çyglylyk:")} $tempStr / $dewStr (RH $rhStr)")
      appendLine("${pick(language, "Давление QNH  :", "QNH Pressure  :", "QNH basyşy    :")} $qnhPrimary $qnhPrimaryUnit ($qnhSecondary)")
      appendLine("${pick(language, "Давление QFE  :", "QFE Pressure  :", "QFE basyşy    :")} $qfePrimary $qfePrimaryUnit")
      appendLine("${pick(language, "Выс.давл / DA :", "PA / DA       :", "PA / DA       :")} PA $paStr · DA $daStr ($isaStr)")
      appendLine("${pick(language, "Статус ВПХ    :", "Performance   :", "Uçuş häsiýeti :")} ${perf.advisorySummary(language)}")
      appendLine("${pick(language, "Особые усл.   :", "Special cond. :", "Aýratyn şert  :")} ${weather.specialConditions}")
      appendLine()
      appendLine("--- ${pick(language, "РАСЧЁТ ВЕТРА НА ВПП", "RUNWAY WIND COMPONENTS", "UGZ ŞEMAL HASABY")} ($windUnitLbl) ---")
      appendLine(formatRunwayLine(payload.primaryRunwayCalc, windUnit, language))
      appendLine(formatRunwayLine(payload.reciprocalRunwayCalc, windUnit, language))
      val brakingSummary = extractRunwayBrakingSummary(weather.rawMetar, payload.surfaceCondition, language)
      appendLine("${pick(language, "Сцепл. / ВПП  :", "Braking / SFC :", "Tormoz / UGZ  :")} $brakingSummary")
      appendLine()
      appendLine("--- ${pick(language, "ТРЕНДЫ ВЕТРА, ДАВЛЕНИЯ QNH И ТЕМПЕРАТУРЫ (24Ч)", "WIND, QNH & TEMPERATURE TRENDS (24H)", "ŞEMAL, QNH WE TEMPERATURA TRENDLERI (24 SAG)")} ---")
      appendLine("${pick(language, "Тренд ветра   :", "Wind trend    :", "Şemal trendi  :")} $windTrendLine")
      appendLine("${pick(language, "Тренд QNH 24ч :", "QNH 24h trend :", "QNH 24s trendi:")} $qnhTrendLine")
      appendLine("${pick(language, "Тренд темп.24ч:", "Temp 24h trend:", "Temp 24s trend:")} $tempTrendLine")

      val recentEntries = payload.weatherHistory24h
        .sortedByDescending { it.observedAtMillis }
        .take(10)
      if (recentEntries.isNotEmpty()) {
        appendLine()
        appendLine("--- ${pick(language, "ЖУРНАЛ НАБЛЮДЕНИЙ 24Ч (последние ${recentEntries.size})", "24H OBSERVATION LOG (last ${recentEntries.size})", "24 SAG GÖZEGÇILIK ŽURNALY (soňky ${recentEntries.size})")} ---")
        recentEntries.forEach { entry ->
          val eWind = UnitConverter.formatWindSpeedValue(entry.windSpeedKt, windUnit)
          val eGust = entry.gustKt?.let { "G${UnitConverter.formatWindSpeedValue(it, windUnit)}" }.orEmpty()
          val eDir = entry.windDirectionDeg?.let { String.format(Locale.US, "%03d°", it) } ?: "VRB"
          val eVis = when {
            entry.isCavok -> "CAVOK"
            entry.visibilityMeters != null -> "${entry.visibilityMeters}$mU"
            else -> "--"
          }
          val (eQnh, _) = UnitConverter.formatPressurePrimary(
            hpa = entry.qnhHpa,
            inHg = entry.qnhInHg,
            unit = pressureUnit,
            locale = Locale.US,
          )
          val eTemp = entry.temperatureC?.let { "${it}°C" } ?: "--"
          val wWord = pick(language, "Ветер", "Wind", "Şemal")
          val vWord = pick(language, "Вид.", "Vis", "Gör.")
          appendLine(
            "• ${entry.observationTimeUtc} [${entry.flightCategoryCode}] | " +
              "$wWord $eDir $eWind$eGust $windUnitLbl | $vWord $eVis | " +
              "QNH $eQnh $qnhPrimaryUnit | T $eTemp",
          )
        }
      }

      appendLine()
      appendLine("--- ${pick(language, "ИСХОДНЫЕ СВОДКИ", "RAW REPORTS", "ASYL MAGLUMATLAR")} ---")
      appendLine("METAR: ${weather.rawMetar}")
      appendLine("TAF  : ${weather.rawTaf}")
      appendLine()
      appendLine("${AuthorBrand.APP_TITLE} v${AuthorBrand.APP_VERSION}")
    }
  }

  private fun formatWind(weather: DecodedWeather, unit: WindSpeedUnit, language: AppLanguage): String {
    val w = weather.wind
    val unitLbl = unit.localizedLabel(language)
    if (w.isCalm) return "${pick(language, "Штиль", "Calm", "Asuda")} (0 $unitLbl)"
    val dir = when {
      w.isVariable -> pick(language, "Переменный (VRB)", "Variable (VRB)", "Üýtgeýän (VRB)")
      w.directionDeg != null -> String.format(Locale.US, "%03d°", w.directionDeg)
      else -> "---"
    }
    val spd = UnitConverter.formatWindSpeedValue(w.speedKt, unit)
    val gustWord = pick(language, "порывы", "gusts", "güýçlenmeler")
    val gust = w.gustKt?.let { " ($gustWord ${UnitConverter.formatWindSpeedValue(it, unit)} $unitLbl)" }.orEmpty()
    val varSector = if (w.variableFromDeg != null && w.variableToDeg != null) {
      " [${String.format(Locale.US, "%03d", w.variableFromDeg)}°–${String.format(Locale.US, "%03d", w.variableToDeg)}°]"
    } else {
      ""
    }
    return "$dir $spd $unitLbl$gust$varSector"
  }

  private fun formatRunwayLine(calc: RunwayCalculation, unit: WindSpeedUnit, language: AppLanguage): String {
    val unitLbl = unit.localizedLabel(language)
    val mU = if (language == AppLanguage.RU) "м" else "m"
    val headRaw = UnitConverter.convertWindFromKnots(calc.headwindKt, unit).roundToInt()
    val headLabel = if (headRaw >= 0) {
      "${pick(language, "встречный", "headwind", "garşy")} $headRaw"
    } else {
      "${pick(language, "попутный", "tailwind", "arka")} ${abs(headRaw)}"
    }
    val crossVal = UnitConverter.convertWindFromKnots(abs(calc.crosswindKt), unit).roundToInt()
    val crossSide = when {
      calc.crosswindKt > 0.4 -> pick(language, "справа", "from right", "sagdan")
      calc.crosswindKt < -0.4 -> pick(language, "слева", "from left", "çepden")
      else -> pick(language, "по оси", "on centerline", "ok boýunça")
    }
    val rvrText = calc.rvrMeters?.let { "$it $mU" } ?: "---"
    val frictionText = calc.frictionCoeff?.let { String.format(Locale.US, "%.2f", it) } ?: "---"
    val rwyLbl = pick(language, "ВПП", "RWY", "UGZ")
    val crossLbl = pick(language, "боковой", "crosswind", "gapdal")
    val fricLbl = pick(language, "Ксц", "Mu", "Sürt.")
    return "$rwyLbl ${calc.designator} (${String.format(Locale.US, "%03d", calc.headingDeg)}°): " +
      "$headLabel $unitLbl · $crossLbl $crossVal $unitLbl ($crossSide) · " +
      "RVR $rvrText · $fricLbl $frictionText"
  }

  private fun formatWindTrend(trend: WindTrendSummary, unit: WindSpeedUnit, language: AppLanguage): String {
    if (trend.direction == WindTrendDirection.INSUFFICIENT || trend.entries.isEmpty()) {
      return pick(
        language,
        "Недостаточно наблюдений (накоплено ${trend.entries.size})",
        "Insufficient observations (${trend.entries.size} recorded)",
        "Gözegçilik ýeterlik däl (${trend.entries.size} ýazgy)",
      )
    }
    val unitLbl = unit.localizedLabel(language)
    val curr = UnitConverter.formatWindSpeedValue(trend.currentSpeedKt, unit)
    val min = UnitConverter.formatWindSpeedValue(trend.minSpeedKt, unit)
    val max = UnitConverter.formatWindSpeedValue(trend.maxSpeedKt, unit)
    val deltaVal = UnitConverter.convertWindFromKnots(trend.deltaKt.toDouble(), unit).roundToInt()
    val sign = if (deltaVal > 0) "+" else ""
    val curLbl = pick(language, "текущ.", "now", "häzir")
    val rngLbl = pick(language, "диапазон", "range", "aralyk")
    val obsLbl = pick(language, "набл.", "obs.", "göz.")
    return "${trend.direction.arrow} ${trend.direction.localizedLabel(language)} ($sign$deltaVal $unitLbl) · " +
      "$curLbl $curr, $rngLbl $min–$max $unitLbl (${trend.entries.size} $obsLbl)"
  }

  private fun formatQnhTrend(trend: QnhTrendSummary, pressureUnit: PressureUnit, language: AppLanguage): String {
    if (trend.points.isEmpty()) {
      return pick(
        language,
        "Нет точек QNH за последние 24 часа",
        "No QNH points over the last 24h",
        "Soňky 24 sagatda QNH maglumaty ýok",
      )
    }
    val pUnitLbl = pressureUnit.localizedLabel(language)
    val latest = trend.latestHpa?.let {
      val (v, _) = UnitConverter.formatPressurePrimary(it, null, pressureUnit, Locale.US)
      "$v $pUnitLbl"
    } ?: "--"
    val min = trend.minHpa?.let {
      UnitConverter.formatPressurePrimary(it, null, pressureUnit, Locale.US).first
    } ?: "--"
    val max = trend.maxHpa?.let {
      UnitConverter.formatPressurePrimary(it, null, pressureUnit, Locale.US).first
    } ?: "--"
    val hpaU = pick(language, "гПа", "hPa", "gPa")
    val deltaStr = trend.delta24hHpa?.let { d ->
      when (pressureUnit) {
        PressureUnit.HPA -> if (d > 0) "+$d $hpaU" else "$d $hpaU"
        PressureUnit.INHG -> {
          val dIn = UnitConverter.convertHpaToInHg(d)
          val prefix = if (dIn > 0) "+" else ""
          String.format(Locale.US, "%s%.2f inHg", prefix, dIn)
        }
      }
    } ?: "--"
    val dirLabel = when {
      (trend.delta24hHpa ?: 0) >= 2 -> pick(language, "↑ Рост давления", "↑ Pressure rising", "↑ Basyş ýokarlanýar")
      (trend.delta24hHpa ?: 0) <= -2 -> pick(language, "↓ Падение давления", "↓ Pressure falling", "↓ Basyş peselýär")
      else -> pick(language, "→ Стабильное давление", "→ Steady pressure", "→ Durnukly basyş")
    }
    val curLbl = pick(language, "текущ.", "now", "häzir")
    val minMaxLbl = pick(language, "мин/макс", "min/max", "min/maks")
    val ptsLbl = pick(language, "т.", "pts", "nok.")
    return "$dirLabel ($deltaStr) · $curLbl $latest · $minMaxLbl $min–$max (${trend.points.size} $ptsLbl)"
  }

  private fun formatTempTrend(trend: QnhTrendSummary, language: AppLanguage): String {
    if (trend.temperaturePoints.isEmpty()) {
      return pick(
        language,
        "Нет точек температуры за последние 24 часа",
        "No temperature points over the last 24h",
        "Soňky 24 sagatda temperatura maglumaty ýok",
      )
    }
    val latest = trend.latestTempC?.let { "${it}°C" } ?: "--"
    val min = trend.minTempC?.let { "${it}°C" } ?: "--"
    val max = trend.maxTempC?.let { "${it}°C" } ?: "--"
    val delta = trend.delta24hTempC?.let { d -> if (d > 0) "+$d°C" else "$d°C" } ?: "--"
    val curLbl = pick(language, "текущ.", "now", "häzir")
    val rngLbl = pick(language, "диапазон", "range", "aralyk")
    val ptsLbl = pick(language, "т.", "pts", "nok.")
    return "Δ $delta · $curLbl $latest · $rngLbl $min…$max (${trend.temperaturePoints.size} $ptsLbl)"
  }

  private fun formatUtcTimestamp(millis: Long): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'", Locale.US).apply {
      timeZone = TimeZone.getTimeZone("UTC")
    }
    return fmt.format(Date(millis))
  }

  fun buildPrintableHtml(
    payload: WeatherExportPayload,
    generatedAtMillis: Long = System.currentTimeMillis(),
    language: AppLanguage = AppLanguage.RU,
  ): String {
    val summary = buildTextSummary(payload, generatedAtMillis, language)
    val escapedSummary = summary
      .replace("&", "&amp;")
      .replace("<", "&lt;")
      .replace(">", "&gt;")
    val title = "${AuthorBrand.APP_TITLE} — ${payload.station.icao} (${payload.station.localizedCity(language)})"
      .replace("&", "&amp;")
      .replace("<", "&lt;")
      .replace(">", "&gt;")
    return """
      <!DOCTYPE html>
      <html lang="${language.code}">
      <head>
        <meta charset="UTF-8" />
        <title>$title</title>
        <style>
          body { font-family: 'Segoe UI', Arial, sans-serif; margin: 24px; background: #0f172a; color: #e2e8f0; }
          .card { max-width: 860px; margin: 0 auto; background: #1e293b; border: 1px solid #334155; border-radius: 8px; padding: 20px; }
          h1 { margin-top: 0; font-size: 18px; color: #f59e0b; }
          pre { white-space: pre-wrap; font-family: 'Consolas', 'Courier New', monospace; font-size: 13px; line-height: 1.45; color: #f8fafc; background: #0b1220; padding: 14px; border-radius: 6px; border: 1px solid #334155; }
          @media print {
            body { background: #ffffff; color: #0f172a; margin: 12px; }
            .card { background: #ffffff; border: none; padding: 0; }
            h1 { color: #1e293b; }
            pre { background: #f8fafc; color: #0f172a; border: 1px solid #cbd5e1; }
          }
        </style>
      </head>
      <body>
        <div class="card">
          <h1>$title</h1>
          <pre>$escapedSummary</pre>
        </div>
      </body>
      </html>
    """.trimIndent()
  }
}
