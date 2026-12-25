package com.example.domain

import com.example.data.AirportCatalog
import com.example.domain.LocalizationManager.pick
import com.example.model.AirportStation
import com.example.model.AppLanguage
import java.util.Locale
import kotlin.math.roundToInt

enum class DecodedTokenSeverity {
  NORMAL,
  CAUTION,
  HAZARD,
}

data class DecodedCodeItem(
  val rawCode: String,
  val category: String,
  val shortValue: String,
  val fullExplanation: String,
  val severity: DecodedTokenSeverity = DecodedTokenSeverity.NORMAL,
)

data class DecodedMessageResult(
  val messageType: String,
  val rawText: String,
  val plainSummaryParagraph: String,
  val items: List<DecodedCodeItem>,
)

object MetarTafDecoder {

  private const val KT_TO_MPS = 0.514444
  private const val KMH_TO_KT = 0.539957
  private const val FEET_TO_METERS = 0.3048

  private val windRegex = Regex("^(\\d{3}|VRB)(\\d{2,3})(G(\\d{2,3}))?(KT|MPS|KMH)$")
  private val varWindRegex = Regex("^(\\d{3})V(\\d{3})$")
  private val obsTimeRegex = Regex("^(\\d{2})(\\d{2})(\\d{2})Z$")
  private val tafPeriodRegex = Regex("^(\\d{2})(\\d{2})/(\\d{2})(\\d{2})$")
  private val fmRegex = Regex("^FM(\\d{2})(\\d{2})(\\d{2})$")
  private val probRegex = Regex("^PROB(30|40)$")
  private val visMetersRegex = Regex("^(\\d{4})(N|NE|E|SE|S|SW|W|NW|NDV)?$")
  private val visSmRegex = Regex("^([PM]?\\d+(?:/\\d+)?)SM$")
  private val rvrRegex = Regex("^R(\\d{2}[LRC]?)/([PM]?)(\\d{4})(?:V([PM]?)(\\d{4}))?([UDN]?)$")
  private val rwyStateRegex = Regex("^R(\\d{2}[LRC]?)/(CLRD|[\\d/]{4})(\\d{2}|//)$")
  private val rwyccTripletRegex = Regex("^([0-6])/([0-6])/([0-6])$")
  private val cloudRegex = Regex("^(FEW|SCT|BKN|OVC|VV)(\\d{3}|///)(CB|TCU)?$")
  private val tempDewRegex = Regex("^(M?\\d{2}|//)/(M?\\d{2}|//)$")
  private val tafTempRegex = Regex("^(TX|TN)(M?\\d{2})/(\\d{2})(\\d{2})Z$")
  private val qnhHpaRegex = Regex("^Q(\\d{4})$")
  private val altInHgRegex = Regex("^A(\\d{4})$")
  private val qfeRmkRegex = Regex("^QFE(\\d{3,4})(?:/(\\d{4}))?$")
  private val windShearAltRegex = Regex("^WS(\\d{3})/(\\d{3})(\\d{2,3})(G\\d{2,3})?(KT|MPS)$")
  private val wxRegex = Regex("^([+-]|VC)?((?:MI|PR|BC|DR|BL|SH|TS|FZ)?(?:DZ|RA|SN|SG|IC|PL|GR|GS|UP|BR|FG|FU|VA|DU|SA|HZ|PY|PO|SQ|FC|SS|DS|NSW))+$")
  private val recentWxRegex = Regex("^RE((?:MI|PR|BC|DR|BL|SH|TS|FZ)?(?:DZ|RA|SN|SG|IC|PL|GR|GS|UP|BR|FG|FU|VA|DU|SA|HZ|SQ|FC|SS|DS)+)$")

  fun decodeMetar(
    rawMetarInput: String,
    stationHint: AirportStation? = null,
    language: AppLanguage = AppLanguage.RU,
  ): DecodedMessageResult {
    return decodeTokens(
      rawInput = rawMetarInput,
      defaultType = "METAR",
      stationHint = stationHint,
      language = language,
    )
  }

  fun decodeTaf(
    rawTafInput: String,
    stationHint: AirportStation? = null,
    language: AppLanguage = AppLanguage.RU,
  ): DecodedMessageResult {
    return decodeTokens(
      rawInput = rawTafInput,
      defaultType = "TAF",
      stationHint = stationHint,
      language = language,
    )
  }

  fun formatPlainTextReport(
    rawMetar: String,
    rawTaf: String,
    stationHint: AirportStation? = null,
    language: AppLanguage = AppLanguage.RU,
  ): String {
    val metar = decodeMetar(rawMetar, stationHint, language)
    val taf = decodeTaf(rawTaf, stationHint, language)
    val metarHeader = pick(language, "═══ ОТКРЫТАЯ РАСШИФРОВКА METAR ═══", "═══ PLAIN-LANGUAGE METAR DECODER ═══", "═══ METAR AÇYK DEKODERLEME ═══")
    val tafHeader = pick(language, "═══ ОТКРЫТАЯ РАСШИФРОВКА TAF ═══", "═══ PLAIN-LANGUAGE TAF DECODER ═══", "═══ TAF AÇYK DEKODERLEME ═══")
    val codeLabel = pick(language, "Код:", "Code:", "Kod:")
    val summaryLabel = pick(language, "Сводка простым языком:", "Plain-language summary:", "Ýönekeý dilde gysgaça:")
    val forecastLabel = pick(language, "Прогноз простым языком:", "Plain-language forecast:", "Ýönekeý dilde çaklama:")
    return buildString {
      appendLine(metarHeader)
      appendLine("$codeLabel ${metar.rawText}")
      appendLine(summaryLabel)
      appendLine(metar.plainSummaryParagraph)
      appendLine()
      metar.items.forEach { item ->
        appendLine("• [${item.rawCode}] (${item.category}): ${item.fullExplanation}")
      }
      if (taf.rawText.isNotBlank() && !taf.rawText.contains("нет данных", ignoreCase = true)) {
        appendLine()
        appendLine(tafHeader)
        appendLine("$codeLabel ${taf.rawText}")
        appendLine(forecastLabel)
        appendLine(taf.plainSummaryParagraph)
        appendLine()
        taf.items.forEach { item ->
          appendLine("• [${item.rawCode}] (${item.category}): ${item.fullExplanation}")
        }
      }
    }.trim()
  }

