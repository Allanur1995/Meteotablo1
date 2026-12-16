package com.example.domain

import com.example.model.AirportStation
import com.example.model.AppLanguage
import com.example.model.CloudLayer
import com.example.model.DecodedWeather
import com.example.model.RunwayCalculation
import com.example.model.WindData
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

object AviationWeatherParser {

  private const val KT_TO_MPS = 0.514444
  private const val HPA_TO_MMHG = 0.750062
  private const val HPA_TO_INHG = 0.029530

  fun parse(
    rawMetarInput: String,
    rawTafInput: String,
    station: AirportStation,
    sourceLabel: String,
    receivedTimeLocal: String? = null,
    calendarForSun: Calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC")),
    language: AppLanguage = AppLanguage.RU,
  ): DecodedWeather {
    val cleanMetar = rawMetarInput.trim().replace(Regex("\\s+"), " ")
      .replace(Regex("^METAR\\s+METAR\\b", RegexOption.IGNORE_CASE), "METAR")
    val cleanTaf = rawTafInput.trim().replace(Regex("\\s+"), " ")
      .replace(Regex("^TAF\\s+TAF\\b", RegexOption.IGNORE_CASE), "TAF")
    val tokens = cleanMetar.split(" ").filter { it.isNotBlank() }

    val obsTimeToken = tokens.firstOrNull { Regex("^\\d{6}Z$").matches(it) }
    val obsHour = obsTimeToken?.substring(2, 4)?.toIntOrNull()
    val obsMin = obsTimeToken?.substring(4, 6)?.toIntOrNull()
    val obsTimeUtc = if (obsHour != null && obsMin != null) {
      "%02d:%02dZ".format(obsHour, obsMin)
    } else {
      "--:--Z"
    }
    val localObsTime = if (obsHour != null && obsMin != null) {
      val localHr = ((obsHour + station.utcOffsetHours) % 24 + 24) % 24
      "%02d:%02d".format(localHr, obsMin)
    } else {
      "--:--"
    }

    val wind = parseWind(tokens)
    val isCavok = tokens.any { it == "CAVOK" }

    val visibilityMeters = when {
      isCavok -> 9999
      else -> parseVisibilityMeters(tokens)
    }

    val rvrMap = parseRvr(tokens)
    val primaryRvr = rvrMap[station.runways.firstOrNull()?.primaryDesignator] ?: rvrMap["ALL"]
    val reciprocalRvr = rvrMap[station.runways.firstOrNull()?.reciprocalDesignator] ?: rvrMap["ALL"]

    val weatherPhenomena = parseWeatherPhenomena(tokens, isCavok, language)
    val clouds = parseClouds(tokens, isCavok)

    val ceilingLayer = clouds.firstOrNull {
      it.cover == "BKN" || it.cover == "OVC" || it.cover == "VV"
    }
    val ceilingMeters = ceilingLayer?.baseMeters
    val ceilingFeet = ceilingLayer?.baseFeet
    val ceilingCode = ceilingLayer?.rawToken ?: clouds.firstOrNull()?.rawToken

    val (tempC, dewPointC) = parseTempDewPoint(tokens)
    val qnhHpa = parseQnhHpa(tokens)
    val qnhMmHg = qnhHpa?.let { (it * HPA_TO_MMHG).roundToInt() }
    val qnhInHg = qnhHpa?.let { it * HPA_TO_INHG }

    val qfeHpa = qnhHpa?.let { computeQfeHpa(it, station.elevationMeters) }
    val qfeMmHg = qfeHpa?.let { (it * HPA_TO_MMHG).roundToInt() }
    val qfeInHg = qfeHpa?.let { it * HPA_TO_INHG }

    val frictionCoeff = parseFrictionCoeff(tokens)
    val specialConditions = buildSpecialConditions(tokens, wind, visibilityMeters, weatherPhenomena, language)

    val sunTimes = SolarCalculator.calculateSunriseSunset(
      latitude = station.latitude,
      longitude = station.longitude,
      utcOffsetHours = 0,
      calendar = calendarForSun,
      appendZuluSuffix = true,
    )

    val resolvedReceived = receivedTimeLocal ?: currentUtcTimeString()

    return DecodedWeather(
      stationIcao = station.icao,
      observationTimeUtc = obsTimeUtc,
      localObsTime = localObsTime,
      receivedTimeLocal = resolvedReceived,
      wind = wind,
      visibilityMeters = visibilityMeters,
      isCavok = isCavok,
      rvrPrimaryMeters = primaryRvr,
      rvrReciprocalMeters = reciprocalRvr,
      weatherPhenomena = weatherPhenomena,
      clouds = clouds,
      ceilingMeters = ceilingMeters,
      ceilingFeet = ceilingFeet,
      ceilingCode = ceilingCode,
      temperatureC = tempC,
      dewPointC = dewPointC,
      qnhHpa = qnhHpa,
      qnhMmHg = qnhMmHg,
      qnhInHg = qnhInHg,
      qfeHpa = qfeHpa,
      qfeMmHg = qfeMmHg,
      qfeInHg = qfeInHg,
      frictionCoeff = frictionCoeff,
      specialConditions = specialConditions,
      rawMetar = cleanMetar,
      rawTaf = cleanTaf,
      sourceLabel = sourceLabel,
      sunriseLocal = sunTimes.sunriseLocal,
      sunsetLocal = sunTimes.sunsetLocal,
    )
  }

