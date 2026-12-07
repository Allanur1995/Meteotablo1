package com.example.domain

import com.example.model.AppLanguage
import com.example.model.CloudAltitudeUnit
import com.example.model.DecodedTaf
import com.example.model.PressureUnit
import com.example.model.TafChangeType
import com.example.model.TafForecastPeriod
import com.example.model.VisibilityUnit
import com.example.model.WeatherAlertConfig
import com.example.model.WindSpeedUnit
import java.util.Locale
import kotlin.math.roundToInt

enum class TafTimelineSeverity {
  NORMAL,
  CHANGE,
  HAZARD,
  CRITICAL,
}

data class TafTimelineSlot(
  val startHourOffset: Int,
  val endHourOffset: Int,
  val startLabelUtc: String,
  val endLabelUtc: String,
  val badgeLabel: String,
  val changeType: TafChangeType,
  val severity: TafTimelineSeverity,
  val hazardTags: List<String>,
  val summaryText: String,
)

data class TafVisualTimeline(
  val totalHours: Int,
  val startHourUtc: Int,
  val slots: List<TafTimelineSlot>,
)

object TafParser {

  private const val KT_TO_MPS = 0.514444
  private const val KMH_TO_KT = 0.539957

  private val windTokenRegex = Regex("^(\\d{3}|VRB)(\\d{2,3})(G(\\d{2,3}))?(KT|MPS|KMH)$")
  private val visMetersRegex = Regex("^(\\d{4})$")
  private val visSmRegex = Regex("^([PM]?\\d+(?:/\\d+)?SM)$")
  private val cloudRegex = Regex("^(FEW|SCT|BKN|OVC|VV)(\\d{3}|///)(CB|TCU)?$")
  private val periodRangeRegex = Regex("^(\\d{2})(\\d{2})/(\\d{2})(\\d{2})$")
  private val fmTokenRegex = Regex("^FM(\\d{2})(\\d{2})(\\d{2})$")
  private val probTokenRegex = Regex("^PROB(30|40)$")
  private val issueTimeRegex = Regex("^\\d{6}Z$")

  private val phenomDictionaryRu = listOf(
    "+TSRA" to "Сильная гроза с дождём",
    "-TSRA" to "Слабая гроза с дождём",
    "TSRA" to "Гроза с дождём",
    "TSGR" to "Гроза с градом",
    "VCTS" to "Гроза в окрестности",
    "TS" to "Гроза",
    "+SHRA" to "Сильный ливневый дождь",
    "-SHRA" to "Слабый ливневый дождь",
    "SHRA" to "Ливневый дождь",
    "SHSN" to "Ливневый снег",
    "FZRA" to "Переохлаждённый дождь",
    "FZDZ" to "Переохлаждённая морось",
    "FZFG" to "Переохлаждённый туман",
    "+RA" to "Сильный дождь",
    "-RA" to "Слабый дождь",
    "RA" to "Дождь",
    "+SN" to "Сильный снег",
    "-SN" to "Слабый снег",
    "SN" to "Снег",
    "DZ" to "Морось",
    "FG" to "Туман",
    "BR" to "Дымка",
    "HZ" to "Мгла",
    "FU" to "Дым",
    "SQ" to "Шквал",
    "DS" to "Пыльная буря",
    "SS" to "Песчаная буря",
    "BLSN" to "Низовая метель",
    "NSW" to "Без особых явлений (NSW)",
  )

  private val phenomDictionaryEn = listOf(
    "+TSRA" to "Heavy thunderstorm with rain",
    "-TSRA" to "Light thunderstorm with rain",
    "TSRA" to "Thunderstorm with rain",
    "TSGR" to "Thunderstorm with hail",
    "VCTS" to "Thunderstorm in vicinity",
    "TS" to "Thunderstorm",
    "+SHRA" to "Heavy rain showers",
    "-SHRA" to "Light rain showers",
    "SHRA" to "Rain showers",
    "SHSN" to "Snow showers",
    "FZRA" to "Freezing rain",
    "FZDZ" to "Freezing drizzle",
    "FZFG" to "Freezing fog",
    "+RA" to "Heavy rain",
    "-RA" to "Light rain",
    "RA" to "Rain",
    "+SN" to "Heavy snow",
    "-SN" to "Light snow",
    "SN" to "Snow",
    "DZ" to "Drizzle",
    "FG" to "Fog",
    "BR" to "Mist",
    "HZ" to "Haze",
    "FU" to "Smoke",
    "SQ" to "Squall",
    "DS" to "Duststorm",
    "SS" to "Sandstorm",
    "BLSN" to "Blowing snow",
    "NSW" to "No significant weather (NSW)",
  )

