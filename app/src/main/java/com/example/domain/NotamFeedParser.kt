package com.example.domain

import com.example.model.AirportStation
import com.example.model.AppLanguage
import com.example.model.NotamCategory
import com.example.model.NotamNotice
import com.example.model.NotamSeverity
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/**
 * Real-time NOTAM feed parser supporting:
 * - Standard ICAO / AFTN text NOTAM bulletins (Q/A/B/C/D/E/F/G fields)
 * - JSON / GeoJSON NOTAM APIs (FAA, Autorouter, institutional JSON envelopes)
 * - HTML-wrapped bulletins (strips HTML tags and extracts individual NOTAM blocks)
 *
 * Filters notices relevant to the selected aerodrome (plus affected active runways)
 * and highlights CRITICAL / IMPORTANT operational items for dashboard cards.
 */
object NotamFeedParser {

  private val idHeaderRegex = Regex(
    "(?:\\(\\s*)?([A-Z]\\d{3,4}/\\d{2}|\\d{2}/\\d{3,4})\\s+NOTAM([NRC])(?:\\s+([A-Z]\\d{3,4}/\\d{2}))?",
    RegexOption.IGNORE_CASE,
  )
  private val fieldQRegex = Regex("\\bQ\\)\\s*([^\\n\\r]+)")
  private val fieldARegex = Regex("\\bA\\)\\s*([A-Z]{4}(?:\\s+[A-Z]{4})*)")
  private val fieldBRegex = Regex("\\bB\\)\\s*(\\d{10})")
  private val fieldCRegex = Regex("\\bC\\)\\s*(\\d{10}(?:\\s*EST)?|PERM)")
  private val fieldDRegex = Regex("\\bD\\)\\s*([\\s\\S]*?)(?=\\b[EFG]\\)|\\z)")
  private val fieldERegex = Regex("\\bE\\)\\s*([\\s\\S]*?)(?=\\b[FG]\\)|CREATED:|SOURCE:|\\)\\s*(?:[A-Z]\\d{3,4}/\\d{2}|\\z)|\\z)")
  private val fieldFRegex = Regex("\\bF\\)\\s*([^\\n\\rG)]+)")
  private val fieldGRegex = Regex("\\bG\\)\\s*([^\\n\\r)]+)")
  private val rwyRegex = Regex("\\b(?:RWY|RUNWAY|ВПП)\\s*(\\d{2}[LRC]?(?:/\\d{2}[LRC]?)?)", RegexOption.IGNORE_CASE)

  fun parseFeed(
    rawFeed: String,
    station: AirportStation,
    sourceLabel: String = "NOTAM",
    language: AppLanguage = AppLanguage.RU,
    onlyRelevantToStation: Boolean = true,
  ): List<NotamNotice> {
    val clean = stripHtmlNoise(rawFeed).trim()
    if (clean.isBlank()) return emptyList()

    val parsed = if (clean.startsWith("{") || clean.startsWith("[")) {
      parseJsonFeed(clean, station, sourceLabel, language)
    } else {
      parseTextFeed(clean, station, sourceLabel, language)
    }

    val filtered = if (onlyRelevantToStation) {
      parsed.filter { it.isRelevantToSelectedStation }
    } else {
      parsed
    }

    return filtered
      .distinctBy { "${it.id}_${it.locationIcao}_${it.rawText.take(64)}" }
      .sortedWith(
        compareBy<NotamNotice>(
          { !it.isRelevantToSelectedStation },
          { severityRank(it.severity) },
          { !it.isImportantHighlight },
          { it.affectedRunways.isEmpty() },
          { it.id },
        ),
      )
  }

  private fun severityRank(sev: NotamSeverity): Int = when (sev) {
    NotamSeverity.CRITICAL -> 0
    NotamSeverity.HIGH -> 1
    NotamSeverity.INFO -> 2
  }

  private fun parseTextFeed(
    text: String,
    station: AirportStation,
    sourceLabel: String,
    language: AppLanguage,
  ): List<NotamNotice> {
    val matches = idHeaderRegex.findAll(text).toList()
    if (matches.isEmpty()) {
      return parseLineFallbackBlocks(text, station, sourceLabel, language)
    }

    val blocks = mutableListOf<String>()
    matches.forEachIndexed { idx, match ->
      val start = match.range.first
      val end = if (idx + 1 < matches.size) matches[idx + 1].range.first else text.length
      val block = text.substring(start, end).trim()
      if (block.length >= 16) blocks.add(block)
    }

    return blocks.mapNotNull { block ->
      parseSingleIcaoBlock(block, station, sourceLabel, language)
    }
  }

