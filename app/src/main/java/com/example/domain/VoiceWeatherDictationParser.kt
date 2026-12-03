package com.example.domain

import com.example.model.AppLanguage
import com.example.model.WindSpeedUnit
import java.util.Locale
import kotlin.math.roundToInt

enum class DictatedFieldKind {
  STATION,
  TIME,
  WIND,
  VISIBILITY,
  WEATHER,
  CLOUDS,
  TEMP_DEW,
  QNH,
}

data class DictatedFieldChange(
  val kind: DictatedFieldKind,
  val metarToken: String,
  val summaryRu: String,
  val summaryEn: String,
  val summaryTk: String,
) {
  fun localizedSummary(language: AppLanguage): String = when (language) {
    AppLanguage.RU -> summaryRu
    AppLanguage.EN -> summaryEn
    AppLanguage.TK -> summaryTk
  }
}

data class VoiceMetarDictationResult(
  val normalizedTranscript: String,
  val updatedMetar: String,
  val changes: List<DictatedFieldChange>,
  val hasAnyUpdate: Boolean,
)

/**
 * Parses spoken EN / RU / TK weather updates or spoken METAR phrases and merges them cleanly
 * onto the active station's METAR string for rapid table entry.
 */
object VoiceWeatherDictationParser {

  private const val WB_START = "(?<![\\p{L}\\p{N}_])"
  private const val WB_END = "(?![\\p{L}\\p{N}_])"

  private val numberWords = mapOf(
    // English
    "zero" to "0", "oh" to "0", "one" to "1", "two" to "2", "three" to "3", "tree" to "3",
    "four" to "4", "fower" to "4", "five" to "5", "fife" to "5", "six" to "6",
    "seven" to "7", "eight" to "8", "nine" to "9", "niner" to "9",
    "ten" to "10", "eleven" to "11", "twelve" to "12", "thirteen" to "13", "fourteen" to "14",
    "fifteen" to "15", "sixteen" to "16", "seventeen" to "17", "eighteen" to "18", "nineteen" to "19",
    "twenty" to "20", "thirty" to "30", "forty" to "40", "fifty" to "50",
    // Russian
    "ноль" to "0", "нуль" to "0", "один" to "1", "одна" to "1", "два" to "2", "две" to "2",
    "три" to "3", "четыре" to "4", "пять" to "5", "шесть" to "6", "семь" to "7",
    "восемь" to "8", "девять" to "9", "десять" to "10", "одиннадцать" to "11",
    "двенадцать" to "12", "тринадцать" to "13", "четырнадцать" to "14", "пятнадцать" to "15",
    "шестнадцать" to "16", "семнадцать" to "17", "восемнадцать" to "18", "девятнадцать" to "19",
    "двадцать" to "20", "тридцать" to "30", "сорок" to "40", "пятьдесят" to "50",
    // Turkmen
    "nol" to "0", "bir" to "1", "iki" to "2", "üç" to "3", "uc" to "3",
    "dört" to "4", "dort" to "4", "bäş" to "5", "bas" to "5", "alty" to "6",
    "ýedi" to "7", "yedi" to "7", "sekiz" to "8", "dokuz" to "9",
    "on" to "10", "ýigrimi" to "20", "yigrimi" to "20", "otuz" to "30", "kyrk" to "40", "elli" to "50",
  )