  fun calculateRunwayComponents(
    designator: String,
    runwayHeadingDeg: Int,
    wind: WindData,
    frictionCoeff: Double?,
    rvrMeters: Int?,
  ): RunwayCalculation {
    val dir = wind.directionDeg
    if (dir == null || wind.isCalm || wind.isVariable) {
      return RunwayCalculation(
        designator = designator,
        headingDeg = runwayHeadingDeg,
        crosswindMps = wind.speedMps,
        headwindMps = 0.0,
        crosswindKt = wind.speedKt.toDouble(),
        headwindKt = 0.0,
        frictionCoeff = frictionCoeff,
        rvrMeters = rvrMeters,
      )
    }

    val diffRad = (dir - runwayHeadingDeg) * PI / 180.0
    val headwindMps = wind.speedMps * cos(diffRad)
    val crosswindMps = abs(wind.speedMps * sin(diffRad))
    val headwindKt = wind.speedKt * cos(diffRad)
    val crosswindKt = abs(wind.speedKt * sin(diffRad))

    return RunwayCalculation(
      designator = designator,
      headingDeg = runwayHeadingDeg,
      crosswindMps = crosswindMps,
      headwindMps = headwindMps,
      crosswindKt = crosswindKt,
      headwindKt = headwindKt,
      frictionCoeff = frictionCoeff,
      rvrMeters = rvrMeters,
    )
  }

  private fun parseWind(tokens: List<String>): WindData {
    val windRegex = Regex("^(\\d{3}|VRB)(\\d{2,3})(G(\\d{2,3}))?(KT|MPS)$")
    val match = tokens.firstNotNullOfOrNull { windRegex.matchEntire(it) }

    val varRegex = Regex("^(\\d{3})V(\\d{3})$")
    val varMatch = tokens.firstNotNullOfOrNull { varRegex.matchEntire(it) }

    if (match == null) {
      return WindData(
        directionDeg = null,
        isVariable = false,
        isCalm = true,
        speedKt = 0,
        speedMps = 0.0,
      )
    }

    val dirStr = match.groupValues[1]
    val speedVal = match.groupValues[2].toIntOrNull() ?: 0
    val gustVal = match.groupValues[4].takeIf { it.isNotEmpty() }?.toIntOrNull()
    val unit = match.groupValues[5]

    val isVariable = dirStr == "VRB"
    val dirDeg = if (isVariable) null else dirStr.toIntOrNull()
    val isCalm = !isVariable && dirDeg == 0 && speedVal == 0

    val speedMps: Double
    val speedKt: Int
    val gustMps: Double?
    val gustKt: Int?

    if (unit == "MPS") {
      speedMps = speedVal.toDouble()
      speedKt = (speedVal / KT_TO_MPS).roundToInt()
      gustMps = gustVal?.toDouble()
      gustKt = gustVal?.let { (it / KT_TO_MPS).roundToInt() }
    } else {
      speedKt = speedVal
      speedMps = speedVal * KT_TO_MPS
      gustKt = gustVal
      gustMps = gustVal?.let { it * KT_TO_MPS }
    }

    return WindData(
      directionDeg = dirDeg,
      isVariable = isVariable,
      isCalm = isCalm,
      variableFromDeg = varMatch?.groupValues?.get(1)?.toIntOrNull(),
      variableToDeg = varMatch?.groupValues?.get(2)?.toIntOrNull(),
      speedKt = speedKt,
      gustKt = gustKt,
      speedMps = speedMps,
      gustMps = gustMps,
    )
  }

