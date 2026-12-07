package com.example.domain

import com.example.model.AppLanguage
import com.example.model.DecodedWeather
import com.example.model.WeatherAlertConfig
import java.util.Locale

enum class BrakingSimulationPreset(
  val rawSuffix: String,
  val ruLabel: String,
  val enLabel: String,
  val tkLabel: String,
) {
  LIVE_METAR("", "Из METAR", "Live METAR", "METAR-dan"),
  DRY("090065", "Сухая (0.65)", "Dry (0.65)", "Gury (0.65)"),
  DAMP("150048", "Влажная (0.48)", "Damp (0.48)", "Çygly (0.48)"),
  WET_STANDING("250238", "Мокрая (0.38)", "Wet (0.38)", "Öl (0.38)"),
  SLUSH_SNOW("650528", "Слякоть (0.28)", "Slush (0.28)", "Palçykly gar (0.28)"),
  COMPACT_SNOW_ICE("790220", "Лёд / Снег (0.20)", "Ice (0.20)", "Buz (0.20)"),
  ;

  fun localizedLabel(lang: AppLanguage): String = LocalizationManager.pick(lang, ruLabel, enLabel, tkLabel)
}

enum class BrakingQuality(
  val ruLabel: String,
  val enLabel: String,
  val tkLabel: String,
  val rwyccDefault: Int,
  val stoppingFactor: String,
) {
  GOOD("Хорошее", "Good", "Gowy", 5, "1.0x"),
  MEDIUM_TO_GOOD("Выше среднего", "Medium-Good", "Ortadan gowy", 4, "1.2x"),
  MEDIUM("Среднее", "Medium", "Ortaça", 3, "1.45x"),
  MEDIUM_TO_POOR("Ниже среднего", "Medium-Poor", "Ortadan pes", 2, "1.8x"),
  POOR("Плохое", "Poor", "Erbet", 1, "2.4x"),
  UNRELIABLE("Критическое / Ненадёжное", "Nil / Unreliable", "Howply / Pes", 0, "3.2x+"),
  NOT_REPORTED("Не измерялось", "Not reported", "Ölçenmedi", 5, "1.0x"),
  ;

  fun localizedLabel(lang: AppLanguage): String = LocalizationManager.pick(lang, ruLabel, enLabel, tkLabel)
}

data class RunwaySurfaceState(
  val rawToken: String,
  val runwayCode: String,
  val depositEn: String,
  val depositRu: String,
  val depositTk: String,
  val extentLabel: String,
  val depthLabel: String,
  val frictionCoeff: Double?,
  val rwycc: Int?,
  val quality: BrakingQuality,
  val isSimulated: Boolean = false,
) {
  fun localizedDeposit(lang: AppLanguage): String = LocalizationManager.pick(lang, depositRu, depositEn, depositTk)

  fun summaryLine(lang: AppLanguage): String {
    val frictionTxt = frictionCoeff?.let { String.format(Locale.US, "μ %.2f", it) } ?: "μ --"
    val rwyccTxt = rwycc?.let { "RWYCC $it" } ?: "RWYCC --"
    return "$rwyccTxt · $frictionTxt · ${localizedDeposit(lang)} (${quality.localizedLabel(lang)})"
  }
}

data class RunwayBrakingReport(
  val primaryState: RunwaySurfaceState,
  val allStates: List<RunwaySurfaceState>,
  val weatherInferredWetOrIce: Boolean,
  val advisoryNote: String,
)

data class DispatcherBrakingRvrAlert(
  val isAlert: Boolean,
  val isCritical: Boolean,
  val snowtamBrakingAlert: Boolean,
  val rvrMinimumAlert: Boolean,
  val severityLabel: String,
  val reasons: List<String>,
  val worstRwycc: Int?,
  val minRvrMeters: Int?,
  val brakingReport: RunwayBrakingReport,
)

object RunwayBrakingAnalyzer {

  private val motneRegex = Regex("""\bR(\d{2}[LRC]?)/(CLRD|/{4}|\d{4})(\d{2}|//)(?=$|[\s=;,])""")