  private fun decodeTokens(
    rawInput: String,
    defaultType: String,
    stationHint: AirportStation?,
    language: AppLanguage,
  ): DecodedMessageResult {
    val clean = rawInput.trim().replace(Regex("\\s+"), " ").trimEnd('=')
    if (clean.isBlank() || clean.contains("нет данных", ignoreCase = true)) {
      return DecodedMessageResult(
        messageType = defaultType,
        rawText = clean,
        plainSummaryParagraph = pick(
          language,
          "Данные $defaultType отсутствуют или не загружены.",
          "$defaultType data missing or not loaded yet.",
          "$defaultType maglumaty ýok ýa-da entek ýüklenmedi.",
        ),
        items = emptyList(),
      )
    }

    val tokens = clean.split(" ").filter { it.isNotBlank() }.map { it.uppercase(Locale.US) }
    val items = mutableListOf<DecodedCodeItem>()
    var inRemarks = false
    var icaoFound = false
    var detectedType = defaultType

    var i = 0
    while (i < tokens.size) {
      val token = tokens[i]

      if (token == "RMK") {
        inRemarks = true
        items.add(
          DecodedCodeItem(
            rawCode = token,
            category = pick(language, "Ремарки (RMK)", "Remarks (RMK)", "Bellikler (RMK)"),
            shortValue = pick(language, "Начало дополнительных замечаний", "Start of remarks section", "Goşmaça bellikleriň başy"),
            fullExplanation = pick(
              language,
              "RMK — разделитель, после которого следуют национальные и местные замечания (например QFE, порывы ветра, облачность).",
              "RMK — delimiter preceding national and local remarks (such as QFE, gusts, cloud layers).",
              "RMK — milli we ýerli goşmaça bellikleriň öňünden gelýän bölüji (mys. QFE, şemal güýçlenmeleri, bulutlylyk).",
            ),
          ),
        )
        i++
        continue
      }

      if (inRemarks) {
        items.add(decodeRemarkToken(token, language))
        i++
        continue
      }

      // Check compound WS Rxx / WS ALL RWY
      if (token == "WS" && i + 1 < tokens.size) {
        if (tokens[i + 1] == "ALL" && tokens.getOrNull(i + 2) == "RWY") {
          items.add(
            DecodedCodeItem(
              rawCode = "WS ALL RWY",
              category = pick(language, "Сдвиг ветра", "Wind Shear", "Şemal süýşmesi"),
              shortValue = pick(language, "Опасный сдвиг ветра на всех ВПП", "Severe wind shear on all runways", "Ähli UGZ-lerde howply şemal süýşmesi"),
              fullExplanation = pick(
                language,
                "WS ALL RWY — зафиксирован или прогнозируется опасный сдвиг ветра в приземном слое на всех взлётно-посадочных полосах.",
                "WS ALL RWY — hazardous low-level wind shear reported or forecast across all runways.",
                "WS ALL RWY — ähli uçuş-gonuş zolaklarynda howply pes gatlak şemal süýşmesi hasaba alyndy ýa-da çaklanylýar.",
              ),
              severity = DecodedTokenSeverity.HAZARD,
            ),
          )
          i += 3
          continue
        }
        val rwyTok = tokens[i + 1]
        if (Regex("^R\\d{2}[LRC]?$").matches(rwyTok)) {
          val rwyName = rwyTok.removePrefix("R")
          items.add(
            DecodedCodeItem(
              rawCode = "WS $rwyTok",
              category = pick(language, "Сдвиг ветра", "Wind Shear", "Şemal süýşmesi"),
              shortValue = pick(language, "Сдвиг ветра на ВПП $rwyName", "Wind shear on RWY $rwyName", "UGZ $rwyName boýunça şemal süýşmesi"),
              fullExplanation = pick(
                language,
                "WS $rwyTok — сдвиг ветра (резкое изменение направления или скорости ветра на траектории захода/взлёта) на ВПП $rwyName.",
                "WS $rwyTok — wind shear (abrupt wind direction/speed change on approach/departure path) on RWY $rwyName.",
                "WS $rwyTok — UGZ $rwyName gonuş/uçuş ýolunda şemal süýşmesi (tizligiň/ugruň birden üýtgemegi).",
              ),
              severity = DecodedTokenSeverity.HAZARD,
            ),
          )
          i += 2
          continue
        }
      }

      // Check AT / FM / TL time modifiers inside TREND
      if ((token == "AT" || token == "FM" || token == "TL") && Regex("^\\d{4}$").matches(tokens.getOrNull(i + 1).orEmpty())) {
        val hhmm = tokens[i + 1]
        val hh = hhmm.substring(0, 2)
        val mm = hhmm.substring(2, 4)
        val prefixDesc = when (token) {
          "AT" -> pick(language, "ровно в $hh:${mm}Z", "at $hh:${mm}Z", "takyk $hh:${mm}Z-da")
          "FM" -> pick(language, "начиная с $hh:${mm}Z", "from $hh:${mm}Z", "$hh:${mm}Z-dan başlap")
          else -> pick(language, "до $hh:${mm}Z", "until $hh:${mm}Z", "$hh:${mm}Z-a çenli")
        }
        items.add(
          DecodedCodeItem(
            rawCode = "$token $hhmm",
            category = pick(language, "Время изменения", "Change Time", "Üýtgeşme wagty"),
            shortValue = prefixDesc,
            fullExplanation = pick(
              language,
              "$token $hhmm — уточнение времени ожидаемого изменения погоды: $prefixDesc (время UTC).",
              "$token $hhmm — expected weather change timing: $prefixDesc (UTC).",
              "$token $hhmm — garaşylýan howa üýtgeşmesiniň wagty: $prefixDesc (UTC).",
            ),
          ),
        )
        i += 2
        continue
      }

      val item = when {
        token == "METAR" -> {
          detectedType = "METAR"
          DecodedCodeItem(
            rawCode = token,
            category = pick(language, "Тип сводки", "Report Type", "Maglumat görnüşi"),
            shortValue = pick(language, "Регулярная метеосводка аэродрома", "Routine aerodrome weather report", "Aerodromyň yzygiderli howa maglumaty"),
            fullExplanation = pick(
              language,
              "METAR — регулярная фактическая авиационная метеорологическая сводка, выпускаемая по расписанию (обычно каждые 30 или 60 минут).",
              "METAR — routine actual aviation weather report issued on schedule (typically every 30 or 60 minutes).",
              "METAR — meýilnama boýunça her 30 ýa-da 60 minutda çykarylýan hakyky awiasiýa howa maglumaty.",
            ),
          )
        }
        token == "SPECI" -> {
          detectedType = "SPECI"
          DecodedCodeItem(
            rawCode = token,
            category = pick(language, "Тип сводки", "Report Type", "Maglumat görnüşi"),
            shortValue = pick(language, "Специальная внеочередная сводка", "Special unscheduled report", "Nobatdan daşary ýörite maglumat"),
            fullExplanation = pick(
              language,
              "SPECI — специальная метеосводка, выпущенная вне расписания из-за существенного ухудшения или улучшения погоды.",
              "SPECI — special weather report issued off-schedule due to significant deterioration or improvement.",
              "SPECI — howa şertleriniň düýpli erbetleşmegi ýa-da gowulaşmagy sebäpli nobatdan daşary berilýän ýörite maglumat.",
            ),
            severity = DecodedTokenSeverity.CAUTION,
          )
        }
        token == "TAF" -> {
          detectedType = "TAF"
          DecodedCodeItem(
            rawCode = token,
            category = pick(language, "Тип прогноза", "Forecast Type", "Çaklama görnüşi"),
            shortValue = pick(language, "Прогноз погоды по аэродрому (TAF)", "Terminal Aerodrome Forecast (TAF)", "Aerodrom boýunça howa çaklamasy (TAF)"),
            fullExplanation = pick(
              language,
              "TAF (Terminal Aerodrome Forecast) — официальный авиационный прогноз погоды по аэродрому на период обычно от 9 до 30 часов.",
              "TAF (Terminal Aerodrome Forecast) — official aviation aerodrome forecast typically covering 9 to 30 hours.",
              "TAF (Terminal Aerodrome Forecast) — adatça 9–30 sagatlyk döwür üçin resmi aerodrom howa çaklamasy.",
            ),
          )
        }
        token == "AMD" -> DecodedCodeItem(
          rawCode = token,
          category = pick(language, "Статус выпуска", "Issue Status", "Çykaryş ýagdaýy"),
          shortValue = pick(language, "Скорректированный прогноз", "Amended forecast", "Düzedilen çaklama"),
          fullExplanation = pick(
            language,
            "AMD (Amended) — скорректированный (уточнённый) прогноз TAF, заменяющий предыдущий выпуск.",
            "AMD (Amended) — amended TAF forecast superseding the previous issuance.",
            "AMD (Amended) — öňki çykaryşyň ornuny tutýan düzedilen TAF çaklamasy.",
          ),
          severity = DecodedTokenSeverity.CAUTION,
        )
        token == "COR" -> DecodedCodeItem(
          rawCode = token,
          category = pick(language, "Статус выпуска", "Issue Status", "Çykaryş ýagdaýy"),
          shortValue = pick(language, "Исправленная сводка", "Corrected report", "Düzedilen maglumat"),
          fullExplanation = pick(
            language,
            "COR (Correction) — исправленная сводка/прогноз (устранена ошибка передачи или наблюдения).",
            "COR (Correction) — corrected report/forecast fixing an observation or transmission error.",
            "COR (Correction) — geçiriliş ýa-da gözegçilik ýalňyşlygy düzedilen maglumat/çaklama.",
          ),
        )
        token == "RTD" -> DecodedCodeItem(
          rawCode = token,
          category = pick(language, "Статус выпуска", "Issue Status", "Çykaryş ýagdaýy"),
          shortValue = pick(language, "Задержанная сводка (RTD)", "Retarded / delayed report (RTD)", "Gijikdirilen maglumat (RTD)"),
          fullExplanation = pick(
            language,
            "RTD (Retarded) — задержанная метеосводка, переданная позже установленного срока.",
            "RTD (Retarded) — delayed weather report transmitted after scheduled time.",
            "RTD (Retarded) — bellenen wagtdan giç geçirilen howa maglumaty.",
          ),
        )
        token == "AUTO" -> DecodedCodeItem(
          rawCode = token,
          category = pick(language, "Режим наблюдения", "Observation Mode", "Gözegçilik tertibi"),
          shortValue = pick(language, "Автоматическая метеостанция", "Automated weather station", "Awtomatik howa stansiýasy"),
          fullExplanation = pick(
            language,
            "AUTO — сводка сформирована полностью автоматической станцией без участия или коррекции метеоролога.",
            "AUTO — report generated fully automatically without human observer intervention.",
            "AUTO — meteorologyň gatnaşmagy bolmazdan doly awtomat stansiýa tarapyndan döredilen maglumat.",
          ),
        )
        token == "NIL" -> DecodedCodeItem(
          rawCode = token,
          category = pick(language, "Статус данных", "Data Status", "Maglumat ýagdaýy"),
          shortValue = pick(language, "Сводка отсутствует (NIL)", "Missing report (NIL)", "Maglumat ýok (NIL)"),
          fullExplanation = pick(language, "NIL — данные сводки или прогноза отсутствуют.", "NIL — weather report or forecast data is missing.", "NIL — howa maglumaty ýa-da çaklamasy ýok."),
          severity = DecodedTokenSeverity.CAUTION,
        )
        token == "CNL" -> DecodedCodeItem(
          rawCode = token,
          category = pick(language, "Статус прогноза", "Forecast Status", "Çaklama ýagdaýy"),
          shortValue = pick(language, "Прогноз отменён (CNL)", "Forecast cancelled (CNL)", "Çaklama ýatyryldy (CNL)"),
          fullExplanation = pick(
            language,
            "CNL (Cancelled) — ранее выпущенный прогноз TAF официально отменён.",
            "CNL (Cancelled) — previously issued TAF forecast has been officially cancelled.",
            "CNL (Cancelled) — öň çykarylan TAF çaklamasy resmi taýdan ýatyryldy.",
          ),
          severity = DecodedTokenSeverity.HAZARD,
        )
        !icaoFound && Regex("^[A-Z]{4}$").matches(token) && token !in setOf("CAVOK", "NOSIG", "TEMPO", "BECMG") -> {
          icaoFound = true
          val matched = stationHint?.takeIf { it.icao == token } ?: AirportCatalog.findKnown(token)
          val elevU = if (language == AppLanguage.RU) "м" else "m"
          val airportLabel = matched?.let {
            val cityStr = it.localizedCity(language)
            val elevWord = pick(language, "выс.", "elev.", "beýik.")
            "${it.name} ($cityStr, $elevWord ${it.elevationMeters} $elevU)"
          } ?: pick(language, "Индекс ИКАО $token", "ICAO code $token", "IKAO kody $token")
          DecodedCodeItem(
            rawCode = token,
            category = pick(language, "Аэродром (ICAO)", "Aerodrome (ICAO)", "Aerodrom (ICAO)"),
            shortValue = airportLabel,
            fullExplanation = if (matched != null) {
              val cityStr = matched.localizedCity(language)
              pick(
                language,
                "$token — четырёхбуквенный код ИКАО аэродрома: ${matched.name}, г. $cityStr, превышение ${matched.elevationMeters} м.",
                "$token — four-letter ICAO aerodrome identifier: ${matched.name}, $cityStr, elevation ${matched.elevationMeters} m.",
                "$token — aerodromyň dört harply IKAO kody: ${matched.name}, $cityStr, beýikligi ${matched.elevationMeters} m.",
              )
            } else {
              pick(
                language,
                "$token — четырёхбуквенный международный идентификатор ИКАО метеостанции/аэродрома.",
                "$token — four-letter international ICAO station/aerodrome identifier.",
                "$token — howa stansiýasynyň/aerodromyň dört harply halkara IKAO belgisi.",
              )
            },
          )
        }
        obsTimeRegex.matches(token) -> decodeObsTimeToken(token, language)
        tafPeriodRegex.matches(token) -> decodeTafPeriodToken(token, language)
        fmRegex.matches(token) -> decodeFmToken(token, language)
        probRegex.matches(token) -> decodeProbToken(token, language)
        token == "TEMPO" -> DecodedCodeItem(
          rawCode = token,
          category = pick(language, "Группа изменений", "Change Group", "Üýtgeşme topary"),
          shortValue = pick(language, "Временные колебания погоды", "Temporary weather fluctuations", "Wagtlaýyn howa üýtgemeleri"),
          fullExplanation = pick(
            language,
            "TEMPO — ожидаются временные флуктуации метеоусловий продолжительностью каждый раз менее 1 часа (и суммарно менее половины периода).",
            "TEMPO — temporary weather fluctuations lasting less than 1 hour at a time and covering less than half of the period.",
            "TEMPO — her gezek 1 sagatdan az dowam edýän wagtlaýyn howa üýtgemeleri garaşylýar.",
          ),
          severity = DecodedTokenSeverity.CAUTION,
        )
        token == "BECMG" -> DecodedCodeItem(
          rawCode = token,
          category = pick(language, "Группа изменений", "Change Group", "Üýtgeşme topary"),
          shortValue = pick(language, "Постепенный устойчивый переход", "Gradual steady change", "Ýuwaş-ýuwaş durnukly geçiş"),
          fullExplanation = pick(
            language,
            "BECMG (Becoming) — регулярное или нерегулярное постепенное изменение метеоусловий, которые после указанного окна станут постоянными.",
            "BECMG (Becoming) — gradual transition to new weather conditions that become permanent after the period.",
            "BECMG (Becoming) — görkezilen döwürden soň hemişelik boljak täze howa şertlerine kem-kemden geçmek.",
          ),
          severity = DecodedTokenSeverity.CAUTION,
        )
        token == "NOSIG" -> DecodedCodeItem(
          rawCode = token,
          category = pick(language, "Тренд (TREND)", "Trend (TREND)", "Trend (TREND)"),
          shortValue = pick(language, "Без существенных изменений", "No significant change", "Düýpli üýtgeşme ýok"),
          fullExplanation = pick(
            language,
            "NOSIG (No Significant Change) — существенных изменений погоды в ближайшие 2 часа после времени наблюдения не ожидается.",
            "NOSIG (No Significant Change) — no significant change expected during the next 2 hours.",
            "NOSIG (No Significant Change) — indiki 2 sagadyň dowamynda howada düýpli üýtgeşme garaşylmaýar.",
          ),
        )
        windRegex.matches(token) -> decodeWindToken(token, language)
        varWindRegex.matches(token) -> decodeVariableWindToken(token, language)
        windShearAltRegex.matches(token) -> decodeWindShearAltToken(token, language)
        token == "CAVOK" -> DecodedCodeItem(
          rawCode = token,
          category = pick(language, "Видимость и облака", "Visibility & Clouds", "Görüş we bulutlar"),
          shortValue = pick(
            language,
            "Видимость ≥ 10 км, нет значимых облаков и явлений",
            "Visibility ≥ 10 km, no significant clouds or weather",
            "Görüş ≥ 10 km, möhim bulut we hadysa ýok",
          ),
          fullExplanation = pick(
            language,
            "CAVOK (Ceiling And Visibility OK): видимость 10 км и более, отсутствуют облака ниже 1500 м (5000 ft) и кучево-дождевые (CB/TCU), нет опасных явлений погоды.",
            "CAVOK (Ceiling And Visibility OK): visibility ≥ 10 km, no cloud below 1500 m (5000 ft), no CB/TCU, and no significant weather.",
            "CAVOK (Ceiling And Visibility OK): görüş ≥ 10 km, 1500 m (5000 ft) aşakda bulut ýok, CB/TCU we howply hadysa ýok.",
          ),
        )
        visMetersRegex.matches(token) -> decodeVisibilityMetersToken(token, language)
        visSmRegex.matches(token) -> decodeVisibilitySmToken(token, language)
        rvrRegex.matches(token) -> decodeRvrToken(token, language)
        rwyStateRegex.matches(token) -> decodeRunwayStateToken(token, language)
        rwyccTripletRegex.matches(token) -> decodeRwyccTripletToken(token, language)
        token == "SNOCLO" -> DecodedCodeItem(
          rawCode = token,
          category = pick(language, "Состояние ВПП", "Runway State", "UGZ ýagdaýy"),
          shortValue = pick(language, "Аэродром закрыт из-за снега", "Aerodrome closed due to snow", "Gar sebäpli aerodrom ýapyk"),
          fullExplanation = pick(
            language,
            "SNOCLO (Snow Closed) — аэродром закрыт для взлётов и посадок вследствие сильного снежного загрязнения или расчистки ВПП.",
            "SNOCLO (Snow Closed) — aerodrome closed for operations due to heavy snow contamination or clearing.",
            "SNOCLO (Snow Closed) — güýçli gar basmagy ýa-da zolagy arassalamak sebäpli aerodrom uçuş-gonuş üçin ýapyk.",
          ),
          severity = DecodedTokenSeverity.HAZARD,
        )
        cloudRegex.matches(token) -> decodeCloudToken(token, language)
        token in setOf("NSC", "SKC", "CLR", "NCD") -> decodeSkyClearToken(token, language)
        tempDewRegex.matches(token) -> decodeTempDewToken(token, language)
        tafTempRegex.matches(token) -> decodeTafTempToken(token, language)
        qnhHpaRegex.matches(token) -> decodeQnhToken(token, language)
        altInHgRegex.matches(token) -> decodeAltInHgToken(token, language)
        token == "NSW" -> DecodedCodeItem(
          rawCode = token,
          category = pick(language, "Явления погоды", "Weather Phenomena", "Howa hadysalary"),
          shortValue = pick(language, "Окончание особых явлений погоды", "Cessation of significant weather", "Möhim howa hadysalarynyň bes edilmegi"),
          fullExplanation = pick(
            language,
            "NSW (No Significant Weather) — прекращение ранее наблюдавшихся или прогнозировавшихся особых явлений погоды.",
            "NSW (No Significant Weather) — cessation of previously reported or forecast weather phenomena.",
            "NSW (No Significant Weather) — öň synlanan ýa-da çaklanylan aýratyn howa hadysalarynyň durmagy.",
          ),
        )
        recentWxRegex.matches(token) -> decodeRecentWeatherToken(token, language)
        wxRegex.matches(token) -> decodeWeatherPhenomenaToken(token, language)
        else -> DecodedCodeItem(
          rawCode = token,
          category = pick(language, "Доп. группа", "Extra Group", "Goşmaça topar"),
          shortValue = token,
          fullExplanation = pick(
            language,
            "$token — специальная/дополнительная группа сводки (нестандартный или региональный код).",
            "$token — special/supplemental report group (non-standard or regional code).",
            "$token — ýörite ýa-da sebit goşmaça maglumat topary.",
          ),
        )
      }
      items.add(item)
      i++
    }

    val summary = buildPlainSummaryParagraph(detectedType, items, language)
    return DecodedMessageResult(
      messageType = detectedType,
      rawText = clean,
      plainSummaryParagraph = summary,
      items = items,
    )
  }