  private val phenomDictionaryTk = listOf(
    "+TSRA" to "Ýagyşly güýçli ýyldyrym",
    "-TSRA" to "Ýagyşly gowşak ýyldyrym",
    "TSRA" to "Ýagyşly ýyldyrym",
    "TSGR" to "Doly bilen ýyldyrym",
    "VCTS" to "Töwerekde ýyldyrym",
    "TS" to "Ýyldyrymly tupan",
    "+SHRA" to "Güýçli çabga ýagyş",
    "-SHRA" to "Gowşak çabga ýagyş",
    "SHRA" to "Çabga ýagyş",
    "SHSN" to "Çabga gar",
    "FZRA" to "Doňýan ýagyş",
    "FZDZ" to "Doňýan çisňi",
    "FZFG" to "Doňýan duman",
    "+RA" to "Güýçli ýagyş",
    "-RA" to "Gowşak ýagyş",
    "RA" to "Ýagyş",
    "+SN" to "Güýçli gar",
    "-SN" to "Gowşak gar",
    "SN" to "Gar",
    "DZ" to "Çisňi",
    "FG" to "Duman",
    "BR" to "Ýeňil duman",
    "HZ" to "Gury duman (tozan)",
    "FU" to "Tüsse",
    "SQ" to "Tupan",
    "DS" to "Tozan harasady",
    "SS" to "Çäge harasady",
    "BLSN" to "Syryndy gar",
    "NSW" to "Möhim hadysa ýok (NSW)",
  )

  fun parse(
    rawTafInput: String,
    windUnit: WindSpeedUnit = WindSpeedUnit.KT,
    alertConfig: WeatherAlertConfig = WeatherAlertConfig(),
    pressureUnit: PressureUnit = PressureUnit.INHG,
    cloudAltitudeUnit: CloudAltitudeUnit? = null,
    visibilityUnit: VisibilityUnit? = null,
    language: AppLanguage = AppLanguage.RU,
  ): DecodedTaf {
    val resolvedCloudUnit = cloudAltitudeUnit ?: if (pressureUnit == PressureUnit.HPA) {
      CloudAltitudeUnit.METERS
    } else {
      CloudAltitudeUnit.FEET
    }
    val resolvedVisUnit = visibilityUnit ?: VisibilityUnit.METERS
    val clean = rawTafInput.trim().replace(Regex("\\s+"), " ").trimEnd('=')
    if (clean.isBlank() ||
      clean.contains("нет данных", ignoreCase = true) ||
      clean.equals("TAF", ignoreCase = true)
    ) {
      return DecodedTaf(
        stationIcao = "----",
        issuedUtc = "--:--Z",
        validityWindow = "--",
        isCancelled = false,
        isNil = true,
        periods = emptyList(),
        rawTaf = clean,
      )
    }

    val tokens = clean.split(" ").filter { it.isNotBlank() }.map { it.uppercase(Locale.US) }
    var cursor = 0
    if (tokens.getOrNull(cursor) == "TAF") cursor++
    if (tokens.getOrNull(cursor) in setOf("AMD", "COR", "RTD")) cursor++

    val stationIcao = tokens.getOrNull(cursor)
      ?.takeIf { Regex("^[A-Z]{4}$").matches(it) }
      ?.also { cursor++ }
      ?: "----"

    val rawIssueToken = tokens.getOrNull(cursor)
      ?.takeIf { issueTimeRegex.matches(it) }
      ?.also { cursor++ }
    val issuedUtc = rawIssueToken?.let { tok ->
      "${tok.substring(2, 4)}:${tok.substring(4, 6)}Z (${tok.substring(0, 2)})"
    } ?: "--:--Z"

    val rawValidityToken = tokens.getOrNull(cursor)
      ?.takeIf { periodRangeRegex.matches(it) }
      ?.also { cursor++ }
    val validityWindow = rawValidityToken?.let { formatValidityRange(it) } ?: "--"

    val bodyTokens = tokens.drop(cursor)
    val isCancelled = bodyTokens.any { it == "CNL" }
    val isNil = bodyTokens.isEmpty() || bodyTokens.any { it == "NIL" }
    if (isCancelled || isNil) {
      return DecodedTaf(
        stationIcao = stationIcao,
        issuedUtc = issuedUtc,
        validityWindow = validityWindow,
        isCancelled = isCancelled,
        isNil = isNil,
        periods = emptyList(),
        rawTaf = clean,
      )
    }

    val segments = splitForecastSegments(bodyTokens, validityWindow, language)
    val parsedPeriods = segments.map { seg ->
      parseSegment(seg, windUnit, alertConfig, resolvedCloudUnit, resolvedVisUnit, language)
    }

    return DecodedTaf(
      stationIcao = stationIcao,
      issuedUtc = issuedUtc,
      validityWindow = validityWindow,
      isCancelled = false,
      isNil = false,
      periods = parsedPeriods,
      rawTaf = clean,
    )
  }

