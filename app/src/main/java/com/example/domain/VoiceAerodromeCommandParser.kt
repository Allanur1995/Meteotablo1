package com.example.domain

import com.example.data.AirportCatalog
import com.example.model.AirportStation
import com.example.model.AppLanguage
import java.util.Locale

enum class VoiceAerodromeAction {
  SWITCH_AIRPORT,
  OPEN_NOTAMS,
  OPEN_TAF_FORECAST,
  OPEN_METAR_TABLE,
  OPEN_COMPARISON,
  OPEN_RUNWAY_WIND,
  REFRESH_WEATHER,
  UNKNOWN,
}

data class VoiceAerodromeCommandResult(
  val rawTranscript: String,
  val normalizedQuery: String,
  val resolvedIcao: String?,
  val matchedStation: AirportStation?,
  val action: VoiceAerodromeAction,
  val summaryRu: String,
  val summaryEn: String,
  val summaryTk: String,
) {
  val hasMatch: Boolean
    get() = action != VoiceAerodromeAction.UNKNOWN || resolvedIcao != null

  fun localizedSummary(language: AppLanguage): String = when (language) {
    AppLanguage.RU -> summaryRu
    AppLanguage.EN -> summaryEn
    AppLanguage.TK -> summaryTk
  }
}

/**
 * Hands-free voice-to-text command and aerodrome search parser for dispatchers and ATCOs.
 * Resolves:
 * - Direct ICAO codes ("UTAA", "UTAM", "O M D B")
 * - NATO phonetic alphabet ("Uniform Tango Alpha Mike" -> "UTAM")
 * - Russian/Turkmen/English airport city aliases ("Мары", "Ashgabat", "Aşgabat", "Туркменбаши", "Dubai")
 * - Hands-free navigation/data intents ("open NOTAMs", "compare", "TAF forecast", "runway wind", "refresh")
 */
object VoiceAerodromeCommandParser {

  private val natoPhonetic = mapOf(
    "alfa" to 'A', "alpha" to 'A', "альфа" to 'A',
    "bravo" to 'B', "браво" to 'B',
    "charlie" to 'C', "чарли" to 'C',
    "delta" to 'D', "дельта" to 'D',
    "echo" to 'E', "эхо" to 'E',
    "foxtrot" to 'F', "фокстрот" to 'F',
    "golf" to 'G', "гольф" to 'G',
    "hotel" to 'H', "отель" to 'H',
    "india" to 'I', "индия" to 'I',
    "juliet" to 'J', "juliett" to 'J', "джульетта" to 'J',
    "kilo" to 'K', "кило" to 'K',
    "lima" to 'L', "лима" to 'L',
    "mike" to 'M', "майк" to 'M',
    "november" to 'N', "новембер" to 'N',
    "oscar" to 'O', "оскар" to 'O',
    "papa" to 'P', "папа" to 'P',
    "quebec" to 'Q', "квебек" to 'Q',
    "romeo" to 'R', "ромео" to 'R',
    "sierra" to 'S', "сьерра" to 'S',
    "tango" to 'T', "танго" to 'T',
    "uniform" to 'U', "юниформ" to 'U',
    "victor" to 'V', "виктор" to 'V',
    "whiskey" to 'W', "виски" to 'W',
    "xray" to 'X', "x-ray" to 'X', "иксрей" to 'X',
    "yankee" to 'Y', "янки" to 'Y',
    "zulu" to 'Z', "зулу" to 'Z',
  )

  private val cityAliases: List<Pair<List<String>, String>> = listOf(
    listOf("мары", "mary", "utam") to "UTAM",
    listOf("ашхабад", "ашгабад", "ashgabat", "asgabat", "aşgabat", "utaa") to "UTAA",
    listOf("туркменбаши", "turkmenbashi", "türkmenbaşy", "turkmenbasy", "krasnovodsk", "utak") to "UTAK",
    listOf("дашогуз", "dashoguz", "daşoguz", "tashauz", "utat") to "UTAT",
    listOf("туркменабад", "туркменабат", "turkmenabat", "türkmenabat", "chardzhou", "utav") to "UTAV",
    listOf("балканабат", "balkanabat", "nebitdag", "utan") to "UTAN",
    listOf("керки", "kerki", "atamyrat", "utae") to "UTAE",
    listOf("дубай", "dubai", "omdb") to "OMDB",
    listOf("домодедово", "москва", "moscow", "domodedovo", "uudd") to "UUDD",
    listOf("шереметьево", "sheremetyevo", "uuee") to "UUEE",
    listOf("внуково", "vnukovo", "uuww") to "UUWW",
    listOf("стамбул", "istanbul", "ltfm") to "LTFM",
    listOf("ташкент", "tashkent", "uttt") to "UTTT",
    listOf("алматы", "almaty", "uaaa") to "UAAA",
    listOf("баку", "baku", "ubbb") to "UBBB",
    listOf("франкфурт", "frankfurt", "eddf") to "EDDF",
    listOf("лондон", "хитроу", "london", "heathrow", "egll") to "EGLL",
    listOf("нью-йорк", "нью йорк", "kennedy", "jfk", "kjfk") to "KJFK",
  )