  fun parse(
    transcript: String,
    baseMetar: String,
    stationIcao: String,
    preferredWindUnit: WindSpeedUnit = WindSpeedUnit.KT,
  ): VoiceMetarDictationResult {
    val normalized = normalizeSpokenText(transcript)
    if (normalized.isBlank()) {
      return VoiceMetarDictationResult(
        normalizedTranscript = "",
        updatedMetar = baseMetar,
        changes = emptyList(),
        hasAnyUpdate = false,
      )
    }

    val changes = mutableListOf<DictatedFieldChange>()
    val cleanBase = baseMetar.trim().replace(Regex("\\s+"), " ")
    val baseTokens = cleanBase.split(" ").filter { it.isNotBlank() }.toMutableList()

    // Ensure valid METAR prefix + ICAO + Time skeleton if baseMetar is placeholder
    if (baseTokens.isEmpty() || baseTokens.first().equals("METAR", ignoreCase = true).not() &&
      baseTokens.first().equals("SPECI", ignoreCase = true).not()
    ) {
      baseTokens.add(0, "METAR")
    }
    if (baseTokens.none { Regex("^[A-Z]{4}$").matches(it) && it !in setOf("METAR", "SPECI", "CAVOK", "NOSIG") }) {
      baseTokens.add(1, stationIcao.uppercase())
    }
    if (baseTokens.none { Regex("^\\d{6}Z$").matches(it) }) {
      val fallbackTime = AviationWeatherParser.currentUtcTimeString().replace(":", "").removeSuffix("Z")
      baseTokens.add(2, "01${fallbackTime}Z")
    }

    // 1. Check direct spoken/typed METAR ICAO token
    val explicitStation = extractStationToken(normalized, stationIcao)
    if (explicitStation != null) {
      val idx = baseTokens.indexOfFirst {
        Regex("^[A-Z]{4}$").matches(it) && it !in setOf("METAR", "SPECI", "CAVOK", "NOSIG", "TEMPO", "BECMG")
      }
      if (idx >= 0) baseTokens[idx] = explicitStation else baseTokens.add(1, explicitStation)
      changes += DictatedFieldChange(
        kind = DictatedFieldKind.STATION,
        metarToken = explicitStation,
        summaryRu = "Станция $explicitStation",
        summaryEn = "Station $explicitStation",
        summaryTk = "Stansiýa $explicitStation",
      )
    }

    // 2. Check observation time (e.g. "time 1430", "время 14 30", "151430Z")
    val timeToken = extractTimeToken(normalized, baseTokens)
    if (timeToken != null) {
      val idx = baseTokens.indexOfFirst { Regex("^\\d{6}Z$").matches(it) }
      if (idx >= 0) baseTokens[idx] = timeToken else baseTokens.add(2, timeToken)
      changes += DictatedFieldChange(
        kind = DictatedFieldKind.TIME,
        metarToken = timeToken,
        summaryRu = "Время $timeToken",
        summaryEn = "Time $timeToken",
        summaryTk = "Wagt $timeToken",
      )
    }

    // 3. Wind extraction
    val windToken = extractWindToken(normalized, preferredWindUnit)
    if (windToken != null) {
      val windIdx = baseTokens.indexOfFirst { Regex("^(\\d{3}|VRB)\\d{2,3}(G\\d{2,3})?(KT|MPS)$").matches(it) }
      baseTokens.removeAll { Regex("^\\d{3}V\\d{3}$").matches(it) }
      if (windIdx >= 0) {
        baseTokens[windIdx] = windToken
      } else {
        val afterTimeIdx = baseTokens.indexOfFirst { Regex("^\\d{6}Z$").matches(it) }
        val insertAt = if (afterTimeIdx >= 0) afterTimeIdx + 1 else baseTokens.size
        baseTokens.add(insertAt.coerceAtMost(baseTokens.size), windToken)
      }
      changes += DictatedFieldChange(
        kind = DictatedFieldKind.WIND,
        metarToken = windToken,
        summaryRu = "Ветер $windToken",
        summaryEn = "Wind $windToken",
        summaryTk = "Şemal $windToken",
      )
    }

    // 4. Visibility / CAVOK extraction
    val visToken = extractVisibilityToken(normalized)
    if (visToken != null) {
      if (visToken == "CAVOK") {
        baseTokens.removeAll {
          it == "CAVOK" ||
            Regex("^\\d{4}$").matches(it) ||
            Regex("^\\d+SM$").matches(it) ||
            Regex("^(FEW|SCT|BKN|OVC|VV)\\d{3}.*$").matches(it) ||
            isWeatherPhenomenaToken(it)
        }
        insertAfterWind(baseTokens, "CAVOK")
      } else {
        baseTokens.removeAll { it == "CAVOK" || Regex("^\\d{4}$").matches(it) || Regex("^\\d+SM$").matches(it) }
        insertAfterWind(baseTokens, visToken)
      }
      changes += DictatedFieldChange(
        kind = DictatedFieldKind.VISIBILITY,
        metarToken = visToken,
        summaryRu = "Видимость $visToken",
        summaryEn = "Vis $visToken",
        summaryTk = "Görüş $visToken",
      )
    }

    // 5. Weather Phenomena extraction
    val wxTokens = extractWeatherTokens(normalized)
    if (wxTokens != null) {
      baseTokens.removeAll { isWeatherPhenomenaToken(it) }
      if (wxTokens.isNotEmpty()) {
        baseTokens.remove("CAVOK")
        insertBeforeCloudsOrTemp(baseTokens, wxTokens)
        val joined = wxTokens.joinToString(" ")
        changes += DictatedFieldChange(
          kind = DictatedFieldKind.WEATHER,
          metarToken = joined,
          summaryRu = "Явления $joined",
          summaryEn = "Wx $joined",
          summaryTk = "Hadysa $joined",
        )
      } else {
        changes += DictatedFieldChange(
          kind = DictatedFieldKind.WEATHER,
          metarToken = "NSW",
          summaryRu = "Без явлений",
          summaryEn = "No Sig Wx",
          summaryTk = "Hadysa ýok",
        )
      }
    }

    // 6. Clouds extraction
    val cloudTokens = extractCloudTokens(normalized)
    if (cloudTokens != null) {
      baseTokens.remove("CAVOK")
      baseTokens.removeAll {
        it in setOf("SKC", "CLR", "NSC", "NCD") ||
          Regex("^(FEW|SCT|BKN|OVC|VV)\\d{3}(CB|TCU)?$").matches(it)
      }
      insertBeforeTempOrQnh(baseTokens, cloudTokens)
      val joined = cloudTokens.joinToString(" ")
      changes += DictatedFieldChange(
        kind = DictatedFieldKind.CLOUDS,
        metarToken = joined,
        summaryRu = "Облака $joined",
        summaryEn = "Clouds $joined",
        summaryTk = "Bulut $joined",
      )
    }

    // 7. Temperature / Dewpoint extraction
    val tempToken = extractTempDewToken(normalized, baseTokens)
    if (tempToken != null) {
      val idx = baseTokens.indexOfFirst { Regex("^M?\\d{2}/M?\\d{2}$").matches(it) }
      if (idx >= 0) {
        baseTokens[idx] = tempToken
      } else {
        val qnhIdx = baseTokens.indexOfFirst { Regex("^[QA]\\d{4}$").matches(it) }
        if (qnhIdx >= 0) baseTokens.add(qnhIdx, tempToken) else baseTokens.add(tempToken)
      }
      changes += DictatedFieldChange(
        kind = DictatedFieldKind.TEMP_DEW,
        metarToken = tempToken,
        summaryRu = "T/DP $tempToken",
        summaryEn = "T/DP $tempToken",
        summaryTk = "T/DP $tempToken",
      )
    }

    // 8. QNH Pressure extraction
    val qnhToken = extractQnhToken(normalized)
    if (qnhToken != null) {
      val idx = baseTokens.indexOfFirst { Regex("^[QA]\\d{4}$").matches(it) }
      if (idx >= 0) {
        baseTokens[idx] = qnhToken
      } else {
        val nosigIdx = baseTokens.indexOfFirst { it in setOf("NOSIG", "TEMPO", "BECMG", "RMK") }
        if (nosigIdx >= 0) baseTokens.add(nosigIdx, qnhToken) else baseTokens.add(qnhToken)
      }
      changes += DictatedFieldChange(
        kind = DictatedFieldKind.QNH,
        metarToken = qnhToken,
        summaryRu = "Давление $qnhToken",
        summaryEn = "QNH $qnhToken",
        summaryTk = "Basyş $qnhToken",
      )
    }

    // Remove placeholder notice words if any were in baseMetar
    val cleanedTokens = baseTokens.filterNot {
      it.equals("нет", ignoreCase = true) ||
        it.equals("данных", ignoreCase = true) ||
        it.equals("(нет", ignoreCase = true) ||
        it.equals("данных)", ignoreCase = true)
    }

    return VoiceMetarDictationResult(
      normalizedTranscript = normalized,
      updatedMetar = cleanedTokens.joinToString(" "),
      changes = changes,
      hasAnyUpdate = changes.isNotEmpty(),
    )
  }