  private data class RawSegment(
    val type: TafChangeType,
    val badgeLabel: String,
    val validityLabel: String,
    val tokens: List<String>,
    val rawSegment: String,
  )

  private fun splitForecastSegments(
    bodyTokens: List<String>,
    baseValidity: String,
    language: AppLanguage,
  ): List<RawSegment> {
    val segments = mutableListOf<RawSegment>()
    val currentTokens = mutableListOf<String>()
    var currentType = TafChangeType.BASE
    var currentBadge = "BASE"
    var currentValidity = baseValidity
    var currentPrefixTokens = emptyList<String>()

    fun flushCurrent() {
      if (currentTokens.isNotEmpty() || currentType == TafChangeType.BASE) {
        val raw = (currentPrefixTokens + currentTokens).joinToString(" ").trim()
        if (raw.isNotBlank()) {
          segments.add(
            RawSegment(
              type = currentType,
              badgeLabel = currentBadge,
              validityLabel = currentValidity,
              tokens = currentTokens.toList(),
              rawSegment = raw,
            ),
          )
        }
      }
    }

    var i = 0
    while (i < bodyTokens.size) {
      val tok = bodyTokens[i]
      when {
        probTokenRegex.matches(tok) -> {
          flushCurrent()
          currentTokens.clear()
          val probPct = probTokenRegex.matchEntire(tok)!!.groupValues[1]
          val nextTok = bodyTokens.getOrNull(i + 1)
          if (nextTok == "TEMPO" || nextTok == "BECMG") {
            val rangeTok = bodyTokens.getOrNull(i + 2)?.takeIf { periodRangeRegex.matches(it) }
            currentType = TafChangeType.PROB
            currentBadge = "PROB$probPct $nextTok"
            currentValidity = rangeTok?.let { formatValidityRange(it) } ?: baseValidity
            currentPrefixTokens = listOfNotNull(tok, nextTok, rangeTok)
            i += if (rangeTok != null) 3 else 2
          } else {
            val rangeTok = nextTok?.takeIf { periodRangeRegex.matches(it) }
            currentType = TafChangeType.PROB
            currentBadge = "PROB$probPct"
            currentValidity = rangeTok?.let { formatValidityRange(it) } ?: baseValidity
            currentPrefixTokens = listOfNotNull(tok, rangeTok)
            i += if (rangeTok != null) 2 else 1
          }
        }
        tok == "TEMPO" || tok == "BECMG" -> {
          flushCurrent()
          currentTokens.clear()
          val rangeTok = bodyTokens.getOrNull(i + 1)?.takeIf { periodRangeRegex.matches(it) }
          currentType = if (tok == "TEMPO") TafChangeType.TEMPO else TafChangeType.BECMG
          currentBadge = tok
          currentValidity = rangeTok?.let { formatValidityRange(it) } ?: baseValidity
          currentPrefixTokens = listOfNotNull(tok, rangeTok)
          i += if (rangeTok != null) 2 else 1
        }
        fmTokenRegex.matches(tok) -> {
          flushCurrent()
          currentTokens.clear()
          val m = fmTokenRegex.matchEntire(tok)!!
          currentType = TafChangeType.FM
          currentBadge = "FM"
          currentValidity = when (language) {
            AppLanguage.RU -> "с ${m.groupValues[1]} ${m.groupValues[2]}:${m.groupValues[3]}Z"
            AppLanguage.EN -> "from ${m.groupValues[1]} ${m.groupValues[2]}:${m.groupValues[3]}Z"
            AppLanguage.TK -> "${m.groupValues[1]} ${m.groupValues[2]}:${m.groupValues[3]}Z başlap"
          }
          currentPrefixTokens = listOf(tok)
          i++
        }
        else -> {
          currentTokens.add(tok)
          i++
        }
      }
    }
    flushCurrent()
    return segments
  }