  private fun parseVisibilityMeters(tokens: List<String>): Int? {
    // 4-digit visibility after wind token, excluding time/QNH/runway tokens
    val visRegex = Regex("^(\\d{4})$")
    val windIdx = tokens.indexOfFirst { Regex("^(\\d{3}|VRB)\\d{2,3}.*(KT|MPS)$").matches(it) }
    val searchStart = if (windIdx >= 0) windIdx + 1 else 0
    for (i in searchStart until tokens.size) {
      val token = tokens[i]
      if (token == "RMK") break
      if (visRegex.matches(token)) {
        return token.toIntOrNull()
      }
      // US SM visibility e.g. 10SM or 1/2SM
      val smMatch = Regex("^(\\d+)SM$").matchEntire(token)
      if (smMatch != null) {
        val miles = smMatch.groupValues[1].toIntOrNull() ?: continue
        return (miles * 1609.34).roundToInt().coerceAtMost(9999)
      }
    }
    return null
  }

  private fun parseRvr(tokens: List<String>): Map<String, Int> {
    val result = mutableMapOf<String, Int>()
    val rvrRegex = Regex("^R(\\d{2}[LRC]?)/[PM]?(\\d{4})[UDN]?$")
    for (token in tokens) {
      val m = rvrRegex.matchEntire(token) ?: continue
      val rwy = m.groupValues[1]
      val meters = m.groupValues[2].toIntOrNull() ?: continue
      result[rwy] = meters
    }
    return result
  }

  private fun parseWeatherPhenomena(
    tokens: List<String>,
    isCavok: Boolean,
    language: AppLanguage,
  ): String {
    if (isCavok) {
      return when (language) {
        AppLanguage.RU -> "Явлений нет (CAVOK)"
        AppLanguage.EN -> "No phenomena (CAVOK)"
        AppLanguage.TK -> "Hadysa ýok (CAVOK)"
      }
    }
    val noneText = when (language) {
      AppLanguage.RU -> "Явлений нет"
      AppLanguage.EN -> "No phenomena"
      AppLanguage.TK -> "Hadysa ýok"
    }
    val wxRegex = Regex("^([+-]|VC|RE)?(MI|PR|BC|DR|BL|SH|TS|FZ)?(DZ|RA|SN|SG|IC|PL|GR|GS|UP|BR|FG|FU|VA|DU|SA|HZ|PY|PO|SQ|FC|SS|DS)+$")
    val found = mutableListOf<String>()
    val rmkIdx = tokens.indexOf("RMK")
    val limit = if (rmkIdx >= 0) rmkIdx else tokens.size
    for (i in 0 until limit) {
      val token = tokens[i]
      if (token == "NSW") return noneText
      if (token.length in 2..9 && wxRegex.matches(token)) {
        if (token !in listOf("METAR", "SPECI", "NOSIG", "TEMPO", "BECMG", "CAVOK", "AUTO", "COR")) {
          found.add(describeWeatherToken(token, language))
        }
      }
    }
    return if (found.isEmpty()) noneText else found.joinToString(", ")
  }