  fun evaluateDispatcherAlert(
    weather: DecodedWeather,
    primaryRunwayDesignator: String,
    alertConfig: WeatherAlertConfig,
    language: AppLanguage = AppLanguage.RU,
    preset: BrakingSimulationPreset = BrakingSimulationPreset.LIVE_METAR,
  ): DispatcherBrakingRvrAlert {
    val report = analyze(
      weather = weather,
      primaryRunwayDesignator = primaryRunwayDesignator,
      preset = preset,
      language = language,
    )
    val minRvr = listOfNotNull(weather.rvrPrimaryMeters, weather.rvrReciprocalMeters).minOrNull()
    val rvrBreach = (alertConfig.snowtamAlertsEnabled || alertConfig.tableAlertsEnabled) &&
      minRvr != null && minRvr <= alertConfig.rvrAlertMeters

    val allRwyccs = report.allStates.mapNotNull { it.rwycc }
    val worstRwycc = allRwyccs.minOrNull() ?: report.primaryState.rwycc
    val worstQuality = report.allStates.maxByOrNull { qOrder(it.quality) }?.quality ?: report.primaryState.quality
    val worstFriction = report.allStates.mapNotNull { it.frictionCoeff }.minOrNull() ?: report.primaryState.frictionCoeff
    val closedRwy = report.allStates.any {
      it.rawToken.contains("/99") || it.depthLabel.equals("Closed", true) ||
        it.depthLabel.equals("Закрыта", true) || it.depthLabel.equals("Ýapyk", true)
    }

    val rwyccBreach = alertConfig.snowtamAlertsEnabled && (
      closedRwy ||
        worstQuality in setOf(BrakingQuality.MEDIUM_TO_POOR, BrakingQuality.POOR, BrakingQuality.UNRELIABLE) ||
        (worstRwycc != null && worstRwycc <= alertConfig.minRwyccAlert) ||
        (worstFriction != null && worstFriction < 0.36) ||
        report.weatherInferredWetOrIce
      )

    val reasons = buildList {
      if (closedRwy) {
        add(LocalizationManager.pick(language, "ВПП закрыта (SNOWTAM 99)", "Runway closed (SNOWTAM 99)", "UGZ ýapyk (SNOWTAM 99)"))
      }
      if (rwyccBreach && !closedRwy) {
        val rwyccPart = worstRwycc?.let { "RWYCC $it" } ?: report.primaryState.quality.localizedLabel(language)
        val muPart = worstFriction?.let { String.format(Locale.US, " · μ %.2f", it) }.orEmpty()
        add(
          LocalizationManager.pick(
            language,
            "Низкое сцепление ВПП: $rwyccPart$muPart",
            "Low braking action: $rwyccPart$muPart",
            "Pes tormozlanma: $rwyccPart$muPart",
          ),
        )
      }
      if (rvrBreach && minRvr != null) {
        add(
          LocalizationManager.pick(
            language,
            "Низкий RVR: ${minRvr}м (порог ≤${alertConfig.rvrAlertMeters}м)",
            "Low RVR: ${minRvr}m (limit ≤${alertConfig.rvrAlertMeters}m)",
            "Pes RVR: ${minRvr}m (çäk ≤${alertConfig.rvrAlertMeters}m)",
          ),
        )
      }
    }

    val isCritical = closedRwy ||
      worstQuality in setOf(BrakingQuality.POOR, BrakingQuality.UNRELIABLE) ||
      (worstRwycc != null && worstRwycc <= 1) ||
      (minRvr != null && minRvr <= 350 && alertConfig.snowtamAlertsEnabled)

    val severityLabel = when {
      isCritical -> LocalizationManager.pick(language, "КРИТИЧЕСКИЙ SNOWTAM / RVR", "CRITICAL SNOWTAM / RVR", "HOWPLY SNOWTAM / RVR")
      rwyccBreach || rvrBreach -> LocalizationManager.pick(language, "ДИСПЕТЧЕР: SNOWTAM / RVR", "DISPATCH ALERT: SNOWTAM / RVR", "DISPETÇER DUÝDURYŞY: SNOWTAM / RVR")
      else -> LocalizationManager.pick(language, "ВПП И RVR В НОРМЕ", "RWY & RVR NORMAL", "UGZ WE RVR KADALY")
    }

    return DispatcherBrakingRvrAlert(
      isAlert = rwyccBreach || rvrBreach,
      isCritical = isCritical,
      snowtamBrakingAlert = rwyccBreach,
      rvrMinimumAlert = rvrBreach,
      severityLabel = severityLabel,
      reasons = reasons,
      worstRwycc = worstRwycc,
      minRvrMeters = minRvr,
      brakingReport = report,
    )
  }

  private fun qOrder(q: BrakingQuality): Int = when (q) {
    BrakingQuality.GOOD -> 0
    BrakingQuality.NOT_REPORTED -> 1
    BrakingQuality.MEDIUM_TO_GOOD -> 2
    BrakingQuality.MEDIUM -> 3
    BrakingQuality.MEDIUM_TO_POOR -> 4
    BrakingQuality.POOR -> 5
    BrakingQuality.UNRELIABLE -> 6
  }

