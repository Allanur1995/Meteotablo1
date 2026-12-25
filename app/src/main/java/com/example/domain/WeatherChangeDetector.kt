package com.example.domain

import com.example.model.AirportStation
import com.example.model.AppLanguage
import com.example.model.DecodedWeather
import com.example.model.FavoriteWeatherSnapshot
import com.example.model.WeatherAlertConfig
import com.example.model.WeatherAlertSeverity
import com.example.model.WeatherChangeAlert
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.roundToInt

object WeatherChangeDetector {

  private val hazardCodes = listOf(
    "TS", "+RA", "+SN", "FZ", "SQ", "FC", "SS", "DS", "VA", "GR", "GS", "FG", "SHRA", "SHSN",
  )

  fun toSnapshot(
    weather: DecodedWeather,
    timestampMillis: Long = System.currentTimeMillis(),
  ): FavoriteWeatherSnapshot {
    return FavoriteWeatherSnapshot(
      icao = weather.stationIcao.trim().uppercase(),
      observationTimeUtc = weather.observationTimeUtc,
      windSpeedKt = weather.wind.speedKt,
      gustKt = weather.wind.gustKt,
      windDirectionDeg = weather.wind.directionDeg,
      visibilityMeters = weather.visibilityMeters,
      ceilingMeters = weather.ceilingMeters,
      weatherPhenomena = weather.weatherPhenomena,
      qnhHpa = weather.qnhHpa,
      rawMetar = weather.rawMetar,
      updatedAtMillis = timestampMillis,
    )
  }

  data class VfrMinimumStatus(
    val icao: String,
    val isBelowVfr: Boolean,
    val visibilityBelow: Boolean,
    val ceilingBelow: Boolean,
    val windAbove: Boolean,
    val currentVisMeters: Int?,
    val currentCeilFeet: Int?,
    val currentPeakWindKt: Int,
    val breachReasons: List<String>,
  )

  fun evaluateVfrMinimums(
    weather: DecodedWeather,
    config: WeatherAlertConfig,
    language: AppLanguage = AppLanguage.RU,
  ): VfrMinimumStatus {
    val curVis = if (weather.isCavok) 9999 else weather.visibilityMeters
    val curCeilFt = when {
      weather.isCavok -> null
      weather.ceilingFeet != null -> weather.ceilingFeet
      weather.ceilingMeters != null -> kotlin.math.round(weather.ceilingMeters * 3.28084).toInt()
      else -> null
    }
    val peakWindKt = maxOf(weather.wind.speedKt, weather.wind.gustKt ?: 0)

    val visBelow = !weather.isCavok && curVis != null && curVis < config.vfrMinVisibilityMeters
    val ceilBelow = !weather.isCavok && curCeilFt != null && curCeilFt < config.vfrMinCeilingFeet
    val windAbove = peakWindKt > config.vfrMaxWindKt

    val reasons = buildList {
      if (visBelow && curVis != null) {
        add(
          LocalizationManager.pick(
            language,
            "Ниже мин. ПВП (VFR): видимость $curVis м (< ${config.vfrMinVisibilityMeters} м)",
            "Below VFR min: visibility $curVis m (< ${config.vfrMinVisibilityMeters} m)",
            "VFR minimumyndan pes: görüş $curVis m (< ${config.vfrMinVisibilityMeters} m)",
          ),
        )
      }
      if (ceilBelow && curCeilFt != null) {
        add(
          LocalizationManager.pick(
            language,
            "Ниже мин. ПВП (VFR): ВНГО $curCeilFt ft (< ${config.vfrMinCeilingFeet} ft)",
            "Below VFR min: ceiling $curCeilFt ft (< ${config.vfrMinCeilingFeet} ft)",
            "VFR minimumyndan pes: aşaky araçäk $curCeilFt ft (< ${config.vfrMinCeilingFeet} ft)",
          ),
        )
      }
      if (windAbove) {
        val gustSuffix = weather.wind.gustKt?.let {
          LocalizationManager.pick(language, " (порывы $it kt)", " (gusts $it kt)", " (güýçl. $it kt)")
        }.orEmpty()
        add(
          LocalizationManager.pick(
            language,
            "Ветер выше ПВП (VFR): ${weather.wind.speedKt} kt$gustSuffix > ${config.vfrMaxWindKt} kt",
            "Wind above VFR min: ${weather.wind.speedKt} kt$gustSuffix > ${config.vfrMaxWindKt} kt",
            "Şemal VFR çäginden ýokary: ${weather.wind.speedKt} kt$gustSuffix > ${config.vfrMaxWindKt} kt",
          ),
        )
      }
    }

    return VfrMinimumStatus(
      icao = weather.stationIcao.trim().uppercase(),
      isBelowVfr = reasons.isNotEmpty(),
      visibilityBelow = visBelow,
      ceilingBelow = ceilBelow,
      windAbove = windAbove,
      currentVisMeters = curVis,
      currentCeilFeet = curCeilFt,
      currentPeakWindKt = peakWindKt,
      breachReasons = reasons,
    )
  }