  private fun decodeObsTimeToken(token: String, language: AppLanguage): DecodedCodeItem {
    val m = obsTimeRegex.matchEntire(token)!!
    val day = m.groupValues[1]
    val hh = m.groupValues[2]
    val mm = m.groupValues[3]
    return DecodedCodeItem(
      rawCode = token,
      category = pick(language, "Дата и время (UTC)", "Date & Time (UTC)", "Sene we wagt (UTC)"),
      shortValue = pick(language, "$day-е число, $hh:$mm UTC", "Day $day, $hh:$mm UTC", "Aýyň $day-i, $hh:$mm UTC"),
      fullExplanation = pick(
        language,
        "$token — время наблюдения/выпуска: $day-й день текущего месяца в $hh часов $mm минут по всемирному координированному времени (UTC / Zulu).",
        "$token — observation/issue time: day $day of the month at $hh:$mm Coordinated Universal Time (UTC / Zulu).",
        "$token — gözegçilik/çykaryş wagty: aýyň $day-nji güni, Bütindünýä utgaşdyrylan wagt boýunça $hh:$mm (UTC / Zulu).",
      ),
    )
  }

  private fun decodeTafPeriodToken(token: String, language: AppLanguage): DecodedCodeItem {
    val m = tafPeriodRegex.matchEntire(token)!!
    val d1 = m.groupValues[1]
    val h1 = m.groupValues[2]
    val d2 = m.groupValues[3]
    val h2 = m.groupValues[4]
    val short = pick(
      language,
      "с $d1-го $h1:00Z до $d2-го $h2:00Z",
      "$d1 $h1:00Z to $d2 $h2:00Z",
      "$d1 ($h1:00Z) – $d2 ($h2:00Z)",
    )
    return DecodedCodeItem(
      rawCode = token,
      category = pick(language, "Период действия", "Validity Period", "Güýç möhleti"),
      shortValue = short,
      fullExplanation = pick(
        language,
        "$token — временной интервал прогноза: с $h1:00 UTC $d1-го числа по $h2:00 UTC $d2-го числа.",
        "$token — forecast validity window: from $h1:00 UTC on day $d1 until $h2:00 UTC on day $d2.",
        "$token — çaklamanyň güýç möhleti: aýyň $d1-inden $h1:00 UTC-dan $d2-sine $h2:00 UTC-a çenli.",
      ),
    )
  }

  private fun decodeFmToken(token: String, language: AppLanguage): DecodedCodeItem {
    val m = fmRegex.matchEntire(token)!!
    val day = m.groupValues[1]
    val hh = m.groupValues[2]
    val mm = m.groupValues[3]
    return DecodedCodeItem(
      rawCode = token,
      category = pick(language, "Смена с времени (FM)", "From Time (FM)", "Wagtdan başlap (FM)"),
      shortValue = pick(language, "С $day-го $hh:${mm}Z", "From $day $hh:${mm}Z", "$day-i $hh:${mm}Z-dan başlap"),
      fullExplanation = pick(
        language,
        "$token (From) — быстрое и постоянное изменение всех погодных параметров начиная с $hh:$mm UTC $day-го числа.",
        "$token (From) — rapid permanent change of all weather parameters beginning at $hh:$mm UTC on day $day.",
        "$token (From) — aýyň $day-inden $hh:$mm UTC-dan başlap ähli howa görkezijileriniň çalt we hemişelik üýtgemegi.",
      ),
      severity = DecodedTokenSeverity.CAUTION,
    )
  }

