package com.example

import android.content.Context
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.data.AirportCatalog
import com.example.data.AirportRunwaysSerializer
import com.example.data.AutoRefreshInterval
import com.example.data.InMemoryUnitPreferencesStorage
import com.example.data.SharedPreferencesAirportRunwaysStorage
import com.example.data.WeatherRadarRepository
import com.example.domain.AviationWeatherParser
import com.example.domain.D3TrendsChartDataBuilder
import com.example.domain.DispatcherBriefingHelper
import com.example.domain.FlightCategory
import com.example.domain.UnitConverter
import com.example.model.AircraftTypePreset
import com.example.model.PressureUnit
import com.example.model.WeatherAlertConfig
import com.example.model.WeatherHistoryEntry
import com.example.model.WindSpeedUnit
import com.example.network.AviationWeatherNetworkManager
import com.example.ui.MeteoTabloScreen
import com.example.ui.WeatherRadarScreen
import com.example.ui.components.DispatcherBriefingCard
import com.example.ui.components.RunwayManagerDialog
import com.example.ui.components.SigmetAlertsDialog
import com.example.ui.theme.MeteoTabloTheme
import com.example.viewmodel.MeteoViewModel
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NewFeaturesTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `default auto refresh interval is 60 seconds and main board displays 60s badge`() {
    val vm = MeteoViewModel(
      unitPreferencesStorage = InMemoryUnitPreferencesStorage(),
      autoFetch = false,
    )
    assertEquals(1, AutoRefreshInterval.ONE_MIN.minutes)
    assertEquals("60с", AutoRefreshInterval.ONE_MIN.shortLabel)
    assertEquals(1, vm.uiState.value.autoRefreshIntervalMinutes)
    assertTrue(vm.uiState.value.autoRefreshEnabled)

    composeTestRule.setContent {
      MeteoTabloTheme(isNightMode = false) {
        MeteoTabloScreen(viewModel = vm, onFullscreenChanged = {})
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("toolbar_auto_refresh_badge")
      .performScrollTo()
      .assertTextContains("АВТО 60с")
  }

  @Test
  fun `aircraft presets include B737 B738 B773 and crosswind limit checks work`() {
    assertEquals(35, AircraftTypePreset.B737.defaultMaxCrosswindKt)
    assertEquals(36, AircraftTypePreset.B738.defaultMaxCrosswindKt)
    assertEquals(38, AircraftTypePreset.B773.defaultMaxCrosswindKt)

    val cfg = WeatherAlertConfig(
      crosswindWarningEnabled = true,
      aircraftTypeId = AircraftTypePreset.B738.id,
      maxCrosswindKt = AircraftTypePreset.B738.defaultMaxCrosswindKt,
    )
    assertEquals("B738", cfg.resolvedAircraftName())
    assertFalse(cfg.isCrosswindExceeded(34.0))
    assertTrue(cfg.isCrosswindExceeded(37.0))
    assertTrue(cfg.isCrosswindExceeded(25.0, gustCrosswindKt = 38.0))
  }

  @Test
  fun `runway manager saves persists resets and updates airport magnetic headings`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val runwaysStorage = SharedPreferencesAirportRunwaysStorage(context)
    runwaysStorage.clearForAirport("UTAA")

    val pair = AirportRunwaysSerializer.buildRunwayPair("09L", 92)
    assertEquals("09L", pair.primaryDesignator)
    assertEquals(92, pair.primaryHeadingDeg)
    assertEquals("27R", pair.reciprocalDesignator)
    assertEquals(272, pair.reciprocalHeadingDeg)

    val vm = MeteoViewModel(airportRunwaysStorage = runwaysStorage, autoFetch = false)
    vm.selectStation("UTAA")
    val initialCount = vm.uiState.value.station.runways.size

    composeTestRule.setContent {
      val uiState by vm.uiState.collectAsState()
      MeteoTabloTheme(isNightMode = false) {
        RunwayManagerDialog(
          station = uiState.station,
          selectedRunwayIndex = uiState.selectedRunwayPairIndex,
          onSelectRunwayPair = { vm.selectRunwayPair(it) },
          onAddRunwayPair = { d, h -> vm.addRunwayPair(d, h) },
          onRemoveRunwayPair = { vm.removeRunwayPair(it) },
          onResetRunwaysToDefault = { vm.resetRunwaysToDefault() },
          onDismiss = {},
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("runway_manager_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("runway_designator_input").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("runway_designator_input").performTextReplacement("09L")
    composeTestRule.onNodeWithTag("runway_heading_input").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("runway_heading_input").performTextReplacement("092")
    composeTestRule.onNodeWithTag("add_runway_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    assertEquals(initialCount + 1, vm.uiState.value.station.runways.size)
    assertEquals("09L", vm.uiState.value.station.runways.last().primaryDesignator)
    assertEquals(92, vm.uiState.value.station.runways.last().primaryHeadingDeg)

    // Verify persistence across ViewModel instances
    val vmReloaded = MeteoViewModel(
      airportRunwaysStorage = SharedPreferencesAirportRunwaysStorage(context),
      autoFetch = false,
    )
    vmReloaded.selectStation("UTAA")
    assertEquals(initialCount + 1, vmReloaded.uiState.value.station.runways.size)
    assertEquals("09L", vmReloaded.uiState.value.station.runways.last().primaryDesignator)

    vmReloaded.resetRunwaysToDefault()
    assertEquals(initialCount, vmReloaded.uiState.value.station.runways.size)
  }

  @Test
  fun `dispatcher briefing evaluates category hazards and renders briefing card`() {
    val station = AirportCatalog.findOrDefault("UTAA")
    val stormyWeather = AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAA 281000Z 21028G42KT 1200 +TSRA BKN004CB 18/17 Q1004",
      rawTafInput = "TAF UTAA 280900Z 2810/2910 21022G35KT 1500 TSRA",
      station = station,
      sourceLabel = "test",
    )
    val cfg = WeatherAlertConfig(
      crosswindWarningEnabled = true,
      aircraftTypeId = AircraftTypePreset.CESSNA_172.id,
      maxCrosswindKt = AircraftTypePreset.CESSNA_172.defaultMaxCrosswindKt,
    )
    val summary = DispatcherBriefingHelper.evaluate(station, stormyWeather, cfg)
    assertEquals(FlightCategory.IFR, summary.flightCategory)
    assertEquals(1, summary.tempDewSpreadC)
    assertEquals(14, summary.gustSpreadKt)
    assertTrue(summary.hazards.any { it.contains("Гроз") || it.contains("TS") })
    assertTrue(summary.hazards.any { it.contains("Превышение бок. ветра") })

    composeTestRule.setContent {
      MeteoTabloTheme(isNightMode = true) {
        DispatcherBriefingCard(
          station = station,
          weather = stormyWeather,
          windUnit = WindSpeedUnit.KT,
          pressureUnit = PressureUnit.HPA,
          alertConfig = cfg,
          activeSigmets = emptyList(),
          isLoadingSigmets = false,
          onOpenSigmetDialog = {},
          onOpenManageRunways = {},
          onSelectRunwayPair = {},
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("dispatcher_briefing_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("dispatcher_sigmet_chip").assertIsDisplayed()
    composeTestRule.onNodeWithTag("dispatcher_manage_runways_chip").assertIsDisplayed()
    composeTestRule.onNodeWithText("IFR", substring = false).assertIsDisplayed()
  }

  @Test
  fun `sigmet parser filters near airport and dialog displays metric and imperial altitudes`() {
    val station = AirportCatalog.findOrDefault("UTAA")
    val json = """
      [
        {
          "icaoId": "UTAA",
          "firId": "UTAK",
          "firName": "ASHGABAT FIR",
          "hazard": "TS",
          "qualifier": "EMBD",
          "validTimeFrom": 1764320000,
          "validTimeTo": 1764334400,
          "altitudeLow1": 10000,
          "altitudeHi1": 35000,
          "coords": [
            {"lat": 37.9, "lon": 58.3},
            {"lat": 38.4, "lon": 59.0}
          ],
          "rawSigmet": "UTAK SIGMET 1 VALID 280900/281300 UTAA- EMBD TS OBS WI 38N058E"
        }
      ]
    """.trimIndent()
    val sigmets = AviationWeatherNetworkManager.parseSigmetsJson(json, station = station)
    assertEquals(1, sigmets.size)
    val alert = sigmets.first()
    assertTrue(alert.altitudeRangeLabel(PressureUnit.HPA).contains("м"))
    assertTrue(alert.altitudeRangeLabel(PressureUnit.INHG).contains("FL100"))

    composeTestRule.setContent {
      MeteoTabloTheme(isNightMode = false) {
        SigmetAlertsDialog(
          station = station,
          pressureUnit = PressureUnit.HPA,
          sigmets = sigmets,
          isLoading = false,
          onRefresh = {},
          onDismiss = {},
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("sigmet_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("sigmet_item_0").assertIsDisplayed()
    composeTestRule.onNodeWithText("SIGMET · Гроза / Конвекция", substring = true).assertIsDisplayed()
  }

  @Test
  fun `rainviewer json parser and WeatherRadarScreen render timeline safely`() {
    val rainViewerJson = """
      {
        "host": "https://tilecache.rainviewer.com",
        "radar": {
          "past": [
            {"time": 1764320400, "path": "/v2/radar/1764320400"},
            {"time": 1764321000, "path": "/v2/radar/1764321000"}
          ],
          "nowcast": [
            {"time": 1764321600, "path": "/v2/radar/1764321600"}
          ]
        }
      }
    """.trimIndent()
    val timeline = WeatherRadarRepository.parseRainViewerJson(rainViewerJson, nowMillis = 1000L)
    assertEquals("https://tilecache.rainviewer.com", timeline.host)
    assertEquals(2, timeline.frames.size)
    assertFalse(timeline.frames[0].isNowcast)
    val zoomedReq = timeline.frames[0].resolveTileRequest(timeline.host, z = 9, x = 340, y = 195)
    assertEquals(7, zoomedReq.fetchZ)
    assertEquals(4, zoomedReq.subGridSize)
    assertEquals(85, zoomedReq.fetchX)
    assertEquals(48, zoomedReq.fetchY)

    val libreTimeline = WeatherRadarRepository.parseRainViewerJson(
      jsonBody = rainViewerJson,
      nowMillis = 1000L,
      sourceMode = com.example.data.RadarSourceMode.LIBREWXR,
      defaultHost = WeatherRadarRepository.LIBREWXR_HOST,
    )
    assertEquals(3, libreTimeline.frames.size)
    assertTrue(libreTimeline.frames[2].isNowcast)

    val nasaSnap = WeatherRadarRepository.buildNasaGibsSnapshot(nowMillis = 1000L)
    assertEquals(com.example.data.RadarSourceMode.NASA_GIBS, nasaSnap.activeSourceMode)
    assertTrue(nasaSnap.frames.first().tileUrl(nasaSnap.host, 5, 12, 9).contains("GoogleMapsCompatible_Level6/5/9/12.png"))

    val owmSnap = WeatherRadarRepository.buildOpenWeatherSnapshot("demo_key", nowMillis = 1000L)
    assertTrue(owmSnap.frames.first().tileUrl(owmSnap.host, 5, 12, 9, "demo_key").contains("appid=demo_key"))

    val station = AirportCatalog.findOrDefault("UTAA")
    var backedOut = false
    composeTestRule.setContent {
      MeteoTabloTheme(isNightMode = true) {
        WeatherRadarScreen(
          stations = AirportCatalog.presets,
          activeStation = station,
          isNightMode = true,
          isFullscreen = false,
          onSelectStationOnBoard = {},
          onBack = { backedOut = true },
          initialTimeline = libreTimeline,
          autoLoadTimeline = false,
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("weather_radar_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("radar_source_api_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("radar_play_pause_button").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag("radar_timeline_slider").assertIsDisplayed()
    composeTestRule.onNodeWithTag("radar_back_button").performClick()
    assertTrue(backedOut)
  }

  @Test
  fun `metric and imperial converters format altitudes visibility rvr and d3 wind_vis trend payload`() {
    assertEquals("211 м", UnitConverter.formatElevation(211, PressureUnit.HPA))
    assertEquals("692 ft", UnitConverter.formatElevation(211, PressureUnit.INHG))

    assertEquals("900" to "м", UnitConverter.formatCeilingValueAndUnit(900, 3000, false, PressureUnit.HPA))
    assertEquals("3000" to "ft", UnitConverter.formatCeilingValueAndUnit(900, 3000, false, PressureUnit.INHG))

    assertEquals("550" to "м", UnitConverter.formatRvrValueAndUnit(550, PressureUnit.HPA))
    assertEquals("1804" to "ft", UnitConverter.formatRvrValueAndUnit(550, PressureUnit.INHG))

    assertEquals("3200" to "м", UnitConverter.formatVisibility(3200, false, PressureUnit.HPA))
    assertEquals("2.0" to "SM", UnitConverter.formatVisibility(3200, false, PressureUnit.INHG))

    val station = AirportCatalog.findOrDefault("UTAA")
    val entries = listOf(
      WeatherHistoryEntry(
        icao = "UTAA",
        observationTimeUtc = "280800Z",
        observedAtMillis = 1000L,
        windSpeedKt = 10,
        gustKt = 18,
        windDirectionDeg = 270,
        visibilityMeters = 9999,
        isCavok = true,
        temperatureC = 20,
        dewPointC = 8,
        qnhHpa = 1018,
        qnhInHg = 29.98,
        rawMetar = "METAR UTAA 280800Z 27010G18KT CAVOK 20/08 Q1018",
      ),
      WeatherHistoryEntry(
        icao = "UTAA",
        observationTimeUtc = "280900Z",
        observedAtMillis = 4600L,
        windSpeedKt = 16,
        gustKt = 25,
        windDirectionDeg = 290,
        visibilityMeters = 4500,
        isCavok = false,
        temperatureC = 21,
        dewPointC = 9,
        qnhHpa = 1015,
        qnhInHg = 29.90,
        rawMetar = "METAR UTAA 280900Z 29016G25KT 4500 21/09 Q1015",
      ),
    )
    val model = D3TrendsChartDataBuilder.build(
      station = station,
      historyEntries = entries,
      liveFallbackWeather = null,
      windUnit = WindSpeedUnit.KT,
      pressureUnit = PressureUnit.HPA,
      referenceNowMillis = 5000L,
    )
    val payloadJson = JSONObject(model.toD3JsonPayload(darkTheme = true, mode = "WIND_VIS"))
    assertEquals("WIND_VIS", payloadJson.getString("mode"))
    assertEquals(true, payloadJson.getBoolean("darkTheme"))
    assertEquals(2, payloadJson.getJSONArray("points").length())
    assertEquals(4500, payloadJson.getJSONArray("points").getJSONObject(1).getInt("visMeters"))
  }

  @Test
  fun `four unit settings operate independently persist across restarts and package id is hidden in settings`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val storage = com.example.data.SharedPreferencesUnitPreferencesStorage(context)
    val vm = MeteoViewModel(unitPreferencesStorage = storage, autoFetch = false)

    vm.applyUnitSystem(com.example.model.UnitSystem.METRIC)
    assertEquals(WindSpeedUnit.MPS, vm.uiState.value.windUnit)
    assertEquals(PressureUnit.HPA, vm.uiState.value.pressureUnit)
    assertEquals(com.example.model.CloudAltitudeUnit.METERS, vm.uiState.value.cloudAltitudeUnit)
    assertEquals(com.example.model.VisibilityUnit.METERS, vm.uiState.value.visibilityUnit)

    // Set clouds to FEET and visibility to STATUTE_MILES while keeping QNH in HPA and wind in MPS
    vm.setCloudAltitudeUnit(com.example.model.CloudAltitudeUnit.FEET)
    vm.setVisibilityUnit(com.example.model.VisibilityUnit.STATUTE_MILES)
    assertEquals(WindSpeedUnit.MPS, vm.uiState.value.windUnit)
    assertEquals(PressureUnit.HPA, vm.uiState.value.pressureUnit)
    assertEquals(com.example.model.CloudAltitudeUnit.FEET, vm.uiState.value.cloudAltitudeUnit)
    assertEquals(com.example.model.VisibilityUnit.STATUTE_MILES, vm.uiState.value.visibilityUnit)
    assertEquals(null, UnitConverter.resolveUnitSystem(
      vm.uiState.value.windUnit,
      vm.uiState.value.pressureUnit,
      vm.uiState.value.cloudAltitudeUnit,
      vm.uiState.value.visibilityUnit,
    ))

    // Verify independent TafParser formatting
    val parsedTaf = com.example.domain.TafParser.parse(
      rawTafInput = "TAF UTAA 141630Z 1418/1518 07006MPS 3200 SCT030",
      windUnit = WindSpeedUnit.MPS,
      pressureUnit = PressureUnit.HPA,
      cloudAltitudeUnit = com.example.model.CloudAltitudeUnit.FEET,
      visibilityUnit = com.example.model.VisibilityUnit.METERS,
    )
    assertEquals("SCT 3000 ft", parsedTaf.periods.first().cloudsSummary)
    assertEquals("3200 м", parsedTaf.periods.first().visibilitySummary)

    // Reload from SharedPreferences and confirm all 4 units stayed independent
    val vmReloaded = MeteoViewModel(
      unitPreferencesStorage = com.example.data.SharedPreferencesUnitPreferencesStorage(context),
      autoFetch = false,
    )
    assertEquals(WindSpeedUnit.MPS, vmReloaded.uiState.value.windUnit)
    assertEquals(PressureUnit.HPA, vmReloaded.uiState.value.pressureUnit)
    assertEquals(com.example.model.CloudAltitudeUnit.FEET, vmReloaded.uiState.value.cloudAltitudeUnit)
    assertEquals(com.example.model.VisibilityUnit.STATUTE_MILES, vmReloaded.uiState.value.visibilityUnit)

    // Verify SettingsScreen displays 4 separate unit controls & no package ID in Author block
    composeTestRule.setContent {
      val uiState by vmReloaded.uiState.collectAsState()
      MeteoTabloTheme(isNightMode = false) {
        com.example.ui.SettingsScreen(
          station = uiState.station,
          weather = uiState.weather,
          primaryRunwayCalc = uiState.primaryRunwayCalc,
          windUnit = uiState.windUnit,
          pressureUnit = uiState.pressureUnit,
          cloudAltitudeUnit = uiState.cloudAltitudeUnit,
          visibilityUnit = uiState.visibilityUnit,
          isNightMode = uiState.isNightMode,
          isFullscreen = uiState.isFullscreen,
          alertConfig = uiState.alertConfig,
          autoRefreshEnabled = uiState.autoRefreshEnabled,
          autoRefreshIntervalMinutes = uiState.autoRefreshIntervalMinutes,
          onBack = {},
          onSelectUnitSystem = vmReloaded::applyUnitSystem,
          onSelectWindUnit = vmReloaded::setWindUnit,
          onSelectPressureUnit = vmReloaded::setPressureUnit,
          onSelectCloudAltitudeUnit = vmReloaded::setCloudAltitudeUnit,
          onSelectVisibilityUnit = vmReloaded::setVisibilityUnit,
          onToggleNight = {},
          onToggleFullscreen = {},
          onToggleAutoRefresh = {},
          onSelectAutoRefreshInterval = {},
          onUpdateAlertConfig = {},
          onOpenServerSettings = {},
          onOpenAlertsSettings = {},
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_cloud_unit_FEET").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_visibility_unit_STATUTE_MILES").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_abbreviations_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_owner_info_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("ID пакета", substring = true).assertDoesNotExist()
    composeTestRule.onNodeWithText("ID сборки", substring = true).assertDoesNotExist()
  }

  @Test
  fun `aviation weather glossary filters categories and abbreviations screen searches live`() {
    val tsMatches = com.example.domain.AviationWeatherGlossary.filter(
      query = "TS",
      category = com.example.domain.GlossaryCategory.ALL,
    )
    assertTrue(tsMatches.any { it.code == "TS" })
    assertTrue(com.example.domain.AviationWeatherGlossary.filter("OVC").any { it.code == "OVC" })
    assertTrue(com.example.domain.AviationWeatherGlossary.filter("BR").any { it.code == "BR" })
    assertTrue(com.example.domain.AviationWeatherGlossary.filter("CAVOK").any { it.code == "CAVOK" })

    val cloudEntries = com.example.domain.AviationWeatherGlossary.filter(
      query = "",
      category = com.example.domain.GlossaryCategory.CLOUDS,
    )
    assertTrue(cloudEntries.any { it.code.contains("CB") })
    assertTrue(cloudEntries.all { it.category == com.example.domain.GlossaryCategory.CLOUDS })

    var backClicked = false
    composeTestRule.setContent {
      MeteoTabloTheme(isNightMode = true) {
        com.example.ui.WeatherAbbreviationsScreen(
          isFullscreen = false,
          onBack = { backClicked = true },
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("abbreviations_count_badge").assertIsDisplayed()
    composeTestRule.onNodeWithTag("abbreviations_search_input").performClick()
    composeTestRule.onNodeWithTag("abbreviations_search_input").performTextInput("CAVOK")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("abbreviations_count_badge").assertTextContains("1 /", substring = true)
    composeTestRule.onNodeWithTag("abbreviations_card_0").assertIsDisplayed()
    composeTestRule.onNodeWithText("Условия хорошие", substring = true).assertIsDisplayed()
    composeTestRule.onNodeWithTag("abbreviations_search_clear").performClick()
    composeTestRule.onNodeWithTag("abbreviations_cat_CLOUDS").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("abbreviations_count_badge").assertTextContains("${cloudEntries.size} /", substring = true)
    composeTestRule.onNodeWithText("FEW", substring = false).assertIsDisplayed()
    composeTestRule.onNodeWithTag("abbreviations_back_button").performClick()
    assertTrue(backClicked)
  }

  @Test
  fun `wind rose view displays runway heading wind vector components and toggles units safely`() {
    var currentUnit by mutableStateOf(WindSpeedUnit.KT)
    composeTestRule.setContent {
      MeteoTabloTheme(isNightMode = false) {
        com.example.ui.components.WindRoseView(
          windDirectionDeg = 210,
          windSpeedKt = 24,
          gustSpeedKt = 32,
          runwayHeadingDeg = 120,
          runwayDesignator = "12L",
          windUnit = currentUnit,
          maxCrosswindKt = 20,
          onToggleUnit = {
            currentUnit = UnitConverter.cycleWindUnit(currentUnit)
          },
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("wind_rose_view").assertIsDisplayed()
    composeTestRule.onNodeWithTag("wind_rose_view_canvas").assertIsDisplayed()
    composeTestRule.onNodeWithTag("wind_rose_view_header").assertIsDisplayed()
    composeTestRule.onNodeWithTag("wind_rose_view_components").assertIsDisplayed()
    composeTestRule.onNodeWithText("ВПП 12L · Курс 120°", substring = true).assertIsDisplayed()
    composeTestRule.onNodeWithText("210° / 24 G32 kt", substring = true).assertIsDisplayed()
    composeTestRule.onNodeWithText("ПРЕВЫШЕНИЕ", substring = true).assertIsDisplayed()

    composeTestRule.onNodeWithTag("wind_rose_view_unit_toggle").performClick()
    composeTestRule.waitForIdle()
    assertEquals(WindSpeedUnit.MPS, currentUnit)
  }

  @Test
  fun `wind rose view handles zero size bounds safely`() {
    composeTestRule.setContent {
      MeteoTabloTheme(isNightMode = true) {
        androidx.compose.foundation.layout.Box(
          modifier = androidx.compose.ui.Modifier.size(0.dp),
        ) {
          com.example.ui.components.WindRoseView(
            windDirectionDeg = null,
            windSpeedKt = 0,
            runwayHeadingDeg = 300,
            isCalm = true,
          )
        }
      }
    }
    composeTestRule.waitForIdle()
  }

  @Test
  fun `night cockpit theme uses dimmed red-accented palette and settings switch toggles day and night`() {
    val night = com.example.ui.theme.NightMeteoPalette
    val day = com.example.ui.theme.DayMeteoPalette
    assertTrue(night.panelSurface.red > night.panelSurface.blue)
    assertTrue(night.metarAmber.red > 0.85f && night.metarAmber.blue < 0.45f)
    assertTrue(day.panelSurface.red > 0.9f && day.textPrimary.red < 0.1f)

    val vm = MeteoViewModel(
      unitPreferencesStorage = InMemoryUnitPreferencesStorage(),
      autoFetch = false,
    )
    composeTestRule.setContent {
      val state by vm.uiState.collectAsState()
      MeteoTabloTheme(isNightMode = state.isNightMode) {
        com.example.ui.SettingsScreen(
          station = state.station,
          weather = state.weather,
          primaryRunwayCalc = state.primaryRunwayCalc,
          windUnit = state.windUnit,
          pressureUnit = state.pressureUnit,
          cloudAltitudeUnit = state.cloudAltitudeUnit,
          visibilityUnit = state.visibilityUnit,
          isNightMode = state.isNightMode,
          isFullscreen = false,
          alertConfig = state.alertConfig,
          autoRefreshEnabled = state.autoRefreshEnabled,
          autoRefreshIntervalMinutes = state.autoRefreshIntervalMinutes,
          onBack = {},
          onSelectUnitSystem = {},
          onSelectWindUnit = {},
          onSelectPressureUnit = {},
          onSelectCloudAltitudeUnit = {},
          onSelectVisibilityUnit = {},
          onToggleNight = vm::toggleNightMode,
          onSetNightMode = vm::setNightMode,
          onToggleFullscreen = {},
          onToggleAutoRefresh = {},
          onSelectAutoRefreshInterval = {},
          onUpdateAlertConfig = {},
          onOpenServerSettings = {},
          onOpenAlertsSettings = {},
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_night_mode_switch").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertTrue(vm.uiState.value.isNightMode)
    composeTestRule.onNodeWithTag("settings_theme_status").assertTextContains("Night Red", substring = true)

    composeTestRule.onNodeWithTag("settings_night_mode_switch").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertFalse(vm.uiState.value.isNightMode)
    composeTestRule.onNodeWithTag("settings_theme_status").assertTextContains("Day", substring = true)
  }

  @Test
  fun `corporate proxy helper resolves DIRECT HTTP SOCKS SYSTEM and bypasses local hosts`() {
    val externalUri = java.net.URI("https://aviationweather.gov/api/data/metar?ids=UTAM")
    val localhostUri = java.net.URI("http://127.0.0.1:8080/test")
    val privateLanUri = java.net.URI("http://192.168.1.50/wdr")
    val publicIpUri = java.net.URI("http://217.174.229.206:8181/cgi-bin/wdr")

    // DIRECT always returns NO_PROXY
    val directCfg = com.example.data.ServerConfig(proxyMode = com.example.data.ProxyMode.DIRECT)
    assertEquals(listOf(java.net.Proxy.NO_PROXY), com.example.network.NetworkProxyHelper.resolveProxies(externalUri, directCfg))
    assertEquals(null, com.example.network.NetworkProxyHelper.resolveCredentials(directCfg, externalUri))

    // HTTP manual proxy
    val httpCfg = com.example.data.ServerConfig(
      proxyMode = com.example.data.ProxyMode.HTTP,
      proxyHost = "http://proxy.corp.local:3128/",
      proxyPort = 3128,
      proxyUsername = "pilot_proxy",
      proxyPassword = "secret_password",
      proxyBypassLocalIp = true,
    )
    val httpProxies = com.example.network.NetworkProxyHelper.resolveProxies(externalUri, httpCfg)
    assertEquals(1, httpProxies.size)
    assertEquals(java.net.Proxy.Type.HTTP, httpProxies.first().type())
    val httpAddr = httpProxies.first().address() as java.net.InetSocketAddress
    assertEquals("proxy.corp.local", httpAddr.hostString)
    assertEquals(3128, httpAddr.port)
    assertEquals("pilot_proxy" to "secret_password", com.example.network.NetworkProxyHelper.resolveCredentials(httpCfg, externalUri))

    // Local/LAN hosts are bypassed when proxyBypassLocalIp = true, public IP goes via proxy
    assertTrue(com.example.network.NetworkProxyHelper.isLocalOrInternalHost("127.0.0.1"))
    assertTrue(com.example.network.NetworkProxyHelper.isLocalOrInternalHost("localhost"))
    assertTrue(com.example.network.NetworkProxyHelper.isLocalOrInternalHost("10.1.2.3"))
    assertTrue(com.example.network.NetworkProxyHelper.isLocalOrInternalHost("192.168.1.50"))
    assertTrue(com.example.network.NetworkProxyHelper.isLocalOrInternalHost("172.16.5.4"))
    assertFalse(com.example.network.NetworkProxyHelper.isLocalOrInternalHost("217.174.229.206"))
    assertEquals(listOf(java.net.Proxy.NO_PROXY), com.example.network.NetworkProxyHelper.resolveProxies(localhostUri, httpCfg))
    assertEquals(listOf(java.net.Proxy.NO_PROXY), com.example.network.NetworkProxyHelper.resolveProxies(privateLanUri, httpCfg))
    assertEquals(java.net.Proxy.Type.HTTP, com.example.network.NetworkProxyHelper.resolveProxies(publicIpUri, httpCfg).first().type())

    // Disabling local bypass routes LAN through proxy as well
    val noBypassCfg = httpCfg.copy(proxyBypassLocalIp = false)
    assertEquals(java.net.Proxy.Type.HTTP, com.example.network.NetworkProxyHelper.resolveProxies(privateLanUri, noBypassCfg).first().type())

    // SOCKS5 manual proxy
    val socksCfg = com.example.data.ServerConfig(
      proxyMode = com.example.data.ProxyMode.SOCKS,
      proxyHost = "socks.corp.local",
      proxyPort = 1080,
    )
    val socksProxy = com.example.network.NetworkProxyHelper.resolveProxies(externalUri, socksCfg).first()
    assertEquals(java.net.Proxy.Type.SOCKS, socksProxy.type())
    assertEquals(1080, (socksProxy.address() as java.net.InetSocketAddress).port)

    // SYSTEM mode from env vars (with URL-encoded credentials & NO_PROXY)
    val envMap = mapOf(
      "HTTPS_PROXY" to "http://corp%20user:p%40ss@sys-proxy.corp:8443",
      "NO_PROXY" to "localhost,.internal,217.174.229.206",
    )
    val sysCfg = com.example.data.ServerConfig(proxyMode = com.example.data.ProxyMode.SYSTEM)
    val sysProxy = com.example.network.NetworkProxyHelper.resolveProxies(
      uri = externalUri,
      config = sysCfg,
      envProvider = { envMap[it] },
      propProvider = { null },
    ).first()
    assertEquals(java.net.Proxy.Type.HTTP, sysProxy.type())
    assertEquals("sys-proxy.corp", (sysProxy.address() as java.net.InetSocketAddress).hostString)
    assertEquals(8443, (sysProxy.address() as java.net.InetSocketAddress).port)
    assertEquals(
      "corp user" to "p@ss",
      com.example.network.NetworkProxyHelper.resolveCredentials(
        config = sysCfg,
        uri = externalUri,
        envProvider = { envMap[it] },
        propProvider = { null },
      ),
    )
    assertEquals(
      listOf(java.net.Proxy.NO_PROXY),
      com.example.network.NetworkProxyHelper.resolveProxies(
        uri = publicIpUri,
        config = sysCfg,
        envProvider = { envMap[it] },
        propProvider = { null },
      ),
    )

    // SYSTEM mode from JVM properties
    val propsMap = mapOf(
      "https.proxyHost" to "jvm-proxy.corp",
      "https.proxyPort" to "8888",
      "https.proxyUser" to "jvmUser",
      "https.proxyPassword" to "jvmPass",
    )
    val propProxy = com.example.network.NetworkProxyHelper.resolveProxies(
      uri = externalUri,
      config = sysCfg,
      envProvider = { null },
      propProvider = { propsMap[it] },
    ).first()
    assertEquals("jvm-proxy.corp", (propProxy.address() as java.net.InetSocketAddress).hostString)
    assertEquals(8888, (propProxy.address() as java.net.InetSocketAddress).port)
    assertEquals(
      "jvmUser" to "jvmPass",
      com.example.network.NetworkProxyHelper.resolveCredentials(
        config = sysCfg,
        uri = externalUri,
        envProvider = { null },
        propProvider = { propsMap[it] },
      ),
    )
  }

  @Test
  fun `android SharedPreferences persists proxy settings and ViewModel updates NetworkProxyHelper safely`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val storage = com.example.data.SharedPreferencesServerConfigStorage(context)
    val targetCfg = com.example.data.ServerConfig(
      url = "http://217.174.229.206:8181/cgi-bin/wdr",
      username = "meteo",
      password = "meteo",
      proxyMode = com.example.data.ProxyMode.HTTP,
      proxyHost = "10.10.20.5",
      proxyPort = 3128,
      proxyUsername = "corp_user",
      proxyPassword = "top_secret_proxy_pw",
      proxyBypassLocalIp = false,
    )
    storage.saveConfig(targetCfg)
    val reloaded = com.example.data.SharedPreferencesServerConfigStorage(context).loadConfig()
    assertEquals(com.example.data.ProxyMode.HTTP, reloaded.proxyMode)
    assertEquals("10.10.20.5", reloaded.proxyHost)
    assertEquals(3128, reloaded.proxyPort)
    assertEquals("corp_user", reloaded.proxyUsername)
    assertEquals("top_secret_proxy_pw", reloaded.proxyPassword)
    assertFalse(reloaded.proxyBypassLocalIp)

    val vm = MeteoViewModel(
      serverConfigStorage = storage,
      unitPreferencesStorage = InMemoryUnitPreferencesStorage(),
      autoFetch = false,
    )
    val updatedCfg = targetCfg.copy(proxyMode = com.example.data.ProxyMode.SOCKS, proxyPort = 1085)
    vm.updateServerConfig(updatedCfg, fetchNow = false)
    assertEquals(com.example.data.ProxyMode.SOCKS, com.example.network.NetworkProxyHelper.activeConfig.proxyMode)
    assertEquals(1085, com.example.network.NetworkProxyHelper.activeConfig.proxyPort)
    val logsText = vm.uiState.value.logs.joinToString("\n") { it.message }
    assertFalse(logsText.contains("top_secret_proxy_pw"))
    assertFalse(logsText.contains("corp_user"))
  }

  @Test
  fun `UTAM aerodrome has exact 222m 728ft elevation and 354 174 runway headings`() {
    val utam = AirportCatalog.findOrDefault("UTAM")
    assertEquals(222, utam.elevationMeters)
    assertEquals(728, UnitConverter.metersToFeet(utam.elevationMeters))
    assertEquals(2, utam.runways.size)
    assertTrue(utam.runways.all { it.primaryHeadingDeg == 354 && it.reciprocalHeadingDeg == 174 })
    assertEquals("35L", utam.runways[0].primaryDesignator)
    assertEquals("17R", utam.runways[0].reciprocalDesignator)
    assertEquals("35R", utam.runways[1].primaryDesignator)
    assertEquals("17L", utam.runways[1].reciprocalDesignator)
  }

  @Test
  fun `three cockpit themes and bilingual EN RU language switch work in ViewModel and SettingsScreen`() {
    val darkBlue = com.example.ui.theme.DarkBlueNightMeteoPalette
    assertTrue(darkBlue.panelSurface.blue > darkBlue.panelSurface.red)
    assertTrue(com.example.ui.theme.NightMeteoPalette.panelSurface.red > com.example.ui.theme.NightMeteoPalette.panelSurface.blue)

    val vm = MeteoViewModel(
      unitPreferencesStorage = InMemoryUnitPreferencesStorage(),
      autoFetch = false,
    )
    vm.setThemeMode(com.example.model.CockpitThemeMode.NIGHT_DARK_BLUE)
    assertTrue(vm.uiState.value.isNightMode)
    assertEquals(com.example.model.CockpitThemeMode.NIGHT_DARK_BLUE, vm.uiState.value.themeMode)
    assertEquals(com.example.model.CockpitThemeMode.NIGHT_DARK_BLUE, vm.uiState.value.preferredNightTheme)

    vm.setAppLanguage(com.example.model.AppLanguage.EN)
    assertEquals(com.example.model.AppLanguage.EN, vm.uiState.value.appLanguage)

    composeTestRule.setContent {
      val state by vm.uiState.collectAsState()
      MeteoTabloTheme(themeMode = state.themeMode) {
        com.example.ui.SettingsScreen(
          station = state.station,
          weather = state.weather,
          primaryRunwayCalc = state.primaryRunwayCalc,
          windUnit = state.windUnit,
          pressureUnit = state.pressureUnit,
          cloudAltitudeUnit = state.cloudAltitudeUnit,
          visibilityUnit = state.visibilityUnit,
          isNightMode = state.isNightMode,
          themeMode = state.themeMode,
          appLanguage = state.appLanguage,
          isFullscreen = false,
          alertConfig = state.alertConfig,
          autoRefreshEnabled = state.autoRefreshEnabled,
          autoRefreshIntervalMinutes = state.autoRefreshIntervalMinutes,
          onBack = {},
          onSelectUnitSystem = {},
          onSelectWindUnit = {},
          onSelectPressureUnit = {},
          onSelectCloudAltitudeUnit = {},
          onSelectVisibilityUnit = {},
          onToggleNight = vm::toggleNightMode,
          onSetNightMode = vm::setNightMode,
          onSelectThemeMode = vm::setThemeMode,
          onSelectAppLanguage = vm::setAppLanguage,
          onToggleFullscreen = {},
          onToggleAutoRefresh = {},
          onSelectAutoRefreshInterval = {},
          onUpdateAlertConfig = {},
          onOpenServerSettings = {},
          onOpenAlertsSettings = {},
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_theme_status").assertTextContains("Dark Blue", substring = true)
    composeTestRule.onNodeWithText("Interface Language", substring = true).performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_language_EN").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `okhttp clients configure Proxy from system properties and respect wildcard nonProxyHosts`() {
    val prevConfigs = com.example.network.NetworkProxyHelper.activeConfig
    val keys = listOf("http.proxyHost", "http.proxyPort", "https.proxyHost", "https.proxyPort", "http.nonProxyHosts")
    val prevProps = keys.associateWith { System.getProperty(it) }
    try {
      com.example.network.NetworkProxyHelper.updateActiveConfig(
        com.example.data.ServerConfig(proxyMode = com.example.data.ProxyMode.SYSTEM),
      )
      System.setProperty("http.proxyHost", "http-proxy.corp.local")
      System.setProperty("http.proxyPort", "3128")
      System.setProperty("https.proxyHost", "https-proxy.corp.local")
      System.setProperty("https.proxyPort", "8443")
      System.setProperty("http.nonProxyHosts", "localhost|127.*|192.168.*|*.internal")

      val awcClient = com.example.network.AviationWeatherGovServiceFactory.createOkHttpClient()
      val awcProxy = awcClient.proxy
      assertTrue(awcProxy != null && awcProxy.type() == java.net.Proxy.Type.HTTP)
      val awcAddr = awcProxy!!.address() as java.net.InetSocketAddress
      assertEquals("https-proxy.corp.local", awcAddr.hostString)
      assertEquals(8443, awcAddr.port)

      // External network manager client also configures OkHttp Proxy from system properties
      System.clearProperty("http.nonProxyHosts")
      val netClient = com.example.network.AviationWeatherNetworkManager.defaultOkHttpClient()
      val netProxy = netClient.proxy
      assertTrue(netProxy != null && netProxy.type() == java.net.Proxy.Type.HTTP)
      assertEquals("https-proxy.corp.local", (netProxy!!.address() as java.net.InetSocketAddress).hostString)

      // Server client honors http.nonProxyHosts wildcard exclusion
      System.setProperty("http.nonProxyHosts", "localhost|127.*|192.168.*|217.174.*")
      val lanServerClient = com.example.network.MeteoServerRetrofitFactory.createOkHttpClient(
        com.example.data.ServerConfig(url = "http://217.174.229.206:8181/cgi-bin/wdr"),
      )
      assertEquals(java.net.Proxy.NO_PROXY, lanServerClient.proxy)

      val externalServerClient = com.example.network.MeteoServerRetrofitFactory.createOkHttpClient(
        com.example.data.ServerConfig(url = "http://meteo.external.org:8080/wdr"),
      )
      assertEquals(java.net.Proxy.Type.HTTP, externalServerClient.proxy?.type())
      assertEquals("http-proxy.corp.local", (externalServerClient.proxy?.address() as java.net.InetSocketAddress).hostString)
      assertEquals(3128, (externalServerClient.proxy?.address() as java.net.InetSocketAddress).port)
    } finally {
      com.example.network.NetworkProxyHelper.updateActiveConfig(prevConfigs)
      keys.forEach { k ->
        val old = prevProps[k]
        if (old == null) System.clearProperty(k) else System.setProperty(k, old)
      }
    }
  }

  @Test
  fun `main board separates lower cards into Flight Ops Hub with native compass ATIS route and braking`() {
    val vm = MeteoViewModel(
      unitPreferencesStorage = InMemoryUnitPreferencesStorage(),
      autoFetch = false,
    )
    vm.selectStation("UTAM")
    vm.applyCustomMetar(
      rawMetar = "METAR UTAM 031000Z 30014G22KT 8000 -RA BKN020 18/11 Q1015 R35L/290538",
      rawTaf = "TAF UTAM 030900Z 0312/0412 31012KT 9999 SCT030",
    )

    composeTestRule.setContent {
      MeteoTabloTheme(isNightMode = false) {
        MeteoTabloScreen(viewModel = vm, onFullscreenChanged = {})
      }
    }
    composeTestRule.waitForIdle()

    // Main board stays clean with top switcher and keeps Flight Ops & trend cards separated
    composeTestRule.onNodeWithTag("main_section_switcher").assertIsDisplayed()
    composeTestRule.onNodeWithTag("switch_to_flight_ops_button").assertIsDisplayed()
    assertEquals(0, composeTestRule.onAllNodesWithTag("open_flight_ops_hub_card").fetchSemanticsNodes().size)
    assertEquals(0, composeTestRule.onAllNodesWithTag("wind_trend_indicator").fetchSemanticsNodes().size)
    assertEquals(0, composeTestRule.onAllNodesWithTag("audio_atis_card").fetchSemanticsNodes().size)

    // Navigate into separate Flight Ops Hub screen
    composeTestRule.onNodeWithTag("switch_to_flight_ops_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("flight_ops_hub_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("wind_trend_indicator").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("ai_briefing_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("generate_ai_briefing_button").performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = 8000L) {
      vm.uiState.value.aiSummaryText != null
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("ai_briefing_text").performScrollTo().assertIsDisplayed()

    composeTestRule.onNodeWithTag("audio_atis_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("audio_atis_transcript").performScrollTo().assertTextContains("UTAM", substring = true)

    composeTestRule.onNodeWithTag("route_weather_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("runway_braking_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("rwycc_badge").performScrollTo().assertTextContains("RWYCC 4", substring = true)

    composeTestRule.onNodeWithTag("d3_wind_compass_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("d3_wind_rose_canvas_fallback").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("crosswind_headwind_calculator_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("wind_component_analysis_graph_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("wind_component_chart_canvas").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("aerodrome_performance_card").performScrollTo().assertIsDisplayed()

    // Navigate back to Main METAR/TAF Board
    composeTestRule.onNodeWithTag("ops_hub_back_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("main_section_switcher").assertIsDisplayed()
  }

  @Test
  fun `voice weather dictation bar in MetarTableScreen parses spoken update and refreshes table`() {
    val vm = MeteoViewModel(
      unitPreferencesStorage = InMemoryUnitPreferencesStorage(),
      autoFetch = false,
    )
    vm.selectStation("UTAM")
    vm.applyCustomMetar(
      rawMetar = "METAR UTAM 031000Z 24008KT 9999 SCT030 20/10 Q1015 NOSIG",
      rawTaf = "TAF UTAM 030900Z 0312/0412 24010KT 9999",
    )

    composeTestRule.setContent {
      MeteoTabloTheme(isNightMode = false) {
        val state = vm.uiState.value
        com.example.ui.MetarTableScreen(
          station = state.station,
          weather = state.weather,
          windUnit = state.windUnit,
          pressureUnit = state.pressureUnit,
          favoriteIcaos = state.favoriteIcaos,
          isCurrentFavorite = state.isCurrentStationFavorite,
          isFullscreen = false,
          windTrend = state.windTrend,
          activeRunway = state.primaryRunwayCalc,
          reciprocalRunway = state.reciprocalRunwayCalc,
          selectedRunwayPairIndex = state.selectedRunwayPairIndex,
          alertConfig = state.alertConfig,
          qnhTrend24h = state.qnhTrend24h,
          weatherHistory24h = state.weatherHistory24h,
          onBack = {},
          onEditRawMetar = {},
          onToggleWindUnit = vm::toggleWindUnit,
          onTogglePressureUnit = vm::togglePressureUnit,
          onToggleFavorite = {},
          onSelectFavoriteStation = {},
          onAddFavorite = {},
          onRemoveFavorite = {},
          onApplyCustomMetar = vm::applyCustomMetar,
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("voice_weather_dictation_bar").assertIsDisplayed()
    composeTestRule.onNodeWithTag("voice_dictation_mic_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("voice_dictation_transcript_input")
      .performTextReplacement("wind 350 18 gust 25 visibility 8000 QNH 1018")
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("voice_dictation_preview_metar")
      .performScrollTo()
      .assertTextContains("35018G25KT", substring = true)
    composeTestRule.onNodeWithTag("voice_dictation_apply_button").performClick()
    composeTestRule.waitForIdle()

    assertTrue(vm.uiState.value.weather.rawMetar.contains("35018G25KT"))
    assertEquals(1018, vm.uiState.value.weather.qnhHpa)
    composeTestRule.onNodeWithTag("wind_component_analysis_graph_card").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `toolbar auto refresh badge opens quick menu and updates METAR TAF refresh intervals`() {
    val vm = MeteoViewModel(
      unitPreferencesStorage = InMemoryUnitPreferencesStorage(),
      autoFetch = false,
    )
    composeTestRule.setContent {
      MeteoTabloTheme(isNightMode = false) {
        MeteoTabloScreen(viewModel = vm, onFullscreenChanged = {})
      }
    }
    composeTestRule.waitForIdle()

    // Initial state: 60s enabled with active deadline
    assertEquals(1, vm.uiState.value.autoRefreshIntervalMinutes)
    assertTrue(vm.uiState.value.autoRefreshEnabled)
    assertTrue(vm.uiState.value.nextAutoRefreshEpochMs != null)

    composeTestRule.onNodeWithTag("toolbar_auto_refresh_badge").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("toolbar_auto_refresh_menu_interval_15").performClick()
    composeTestRule.waitForIdle()
    assertEquals(15, vm.uiState.value.autoRefreshIntervalMinutes)
    composeTestRule.onNodeWithTag("toolbar_auto_refresh_badge").performScrollTo().assertTextContains("АВТО 15м")

    // Toggle OFF via quick menu
    composeTestRule.onNodeWithTag("toolbar_auto_refresh_badge").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("toolbar_auto_refresh_menu_toggle").performClick()
    composeTestRule.waitForIdle()
    assertFalse(vm.uiState.value.autoRefreshEnabled)
    assertEquals(null, vm.uiState.value.nextAutoRefreshEpochMs)
    composeTestRule.onNodeWithTag("toolbar_auto_refresh_badge").performScrollTo().assertTextContains("РУЧН.")

    // Picking 30 min in menu auto-enables auto-refresh and schedules 30 min deadline
    composeTestRule.onNodeWithTag("toolbar_auto_refresh_menu_interval_30").performClick()
    composeTestRule.waitForIdle()
    assertTrue(vm.uiState.value.autoRefreshEnabled)
    assertEquals(30, vm.uiState.value.autoRefreshIntervalMinutes)
    assertTrue(vm.uiState.value.nextAutoRefreshEpochMs != null)
  }

  @Test
  fun `metar table auto refresh control bar configures 60s 5 15 30 min intervals and countdown`() {
    val vm = MeteoViewModel(
      unitPreferencesStorage = InMemoryUnitPreferencesStorage(),
      autoFetch = false,
    )
    composeTestRule.setContent {
      val state by vm.uiState.collectAsState()
      MeteoTabloTheme(isNightMode = false) {
        com.example.ui.MetarTableScreen(
          station = state.station,
          weather = state.weather,
          windUnit = state.windUnit,
          pressureUnit = state.pressureUnit,
          favoriteIcaos = state.favoriteIcaos,
          isCurrentFavorite = state.isCurrentStationFavorite,
          isFullscreen = false,
          windTrend = state.windTrend,
          activeRunway = state.primaryRunwayCalc,
          reciprocalRunway = state.reciprocalRunwayCalc,
          selectedRunwayPairIndex = state.selectedRunwayPairIndex,
          alertConfig = state.alertConfig,
          qnhTrend24h = state.qnhTrend24h,
          weatherHistory24h = state.weatherHistory24h,
          onBack = {},
          onEditRawMetar = {},
          onToggleWindUnit = vm::toggleWindUnit,
          onTogglePressureUnit = vm::togglePressureUnit,
          onToggleFavorite = {},
          onSelectFavoriteStation = {},
          onAddFavorite = {},
          onRemoveFavorite = {},
          onApplyCustomMetar = vm::applyCustomMetar,
          autoRefreshEnabled = state.autoRefreshEnabled,
          autoRefreshIntervalMinutes = state.autoRefreshIntervalMinutes,
          nextAutoRefreshEpochMs = state.nextAutoRefreshEpochMs,
          lastAutoRefreshUtc = state.lastAutoRefreshUtc,
          isLoading = state.isLoading,
          onToggleAutoRefresh = vm::setAutoRefreshEnabled,
          onSelectAutoRefreshInterval = vm::setAutoRefreshInterval,
          onRefreshNow = vm::refresh,
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("metar_table_auto_refresh_bar").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("metar_table_auto_refresh_countdown").assertIsDisplayed()

    composeTestRule.onNodeWithTag("metar_table_auto_refresh_interval_5").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals(5, vm.uiState.value.autoRefreshIntervalMinutes)

    composeTestRule.onNodeWithTag("metar_table_auto_refresh_interval_30").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals(30, vm.uiState.value.autoRefreshIntervalMinutes)

    composeTestRule.onNodeWithTag("metar_table_auto_refresh_switch").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertFalse(vm.uiState.value.autoRefreshEnabled)
    assertEquals(null, vm.uiState.value.nextAutoRefreshEpochMs)

    // Picking 1 min (60s) re-enables auto-refresh cleanly
    composeTestRule.onNodeWithTag("metar_table_auto_refresh_interval_1").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertTrue(vm.uiState.value.autoRefreshEnabled)
    assertEquals(1, vm.uiState.value.autoRefreshIntervalMinutes)
    assertTrue(vm.uiState.value.nextAutoRefreshEpochMs != null)
  }

  @Test
  fun `utam coordinates match N37_37_18 E061_53_48 and station selection stays locked`() {
    val utam = AirportCatalog.findKnown("UTAM")!!
    // N37°37'18" = 37 + 37/60 + 18/3600 = 37.621666...
    // E061°53'48" = 61 + 53/60 + 48/3600 = 61.896666...
    assertEquals(37.621667, utam.latitude, 0.0001)
    assertEquals(61.896667, utam.longitude, 0.0001)

    val vm = MeteoViewModel(
      unitPreferencesStorage = InMemoryUnitPreferencesStorage(),
      autoFetch = false,
    )
    vm.selectStation("UTAM")
    assertEquals("UTAM", vm.uiState.value.station.icao)

    // Switching quickly to UTAA and back to UTAM stays locked on UTAM
    vm.selectStation("UTAA")
    vm.selectStation("UTAM")
    assertEquals("UTAM", vm.uiState.value.station.icao)
    assertEquals(37.621667, vm.uiState.value.station.latitude, 0.0001)
    assertEquals(61.896667, vm.uiState.value.station.longitude, 0.0001)
  }

  @Test
  fun `unit converter calculator functions convert pressure speed and extract bulletin wind`() {
    // Pressure conversions hPa <-> inHg <-> mmHg
    val inHg = UnitConverter.convertPressureCalc(1013.25, UnitConverter.PressureCalcUnit.HPA, UnitConverter.PressureCalcUnit.INHG)
    assertEquals(29.92, inHg, 0.02)
    val mmHg = UnitConverter.convertPressureCalc(1013.25, UnitConverter.PressureCalcUnit.HPA, UnitConverter.PressureCalcUnit.MMHG)
    assertEquals(760.0, mmHg, 1.0)
    val backHpa = UnitConverter.convertPressureCalc(760.0, UnitConverter.PressureCalcUnit.MMHG, UnitConverter.PressureCalcUnit.HPA)
    assertEquals(1013.25, backHpa, 0.5)

    // Speed conversions kt <-> mps <-> kmh
    assertEquals(10.29, UnitConverter.convertWind(20.0, WindSpeedUnit.KT, WindSpeedUnit.MPS), 0.1)
    assertEquals(37.04, UnitConverter.convertWind(20.0, WindSpeedUnit.KT, WindSpeedUnit.KPH), 0.1)
    assertEquals(19.44, UnitConverter.convertWind(10.0, WindSpeedUnit.MPS, WindSpeedUnit.KT), 0.1)

    // Bulletin wind extraction (KT & MPS)
    assertEquals(18.0, UnitConverter.extractFirstWindSpeedKt("METAR UTAM 041000Z 30018G25KT 9999 SCT030")!!, 0.05)
    assertEquals(19.44, UnitConverter.extractFirstWindSpeedKt("TAF UTAA 040900Z 0412/0512 09010MPS 9999")!!, 0.1)

    // Keypad state helper
    var expr = ""
    expr = UnitConverter.applyCalculatorKey(expr, "2")
    expr = UnitConverter.applyCalculatorKey(expr, "5")
    expr = UnitConverter.applyCalculatorKey(expr, ".")
    expr = UnitConverter.applyCalculatorKey(expr, "5")
    assertEquals("25.5", expr)
    expr = UnitConverter.applyCalculatorKey(expr, "⌫")
    assertEquals("25.", expr)
    expr = UnitConverter.applyCalculatorKey(expr, "C")
    assertEquals("", expr)
  }

  @Test
  fun `pressure and speed calculator dialog supports keypad input and unit switching`() {
    val vm = MeteoViewModel(
      unitPreferencesStorage = InMemoryUnitPreferencesStorage(),
      autoFetch = false,
    )
    vm.selectStation("UTAM")
    vm.applyCustomMetar(
      rawMetar = "METAR UTAM 041000Z 30014KT 9999 SCT030 22/10 Q1016",
      rawTaf = "TAF UTAM 040900Z 0412/0512 31020KT 9999 SCT030",
    )

    composeTestRule.setContent {
      MeteoTabloTheme(isNightMode = false) {
        MeteoTabloScreen(viewModel = vm, onFullscreenChanged = {})
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("toolbar_pressure_utility_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    // Keypad present in Pressure mode
    composeTestRule.onNodeWithTag("pressure_utility_calculator_keypad").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("pressure_utility_keypad_clear").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("pressure_utility_keypad_1").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("pressure_utility_keypad_0").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("pressure_utility_keypad_0").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("pressure_utility_keypad_0").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("pressure_utility_qnh_result").performScrollTo().assertTextContains("1000", substring = true)

    // Switch calculator to Wind Speed mode (kt / m/s / km/h)
    composeTestRule.onNodeWithTag("pressure_utility_calc_mode_SPEED").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("pressure_utility_speed_calculator_panel").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("pressure_utility_speed_keypad_clear").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("pressure_utility_speed_keypad_2").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("pressure_utility_speed_keypad_0").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("pressure_utility_speed_result_MPS").performScrollTo().assertTextContains("10.3", substring = true)
    composeTestRule.onNodeWithTag("pressure_utility_speed_result_KPH").performScrollTo().assertTextContains("37.0", substring = true)
  }

  @Test
  fun `raw form interceptor strips charset for perl cgi-lib wdr compatibility`() {
    val server = java.net.ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"))
    val port = server.localPort
    var capturedHeaders = ""
    val serverThread = Thread {
      server.use { srv ->
        srv.soTimeout = 5000
        srv.accept().use { sock ->
          val reader = sock.getInputStream().bufferedReader()
          val lines = mutableListOf<String>()
          while (true) {
            val line = reader.readLine() ?: break
            if (line.isEmpty()) break
            lines.add(line)
          }
          capturedHeaders = lines.joinToString("\n")
          val body = "<html><body>OK</body></html>"
          val resp = "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body"
          sock.getOutputStream().write(resp.toByteArray())
          sock.getOutputStream().flush()
        }
      }
    }
    serverThread.start()

    val client = okhttp3.OkHttpClient.Builder()
      .addInterceptor(com.example.network.RawFormContentTypeInterceptor())
      .build()
    val form = okhttp3.FormBody.Builder()
      .add("user", "meteo")
      .add("pass", "meteo")
      .build()
    val req = okhttp3.Request.Builder()
      .url("http://127.0.0.1:$port/cgi-bin/wdr")
      .post(form)
      .build()
    client.newCall(req).execute().use { resp ->
      assertEquals(200, resp.code)
    }
    serverThread.join(4000)

    val contentTypeLine = capturedHeaders.lines()
      .firstOrNull { it.startsWith("Content-Type:", ignoreCase = true) }
      .orEmpty()
    assertTrue("Expected exact form Content-Type without charset, got: $contentTypeLine", contentTypeLine.equals("Content-Type: application/x-www-form-urlencoded", ignoreCase = true))
  }
}