  internal fun normalizeSpokenText(raw: String): String {
    var text = raw.lowercase(Locale.US)
      .replace(',', '.')
      .replace(';', ' ')
      .replace("/", " / ")
      .replace(Regex("\\s+"), " ")
      .trim()

    // Collapse multi-digit spoken sequences e.g. "two zero" or "три пять ноль" when separated
    val tokens = text.split(" ").filter { it.isNotBlank() }.map { tok ->
      numberWords[tok] ?: tok
    }

    // Merge consecutive single-digit tokens like "3 5 0" -> "350", "1 0 1 6" -> "1016"
    // EXCEPT when separated by non-digit keywords or slash
    val merged = mutableListOf<String>()
    var digitBuffer = StringBuilder()
    for (tok in tokens) {
      if (tok.length == 1 && tok[0].isDigit()) {
        digitBuffer.append(tok)
      } else {
        if (digitBuffer.isNotEmpty()) {
          merged.add(digitBuffer.toString())
          digitBuffer = StringBuilder()
        }
        merged.add(tok)
      }
    }
    if (digitBuffer.isNotEmpty()) {
      merged.add(digitBuffer.toString())
    }
    text = merged.joinToString(" ").replace(" / ", "/")
    return text
  }

  private fun extractStationToken(text: String, currentIcao: String): String? {
    val upper = text.uppercase(Locale.US)
    val explicitMatch = Regex("$WB_START(?:STATION|AIRPORT|STANSIÝA|STANTSIYA|СТАНЦИЯ|АЭРОДРОМ)\\s+([A-Z]{4})$WB_END").find(upper)
    if (explicitMatch != null) {
      val code = explicitMatch.groupValues[1]
      if (code != currentIcao.uppercase(Locale.US)) return code
    }
    return null
  }