  private fun decodeProbToken(token: String, language: AppLanguage): DecodedCodeItem {
    val pct = probRegex.matchEntire(token)!!.groupValues[1]
    return DecodedCodeItem(
      rawCode = token,
      category = pick(language, "Вероятность", "Probability", "Ähtimallyk"),
      shortValue = pick(language, "Вероятность $pct%", "Probability $pct%", "Ähtimallyk $pct%"),
      fullExplanation = pick(
        language,
        "$token — прогнозируемое изменение погоды ожидается с вероятностью $pct%.",
        "$token — forecast weather change expected with $pct% probability.",
        "$token — çaklanylýan howa üýtgeşmesi $pct% ähtimallyk bilen garaşylýar.",
      ),
      severity = DecodedTokenSeverity.CAUTION,
    )
  }

  private fun decodeWindToken(token: String, language: AppLanguage): DecodedCodeItem {
    val m = windRegex.matchEntire(token)!!
    val dir = m.groupValues[1]
    val spd = m.groupValues[2].toIntOrNull() ?: 0
    val gust = m.groupValues[4].takeIf { it.isNotEmpty() }?.toIntOrNull()
    val unit = m.groupValues[5]

    val speedKt = toKnots(spd, unit)
    val speedMps = (speedKt * KT_TO_MPS).roundToInt()
    val gustKt = gust?.let { toKnots(it, unit) }
    val gustMps = gustKt?.let { (it * KT_TO_MPS).roundToInt() }

    val mpsU = if (language == AppLanguage.RU) "м/с" else "m/s"
    if (dir == "000" && spd == 0) {
      return DecodedCodeItem(
        rawCode = token,
        category = pick(language, "Приземный ветер", "Surface Wind", "Ýerüsti şemal"),
        shortValue = pick(language, "Штиль (0 узлов / 0 м/с)", "Calm (0 kt / 0 m/s)", "Asuda (0 kt / 0 m/s)"),
        fullExplanation = pick(
          language,
          "$token — полный штиль у земли (направление не определяется, скорость 0).",
          "$token — calm surface wind (no direction, speed 0).",
          "$token — ýer üstünde doly asudalyk (ugry kesgitlenilmeýär, tizligi 0).",
        ),
      )
    }

    val dirLabel = if (dir == "VRB") {
      pick(language, "переменный по направлению (VRB)", "variable in direction (VRB)", "ugry üýtgeýän (VRB)")
    } else {
      val sector = compassSectorName(dir.toIntOrNull() ?: 0, language)
      pick(language, "из направления $dir° ($sector)", "from $dir° ($sector)", "$dir° ugrundan ($sector)")
    }
    val ktWord = pick(language, "узлов", "kt", "kt")
    val spdLabel = "$speedKt $ktWord ($speedMps $mpsU)"
    val gustText = if (gustKt != null) {
      pick(
        language,
        ", порывы до $gustKt узлов ($gustMps м/с)",
        ", gusts up to $gustKt kt ($gustMps m/s)",
        ", $gustKt kt ($gustMps m/s) çenli güýçlenmeler",
      )
    } else {
      ""
    }
    val severity = when {
      (gustKt ?: speedKt) >= 25 || speedKt >= 20 -> DecodedTokenSeverity.HAZARD
      (gustKt ?: speedKt) >= 15 -> DecodedTokenSeverity.CAUTION
      else -> DecodedTokenSeverity.NORMAL
    }
    return DecodedCodeItem(
      rawCode = token,
      category = pick(language, "Приземный ветер", "Surface Wind", "Ýerüsti şemal"),
      shortValue = "${if (dir == "VRB") "VRB" else "$dir°"} · $spdLabel${gustKt?.let { ", G$it kt" } ?: ""}",
      fullExplanation = pick(
        language,
        "$token — ветер $dirLabel, средняя скорость $spdLabel$gustText (исходно в $unit).",
        "$token — wind $dirLabel, mean speed $spdLabel$gustText (reported in $unit).",
        "$token — şemal $dirLabel, ortaça tizligi $spdLabel$gustText (asyl birligi $unit).",
      ),
      severity = severity,
    )
  }

  private fun decodeVariableWindToken(token: String, language: AppLanguage): DecodedCodeItem {
    val m = varWindRegex.matchEntire(token)!!
    val from = m.groupValues[1]
    val to = m.groupValues[2]
    return DecodedCodeItem(
      rawCode = token,
      category = pick(language, "Сектор ветра", "Wind Sector", "Şemal sektory"),
      shortValue = pick(language, "Меняется от $from° до $to°", "Varies from $from° to $to°", "$from°-dan $to°-a çenli üýtgeýär"),
      fullExplanation = pick(
        language,
        "$token — направление ветра неустойчивое и колеблется в секторе от $from° до $to° (размах ≥ 60° при скорости > 3 kt).",
        "$token — variable wind direction fluctuating between $from° and $to° (span ≥ 60° at > 3 kt).",
        "$token — şemalyň ugry durnuksyz bolup, $from° bilen $to° aralygynda üýtgeýär (≥ 60° sektorda).",
      ),
      severity = DecodedTokenSeverity.CAUTION,
    )
  }

  private fun decodeWindShearAltToken(token: String, language: AppLanguage): DecodedCodeItem {
    val m = windShearAltRegex.matchEntire(token)!!
    val altFt = (m.groupValues[1].toIntOrNull() ?: 0) * 100
    val altM = (altFt * FEET_TO_METERS).roundToInt()
    val dir = m.groupValues[2]
    val spd = m.groupValues[3]
    val unit = m.groupValues[5]
    val mU = if (language == AppLanguage.RU) "м" else "m"
    return DecodedCodeItem(
      rawCode = token,
      category = pick(language, "Сдвиг ветра (LLWS)", "Wind Shear (LLWS)", "Şemal süýşmesi (LLWS)"),
      shortValue = pick(language, "На $altFt ft ($altM $mU): $dir° $spd $unit", "At $altFt ft ($altM $mU): $dir° $spd $unit", "$altFt ft ($altM $mU) belentlikde: $dir° $spd $unit"),
      fullExplanation = pick(
        language,
        "$token — неконвективный сдвиг ветра на высоте $altFt футов ($altM м): ветер $dir° скоростью $spd $unit.",
        "$token — low-level non-convective wind shear at $altFt ft ($altM m): wind $dir° at $spd $unit.",
        "$token — $altFt ft ($altM m) belentlikde konwektiw däl şemal süýşmesi: şemal $dir°, tizligi $spd $unit.",
      ),
      severity = DecodedTokenSeverity.HAZARD,
    )
  }

  private fun decodeVisibilityMetersToken(token: String, language: AppLanguage): DecodedCodeItem {
    val m = visMetersRegex.matchEntire(token)!!
    val meters = m.groupValues[1].toIntOrNull() ?: 0
    val suffix = m.groupValues[2]
    val mU = if (language == AppLanguage.RU) "м" else "m"
    val kmU = if (language == AppLanguage.RU) "км" else "km"
    if (meters >= 9999) {
      return DecodedCodeItem(
        rawCode = token,
        category = pick(language, "Видимость (MOR)", "Visibility (MOR)", "Görüş (MOR)"),
        shortValue = pick(language, "10 км и более (отличная)", "10 km or more (good)", "10 km we ondan ýokary (gowy)"),
        fullExplanation = pick(
          language,
          "$token — преобладающая горизонтальная видимость у земли составляет 10 км и более.",
          "$token — prevailing horizontal surface visibility is 10 km or more.",
          "$token — ýer üstündäki agdyklyk edýän gorizontal görüş 10 km we ondan köp.",
        ),
      )
    }
    val dirSuffixText = when (suffix) {
      "NDV" -> pick(language, " (без указания направленности — датчик)", " (no directional variation — sensor)", " (ugur görkezmesiz — datçik)")
      "" -> ""
      else -> pick(language, " в направлении $suffix", " towards $suffix", " $suffix ugrunda")
    }
    val severity = when {
      meters < 1500 -> DecodedTokenSeverity.HAZARD
      meters < 5000 -> DecodedTokenSeverity.CAUTION
      else -> DecodedTokenSeverity.NORMAL
    }
    val kmStr = if (meters >= 1000 && meters % 1000 == 0) " (${meters / 1000} $kmU)" else ""
    return DecodedCodeItem(
      rawCode = token,
      category = pick(language, "Видимость (MOR)", "Visibility (MOR)", "Görüş (MOR)"),
      shortValue = "$meters $mU$kmStr$dirSuffixText",
      fullExplanation = pick(
        language,
        "$token — горизонтальная метеорологическая оптическая дальность видимости равна $meters метров$kmStr$dirSuffixText.",
        "$token — prevailing horizontal visibility (MOR) is $meters meters$kmStr$dirSuffixText.",
        "$token — gorizontal meteorologik görüş aralygy $meters metr$kmStr$dirSuffixText.",
      ),
      severity = severity,
    )
  }

  private fun decodeVisibilitySmToken(token: String, language: AppLanguage): DecodedCodeItem {
    val clean = token.removeSuffix("SM")
    val qual = when {
      clean.startsWith("P") -> pick(language, "более ", "more than ", "ýokary: ")
      clean.startsWith("M") -> pick(language, "менее ", "less than ", "pes: ")
      else -> ""
    }
    val valStr = clean.removePrefix("P").removePrefix("M")
    val miles = parseFraction(valStr) ?: 0.0
    val approxMeters = (miles * 1609.34).roundToInt()
    val severity = when {
      approxMeters < 1500 -> DecodedTokenSeverity.HAZARD
      approxMeters < 5000 -> DecodedTokenSeverity.CAUTION
      else -> DecodedTokenSeverity.NORMAL
    }
    val mU = if (language == AppLanguage.RU) "м" else "m"
    return DecodedCodeItem(
      rawCode = token,
      category = pick(language, "Видимость (SM)", "Visibility (SM)", "Görüş (SM)"),
      shortValue = pick(language, "$qual$valStr сухопутных миль (~$approxMeters $mU)", "$qual$valStr statute miles (~$approxMeters $mU)", "$qual$valStr statut mil (~$approxMeters $mU)"),
      fullExplanation = pick(
        language,
        "$token — горизонтальная видимость составляет $qual$valStr статутных миль (примерно $approxMeters метров).",
        "$token — horizontal visibility is $qual$valStr statute miles (approx. $approxMeters meters).",
        "$token — gorizontal görüş $qual$valStr statut mil (takmynan $approxMeters metr).",
      ),
      severity = severity,
    )
  }

