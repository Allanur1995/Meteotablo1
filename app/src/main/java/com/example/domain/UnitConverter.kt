package com.example.domain

import com.example.model.CloudAltitudeUnit
import com.example.model.PressureUnit
import com.example.model.UnitSystem
import com.example.model.VisibilityUnit
import com.example.model.WindSpeedUnit
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

object UnitConverter {

  private const val KT_TO_MPS = 0.514444
  private const val KT_TO_KPH = 1.852
  private const val HPA_TO_INHG = 0.029530
  private const val HPA_TO_MMHG = 0.750062
  private const val ISA_LAPSE_FACTOR = 2.25577e-5
  private const val ISA_EXPONENT = 5.25588
  private const val METERS_TO_FEET = 3.28084

  fun resolveUnitSystem(windUnit: WindSpeedUnit, pressureUnit: PressureUnit): UnitSystem? {
    return when {
      windUnit == WindSpeedUnit.MPS && pressureUnit == PressureUnit.HPA -> UnitSystem.METRIC
      windUnit == WindSpeedUnit.KT && pressureUnit == PressureUnit.INHG -> UnitSystem.IMPERIAL
      else -> null
    }
  }

  fun resolveUnitSystem(
    windUnit: WindSpeedUnit,
    pressureUnit: PressureUnit,
    cloudAltitudeUnit: CloudAltitudeUnit,
    visibilityUnit: VisibilityUnit,
  ): UnitSystem? {
    return when {
      windUnit == WindSpeedUnit.MPS &&
        pressureUnit == PressureUnit.HPA &&
        cloudAltitudeUnit == CloudAltitudeUnit.METERS &&
        visibilityUnit == VisibilityUnit.METERS -> UnitSystem.METRIC
      windUnit == WindSpeedUnit.KT &&
        pressureUnit == PressureUnit.INHG &&
        cloudAltitudeUnit == CloudAltitudeUnit.FEET &&
        visibilityUnit == VisibilityUnit.STATUTE_MILES -> UnitSystem.IMPERIAL
      else -> null
    }
  }

  fun cycleWindUnit(current: WindSpeedUnit): WindSpeedUnit {
    return when (current) {
      WindSpeedUnit.KT -> WindSpeedUnit.MPS
      WindSpeedUnit.MPS -> WindSpeedUnit.KPH
      WindSpeedUnit.KPH -> WindSpeedUnit.KT
    }
  }

  fun cyclePressureUnit(current: PressureUnit): PressureUnit {
    return when (current) {
      PressureUnit.HPA -> PressureUnit.INHG
      PressureUnit.INHG -> PressureUnit.HPA
    }
  }

  fun cycleCloudAltitudeUnit(current: CloudAltitudeUnit): CloudAltitudeUnit {
    return when (current) {
      CloudAltitudeUnit.METERS -> CloudAltitudeUnit.FEET
      CloudAltitudeUnit.FEET -> CloudAltitudeUnit.METERS
    }
  }

  fun cycleVisibilityUnit(current: VisibilityUnit): VisibilityUnit {
    return when (current) {
      VisibilityUnit.METERS -> VisibilityUnit.STATUTE_MILES
      VisibilityUnit.STATUTE_MILES -> VisibilityUnit.METERS
    }
  }

  fun convertWindFromKnots(speedKt: Double, targetUnit: WindSpeedUnit): Double {
    return when (targetUnit) {
      WindSpeedUnit.KT -> speedKt
      WindSpeedUnit.MPS -> speedKt * KT_TO_MPS
      WindSpeedUnit.KPH -> speedKt * KT_TO_KPH
    }
  }

  fun convertWindFromKnots(speedKt: Int, targetUnit: WindSpeedUnit): Double {
    return convertWindFromKnots(speedKt.toDouble(), targetUnit)
  }

  fun convertMpsToKnots(mps: Double): Double = mps / KT_TO_MPS

  fun convertKnotsToMps(kt: Double): Double = kt * KT_TO_MPS

  fun convertKphToKnots(kph: Double): Double = kph / KT_TO_KPH

  fun convertWind(value: Double, from: WindSpeedUnit, to: WindSpeedUnit): Double {
    if (from == to) return value
    val kt = when (from) {
      WindSpeedUnit.KT -> value
      WindSpeedUnit.MPS -> convertMpsToKnots(value)
      WindSpeedUnit.KPH -> convertKphToKnots(value)
    }
    return convertWindFromKnots(kt, to)
  }