  private fun parseLineFallbackBlocks(
    text: String,
    station: AirportStation,
    sourceLabel: String,
    language: AppLanguage,
  ): List<NotamNotice> {
    // Handle domestic/FAA condensed NOTAM lines like "!UTAM 12/004 UTAM RWY 35L CLSD 2612070600-2612071800"
    val lines = text.lines()
      .map { it.trim() }
      .filter { line ->
        line.length >= 15 &&
          (line.contains("NOTAM", true) ||
            line.contains(station.icao, true) ||
            Regex("^!?[A-Z]{4}\\s+\\d{2}/\\d{3,4}\\b").containsMatchIn(line))
      }
    if (lines.isEmpty()) return emptyList()

    return lines.mapIndexed { idx, line ->
      val idMatch = Regex("(?:[A-Z]\\d{3,4}/\\d{2}|\\d{2}/\\d{3,4})").find(line)?.value
        ?: "NTM-${idx + 1}"
      val icaoMatch = Regex("\\b([A-Z]{4})\\b").findAll(line)
        .map { it.groupValues[1] }
        .firstOrNull { it !in setOf("NOTAM", "RWY", "CLSD", "PERM", "UTC") }
        ?: station.icao
      buildNotice(
        id = idMatch.uppercase(Locale.US),
        locationIcao = icaoMatch.uppercase(Locale.US),
        qCode = "",
        bodyE = line,
        validFromRaw = Regex("(\\d{10})-").find(line)?.groupValues?.getOrNull(1),
        validToRaw = Regex("-(\\d{10}|PERM)").find(line)?.groupValues?.getOrNull(1),
        lower = null,
        upper = null,
        schedule = null,
        rawText = line,
        station = station,
        sourceLabel = sourceLabel,
        language = language,
      )
    }
  }

  private fun parseJsonFeed(
    jsonText: String,
    station: AirportStation,
    sourceLabel: String,
    language: AppLanguage,
  ): List<NotamNotice> {
    val array = runCatching {
      when {
        jsonText.startsWith("[") -> JSONArray(jsonText)
        else -> {
          val obj = JSONObject(jsonText)
          obj.optJSONArray("items")
            ?: obj.optJSONArray("notams")
            ?: obj.optJSONArray("features")
            ?: obj.optJSONArray("data")
            ?: JSONArray()
        }
      }
    }.getOrNull() ?: return emptyList()

    val out = mutableListOf<NotamNotice>()
    for (i in 0 until array.length()) {
      val item = array.optJSONObject(i) ?: continue
      val core = item.optJSONObject("properties")
        ?.optJSONObject("coreNOTAMData")
        ?.optJSONObject("notam")
        ?: item.optJSONObject("coreNOTAMData")?.optJSONObject("notam")
        ?: item.optJSONObject("properties")
        ?: item

      val raw = sequenceOf(
        item.optString("properties_raw"),
        core.optString("all"),
        core.optString("rawText"),
        core.optString("icaoMessage"),
        core.optString("traditionalMessageFrom4thWord"),
        core.optString("text"),
        item.optString("text"),
      ).firstOrNull { it.isNotBlank() }?.trim().orEmpty()

      if (raw.contains("Q)") && raw.contains("E)")) {
        parseSingleIcaoBlock(raw, station, sourceLabel, language)?.let { out.add(it) }
        continue
      }

      val id = core.optString("number").ifBlank {
        core.optString("id").ifBlank { "NTM-${i + 1}" }
      }.trim()
      val loc = core.optString("icaoLocation").ifBlank {
        core.optString("location").ifBlank {
          core.optString("icaoId").ifBlank { station.icao }
        }
      }.trim().uppercase(Locale.US)
      val qCode = core.optString("qCode").ifBlank { core.optString("classification") }.trim()
      val body = core.optString("text").ifBlank { raw }.trim()
      if (body.isBlank()) continue

      out.add(
        buildNotice(
          id = id,
          locationIcao = loc,
          qCode = qCode,
          bodyE = body,
          validFromRaw = core.optString("effectiveStart").ifBlank { core.optString("validFrom") },
          validToRaw = core.optString("effectiveEnd").ifBlank { core.optString("validTo") },
          lower = core.optString("minimumFL").takeIf { it.isNotBlank() },
          upper = core.optString("maximumFL").takeIf { it.isNotBlank() },
          schedule = core.optString("schedule").takeIf { it.isNotBlank() },
          rawText = raw.ifBlank { "$id $loc: $body" },
          station = station,
          sourceLabel = sourceLabel,
          language = language,
        ),
      )
    }
    return out
  }