  private fun decodeRvrToken(token: String, language: AppLanguage): DecodedCodeItem {
    val m = rvrRegex.matchEntire(token)!!
    val rwy = m.groupValues[1]
    val moreStr = pick(language, "более ", "more than ", "köp ")
    val lessStr = pick(language, "менее ", "less than ", "az ")
    val mU = if (language == AppLanguage.RU) "м" else "m"
    val p1 = when (m.groupValues[2]) {
      "P" -> moreStr
      "M" -> lessStr
      else -> ""
    }
    val v1 = m.groupValues[3].toIntOrNull() ?: 0
    val p2 = m.groupValues[4]
    val v2 = m.groupValues[5]
    val trend = when (m.groupValues[6]) {
      "U" -> pick(language, ", тенденция к увеличению (U)", ", upward trend (U)", ", ýokarlanma tendensiýasy (U)")
      "D" -> pick(language, ", тенденция к уменьшению (D)", ", downward trend (D)", ", peselme tendensiýasy (D)")
      "N" -> pick(language, ", без изменений (N)", ", no distinct change (N)", ", üýtgewsiz (N)")
      else -> ""
    }
    val rangeText = if (v2.isNotEmpty()) {
      val p2Text = if (p2 == "P") moreStr else if (p2 == "M") lessStr else ""
      pick(language, "колеблется от $p1$v1 $mU до $p2Text$v2 $mU", "varying $p1$v1 $mU to $p2Text$v2 $mU", "$p1$v1 $mU – $p2Text$v2 $mU aralygynda")
    } else {
      "$p1$v1 $mU"
    }
    val severity = when {
      v1 < 550 -> DecodedTokenSeverity.HAZARD
      v1 < 1200 -> DecodedTokenSeverity.CAUTION
      else -> DecodedTokenSeverity.NORMAL
    }
    val rwyLabel = pick(language, "ВПП", "RWY", "UGZ")
    return DecodedCodeItem(
      rawCode = token,
      category = pick(language, "Видимость на ВПП (RVR)", "Runway Visual Range (RVR)", "UGZ görüş aralygy (RVR)"),
      shortValue = "$rwyLabel $rwy: $rangeText",
      fullExplanation = pick(
        language,
        "$token — дальность видимости на ВПП $rwy составляет $rangeText$trend.",
        "$token — runway visual range on RWY $rwy is $rangeText$trend.",
        "$token — UGZ $rwy zolagyndaky görüş aralygy $rangeText$trend.",
      ),
      severity = severity,
    )
  }

  private fun decodeRunwayStateToken(token: String, language: AppLanguage): DecodedCodeItem {
    val m = rwyStateRegex.matchEntire(token)!!
    val rwyRaw = m.groupValues[1]
    val rwyLabel = pick(language, "ВПП", "RWY", "UGZ")
    val rwyDesc = when (rwyRaw) {
      "88" -> pick(language, "для всех ВПП", "all runways", "ähli UGZ-ler üçin")
      "99" -> pick(language, "повтор предыдущего отчёта (ВПП)", "repetition of previous report", "öňki maglumatyň gaýtalanmagy")
      else -> "$rwyLabel $rwyRaw"
    }
    val stateCode = m.groupValues[2]
    val frictionStr = m.groupValues[3]
    val frictionDesc = when {
      frictionStr == "//" -> pick(language, "сцепление не измерялось", "friction not measured", "sürtülme ölçenmedi")
      else -> {
        val code = frictionStr.toIntOrNull()
        when {
          code == null -> pick(language, "код сцепления $frictionStr", "braking code $frictionStr", "sürtülme kody $frictionStr")
          code in 10..90 -> pick(
            language,
            "коэффициент сцепления ${String.format(Locale.US, "%.2f", code / 100.0)} (${brakingQualityLabel(code, language)})",
            "friction coeff. ${String.format(Locale.US, "%.2f", code / 100.0)} (${brakingQualityLabel(code, language)})",
            "sürtülme koeff. ${String.format(Locale.US, "%.2f", code / 100.0)} (${brakingQualityLabel(code, language)})",
          )
          code == 91 -> pick(language, "торможение плохое (0.25)", "braking action poor (0.25)", "tormozlama erbet (0.25)")
          code == 92 -> pick(language, "торможение ниже среднего (0.28)", "braking medium-poor (0.28)", "tormozlama ortadan pes (0.28)")
          code == 93 -> pick(language, "торможение среднее (0.33)", "braking action medium (0.33)", "tormozlama ortaça (0.33)")
          code == 94 -> pick(language, "торможение выше среднего (0.38)", "braking medium-good (0.38)", "tormozlama ortadan gowy (0.38)")
          code == 95 -> pick(language, "торможение хорошее (0.45)", "braking action good (0.45)", "tormozlama gowy (0.45)")
          code == 99 -> pick(language, "измерение сцепления недостоверно", "braking measurement unreliable", "sürtülme ölçegi ygtybarly däl")
          else -> pick(language, "код $frictionStr", "code $frictionStr", "kod $frictionStr")
        }
      }
    }
    if (stateCode == "CLRD") {
      return DecodedCodeItem(
        rawCode = token,
        category = pick(language, "Состояние ВПП", "Runway State", "UGZ ýagdaýy"),
        shortValue = pick(language, "$rwyDesc чистая · $frictionDesc", "$rwyDesc cleared · $frictionDesc", "$rwyDesc arassa · $frictionDesc"),
        fullExplanation = pick(
          language,
          "$token — покрытие $rwyDesc очищено/сухое (CLRD), $frictionDesc.",
          "$token — $rwyDesc surface cleared/dry (CLRD), $frictionDesc.",
          "$token — $rwyDesc örtügi arassalandy/gury (CLRD), $frictionDesc.",
        ),
      )
    }
    val deposit = when (stateCode[0]) {
      '0' -> pick(language, "чисто и сухо", "clear and dry", "arassa we gury")
      '1' -> pick(language, "влажно", "damp", "çygly")
      '2' -> pick(language, "мокро или лужи", "wet or water patches", "öl ýa-da gölçeli")
      '3' -> pick(language, "иней или изморозь", "rime or frost", "gyraw")
      '4' -> pick(language, "сухой снег", "dry snow", "gury gar")
      '5' -> pick(language, "мокрый снег", "wet snow", "öl gar")
      '6' -> pick(language, "слякоть", "slush", "palçykly gar")
      '7' -> pick(language, "лёд", "ice", "buz")
      '8' -> pick(language, "уплотнённый снег", "compacted/rolled snow", "dykyzlanan gar")
      '9' -> pick(language, "замёрзшие колеи/неровности", "frozen ruts/ridges", "doňan oýluklar")
      else -> pick(language, "тип покрытия не сообщается", "deposit not reported", "örtük görnüşi habar berilmeýär")
    }
    val extent = when (stateCode[1]) {
      '1' -> pick(language, "покрытие ≤10%", "coverage ≤10%", "örtügi ≤10%")
      '2' -> pick(language, "покрытие 11–25%", "coverage 11–25%", "örtügi 11–25%")
      '5' -> pick(language, "покрытие 26–50%", "coverage 26–50%", "örtügi 26–50%")
      '9' -> pick(language, "покрытие 51–100%", "coverage 51–100%", "örtügi 51–100%")
      else -> pick(language, "площадь не указана", "coverage NR", "meýdany görkezilmedik")
    }
    val depthStr = stateCode.substring(2, 4)
    val depthDesc = when (depthStr) {
      "//" -> pick(language, "толщина не измерена", "depth NR", "galyňlygy ölçenmedik")
      "00" -> pick(language, "толщина <1 мм", "depth <1 mm", "galyňlygy <1 mm")
      "92" -> pick(language, "толщина 10 см", "depth 10 cm", "galyňlygy 10 sm")
      "93" -> pick(language, "толщина 15 см", "depth 15 cm", "galyňlygy 15 sm")
      "94" -> pick(language, "толщина 20 см", "depth 20 cm", "galyňlygy 20 sm")
      "95" -> pick(language, "толщина 25 см", "depth 25 cm", "galyňlygy 25 sm")
      "96" -> pick(language, "толщина 30 см", "depth 30 cm", "galyňlygy 30 sm")
      "97" -> pick(language, "толщина 35 см", "depth 35 cm", "galyňlygy 35 sm")
      "98" -> pick(language, "толщина ≥40 см", "depth ≥40 cm", "galyňlygy ≥40 sm")
      "99" -> pick(language, "ВПП не эксплуатируется", "RWY closed / not operational", "UGZ işleýän däl")
      else -> {
        val mm = depthStr.toIntOrNull()
        if (mm != null && mm in 1..90) {
          pick(language, "толщина $mm мм", "depth $mm mm", "galyňlygy $mm mm")
        } else {
          pick(language, "толщина код $depthStr", "depth code $depthStr", "galyňlyk kody $depthStr")
        }
      }
    }
    val brakingNum = frictionStr.toIntOrNull()
    val severity = when {
      stateCode[0] in listOf('6', '7', '8', '9') || depthStr == "99" || brakingNum == 91 || brakingNum == 99 -> DecodedTokenSeverity.HAZARD
      brakingNum != null && (brakingNum in 10..29 || brakingNum == 92) -> DecodedTokenSeverity.HAZARD
      stateCode[0] in listOf('2', '3', '4', '5') || (brakingNum != null && (brakingNum in 30..39 || brakingNum == 93)) -> DecodedTokenSeverity.CAUTION
      else -> DecodedTokenSeverity.NORMAL
    }
    return DecodedCodeItem(
      rawCode = token,
      category = pick(language, "Состояние ВПП", "Runway State", "UGZ ýagdaýy"),
      shortValue = "$rwyDesc: $deposit ($extent, $depthDesc) · $frictionDesc",
      fullExplanation = pick(
        language,
        "$token — $rwyDesc: покрытие «$deposit», $extent, $depthDesc, $frictionDesc.",
        "$token — $rwyDesc: deposit '$deposit', $extent, $depthDesc, $frictionDesc.",
        "$token — $rwyDesc: örtük «$deposit», $extent, $depthDesc, $frictionDesc.",
      ),
      severity = severity,
    )
  }