  private fun parseSegment(
    seg: RawSegment,
    windUnit: WindSpeedUnit,
    alertConfig: WeatherAlertConfig,
    cloudAltitudeUnit: CloudAltitudeUnit,
    visibilityUnit: VisibilityUnit,
    language: AppLanguage,
  ): TafForecastPeriod {
    val tokens = seg.tokens
    var hazardous = false
    var parsedWindKt: Int? = null
    var parsedGustKt: Int? = null
    var parsedVisMeters: Int? = null
    var windAlert = false
    var visAlert = false

    val noChangeText = when (language) {
      AppLanguage.RU -> "Без изменений"
      AppLanguage.EN -> "No change"
      AppLanguage.TK -> "Üýtgewsiz"
    }
    val calmText = when (language) {
      AppLanguage.RU -> "Штиль"
      AppLanguage.EN -> "Calm"
      AppLanguage.TK -> "Asuda"
    }
    val windUnitLabel = windUnit.localizedLabel(language)
    val meterLabel = if (language == AppLanguage.RU) "м" else "m"
    val kmLabel = if (language == AppLanguage.RU) "км" else "km"

    // Wind
    val windMatch = tokens.firstNotNullOfOrNull { windTokenRegex.matchEntire(it) }
    val windSummary = if (windMatch != null) {
      val dir = windMatch.groupValues[1]
      val rawSpeed = windMatch.groupValues[2].toIntOrNull() ?: 0
      val rawGust = windMatch.groupValues[4].takeIf { it.isNotEmpty() }?.toIntOrNull()
      val srcUnit = windMatch.groupValues[5]

      val speedKt = toKnots(rawSpeed, srcUnit)
      val gustKt = rawGust?.let { toKnots(it, srcUnit) }
      parsedWindKt = speedKt
      parsedGustKt = gustKt
      val peakWindKt = gustKt ?: speedKt
      if (alertConfig.tableAlertsEnabled && peakWindKt >= alertConfig.tableWindAlertKt) {
        windAlert = true
        hazardous = true
      } else if (speedKt >= 22 || (gustKt != null && gustKt >= 25)) {
        hazardous = true
      }

      val dispSpeed = UnitConverter.formatWindSpeedValue(speedKt, windUnit)
      val dirLabel = when {
        dir == "VRB" -> "VRB"
        dir == "000" && rawSpeed == 0 -> calmText
        else -> "$dir°"
      }
      val gustWord = when (language) {
        AppLanguage.RU -> "порывы"
        AppLanguage.EN -> "gusts"
        AppLanguage.TK -> "güýçlenmeler"
      }
      val gustSuffix = gustKt?.let { gKt ->
        " ($gustWord ${UnitConverter.formatWindSpeedValue(gKt, windUnit)} $windUnitLabel)"
      }.orEmpty()
      if (dir == "000" && rawSpeed == 0) {
        calmText
      } else {
        "$dirLabel $dispSpeed $windUnitLabel$gustSuffix"
      }
    } else {
      noChangeText
    }

    // Visibility
    val isCavok = tokens.any { it == "CAVOK" }
    val visMetersTok = tokens.firstNotNullOfOrNull { visMetersRegex.matchEntire(it)?.groupValues?.get(1)?.toIntOrNull() }
    val visSmTok = tokens.firstNotNullOfOrNull { visSmRegex.matchEntire(it)?.groupValues?.get(1) }
    val visibilitySummary = when {
      isCavok -> {
        parsedVisMeters = 9999
        if (visibilityUnit == VisibilityUnit.METERS) "≥ 10 $kmLabel (CAVOK)" else "≥ 6 SM (CAVOK)"
      }
      visMetersTok != null && visMetersTok >= 9999 -> {
        parsedVisMeters = 9999
        if (visibilityUnit == VisibilityUnit.METERS) "≥ 10 $kmLabel (9999 $meterLabel)" else "≥ 6 SM (9999 $meterLabel)"
      }
      visMetersTok != null -> {
        parsedVisMeters = visMetersTok
        if (alertConfig.tableAlertsEnabled && visMetersTok <= alertConfig.tableVisibilityAlertMeters) {
          visAlert = true
          hazardous = true
        } else if (visMetersTok < 3000) {
          hazardous = true
        }
        val (visV, _) = UnitConverter.formatVisibility(visMetersTok, false, visibilityUnit)
        val unitOut = if (visibilityUnit == VisibilityUnit.METERS) meterLabel else if (visMetersTok >= 1609) "SM" else "ft"
        "$visV $unitOut"
      }
      visSmTok != null -> {
        val approxMeters = parseStatuteMilesToMeters(visSmTok)
        parsedVisMeters = approxMeters
        if (approxMeters != null && alertConfig.tableAlertsEnabled && approxMeters <= alertConfig.tableVisibilityAlertMeters) {
          visAlert = true
          hazardous = true
        }
        if (visibilityUnit == VisibilityUnit.METERS && approxMeters != null) {
          "$approxMeters $meterLabel ($visSmTok)"
        } else {
          visSmTok
        }
      }
      else -> noChangeText
    }

    // Clouds (independent CloudAltitudeUnit: meters vs feet)
    val cloudTokens = tokens.mapNotNull { tok ->
      val m = cloudRegex.matchEntire(tok) ?: return@mapNotNull null
      val cover = m.groupValues[1]
      val heightCode = m.groupValues[2]
      val cb = m.groupValues[3]
      val feet = heightCode.toIntOrNull()?.times(100)
      if (cover in setOf("BKN", "OVC", "VV") && feet != null && feet <= 1500) {
        hazardous = true
      }
      if (cb.isNotEmpty()) hazardous = true
      if (feet != null) {
        val heightLabel = if (cloudAltitudeUnit == CloudAltitudeUnit.METERS) {
          "${UnitConverter.feetToMeters(feet)} $meterLabel"
        } else {
          "$feet ft"
        }
        if (cb.isNotEmpty()) "$cover $heightLabel $cb" else "$cover $heightLabel"
      } else {
        "$cover $heightCode $cb".trim()
      }
    }
    val cloudsSummary = when {
      isCavok -> "CAVOK"
      cloudTokens.isNotEmpty() -> cloudTokens.joinToString(", ")
      tokens.any { it == "NSC" } -> when (language) {
        AppLanguage.RU -> "Без существенной облачности (NSC)"
        AppLanguage.EN -> "No significant cloud (NSC)"
        AppLanguage.TK -> "Möhim bulut ýok (NSC)"
      }
      tokens.any { it == "SKC" || it == "CLR" } -> {
        val code = tokens.first { it == "SKC" || it == "CLR" }
        when (language) {
          AppLanguage.RU -> "Ясно ($code)"
          AppLanguage.EN -> "Sky clear ($code)"
          AppLanguage.TK -> "Açyk asman ($code)"
        }
      }
      else -> noChangeText
    }

    // Phenomena
    val phenomList = tokens.mapNotNull { tok ->
      if (tok == "CAVOK" || tok == "NOSIG" || tok == "NSC" || tok == "SKC" || tok == "CLR") return@mapNotNull null
      if (windTokenRegex.matches(tok) || visMetersRegex.matches(tok) || visSmRegex.matches(tok) || cloudRegex.matches(tok)) {
        return@mapNotNull null
      }
      if (tok.startsWith("TX") || tok.startsWith("TN")) return@mapNotNull null
      val decoded = decodePhenomenon(tok, language) ?: return@mapNotNull null
      if (tok.contains("TS") || tok.contains("FZ") || tok.contains("SQ") || tok.contains("FG") || tok.startsWith("+")) {
        hazardous = true
      }
      decoded
    }
    val phenomenaSummary = when {
      phenomList.isNotEmpty() -> phenomList.joinToString(", ")
      isCavok -> when (language) {
        AppLanguage.RU -> "Без явлений"
        AppLanguage.EN -> "No phenomena"
        AppLanguage.TK -> "Hadysa ýok"
      }
      else -> when (language) {
        AppLanguage.RU -> "Без особых явлений"
        AppLanguage.EN -> "No significant weather"
        AppLanguage.TK -> "Möhim hadysa ýok"
      }
    }

    return TafForecastPeriod(
      type = seg.type,
      badgeLabel = seg.badgeLabel,
      validityLabel = seg.validityLabel,
      windSummary = windSummary,
      visibilitySummary = visibilitySummary,
      cloudsSummary = cloudsSummary,
      phenomenaSummary = phenomenaSummary,
      isHazardous = hazardous,
      rawSegment = seg.rawSegment,
      windSpeedKt = parsedWindKt,
      gustKt = parsedGustKt,
      visibilityMeters = parsedVisMeters,
      isWindAlert = windAlert,
      isVisibilityAlert = visAlert,
    )
  }

