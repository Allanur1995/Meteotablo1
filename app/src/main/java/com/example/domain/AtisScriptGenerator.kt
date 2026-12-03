package com.example.domain

import com.example.model.AirportStation
import com.example.model.AppLanguage
import com.example.model.DecodedWeather
import com.example.model.PressureUnit
import com.example.model.RunwayCalculation
import com.example.model.WindSpeedUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

data class AtisBroadcast(
  val infoLetter: Char,
  val phoneticWord: String,
  val icaoSpeechText: String,
  val localizedDisplayText: String,
)

object AtisScriptGenerator {

  val natoPhonetics: Map<Char, String> = linkedMapOf(
    'A' to "Alpha",
    'B' to "Bravo",
    'C' to "Charlie",
    'D' to "Delta",
    'E' to "Echo",
    'F' to "Foxtrot",
    'G' to "Golf",
    'H' to "Hotel",
    'I' to "India",
    'J' to "Juliett",
    'K' to "Kilo",
    'L' to "Lima",
    'M' to "Mike",
    'N' to "November",
    'O' to "Oscar",
    'P' to "Papa",
    'Q' to "Quebec",
    'R' to "Romeo",
    'S' to "Sierra",
    'T' to "Tango",
    'U' to "Uniform",
    'V' to "Victor",
    'W' to "Whiskey",
    'X' to "X-ray",
    'Y' to "Yankee",
    'Z' to "Zulu",
  )

  fun phoneticFor(letter: Char): String =
    natoPhonetics[letter.uppercaseChar()] ?: "Alpha"

