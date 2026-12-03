package com.example

import com.example.data.AirportCatalog
import com.example.domain.AtisScriptGenerator
import com.example.domain.AviationBriefingSynthesizer
import com.example.domain.AviationWeatherParser
import com.example.domain.BrakingQuality
import com.example.domain.BrakingSimulationPreset
import com.example.domain.RouteVerdict
import com.example.domain.RouteWeatherAnalyzer
import com.example.domain.RunwayBrakingAnalyzer
import com.example.domain.UnitConverter
import com.example.domain.VoiceWeatherDictationParser
import com.example.domain.WindComponentAnalysisBuilder
import com.example.domain.WindTrendAnalyzer
import com.example.model.AppLanguage
import com.example.model.PressureUnit
import com.example.model.WeatherAlertConfig
import com.example.model.WindSpeedUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FlightOpsFeaturesTest {

  @Test
  fun `route weather analyzer computes great circle distance true course ETE and verdicts`() {
    val utam = AirportCatalog.findOrDefault("UTAM")
    val utaa = AirportCatalog.findOrDefault("UTAA")
    val utak = AirportCatalog.findOrDefault("UTAK")

    val clearDep = AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAM 031000Z 09010KT CAVOK 24/08 Q1018 NOSIG",
      rawTafInput = "TAF UTAM 030900Z 0312/0412 09010KT CAVOK",
      station = utam,
      sourceLabel = "test",
    )
    val clearDest = AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAA 031000Z 09015KT CAVOK 25/09 Q1017 NOSIG",
      rawTafInput = "TAF UTAA 030900Z 0312/0412 09012KT CAVOK",
      station = utaa,
      sourceLabel = "test",
    )
    val clearAlt = AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAK 031000Z 32008KT CAVOK 22/10 Q1019 NOSIG",
      rawTafInput = "TAF UTAK 030900Z 0312/0412 32008KT CAVOK",
      station = utak,
      sourceLabel = "test",
    )

    val goReport = RouteWeatherAnalyzer.analyze(
      depStation = utam,
      depWeather = clearDep,
      destStation = utaa,
      destWeather = clearDest,
      altStation = utak,
      altWeather = clearAlt,
      cruiseSpeedKt = 450,
      alertConfig = WeatherAlertConfig(crosswindWarningEnabled = true, maxCrosswindKt = 35),
      language = AppLanguage.EN,
    )
    // UTAM -> UTAA is roughly 300-340 km (~160-190 NM) heading ~280 deg (east-to-west)
    assertTrue("Expected UTAM->UTAA distanceKm in 250..400, got ${goReport.distanceKm}", goReport.distanceKm in 250.0..400.0)
    assertTrue("Expected westbound true course ~270..300, got ${goReport.trueCourseDeg}", goReport.trueCourseDeg in 260..305)
    assertTrue("Expected positive tailwind boost with 090 deg wind on ~280 course", goReport.enrouteWindComponentKt > 5.0)
    assertTrue("Ground speed ${goReport.groundSpeedKt} should exceed 450 kt cruise", goReport.groundSpeedKt > 450)
    assertTrue("Estimated minutes ${goReport.estimatedFlightMinutes} should be > 0", goReport.estimatedFlightMinutes > 0)
    assertEquals(RouteVerdict.GO, goReport.verdict)

    // Thunderstorm + IFR visibility + heavy crosswind at destination -> NO_GO
    val stormDest = AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAA 031030Z 21042G55KT 0400 +TSRA BKN004CB 20/19 Q1002",
      rawTafInput = "TAF UTAA 030900Z 0312/0412 21035KT 0800 TSRA",
      station = utaa,
      sourceLabel = "test",
    )
    val noGoReport = RouteWeatherAnalyzer.analyze(
      depStation = utam,
      depWeather = clearDep,
      destStation = utaa,
      destWeather = stormDest,
      altStation = utak,
      altWeather = clearAlt,
      cruiseSpeedKt = 450,
      alertConfig = WeatherAlertConfig(crosswindWarningEnabled = true, maxCrosswindKt = 25),
      language = AppLanguage.RU,
    )
    assertEquals(RouteVerdict.NO_GO, noGoReport.verdict)
    assertTrue(noGoReport.advisoryNotes.any { it.contains("UTAA") })
  }

  @Test
  fun `runway braking analyzer decodes MOTNE groups infers precipitation and supports presets`() {
    val utam = AirportCatalog.findOrDefault("UTAM")
    val wetWeather = AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAM 031000Z 35014KT 4000 -RA BKN012 12/10 Q1009 R35L/290538",
      rawTafInput = "TAF UTAM",
      station = utam,
      sourceLabel = "test",
    )

    val motneReport = RunwayBrakingAnalyzer.analyze(
      weather = wetWeather,
      primaryRunwayDesignator = "35L",
      preset = BrakingSimulationPreset.LIVE_METAR,
      language = AppLanguage.EN,
    )
    assertEquals("35L", motneReport.primaryState.runwayCode)
    assertEquals(0.38, motneReport.primaryState.frictionCoeff ?: 0.0, 0.001)
    assertEquals(4, motneReport.primaryState.rwycc)
    assertEquals(BrakingQuality.MEDIUM_TO_GOOD, motneReport.primaryState.quality)
    assertEquals("51–100%", motneReport.primaryState.extentLabel)
    assertEquals("5 mm", motneReport.primaryState.depthLabel)

    val cleared = RunwayBrakingAnalyzer.decodeToken("R88/CLRD//", language = AppLanguage.TK)
    assertEquals(6, cleared.rwycc)
    assertEquals(BrakingQuality.GOOD, cleared.quality)
    assertTrue(cleared.localizedDeposit(AppLanguage.TK).contains("CLRD"))

    val icyPreset = RunwayBrakingAnalyzer.analyze(
      weather = wetWeather,
      primaryRunwayDesignator = "35L",
      preset = BrakingSimulationPreset.COMPACT_SNOW_ICE,
      language = AppLanguage.RU,
    )
    assertTrue(icyPreset.primaryState.isSimulated)
    assertEquals(0.20, icyPreset.primaryState.frictionCoeff ?: 0.0, 0.001)
    assertEquals(1, icyPreset.primaryState.rwycc)
    assertEquals(BrakingQuality.POOR, icyPreset.primaryState.quality)

    // Precipitation inference fallback when MOTNE is absent
    val fzraWeather = AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAM 031100Z 35010KT 2000 FZRA OVC006 M02/M03 Q1005",
      rawTafInput = "TAF UTAM",
      station = utam,
      sourceLabel = "test",
    )
    val inferred = RunwayBrakingAnalyzer.analyze(
      weather = fzraWeather,
      primaryRunwayDesignator = "35L",
      preset = BrakingSimulationPreset.LIVE_METAR,
      language = AppLanguage.EN,
    )
    assertTrue(inferred.weatherInferredWetOrIce)
    assertEquals(0.28, inferred.primaryState.frictionCoeff ?: 0.0, 0.001)
    assertTrue(inferred.advisoryNote.contains("Precip estimate"))
  }

  @Test
  fun `atis script generator formats NATO info letter runway wind altimeter and braking`() {
    val utam = AirportCatalog.findOrDefault("UTAM")
    val weather = AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAM 031030Z 35015G24KT 8000 BKN025 18/09 Q1016 R35L/250238",
      rawTafInput = "TAF UTAM",
      station = utam,
      sourceLabel = "test",
    )
    val rwyCalc = AviationWeatherParser.calculateRunwayComponents(
      designator = "35L",
      runwayHeadingDeg = 354,
      wind = weather.wind,
      frictionCoeff = weather.frictionCoeff,
      rvrMeters = weather.rvrPrimaryMeters,
    )
    val braking = RunwayBrakingAnalyzer.analyze(weather, "35L", language = AppLanguage.EN)

    val broadcastEn = AtisScriptGenerator.generate(
      station = utam,
      weather = weather,
      infoLetter = 'd',
      activeRunway = rwyCalc,
      windUnit = WindSpeedUnit.KT,
      pressureUnit = PressureUnit.HPA,
      brakingReport = braking,
      language = AppLanguage.EN,
    )
    assertEquals('D', broadcastEn.infoLetter)
    assertEquals("Delta", broadcastEn.phoneticWord)
    assertTrue(broadcastEn.icaoSpeechText.contains("information Delta"))
    assertTrue(broadcastEn.icaoSpeechText.contains("one zero three zero Zulu"))
    assertTrue(broadcastEn.icaoSpeechText.contains("runway three five Left"))
    assertTrue(broadcastEn.icaoSpeechText.contains("QNH 1016 hectopascals"))
    assertTrue(broadcastEn.icaoSpeechText.contains("Runway condition code"))

    val broadcastTk = AtisScriptGenerator.generate(
      station = utam,
      weather = weather,
      infoLetter = 'B',
      activeRunway = rwyCalc,
      windUnit = WindSpeedUnit.MPS,
      pressureUnit = PressureUnit.HPA,
      brakingReport = braking,
      language = AppLanguage.TK,
    )
    assertTrue(broadcastTk.localizedDisplayText.contains("Maglumat B (Bravo)"))
    assertTrue(broadcastTk.localizedDisplayText.contains("UGZ ýagdaýy"))
    assertFalse(broadcastTk.localizedDisplayText.contains("Uçuşçy"))
  }

  @Test
  fun `aviation briefing synthesizer builds localized pilot briefing for RU EN and TK`() {
    val utam = AirportCatalog.findOrDefault("UTAM")
    val weather = AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAM 031200Z 35018G28KT 3000 TSRA BKN012CB 22/18 Q1008",
      rawTafInput = "TAF UTAM 031100Z 0312/0412 35015KT 6000 TEMPO 0312/0316 TSRA",
      station = utam,
      sourceLabel = "test",
    )
    val rwyCalc = AviationWeatherParser.calculateRunwayComponents(
      designator = "35L",
      runwayHeadingDeg = 354,
      wind = weather.wind,
      frictionCoeff = weather.frictionCoeff,
      rvrMeters = weather.rvrPrimaryMeters,
    )

    AppLanguage.entries.forEach { lang ->
      val text = AviationBriefingSynthesizer.buildPilotBriefing(
        station = utam,
        weather = weather,
        runwayCalc = rwyCalc,
        language = lang,
      )
      assertNotNull(text)
      assertTrue(text.contains("35L"))
      assertTrue(text.contains("1008"))
      assertTrue(text.contains("TEMPO"))
    }
  }

  @Test
  fun `wind component analysis builder computes chronological headwind crosswind and limit exceedances`() {
    val utam = AirportCatalog.findOrDefault("UTAM")
    val entries = listOf(
      com.example.model.WindHistoryEntry(
        observationTimeUtc = "09:00Z",
        speedKt = 10,
        gustKt = null,
        directionDeg = 354,
        rawMetar = "METAR UTAM 030900Z 35410KT CAVOK 20/08 Q1015",
        recordedAtMillis = 1000L,
      ),
      com.example.model.WindHistoryEntry(
        observationTimeUtc = "09:30Z",
        speedKt = 24,
        gustKt = 30,
        directionDeg = 84, // pure crosswind for RWY 354°
        rawMetar = "METAR UTAM 030930Z 08424G30KT CAVOK 20/08 Q1014",
        recordedAtMillis = 2000L,
      ),
      com.example.model.WindHistoryEntry(
        observationTimeUtc = "10:00Z",
        speedKt = 15,
        gustKt = null,
        directionDeg = 174, // direct tailwind for RWY 354°
        rawMetar = "METAR UTAM 031000Z 17415KT CAVOK 21/08 Q1013",
        recordedAtMillis = 3000L,
      ),
    )
    val summary = WindTrendAnalyzer.analyze("UTAM", entries)
    val cfg = com.example.model.WeatherAlertConfig(
      crosswindWarningEnabled = true,
      maxCrosswindKt = 20,
    )
    val series = WindComponentAnalysisBuilder.build(
      station = utam,
      runwayDesignator = "35L",
      runwayHeadingDeg = 354,
      windTrend = summary,
      weatherHistory24h = emptyList(),
      liveWeather = null,
      windUnit = WindSpeedUnit.KT,
      alertConfig = cfg,
    )
    assertEquals(3, series.points.size)
    assertEquals(10.0, series.points[0].headwindDisplay, 0.2)
    assertEquals(0.0, series.points[0].crosswindDisplay, 0.2)
    assertTrue(series.points[1].limitExceeded)
    assertEquals(24.0, series.points[1].crosswindDisplay, 0.2)
    assertTrue(series.points[2].isTailwind)
    assertEquals(-15.0, series.points[2].headwindDisplay, 0.2)
    assertEquals(1, series.crosswindLimitExceededCount)
  }

  @Test
  fun `voice weather dictation parser converts EN RU and TK spoken reports into valid METAR updates`() {
    val base = "METAR UTAM 031000Z 24008KT 9999 SCT030 20/10 Q1015 NOSIG"

    // English partial update (wind + visibility + BKN clouds + temp/dew + QNH)
    val enRes = VoiceWeatherDictationParser.parse(
      transcript = "wind 350 degrees 18 gust 25 knots visibility 8000 BKN 020 temp 22 dew 14 QNH 1016",
      baseMetar = base,
      stationIcao = "UTAM",
      preferredWindUnit = WindSpeedUnit.KT,
    )
    assertTrue(enRes.hasAnyUpdate)
    assertTrue(enRes.updatedMetar.contains("35018G25KT"))
    assertTrue(enRes.updatedMetar.contains("8000"))
    assertTrue(enRes.updatedMetar.contains("BKN020"))
    assertTrue(enRes.updatedMetar.contains("22/14"))
    assertTrue(enRes.updatedMetar.contains("Q1016"))
    val decodedEn = AviationWeatherParser.parse(enRes.updatedMetar, "TAF UTAM", AirportCatalog.findOrDefault("UTAM"), "voice")
    assertEquals(350, decodedEn.wind.directionDeg)
    assertEquals(18, decodedEn.wind.speedKt)
    assertEquals(25, decodedEn.wind.gustKt)
    assertEquals(8000, decodedEn.visibilityMeters)
    assertEquals(22, decodedEn.temperatureC)
    assertEquals(14, decodedEn.dewPointC)
    assertEquals(1016, decodedEn.qnhHpa)

    // Russian update preserving existing QNH while changing wind (MPS), minus temp & CAVOK
    val ruRes = VoiceWeatherDictationParser.parse(
      transcript = "ветер 270 10 порывы 15 м/с кавок температура минус 4 роса минус 9",
      baseMetar = base,
      stationIcao = "UTAM",
      preferredWindUnit = WindSpeedUnit.MPS,
    )
    assertTrue(ruRes.updatedMetar.contains("27010G15MPS"))
    assertTrue(ruRes.updatedMetar.contains("CAVOK"))
    assertTrue(ruRes.updatedMetar.contains("M04/M09"))
    assertTrue(ruRes.updatedMetar.contains("Q1015"))

    // Turkmen update
    val tkRes = VoiceWeatherDictationParser.parse(
      transcript = "şemal 120 14 görüş 4000 basyş 1011",
      baseMetar = base,
      stationIcao = "UTAM",
      preferredWindUnit = WindSpeedUnit.KT,
    )
    assertTrue(tkRes.updatedMetar.contains("12014KT"))
    assertTrue(tkRes.updatedMetar.contains("4000"))
    assertTrue(tkRes.updatedMetar.contains("Q1011"))
  }
}