  private fun decodeRwyccTripletToken(token: String, language: AppLanguage): DecodedCodeItem {
    val m = rwyccTripletRegex.matchEntire(token)!!
    val c1 = m.groupValues[1].toInt()
    val c2 = m.groupValues[2].toInt()
    val c3 = m.groupValues[3].toInt()
    val worst = minOf(c1, c2, c3)
    val label = { code: Int ->
      when (code) {
        6 -> pick(language, "Сухо (6)", "Dry (6)", "Gury (6)")
        5 -> pick(language, "Хорошее (5)", "Good (5)", "Gowy (5)")
        4 -> pick(language, "Выше средн. (4)", "Good-Med (4)", "Ortadan gowy (4)")
        3 -> pick(language, "Среднее (3)", "Medium (3)", "Ortaça (3)")
        2 -> pick(language, "Ниже средн. (2)", "Med-Poor (2)", "Ortadan pes (2)")
        1 -> pick(language, "Плохое (1)", "Poor (1)", "Erbet (1)")
        else -> pick(language, "Крайне плох. (0)", "Less than Poor (0)", "Örän erbet (0)")
      }
    }
    val severity = when {
      worst <= 2 -> DecodedTokenSeverity.HAZARD
      worst <= 4 -> DecodedTokenSeverity.CAUTION
      else -> DecodedTokenSeverity.NORMAL
    }
    return DecodedCodeItem(
      rawCode = token,
      category = pick(language, "Состояние ВПП (GRF)", "Runway State (GRF)", "UGZ ýagdaýy (GRF)"),
      shortValue = "RWYCC $c1/$c2/$c3 · ${label(worst)}",
      fullExplanation = pick(
        language,
        "$token — коды состояния ВПП по третям полосы (GRF/RCR): начало ${label(c1)}, середина ${label(c2)}, конец ${label(c3)}.",
        "$token — ICAO GRF runway condition codes by third: TDZ ${label(c1)}, MID ${label(c2)}, END ${label(c3)}.",
        "$token — zolagyň üç bölegi boýunça IKAO GRF/RCR kodlary: başy ${label(c1)}, ortasy ${label(c2)}, ahyry ${label(c3)}.",
      ),
      severity = severity,
    )
  }

  private fun decodeCloudToken(token: String, language: AppLanguage): DecodedCodeItem {
    val m = cloudRegex.matchEntire(token)!!
    val cover = m.groupValues[1]
    val heightCode = m.groupValues[2]
    val modifier = m.groupValues[3]
    val mU = if (language == AppLanguage.RU) "м" else "m"

    val coverText = when (cover) {
      "FEW" -> pick(language, "Незначительная (1–2 октанта)", "Few clouds (1–2 oktas)", "Az bulutly (1–2 oktant)")
      "SCT" -> pick(language, "Рассеянная (3–4 октанта)", "Scattered clouds (3–4 oktas)", "Dagynyk bulutly (3–4 oktant)")
      "BKN" -> pick(language, "Разорванная (5–7 октантов)", "Broken clouds (5–7 oktas)", "Üzlem-üzlem (5–7 oktant)")
      "OVC" -> pick(language, "Сплошная (8 октантов)", "Overcast (8 oktas)", "Bütinleý bulutly (8 oktant)")
      "VV" -> pick(language, "Вертикальная видимость (небо скрыто)", "Vertical visibility (sky obscured)", "Wertikal görüş (asman ýapyk)")
      else -> cover
    }
    val heightFt = heightCode.toIntOrNull()?.times(100)
    val heightM = heightFt?.let { (it * FEET_TO_METERS).roundToInt() }
    val altText = if (heightFt != null) {
      pick(language, "на высоте $heightFt ft (~$heightM м)", "at $heightFt ft (~$heightM m)", "$heightFt ft (~$heightM m) belentlikde")
    } else {
      pick(language, "высота не измерена (///)", "height unmeasured (///)", "beýikligi ölçenmedi (///)")
    }
    val modText = when (modifier) {
      "CB" -> pick(language, ", кучево-дождевая (CB — гроза/турбулентность)", ", Cumulonimbus (CB — thunderstorm/turbulence)", ", ýyldyrym buludy (CB — ýyldyrym/turbulentlik)")
      "TCU" -> pick(language, ", мощно-кучевая (TCU)", ", Towering Cumulus (TCU)", ", güýçli topbak bulut (TCU)")
      else -> ""
    }
    val severity = when {
      modifier == "CB" -> DecodedTokenSeverity.HAZARD
      cover in setOf("BKN", "OVC", "VV") && (heightFt ?: 99999) <= 1000 -> DecodedTokenSeverity.HAZARD
      cover in setOf("BKN", "OVC", "VV") && (heightFt ?: 99999) <= 2000 -> DecodedTokenSeverity.CAUTION
      modifier == "TCU" -> DecodedTokenSeverity.CAUTION
      else -> DecodedTokenSeverity.NORMAL
    }
    return DecodedCodeItem(
      rawCode = token,
      category = pick(language, "Облачность", "Clouds", "Bulutlylyk"),
      shortValue = "$cover: ${heightFt?.let { "$it ft" } ?: "///"} $modifier".trim(),
      fullExplanation = "$token — $coverText $altText$modText.",
      severity = severity,
    )
  }

  private fun decodeSkyClearToken(token: String, language: AppLanguage): DecodedCodeItem {
    val explanation = when (token) {
      "NSC" -> pick(
        language,
        "NSC (No Significant Cloud) — значимая облачность ниже 1500 м (5000 ft) отсутствует, нет CB/TCU.",
        "NSC (No Significant Cloud) — no clouds below 1500 m (5000 ft) and no CB/TCU.",
        "NSC (No Significant Cloud) — 1500 m (5000 ft) aşakda möhim bulut we CB/TCU ýok.",
      )
      "SKC" -> pick(
        language,
        "SKC (Sky Clear) — ясное небо, облаков нет (0 октантов).",
        "SKC (Sky Clear) — sky completely clear (0 oktas).",
        "SKC (Sky Clear) — asman doly açyk, bulut ýok (0 oktant).",
      )
      "CLR" -> pick(
        language,
        "CLR (Clear) — на автоматической станции не зафиксировано облаков ниже 12 000 ft.",
        "CLR (Clear) — automated station detects no clouds below 12,000 ft.",
        "CLR (Clear) — awtomat stansiýa 12 000 ft aşakda bulut tapmady.",
      )
      else -> pick(
        language,
        "NCD (No Cloud Detected) — автоматическим датчиком облачность не обнаружена.",
        "NCD (No Cloud Detected) — automated sensor detects no cloud.",
        "NCD (No Cloud Detected) — awtomat sensor bulut tapmady.",
      )
    }
    return DecodedCodeItem(
      rawCode = token,
      category = pick(language, "Облачность", "Clouds", "Bulutlylyk"),
      shortValue = pick(language, "Ясно / без значимой облачности", "Clear / no significant cloud", "Açyk / möhim bulut ýok"),
      fullExplanation = explanation,
    )
  }

  private fun decodeTempDewToken(token: String, language: AppLanguage): DecodedCodeItem {
    val m = tempDewRegex.matchEntire(token)!!
    val t = parseSignedTemp(m.groupValues[1])
    val dp = parseSignedTemp(m.groupValues[2])
    val tStr = t?.let { formatSignedC(it) } ?: "//"
    val dpStr = dp?.let { formatSignedC(it) } ?: "//"
    val spread = if (t != null && dp != null) t - dp else null
    val spreadNote = when {
      spread == null -> ""
      spread <= 2 -> pick(
        language,
        " (дефицит $spread °C — высокая влажность, риск тумана)",
        " (spread $spread °C — high humidity, fog risk)",
        " (aralyk $spread °C — ýokary çyglylyk, duman howpy)",
      )
      else -> pick(
        language,
        " (дефицит точки росы $spread °C)",
        " (dew point spread $spread °C)",
        " (çyglylyk nokadynyň aralygy $spread °C)",
      )
    }
    val severity = if (spread != null && spread <= 2) DecodedTokenSeverity.CAUTION else DecodedTokenSeverity.NORMAL
    return DecodedCodeItem(
      rawCode = token,
      category = pick(language, "Температура / Точка росы", "Temperature / Dew Point", "Temperatura / Çyglylyk"),
      shortValue = "T $tStr · DP $dpStr",
      fullExplanation = pick(
        language,
        "$token — температура воздуха $tStr, температура точки росы $dpStr$spreadNote.",
        "$token — air temperature $tStr, dew point $dpStr$spreadNote.",
        "$token — howanyň temperaturasy $tStr, çyglylyk nokady $dpStr$spreadNote.",
      ),
      severity = severity,
    )
  }

  private fun decodeTafTempToken(token: String, language: AppLanguage): DecodedCodeItem {
    val m = tafTempRegex.matchEntire(token)!!
    val isMax = m.groupValues[1] == "TX"
    val temp = parseSignedTemp(m.groupValues[2])
    val day = m.groupValues[3]
    val hh = m.groupValues[4]
    val label = if (isMax) {
      pick(language, "Максимальная", "Maximum", "Iň ýokary")
    } else {
      pick(language, "Минимальная", "Minimum", "Iň pes")
    }
    val tempStr = temp?.let { formatSignedC(it) } ?: "--"
    return DecodedCodeItem(
      rawCode = token,
      category = pick(language, "Прогноз температуры (TAF)", "Temperature Forecast (TAF)", "Temperatura çaklamasy (TAF)"),
      shortValue = "$label $tempStr ($day $hh:00Z)",
      fullExplanation = pick(
        language,
        "$token — прогнозируемая ${label.lowercase(Locale("ru"))} температура воздуха $tempStr ожидается к $hh:00 UTC $day-го числа.",
        "$token — forecast ${label.lowercase(Locale.US)} air temperature of $tempStr expected by $hh:00 UTC on day $day.",
        "$token — aýyň $day-inde $hh:00 UTC töweregi garaşylýan ${label.lowercase(Locale.US)} temperatura $tempStr.",
      ),
    )
  }

