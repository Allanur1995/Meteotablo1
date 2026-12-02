package com.example.model

import com.example.domain.UnitConverter
import kotlin.math.roundToInt

enum class SigmetHazardType(
  val code: String,
  val label: String,
  val isSevere: Boolean,
) {
  TS("TS", "Гроза / Конвекция", true),
  TURB("TURB", "Турбулентность", true),
  ICE("ICE", "Обледенение", true),
  VA("VA", "Вулканический пепел", true),
  MTW("MTW", "Горная волна", false),
  OTHER("SIGMET", "Опасное явление", false);

  fun localizedLabel(isEnglish: Boolean): String =
    localizedLabel(if (isEnglish) AppLanguage.EN else AppLanguage.RU)

  fun localizedLabel(language: AppLanguage): String = when (language) {
    AppLanguage.RU -> label
    AppLanguage.EN -> when (this) {
      TS -> "Thunderstorm / Convection"
      TURB -> "Turbulence"
      ICE -> "Icing"
      VA -> "Volcanic Ash"
      MTW -> "Mountain Wave"
      OTHER -> "Significant Weather"
    }
    AppLanguage.TK -> when (this) {
      TS -> "Ýyldyrym / Konweksiýa"
      TURB -> "Turbulentlik"
      ICE -> "Buzlama"
      VA -> "Wulkan küli"
      MTW -> "Dag tolkuny"
      OTHER -> "Howply hadysa"
    }
  }

  companion object {
    fun fromRaw(rawHazard: String?): SigmetHazardType {
      val up = rawHazard.orEmpty().trim().uppercase()
      return when {
        up.contains("TS") || up.contains("CONV") || up.contains("TC") -> TS
        up.contains("TURB") -> TURB
        up.contains("ICE") || up.contains("ICING") -> ICE
        up.contains("VA") || up.contains("ASH") -> VA
        up.contains("MTW") -> MTW
        else -> OTHER
      }
    }
  }
}

data class SigmetAlert(
  val id: String,
  val icaoId: String,
  val firName: String,
  val qualifier: String,
  val hazard: SigmetHazardType,
  val rawText: String,
  val validFromUtc: String,
  val validToUtc: String,
  val minAltitudeFt: Int?,
  val maxAltitudeFt: Int?,
  val distanceKm: Int?,
  val isAirmet: Boolean = false,
) {
  fun altitudeRangeLabel(pressureUnit: PressureUnit, language: AppLanguage = AppLanguage.RU): String {
    val lo = minAltitudeFt
    val hi = maxAltitudeFt
    if (lo == null && hi == null) {
      return when (language) {
        AppLanguage.RU -> "SFC / без огранич."
        AppLanguage.EN -> "SFC / unlimited"
        AppLanguage.TK -> "SFC / çäksiz"
      }
    }
    return if (pressureUnit == PressureUnit.HPA) {
      val meterUnit = if (language == AppLanguage.RU) "м" else "m"
      val loM = lo?.let { "${UnitConverter.feetToMeters(it)} $meterUnit" } ?: "SFC"
      val hiM = hi?.let { "${UnitConverter.feetToMeters(it)} $meterUnit" } ?: "UNL"
      "$loM – $hiM"
    } else {
      val loFt = lo?.let { if (it >= 10000) "FL${(it / 100.0).roundToInt()}" else "$it ft" } ?: "SFC"
      val hiFt = hi?.let { if (it >= 10000) "FL${(it / 100.0).roundToInt()}" else "$it ft" } ?: "UNL"
      "$loFt – $hiFt"
    }
  }
}