  private fun parseSingleIcaoBlock(
    block: String,
    station: AirportStation,
    sourceLabel: String,
    language: AppLanguage,
  ): NotamNotice? {
    val normalizedBlock = block.replace("\r\n", "\n").trim()
    val header = idHeaderRegex.find(normalizedBlock)
    val id = header?.groupValues?.getOrNull(1)?.uppercase(Locale.US)
      ?: Regex("([A-Z]\\d{3,4}/\\d{2})").find(normalizedBlock)?.value
      ?: return null

    // Ignore pure cancel confirmations with empty E) unless informative
    val notamKind = header?.groupValues?.getOrNull(2)?.uppercase(Locale.US) ?: "N"

    val qLine = fieldQRegex.find(normalizedBlock)?.groupValues?.getOrNull(1)?.trim().orEmpty()
    val qParts = qLine.split("/")
    val qCode = qParts.getOrNull(1)?.trim().orEmpty()
    val qLower = qParts.getOrNull(5)?.trim()?.takeIf { it.isNotBlank() }
    val qUpper = qParts.getOrNull(6)?.trim()?.takeIf { it.isNotBlank() }

    val aField = fieldARegex.find(normalizedBlock)?.groupValues?.getOrNull(1)?.trim().orEmpty()
    val locIcao = aField.split(Regex("\\s+")).firstOrNull()?.uppercase(Locale.US)
      ?: Regex("\\b(UT[A-Z]{2}|[A-Z]{4})\\b").find(qLine)?.value
      ?: station.icao

    val bRaw = fieldBRegex.find(normalizedBlock)?.groupValues?.getOrNull(1)
    val cRaw = fieldCRegex.find(normalizedBlock)?.groupValues?.getOrNull(1)
    val dRaw = fieldDRegex.find(normalizedBlock)?.groupValues?.getOrNull(1)?.replace(Regex("\\s+"), " ")?.trim()
    val eRaw = fieldERegex.find(normalizedBlock)?.groupValues?.getOrNull(1)?.replace(Regex("\\s+"), " ")?.trim()
      ?: normalizedBlock.substringAfter(")", "").trim()
    val fRaw = fieldFRegex.find(normalizedBlock)?.groupValues?.getOrNull(1)?.trim() ?: qLower
    val gRaw = fieldGRegex.find(normalizedBlock)?.groupValues?.getOrNull(1)?.trim() ?: qUpper

    val bodyText = if (notamKind == "C" && !eRaw.contains("CNL", true)) {
      "CNL: $eRaw"
    } else {
      eRaw
    }

    return buildNotice(
      id = id,
      locationIcao = locIcao,
      qCode = qCode,
      bodyE = bodyText,
      validFromRaw = bRaw,
      validToRaw = cRaw,
      lower = fRaw,
      upper = gRaw,
      schedule = dRaw,
      rawText = normalizedBlock,
      station = station,
      sourceLabel = sourceLabel,
      language = language,
      allStationsInAField = aField,
    )
  }

  private fun buildNotice(
    id: String,
    locationIcao: String,
    qCode: String,
    bodyE: String,
    validFromRaw: String?,
    validToRaw: String?,
    lower: String?,
    upper: String?,
    schedule: String?,
    rawText: String,
    station: AirportStation,
    sourceLabel: String,
    language: AppLanguage,
    allStationsInAField: String = "",
  ): NotamNotice {
    val cleanStationIcao = station.icao.trim().uppercase(Locale.US)
    val upperBody = bodyE.uppercase(Locale.US)
    val upperQ = qCode.uppercase(Locale.US)

    val affectedRunways = extractAffectedRunways(upperBody, station)
    val category = classifyCategory(upperQ, upperBody)
    val severity = classifySeverity(upperQ, upperBody, affectedRunways.isNotEmpty())

    val stationMatch = locationIcao.equals(cleanStationIcao, ignoreCase = true) ||
      allStationsInAField.uppercase(Locale.US).split(Regex("\\s+")).contains(cleanStationIcao) ||
      Regex("\\b$cleanStationIcao\\b").containsMatchIn(rawText.uppercase(Locale.US))

    val important = severity != NotamSeverity.INFO || affectedRunways.isNotEmpty()
    val headline = buildHeadline(category, severity, affectedRunways, upperBody, language)
    val validFromStr = formatNotamTimestamp(validFromRaw)
    val validToStr = formatNotamTimestamp(validToRaw)

    val summary = buildString {
      append(bodyE.take(180))
      if (bodyE.length > 180) append("…")
      if (!schedule.isNullOrBlank()) {
        append(" · D) $schedule")
      }
      if (!lower.isNullOrBlank() || !upper.isNullOrBlank()) {
        append(" · ${lower ?: "SFC"}–${upper ?: "UNL"}")
      }
    }

    return NotamNotice(
      id = id,
      locationIcao = locationIcao,
      qCode = upperQ,
      category = category,
      severity = severity,
      headline = headline,
      summary = summary,
      rawText = rawText,
      validFromUtc = validFromStr,
      validToUtc = validToStr,
      lowerLimit = lower,
      upperLimit = upper,
      scheduleText = schedule,
      affectedRunways = affectedRunways,
      isRelevantToSelectedStation = stationMatch,
      isImportantHighlight = important,
      sourceLabel = sourceLabel,
    )
  }