  fun formatWindSpeedValue(speedKt: Int, targetUnit: WindSpeedUnit): Int {
    return convertWindFromKnots(speedKt, targetUnit).roundToInt()
  }

  fun convertHpaToInHg(hpa: Int): Double = hpa * HPA_TO_INHG

  fun convertHpaToInHg(hpa: Double): Double = hpa * HPA_TO_INHG

  fun convertInHgToHpa(inHg: Double): Double = inHg / HPA_TO_INHG

  fun convertPressure(value: Double, from: PressureUnit, to: PressureUnit): Double {
    if (from == to) return value
    return when (from) {
      PressureUnit.HPA -> convertHpaToInHg(value)
      PressureUnit.INHG -> convertInHgToHpa(value)
    }
  }

  enum class PressureCalcUnit(val ruLabel: String, val enLabel: String, val tkLabel: String) {
    HPA("гПа", "hPa", "gPa"),
    INHG("inHg", "inHg", "inHg"),
    MMHG("мм", "mmHg", "mm.s.s.");

    fun localizedLabel(language: com.example.model.AppLanguage): String = when (language) {
      com.example.model.AppLanguage.RU -> ruLabel
      com.example.model.AppLanguage.EN -> enLabel
      com.example.model.AppLanguage.TK -> tkLabel
    }
  }

  fun convertHpaToMmHg(hpa: Int): Int = (hpa * HPA_TO_MMHG).roundToInt()

  fun convertHpaToMmHgDouble(hpa: Double): Double = hpa * HPA_TO_MMHG

  fun convertMmHgToHpa(mmHg: Double): Double = mmHg / HPA_TO_MMHG

  fun convertPressureToHpa(value: Double, unit: PressureCalcUnit): Double = when (unit) {
    PressureCalcUnit.HPA -> value
    PressureCalcUnit.INHG -> convertInHgToHpa(value)
    PressureCalcUnit.MMHG -> convertMmHgToHpa(value)
  }

  fun convertHpaToUnit(hpa: Double, target: PressureCalcUnit): Double = when (target) {
    PressureCalcUnit.HPA -> hpa
    PressureCalcUnit.INHG -> convertHpaToInHg(hpa)
    PressureCalcUnit.MMHG -> convertHpaToMmHgDouble(hpa)
  }

  fun convertPressureCalc(value: Double, from: PressureCalcUnit, to: PressureCalcUnit): Double {
    if (from == to) return value
    return convertHpaToUnit(convertPressureToHpa(value, from), to)
  }

  private val bulletinWindRegex = Regex(
    pattern = """(?:^|\s)(?:\d{3}|VRB)(\d{2,3})(?:G(\d{2,3}))?(KT|MPS|KMH|KPH)(?=\s|$)""",
    option = RegexOption.IGNORE_CASE,
  )

  fun extractFirstWindSpeedKt(rawBulletin: String?): Double? {
    if (rawBulletin.isNullOrBlank()) return null
    val match = bulletinWindRegex.find(rawBulletin.uppercase(Locale.US)) ?: return null
    val rawSpeed = match.groupValues[1].toDoubleOrNull() ?: return null
    return when (match.groupValues[3].uppercase(Locale.US)) {
      "MPS" -> convertMpsToKnots(rawSpeed)
      "KMH", "KPH" -> convertKphToKnots(rawSpeed)
      else -> rawSpeed
    }
  }

  fun applyCalculatorKey(
    current: String,
    key: String,
    allowNegative: Boolean = false,
    maxLength: Int = 8,
  ): String {
    return when (key) {
      "C" -> ""
      "⌫" -> if (current.isNotEmpty()) current.dropLast(1) else ""
      "." -> {
        if (current.contains('.') || current.contains(',')) current
        else if (current.isEmpty() || current == "-") "${current}0."
        else if (current.length < maxLength) "$current."
        else current
      }
      "-" -> {
        if (!allowNegative) current
        else if (current.startsWith("-")) current.drop(1)
        else if (current.length < maxLength) "-$current"
        else current
      }
      else -> {
        if (key.length == 1 && key[0].isDigit()) {
          if (current == "0") key
          else if (current.length < maxLength) "$current$key"
          else current
        } else {
          current
        }
      }
    }
  }

  data class QnhQfeConversionResult(
    val qnhHpa: Double,
    val qfeHpa: Double,
    val qnhInHg: Double,
    val qfeInHg: Double,
    val qnhMmHg: Int,
    val qfeMmHg: Int,
    val pressureAltitudeFeet: Int,
    val elevationMeters: Int,
  ) {
    val baricOffsetHpa: Double get() = qnhHpa - qfeHpa
  }