  private val nonStationWords = setOf(
    "NOTAM", "METAR", "TAF", "OPEN", "SHOW", "WIND", "CITY", "LOAD", "AUTO",
    "SNOW", "TEMP", "NEXT", "PREV", "EXIT", "BACK", "MAIN", "HOME", "MENU",
  )

  fun parse(
    transcript: String,
    favoriteIcaos: List<String> = emptyList(),
  ): VoiceAerodromeCommandResult {
    val clean = transcript.trim().replace(Regex("\\s+"), " ")
    if (clean.isBlank()) {
      return VoiceAerodromeCommandResult(
        rawTranscript = transcript,
        normalizedQuery = "",
        resolvedIcao = null,
        matchedStation = null,
        action = VoiceAerodromeAction.UNKNOWN,
        summaryRu = "Ожидание голосовой команды…",
        summaryEn = "Waiting for voice command…",
        summaryTk = "Ses buýrugyna garaşylýar…",
      )
    }

    val lower = clean.lowercase(Locale.ROOT)
    val upper = clean.uppercase(Locale.US)

    // 1. Resolve ICAO (Phonetic -> Alias -> Catalog -> Direct 4-letter token)
    val resolvedIcao = resolvePhoneticIcao(lower)
      ?: resolveAliasIcao(lower)
      ?: resolveSpacedIcao(upper)
      ?: resolveDirectIcao(upper)
      ?: resolveCatalogMatch(clean, favoriteIcaos)

    val station = resolvedIcao?.let { AirportCatalog.findKnown(it) ?: AirportCatalog.findOrDefault(it) }

    // 2. Detect Dispatcher Action Intent
    val action = when {
      Regex("(NOTAM|НОТАМ|ИЗВЕЩЕН|DUÝDUR)").containsMatchIn(upper) ->
        VoiceAerodromeAction.OPEN_NOTAMS
      Regex("(COMPAR|СРАВН|DEŇEŞ|DENES|ALTERNATE|ЗАПАСН)").containsMatchIn(upper) ->
        VoiceAerodromeAction.OPEN_COMPARISON
      Regex("(TAF|FORECAST|ПРОГНОЗ|ÇAKLAM|CAKLAM)").containsMatchIn(upper) ->
        VoiceAerodromeAction.OPEN_TAF_FORECAST
      Regex("(TABL|ТАБЛИЦ|DECOD|РАСШИФР|SNOWTAM|RVR|ŞEMAL|RUNWAY WIND|CROSSWIND|БОКОВ)").containsMatchIn(upper) ->
        if (Regex("(CROSSWIND|БОКОВ|GAPDAL|RUNWAY)").containsMatchIn(upper)) {
          VoiceAerodromeAction.OPEN_RUNWAY_WIND
        } else {
          VoiceAerodromeAction.OPEN_METAR_TABLE
        }
      Regex("(REFRESH|UPDATE|ОБНОВ|TÄZELE|TAZELE)").containsMatchIn(upper) ->
        VoiceAerodromeAction.REFRESH_WEATHER
      resolvedIcao != null ->
        VoiceAerodromeAction.SWITCH_AIRPORT
      else -> VoiceAerodromeAction.UNKNOWN
    }

    val targetLabel = station?.let { "${it.icao} (${it.city})" } ?: resolvedIcao ?: clean
    val (ru, en, tk) = when (action) {
      VoiceAerodromeAction.SWITCH_AIRPORT -> Triple(
        "Аэродром: $targetLabel",
        "Aerodrome: $targetLabel",
        "Aerodrom: $targetLabel",
      )
      VoiceAerodromeAction.OPEN_NOTAMS -> Triple(
        "Открыть NOTAM${if (resolvedIcao != null) " ($resolvedIcao)" else ""}",
        "Open NOTAMs${if (resolvedIcao != null) " ($resolvedIcao)" else ""}",
        "NOTAM aç${if (resolvedIcao != null) " ($resolvedIcao)" else ""}",
      )
      VoiceAerodromeAction.OPEN_TAF_FORECAST -> Triple(
        "Прогноз TAF${if (resolvedIcao != null) " ($resolvedIcao)" else ""}",
        "TAF Forecast${if (resolvedIcao != null) " ($resolvedIcao)" else ""}",
        "TAF Çaklama${if (resolvedIcao != null) " ($resolvedIcao)" else ""}",
      )
      VoiceAerodromeAction.OPEN_METAR_TABLE -> Triple(
        "Таблица METAR/TAF${if (resolvedIcao != null) " ($resolvedIcao)" else ""}",
        "METAR/TAF Table${if (resolvedIcao != null) " ($resolvedIcao)" else ""}",
        "METAR/TAF Tablisasy${if (resolvedIcao != null) " ($resolvedIcao)" else ""}",
      )
      VoiceAerodromeAction.OPEN_COMPARISON -> Triple(
        "Сравнение аэродромов",
        "Compare Aerodromes",
        "Aerodromlary deňeşdir",
      )
      VoiceAerodromeAction.OPEN_RUNWAY_WIND -> Triple(
        "Расчёт ветра ВПП${if (resolvedIcao != null) " ($resolvedIcao)" else ""}",
        "Runway Wind Ops${if (resolvedIcao != null) " ($resolvedIcao)" else ""}",
        "UGZ şemal hasaby${if (resolvedIcao != null) " ($resolvedIcao)" else ""}",
      )
      VoiceAerodromeAction.REFRESH_WEATHER -> Triple(
        "Обновить сводку${if (resolvedIcao != null) " $resolvedIcao" else ""}",
        "Refresh weather${if (resolvedIcao != null) " $resolvedIcao" else ""}",
        "Howany täzele${if (resolvedIcao != null) " $resolvedIcao" else ""}",
      )
      VoiceAerodromeAction.UNKNOWN -> Triple(
        "Не распознан код аэропорта: «$clean»",
        "No aerodrome matched: \"$clean\"",
        "Aerodrom tapylmady: \"$clean\"",
      )
    }

    return VoiceAerodromeCommandResult(
      rawTranscript = transcript,
      normalizedQuery = resolvedIcao ?: clean,
      resolvedIcao = resolvedIcao,
      matchedStation = station,
      action = action,
      summaryRu = ru,
      summaryEn = en,
      summaryTk = tk,
    )
  }