  private fun extractTimeToken(text: String, baseTokens: List<String>): String? {
    val upper = text.uppercase(Locale.US)
    Regex("$WB_START(\\d{6}Z)$WB_END").find(upper)?.let { return it.groupValues[1] }

    val timeKw = Regex("$WB_START(?:TIME|UTC|ZULU|ВРЕМЯ|WAGT)\\s+(\\d{4})$WB_END").find(upper)
    if (timeKw != null) {
      val hhmm = timeKw.groupValues[1]
      val hh = hhmm.substring(0, 2).toIntOrNull()
      val mm = hhmm.substring(2, 4).toIntOrNull()
      if (hh != null && mm != null && hh in 0..23 && mm in 0..59) {
        val existingDay = baseTokens.firstOrNull { Regex("^\\d{6}Z$").matches(it) }?.substring(0, 2) ?: "01"
        return "$existingDay${hhmm}Z"
      }
    }
    return null
  }

  private fun extractWindToken(text: String, preferredUnit: WindSpeedUnit): String? {
    val upper = text.uppercase(Locale.US)
    // Direct METAR token e.g. 35018G25KT or VRB05KT or 24008MPS
    Regex("$WB_START((?:\\d{3}|VRB)\\d{2,3}(?:G\\d{2,3})?(?:KT|MPS))$WB_END").find(upper)?.let {
      return it.groupValues[1]
    }

    if (Regex("$WB_START(CALM|ШТИЛЬ|ТИХО|ÜMSÜM|UMSUM|ŞEMAL ÝOK|SEMAL YOK)$WB_END").containsMatchIn(upper)) {
      return if (preferredUnit == WindSpeedUnit.MPS) "00000MPS" else "00000KT"
    }

    val suffix = if (Regex("(MPS|М/С|МЕТР\\S* В СЕК|METR/S)").containsMatchIn(upper)) {
      "MPS"
    } else if (Regex("(KT|KNOTS|KNOT|УЗЛ|УЗЕЛ|UZEL)").containsMatchIn(upper)) {
      "KT"
    } else if (preferredUnit == WindSpeedUnit.MPS) {
      "MPS"
    } else {
      "KT"
    }

    val isKph = Regex("(KPH|KM/H|КМ/Ч|KM/S)").containsMatchIn(upper)
    fun toTokenSpeed(raw: Int): Int = if (isKph) (raw / 1.852).roundToInt() else raw
    val resolvedSuffix = if (isKph) "KT" else suffix

    // Variable wind e.g. "variable 8" / "переменный 6"
    Regex("(?:VARIABLE|VRB|ПЕРЕМЕНН\\S*|ÜÝTGEÝÄN|UYTGEYAN)\\s+(?:AT\\s+|СКОРОСТ\\S*\\s+)?(\\d{1,3})(?:\\s*(?:G|GUST|GUSTS|GUSTING|ПОРЫВ\\S*|ÖWÜSGIN|OWUSGIN)\\s*(\\d{1,3}))?")
      .find(upper)?.let { m ->
        val spd = toTokenSpeed(m.groupValues[1].toInt()).coerceIn(1, 99)
        val gst = m.groupValues[2].toIntOrNull()?.let { "G%02d".format(toTokenSpeed(it).coerceIn(spd, 99)) }.orEmpty()
        return String.format(Locale.US, "VRB%02d%s%s", spd, gst, resolvedSuffix)
      }

    // Directional wind: "wind 350 degrees 18 gust 25", "ветер 350 18 порывы 25", "şemal 350 18"
    val windRegex = Regex(
      "(?:WIND|ВЕТЕР|ŞEMAL|SEMAL)\\s+(\\d{3})(?:\\s*(?:°|DEG|DEGREES|ГРАД\\S*|DEREJE))?\\s+(?:AT\\s+|SPEED\\s+|СКОРОСТ\\S*\\s+|TIZLIGI\\s+)?(\\d{1,3})(?:\\s*(?:KT|KNOTS?|MPS|М/С|КМ/Ч|KPH))?(?:\\s*(?:G|GUST|GUSTS|GUSTING|ПОРЫВ\\S*|ÖWÜSGIN|OWUSGIN)\\s*(\\d{1,3}))?",
    )
    windRegex.find(upper)?.let { m ->
      val rawDir = m.groupValues[1].toIntOrNull()?.coerceIn(0, 360) ?: 0
      val dir = if (rawDir == 0) 360 else rawDir
      val spd = toTokenSpeed(m.groupValues[2].toInt()).coerceIn(0, 99)
      val gst = m.groupValues[3].toIntOrNull()?.let { "G%02d".format(toTokenSpeed(it).coerceIn(spd, 99)) }.orEmpty()
      return String.format(Locale.US, "%03d%02d%s%s", dir, spd, gst, resolvedSuffix)
    }

    return null
  }