  private fun describeWeatherToken(token: String, language: AppLanguage): String {
    var rest = token
    val prefix = when {
      rest.startsWith("+") -> {
        rest = rest.drop(1)
        when (language) {
          AppLanguage.RU -> "Сильный "
          AppLanguage.EN -> "Heavy "
          AppLanguage.TK -> "Güýçli "
        }
      }
      rest.startsWith("-") -> {
        rest = rest.drop(1)
        when (language) {
          AppLanguage.RU -> "Слабый "
          AppLanguage.EN -> "Light "
          AppLanguage.TK -> "Gowşak "
        }
      }
      rest.startsWith("VC") -> {
        rest = rest.drop(2)
        when (language) {
          AppLanguage.RU -> "В окрестностях: "
          AppLanguage.EN -> "In vicinity: "
          AppLanguage.TK -> "Töwerekde: "
        }
      }
      rest.startsWith("RE") -> {
        rest = rest.drop(2)
        when (language) {
          AppLanguage.RU -> "Недавний "
          AppLanguage.EN -> "Recent "
          AppLanguage.TK -> "Ýaňy-ýakynda "
        }
      }
      else -> ""
    }
    val desc = when {
      rest.startsWith("MI") -> {
        rest = rest.drop(2)
        when (language) { AppLanguage.RU -> "приземный "; AppLanguage.EN -> "shallow "; AppLanguage.TK -> "ýerüsti " }
      }
      rest.startsWith("PR") -> {
        rest = rest.drop(2)
        when (language) { AppLanguage.RU -> "частичный "; AppLanguage.EN -> "partial "; AppLanguage.TK -> "bölekleýin " }
      }
      rest.startsWith("BC") -> {
        rest = rest.drop(2)
        when (language) { AppLanguage.RU -> "клочьями "; AppLanguage.EN -> "patches "; AppLanguage.TK -> "bölek-bölek " }
      }
      rest.startsWith("DR") -> {
        rest = rest.drop(2)
        when (language) { AppLanguage.RU -> "поземок "; AppLanguage.EN -> "low drifting "; AppLanguage.TK -> "aşakdan syrýan " }
      }
      rest.startsWith("BL") -> {
        rest = rest.drop(2)
        when (language) {
          AppLanguage.RU -> "низовая метель/поднятие "
          AppLanguage.EN -> "blowing "
          AppLanguage.TK -> "syryndy/tüweleý "
        }
      }
      rest.startsWith("SH") -> {
        rest = rest.drop(2)
        when (language) {
          AppLanguage.RU -> "ливень "
          AppLanguage.EN -> "shower "
          AppLanguage.TK -> "çabga "
        }
      }
      rest.startsWith("TS") -> {
        rest = rest.drop(2)
        when (language) {
          AppLanguage.RU -> "гроза "
          AppLanguage.EN -> "thunderstorm "
          AppLanguage.TK -> "ýyldyrymly "
        }
      }
      rest.startsWith("FZ") -> {
        rest = rest.drop(2)
        when (language) {
          AppLanguage.RU -> "переохлажд. "
          AppLanguage.EN -> "freezing "
          AppLanguage.TK -> "doňýan "
        }
      }
      else -> ""
    }

    fun decodeSingle(code: String): String? = when (code) {
      "DZ" -> when (language) { AppLanguage.RU -> "морось"; AppLanguage.EN -> "drizzle"; AppLanguage.TK -> "çisňi" }
      "RA" -> when (language) { AppLanguage.RU -> "дождь"; AppLanguage.EN -> "rain"; AppLanguage.TK -> "ýagyş" }
      "SN" -> when (language) { AppLanguage.RU -> "снег"; AppLanguage.EN -> "snow"; AppLanguage.TK -> "gar" }
      "SG" -> when (language) { AppLanguage.RU -> "снежные зёрна"; AppLanguage.EN -> "snow grains"; AppLanguage.TK -> "gar dänejikleri" }
      "IC" -> when (language) { AppLanguage.RU -> "ледяные иглы"; AppLanguage.EN -> "ice crystals"; AppLanguage.TK -> "buz iňňeleri" }
      "PL" -> when (language) { AppLanguage.RU -> "ледяной дождь"; AppLanguage.EN -> "ice pellets"; AppLanguage.TK -> "buzly ýagyş" }
      "GR" -> when (language) { AppLanguage.RU -> "град"; AppLanguage.EN -> "hail"; AppLanguage.TK -> "doly" }
      "GS" -> when (language) { AppLanguage.RU -> "мелкий град"; AppLanguage.EN -> "small hail"; AppLanguage.TK -> "ownuk doly" }
      "UP" -> when (language) { AppLanguage.RU -> "неизвест. осадки"; AppLanguage.EN -> "unknown precip."; AppLanguage.TK -> "näbelli ygal" }
      "BR" -> when (language) { AppLanguage.RU -> "дымка"; AppLanguage.EN -> "mist"; AppLanguage.TK -> "ýeňil duman" }
      "FG" -> when (language) { AppLanguage.RU -> "туман"; AppLanguage.EN -> "fog"; AppLanguage.TK -> "duman" }
      "FU" -> when (language) { AppLanguage.RU -> "дым"; AppLanguage.EN -> "smoke"; AppLanguage.TK -> "tüsse" }
      "VA" -> when (language) { AppLanguage.RU -> "вулкан. пепел"; AppLanguage.EN -> "volcanic ash"; AppLanguage.TK -> "wulkan küli" }
      "DU" -> when (language) { AppLanguage.RU -> "пыль"; AppLanguage.EN -> "dust"; AppLanguage.TK -> "tozan" }
      "SA" -> when (language) { AppLanguage.RU -> "песок"; AppLanguage.EN -> "sand"; AppLanguage.TK -> "çäge" }
      "HZ" -> when (language) { AppLanguage.RU -> "мгла"; AppLanguage.EN -> "haze"; AppLanguage.TK -> "gury duman (tozan)" }
      "PY" -> when (language) { AppLanguage.RU -> "брызги"; AppLanguage.EN -> "spray"; AppLanguage.TK -> "syçrantgy" }
      "PO" -> when (language) { AppLanguage.RU -> "пыльные вихри"; AppLanguage.EN -> "dust whirls"; AppLanguage.TK -> "tozan tüweleýi" }
      "SQ" -> when (language) { AppLanguage.RU -> "шквал"; AppLanguage.EN -> "squall"; AppLanguage.TK -> "tupan" }
      "FC" -> when (language) { AppLanguage.RU -> "смерч"; AppLanguage.EN -> "funnel cloud"; AppLanguage.TK -> "tüweleý/smerç" }
      "SS" -> when (language) { AppLanguage.RU -> "песчаная буря"; AppLanguage.EN -> "sandstorm"; AppLanguage.TK -> "çäge harasady" }
      "DS" -> when (language) { AppLanguage.RU -> "пыльная буря"; AppLanguage.EN -> "duststorm"; AppLanguage.TK -> "tozan harasady" }
      else -> null
    }

    val parts = mutableListOf<String>()
    var idx = 0
    while (idx + 2 <= rest.length) {
      val decoded = decodeSingle(rest.substring(idx, idx + 2))
      if (decoded != null) {
        parts.add(decoded)
        idx += 2
      } else {
        break
      }
    }
    if (idx < rest.length) {
      parts.add(rest.substring(idx))
    }
    val joinWord = when (language) {
      AppLanguage.RU -> " и "
      AppLanguage.EN -> " and "
      AppLanguage.TK -> " we "
    }
    val main = if (parts.toSet() == setOfNotNull(decodeSingle("RA"), decodeSingle("SN"))) {
      when (language) {
        AppLanguage.RU -> "дождь со снегом"
        AppLanguage.EN -> "rain and snow"
        AppLanguage.TK -> "ýagyş we gar"
      }
    } else {
      parts.joinToString(joinWord)
    }
    val combined = "$prefix$desc$main".trim().replaceFirstChar { it.uppercaseChar() }
    return "$combined ($token)"
  }