  fun generate(
    station: AirportStation,
    weather: DecodedWeather,
    infoLetter: Char,
    activeRunway: RunwayCalculation,
    windUnit: WindSpeedUnit = WindSpeedUnit.KT,
    pressureUnit: PressureUnit = PressureUnit.HPA,
    brakingReport: RunwayBrakingReport? = null,
    language: AppLanguage = AppLanguage.RU,
  ): AtisBroadcast {
    val cleanLetter = infoLetter.uppercaseChar().takeIf { it in 'A'..'Z' } ?: 'A'
    val phonetic = phoneticFor(cleanLetter)
    val obsDigits = weather.observationTimeUtc.filter { it.isDigit() }.takeLast(4).ifBlank { "0000" }
    val obsSpoken = obsDigits.map(::digitToEnWord).joinToString(" ")
    val runwaySpoken = speakRunwayDesignator(activeRunway.designator)

    val wind = weather.wind
    val windEn = when {
      wind.isCalm -> "Wind calm."
      wind.isVariable -> "Wind variable at ${wind.speedKt} knots."
      wind.directionDeg != null -> buildString {
        append("Wind ${speakThreeDigits(wind.directionDeg)} degrees at ${wind.speedKt} knots")
        if (wind.gustKt != null) append(", gusting ${wind.gustKt} knots")
        append(".")
      }
      else -> "Wind unavailable."
    }

    val visEn = when {
      weather.isCavok -> "CAVOK."
      weather.visibilityMeters != null && weather.visibilityMeters >= 10000 -> "Visibility one zero kilometers or more."
      weather.visibilityMeters != null -> "Visibility ${weather.visibilityMeters} meters."
      else -> "Visibility not reported."
    }

    val cloudsEn = when {
      weather.isCavok -> "No significant clouds."
      weather.clouds.isEmpty() -> "Sky clear."
      else -> "Clouds " + weather.clouds.joinToString(", ") { layer ->
        val cov = when (layer.cover.uppercase(Locale.US)) {
          "FEW" -> "few"
          "SCT" -> "scattered"
          "BKN" -> "broken"
          "OVC" -> "overcast"
          else -> layer.cover
        }
        val tokenUp = layer.rawToken.uppercase(Locale.US)
        val cb = when {
          tokenUp.endsWith("CB") -> " cumulonimbus"
          tokenUp.endsWith("TCU") -> " towering cumulus"
          else -> ""
        }
        "$cov$cb at ${layer.baseFeet} feet"
      } + "."
    }

    val tempEn = if (weather.temperatureC != null && weather.dewPointC != null) {
      "Temperature ${speakSignedInt(weather.temperatureC)}, dew point ${speakSignedInt(weather.dewPointC)}."
    } else {
      ""
    }

    val qnhEn = weather.qnhHpa?.let { hpa ->
      val inHg = weather.qnhInHg ?: UnitConverter.convertHpaToInHg(hpa.toDouble())
      "Altimeter QNH $hpa hectopascals, ${String.format(Locale.US, "%.2f", inHg)} inches."
    } ?: "QNH unavailable."

    val qfeEn = weather.qfeHpa?.let { "QFE $it hectopascals." }.orEmpty()

    val rwyCondEn = brakingReport?.primaryState?.let { st ->
      if (st.quality != BrakingQuality.NOT_REPORTED) {
        "Runway condition code ${st.rwycc ?: "--"}, surface ${st.depositEn}, braking action ${st.quality.enLabel}."
      } else ""
    }.orEmpty()

    val hazardsEn = if (weather.weatherPhenomena.isNotBlank() &&
      !weather.weatherPhenomena.contains("нет", ignoreCase = true) &&
      !weather.weatherPhenomena.contains("none", ignoreCase = true) &&
      !weather.weatherPhenomena.contains("ýok", ignoreCase = true)
    ) {
      "Significant weather: ${weather.weatherPhenomena}."
    } else ""

    val icaoSpeechText = listOf(
      "${station.name} information $phonetic, weather at $obsSpoken Zulu.",
      "Expect ILS or visual approach runway $runwaySpoken.",
      windEn,
      visEn,
      hazardsEn,
      cloudsEn,
      tempEn,
      "$qnhEn $qfeEn".trim(),
      rwyCondEn,
      "Advise on initial contact you have information $phonetic.",
    ).filter { it.isNotBlank() }.joinToString(" ")

    val unitLbl = windUnit.localizedLabel(language)
    val speedDisp = UnitConverter.formatWindSpeedValue(wind.speedKt, windUnit)
    val gustDisp = wind.gustKt?.let { UnitConverter.formatWindSpeedValue(it, windUnit) }
    val windLoc = when {
      wind.isCalm -> LocalizationManager.pick(language, "Штиль", "Calm", "Asuda")
      wind.isVariable -> "VRB $speedDisp $unitLbl"
      wind.directionDeg != null -> "${String.format(Locale.US, "%03d°", wind.directionDeg)} · $speedDisp${if (gustDisp != null) "G$gustDisp" else ""} $unitLbl"
      else -> "--"
    }
    val altLoc = when (pressureUnit) {
      PressureUnit.HPA -> "QNH ${weather.qnhHpa ?: "--"} ${PressureUnit.HPA.localizedLabel(language)} / QFE ${weather.qfeHpa ?: "--"}"
      PressureUnit.INHG -> "QNH ${weather.qnhInHg?.let { String.format(Locale.US, "%.2f", it) } ?: "--"} inHg"
    }

    val localizedDisplayText = when (language) {
      AppLanguage.RU -> buildString {
        append("${station.icao} (${station.localizedCity(language)}) · Информация $cleanLetter ($phonetic) · $obsDigits UTC\n")
        append("ВПП в работе: ${activeRunway.designator} (${String.format(Locale.US, "%03d°", activeRunway.headingDeg)})\n")
        append("Ветер: $windLoc · Видимость: ${if (weather.isCavok) "CAVOK" else "${weather.visibilityMeters ?: "--"} м"}\n")
        if (cloudsEn.isNotBlank()) append("Облачность: ${if (weather.clouds.isEmpty()) (if (weather.isCavok) "CAVOK" else "Ясно") else weather.clouds.joinToString { "${it.cover} ${UnitConverter.feetToMeters(it.baseFeet)}м" }}\n")
        append("Т/Td: ${weather.temperatureC ?: "--"}° / ${weather.dewPointC ?: "--"}°C · $altLoc\n")
        if (rwyCondEn.isNotBlank()) append("Состояние ВПП: ${brakingReport?.primaryState?.summaryLine(language)}\n")
        append("Подтвердите при первом выходе на связь: «Информация $phonetic получена».")
      }
      AppLanguage.EN -> icaoSpeechText
      AppLanguage.TK -> buildString {
        append("${station.icao} (${station.localizedCity(language)}) · Maglumat $cleanLetter ($phonetic) · $obsDigits UTC\n")
        append("Işleýän UGZ: ${activeRunway.designator} (${String.format(Locale.US, "%03d°", activeRunway.headingDeg)})\n")
        append("Şemal: $windLoc · Görüş: ${if (weather.isCavok) "CAVOK" else "${weather.visibilityMeters ?: "--"} m"}\n")
        append("T/Td: ${weather.temperatureC ?: "--"}° / ${weather.dewPointC ?: "--"}°C · $altLoc\n")
        if (rwyCondEn.isNotBlank()) append("UGZ ýagdaýy: ${brakingReport?.primaryState?.summaryLine(language)}\n")
        append("Ilkinji aragatnaşykda tassyklaň: «Maglumat $phonetic alyndy».")
      }
    }

    return AtisBroadcast(
      infoLetter = cleanLetter,
      phoneticWord = phonetic,
      icaoSpeechText = icaoSpeechText,
      localizedDisplayText = localizedDisplayText.trim(),
    )
  }

  private fun digitToEnWord(c: Char): String = when (c) {
    '0' -> "zero"
    '1' -> "one"
    '2' -> "two"
    '3' -> "three"
    '4' -> "four"
    '5' -> "five"
    '6' -> "six"
    '7' -> "seven"
    '8' -> "eight"
    '9' -> "niner"
    else -> c.toString()
  }

  private fun speakThreeDigits(deg: Int): String =
    String.format(Locale.US, "%03d", deg).map(::digitToEnWord).joinToString(" ")

  private fun speakRunwayDesignator(des: String): String {
    val digits = des.filter { it.isDigit() }.map(::digitToEnWord).joinToString(" ")
    val suffix = when (des.lastOrNull()?.uppercaseChar()) {
      'L' -> " Left"
      'R' -> " Right"
      'C' -> " Center"
      else -> ""
    }
    return "$digits$suffix".trim()
  }

  private fun speakSignedInt(v: Int): String =
    if (v < 0) "minus ${abs(v)}" else v.toString()
}