  private fun extractVisibilityToken(text: String): String? {
    val upper = text.uppercase(Locale.US)
    if (Regex("$WB_START(CAVOK|КАВОК|KAWOK|ЯСНО И ВИДИМОСТЬ)$WB_END").containsMatchIn(upper)) {
      return "CAVOK"
    }

    // Direct 10SM or 3SM
    Regex("$WB_START(\\d{1,2}SM)$WB_END").find(upper)?.let { return it.groupValues[1] }

    // Keyworded visibility in km or miles or meters
    val visMatch = Regex("$WB_START(?:VISIBILITY|VIS|ВИДИМОСТ\\S*|GÖRÜŞ|GORUS)\\s+(\\d+(?:\\.\\d+)?)\\s*(KM|КМ|KILOMETERS?|M|METERS?|METRES?|М|МЕТР\\S*|SM|MILES?|МИЛ\\S*)?$WB_END")
      .find(upper)
    if (visMatch != null) {
      val num = visMatch.groupValues[1].toDoubleOrNull() ?: return null
      val unit = visMatch.groupValues[2]
      return when {
        unit.contains("SM") || unit.contains("MILE") || unit.contains("МИЛ") ->
          "${num.roundToInt().coerceIn(1, 15)}SM"
        unit.contains("KM") || unit.contains("КМ") || unit.contains("KILO") || num <= 20.0 && unit.isBlank() && num < 50.0 -> {
          // If <= 20 without explicit meters, check if likely km (e.g. "visibility 8" -> wait: usually pilots say 8000 or 8 km; if <= 20 and unit blank treat >= 100 as meters else km*1000? Better: if < 50 and explicit km -> meters, else treat exact integer if >= 50)
          val meters = if (unit.contains("KM") || unit.contains("КМ") || unit.contains("KILO")) {
            (num * 1000.0).roundToInt()
          } else if (num < 50) {
            (num * 1000.0).roundToInt()
          } else {
            num.roundToInt()
          }
          if (meters >= 10000) "9999" else String.format(Locale.US, "%04d", meters.coerceIn(50, 9999))
        }
        else -> {
          val meters = num.roundToInt()
          if (meters >= 10000) "9999" else String.format(Locale.US, "%04d", meters.coerceIn(50, 9999))
        }
      }
    }
    return null
  }