  private fun evaluateSnapshotCategory(snapshot: FavoriteWeatherSnapshot): FlightCategory {
    val rawUpper = snapshot.rawMetar.uppercase()
    val peakWind = maxOf(snapshot.windSpeedKt, snapshot.gustKt ?: 0)
    if (rawUpper.contains("CAVOK")) {
      return if (peakWind >= 25) FlightCategory.MVFR else FlightCategory.VFR
    }
    val vis = snapshot.visibilityMeters
    val ceilingM = snapshot.ceilingMeters
    val rawTokens = rawUpper.split(" ")
    val hasSevereRawToken = rawTokens.any { tok ->
      tok.contains("TS") || tok.contains("SQ") || tok.contains("FC") || tok.contains("GR") ||
        tok == "FG" || tok == "+FG" || tok == "FZFG" ||
        tok.contains("SS") || tok.contains("DS") ||
        tok.startsWith("+SH") || tok.startsWith("+SN") || tok.startsWith("+RA")
    }
    return when {
      (vis != null && vis < 1500) || (ceilingM != null && ceilingM < 150) || hasSevereRawToken -> FlightCategory.IFR
      (vis != null && vis < 5000) || (ceilingM != null && ceilingM < 450) || peakWind >= 22 -> FlightCategory.MVFR
      else -> FlightCategory.VFR
    }
  }

  private fun bestRunwayCrosswindKt(
    station: AirportStation,
    windSpeedKt: Int,
    gustKt: Int?,
    windDirDeg: Int?,
    isVariable: Boolean,
  ): Pair<String, Double>? {
    val ends = station.allRunwayEnds()
    if (ends.isEmpty()) return null
    val peakKt = maxOf(windSpeedKt, gustKt ?: 0).toDouble()
    if (peakKt <= 0.0) return null
    if (isVariable || windDirDeg == null) {
      return ends.first().designator to peakKt
    }
    return ends.minByOrNull { end ->
      abs(peakKt * sin((windDirDeg - end.headingDeg) * PI / 180.0))
    }?.let { best ->
      val xw = abs(peakKt * sin((windDirDeg - best.headingDeg) * PI / 180.0))
      best.designator to xw
    }
  }

  private fun evaluateSnapshotVfr(
    snapshot: FavoriteWeatherSnapshot,
    config: WeatherAlertConfig,
  ): VfrMinimumStatus {
    val rawUpper = snapshot.rawMetar.uppercase()
    val isCavok = rawUpper.contains("CAVOK")
    val vis = if (isCavok) 9999 else snapshot.visibilityMeters
    val ceilFt = if (isCavok) null else snapshot.ceilingMeters?.let { kotlin.math.round(it * 3.28084).toInt() }
    val peakWindKt = maxOf(snapshot.windSpeedKt, snapshot.gustKt ?: 0)
    val visBelow = !isCavok && vis != null && vis < config.vfrMinVisibilityMeters
    val ceilBelow = !isCavok && ceilFt != null && ceilFt < config.vfrMinCeilingFeet
    val windAbove = peakWindKt > config.vfrMaxWindKt
    return VfrMinimumStatus(
      icao = snapshot.icao,
      isBelowVfr = visBelow || ceilBelow || windAbove,
      visibilityBelow = visBelow,
      ceilingBelow = ceilBelow,
      windAbove = windAbove,
      currentVisMeters = vis,
      currentCeilFeet = ceilFt,
      currentPeakWindKt = peakWindKt,
      breachReasons = emptyList(),
    )
  }