  private fun extractAffectedRunways(upperBody: String, station: AirportStation): List<String> {
    val found = linkedSetOf<String>()
    rwyRegex.findAll(upperBody).forEach { m ->
      val des = m.groupValues[1].uppercase(Locale.US)
      if (des.isNotBlank()) found.add(des)
    }
    station.runways.forEach { pair ->
      if (Regex("\\b${Regex.escape(pair.primaryDesignator)}\\b").containsMatchIn(upperBody)) {
        found.add(pair.primaryDesignator)
      }
      if (Regex("\\b${Regex.escape(pair.reciprocalDesignator)}\\b").containsMatchIn(upperBody)) {
        found.add(pair.reciprocalDesignator)
      }
    }
    return found.toList()
  }

  private fun classifyCategory(upperQ: String, upperBody: String): NotamCategory = when {
    upperQ.startsWith("QIC") || upperQ.startsWith("QIG") || upperQ.startsWith("QIL") ||
      upperQ.startsWith("QNV") || upperQ.startsWith("QND") ->
      NotamCategory.NAVAID_ILS

    upperQ.startsWith("QL") ->
      NotamCategory.LIGHTING

    upperQ.startsWith("QMR") || (upperQ.startsWith("QFA") && upperBody.contains("RWY")) ->
      NotamCategory.RUNWAY

    upperQ.startsWith("QOB") || upperQ.startsWith("QOL") ->
      NotamCategory.OBSTACLE_CRANE

    upperQ.startsWith("QMX") || upperQ.startsWith("QMA") || upperQ.startsWith("QMP") ->
      NotamCategory.TAXIWAY_APRON

    upperQ.startsWith("QR") || upperQ.startsWith("QW") || upperQ.startsWith("QA") ->
      NotamCategory.AIRSPACE_TFR

    Regex("\\b(ILS|LOC|LLZ|GP|GLIDE|VOR|DME|NDB|RVR EQPT)\\b").containsMatchIn(upperBody) ->
      NotamCategory.NAVAID_ILS

    Regex("\\b(PAPI|ALS|REIL|EDGE LGT|CENTERLINE LGT|LGT U/S|LIGHTS)\\b").containsMatchIn(upperBody) ->
      NotamCategory.LIGHTING

    Regex("\\b(RWY|RUNWAY|ВПП|TODA|TORA|LDA|ASDA)\\b").containsMatchIn(upperBody) ->
      NotamCategory.RUNWAY

    Regex("\\b(OBST|CRANE|TOWER|MAST|КРАН|ПРЕПЯТ)\\b").containsMatchIn(upperBody) ->
      NotamCategory.OBSTACLE_CRANE

    Regex("\\b(TWY|TAXIWAY|APRON|STAND|PARKING|РД|ПЕРРОН)\\b").containsMatchIn(upperBody) ->
      NotamCategory.TAXIWAY_APRON

    Regex("\\b(TFR|PROHIBITED|RESTRICTED|DANGER AREA|TEMPO RESERVED|AIRSPACE|MILITARY)\\b").containsMatchIn(upperBody) ->
      NotamCategory.AIRSPACE_TFR

    upperQ.startsWith("QF") ||
      Regex("\\b(AD CLSD|AERODROME|ATS|TWR|APP|METAR|FUEL|JET A1|FIRE CAT|RFFS)\\b").containsMatchIn(upperBody) ->
      NotamCategory.AERODROME_OPS

    else -> NotamCategory.OTHER
  }