  private fun extractWeatherTokens(text: String): List<String>? {
    val upper = text.uppercase(Locale.US)
    if (Regex("$WB_START(NO WEATHER|CLEAR WEATHER|NSW|БЕЗ ЯВЛЕНИ\\S*|БЕЗ ОСАДК\\S*|ÝAGYNSYZ|YAGYNSYZ)$WB_END").containsMatchIn(upper)) {
      return emptyList()
    }
    val found = linkedSetOf<String>()

    // Direct ICAO tokens
    Regex("$WB_START([+-]?(?:VC)?(?:MI|PR|BC|DR|BL|SH|TS|FZ)?(?:DZ|RA|SN|SG|IC|PL|GR|GS|BR|FG|FU|VA|DU|SA|HZ|PO|SQ|FC|SS|DS))$WB_END")
      .findAll(upper)
      .forEach { m ->
        val tok = m.groupValues[1]
        if (tok !in setOf("METAR", "SPECI", "CAVOK", "NOSIG")) {
          found += tok
        }
      }

    val intensity = when {
      Regex("$WB_START(HEAVY|СИЛЬН\\S*|GÜÝÇLI|GUYCHLI)$WB_END").containsMatchIn(upper) -> "+"
      Regex("$WB_START(LIGHT|СЛАБ\\S*|НЕБОЛЬШ\\S*|PES|AZ)$WB_END").containsMatchIn(upper) -> "-"
      else -> ""
    }

    if (Regex("$WB_START(THUNDERSTORM\\S*|ГРОЗ\\S*|ÝYLDYRYM\\S*|YILDIRIM)$WB_END").containsMatchIn(upper)) {
      val hasRain = Regex("$WB_START(RAIN|ДОЖД\\S*|ÝAGYŞ|YAGYS)$WB_END").containsMatchIn(upper)
      found += if (hasRain) "${intensity}TSRA" else "TS"
    } else if (Regex("$WB_START(RAIN|SHOWER\\S*|ДОЖД\\S*|ЛИВ\\S*|ÝAGYŞ|YAGYS)$WB_END").containsMatchIn(upper)) {
      val prefix = if (Regex("$WB_START(FREEZING|ПЕРЕОХЛАЖД\\S*|ГОЛОЛ\\S*|DOŇÝAN)$WB_END").containsMatchIn(upper)) "FZ" else ""
      found += "$intensity${prefix}RA"
    }
    if (Regex("$WB_START(SNOW|СНЕГ\\S*|GAR)$WB_END").containsMatchIn(upper)) {
      found += "${intensity}SN"
    }
    if (Regex("$WB_START(DRIZZLE|МОРОС\\S*|ÇISŇI|CISNI)$WB_END").containsMatchIn(upper)) {
      found += "${intensity}DZ"
    }
    if (Regex("$WB_START(HAIL|ГРАД\\S*|DOLY)$WB_END").containsMatchIn(upper)) {
      found += "GR"
    }
    if (Regex("$WB_START(FOG|ТУМАН\\S*|DUMAN)$WB_END").containsMatchIn(upper)) {
      found += "FG"
    }
    if (Regex("$WB_START(MIST|ДЫМК\\S*|ÜMEZ|UMEZ)$WB_END").containsMatchIn(upper)) {
      found += "BR"
    }
    if (Regex("$WB_START(HAZE|МГЛ\\S*|PYL|DUM)$WB_END").containsMatchIn(upper)) {
      found += "HZ"
    }
    if (Regex("$WB_START(DUST|ПЫЛ\\S*|TOZAN)$WB_END").containsMatchIn(upper)) {
      found += "DU"
    }
    if (Regex("$WB_START(SQUALL\\S*|ШКВАЛ\\S*|TÜWELEÝ)$WB_END").containsMatchIn(upper)) {
      found += "SQ"
    }

    return found.takeIf { it.isNotEmpty() }?.toList()
  }