  private fun resolvePhoneticIcao(lower: String): String? {
    val words = lower.split(Regex("[\\s,.;:!?-]+")).filter { it.isNotBlank() }
    val letters = StringBuilder()
    var streak = 0
    for (w in words) {
      val mapped = natoPhonetic[w]
      if (mapped != null) {
        letters.append(mapped)
        streak++
        if (streak == 4) {
          val candidate = letters.toString().takeLast(4)
          if (candidate !in nonStationWords) return candidate
        }
      } else {
        letters.clear()
        streak = 0
      }
    }
    return null
  }

  private fun resolveAliasIcao(lower: String): String? {
    for ((keys, icao) in cityAliases) {
      if (keys.any { k ->
          Regex("(?<![\\p{L}\\p{N}])${Regex.escape(k)}(?![\\p{L}\\p{N}])").containsMatchIn(lower)
        }
      ) {
        return icao
      }
    }
    return null
  }

  private fun resolveSpacedIcao(upper: String): String? {
    // e.g. "U T A A" -> "UTAA"
    val m = Regex("(?:^|\\s)([A-Z])\\s+([A-Z])\\s+([A-Z])\\s+([A-Z])(?:\\s|\$)").find(upper) ?: return null
    val code = "${m.groupValues[1]}${m.groupValues[2]}${m.groupValues[3]}${m.groupValues[4]}"
    return code.takeIf { it !in nonStationWords }
  }

  private fun resolveDirectIcao(upper: String): String? {
    val tokens = Regex("\\b([A-Z]{4})\\b").findAll(upper)
      .map { it.groupValues[1] }
      .filter { it !in nonStationWords }
      .toList()
    return tokens.firstOrNull { AirportCatalog.findKnown(it) != null } ?: tokens.firstOrNull()
  }

  private fun resolveCatalogMatch(query: String, favoriteIcaos: List<String>): String? {
    val words = query.split(Regex("\\s+")).filter { it.length >= 3 }
    for (w in words) {
      val hits = AirportCatalog.search(w, favoriteIcaos)
      if (hits.size == 1) return hits.first().icao
    }
    return null
  }
}