  fun computeQfeFromQnhHpa(qnhHpa: Double, elevationMeters: Int): Double {
    val ratio = (1.0 - ISA_LAPSE_FACTOR * elevationMeters).coerceIn(0.2, 1.5)
    return qnhHpa * ratio.pow(ISA_EXPONENT)
  }

  fun computeQnhFromQfeHpa(qfeHpa: Double, elevationMeters: Int): Double {
    val ratio = (1.0 - ISA_LAPSE_FACTOR * elevationMeters).coerceIn(0.2, 1.5)
    return qfeHpa / ratio.pow(ISA_EXPONENT)
  }

  fun computePressureAltitudeFeet(qnhHpa: Double, elevationMeters: Int): Int {
    val elevationFt = elevationMeters * METERS_TO_FEET
    val qnhRatio = (qnhHpa / 1013.25).coerceIn(0.5, 1.3)
    val deltaFt = 145366.45 * (1.0 - qnhRatio.pow(0.190284))
    return (elevationFt + deltaFt).roundToInt()
  }

  fun convertQnhQfe(
    pressureValue: Double,
    unit: PressureUnit,
    elevationMeters: Int,
    fromQnhToQfe: Boolean = true,
  ): QnhQfeConversionResult {
    val safeElev = elevationMeters.coerceIn(-500, 6000)
    val inputHpa = if (unit == PressureUnit.HPA) pressureValue else convertInHgToHpa(pressureValue)
    val qnhHpa = if (fromQnhToQfe) inputHpa else computeQnhFromQfeHpa(inputHpa, safeElev)
    val qfeHpa = if (fromQnhToQfe) computeQfeFromQnhHpa(inputHpa, safeElev) else inputHpa
    return QnhQfeConversionResult(
      qnhHpa = qnhHpa,
      qfeHpa = qfeHpa,
      qnhInHg = convertHpaToInHg(qnhHpa),
      qfeInHg = convertHpaToInHg(qfeHpa),
      qnhMmHg = convertHpaToMmHgDouble(qnhHpa).roundToInt(),
      qfeMmHg = convertHpaToMmHgDouble(qfeHpa).roundToInt(),
      pressureAltitudeFeet = computePressureAltitudeFeet(qnhHpa, safeElev),
      elevationMeters = safeElev,
    )
  }

  fun formatPressurePrimary(
    hpa: Int?,
    inHg: Double?,
    unit: PressureUnit,
    locale: Locale = Locale("ru"),
  ): Pair<String, String> {
    return when (unit) {
      PressureUnit.HPA -> (hpa?.toString() ?: "----") to unit.label
      PressureUnit.INHG -> {
        val resolvedInHg = inHg ?: hpa?.let { convertHpaToInHg(it) }
        val text = resolvedInHg?.let { String.format(locale, "%.2f", it) } ?: "--,--"
        text to unit.label
      }
    }
  }

  fun formatPressureSecondary(
    hpa: Int?,
    mmHg: Int?,
    inHg: Double?,
    activeUnit: PressureUnit,
    locale: Locale = Locale("ru"),
  ): String {
    val mmText = (mmHg ?: hpa?.let { convertHpaToMmHg(it) })?.toString() ?: "---"
    return when (activeUnit) {
      PressureUnit.HPA -> {
        val inText = (inHg ?: hpa?.let { convertHpaToInHg(it) })?.let { String.format(locale, "%.2f", it) } ?: "--,--"
        "$mmText мм.  ·  $inText дм."
      }
      PressureUnit.INHG -> {
        val hpaText = hpa?.toString() ?: "----"
        "$hpaText гПа  ·  $mmText мм."
      }
    }
  }

  fun metersToFeet(meters: Int): Int = (meters * METERS_TO_FEET).roundToInt()

  fun feetToMeters(feet: Int): Int = (feet / METERS_TO_FEET).roundToInt()

  fun formatElevation(elevationMeters: Int, pressureUnit: PressureUnit): String {
    val unit = if (pressureUnit == PressureUnit.HPA) CloudAltitudeUnit.METERS else CloudAltitudeUnit.FEET
    return formatElevation(elevationMeters, unit)
  }

  fun formatElevation(elevationMeters: Int, cloudAltitudeUnit: CloudAltitudeUnit): String {
    return if (cloudAltitudeUnit == CloudAltitudeUnit.METERS) {
      "$elevationMeters м"
    } else {
      "${metersToFeet(elevationMeters)} ft"
    }
  }