  private fun extractCloudTokens(text: String): List<String>? {
    val upper = text.uppercase(Locale.US)
    if (Regex("$WB_START(SKY CLEAR|CLEAR SKY|SKC|CLR|NSC|БЕЗ ОБЛАЧ\\S*|ЯСНО|BULUTSYZ)$WB_END").containsMatchIn(upper)) {
      return listOf("NSC")
    }
    val layers = linkedSetOf<String>()
    // Direct tokens like BKN020, OVC012CB, FEW035
    Regex("$WB_START((?:FEW|SCT|BKN|OVC|VV)\\d{3}(?:CB|TCU)?)$WB_END").findAll(upper).forEach {
      layers += it.groupValues[1]
    }

    val coverPatterns = listOf(
      "(?:FEW|НЕЗНАЧИТ\\S*|МАЛООБЛ\\S*|AZ BULUT)" to "FEW",
      "(?:SCT|SCATTERED|РАЗБРОС\\S*|РАССЕЯН\\S*|DAGYNLY)" to "SCT",
      "(?:BKN|BROKEN|РАЗОРВ\\S*|ЗНАЧИТ\\S*|BÖLEKLEÝIN|BOLEKLEYIN)" to "BKN",
      "(?:OVC|OVERCAST|СПЛОШН\\S*|ПАСМУРН\\S*|TUTUŞ|TUTUS)" to "OVC",
    )
    val hasCb = Regex("$WB_START(CB|CUMULONIMBUS|КУЧЕВО-ДОЖД\\S*|ГРОЗОВ\\S* ОБЛ)$WB_END").containsMatchIn(upper)
    val hasTcu = Regex("$WB_START(TCU|TOWERING CUMULUS|МОЩН\\S* КУЧЕВ\\S*)$WB_END").containsMatchIn(upper)

    coverPatterns.forEach { (pattern, code) ->
      Regex("$pattern\\s+(?:AT\\s+|BASE\\s+|HEIGHT\\s+|ВЫСОТ\\S*\\s+)?(\\d{2,5})\\s*(FT|FEET|ФУТ\\S*|M|METERS?|METRES?|М|МЕТР\\S*)?")
        .findAll(upper)
        .forEach { m ->
          val rawNum = m.groupValues[1]
          val numVal = rawNum.toIntOrNull() ?: return@forEach
          val unit = m.groupValues[2]
          val flCode = when {
            rawNum.length == 3 && rawNum.startsWith("0") && unit.isBlank() -> rawNum
            unit.contains("M") || unit.contains("М") -> {
              ((numVal / 0.3048) / 100.0).roundToInt().coerceIn(1, 400).let { "%03d".format(it) }
            }
            numVal >= 400 -> (numVal / 100.0).roundToInt().coerceIn(1, 400).let { "%03d".format(it) }
            else -> "%03d".format(numVal.coerceIn(1, 400))
          }
          val suffix = when {
            hasCb -> "CB"
            hasTcu -> "TCU"
            else -> ""
          }
          layers += "$code$flCode$suffix"
        }
    }

    return layers.takeIf { it.isNotEmpty() }?.toList()
  }

  private fun extractTempDewToken(text: String, baseTokens: List<String>): String? {
    val upper = text.uppercase(Locale.US)
    // Direct M05/M10 or 22/14
    Regex("$WB_START(M?\\d{2}/M?\\d{2})$WB_END").find(upper)?.let { return it.groupValues[1] }

    val tempMatch = Regex("$WB_START(?:TEMPERATURE|TEMP|TEMPERATURA|ТЕМПЕРАТУР\\S*|ТЕМП\\.?|T\\s*=)\\s*(MINUS|МИНУС|M|-|PLUS|ПЛЮС|\\+)?\\s*(\\d{1,2})$WB_END")
      .find(upper)
    val dewMatch = Regex("$WB_START(?:DEW\\s*POINT|DEWPOINT|DEW|DP|ТОЧК\\S* РОСЫ|РОСА|ÇYGLYLYK|CYGLYLYK|ÇYG\\s*NOKAT)\\s*(MINUS|МИНУС|M|-|PLUS|ПЛЮС|\\+)?\\s*(\\d{1,2})$WB_END")
      .find(upper)

    if (tempMatch == null && dewMatch == null) return null

    val existingPair = baseTokens.firstOrNull { Regex("^M?\\d{2}/M?\\d{2}$").matches(it) }?.split("/")
    val existingT = existingPair?.getOrNull(0) ?: "15"
    val existingD = existingPair?.getOrNull(1) ?: "05"

    fun fmt(signRaw: String, valRaw: String): String {
      val neg = signRaw.contains("MINUS") || signRaw.contains("МИНУС") || signRaw == "M" || signRaw == "-"
      val v = valRaw.toIntOrNull()?.coerceIn(0, 60) ?: 0
      return if (neg && v > 0) "M%02d".format(v) else "%02d".format(v)
    }

    val newT = if (tempMatch != null) fmt(tempMatch.groupValues[1], tempMatch.groupValues[2]) else existingT
    val newD = if (dewMatch != null) fmt(dewMatch.groupValues[1], dewMatch.groupValues[2]) else existingD
    return "$newT/$newD"
  }

