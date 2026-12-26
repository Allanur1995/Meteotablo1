package com.example.domain

import com.example.model.AppLanguage
import com.example.model.DecodedWeather
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.tan

enum class ApproachCategoryMinimum(
  val id: String,
  val label: String,
  val dhFeet: Int,
  val minVisibilityMeters: Int,
) {
  CAT_I("CAT_I", "CAT I", 200, 550),
  CAT_II("CAT_II", "CAT II", 100, 300),
  CAT_III("CAT_III", "CAT IIIA", 50, 200);

  val dhMeters: Float
    get() = dhFeet * 0.3048f

  /**
   * Distance in meters before the runway threshold where a 3.0° glideslope reaches this DH.
   */
  val gateDistanceBeforeThresholdM: Float
    get() = dhMeters / tan(Math.toRadians(3.0)).toFloat()
}

enum class WindShearRiskLevel {
  NONE,
  MODERATE,
  SEVERE,
}

data class CatMinimumEvaluation(
  val category: ApproachCategoryMinimum,
  val isVisibilityOk: Boolean,
  val isCeilingOk: Boolean,
  val currentVisMeters: Int?,
  val currentCeilingFeet: Int?,
) {
  val isAboveMinimums: Boolean
    get() = isVisibilityOk && isCeilingOk
}

data class WindShearEvaluation(
  val level: WindShearRiskLevel,
  val gustSpreadKt: Int,
  val hasRawWsToken: Boolean,
  val summaryRu: String,
  val summaryEn: String,
  val summaryTk: String,
) {
  val isActive: Boolean
    get() = level != WindShearRiskLevel.NONE

  fun localizedSummary(language: AppLanguage): String = when (language) {
    AppLanguage.RU -> summaryRu
    AppLanguage.EN -> summaryEn
    AppLanguage.TK -> summaryTk
  }
}

object Runway3dApproachAnalyzer {
  private val wsTokenRegex = Regex("""\bWS(?:\s+ALL\s+RWY|\s+RWY?\d{2}[LCR]?|\s+R\d{2}[LCR]?|LDG|TKOF|\b)""")

  fun evaluateCatMinimums(
    category: ApproachCategoryMinimum,
    weather: DecodedWeather,
  ): CatMinimumEvaluation {
    val vis = weather.visibilityMeters
    val exactLayerCeilingFt = weather.clouds
      .filter { it.cover == "BKN" || it.cover == "OVC" || it.cover == "VV" }
      .minOfOrNull { it.baseFeet }
    val ceilingFt = exactLayerCeilingFt
      ?: weather.ceilingMeters?.let { (it * 3.28084).roundToInt() }
    val visOk = vis == null || vis >= category.minVisibilityMeters
    val ceilOk = ceilingFt == null || ceilingFt >= category.dhFeet
    return CatMinimumEvaluation(
      category = category,
      isVisibilityOk = visOk,
      isCeilingOk = ceilOk,
      currentVisMeters = vis,
      currentCeilingFeet = ceilingFt,
    )
  }

  fun evaluateWindShear(weather: DecodedWeather): WindShearEvaluation {
    val upperRaw = weather.rawMetar.uppercase(Locale.US)
    val hasWs = wsTokenRegex.containsMatchIn(upperRaw)
    val wind = weather.wind
    val gustSpread = if (wind.gustKt != null && wind.gustKt > wind.speedKt) {
      wind.gustKt - wind.speedKt
    } else {
      0
    }
    val hasVarSector = wind.variableFromDeg != null && wind.variableToDeg != null && wind.speedKt >= 12
    val level = when {
      hasWs || gustSpread >= 15 -> WindShearRiskLevel.SEVERE
      gustSpread >= 10 || hasVarSector -> WindShearRiskLevel.MODERATE
      else -> WindShearRiskLevel.NONE
    }
    return when (level) {
      WindShearRiskLevel.SEVERE -> {
        val reasonRu = if (hasWs) "Код WS в METAR" else "Порывы +$gustSpread kt"
        val reasonEn = if (hasWs) "METAR WS reported" else "Gust spread +$gustSpread kt"
        val reasonTk = if (hasWs) "METAR-da WS bar" else "Güýçl. +$gustSpread kt"
        WindShearEvaluation(
          level = level,
          gustSpreadKt = gustSpread,
          hasRawWsToken = hasWs,
          summaryRu = "СИЛЬНЫЙ СДВИГ · $reasonRu",
          summaryEn = "SEVERE SHEAR · $reasonEn",
          summaryTk = "GÜÝÇLI SÜÝŞME · $reasonTk",
        )
      }
      WindShearRiskLevel.MODERATE -> {
        val reasonRu = if (gustSpread >= 10) "Порывы +$gustSpread kt" else "Переменный сектор"
        val reasonEn = if (gustSpread >= 10) "Gust spread +$gustSpread kt" else "Variable wind sector"
        val reasonTk = if (gustSpread >= 10) "Güýçl. +$gustSpread kt" else "Üýtg. şemal burçy"
        WindShearEvaluation(
          level = level,
          gustSpreadKt = gustSpread,
          hasRawWsToken = hasWs,
          summaryRu = "СДВИГ / ТУРБ. · $reasonRu",
          summaryEn = "SHEAR / TURB · $reasonEn",
          summaryTk = "SÜÝŞME / TURB. · $reasonTk",
        )
      }
      WindShearRiskLevel.NONE -> WindShearEvaluation(
        level = level,
        gustSpreadKt = gustSpread,
        hasRawWsToken = hasWs,
        summaryRu = "Сдвиг не прогнозируется",
        summaryEn = "No wind shear indicated",
        summaryTk = "Şemal süýşmesi ýok",
      )
    }
  }

  /**
   * Approximate required vertical speed (feet per minute, negative = descent) for a given
   * approach groundspeed in knots and glidepath angle in degrees.
   */
  fun computeGlidepathVerticalSpeedFpm(groundSpeedKt: Double, glideAngleDeg: Float): Int {
    val safeGs = groundSpeedKt.coerceAtLeast(30.0)
    val rad = Math.toRadians(glideAngleDeg.toDouble().coerceIn(0.5, 8.0))
    return -(safeGs * tan(rad) * 101.2686).roundToInt()
  }

  fun classifyGlideDeviation(glideAngleDeg: Float): Int = when {
    abs(glideAngleDeg - 3.0f) <= 0.25f -> 0
    glideAngleDeg > 3.25f -> 1
    else -> -1
  }
}