  private fun parseClouds(tokens: List<String>, isCavok: Boolean): List<CloudLayer> {
    if (isCavok) return emptyList()
    val cloudRegex = Regex("^(FEW|SCT|BKN|OVC|VV)(\\d{3})(CB|TCU)?$")
    val layers = mutableListOf<CloudLayer>()
    val rmkIdx = tokens.indexOf("RMK")
    val limit = if (rmkIdx >= 0) rmkIdx else tokens.size
    for (i in 0 until limit) {
      val m = cloudRegex.matchEntire(tokens[i]) ?: continue
      val cover = m.groupValues[1]
      val fl = m.groupValues[2].toIntOrNull() ?: continue
      val baseFeet = fl * 100
      val baseMeters = (baseFeet * 0.3048).roundToInt()
      layers.add(CloudLayer(cover = cover, baseFeet = baseFeet, baseMeters = baseMeters, rawToken = tokens[i]))
    }
    return layers
  }

  private fun parseTempDewPoint(tokens: List<String>): Pair<Int?, Int?> {
    val tempRegex = Regex("^(M?\\d{2})/(M?\\d{2})$")
    val m = tokens.firstNotNullOfOrNull { tempRegex.matchEntire(it) } ?: return null to null
    val t = parseSignedTemp(m.groupValues[1])
    val dp = parseSignedTemp(m.groupValues[2])
    return t to dp
  }