  private fun extractQnhToken(text: String): String? {
    val upper = text.uppercase(Locale.US)
    Regex("$WB_START([QA]\\d{4})$WB_END").find(upper)?.let { return it.groupValues[1] }

    // QNH 1016 or давление 1016 or basyş 1016 or altimeter 29.92
    val pMatch = Regex("$WB_START(?:QNH|QFE|PRESSURE|ALTIMETER|ALT|ДАВЛЕНИ\\S*|BASYŞ|BASYS|КЮЭНЭЙЧ)\\s+(\\d{3,4}(?:\\.\\d{1,2})?)$WB_END")
      .find(upper) ?: return null
    val raw = pMatch.groupValues[1]
    val num = raw.toDoubleOrNull() ?: return null
    return if (raw.contains(".") || num in 25.0..33.0) {
      val inHg100 = (num * 100.0).roundToInt().coerceIn(2500, 3300)
      "A%04d".format(inHg100)
    } else {
      val hpa = num.roundToInt().coerceIn(850, 1080)
      "Q%04d".format(hpa)
    }
  }

  private fun isWeatherPhenomenaToken(token: String): Boolean {
    return Regex("^[+-]?(VC)?(MI|PR|BC|DR|BL|SH|TS|FZ)?(DZ|RA|SN|SG|IC|PL|GR|GS|BR|FG|FU|VA|DU|SA|HZ|PO|SQ|FC|SS|DS)+$")
      .matches(token)
  }

  private fun insertAfterWind(tokens: MutableList<String>, tokenToInsert: String) {
    val windIdx = tokens.indexOfFirst { Regex("^(\\d{3}|VRB)\\d{2,3}(G\\d{2,3})?(KT|MPS)$").matches(it) }
    val varIdx = tokens.indexOfFirst { Regex("^\\d{3}V\\d{3}$").matches(it) }
    val timeIdx = tokens.indexOfFirst { Regex("^\\d{6}Z$").matches(it) }
    val insertAt = maxOf(windIdx, varIdx, timeIdx).let { if (it >= 0) it + 1 else tokens.size }
    tokens.add(insertAt.coerceAtMost(tokens.size), tokenToInsert)
  }

  private fun insertBeforeCloudsOrTemp(tokens: MutableList<String>, newTokens: List<String>) {
    val idx = tokens.indexOfFirst {
      Regex("^(FEW|SCT|BKN|OVC|VV)\\d{3}.*$").matches(it) ||
        it in setOf("NSC", "SKC", "CLR", "NCD") ||
        Regex("^M?\\d{2}/M?\\d{2}$").matches(it) ||
        Regex("^[QA]\\d{4}$").matches(it)
    }
    val target = if (idx >= 0) idx else tokens.size
    tokens.addAll(target, newTokens)
  }

  private fun insertBeforeTempOrQnh(tokens: MutableList<String>, newTokens: List<String>) {
    val idx = tokens.indexOfFirst {
      Regex("^M?\\d{2}/M?\\d{2}$").matches(it) ||
        Regex("^[QA]\\d{4}$").matches(it) ||
        it in setOf("NOSIG", "TEMPO", "BECMG", "RMK")
    }
    val target = if (idx >= 0) idx else tokens.size
    tokens.addAll(target, newTokens)
  }
}