  private fun classifySeverity(
    upperQ: String,
    upperBody: String,
    matchesStationRunway: Boolean,
  ): NotamSeverity {
    val isClosed = Regex("\\b(CLSD|CLOSED|SHUT|OUT OF SERVICE|AD CLSD|ЗАКРЫТ[АЫ]?)\\b").containsMatchIn(upperBody) ||
      upperQ.endsWith("LC") || upperQ.endsWith("XX")
    val isUnserviceable = Regex("\\b(U/S|UNSERVICEABLE|INOP|NOT AVBL|WITHDRAWN|SUSPENDED|НЕ РАБОТАЕТ)\\b").containsMatchIn(upperBody) ||
      upperQ.endsWith("AS") || upperQ.endsWith("AU")

    return when {
      isClosed && (matchesStationRunway || upperBody.contains("RWY") || upperBody.contains("AD ")) -> NotamSeverity.CRITICAL
      upperBody.contains("ILS") && isUnserviceable -> NotamSeverity.CRITICAL
      upperBody.contains("TFR") || upperBody.contains("PROHIBITED") || upperBody.contains("RFFS") && upperBody.contains("DOWNGRADED") -> NotamSeverity.CRITICAL
      isClosed || isUnserviceable || matchesStationRunway ||
        Regex("\\b(CRANE|OBST|WIP|DISPLACED THR|PAPI|REDUCED|SNOW|ICE|BRAKING|CURFEW)\\b").containsMatchIn(upperBody) -> NotamSeverity.HIGH
      else -> NotamSeverity.INFO
    }
  }

  private fun buildHeadline(
    category: NotamCategory,
    severity: NotamSeverity,
    affectedRunways: List<String>,
    upperBody: String,
    language: AppLanguage,
  ): String {
    val rwyPart = if (affectedRunways.isNotEmpty()) " ${affectedRunways.joinToString("/")}" else ""
    val actionHint = when {
      Regex("\\b(CLSD|CLOSED|ЗАКРЫТ)\\b").containsMatchIn(upperBody) ->
        LocalizationManager.pick(language, "ЗАКРЫТО", "CLOSED", "ÝAPYK")
      Regex("\\b(U/S|UNSERVICEABLE|INOP)\\b").containsMatchIn(upperBody) ->
        LocalizationManager.pick(language, "НЕ РАБОТАЕТ (U/S)", "UNSERVICEABLE", "IŞLEMEÝÄR (U/S)")
      Regex("\\b(CRANE|OBST)\\b").containsMatchIn(upperBody) ->
        LocalizationManager.pick(language, "ПРЕПЯТСТВИЕ", "OBSTACLE", "PÄSGELÇILIK")
      Regex("\\b(WIP|MAINT)\\b").containsMatchIn(upperBody) ->
        LocalizationManager.pick(language, "РАБОТЫ (WIP)", "WORK IN PROG.", "ABATLAÝYŞ (WIP)")
      Regex("\\b(DISPLACED|REDUCED)\\b").containsMatchIn(upperBody) ->
        LocalizationManager.pick(language, "ОГРАНИЧЕНИЕ", "RESTRICTED", "ÇÄKLENDIRME")
      else -> severity.localizedLabel(language)
    }
    return "${category.localizedLabel(language)}$rwyPart · $actionHint"
  }

  private fun formatNotamTimestamp(raw: String?): String {
    val clean = raw.orEmpty().trim().uppercase(Locale.US)
    if (clean.isBlank()) return "--"
    if (clean == "PERM") return "PERM"
    val est = if (clean.contains("EST")) " EST" else ""
    val digits = clean.filter { it.isDigit() }
    if (digits.length >= 10) {
      val mm = digits.substring(2, 4)
      val dd = digits.substring(4, 6)
      val hh = digits.substring(6, 8)
      val min = digits.substring(8, 10)
      return "$dd/$mm $hh:${min}Z$est"
    }
    return clean
  }

  private fun stripHtmlNoise(raw: String): String {
    if (!raw.contains("<")) return raw
    return raw
      .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
      .replace(Regex("</?(?:pre|p|div|tr|td|li)>", RegexOption.IGNORE_CASE), "\n")
      .replace(Regex("<[^>]+>"), " ")
      .replace("&nbsp;", " ")
      .replace("&amp;", "&")
      .replace("&lt;", "<")
      .replace("&gt;", ">")
  }
}