  fun evaluate(
    station: AirportStation,
    previous: FavoriteWeatherSnapshot?,
    current: DecodedWeather,
    config: WeatherAlertConfig,
    nowMillis: Long = System.currentTimeMillis(),
    isVfrMonitored: Boolean = true,
    language: AppLanguage = AppLanguage.RU,
  ): EvaluationResult {
    val nextSnapshot = toSnapshot(current, nowMillis)
    if (!config.enabled || !hasValidObservation(current)) {
      return EvaluationResult(alert = null, snapshot = if (hasValidObservation(current)) nextSnapshot else previous)
    }

    if (previous != null &&
      previous.observationTimeUtc == current.observationTimeUtc &&
      previous.rawMetar.trim() == current.rawMetar.trim()
    ) {
      return EvaluationResult(alert = null, snapshot = nextSnapshot)
    }

    val reasons = mutableListOf<String>()
    var isCritical = false

    val curVis = current.visibilityMeters
    val curCeil = current.ceilingMeters
    val curCeilFt = current.ceilingFeet ?: curCeil?.let { kotlin.math.round(it * 3.28084).toInt() }
    val curWindKt = current.wind.speedKt
    val curGustKt = current.wind.gustKt
    val curPhenom = current.weatherPhenomena.trim()
    val hasPhenom = curPhenom.isNotBlank() &&
      !curPhenom.equals("Без явлений", ignoreCase = true) &&
      !curPhenom.equals("Нет данных", ignoreCase = true)
    val rawUpper = current.rawMetar.uppercase()
    val hasSevereToken = hazardCodes.any { token -> rawUpper.contains(token) }

    val vfrStatus = if (config.vfrAlertsEnabled && isVfrMonitored) {
      evaluateVfrMinimums(current, config, language)
    } else {
      null
    }
    val prevVfrStatus = if (previous != null && config.vfrAlertsEnabled && isVfrMonitored) {
      evaluateSnapshotVfr(previous, config)
    } else {
      null
    }

    val curCategory = AirportMapProjection.evaluateFlightCategory(current)
    val prevCategory = previous?.let { evaluateSnapshotCategory(it) }
    val curBestXw = if (config.crosswindWarningEnabled) {
      bestRunwayCrosswindKt(
        station = station,
        windSpeedKt = curWindKt,
        gustKt = curGustKt,
        windDirDeg = current.wind.directionDeg,
        isVariable = current.wind.isVariable,
      )
    } else {
      null
    }
    val prevBestXw = if (previous != null && config.crosswindWarningEnabled) {
      bestRunwayCrosswindKt(
        station = station,
        windSpeedKt = previous.windSpeedKt,
        gustKt = previous.gustKt,
        windDirDeg = previous.windDirectionDeg,
        isVariable = previous.rawMetar.uppercase().contains("VRB"),
      )
    } else {
      null
    }
    val curXwExceeded = curBestXw != null && curBestXw.second > config.maxCrosswindKt + 0.05
    val prevXwExceeded = prevBestXw != null && prevBestXw.second > config.maxCrosswindKt + 0.05

    var hasCrosswindAlert = false
    var hasImcAlert = false

    if (previous == null) {
      // On first observation: alert on severe hazards, IMC/IFR, crosswind limit breach, or below VFR minimums.
      if (hasSevereToken) {
        val phenomText = if (hasPhenom) curPhenom else extractMatchedHazard(rawUpper)
        reasons.add(
          LocalizationManager.pick(
            language,
            "Опасные явления: $phenomText",
            "Severe weather: $phenomText",
            "Howply howa hadysasy: $phenomText",
          ),
        )
        isCritical = true
      }
      if (curXwExceeded && curBestXw != null) {
        val xwRounded = curBestXw.second.roundToInt()
        reasons.add(
          LocalizationManager.pick(
            language,
            "Боковой ветер ВПП ${curBestXw.first}: $xwRounded kt > лимита ${config.maxCrosswindKt} kt",
            "Crosswind RWY ${curBestXw.first}: $xwRounded kt > limit ${config.maxCrosswindKt} kt",
            "Gapdal şemal UGZ ${curBestXw.first}: $xwRounded kt > çäk ${config.maxCrosswindKt} kt",
          ),
        )
        hasCrosswindAlert = true
        isCritical = true
      }
      if (curCategory == FlightCategory.IFR) {
        reasons.add(
          LocalizationManager.pick(
            language,
            "Условия ППП (IFR/IMC)",
            "IFR (IMC) conditions",
            "IFR (IMC) şertleri",
          ),
        )
        hasImcAlert = true
        isCritical = true
      }
      if (vfrStatus != null && vfrStatus.isBelowVfr) {
        reasons.addAll(vfrStatus.breachReasons)
        if ((vfrStatus.currentVisMeters != null && vfrStatus.currentVisMeters < 1500) ||
          (vfrStatus.currentCeilFeet != null && vfrStatus.currentCeilFeet < 500) ||
          vfrStatus.currentPeakWindKt >= 30
        ) {
          isCritical = true
        }
      } else {
        if (curVis != null && curVis <= 1500) {
          reasons.add(
            LocalizationManager.pick(
              language,
              "Низкая видимость: $curVis м",
              "Low visibility: $curVis m",
              "Pes görüş: $curVis m",
            ),
          )
          isCritical = true
        }
        if (curCeil != null && curCeil <= 200) {
          reasons.add(
            LocalizationManager.pick(
              language,
              "Низкая ВНГО: $curCeilFt ft",
              "Low ceiling: $curCeilFt ft",
              "Pes aşaky araçäk: $curCeilFt ft",
            ),
          )
          isCritical = true
        }
        if (curWindKt >= 25 || (curGustKt != null && curGustKt >= 25)) {
          val gustSuffix = curGustKt?.let {
            LocalizationManager.pick(language, " (порывы $it kt)", " (gusts $it kt)", " (güýçl. $it kt)")
          }.orEmpty()
          reasons.add(
            LocalizationManager.pick(
              language,
              "Сильный ветер: $curWindKt kt$gustSuffix",
              "Strong wind: $curWindKt kt$gustSuffix",
              "Güýçli şemal: $curWindKt kt$gustSuffix",
            ),
          )
          isCritical = true
        }
      }
    } else {
      // 0a. Crosswind limit breach across configured runways
      if (curXwExceeded && curBestXw != null && (!prevXwExceeded || curBestXw.second - (prevBestXw?.second ?: 0.0) >= 3.0)) {
        val xwRounded = curBestXw.second.roundToInt()
        reasons.add(
          LocalizationManager.pick(
            language,
            "Превышен боковой ветер ВПП ${curBestXw.first}: $xwRounded kt > ${config.maxCrosswindKt} kt",
            "Crosswind limit exceeded RWY ${curBestXw.first}: $xwRounded kt > ${config.maxCrosswindKt} kt",
            "Gapdal şemal çäkden geçdi UGZ ${curBestXw.first}: $xwRounded kt > ${config.maxCrosswindKt} kt",
          ),
        )
        hasCrosswindAlert = true
        isCritical = true
      }

      // 0b. Flight category drop to IMC / IFR
      if (curCategory == FlightCategory.IFR && prevCategory != null && prevCategory != FlightCategory.IFR && prevCategory != FlightCategory.UNKNOWN) {
        reasons.add(
          LocalizationManager.pick(
            language,
            "Ухудшение до ППП (IFR): ${prevCategory.code}→IFR",
            "Dropped to IFR (IMC): ${prevCategory.code}→IFR",
            "IFR (IMC) derejesine düşdi: ${prevCategory.code}→IFR",
          ),
        )
        hasImcAlert = true
        isCritical = true
      }

      // 1. User-defined VFR minimums drop / worsening
      if (vfrStatus != null && vfrStatus.isBelowVfr) {
        val newlyBelowVfr = prevVfrStatus == null || !prevVfrStatus.isBelowVfr
        val worsenedVis = prevVfrStatus?.currentVisMeters != null &&
          vfrStatus.currentVisMeters != null &&
          vfrStatus.visibilityBelow &&
          prevVfrStatus.currentVisMeters - vfrStatus.currentVisMeters >= 300
        val worsenedCeil = prevVfrStatus?.currentCeilFeet != null &&
          vfrStatus.currentCeilFeet != null &&
          vfrStatus.ceilingBelow &&
          prevVfrStatus.currentCeilFeet - vfrStatus.currentCeilFeet >= 100
        if (newlyBelowVfr || worsenedVis || worsenedCeil) {
          reasons.addAll(vfrStatus.breachReasons)
          if ((vfrStatus.currentVisMeters != null && vfrStatus.currentVisMeters < 1500) ||
            (vfrStatus.currentCeilFeet != null && vfrStatus.currentCeilFeet < 500) ||
            vfrStatus.currentPeakWindKt >= 30
          ) {
            isCritical = true
          }
        }
      }

      // 2. Wind speed / gust changes
      val windDiff = abs(curWindKt - previous.windSpeedKt)
      val prevGust = previous.gustKt ?: 0
      if (windDiff >= config.windChangeThresholdKt) {
        val arrow = if (curWindKt > previous.windSpeedKt) "↑" else "↓"
        reasons.add(
          LocalizationManager.pick(
            language,
            "Ветер $arrow ${previous.windSpeedKt}→$curWindKt kt",
            "Wind $arrow ${previous.windSpeedKt}→$curWindKt kt",
            "Şemal $arrow ${previous.windSpeedKt}→$curWindKt kt",
          ),
        )
        if (curWindKt >= 25) isCritical = true
      }
      if (curGustKt != null && (curGustKt - prevGust >= config.windChangeThresholdKt || (prevGust == 0 && curGustKt >= 20))) {
        reasons.add(
          LocalizationManager.pick(
            language,
            "Порывы ветра до $curGustKt kt",
            "Wind gusts up to $curGustKt kt",
            "Şemal güýçlenmesi $curGustKt kt çenli",
          ),
        )
        if (curGustKt >= 25) isCritical = true
      }

      // 3. Wind direction shift at >= 10 kt
      val prevDir = previous.windDirectionDeg
      val curDir = current.wind.directionDeg
      if (prevDir != null && curDir != null && (curWindKt >= 10 || previous.windSpeedKt >= 10)) {
        val rawDiff = abs(curDir - prevDir)
        val angularDiff = minOf(rawDiff, 360 - rawDiff)
        if (angularDiff >= 45) {
          reasons.add(
            LocalizationManager.pick(
              language,
              "Сдвиг направления ветра ${prevDir.toString().padStart(3, '0')}°→${curDir.toString().padStart(3, '0')}°",
              "Wind shift ${prevDir.toString().padStart(3, '0')}°→${curDir.toString().padStart(3, '0')}°",
              "Şemal ugrunyň üýtgemegi ${prevDir.toString().padStart(3, '0')}°→${curDir.toString().padStart(3, '0')}°",
            ),
          )
        }
      }

      // 4. Visibility drop / recovery across operational thresholds
      val prevVis = previous.visibilityMeters
      if (curVis != null) {
        if (prevVis != null) {
          val droppedBelowThreshold = prevVis >= config.visibilityThresholdMeters && curVis < config.visibilityThresholdMeters
          val improvedAboveThreshold = prevVis < config.visibilityThresholdMeters && curVis >= config.visibilityThresholdMeters
          val sharpDrop = prevVis - curVis >= 2000 && curVis <= (prevVis * 0.6)
          if (droppedBelowThreshold || sharpDrop) {
            reasons.add(
              LocalizationManager.pick(
                language,
                "Ухудшение видимости ${prevVis}→$curVis м",
                "Visibility drop ${prevVis}→$curVis m",
                "Görüşiň peselmegi ${prevVis}→$curVis m",
              ),
            )
            if (curVis < 1500) isCritical = true
          } else if (improvedAboveThreshold && curVis - prevVis >= 1500) {
            reasons.add(
              LocalizationManager.pick(
                language,
                "Улучшение видимости ${prevVis}→$curVis м",
                "Visibility improved ${prevVis}→$curVis m",
                "Görüşiň gowulaşmagy ${prevVis}→$curVis m",
              ),
            )
          }
        } else if (curVis < config.visibilityThresholdMeters) {
          reasons.add(
            LocalizationManager.pick(
              language,
              "Ограниченная видимость: $curVis м",
              "Reduced visibility: $curVis m",
              "Çäkli görüş: $curVis m",
            ),
          )
          if (curVis < 1500) isCritical = true
        }
      }

      // 5. Ceiling (ВНГО) drop
      val prevCeil = previous.ceilingMeters
      if (curCeil != null && curCeilFt != null) {
        if (prevCeil != null) {
          val prevCeilFt = kotlin.math.round(prevCeil * 3.28084).toInt()
          val crossedBelow = prevCeil > config.ceilingThresholdMeters && curCeil <= config.ceilingThresholdMeters
          val sharpDrop = prevCeil - curCeil >= 200 && curCeil <= 600
          if (crossedBelow || sharpDrop) {
            reasons.add(
              LocalizationManager.pick(
                language,
                "Снижение ВНГО ${prevCeilFt}→$curCeilFt ft",
                "Ceiling drop ${prevCeilFt}→$curCeilFt ft",
                "Aşaky araçägiň peselmegi ${prevCeilFt}→$curCeilFt ft",
              ),
            )
            if (curCeil <= 150) isCritical = true
          }
        } else if (curCeil <= config.ceilingThresholdMeters) {
          reasons.add(
            LocalizationManager.pick(
              language,
              "Низкая ВНГО: $curCeilFt ft",
              "Low ceiling: $curCeilFt ft",
              "Pes aşaky araçäk: $curCeilFt ft",
            ),
          )
          if (curCeil <= 150) isCritical = true
        }
      }

      // 6. Weather phenomena changes
      val prevPhenom = previous.weatherPhenomena.trim()
      if (hasPhenom && !curPhenom.equals(prevPhenom, ignoreCase = true)) {
        reasons.add(
          LocalizationManager.pick(
            language,
            "Явления: $curPhenom",
            "Phenomena: $curPhenom",
            "Hadysalar: $curPhenom",
          ),
        )
        if (hasSevereToken) isCritical = true
      } else if (!hasPhenom && prevPhenom.isNotBlank() &&
        !prevPhenom.equals("Без явлений", ignoreCase = true) &&
        !prevPhenom.equals("Нет данных", ignoreCase = true)
      ) {
        reasons.add(
          LocalizationManager.pick(
            language,
            "Прекращение явлений ($prevPhenom)",
            "Phenomena cleared ($prevPhenom)",
            "Hadysalar gutardy ($prevPhenom)",
          ),
        )
      }

      // 7. QNH pressure jump
      val prevQnh = previous.qnhHpa
      val curQnh = current.qnhHpa
      if (prevQnh != null && curQnh != null && abs(curQnh - prevQnh) >= 4) {
        reasons.add(
          LocalizationManager.pick(
            language,
            "Давление QNH ${prevQnh}→$curQnh гПа",
            "QNH pressure ${prevQnh}→$curQnh hPa",
            "QNH basyşy ${prevQnh}→$curQnh gPa",
          ),
        )
      }
    }

    val dedupReasons = reasons.distinct()
    if (dedupReasons.isEmpty()) {
      return EvaluationResult(alert = null, snapshot = nextSnapshot)
    }

    val severity = if (isCritical) WeatherAlertSeverity.CRITICAL else WeatherAlertSeverity.WARNING
    val cleanIcao = station.icao.trim().uppercase()
    val localizedCity = station.localizedCity(language)
    val hasVfrReason = vfrStatus?.isBelowVfr == true && dedupReasons.any { it in vfrStatus.breachReasons }
    val title = when {
      hasCrosswindAlert -> LocalizationManager.pick(
        language,
        "Боковой ветер: $cleanIcao ($localizedCity)",
        "Crosswind Limit: $cleanIcao ($localizedCity)",
        "Gapdal şemal çägi: $cleanIcao ($localizedCity)",
      )
      hasImcAlert -> LocalizationManager.pick(
        language,
        "Ухудшение IMC/IFR: $cleanIcao ($localizedCity)",
        "IMC/IFR Drop: $cleanIcao ($localizedCity)",
        "IMC/IFR peselmegi: $cleanIcao ($localizedCity)",
      )
      hasVfrReason -> LocalizationManager.pick(
        language,
        "Минимум ПВП (VFR): $cleanIcao ($localizedCity)",
        "VFR Minimum: $cleanIcao ($localizedCity)",
        "VFR minimumy: $cleanIcao ($localizedCity)",
      )
      else -> "${severity.localizedLabel(language)}: $cleanIcao ($localizedCity)"
    }
    val summary = dedupReasons.joinToString(" · ")
    val alertId = "${cleanIcao}_${current.observationTimeUtc}_${abs(current.rawMetar.hashCode())}"
    val alert = WeatherChangeAlert(
      id = alertId,
      icao = cleanIcao,
      airportName = localizedCity.ifBlank { station.name },
      severity = severity,
      title = title,
      summary = summary,
      reasons = dedupReasons,
      observationTimeUtc = current.observationTimeUtc,
      rawMetar = current.rawMetar,
      timestampLocal = current.receivedTimeLocal.ifBlank { current.localObsTime },
      createdAtMillis = nowMillis,
      isRead = false,
    )
    return EvaluationResult(alert = alert, snapshot = nextSnapshot)
  }