  private fun decodeQnhToken(token: String, language: AppLanguage): DecodedCodeItem {
    val hpa = qnhHpaRegex.matchEntire(token)!!.groupValues[1].toInt()
    val inHg = UnitConverter.convertHpaToInHg(hpa)
    val mmHg = UnitConverter.convertHpaToMmHg(hpa)
    val hpaU = pick(language, "гПа", "hPa", "gPa")
    return DecodedCodeItem(
      rawCode = token,
      category = pick(language, "Давление QNH", "QNH Pressure", "QNH basyşy"),
      shortValue = "$hpa $hpaU · ${String.format(Locale.US, "%.2f", inHg)} inHg",
      fullExplanation = pick(
        language,
        "$token — приведённое к среднему уровню моря давление QNH = $hpa гПа (${String.format(Locale.US, "%.2f", inHg)} дюймов рт. ст. / $mmHg мм рт. ст.).",
        "$token — sea-level pressure QNH = $hpa hPa (${String.format(Locale.US, "%.2f", inHg)} inHg / $mmHg mmHg).",
        "$token — deňiz derejesine getirilen QNH basyşy = $hpa gPa (${String.format(Locale.US, "%.2f", inHg)} inHg / $mmHg mm s.s.).",
      ),
    )
  }

  private fun decodeAltInHgToken(token: String, language: AppLanguage): DecodedCodeItem {
    val rawHundreds = altInHgRegex.matchEntire(token)!!.groupValues[1].toInt()
    val inHg = rawHundreds / 100.0
    val hpa = UnitConverter.convertInHgToHpa(inHg).roundToInt()
    val mmHg = UnitConverter.convertHpaToMmHg(hpa)
    val hpaU = pick(language, "гПа", "hPa", "gPa")
    return DecodedCodeItem(
      rawCode = token,
      category = pick(language, "Давление (Altimeter)", "Altimeter Setting", "Basyş (Altimeter)"),
      shortValue = "${String.format(Locale.US, "%.2f", inHg)} inHg · $hpa $hpaU",
      fullExplanation = pick(
        language,
        "$token — установка высотомера QNH = ${String.format(Locale.US, "%.2f", inHg)} inHg (эквивалент $hpa гПа / $mmHg мм рт. ст.).",
        "$token — altimeter setting QNH = ${String.format(Locale.US, "%.2f", inHg)} inHg (equivalent to $hpa hPa / $mmHg mmHg).",
        "$token — belentlik ölçeýjiniň QNH sazlamasy = ${String.format(Locale.US, "%.2f", inHg)} inHg ($hpa gPa / $mmHg mm s.s.).",
      ),
    )
  }

  private fun decodeWeatherPhenomenaToken(token: String, language: AppLanguage): DecodedCodeItem {
    val (decoded, isHazard) = decodeWeatherCodePlain(token, language)
    return DecodedCodeItem(
      rawCode = token,
      category = pick(language, "Явления погоды", "Weather Phenomena", "Howa hadysalary"),
      shortValue = decoded,
      fullExplanation = "$token — $decoded.",
      severity = if (isHazard) DecodedTokenSeverity.HAZARD else DecodedTokenSeverity.CAUTION,
    )
  }

  private fun decodeRecentWeatherToken(token: String, language: AppLanguage): DecodedCodeItem {
    val inner = recentWxRegex.matchEntire(token)!!.groupValues[1]
    val (decoded, isHazard) = decodeWeatherCodePlain(inner, language)
    val recentPrefix = pick(language, "Недавно:", "Recent:", "Ýaňy-ýakynda:")
    return DecodedCodeItem(
      rawCode = token,
      category = pick(language, "Недавняя погода", "Recent Weather", "Ýaňy-ýakyndaky howa"),
      shortValue = "$recentPrefix $decoded",
      fullExplanation = pick(
        language,
        "$token — недавнее (окончившееся перед выпуском сводки) явление погоды: $decoded.",
        "$token — recent weather phenomenon (ended before report time): $decoded.",
        "$token — maglumat çykarylmazdan öň tamamlanan howa hadysasy: $decoded.",
      ),
      severity = if (isHazard) DecodedTokenSeverity.CAUTION else DecodedTokenSeverity.NORMAL,
    )
  }

  private fun decodeRemarkToken(token: String, language: AppLanguage): DecodedCodeItem {
    qfeRmkRegex.matchEntire(token)?.let { m ->
      val rawP = m.groupValues[1].toIntOrNull()
      if (rawP != null) {
        val desc = if (rawP < 900) {
          val hpa = (rawP / 0.750062).roundToInt()
          pick(
            language,
            "Давление на уровне ВПП (QFE) = $rawP мм рт. ст. (~$hpa гПа)",
            "Runway level pressure (QFE) = $rawP mmHg (~$hpa hPa)",
            "UGZ derejesindäki basyş (QFE) = $rawP mm s.s. (~$hpa gPa)",
          )
        } else {
          val mm = UnitConverter.convertHpaToMmHg(rawP)
          pick(
            language,
            "Давление на уровне ВПП (QFE) = $rawP гПа ($mm мм рт. ст.)",
            "Runway level pressure (QFE) = $rawP hPa ($mm mmHg)",
            "UGZ derejesindäki basyş (QFE) = $rawP gPa ($mm mm s.s.)",
          )
        }
        return DecodedCodeItem(
          rawCode = token,
          category = pick(language, "Ремарка QFE", "QFE Remark", "QFE bellik"),
          shortValue = desc,
          fullExplanation = pick(
            language,
            "$token — местное давление на аэродроме (QFE): $desc.",
            "$token — local aerodrome pressure (QFE): $desc.",
            "$token — aerodromyň ýerli basyşy (QFE): $desc.",
          ),
        )
      }
    }
    return when {
      token == "NOSIG" -> DecodedCodeItem(
        rawCode = token,
        category = pick(language, "Ремарка / Тренд", "Remark / Trend", "Bellik / Trend"),
        shortValue = pick(language, "Без существенных изменений", "No significant change", "Düýpli üýtgeşme ýok"),
        fullExplanation = pick(
          language,
          "NOSIG — значительных изменений в ближайшие 2 часа не ожидается.",
          "NOSIG — no significant weather changes expected in next 2 hours.",
          "NOSIG — indiki 2 sagatda düýpli üýtgeşme garaşylmaýar.",
        ),
      )
      token == "AO1" -> DecodedCodeItem(
        rawCode = token,
        category = pick(language, "Ремарка станции", "Station Remark", "Stansiýa belligi"),
        shortValue = pick(language, "Автостанция без датчика типа осадков", "Automated station without precip discriminator", "Ygal görnüşi datçiksiz awtomat stansiýa"),
        fullExplanation = pick(
          language,
          "AO1 — автоматизированная станция без дискриминатора осадков.",
          "AO1 — automated weather station without precipitation discriminator.",
          "AO1 — ygal görnüşini saýgarmaýan awtomatlaşdyrylan stansiýa.",
        ),
      )
      token == "AO2" -> DecodedCodeItem(
        rawCode = token,
        category = pick(language, "Ремарка станции", "Station Remark", "Stansiýa belligi"),
        shortValue = pick(language, "Автостанция с датчиком типа осадков", "Automated station with precip discriminator", "Ygal görnüşi datçikli awtomat stansiýa"),
        fullExplanation = pick(
          language,
          "AO2 — автоматизированная станция с датчиком определения типа осадков (дождь/снег).",
          "AO2 — automated weather station with precipitation discriminator (rain/snow).",
          "AO2 — ygal görnüşini (ýagyş/gar) kesgitleýji datçikli awtomat stansiýa.",
        ),
      )
      token.startsWith("SLP") && token.length == 6 -> DecodedCodeItem(
        rawCode = token,
        category = pick(language, "Ремарка давления (SLP)", "Sea-Level Pressure (SLP)", "Deňiz derejesi basyşy (SLP)"),
        shortValue = pick(language, "Давление на уровне моря", "Sea-level pressure", "Deňiz derejesindäki basyş"),
        fullExplanation = pick(
          language,
          "$token — давление на уровне моря с точностью до десятых долей гПа.",
          "$token — sea-level pressure reported to tenths of hPa.",
          "$token — deňiz derejesindäki basyş (gPa-nyň onluk bölegine çenli).",
        ),
      )
      else -> DecodedCodeItem(
        rawCode = token,
        category = pick(language, "Ремарка", "Remark", "Bellik"),
        shortValue = token,
        fullExplanation = pick(
          language,
          "$token — дополнительная группа раздела ремарок (RMK).",
          "$token — supplemental group in remarks (RMK) section.",
          "$token — bellikler (RMK) bölüminiň goşmaça topary.",
        ),
      )
    }
  }