  private fun parseSignedTemp(raw: String): Int? {
    return if (raw.startsWith("M")) {
      raw.drop(1).toIntOrNull()?.let { -it }
    } else {
      raw.toIntOrNull()
    }
  }

  private fun parseQnhHpa(tokens: List<String>): Int? {
    val qRegex = Regex("^Q(\\d{4})$")
    val qMatch = tokens.firstNotNullOfOrNull { qRegex.matchEntire(it) }
    if (qMatch != null) return qMatch.groupValues[1].toIntOrNull()

    val aRegex = Regex("^A(\\d{4})$")
    val aMatch = tokens.firstNotNullOfOrNull { aRegex.matchEntire(it) }
    if (aMatch != null) {
      val inHg = (aMatch.groupValues[1].toIntOrNull() ?: return null) / 100.0
      return (inHg / HPA_TO_INHG).roundToInt()
    }
    return null
  }

  private fun parseFrictionCoeff(tokens: List<String>): Double? {
    // ICAO runway state group e.g. R88/CLRD70 or R35/290065 -> last 2 digits 70 => 0.70
    val rStateRegex = Regex("^R\\d{2}[LRC]?/(?:CLRD|\\d{4})(\\d{2})$")
    val match = tokens.firstNotNullOfOrNull { rStateRegex.matchEntire(it) } ?: return null
    val code = match.groupValues[1].toIntOrNull() ?: return null
    return when {
      code in 10..90 -> code / 100.0
      code == 91 -> 0.25
      code == 92 -> 0.28
      code == 93 -> 0.33
      code == 94 -> 0.38
      code == 95 -> 0.45
      else -> null
    }
  }

  private fun computeQfeHpa(qnhHpa: Int, elevationMeters: Int): Int {
    // Barometric hypsometric approximation matching ICAO standard atmosphere
    val factor = (1.0 - 2.25577e-5 * elevationMeters).pow(5.25588)
    return (qnhHpa * factor).roundToInt()
  }

  private fun buildSpecialConditions(
    tokens: List<String>,
    wind: WindData,
    visibilityMeters: Int?,
    weatherPhenomena: String,
    language: AppLanguage,
  ): String {
    val flags = mutableListOf<String>()
    if ((wind.gustMps ?: 0.0) >= 12.0) {
      flags.add(
        when (language) {
          AppLanguage.RU -> "порывы ветра"
          AppLanguage.EN -> "wind gusts"
          AppLanguage.TK -> "şemal güýçlenmeleri"
        },
      )
    }
    if (visibilityMeters != null && visibilityMeters < 1500) {
      flags.add(
        when (language) {
          AppLanguage.RU -> "ограниченная видимость"
          AppLanguage.EN -> "low visibility"
          AppLanguage.TK -> "çäkli görüş"
        },
      )
    }
    if (tokens.any { it.contains("TS") }) {
      flags.add(
        when (language) {
          AppLanguage.RU -> "гроза"
          AppLanguage.EN -> "thunderstorm"
          AppLanguage.TK -> "ýyldyrymly ýagyş"
        },
      )
    }
    if (tokens.any { it.contains("WS") }) {
      flags.add(
        when (language) {
          AppLanguage.RU -> "сдвиг ветра"
          AppLanguage.EN -> "wind shear"
          AppLanguage.TK -> "şemal süýşmesi"
        },
      )
    }
    val hasNoWx = weatherPhenomena == "Явлений нет" ||
      weatherPhenomena == "No phenomena" ||
      weatherPhenomena == "Hadysa ýok" ||
      weatherPhenomena.contains("CAVOK")
    if (!hasNoWx && flags.isEmpty()) {
      flags.add(weatherPhenomena)
    }
    val none = when (language) {
      AppLanguage.RU -> "нет"
      AppLanguage.EN -> "none"
      AppLanguage.TK -> "ýok"
    }
    return if (flags.isEmpty()) none else flags.joinToString(", ")
  }

  fun currentLocalTimeString(utcOffsetHours: Int): String {
    val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
    cal.add(Calendar.HOUR_OF_DAY, utcOffsetHours)
    return "%02d:%02d".format(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
  }

  fun currentUtcTimeString(): String {
    val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
    return "%02d:%02dZ".format(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
  }
}