  private fun parseStatuteMilesToMeters(smToken: String): Int? {
    val clean = smToken.removeSuffix("SM").removePrefix("P").removePrefix("M")
    val miles = if (clean.contains("/")) {
      val parts = clean.split("/")
      val num = parts.getOrNull(0)?.toDoubleOrNull() ?: return null
      val den = parts.getOrNull(1)?.toDoubleOrNull()?.takeIf { it > 0 } ?: return null
      num / den
    } else {
      clean.toDoubleOrNull() ?: return null
    }
    return (miles * 1609.34).roundToInt().coerceAtMost(9999)
  }

  private fun decodePhenomenon(token: String, language: AppLanguage): String? {
    val dict = when (language) {
      AppLanguage.RU -> phenomDictionaryRu
      AppLanguage.EN -> phenomDictionaryEn
      AppLanguage.TK -> phenomDictionaryTk
    }
    for ((code, name) in dict) {
      if (token == code) return "$name ($code)"
    }
    if (Regex("^[+-]?(VC)?(MI|PR|BC|DR|BL|SH|TS|FZ)?(DZ|RA|SN|SG|IC|PL|GR|GS|UP|BR|FG|FU|VA|DU|SA|HZ|PY|PO|SQ|FC|SS|DS)+$").matches(token)) {
      return token
    }
    return null
  }