  private fun decodeWeatherCodePlain(token: String, language: AppLanguage): Pair<String, Boolean> {
    var rest = token
    val intensity = when {
      rest.startsWith("+") -> {
        rest = rest.drop(1)
        pick(language, "Сильные/интенсивные: ", "Heavy/intense: ", "Güýçli: ")
      }
      rest.startsWith("-") -> {
        rest = rest.drop(1)
        pick(language, "Слабые: ", "Light: ", "Gowşak: ")
      }
      rest.startsWith("VC") -> {
        rest = rest.drop(2)
        pick(language, "В окрестностях аэродрома: ", "In aerodrome vicinity: ", "Aerodromyň töwereginde: ")
      }
      else -> ""
    }

    val descriptor = when {
      rest.startsWith("TS") -> { rest = rest.drop(2); pick(language, "гроза с осадками: ", "thunderstorm with precipitation: ", "ygal bilen ýyldyrym: ") }
      rest.startsWith("SH") -> { rest = rest.drop(2); pick(language, "ливневые: ", "showers of: ", "çabga: ") }
      rest.startsWith("FZ") -> { rest = rest.drop(2); pick(language, "переохлаждённые (обледенение): ", "freezing (icing hazard): ", "doňýan (buzlama howpy): ") }
      rest.startsWith("BL") -> { rest = rest.drop(2); pick(language, "низовой перенос / метель: ", "blowing: ", "syryndy / tüweleý: ") }
      rest.startsWith("DR") -> { rest = rest.drop(2); pick(language, "поземок: ", "low drifting: ", "pes syryndy: ") }
      rest.startsWith("MI") -> { rest = rest.drop(2); pick(language, "поземный: ", "shallow: ", "ýerýüzleý: ") }
      rest.startsWith("BC") -> { rest = rest.drop(2); pick(language, "клочья: ", "patches of: ", "bölek-bölek: ") }
      rest.startsWith("PR") -> { rest = rest.drop(2); pick(language, "частичный: ", "partial: ", "bölekleýin: ") }
      else -> ""
    }

    val parts = mutableListOf<String>()
    while (rest.length >= 2) {
      val chunk = rest.take(2)
      rest = rest.drop(2)
      parts.add(
        when (chunk) {
          "RA" -> pick(language, "дождь", "rain", "ýagyş")
          "SN" -> pick(language, "снег", "snow", "gar")
          "DZ" -> pick(language, "морось", "drizzle", "çisňi")
          "SG" -> pick(language, "снежные зёрна", "snow grains", "gar dänejikleri")
          "IC" -> pick(language, "ледяные иглы", "ice crystals", "buz iňňeleri")
          "PL" -> pick(language, "ледяная крупа", "ice pellets", "buz ýagşy")
          "GR" -> pick(language, "град", "hail", "doly")
          "GS" -> pick(language, "мелкий град / снежная крупа", "small hail / snow pellets", "ownuk doly")
          "UP" -> pick(language, "неопознанные осадки", "unknown precipitation", "näbelli ygal")
          "FG" -> pick(language, "туман", "fog", "duman")
          "BR" -> pick(language, "дымка", "mist", "ýeňil duman")
          "HZ" -> pick(language, "сухая мгла", "haze", "gury duman")
          "FU" -> pick(language, "дым", "smoke", "tüsse")
          "VA" -> pick(language, "вулканический пепел", "volcanic ash", "wulkan küli")
          "DU" -> pick(language, "пыль в воздухе", "widespread dust", "tozan")
          "SA" -> pick(language, "песок", "sand", "çäge")
          "PY" -> pick(language, "водяная пыль / брызги", "spray", "suw syçrantgysy")
          "PO" -> pick(language, "пыльные/песчаные вихри", "dust/sand whirls", "tozan burulganlary")
          "SQ" -> pick(language, "шквал", "squall", "tupan")
          "FC" -> pick(language, "смерч / воронкообразное облако", "funnel cloud / tornado", "tüweleý sütüni")
          "SS" -> pick(language, "песчаная буря", "sandstorm", "çäge harasady")
          "DS" -> pick(language, "пыльная буря", "duststorm", "tozan harasady")
          else -> chunk
        },
      )
    }

    val conj = pick(language, " и ", " and ", " we ")
    val bodyText = if (parts.isEmpty() && descriptor.isNotEmpty()) {
      descriptor.trimEnd(':', ' ')
    } else {
      (descriptor + parts.joinToString(conj)).trimEnd(':', ' ')
    }
    val text = (intensity + bodyText).trim().replaceFirstChar { it.uppercaseChar() }
    val isHazard = token.contains("TS") || token.contains("FZ") || token.contains("FG") ||
      token.contains("GR") || token.contains("SQ") || token.contains("SS") ||
      token.contains("DS") || token.contains("FC") || token.startsWith("+")
    return text to isHazard
  }

  private fun buildPlainSummaryParagraph(
    messageType: String,
    items: List<DecodedCodeItem>,
    language: AppLanguage,
  ): String {
    if (items.isEmpty()) {
      return pick(language, "Нет данных для расшифровки.", "No data to decode.", "Dekoderlemek üçin maglumat ýok.")
    }
    val catAirport = pick(language, "Аэродром", "Aerodrome", "Aerodrom")
    val catTime = pick(language, "Дата и время", "Date & Time", "Sene we wagt")
    val catPeriod = pick(language, "Период действия", "Validity Period", "Güýç möhleti")
    val catWind = pick(language, "Приземный ветер", "Surface Wind", "Ýerüsti şemal")
    val catVis = pick(language, "Видимость", "Visibility", "Görüş")
    val catWx = pick(language, "Явления погоды", "Weather Phenomena", "Howa hadysalary")
    val catClouds = pick(language, "Облачность", "Clouds", "Bulutlylyk")
    val catTemp = pick(language, "Температура", "Temperature", "Temperatura")
    val catPress = pick(language, "Давление", "QNH Pressure", "QNH basyşy")
    val catChange = pick(language, "Группа изменений", "Change Group", "Üýtgeşme topary")
    val catFrom = pick(language, "Смена с времени", "From Time", "Wagtdan başlap")

    val sentences = mutableListOf<String>()
    val airport = items.firstOrNull { it.category.startsWith(catAirport) }?.shortValue
    val time = items.firstOrNull { it.category.startsWith(catTime) }?.shortValue
    val forPrep = pick(language, "для", "for", "üçin")
    val header = listOfNotNull(
      if (messageType == "TAF") {
        pick(language, "Прогноз TAF", "TAF Forecast", "TAF Çaklamasy")
      } else {
        pick(language, "Фактическая сводка $messageType", "Actual $messageType report", "Hakyky $messageType maglumaty")
      },
      airport?.let { if (language == AppLanguage.TK) "$it boýunça" else "$forPrep $it" },
      time?.let { "($it)" },
    ).joinToString(" ")
    sentences.add("$header.")

    items.firstOrNull { it.category.startsWith(catPeriod) }?.let {
      val lbl = pick(language, "Срок действия прогноза:", "Forecast validity:", "Çaklama möhleti:")
      sentences.add("$lbl ${it.shortValue}.")
    }
    items.firstOrNull { it.category.startsWith(catWind) }?.let {
      val lbl = pick(language, "Ветер:", "Wind:", "Şemal:")
      sentences.add("$lbl ${it.shortValue}.")
    }
    items.firstOrNull { it.category.startsWith(catVis) }?.let {
      val lbl = pick(language, "Видимость:", "Visibility:", "Görüş:")
      sentences.add("$lbl ${it.shortValue}.")
    }
    val wxItems = items.filter { it.category == catWx }
    if (wxItems.isNotEmpty()) {
      val lbl = pick(language, "Явления:", "Weather:", "Hadysalar:")
      sentences.add("$lbl ${wxItems.joinToString("; ") { it.shortValue }}.")
    }
    val cloudItems = items.filter { it.category == catClouds }
    if (cloudItems.isNotEmpty()) {
      val lbl = pick(language, "Облачность:", "Clouds:", "Bulutlylyk:")
      sentences.add("$lbl ${cloudItems.joinToString("; ") { it.shortValue }}.")
    }
    items.firstOrNull { it.category.startsWith(catTemp) }?.let {
      val lbl = pick(language, "Температура и точка росы:", "Temp & dew point:", "Temperatura we çyglylyk:")
      sentences.add("$lbl ${it.shortValue}.")
    }
    items.firstOrNull { it.category.startsWith(catPress) || it.category.startsWith("Давление") || it.category.startsWith("Altimeter") || it.category.startsWith("Basyş") }?.let {
      val lbl = pick(language, "Давление:", "Pressure:", "Basyş:")
      sentences.add("$lbl ${it.shortValue}.")
    }
    val catRunway = pick(language, "Состояние ВПП", "Runway State", "UGZ ýagdaýy")
    val rwyItems = items.filter { it.category.startsWith(catRunway) }
    if (rwyItems.isNotEmpty()) {
      val lbl = pick(language, "Состояние ВПП и сцепление:", "Runway state & braking:", "UGZ ýagdaýy we tormoz:")
      sentences.add("$lbl ${rwyItems.joinToString("; ") { it.shortValue }}.")
    }
    val changeCount = items.count { it.category == catChange || it.category.startsWith(catFrom) }
    if (changeCount > 0) {
      sentences.add(
        pick(
          language,
          "В прогнозе указано групп изменения условий: $changeCount.",
          "Change groups included in forecast: $changeCount.",
          "Çaklamada görkezilen üýtgeşme toparlary: $changeCount.",
        ),
      )
    }
    items.firstOrNull { it.rawCode == "NOSIG" }?.let {
      sentences.add(
        pick(
          language,
          "В ближайшие 2 часа значительных изменений не ожидается (NOSIG).",
          "No significant changes expected within the next 2 hours (NOSIG).",
          "Indiki 2 sagatda düýpli üýtgeşme garaşylmaýar (NOSIG).",
        ),
      )
    }
    return sentences.joinToString(" ")
  }

  private fun parseSignedTemp(raw: String): Int? = when {
    raw == "//" -> null
    raw.startsWith("M") -> raw.drop(1).toIntOrNull()?.let { -it }
    else -> raw.toIntOrNull()
  }

  private fun formatSignedC(t: Int): String = if (t > 0) "+$t °C" else "$t °C"

  private fun parseFraction(str: String): Double? {
    return if (str.contains("/")) {
      val parts = str.split("/")
      val a = parts.getOrNull(0)?.toDoubleOrNull() ?: return null
      val b = parts.getOrNull(1)?.toDoubleOrNull()?.takeIf { it != 0.0 } ?: return null
      a / b
    } else {
      str.toDoubleOrNull()
    }
  }

  private fun toKnots(value: Int, srcUnit: String): Int = when (srcUnit) {
    "MPS" -> (value / KT_TO_MPS).roundToInt()
    "KMH" -> (value * KMH_TO_KT).roundToInt()
    else -> value
  }

  private fun compassSectorName(deg: Int, language: AppLanguage): String {
    val norm = ((deg % 360) + 360) % 360
    return when {
      norm < 23 || norm >= 338 -> pick(language, "северный", "northerly", "demirgazyk")
      norm < 68 -> pick(language, "северо-восточный", "northeasterly", "demirgazyk-gündogar")
      norm < 113 -> pick(language, "восточный", "easterly", "gündogar")
      norm < 158 -> pick(language, "юго-восточный", "southeasterly", "günorta-gündogar")
      norm < 203 -> pick(language, "южный", "southerly", "günorta")
      norm < 248 -> pick(language, "юго-западный", "southwesterly", "günorta-günbatar")
      norm < 293 -> pick(language, "западный", "westerly", "günbatar")
      else -> pick(language, "северо-западный", "northwesterly", "demirgazyk-günbatar")
    }
  }

  private fun brakingQualityLabel(code: Int, language: AppLanguage): String = when {
    code >= 40 -> pick(language, "хорошее торможение", "good braking", "gowy tormozlama")
    code >= 36 -> pick(language, "от среднего к хорошему", "medium to good", "ortadan gowy")
    code >= 30 -> pick(language, "среднее торможение", "medium braking", "ortaça tormozlama")
    code >= 26 -> pick(language, "от плохого к среднему", "medium to poor", "erbetden orta")
    else -> pick(language, "плохое торможение", "poor braking", "erbet tormozlama")
  }
}