  fun analyze(
    weather: DecodedWeather,
    primaryRunwayDesignator: String,
    preset: BrakingSimulationPreset = BrakingSimulationPreset.LIVE_METAR,
    language: AppLanguage = AppLanguage.RU,
  ): RunwayBrakingReport {
    if (preset != BrakingSimulationPreset.LIVE_METAR) {
      val simToken = "R$primaryRunwayDesignator/${preset.rawSuffix}"
      val parsedSim = decodeToken(simToken, isSimulated = true, language = language)
      val adv = buildAdvisory(parsedSim, weatherInferred = false, language = language)
      return RunwayBrakingReport(
        primaryState = parsedSim,
        allStates = listOf(parsedSim),
        weatherInferredWetOrIce = false,
        advisoryNote = adv,
      )
    }

    val raw = weather.rawMetar.uppercase(Locale.US)
    val matches = motneRegex.findAll(raw).toList()
    if (matches.isNotEmpty()) {
      val decoded = matches.map { m ->
        decodeToken(m.value, isSimulated = false, language = language)
      }
      val chosen = decoded.firstOrNull { it.runwayCode.equals(primaryRunwayDesignator, ignoreCase = true) }
        ?: decoded.first()
      val adv = buildAdvisory(chosen, weatherInferred = false, language = language)
      return RunwayBrakingReport(
        primaryState = chosen,
        allStates = decoded,
        weatherInferredWetOrIce = false,
        advisoryNote = adv,
      )
    }

    // No explicit MOTNE token in METAR -> infer condition from phenomena & temp
    val phen = weather.weatherPhenomena.uppercase(Locale.US) + " " + raw
    val freezing = phen.contains("FZ") || phen.contains("SN") || phen.contains("GR") || phen.contains("GS") ||
      ((weather.temperatureC ?: 15) <= 1 && (phen.contains("RA") || phen.contains("BR") || phen.contains("FG")))
    val wet = !freezing && (phen.contains("RA") || phen.contains("DZ") || phen.contains("SH") || phen.contains("TS"))
    val inferredCoeff = weather.frictionCoeff ?: when {
      freezing -> 0.28
      wet -> 0.40
      else -> 0.65
    }
    val inferredQuality = when {
      inferredCoeff >= 0.45 -> BrakingQuality.GOOD
      inferredCoeff >= 0.36 -> BrakingQuality.MEDIUM_TO_GOOD
      inferredCoeff >= 0.30 -> BrakingQuality.MEDIUM
      inferredCoeff >= 0.25 -> BrakingQuality.MEDIUM_TO_POOR
      else -> BrakingQuality.POOR
    }
    val inferredState = when {
      freezing -> RunwaySurfaceState(
        rawToken = "METAR ($primaryRunwayDesignator)",
        runwayCode = primaryRunwayDesignator,
        depositEn = "Probable frost / snow / ice contamination",
        depositRu = "Вероятна наледь / снег по осадкам",
        depositTk = "Buz / gar ähtimallygy (ygallar boýunça)",
        extentLabel = "--",
        depthLabel = "--",
        frictionCoeff = inferredCoeff,
        rwycc = inferredQuality.rwyccDefault,
        quality = inferredQuality,
      )
      wet -> RunwaySurfaceState(
        rawToken = "METAR ($primaryRunwayDesignator)",
        runwayCode = primaryRunwayDesignator,
        depositEn = "Probable wet runway (active precipitation)",
        depositRu = "Вероятно мокрая ВПП (идут осадки)",
        depositTk = "Öl UGZ ähtimallygy (ygal bar)",
        extentLabel = "51–100%",
        depthLabel = "--",
        frictionCoeff = inferredCoeff,
        rwycc = inferredQuality.rwyccDefault,
        quality = inferredQuality,
      )
      else -> RunwaySurfaceState(
        rawToken = "METAR ($primaryRunwayDesignator)",
        runwayCode = primaryRunwayDesignator,
        depositEn = "Dry / No contamination group in METAR",
        depositRu = "Сухая / Группа состояния ВПП в METAR отсутствует",
        depositTk = "Gury / METAR-da UGZ örtük topary ýok",
        extentLabel = "--",
        depthLabel = "0 mm",
        frictionCoeff = inferredCoeff,
        rwycc = 6,
        quality = BrakingQuality.GOOD,
      )
    }

    return RunwayBrakingReport(
      primaryState = inferredState,
      allStates = listOf(inferredState),
      weatherInferredWetOrIce = freezing || wet,
      advisoryNote = buildAdvisory(inferredState, weatherInferred = freezing || wet, language = language),
    )
  }