  fun formatCloudLayerHeight(
    baseMeters: Int,
    baseFeet: Int,
    cloudAltitudeUnit: CloudAltitudeUnit,
  ): String {
    return if (cloudAltitudeUnit == CloudAltitudeUnit.METERS) {
      val resolvedMeters = if (baseMeters > 0) baseMeters else feetToMeters(baseFeet)
      "$resolvedMeters м"
    } else {
      val resolvedFeet = if (baseFeet > 0) baseFeet else metersToFeet(baseMeters)
      "$resolvedFeet ft"
    }
  }

  fun formatCeilingValueAndUnit(
    ceilingMeters: Int?,
    ceilingFeet: Int?,
    isCavok: Boolean,
    pressureUnit: PressureUnit,
  ): Pair<String, String> {
    val unit = if (pressureUnit == PressureUnit.HPA) CloudAltitudeUnit.METERS else CloudAltitudeUnit.FEET
    return formatCeilingValueAndUnit(ceilingMeters, ceilingFeet, isCavok, unit)
  }

  fun formatCeilingValueAndUnit(
    ceilingMeters: Int?,
    ceilingFeet: Int?,
    isCavok: Boolean,
    cloudAltitudeUnit: CloudAltitudeUnit,
  ): Pair<String, String> {
    if (isCavok) {
      return "CAVOK" to cloudAltitudeUnit.label
    }
    return if (cloudAltitudeUnit == CloudAltitudeUnit.METERS) {
      val m = ceilingMeters ?: ceilingFeet?.let { feetToMeters(it) }
      (m?.toString() ?: "---") to "м"
    } else {
      val ft = ceilingFeet ?: ceilingMeters?.let { metersToFeet(it) }
      (ft?.toString() ?: "---") to "ft"
    }
  }

  fun formatRvrValueAndUnit(rvrMeters: Int?, pressureUnit: PressureUnit): Pair<String, String> {
    val unit = if (pressureUnit == PressureUnit.HPA) VisibilityUnit.METERS else VisibilityUnit.STATUTE_MILES
    return formatRvrValueAndUnit(rvrMeters, unit)
  }

  fun formatRvrValueAndUnit(rvrMeters: Int?, visibilityUnit: VisibilityUnit): Pair<String, String> {
    return if (visibilityUnit == VisibilityUnit.METERS) {
      (rvrMeters?.toString() ?: "----") to "м"
    } else {
      (rvrMeters?.let { metersToFeet(it).toString() } ?: "----") to "ft"
    }
  }

  fun formatVisibility(
    visibilityMeters: Int?,
    isCavok: Boolean,
    pressureUnit: PressureUnit,
    locale: Locale = Locale.US,
  ): Pair<String, String> {
    val unit = if (pressureUnit == PressureUnit.HPA) VisibilityUnit.METERS else VisibilityUnit.STATUTE_MILES
    return formatVisibility(visibilityMeters, isCavok, unit, locale)
  }

  fun formatVisibility(
    visibilityMeters: Int?,
    isCavok: Boolean,
    visibilityUnit: VisibilityUnit,
    locale: Locale = Locale.US,
  ): Pair<String, String> {
    if (isCavok || (visibilityMeters != null && visibilityMeters >= 9999)) {
      return if (visibilityUnit == VisibilityUnit.METERS) {
        (visibilityMeters?.toString() ?: "9999") to "м"
      } else {
        "≥ 6" to "SM"
      }
    }
    if (visibilityMeters == null) {
      return "----" to if (visibilityUnit == VisibilityUnit.METERS) "м" else "SM"
    }
    return if (visibilityUnit == VisibilityUnit.METERS) {
      visibilityMeters.toString() to "м"
    } else {
      val miles = visibilityMeters / 1609.34
      if (miles >= 1.0) {
        String.format(locale, "%.1f", miles) to "SM"
      } else {
        metersToFeet(visibilityMeters).toString() to "ft"
      }
    }
  }

  enum class LengthUnit(val label: String, val ruLabel: String, val tkLabel: String) {
    METERS("м", "Метры", "Metr"),
    FEET("ft", "Футы", "Fut"),
    KILOMETERS("km", "Километры", "Kilometr"),
    NAUTICAL_MILES("NM", "Морские мили", "Deňiz mili"),
    STATUTE_MILES("SM", "Сухопутные мили", "Gury ýer mili");

    fun localizedLabel(lang: com.example.model.AppLanguage): String = when (lang) {
      com.example.model.AppLanguage.RU -> ruLabel
      com.example.model.AppLanguage.EN -> label
      com.example.model.AppLanguage.TK -> tkLabel
    }
  }