  fun evaluateVfrBreachDirect(
    station: AirportStation,
    current: DecodedWeather,
    config: WeatherAlertConfig,
    nowMillis: Long = System.currentTimeMillis(),
    language: AppLanguage = AppLanguage.RU,
  ): WeatherChangeAlert? {
    if (!config.enabled || !config.vfrAlertsEnabled || !hasValidObservation(current)) return null
    val status = evaluateVfrMinimums(current, config, language)
    if (!status.isBelowVfr) return null
    val cleanIcao = station.icao.trim().uppercase()
    val localizedCity = station.localizedCity(language)
    val isCritical = (status.currentVisMeters != null && status.currentVisMeters < 1500) ||
      (status.currentCeilFeet != null && status.currentCeilFeet < 500) ||
      status.currentPeakWindKt >= 30
    val severity = if (isCritical) WeatherAlertSeverity.CRITICAL else WeatherAlertSeverity.WARNING
    val alertId = "${cleanIcao}_VFR_${current.observationTimeUtc}_${config.vfrMinVisibilityMeters}_${config.vfrMinCeilingFeet}_${config.vfrMaxWindKt}"
    return WeatherChangeAlert(
      id = alertId,
      icao = cleanIcao,
      airportName = localizedCity.ifBlank { station.name },
      severity = severity,
      title = LocalizationManager.pick(
        language,
        "Минимум ПВП (VFR): $cleanIcao ($localizedCity)",
        "VFR Minimum: $cleanIcao ($localizedCity)",
        "VFR minimumy: $cleanIcao ($localizedCity)",
      ),
      summary = status.breachReasons.joinToString(" · "),
      reasons = status.breachReasons,
      observationTimeUtc = current.observationTimeUtc,
      rawMetar = current.rawMetar,
      timestampLocal = current.receivedTimeLocal.ifBlank { current.localObsTime },
      createdAtMillis = nowMillis,
      isRead = false,
    )
  }

  private fun hasValidObservation(weather: DecodedWeather): Boolean {
    return weather.observationTimeUtc != "--:--Z" &&
      !weather.rawMetar.contains("нет данных", ignoreCase = true)
  }

  private fun extractMatchedHazard(rawUpper: String): String {
    return hazardCodes.firstOrNull { rawUpper.contains(it) } ?: "СМУ"
  }

  data class EvaluationResult(
    val alert: WeatherChangeAlert?,
    val snapshot: FavoriteWeatherSnapshot?,
  )
}