  fun decodeToken(
    token: String,
    isSimulated: Boolean = false,
    language: AppLanguage = AppLanguage.RU,
  ): RunwaySurfaceState {
    val clean = token.trim().uppercase(Locale.US)
    val match = motneRegex.matchEntire(clean)
    val rwyCode = match?.groupValues?.getOrNull(1) ?: "--"
    val statePart = match?.groupValues?.getOrNull(2) ?: "////"
    val frictionPart = match?.groupValues?.getOrNull(3) ?: "//"

    val (depRu, depEn, depTk, rwyccBase) = if (statePart == "CLRD") {
      Quad("Очищена и сухая (CLRD)", "Cleared and dry (CLRD)", "Arassalandy we gury (CLRD)", 6)
    } else {
      when (statePart.getOrNull(0)) {
        '0' -> Quad("Чисто и сухо", "Clear and dry", "Arassa we gury", 6)
        '1' -> Quad("Влажно", "Damp", "Çygly", 5)
        '2' -> Quad("Мокро или лужи воды", "Wet or water patches", "Öl ýa-da suw gölçeleri", 4)
        '3' -> Quad("Иней или изморозь", "Rime or frost", "Gyraw", 3)
        '4' -> Quad("Сухой снег", "Dry snow", "Gury gar", 3)
        '5' -> Quad("Мокрый снег", "Wet snow", "Öl gar", 2)
        '6' -> Quad("Слякоть", "Slush", "Palçykly gar", 2)
        '7' -> Quad("Лёд", "Ice", "Buz", 1)
        '8' -> Quad("Уплотнённый / укатанный снег", "Compacted / rolled snow", "Dykylan gar", 2)
        '9' -> Quad("Замёрзшие колеи и неровности", "Frozen ruts or ridges", "Doňan oýluklar", 1)
        else -> Quad("Состояние не указано", "Not reported", "Habar berilmedi", 5)
      }
    }

    val extentLabel = if (statePart == "CLRD") {
      "100%"
    } else {
      when (statePart.getOrNull(1)) {
        '1' -> "≤10%"
        '2' -> "11–25%"
        '5' -> "26–50%"
        '9' -> "51–100%"
        else -> "--"
      }
    }

    val depthLabel = if (statePart == "CLRD") {
      "0 mm"
    } else {
      val dd = statePart.drop(2).toIntOrNull()
      when {
        dd == null -> "--"
        dd == 0 -> "<1 mm"
        dd in 1..90 -> "$dd mm"
        dd == 92 -> "10 cm"
        dd == 93 -> "15 cm"
        dd == 94 -> "20 cm"
        dd == 95 -> "25 cm"
        dd == 96 -> "30 cm"
        dd == 97 -> "35 cm"
        dd == 98 -> "≥40 cm"
        dd == 99 -> LocalizationManager.pick(language, "Закрыта", "Closed", "Ýapyk")
        else -> "$dd"
      }
    }

    val (coeff, quality) = parseFriction(frictionPart, rwyccBase)
    val finalRwycc = when {
      statePart == "CLRD" -> 6
      quality == BrakingQuality.UNRELIABLE -> 0
      quality == BrakingQuality.POOR -> 1
      quality == BrakingQuality.MEDIUM_TO_POOR -> 2
      quality == BrakingQuality.MEDIUM -> 3
      quality == BrakingQuality.MEDIUM_TO_GOOD -> 4
      quality == BrakingQuality.GOOD && coeff != null && coeff >= 0.55 -> 6
      else -> rwyccBase
    }

    return RunwaySurfaceState(
      rawToken = clean,
      runwayCode = rwyCode,
      depositEn = depEn,
      depositRu = depRu,
      depositTk = depTk,
      extentLabel = extentLabel,
      depthLabel = depthLabel,
      frictionCoeff = coeff,
      rwycc = finalRwycc,
      quality = quality,
      isSimulated = isSimulated,
    )
  }