  enum class AngleUnit(val label: String, val ruLabel: String, val tkLabel: String) {
    DEGREES("°", "Градусы", "Gradus"),
    RADIANS("rad", "Радианы", "Radian");

    fun localizedLabel(lang: com.example.model.AppLanguage): String = when (lang) {
      com.example.model.AppLanguage.RU -> ruLabel
      com.example.model.AppLanguage.EN -> label
      com.example.model.AppLanguage.TK -> tkLabel
    }
  }

  enum class SpeedCalcUnit(val label: String, val ruLabel: String, val tkLabel: String) {
    KNOTS("kt", "Узлы", "Uzyl"),
    MPS("m/s", "м/с", "m/s"),
    KPH("km/h", "км/ч", "km/sag"),
    MPH("mph", "миль/ч", "mil/sag");

    fun localizedLabel(lang: com.example.model.AppLanguage): String = when (lang) {
      com.example.model.AppLanguage.RU -> ruLabel
      com.example.model.AppLanguage.EN -> label
      com.example.model.AppLanguage.TK -> tkLabel
    }
  }

  fun convertLength(value: Double, from: LengthUnit, to: LengthUnit): Double {
    if (from == to) return value
    val meters = when (from) {
      LengthUnit.METERS -> value
      LengthUnit.FEET -> value * 0.3048
      LengthUnit.KILOMETERS -> value * 1000.0
      LengthUnit.NAUTICAL_MILES -> value * 1852.0
      LengthUnit.STATUTE_MILES -> value * 1609.344
    }
    return when (to) {
      LengthUnit.METERS -> meters
      LengthUnit.FEET -> meters / 0.3048
      LengthUnit.KILOMETERS -> meters / 1000.0
      LengthUnit.NAUTICAL_MILES -> meters / 1852.0
      LengthUnit.STATUTE_MILES -> meters / 1609.344
    }
  }

  fun convertAngle(value: Double, from: AngleUnit, to: AngleUnit): Double {
    if (from == to) return value
    return if (from == AngleUnit.DEGREES) {
      value * (kotlin.math.PI / 180.0)
    } else {
      value * (180.0 / kotlin.math.PI)
    }
  }

  fun convertSpeedAdvanced(value: Double, from: SpeedCalcUnit, to: SpeedCalcUnit): Double {
    if (from == to) return value
    val knots = when (from) {
      SpeedCalcUnit.KNOTS -> value
      SpeedCalcUnit.MPS -> value * 1.94384449
      SpeedCalcUnit.KPH -> value / 1.852
      SpeedCalcUnit.MPH -> value / 1.150779
    }
    return when (to) {
      SpeedCalcUnit.KNOTS -> knots
      SpeedCalcUnit.MPS -> knots / 1.94384449
      SpeedCalcUnit.KPH -> knots * 1.852
      SpeedCalcUnit.MPH -> knots * 1.150779
    }
  }

  enum class TemperatureUnit(val symbol: String, val ruLabel: String, val enLabel: String, val tkLabel: String) {
    CELSIUS("°C", "Цельсий (°C)", "Celsius (°C)", "Selsiý (°C)"),
    FAHRENHEIT("°F", "Фаренгейт (°F)", "Fahrenheit (°F)", "Farengeýt (°F)"),
    KELVIN("K", "Кельвин (K)", "Kelvin (K)", "Kelwin (K)");

    fun localizedLabel(lang: com.example.model.AppLanguage): String = when (lang) {
      com.example.model.AppLanguage.RU -> ruLabel
      com.example.model.AppLanguage.EN -> enLabel
      com.example.model.AppLanguage.TK -> tkLabel
    }
  }

  fun convertTemperature(value: Double, from: TemperatureUnit, to: TemperatureUnit): Double {
    if (from == to) return value
    val celsius = when (from) {
      TemperatureUnit.CELSIUS -> value
      TemperatureUnit.FAHRENHEIT -> (value - 32.0) * (5.0 / 9.0)
      TemperatureUnit.KELVIN -> value - 273.15
    }
    return when (to) {
      TemperatureUnit.CELSIUS -> celsius
      TemperatureUnit.FAHRENHEIT -> celsius * (9.0 / 5.0) + 32.0
      TemperatureUnit.KELVIN -> celsius + 273.15
    }
  }

  fun reciprocalCourse(degrees: Double): Double {
    val norm = ((degrees % 360.0) + 360.0) % 360.0
    val reciprocal = (norm + 180.0) % 360.0
    return if (reciprocal == 0.0) 360.0 else reciprocal
  }
}