  private fun toKnots(value: Int, srcUnit: String): Int = when (srcUnit) {
    "MPS" -> (value / KT_TO_MPS).roundToInt()
    "KMH" -> (value * KMH_TO_KT).roundToInt()
    else -> value
  }

  private fun formatValidityRange(token: String): String {
    val m = periodRangeRegex.matchEntire(token) ?: return token
    val d1 = m.groupValues[1]
    val h1 = m.groupValues[2]
    val d2 = m.groupValues[3]
    val h2 = m.groupValues[4]
    return if (d1 == d2) {
      "$h1:00Z – $h2:00Z ($d1)"
    } else {
      "$d1 $h1:00Z – $d2 $h2:00Z"
    }
  }

  fun buildVisualTimeline(
    decodedTaf: DecodedTaf,
    alertConfig: WeatherAlertConfig = WeatherAlertConfig(),
  ): TafVisualTimeline {
    if (decodedTaf.isNil || decodedTaf.isCancelled || decodedTaf.periods.isEmpty()) {
      return TafVisualTimeline(totalHours = 24, startHourUtc = 0, slots = emptyList())
    }

    val cleanTokens = decodedTaf.rawTaf.uppercase(Locale.US).split(" ").filter { it.isNotBlank() }
    val globalValidToken = cleanTokens.firstOrNull { periodRangeRegex.matches(it) }
    val globalMatch = globalValidToken?.let { periodRangeRegex.matchEntire(it) }
    val startDay = globalMatch?.groupValues?.get(1)?.toIntOrNull() ?: 1
    val startHour = globalMatch?.groupValues?.get(2)?.toIntOrNull() ?: 0
    val endDay = globalMatch?.groupValues?.get(3)?.toIntOrNull() ?: startDay
    val endHour = globalMatch?.groupValues?.get(4)?.toIntOrNull() ?: (startHour + 24)
    val totalHours = (((endDay - startDay) * 24 + (endHour - startHour)).let {
      if (it <= 0) it + 24 * 30 else it
    }).coerceIn(6, 36)

    fun toHourOffset(day: Int, hour: Int): Int {
      var diff = (day - startDay) * 24 + (hour - startHour)
      if (diff < -12) diff += 24 * 30
      return diff.coerceIn(0, totalHours)
    }

    fun formatOffsetUtc(offset: Int): String = "%02dZ".format((startHour + offset) % 24)

    val rawSlots = mutableListOf<TafTimelineSlot>()
    decodedTaf.periods.forEachIndexed { idx, period ->
      val upperRaw = period.rawSegment.uppercase(Locale.US)
      val segRange = upperRaw.split(" ").firstNotNullOfOrNull { periodRangeRegex.matchEntire(it) }
      val fmRange = upperRaw.split(" ").firstNotNullOfOrNull { fmTokenRegex.matchEntire(it) }

      val (sOff, eOff) = when {
        period.type == TafChangeType.BASE -> 0 to totalHours
        fmRange != null -> {
          val d = fmRange.groupValues[1].toIntOrNull() ?: startDay
          val h = fmRange.groupValues[2].toIntOrNull() ?: startHour
          val startO = toHourOffset(d, h)
          val nextFm = decodedTaf.periods.drop(idx + 1).firstNotNullOfOrNull { p2 ->
            p2.rawSegment.uppercase(Locale.US).split(" ").firstNotNullOfOrNull { fmTokenRegex.matchEntire(it) }
          }
          val endO = if (nextFm != null) {
            val nd = nextFm.groupValues[1].toIntOrNull() ?: endDay
            val nh = nextFm.groupValues[2].toIntOrNull() ?: endHour
            toHourOffset(nd, nh).coerceAtLeast(startO + 1)
          } else {
            totalHours
          }
          startO to endO
        }
        segRange != null -> {
          val d1 = segRange.groupValues[1].toIntOrNull() ?: startDay
          val h1 = segRange.groupValues[2].toIntOrNull() ?: startHour
          val d2 = segRange.groupValues[3].toIntOrNull() ?: d1
          val h2 = segRange.groupValues[4].toIntOrNull() ?: h1
          val s = toHourOffset(d1, h1)
          val e = toHourOffset(d2, h2).coerceAtLeast((s + 1).coerceAtMost(totalHours))
          s to e
        }
        else -> {
          val s = (idx * 3).coerceAtMost(totalHours - 1)
          s to (s + 4).coerceAtMost(totalHours)
        }
      }

      val tags = buildList {
        if (upperRaw.contains("TS")) add("TS")
        if (upperRaw.contains("GR")) add("GR")
        if (upperRaw.contains("SQ")) add("SQ")
        if (upperRaw.contains("FZ")) add("FZ")
        if (upperRaw.contains("SN")) add("SN")
        if (upperRaw.contains("FG")) add("FG")
        if (upperRaw.contains("+RA") || upperRaw.contains("+SHRA")) add("+RA")
        if (period.isWindAlert || (period.gustKt ?: period.windSpeedKt ?: 0) >= alertConfig.tableWindAlertKt) add("WIND")
        if (period.isVisibilityAlert || (period.visibilityMeters != null && period.visibilityMeters <= alertConfig.tableVisibilityAlertMeters)) add("VIS")
      }.distinct()

      val severity = when {
        tags.any { it in setOf("TS", "GR", "SQ", "FZ") } ||
          (period.isWindAlert && period.isVisibilityAlert) -> TafTimelineSeverity.CRITICAL
        period.isHazardous || period.isWindAlert || period.isVisibilityAlert || tags.isNotEmpty() -> TafTimelineSeverity.HAZARD
        period.type != TafChangeType.BASE -> TafTimelineSeverity.CHANGE
        else -> TafTimelineSeverity.NORMAL
      }

      val summaryParts = listOfNotNull(
        period.windSummary.takeIf { it.isNotBlank() && !it.equals("Без изменений", true) && !it.equals("No change", true) && !it.equals("Üýtgewsiz", true) },
        period.visibilitySummary.takeIf { it.isNotBlank() && !it.equals("Без изменений", true) && !it.equals("No change", true) && !it.equals("Üýtgewsiz", true) },
        period.phenomenaSummary.takeIf {
          it.isNotBlank() &&
            !it.contains("Без особых", true) &&
            !it.contains("No significant", true) &&
            !it.contains("Möhim hadysa ýok", true) &&
            !it.contains("Без явлений", true) &&
            !it.contains("No phenomena", true) &&
            !it.contains("Hadysa ýok", true)
        },
      )

      rawSlots.add(
        TafTimelineSlot(
          startHourOffset = sOff,
          endHourOffset = eOff.coerceAtLeast(sOff + 1).coerceAtMost(totalHours),
          startLabelUtc = formatOffsetUtc(sOff),
          endLabelUtc = formatOffsetUtc(eOff),
          badgeLabel = period.badgeLabel,
          changeType = period.type,
          severity = severity,
          hazardTags = tags,
          summaryText = summaryParts.joinToString(" · ").ifBlank { period.cloudsSummary },
        ),
      )
    }

    return TafVisualTimeline(
      totalHours = totalHours,
      startHourUtc = startHour,
      slots = rawSlots,
    )
  }
}