  private fun parseFriction(code: String, rwyccBase: Int): Pair<Double?, BrakingQuality> {
    if (code == "//" || code.isBlank()) {
      val fallbackQ = when (rwyccBase) {
        6, 5 -> BrakingQuality.GOOD
        4 -> BrakingQuality.MEDIUM_TO_GOOD
        3 -> BrakingQuality.MEDIUM
        2 -> BrakingQuality.MEDIUM_TO_POOR
        else -> BrakingQuality.POOR
      }
      return null to fallbackQ
    }
    val num = code.toIntOrNull() ?: return null to BrakingQuality.NOT_REPORTED
    return when {
      num == 99 -> null to BrakingQuality.UNRELIABLE
      num == 95 -> 0.45 to BrakingQuality.GOOD
      num == 94 -> 0.38 to BrakingQuality.MEDIUM_TO_GOOD
      num == 93 -> 0.33 to BrakingQuality.MEDIUM
      num == 92 -> 0.28 to BrakingQuality.MEDIUM_TO_POOR
      num == 91 -> 0.25 to BrakingQuality.POOR
      num in 40..90 -> (num / 100.0) to BrakingQuality.GOOD
      num in 36..39 -> (num / 100.0) to BrakingQuality.MEDIUM_TO_GOOD
      num in 30..35 -> (num / 100.0) to BrakingQuality.MEDIUM
      num in 26..29 -> (num / 100.0) to BrakingQuality.MEDIUM_TO_POOR
      num in 1..25 -> (num / 100.0) to BrakingQuality.POOR
      else -> 0.10 to BrakingQuality.UNRELIABLE
    }
  }

  private fun buildAdvisory(
    st: RunwaySurfaceState,
    weatherInferred: Boolean,
    language: AppLanguage,
  ): String {
    val prefix = if (st.isSimulated) {
      LocalizationManager.pick(language, "[ТЕСТ-ПРЕСЕТ] ", "[SIMULATED] ", "[SYNAG] ")
    } else if (weatherInferred) {
      LocalizationManager.pick(language, "[Оценка по осадкам] ", "[Precip estimate] ", "[Ygal çaklamasy] ")
    } else ""

    val guidance = when (st.quality) {
      BrakingQuality.GOOD -> LocalizationManager.pick(
        language,
        "Штатная посадочная дистанция (${st.quality.stoppingFactor}). Ограничений по сцеплению нет.",
        "Normal landing distance (${st.quality.stoppingFactor}). No braking restrictions.",
        "Adaty gonuş aralygy (${st.quality.stoppingFactor}). Sürtülme çäklendirmesi ýok.",
      )
      BrakingQuality.MEDIUM_TO_GOOD -> LocalizationManager.pick(
        language,
        "Увеличение пробега ~${st.quality.stoppingFactor}. Учитывайте торможение при боковом ветре.",
        "Landing roll ~${st.quality.stoppingFactor}. Monitor directional control with crosswind.",
        "Gonuş ylgawy ~${st.quality.stoppingFactor}. Gapdal şemalda dolandyryşa üns beriň.",
      )
      BrakingQuality.MEDIUM -> LocalizationManager.pick(
        language,
        "Среднее сцепление (~${st.quality.stoppingFactor}). Сниженный лимит бокового ветра, используйте реверс.",
        "Medium braking (~${st.quality.stoppingFactor}). Reduced crosswind limit; plan full reverse thrust.",
        "Ortaça tormozlanma (~${st.quality.stoppingFactor}). Gapdal şemal çägini azaldyň.",
      )
      BrakingQuality.MEDIUM_TO_POOR, BrakingQuality.POOR -> LocalizationManager.pick(
        language,
        "ВНИМАНИЕ: Скользкая ВПП (${st.quality.stoppingFactor})! Риск аквапланирования/юза, пересчитайте ФАП/LD.",
        "CAUTION: Slippery runway (${st.quality.stoppingFactor})! Aquaplaning/skid hazard; recalculate landing performance.",
        "ÜNS BERIŇ: Typançak UGZ (${st.quality.stoppingFactor})! Akwaýüzme howpy, gonuş aralygyny täzeden hasaplaň.",
      )
      BrakingQuality.UNRELIABLE -> LocalizationManager.pick(
        language,
        "КРИТИЧНО: Измерения ненадёжны (${st.quality.stoppingFactor}). Посадка требует особого допуска.",
        "CRITICAL: Braking nil/unreliable (${st.quality.stoppingFactor}). Consider diversion or hold.",
        "HOWPLY: Tormozlanma ygtybarsyz (${st.quality.stoppingFactor}). Ätiýaçlyk aerodromyna göz aýlaň.",
      )
      BrakingQuality.NOT_REPORTED -> LocalizationManager.pick(
        language,
        "Данные сцепления в сводке не указаны; запросите актуальный SNOWTAM/АТИС.",
        "Braking data omitted from METAR; check active ATIS or SNOWTAM.",
        "METAR-da sürtülme maglumaty ýok; ATIS ýa-da SNOWTAM barlaň.",
      )
    }
    return prefix + guidance
  }

  private data class Quad(val a: String, val b: String, val c: String, val d: Int)
}
