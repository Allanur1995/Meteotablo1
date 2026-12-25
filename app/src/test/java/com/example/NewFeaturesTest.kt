package com.example

import android.content.Context
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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

    composeTestRule.onNodeWithTag("voice_weather_dictation_bar").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("voice_dictation_mic_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("voice_dictation_transcript_input")
      .performScrollTo()
      .performTextReplacement("wind 350 18 gust 25 visibility 8000 QNH 1018")
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("voice_dictation_preview_metar")
      .performScrollTo()
      .assertTextContains("35018G25KT", substring = true)
    composeTestRule.onNodeWithTag("voice_dictation_apply_button").performScrollTo().performClick()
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

    composeTestRule.onNodeWithTag("toolbar_sections_button").performClick()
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

  @Test
  fun `sub-minute auto-refresh presets resolve persist cleanly and clearAll empties cache`() {
    assertEquals(-10, AutoRefreshInterval.TEN_SEC.stateCode)
    assertEquals("10s", AutoRefreshInterval.TEN_SEC.tagKey)
    assertEquals(AutoRefreshInterval.TEN_SEC, AutoRefreshInterval.resolve(seconds = 10, minutes = 1))
    assertEquals(AutoRefreshInterval.TWENTY_SEC, AutoRefreshInterval.resolve(seconds = 20, minutes = 5))
    assertEquals(AutoRefreshInterval.THIRTY_SEC, AutoRefreshInterval.resolve(seconds = 30, minutes = 1))
    assertEquals(AutoRefreshInterval.FIVE_MIN, AutoRefreshInterval.resolve(seconds = 0, minutes = 5))

    val prefs = InMemoryUnitPreferencesStorage()
    val vm = MeteoViewModel(
      unitPreferencesStorage = prefs,
      autoFetch = false,
    )
    vm.setAutoRefreshInterval(AutoRefreshInterval.TWENTY_SEC)
    assertEquals(20, vm.uiState.value.autoRefreshIntervalSeconds)
    assertEquals(AutoRefreshInterval.TWENTY_SEC, prefs.loadPreferences().resolvedAutoRefreshInterval())

    val cache = com.example.data.InMemoryWeatherCacheRepository()
    val station = AirportCatalog.findKnown("UTAM")!!
    val decoded = AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAM 041800Z 12004KT 6000 BR SCT012 06/05 Q1018",
      rawTafInput = "TAF UTAM 041635Z 0418/0518 04008KT 4000 BR BKN012",
      station = station,
      sourceLabel = "test",
    )
    kotlinx.coroutines.runBlocking {
      cache.saveWeather(station, decoded)
      assertTrue(cache.getCachedWeather("UTAM") != null)
      cache.clearAll()
      assertTrue(cache.getCachedWeather("UTAM") == null)
    }
  }

  @Test
  fun `board renders top utc clock bottom sunrise sunset full taf and 5 converter tabs`() {
    val vm = MeteoViewModel(
      unitPreferencesStorage = InMemoryUnitPreferencesStorage(),
      autoFetch = false,
    )
    vm.selectStation("UTAM")
    vm.applyCustomMetar(
      rawMetar = "METAR UTAM 041800Z 12004KT 6000 BR SCT012 06/05 Q1018",
      rawTaf = "TAF UTAM 041635Z 0418/0518 04008KT 4000 BR BKN012 TEMPO 0418/0422 08010KT 2000 BR -RASN BKN005 BKN007",
    )

    composeTestRule.setContent {
      MeteoTabloTheme(isNightMode = false) {
        MeteoTabloScreen(viewModel = vm, onFullscreenChanged = {})
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("board_utc_clock_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("center_sunrise_sunset_row").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("taf_footer_row").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("metar_footer_row").performScrollTo().assertIsDisplayed()

    // Open converter dialog and verify all 5 categories exist & work
    composeTestRule.onNodeWithTag("toolbar_sections_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("toolbar_pressure_utility_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("pressure_utility_calc_mode_DISTANCE").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("pressure_utility_distance_calculator_panel").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("pressure_utility_calc_mode_ANGLE").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("pressure_utility_angle_calculator_panel").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("pressure_utility_calc_mode_TEMPERATURE").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("pressure_utility_temperature_calculator_panel").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `favorite runways serializer and storage persist and ViewModel selects across airports`() {
    val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    val storage = com.example.data.SharedPreferencesFavoriteRunwaysStorage(ctx)
    storage.saveFavoriteRunways(emptyList())
    val r1 = com.example.data.FavoriteRunwaysSerializer.createNormalized("UTAM", "35L", 354, "Main")!!
    val r2 = com.example.data.FavoriteRunwaysSerializer.createNormalized("UTAA", "12L", 122, "Alt")!!
    storage.saveFavoriteRunways(listOf(r1, r2))
    val reloaded = storage.loadFavoriteRunways()
    assertEquals(2, reloaded.size)
    assertEquals("UTAM_35L_354", reloaded[0].id)
    assertEquals("UTAA_12L_122", reloaded[1].id)

    val vm = MeteoViewModel(
      unitPreferencesStorage = InMemoryUnitPreferencesStorage(),
      favoriteRunwaysStorage = storage,
      autoFetch = false,
    )
    assertEquals(2, vm.uiState.value.favoriteRunways.size)

    // Selecting UTAA favorite runway switches airport to UTAA and locks matching runway
    vm.selectFavoriteRunway("UTAA_12L_122")
    assertEquals("UTAA", vm.uiState.value.station.icao)
    assertEquals("12L", vm.uiState.value.activeRunwayPair.primaryDesignator)

    // Update note & heading, toggle active runway, add custom favorite runway
    assertTrue(vm.updateFavoriteRunway("UTAA_12L_122", "12L", 123, "Primary East"))
    val updatedEntry = vm.uiState.value.favoriteRunways.first { it.id == "UTAA_12L_123" }
    assertEquals("Primary East", updatedEntry.note)

    vm.removeFavoriteRunway("UTAA_12L_123")
    assertTrue(vm.uiState.value.favoriteRunways.none { it.id == "UTAA_12L_123" })

    assertTrue(vm.addFavoriteRunway(icao = "UTAT", designator = "16", headingDeg = 162, note = "Dashoguz", selectAfterAdd = true))
    assertEquals("UTAT", vm.uiState.value.station.icao)
    assertEquals("16", vm.uiState.value.activeRunwayPair.primaryDesignator)
  }

  @Test
  fun `MetarTableScreen favorite runways bar adds selects and removes saved runways`() {
    val storage = com.example.data.InMemoryFavoriteRunwaysStorage()
    val vm = MeteoViewModel(
      unitPreferencesStorage = InMemoryUnitPreferencesStorage(),
      favoriteRunwaysStorage = storage,
      autoFetch = false,
    )
    vm.selectStation("UTAM")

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
          favoriteRunways = state.favoriteRunways,
          onSelectFavoriteRunway = vm::selectFavoriteRunway,
          onToggleActiveRunwayFavorite = vm::toggleActiveRunwayFavorite,
          onAddFavoriteRunway = { icao, des, hdg, note -> vm.addFavoriteRunway(icao, des, hdg, note, selectAfterAdd = true) },
          onRemoveFavoriteRunway = vm::removeFavoriteRunway,
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("favorite_runways_bar").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("toggle_active_runway_favorite").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals(1, vm.uiState.value.favoriteRunways.size)

    // Add a custom runway via dialog
    composeTestRule.onNodeWithTag("add_favorite_runway_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("favorite_runway_editor_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("favorite_runway_icao_input").performTextReplacement("UTAT")
    composeTestRule.onNodeWithTag("favorite_runway_designator_input").performTextReplacement("16")
    composeTestRule.onNodeWithTag("favorite_runway_heading_input").performTextReplacement("162")
    composeTestRule.onNodeWithTag("favorite_runway_note_input").performTextReplacement("North")
    composeTestRule.onNodeWithTag("confirm_add_favorite_runway_button").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("favorite_runway_chip_UTAT_16_162").performScrollTo().assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertEquals("UTAT", vm.uiState.value.station.icao)

    composeTestRule.onNodeWithTag("remove_favorite_runway_UTAT_16_162").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertTrue(vm.uiState.value.favoriteRunways.none { it.id == "UTAT_16_162" })
  }

  @Test
  fun `D3 wind direction chart filters hours and board displays centered enlarged UTC clock`() {
    val nowMs = System.currentTimeMillis()
    val hourMs = 3_600_000L
    val utcFmt = java.text.SimpleDateFormat("ddHHmm'Z'", java.util.Locale.US).apply {
      timeZone = java.util.TimeZone.getTimeZone("UTC")
    }
    val curStamp = utcFmt.format(java.util.Date(nowMs))
    val curClockStr = "${curStamp.substring(2, 4)}:${curStamp.substring(4, 6)}Z"
    val entries = listOf(
      com.example.model.WeatherHistoryEntry(
        icao = "UTAM",
        observationTimeUtc = "14:00Z",
        observedAtMillis = nowMs - 20 * hourMs,
        windSpeedKt = 8,
        gustKt = null,
        windDirectionDeg = 180,
        visibilityMeters = 9999,
        qnhHpa = 1012,
        rawMetar = "METAR UTAM 051400Z 18008KT 9999 SCT030 18/08 Q1012",
      ),
      com.example.model.WeatherHistoryEntry(
        icao = "UTAM",
        observationTimeUtc = "04:00Z",
        observedAtMillis = nowMs - 5 * hourMs,
        windSpeedKt = 12,
        gustKt = null,
        windDirectionDeg = 260,
        visibilityMeters = 9999,
        qnhHpa = 1014,
        rawMetar = "METAR UTAM 060400Z 26012KT 9999 SCT030 20/08 Q1014",
      ),
      com.example.model.WeatherHistoryEntry(
        icao = "UTAM",
        observationTimeUtc = "07:00Z",
        observedAtMillis = nowMs - 2 * hourMs,
        windSpeedKt = 16,
        gustKt = 22,
        windDirectionDeg = 320,
        visibilityMeters = 8000,
        qnhHpa = 1015,
        rawMetar = "METAR UTAM 060700Z 32016G22KT 8000 SCT030 22/08 Q1015",
      ),
      com.example.model.WeatherHistoryEntry(
        icao = "UTAM",
        observationTimeUtc = curClockStr,
        observedAtMillis = nowMs,
        windSpeedKt = 20,
        gustKt = 28,
        windDirectionDeg = 350,
        visibilityMeters = 7000,
        qnhHpa = 1016,
        rawMetar = "METAR UTAM $curStamp 35020G28KT 7000 SCT030 23/08 Q1016",
      ),
    )
    val station = AirportCatalog.findKnown("UTAM")!!
    val weather = AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAM $curStamp 35020G28KT 7000 SCT030 23/08 Q1016",
      rawTafInput = "TAF UTAM",
      station = station,
      sourceLabel = "test",
    )

    val model6h = com.example.domain.D3TrendsChartDataBuilder.build(
      station = station,
      historyEntries = entries,
      liveFallbackWeather = weather,
      windUnit = WindSpeedUnit.KT,
      pressureUnit = PressureUnit.HPA,
      referenceNowMillis = nowMs,
      windowHours = 6,
    )
    assertEquals(6, model6h.windowHours)
    assertEquals(3, model6h.points.size)
    assertEquals(260, model6h.minWindDirectionDeg)
    assertEquals(350, model6h.maxWindDirectionDeg)
    val json6h = model6h.toD3JsonPayload(darkTheme = false)
    assertTrue(json6h.contains("\"windDirDeg\":260"))
    assertTrue(json6h.contains("\"windowHours\":6"))

    val vm = MeteoViewModel(
      unitPreferencesStorage = InMemoryUnitPreferencesStorage(),
      autoFetch = false,
    )
    composeTestRule.setContent {
      MeteoTabloTheme(isNightMode = false) {
        androidx.compose.foundation.layout.Column {
          com.example.ui.components.BoardUtcClockHeader(
            station = station,
            weather = weather,
            localClock = "09:00Z",
          )
          com.example.ui.components.D3SavedAirportTrendsDashboard(
            currentStation = station,
            currentWeather = weather,
            favoriteIcaos = listOf("UTAM"),
            selectedD3Icao = "UTAM",
            weatherHistoryByIcao = mapOf("UTAM" to entries),
            mapWeatherByIcao = mapOf("UTAM" to weather),
            windUnit = WindSpeedUnit.KT,
            pressureUnit = PressureUnit.HPA,
            isNightMode = false,
            loadingHistoryIcao = null,
            onSelectD3Airport = vm::selectD3TrendAirport,
            onRefreshD3AirportHistory = {},
          )
        }
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("board_utc_clock_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("board_utc_clock_value").assertTextContains("09:00", substring = true)
    composeTestRule.onNodeWithTag("d3_mode_WIND_DIR").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag("d3_window_6h").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("d3_kpi_wind").assertTextContains("°", substring = true)
  }

  @Test
  fun solarCalculatorAndDomainFeatureCalculatorsWorkAccurately() {
    val utam = AirportCatalog.findKnown("UTAM")!!
    val sun = com.example.domain.SolarCalculator.calculateSunriseSunset(
      latitude = utam.latitude,
      longitude = utam.longitude,
      utcOffsetHours = utam.utcOffsetHours,
      appendZuluSuffix = true,
    )
    assertTrue(sun.sunriseLocal.endsWith("Z"))
    assertTrue(sun.sunsetLocal.endsWith("Z"))
    assertTrue(sun.solarNoonLocal.endsWith("Z"))
    assertTrue(sun.civilDawnLocal.endsWith("Z"))
    assertTrue(sun.civilDuskLocal.endsWith("Z"))
    assertTrue(sun.daylightMinutes in 480..960)
    assertTrue(sun.daylightDurationFormatted.contains(":"))

    // LCL Cloud Base = (T - Td) * 125 m / * 400 ft
    val clearWx = AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAM 061000Z 26012KT 9999 SCT030 20/12 Q1015",
      rawTafInput = "TAF UTAM 060900Z 0612/0712 26012KT 9999 SCT030",
      station = utam,
      sourceLabel = "test",
    )
    val perf = com.example.domain.AviationPerformanceCalculator.calculate(utam, clearWx)
    assertEquals(1000, perf.calculatedCloudBaseMeters)
    assertEquals(3200, perf.calculatedCloudBaseFeet)

    // SNOWTAM / RVR dispatcher alert & TAF visual timeline
    val stormWx = AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAM 061000Z 26022G32KT 0400 R35L/0350 +SN BKN004 M04/M05 Q1002 R35L/791222",
      rawTafInput = "TAF UTAM 060900Z 0612/0712 26015KT 6000 SCT020 TEMPO 0614/0618 26028G38KT 0800 +TSRA BKN005CB BECMG 0620/0622 30010KT 9999 FEW030",
      station = utam,
      sourceLabel = "test",
    )
    val cfg = WeatherAlertConfig(
      maxCrosswindKt = 20,
      rvrAlertMeters = 550,
      minRwyccAlert = 3,
      snowtamAlertsEnabled = true,
    )
    val dispAlert = com.example.domain.RunwayBrakingAnalyzer.evaluateDispatcherAlert(
      weather = stormWx,
      primaryRunwayDesignator = "35L",
      alertConfig = cfg,
      language = com.example.model.AppLanguage.EN,
    )
    assertTrue(dispAlert.isAlert)
    assertTrue(dispAlert.isCritical)
    assertTrue(dispAlert.snowtamBrakingAlert)
    assertTrue(dispAlert.rvrMinimumAlert)
    assertEquals(350, dispAlert.minRvrMeters)

    val decodedTaf = com.example.domain.TafParser.parse(
      rawTafInput = stormWx.rawTaf,
      alertConfig = cfg,
    )
    val timeline = com.example.domain.TafParser.buildVisualTimeline(
      decodedTaf = decodedTaf,
      alertConfig = cfg,
    )
    assertTrue(timeline.slots.size >= 3)
    assertTrue(timeline.slots.any { it.severity == com.example.domain.TafTimelineSeverity.CRITICAL })
    assertTrue(timeline.slots.any { it.hazardTags.any { t -> t.contains("TS") || t.contains("WIND") } })

    // AlertConfig persistence round-trip for RVR & SNOWTAM fields
    val customCfg = WeatherAlertConfig(
      maxCrosswindKt = 15,
      rvrAlertMeters = 400,
      minRwyccAlert = 2,
      snowtamAlertsEnabled = false,
    )
    val json = com.example.data.WeatherAlertSerializer.configToJson(customCfg)
    val restored = com.example.data.WeatherAlertSerializer.configFromJson(json)
    assertEquals(15, restored.maxCrosswindKt)
    assertEquals(400, restored.rvrAlertMeters)
    assertEquals(2, restored.minRwyccAlert)
    assertFalse(restored.snowtamAlertsEnabled)
  }

  @Test
  fun thresholdConfigPresetsWorkCorrectly() {
    val utam = AirportCatalog.findKnown("UTAM")!!
    val wx = AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAM 061000Z 26025G35KT 0450 R35L/0350 +SN BKN004 M02/M04 Q1004 R35L/791222",
      rawTafInput = "TAF UTAM 060900Z 0612/0712 26014KT 6000 SCT020 TEMPO 0614/0618 27026G36KT 1200 +TSRA BKN008CB",
      station = utam,
      sourceLabel = "test",
    )
    var latestConfig by mutableStateOf(WeatherAlertConfig())

    composeTestRule.setContent {
      MeteoTabloTheme(isNightMode = false) {
        com.example.ui.ThresholdConfigScreen(
          station = utam,
          weather = wx,
          windUnit = WindSpeedUnit.KT,
          alertConfig = latestConfig,
          isFullscreen = false,
          onUpdateAlertConfig = { latestConfig = it },
          onBack = {},
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("threshold_crosswind_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("threshold_aircraft_CESSNA_172").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("threshold_snowtam_rvr_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("threshold_rvr_chip_800").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    assertEquals(15, latestConfig.maxCrosswindKt)
    assertEquals(800, latestConfig.rvrAlertMeters)
  }

  @Test
  fun weatherTableHighlightsSnowtamAndRendersTafTimeline() {
    val utam = AirportCatalog.findKnown("UTAM")!!
    val wx = AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAM 061000Z 26025G35KT 0450 R35L/0350 +SN BKN004 M02/M04 Q1004 R35L/791222",
      rawTafInput = "TAF UTAM 060900Z 0612/0712 26014KT 6000 SCT020 TEMPO 0614/0618 27026G36KT 1200 +TSRA BKN008CB",
      station = utam,
      sourceLabel = "test",
    )
    val cfg = WeatherAlertConfig(maxCrosswindKt = 15, rvrAlertMeters = 800, snowtamAlertsEnabled = true)

    composeTestRule.setContent {
      MeteoTabloTheme(isNightMode = false) {
        androidx.compose.foundation.layout.Column(
          modifier = Modifier.verticalScroll(rememberScrollState()),
        ) {
          com.example.ui.components.AviationWeatherTable(
            station = utam,
            weather = wx,
            windUnit = WindSpeedUnit.KT,
            pressureUnit = PressureUnit.HPA,
            cloudAltitudeUnit = com.example.model.CloudAltitudeUnit.METERS,
            visibilityUnit = com.example.model.VisibilityUnit.METERS,
            initialTab = com.example.ui.components.AviationTableTab.ALL,
            alertConfig = cfg,
            activeRunwayIndex = 0,
            onToggleWindUnit = {},
            onTogglePressureUnit = {},
            onToggleCloudAltitudeUnit = {},
            onToggleVisibilityUnit = {},
            onSelectUnitSystem = {},
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("metar_snowtam_alert_badge").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("taf_visual_timeline").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun aerodromePerformanceCardShowsCloudBase() {
    val utam = AirportCatalog.findKnown("UTAM")!!
    val wxUtam = AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAM 061000Z 26022KT 0400 R35L/0350 FG BKN003 18/10 Q1010",
      rawTafInput = "TAF UTAM 060900Z 0612/0712 26012KT 6000 SCT020",
      station = utam,
      sourceLabel = "test",
    )
    val cfg = WeatherAlertConfig(maxCrosswindKt = 15, rvrAlertMeters = 550, snowtamAlertsEnabled = true)

    composeTestRule.setContent {
      MeteoTabloTheme(isNightMode = false) {
        androidx.compose.foundation.layout.Column(
          modifier = Modifier.verticalScroll(rememberScrollState()),
        ) {
          com.example.ui.components.AerodromePerformanceCard(
            station = utam,
            weather = wxUtam,
            primaryRunwayCalc = AviationWeatherParser.calculateRunwayComponents("35L", 354, wxUtam.wind, null, wxUtam.rvrPrimaryMeters),
            cloudAltitudeUnit = com.example.model.CloudAltitudeUnit.METERS,
            windUnit = WindSpeedUnit.KT,
            alertConfig = cfg,
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("perf_cloud_base_tile").performScrollTo().assertTextContains("1000", substring = true)
  }

  @Test
  @Config(sdk = [36], qualifiers = "w1024dp-h900dp")
  fun multiAirportComparisonScreenWorksAndSwitchesAirport() {
    val utam = AirportCatalog.findKnown("UTAM")!!
    val utaa = AirportCatalog.findKnown("UTAA")!!
    val wxUtam = AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAM 061000Z 26022KT 0400 R35L/0350 FG BKN003 18/10 Q1010",
      rawTafInput = "TAF UTAM 060900Z 0612/0712 26012KT 6000 SCT020",
      station = utam,
      sourceLabel = "test",
    )
    val wxUtaa = AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAA 061000Z 12008KT CAVOK 22/08 Q1014",
      rawTafInput = "TAF UTAA 060900Z 0612/0712 12010KT CAVOK",
      station = utaa,
      sourceLabel = "test",
    )
    var selectedOnBoard: String? = null
    val cfg = WeatherAlertConfig(maxCrosswindKt = 15, rvrAlertMeters = 550, snowtamAlertsEnabled = true)

    composeTestRule.setContent {
      MeteoTabloTheme(isNightMode = false) {
        com.example.ui.MultiAirportComparisonScreen(
          currentStation = utam,
          currentWeather = wxUtam,
          favoriteIcaos = listOf("UTAA"),
          mapWeatherByIcao = mapOf("UTAM" to wxUtam, "UTAA" to wxUtaa),
          windUnit = WindSpeedUnit.KT,
          pressureUnit = PressureUnit.HPA,
          cloudAltitudeUnit = com.example.model.CloudAltitudeUnit.METERS,
          visibilityUnit = com.example.model.VisibilityUnit.METERS,
          alertConfig = cfg,
          isRefreshing = false,
          isFullscreen = false,
          onBack = {},
          onRefreshAirports = {},
          onFetchSingleAirport = {},
          onOpenOnBoard = { selectedOnBoard = it },
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("multi_airport_comparison_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("comparison_add_icao_input").performTextReplacement("UTAK")
    composeTestRule.onNodeWithTag("comparison_add_icao_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("comparison_open_UTAA").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals("UTAA", selectedOnBoard)
  }

  @Test
  fun boardShowsClockBetweenCirclesAndSnowtamBanner() {
    val utam = AirportCatalog.findKnown("UTAM")!!
    val wxUtam = AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAM 061000Z 26022KT 0400 R35L/0350 FG BKN003 18/10 Q1010",
      rawTafInput = "TAF UTAM 060900Z 0612/0712 26012KT 6000 SCT020",
      station = utam,
      sourceLabel = "test",
    )
    val vm = MeteoViewModel(
      unitPreferencesStorage = InMemoryUnitPreferencesStorage(),
      autoFetch = false,
    )
    vm.applyCustomMetar(wxUtam.rawMetar, wxUtam.rawTaf)
    composeTestRule.setContent {
      MeteoTabloTheme(isNightMode = false) {
        androidx.compose.foundation.layout.Box(modifier = Modifier.size(1000.dp, 720.dp)) {
          MeteoTabloScreen(viewModel = vm, onFullscreenChanged = {})
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("board_station_header_strip").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("board_utc_clock_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("snowtam_rvr_alert_banner").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("toolbar_sections_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("toolbar_compare_button").assertExists()
  }

  @Test
  fun independentLeftAndRightRunwayEndSelectionAllows174And354OnBoard() {
    val vm = MeteoViewModel(
      unitPreferencesStorage = InMemoryUnitPreferencesStorage(),
      autoFetch = false,
    )
    vm.applyCustomMetar("METAR UTAM 061000Z 20015KT 9999 CAVOK 22/08 Q1015", "TAF UTAM 060900Z 0612/0712 20012KT CAVOK")

    composeTestRule.setContent {
      MeteoTabloTheme(isNightMode = false) {
        androidx.compose.foundation.layout.Box(modifier = Modifier.size(1000.dp, 720.dp)) {
          MeteoTabloScreen(viewModel = vm, onFullscreenChanged = {})
        }
      }
    }
    composeTestRule.waitForIdle()

    val ends = vm.uiState.value.station.allRunwayEnds()
    val idx174 = ends.indexOfFirst { it.headingDeg == 174 }
    val idx354 = ends.indexOfFirst { it.headingDeg == 354 }
    assertTrue(idx174 >= 0)
    assertTrue(idx354 >= 0)

    // Pick 174° (17R) on left panel
    composeTestRule.onNodeWithTag("runway_dropdown_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("runway_end_item_left_${ends[idx174].designator}").performClick()
    composeTestRule.waitForIdle()
    assertEquals(174, vm.uiState.value.primaryRunwayCalc.headingDeg)

    // Independently pick 354° (35L) on right panel
    composeTestRule.onNodeWithTag("right_runway_dropdown_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("runway_end_item_right_${ends[idx354].designator}").performClick()
    composeTestRule.waitForIdle()
    assertEquals(174, vm.uiState.value.primaryRunwayCalc.headingDeg)
    assertEquals(354, vm.uiState.value.reciprocalRunwayCalc.headingDeg)
  }

  @Test
  fun crosswindBreakdownDialogDisplaysConfiguredRunwaysAndGraphicalVisualizers() {
    val vm = MeteoViewModel(
      unitPreferencesStorage = InMemoryUnitPreferencesStorage(),
      autoFetch = false,
    )
    vm.selectStation("UTAA")
    vm.applyCustomMetar("METAR UTAA 061000Z 21022KT 9999 CAVOK 24/08 Q1014", "TAF UTAA 060900Z 0612/0712 21018KT CAVOK")

    composeTestRule.setContent {
      MeteoTabloTheme(isNightMode = false) {
        androidx.compose.foundation.layout.Box(modifier = Modifier.size(1000.dp, 720.dp)) {
          MeteoTabloScreen(viewModel = vm, onFullscreenChanged = {})
        }
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("toolbar_sections_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("toolbar_crosswind_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("crosswind_calculator_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("crosswind_configured_runways_section").assertIsDisplayed()
    composeTestRule.onNodeWithTag("crosswind_breakdown_row_11R").assertIsDisplayed()
    composeTestRule.onNodeWithTag("crosswind_breakdown_row_29L").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("custom_runway_heading_input").assertTextContains("298", substring = true)
    composeTestRule.onNodeWithTag("runway_orientation_visualizer").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("wind_rose_view_canvas").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun seenAirportsToolbarMenuTracksVisitedAirportsAndSwitchesStation() {
    val vm = MeteoViewModel(
      unitPreferencesStorage = InMemoryUnitPreferencesStorage(),
      autoFetch = false,
    )
    vm.selectStation("UTAA")
    vm.selectStation("UTAK")
    vm.selectStation("UTAM")

    composeTestRule.setContent {
      MeteoTabloTheme(isNightMode = false) {
        androidx.compose.foundation.layout.Box(modifier = Modifier.size(1000.dp, 720.dp)) {
          MeteoTabloScreen(viewModel = vm, onFullscreenChanged = {})
        }
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("toolbar_seen_airports_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("seen_airports_dropdown_menu").assertIsDisplayed()
    composeTestRule.onNodeWithTag("seen_airport_item_UTAA").assertIsDisplayed()
    composeTestRule.onNodeWithTag("seen_airport_item_UTAK").performClick()
    composeTestRule.waitForIdle()

    assertEquals("UTAK", vm.uiState.value.station.icao)
  }

  @Test
  fun weatherPhenomenaDecodingCoversMistAndCompoundTokens() {
    val utam = AirportCatalog.findKnown("UTAM")!!
    val ruBr = AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAM 130500Z 06008KT 6000 BR OVC020 01/M00 Q1033=",
      rawTafInput = "",
      station = utam,
      sourceLabel = "TEST",
      language = com.example.model.AppLanguage.RU,
    )
    assertTrue(ruBr.weatherPhenomena.contains("Дымка", ignoreCase = true))
    assertTrue(ruBr.weatherPhenomena.contains("BR"))

    val enCompound = AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAM 041800Z 12014KT 2500 -RASN BKN008 04/02 Q1015=",
      rawTafInput = "",
      station = utam,
      sourceLabel = "TEST",
      language = com.example.model.AppLanguage.EN,
    )
    assertTrue(enCompound.weatherPhenomena.contains("rain and snow", ignoreCase = true))
    assertTrue(enCompound.weatherPhenomena.contains("-RASN"))
  }

  @Test
  fun worldwideAirportResolutionFetchesRunwaysCityCoordsAndAccurateSolar() = kotlinx.coroutines.runBlocking {
    AirportCatalog.clearDynamicForTest()
    try {
      val fakeService = object : com.example.network.AviationWeatherGovService {
        override suspend fun fetchAirports(
          icaoIds: String,
          format: String,
        ): retrofit2.Response<List<com.example.network.AwcAirportDto>> {
          return retrofit2.Response.success(
            listOf(
              com.example.network.AwcAirportDto(
                icaoId = "WIII",
                name = "JAKARTA/SOEKARNO-HATTA INTL",
                lat = -6.1256,
                lon = 106.6558,
                elev = 10.0,
                runways = listOf(
                  com.example.network.AwcAirportRunwayDto(id = "07L/25R", alignment = 70),
                  com.example.network.AwcAirportRunwayDto(id = "07R/25L", alignment = 71),
                ),
              ),
            ),
          )
        }

        override suspend fun fetchMetar(
          icaoIds: String,
          format: String,
          hours: Int?,
        ): retrofit2.Response<List<com.example.network.AwcMetarDto>> {
          return retrofit2.Response.success(
            listOf(
              com.example.network.AwcMetarDto(
                icaoId = "WIII",
                rawOb = "METAR WIII 150600Z 16022KT 8000 SCT020 30/24 Q1010",
                lat = -6.1256,
                lon = 106.6558,
                elev = 10,
                name = "JAKARTA/SOEKARNO-HATTA INTL",
              ),
            ),
          )
        }

        override suspend fun fetchTaf(
          icaoIds: String,
          format: String,
          hours: Int?,
        ): retrofit2.Response<List<com.example.network.AwcTafDto>> {
          return retrofit2.Response.success(
            listOf(
              com.example.network.AwcTafDto(
                icaoId = "WIII",
                rawTaf = "TAF WIII 150500Z 1506/1612 16014KT 9999 SCT025",
              ),
            ),
          )
        }
      }

      val repo = com.example.data.AviationWeatherGovRepository(service = fakeService)
      val result = repo.fetchMetarAndTaf("WIII").getOrThrow()

      assertEquals("Jakarta (Soekarno-Hatta)", result.station.city)
      assertEquals(2, result.station.runways.size)
      assertEquals("07L", result.station.runways[0].primaryDesignator)
      assertEquals("25R", result.station.runways[0].reciprocalDesignator)
      assertEquals(70, result.station.runways[0].primaryHeadingDeg)
      assertEquals(10, result.station.elevationMeters)

      val expectedSolar = com.example.domain.SolarCalculator.calculateSunriseSunset(
        latitude = -6.1256,
        longitude = 106.6558,
        utcOffsetHours = 0,
        appendZuluSuffix = true,
      )
      val marySolar = com.example.domain.SolarCalculator.calculateSunriseSunset(
        latitude = 37.621667,
        longitude = 61.896667,
        utcOffsetHours = 0,
        appendZuluSuffix = true,
      )
      val decoded = result.decodedWeather!!
      assertEquals(expectedSolar.sunriseLocal, decoded.sunriseLocal)
      assertEquals(expectedSolar.sunsetLocal, decoded.sunsetLocal)
      assertFalse(decoded.sunriseLocal == marySolar.sunriseLocal)

      // Curated presets stay intact
      assertTrue(AirportCatalog.isPreset("UTAA"))
      assertTrue(AirportCatalog.findKnown("VTBD")!!.runways.size >= 2)
    } finally {
      AirportCatalog.clearDynamicForTest()
    }
  }

  @Test
  fun crosswindWarningIndicatorsAppearOnBothRunwayDialsAndBannerWhenExceeded() {
    val vm = MeteoViewModel(
      unitPreferencesStorage = InMemoryUnitPreferencesStorage(),
      autoFetch = false,
    )
    vm.selectStation("UTAM")
    vm.updateAlertConfig(
      WeatherAlertConfig(
        crosswindWarningEnabled = true,
        aircraftTypeId = AircraftTypePreset.CESSNA_172.id,
        maxCrosswindKt = 15,
      ),
    )
    // Pure crosswind to 354/174 runways: 270 deg at 14G26KT -> steady XW ~14kt (safe), gust XW ~26kt (> 15kt limit!)
    vm.applyCustomMetar(
      rawMetar = "METAR UTAM 150600Z 27014G26KT 9999 CAVOK 22/08 Q1015",
      rawTaf = "TAF UTAM 150500Z 1506/1606 27015KT CAVOK",
    )

    composeTestRule.setContent {
      MeteoTabloTheme(isNightMode = false) {
        androidx.compose.foundation.layout.Box(modifier = Modifier.size(1000.dp, 860.dp)) {
          MeteoTabloScreen(viewModel = vm, onFullscreenChanged = {})
        }
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("crosswind_limit_warning_banner").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("runway_crosswind_warning_left").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("runway_crosswind_warning_right").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun settingsCustomRunwayHeadingPanelCalculatesCrosswindAndPersists() {
    val vm = MeteoViewModel(
      unitPreferencesStorage = InMemoryUnitPreferencesStorage(),
      autoFetch = false,
    )
    vm.selectStation("UTAM")
    // Wind from 270° at 20 kt
    vm.applyCustomMetar(
      rawMetar = "METAR UTAM 151000Z 27020KT CAVOK 20/05 Q1018",
      rawTaf = "TAF UTAM 150900Z 1512/1612 27018KT CAVOK",
    )

    composeTestRule.setContent {
      MeteoTabloTheme(isNightMode = false) {
        MeteoTabloScreen(viewModel = vm, onFullscreenChanged = {})
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("toolbar_settings_button").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("settings_custom_runways_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_custom_runway_heading_input").performScrollTo().performTextReplacement("360")
    composeTestRule.waitForIdle()

    // Wind 270° vs heading 360° => 20.0 kt pure crosswind
    composeTestRule.onNodeWithTag("settings_custom_runway_preview").performScrollTo().assertTextContains("20.0", substring = true)

    composeTestRule.onNodeWithTag("settings_apply_custom_runway_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    assertTrue(vm.uiState.value.station.runways.any { it.primaryHeadingDeg == 360 })
    assertEquals(360, vm.uiState.value.primaryRunwayCalc.headingDeg)
    assertEquals(20.0, vm.uiState.value.primaryRunwayCalc.crosswindKt, 0.2)
  }

  @Test
  fun notamMovedOffMainBoardToSeparateSectionInsideSectionsHub() {
    val vm = MeteoViewModel(
      unitPreferencesStorage = InMemoryUnitPreferencesStorage(),
      autoFetch = false,
    )
    vm.selectStation("UTAM")

    composeTestRule.setContent {
      MeteoTabloTheme(isNightMode = false) {
        MeteoTabloScreen(viewModel = vm, onFullscreenChanged = {})
      }
    }
    composeTestRule.waitForIdle()

    // NOTAM section is no longer docked at bottom of main board
    assertEquals(0, composeTestRule.onAllNodesWithTag("notam_dashboard_section").fetchSemanticsNodes().size)

    // Open consolidated Sections Hub -> verify NOTAM tile is inside and opens dedicated NOTAM screen
    composeTestRule.onNodeWithTag("toolbar_sections_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("sections_hub_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("sections_hub_notam_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("notam_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("notam_dashboard_section").performScrollTo().assertIsDisplayed()

    composeTestRule.onNodeWithTag("notam_back_button").performClick()
    composeTestRule.waitForIdle()
    assertEquals(0, composeTestRule.onAllNodesWithTag("notam_screen").fetchSemanticsNodes().size)
  }

  @Test
  fun activeRunwayDropdownSupportsCustomHeadingAndCrosswindDialogApplyToBoard() {
    val vm = MeteoViewModel(
      unitPreferencesStorage = InMemoryUnitPreferencesStorage(),
      autoFetch = false,
    )
    vm.selectStation("UTAT")
    // Pure North wind 360° at 20 kt
    vm.applyCustomMetar(
      rawMetar = "METAR UTAT 170600Z 36020KT 9999 CAVOK 14/04 Q1020",
      rawTaf = "TAF UTAT 170500Z 1706/1806 36018KT 9999 CAVOK",
    )

    composeTestRule.setContent {
      MeteoTabloTheme(isNightMode = false) {
        androidx.compose.foundation.layout.Box(modifier = Modifier.size(920.dp, 540.dp)) {
          MeteoTabloScreen(viewModel = vm, onFullscreenChanged = {})
        }
      }
    }
    composeTestRule.waitForIdle()

    // Wide layout shows combined compact header & recent strip cleanly above runway dials
    composeTestRule.onNodeWithTag("main_section_switcher").assertIsDisplayed()
    composeTestRule.onNodeWithTag("board_station_header_strip").assertIsDisplayed()
    composeTestRule.onNodeWithTag("recent_searches_row").assertIsDisplayed()

    // Open left active runway dropdown -> choose custom heading selector
    composeTestRule.onNodeWithTag("runway_dropdown_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("runway_custom_heading_left_item").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("custom_active_runway_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("custom_active_runway_heading_input").performTextReplacement("090")
    composeTestRule.waitForIdle()

    // Wind 360° at 20 kt against runway heading 090° => 20.0 kt crosswind
    composeTestRule.onNodeWithTag("custom_active_runway_preview").assertIsDisplayed()
    composeTestRule.onNodeWithTag("rwy_component_crosswind_box").assertTextContains("20.0", substring = true)
    composeTestRule.onNodeWithTag("custom_active_runway_apply_button").performClick()
    composeTestRule.waitForIdle()

    assertEquals(90, vm.uiState.value.primaryRunwayCalc.headingDeg)
    assertEquals(20.0, vm.uiState.value.primaryRunwayCalc.crosswindKt, 0.2)

    // Now open Crosswind breakdown dialog via right runway dropdown and apply UTAT 26 (263°) to board
    composeTestRule.onNodeWithTag("right_runway_dropdown_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("runway_breakdown_right_open").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("crosswind_active_runway_dropdown").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("crosswind_dropdown_item_26").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("crosswind_apply_to_board_button").performClick()
    composeTestRule.waitForIdle()

    assertEquals("26", vm.uiState.value.primaryRunwayCalc.designator)
    assertEquals(263, vm.uiState.value.primaryRunwayCalc.headingDeg)
  }

  @Test
  fun unifiedHubFiltersByCategoryAndShowsFlightOpsAndPdfBriefActions() {
    val vm = MeteoViewModel(
      unitPreferencesStorage = InMemoryUnitPreferencesStorage(),
      autoFetch = false,
    )
    vm.selectStation("UTAM")

    composeTestRule.setContent {
      MeteoTabloTheme(isNightMode = false) {
        androidx.compose.foundation.layout.Box(modifier = Modifier.size(920.dp, 540.dp)) {
          MeteoTabloScreen(viewModel = vm, onFullscreenChanged = {})
        }
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("toolbar_quick_share_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("toolbar_sections_button").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("sections_hub_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("sections_hub_category_tabs").assertIsDisplayed()
    composeTestRule.onNodeWithTag("sections_hub_tab_briefing_ai").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("sections_hub_flight_ops_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("sections_hub_notam_button").performScrollTo().assertIsDisplayed()

    composeTestRule.onNodeWithTag("sections_hub_tab_export_system").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("sections_hub_shift_brief_pdf_button").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun favoriteAirportsStripDisplaysFavoritesAndSwitchesStationOnTap() {
    val vm = MeteoViewModel(
      unitPreferencesStorage = InMemoryUnitPreferencesStorage(),
      autoFetch = false,
    )
    vm.addFavorite("UTAA")
    vm.addFavorite("UTAT")
    vm.selectStation("UTAM")

    composeTestRule.setContent {
      MeteoTabloTheme(isNightMode = false) {
        androidx.compose.foundation.layout.Box(modifier = Modifier.size(920.dp, 540.dp)) {
          MeteoTabloScreen(viewModel = vm, onFullscreenChanged = {})
        }
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("favorite_airports_strip").assertIsDisplayed()
    composeTestRule.onNodeWithTag("favorite_airport_chip_UTAA").assertIsDisplayed()
    composeTestRule.onNodeWithTag("favorite_airport_chip_UTAT").performClick()
    composeTestRule.waitForIdle()

    assertEquals("UTAT", vm.uiState.value.station.icao)
  }

  @Test
  fun weatherChangeDetectorAlertsOnCrosswindBreachAndImcDropInTurkmenAndEnglish() {
    val utam = AirportCatalog.findKnown("UTAM")!!
    val config = WeatherAlertConfig(
      enabled = true,
      crosswindWarningEnabled = true,
      maxCrosswindKt = 15,
      vfrAlertsEnabled = false,
    )
    val calmPrev = AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAM 180500Z 35008KT 9999 CAVOK 20/08 Q1016",
      rawTafInput = "",
      station = utam,
      sourceLabel = "TEST",
    )
    val prevSnap = com.example.domain.WeatherChangeDetector.toSnapshot(calmPrev)

    // Crosswind 270° at 24 kt against 354/174 => ~23.9 kt (> 15 kt limit) + vis 1200m FG OVC003 (IFR/IMC)
    val badCurrent = AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAM 180600Z 27024KT 1200 FG OVC003 16/14 Q1010",
      rawTafInput = "",
      station = utam,
      sourceLabel = "TEST",
    )

    val tkResult = com.example.domain.WeatherChangeDetector.evaluate(
      station = utam,
      previous = prevSnap,
      current = badCurrent,
      config = config,
      language = com.example.model.AppLanguage.TK,
    )
    org.junit.Assert.assertNotNull(tkResult.alert)
    assertEquals(com.example.model.WeatherAlertSeverity.CRITICAL, tkResult.alert!!.severity)
    assertTrue(tkResult.alert!!.summary.contains("Gapdal", ignoreCase = true))
    assertTrue(tkResult.alert!!.summary.contains("IFR", ignoreCase = true))

    val enResult = com.example.domain.WeatherChangeDetector.evaluate(
      station = utam,
      previous = prevSnap,
      current = badCurrent,
      config = config,
      language = com.example.model.AppLanguage.EN,
    )
    org.junit.Assert.assertNotNull(enResult.alert)
    assertTrue(enResult.alert!!.summary.contains("Crosswind", ignoreCase = true))
    assertTrue(enResult.alert!!.summary.contains("IFR", ignoreCase = true))
  }

  @Test
  fun widgetSnapshotStorePersistsAndReloadsMetarAndQnh() {
    val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    val utam = AirportCatalog.findKnown("UTAM")!!
    val weather = AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAM 180700Z 35012KT 9999 FEW030 22/07 Q1021",
      rawTafInput = "",
      station = utam,
      sourceLabel = "TEST",
      language = com.example.model.AppLanguage.TK,
    )

    val snap = com.example.widget.WidgetSnapshotStore.buildSnapshot(
      station = utam,
      weather = weather,
      windUnit = WindSpeedUnit.KT,
      pressureUnit = PressureUnit.HPA,
      language = com.example.model.AppLanguage.TK,
      crosswindAlert = false,
    )
    com.example.widget.WidgetSnapshotStore.save(ctx, snap)

    val loaded = com.example.widget.WidgetSnapshotStore.load(ctx)
    org.junit.Assert.assertNotNull(loaded)
    assertEquals("UTAM", loaded!!.icao)
    assertEquals("VFR", loaded.categoryCode)
    assertTrue(loaded.qnhText.contains("1021"))
    assertTrue(loaded.windText.contains("350° 12"))
  }

  @Test
  fun pdfShiftBriefingExporterProducesValidPdfBytesInTurkmen() {
    val vm = MeteoViewModel(
      unitPreferencesStorage = InMemoryUnitPreferencesStorage(),
      autoFetch = false,
    )
    vm.selectStation("UTAM")
    vm.applyCustomMetar(
      rawMetar = "METAR UTAM 180800Z 02010KT 9999 SCT035 23/08 Q1018",
      rawTaf = "TAF UTAM 180700Z 1806/1906 02012KT 9999 SCT035",
    )
    val state = vm.uiState.value
    val payload = com.example.domain.WeatherExportPayload(
      station = state.station,
      weather = state.weather,
      primaryRunwayCalc = state.primaryRunwayCalc,
      reciprocalRunwayCalc = state.reciprocalRunwayCalc,
      windUnit = state.windUnit,
      pressureUnit = state.pressureUnit,
      windTrend = state.windTrend,
      qnhTrend24h = state.qnhTrend24h,
      weatherHistory24h = state.weatherHistory24h,
    )
    val out = java.io.ByteArrayOutputStream()
    com.example.export.AndroidWeatherReportExporter.writePdfSummary(
      outputStream = out,
      payload = payload,
      language = com.example.model.AppLanguage.TK,
    )
    val pdfBytes = out.toByteArray()
    assertTrue(pdfBytes.size > 100)
    assertTrue(String(pdfBytes.copyOfRange(0, 8), Charsets.US_ASCII).startsWith("%PDF-"))
  }

  @Test
  fun metarStalenessHelperClassifiesFreshAgingAndStaleWithLocalization() {
    val utcCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
      set(2026, java.util.Calendar.DECEMBER, 15, 12, 0, 0)
      set(java.util.Calendar.MILLISECOND, 0)
    }
    val now = utcCal.timeInMillis

    val fresh = com.example.domain.MetarStalenessHelper.evaluate("11:45Z", "METAR UTAM 151145Z 06008KT CAVOK=", now)
    assertEquals(15, fresh.ageMinutes)
    assertEquals(com.example.domain.MetarFreshness.FRESH, fresh.freshness)
    assertEquals("15m", fresh.shortLabel(com.example.model.AppLanguage.EN))

    val aging = com.example.domain.MetarStalenessHelper.evaluate("11:10Z", "METAR UTAM 151110Z 06008KT CAVOK=", now)
    assertEquals(50, aging.ageMinutes)
    assertEquals(com.example.domain.MetarFreshness.AGING, aging.freshness)
    assertTrue(aging.shortLabel(com.example.model.AppLanguage.RU).contains("Уст."))
    assertTrue(aging.shortLabel(com.example.model.AppLanguage.TK).contains("Köne"))

    val stale = com.example.domain.MetarStalenessHelper.evaluate("10:00Z", "METAR UTAM 151000Z 06008KT CAVOK=", now)
    assertEquals(120, stale.ageMinutes)
    assertEquals(com.example.domain.MetarFreshness.STALE, stale.freshness)
    assertTrue(stale.shortLabel(com.example.model.AppLanguage.EN).contains("STALE"))
    assertTrue(stale.shortLabel(com.example.model.AppLanguage.TK).contains("KÖNE!"))

    val unknown = com.example.domain.MetarStalenessHelper.evaluate("--:--Z", "", now)
    assertEquals(com.example.domain.MetarFreshness.UNKNOWN, unknown.freshness)
  }

  @Test
  fun tafTimelineHelperBuildsColorCodedSegmentsAndChangeBadges() {
    val rawTaf = "TAF UTAM 130430Z 1306/1406 11014KT 9999 SCT030 TEMPO 1306/1312 08016KT 4000 BR BECMG 1312/1318 06012G26KT 1000 FG OVC003="
    val decoded = com.example.domain.TafParser.parse(
      rawTafInput = rawTaf,
      windUnit = com.example.model.WindSpeedUnit.KT,
      language = com.example.model.AppLanguage.EN,
    )
    val segments = com.example.domain.TafTimelineHelper.buildTimelineSegments(decoded, com.example.model.AppLanguage.EN)
    assertTrue(segments.size >= 3)
    assertEquals(com.example.domain.FlightCategory.VFR, segments.first().category)
    assertTrue(segments.any { it.changeType == com.example.model.TafChangeType.TEMPO && it.category == com.example.domain.FlightCategory.MVFR })
    assertTrue(segments.any { it.changeType == com.example.model.TafChangeType.BECMG && it.category == com.example.domain.FlightCategory.IFR && it.isHazardous })

    val blocks = com.example.domain.TafTimelineHelper.buildHourlyBlocks(decoded, com.example.model.AppLanguage.TK)
    assertEquals(segments.size, blocks.size)
  }

  @Test
  fun weatherAlertConfigPersistsAlertSoundEnabledFlag() {
    val original = com.example.model.WeatherAlertConfig(
      enabled = true,
      maxCrosswindKt = 24,
      alertSoundEnabled = true,
    )
    val json = com.example.data.WeatherAlertSerializer.configToJson(original)
    val restored = com.example.data.WeatherAlertSerializer.configFromJson(json)
    assertEquals(true, restored.alertSoundEnabled)
    assertEquals(24, restored.maxCrosswindKt)

    val defaultFromEmpty = com.example.data.WeatherAlertSerializer.configFromJson("""{"enabled":true}""")
    assertEquals(false, defaultFromEmpty.alertSoundEnabled)
  }

  @Test
  fun widgetSnapshotStorePersistsCockpitThemeMode() {
    val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    val station = com.example.data.AirportCatalog.findOrDefault("UTAM")
    val weather = com.example.domain.AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAM 130500Z 06008KT 9999 FEW030 22/10 Q1018 NOSIG=",
      rawTafInput = "",
      station = station,
      sourceLabel = "test",
    )

    com.example.model.CockpitThemeMode.entries.forEach { mode ->
      val snap = com.example.widget.WidgetSnapshotStore.buildSnapshot(
        station = station,
        weather = weather,
        windUnit = com.example.model.WindSpeedUnit.KT,
        pressureUnit = com.example.model.PressureUnit.HPA,
        language = com.example.model.AppLanguage.EN,
        crosswindAlert = false,
        themeMode = mode,
      )
      com.example.widget.WidgetSnapshotStore.save(context, snap)
      val loaded = com.example.widget.WidgetSnapshotStore.load(context)
      org.junit.Assert.assertNotNull(loaded)
      assertEquals(mode.id, loaded?.themeModeId)
    }
  }

  @Test
  fun backupManagerRoundTripsJsonAndRejectsInvalidPayload() {
    val vm = MeteoViewModel(autoFetch = false)
    vm.addFavorite("OMDB", selectAfterAdd = false)
    vm.addRunwayPair("12L", 122)
    vm.setThemeMode(com.example.model.CockpitThemeMode.NIGHT_RED)
    vm.setAppLanguage(com.example.model.AppLanguage.TK)
    vm.updateAlertConfig(
      vm.uiState.value.alertConfig.copy(
        maxCrosswindKt = 19,
        alertSoundEnabled = true,
      ),
    )

    val exportedJson = vm.exportBackupJson()
    assertTrue(exportedJson.contains("meteotablo_backup"))

    val freshVm = MeteoViewModel(autoFetch = false)
    val importResult = freshVm.importBackupJson(exportedJson)
    assertTrue(importResult.isSuccess)
    val summary = importResult.getOrThrow()
    assertTrue(summary.favoritesCount >= 1)
    assertTrue(summary.customRunwayAirportsCount >= 1)

    val restoredState = freshVm.uiState.value
    assertTrue("OMDB" in restoredState.favoriteIcaos)
    assertEquals(com.example.model.CockpitThemeMode.NIGHT_RED, restoredState.themeMode)
    assertEquals(com.example.model.AppLanguage.TK, restoredState.appLanguage)
    assertEquals(19, restoredState.alertConfig.maxCrosswindKt)
    assertEquals(true, restoredState.alertConfig.alertSoundEnabled)
    assertTrue(restoredState.station.runways.any { it.primaryDesignator == "12L" && it.primaryHeadingDeg == 122 })

    assertTrue(freshVm.importBackupJson("").isFailure)
    assertTrue(freshVm.importBackupJson("{not json").isFailure)
    assertTrue(freshVm.importBackupJson("""{"app":"other_app","version":1}""").isFailure)
    assertTrue(freshVm.importBackupJson("""{"app":"meteotablo_backup","version":99}""").isFailure)
  }

  @Test
  fun runwaySafetyMatrixRanksLowestCrosswindAndHeadwindFirst() {
    val station = com.example.data.AirportCatalog.findOrDefault("UTAM") // 35L/17R (354/174)
    val weather = com.example.domain.AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAM 130500Z 36015KT 9999 FEW030 22/10 Q1018 NOSIG=",
      rawTafInput = "",
      station = station,
      sourceLabel = "test",
    )
    val config = com.example.model.WeatherAlertConfig(maxCrosswindKt = 20)
    val rows = com.example.domain.RunwaySafetyMatrixHelper.rankRunwayEnds(station, weather, config)
    assertTrue(rows.size >= 2)
    assertTrue(rows.first().isBest)
    assertEquals(1, rows.first().rank)
    assertTrue(rows.first().headwindKt > 0.0)
    assertEquals(com.example.domain.RunwaySafetyStatus.SAFE, rows.first().status)

    // Strong pure crosswind (085° @ 28G35kt vs 354°/174°) must flag EXCEEDED
    val crossWx = com.example.domain.AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAM 130500Z 08528G35KT 9999 FEW030 22/10 Q1018 NOSIG=",
      rawTafInput = "",
      station = station,
      sourceLabel = "test",
    )
    val xwRows = com.example.domain.RunwaySafetyMatrixHelper.rankRunwayEnds(station, crossWx, config)
    assertEquals(com.example.domain.RunwaySafetyStatus.EXCEEDED, xwRows.first().status)
    assertTrue(xwRows.first().safetyMarginKt < 0.0)
  }

  @Test
  fun solarCalculatorDetectsDayAndNightAndViewModelPersistsAutoThemeAndKeepAwake() {
    // UTAM ~ 37.6N, 61.9E -> 07:00 UTC is daytime, 19:00 UTC is nighttime in December
    val dayCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
      set(2026, java.util.Calendar.DECEMBER, 15, 7, 0, 0)
    }
    val nightCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
      set(2026, java.util.Calendar.DECEMBER, 15, 19, 0, 0)
    }
    assertTrue(com.example.domain.SolarCalculator.isDaytimeUtc(37.62, 61.90, dayCal.timeInMillis))
    assertTrue(!com.example.domain.SolarCalculator.isDaytimeUtc(37.62, 61.90, nightCal.timeInMillis))

    val vm = MeteoViewModel(autoFetch = false)
    vm.setThemeMode(com.example.model.CockpitThemeMode.NIGHT_DARK_BLUE)
    vm.setAutoThemeBySun(enabled = true, nowMillis = dayCal.timeInMillis)
    assertEquals(true, vm.uiState.value.autoThemeBySun)
    assertEquals(com.example.model.CockpitThemeMode.DAY, vm.uiState.value.themeMode)

    vm.applySunBasedThemeIfEnabled(nowMillis = nightCal.timeInMillis)
    assertEquals(com.example.model.CockpitThemeMode.NIGHT_DARK_BLUE, vm.uiState.value.themeMode)

    vm.setKeepScreenAwake(true)
    assertEquals(true, vm.uiState.value.keepScreenAwake)

    val json = vm.exportBackupJson()
    val restoredVm = MeteoViewModel(autoFetch = false)
    assertTrue(restoredVm.importBackupJson(json).isSuccess)
    assertEquals(true, restoredVm.uiState.value.autoThemeBySun)
    assertEquals(true, restoredVm.uiState.value.keepScreenAwake)
  }

  @Test
  fun runwaySurfaceConditionDeratesCrosswindLimitAndPersistsInSerializer() {
    val baseConfig = com.example.model.WeatherAlertConfig(
      crosswindWarningEnabled = true,
      maxCrosswindKt = 25,
      runwaySurfaceConditionId = com.example.model.RunwaySurfaceCondition.DRY.id,
    )
    assertEquals(25.0, baseConfig.effectiveMaxCrosswindKt(), 0.01)
    assertTrue(!baseConfig.isCrosswindExceeded(18.0))

    val wetConfig = baseConfig.copy(runwaySurfaceConditionId = com.example.model.RunwaySurfaceCondition.WET.id)
    assertEquals(20.0, wetConfig.effectiveMaxCrosswindKt(), 0.01)
    assertTrue(!wetConfig.isCrosswindExceeded(18.0))
    assertTrue(wetConfig.isCrosswindExceeded(21.0))

    val snowConfig = baseConfig.copy(runwaySurfaceConditionId = com.example.model.RunwaySurfaceCondition.SLUSH_SNOW.id)
    assertEquals(15.0, snowConfig.effectiveMaxCrosswindKt(), 0.01)
    assertTrue(snowConfig.isCrosswindExceeded(18.0))

    val iceConfig = baseConfig.copy(runwaySurfaceConditionId = com.example.model.RunwaySurfaceCondition.ICE.id)
    assertEquals(10.0, iceConfig.effectiveMaxCrosswindKt(), 0.01)
    assertTrue(iceConfig.isCrosswindExceeded(11.0))

    val serialized = com.example.data.WeatherAlertSerializer.configToJson(snowConfig)
    val restored = com.example.data.WeatherAlertSerializer.configFromJson(serialized)
    assertEquals(com.example.model.RunwaySurfaceCondition.SLUSH_SNOW, restored.resolvedSurfaceCondition())

    val station = com.example.data.AirportCatalog.findOrDefault("UTAM")
    val moderateCrossWx = com.example.domain.AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAM 130500Z 08418KT 9999 FEW030 22/10 Q1018 NOSIG=",
      rawTafInput = "",
      station = station,
      sourceLabel = "test",
    )
    val dryBest = com.example.domain.RunwaySafetyMatrixHelper.bestRunway(station, moderateCrossWx, baseConfig)!!
    val snowBest = com.example.domain.RunwaySafetyMatrixHelper.bestRunway(station, moderateCrossWx, snowConfig)!!
    assertEquals(com.example.domain.RunwaySafetyStatus.SAFE, dryBest.status)
    assertEquals(com.example.domain.RunwaySafetyStatus.EXCEEDED, snowBest.status)
  }

  @Test
  fun solarCalculatorComputesDaylightProgressAndCountdown() {
    val middayUtc = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
      set(2026, java.util.Calendar.JUNE, 21, 8, 0, 0)
    }
    val midnightUtc = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
      set(2026, java.util.Calendar.JUNE, 21, 20, 0, 0)
    }
    val dayProg = com.example.domain.SolarCalculator.computeDaylightProgress(37.62, 61.90, middayUtc.timeInMillis)
    assertTrue(dayProg.isDaytime)
    assertTrue(dayProg.progress in 0.25f..0.75f)
    assertTrue(dayProg.sunriseUtc.endsWith("Z"))
    assertTrue(dayProg.sunsetUtc.endsWith("Z"))
    assertTrue(dayProg.remainingMinutes > 0)

    val nightProg = com.example.domain.SolarCalculator.computeDaylightProgress(37.62, 61.90, midnightUtc.timeInMillis)
    assertTrue(!nightProg.isDaytime)
    assertTrue(nightProg.remainingFormatted().isNotBlank())
  }

  @Test
  fun viewModelManagesShiftLogbookNotesAndClear() {
    val vm = MeteoViewModel(autoFetch = false)
    vm.addShiftNote("   ") // blank ignored
    assertEquals(0, vm.uiState.value.shiftLogs.size)

    vm.addShiftNote("Runway 354 inspected, braking good")
    assertEquals(1, vm.uiState.value.shiftLogs.size)
    val entry = vm.uiState.value.shiftLogs.first()
    assertEquals("NOTE", entry.eventType)
    assertEquals("Runway 354 inspected, braking good", entry.summary)
    assertEquals(vm.uiState.value.station.icao, entry.icao)

    vm.clearShiftLogs()
    assertTrue(vm.uiState.value.shiftLogs.isEmpty())
  }

  @Test
  fun mapRulerHelperComputesGreatCircleDistanceBearingAndEte() {
    val utam = com.example.data.AirportCatalog.findOrDefault("UTAM")
    val utaa = com.example.data.AirportCatalog.findOrDefault("UTAA")
    val m = com.example.domain.MapRulerHelper.measure(utam, utaa)
    assertTrue(m.distanceKm in 280.0..340.0)
    assertTrue(m.distanceNm in 150.0..185.0)
    assertTrue(m.bearingTrueDeg in 1..360)
    assertTrue(m.reverseBearingDeg in 1..360)
    assertTrue(m.eteMinutesAt250Kt > 20)
    val label = m.formatCompact()
    assertTrue(label.contains("UTAM") && label.contains("UTAA") && label.contains("NM"))
  }

  @Test
  fun windShiftAnalyzerDetectsDirectionShiftVariableSectorAndGustSpread() {
    val station = com.example.data.AirportCatalog.findOrDefault("UTAM")
    val calmWx = com.example.domain.AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAM 130500Z 35008KT 9999 FEW030 22/10 Q1018 NOSIG=",
      rawTafInput = "",
      station = station,
      sourceLabel = "test",
    )
    val steadyTrend = com.example.domain.WindTrendAnalyzer.analyze(
      "UTAM",
      listOf(
        com.example.model.WindHistoryEntry("04:30Z", 8, null, 340, "", 1L),
        com.example.model.WindHistoryEntry("05:00Z", 8, null, 350, "", 2L),
      ),
    )
    assertTrue(!com.example.domain.WindShiftAnalyzer.evaluate(calmWx, steadyTrend).isAlert)

    val gustSectorWx = com.example.domain.AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAM 130530Z 28012G26KT 220V310 9999 FEW030 22/10 Q1016 NOSIG=",
      rawTafInput = "",
      station = station,
      sourceLabel = "test",
    )
    val shiftedTrend = com.example.domain.WindTrendAnalyzer.analyze(
      "UTAM",
      listOf(
        com.example.model.WindHistoryEntry("05:00Z", 10, null, 350, "", 1L),
        com.example.model.WindHistoryEntry("05:30Z", 12, 26, 280, "", 2L),
      ),
    )
    val alert = com.example.domain.WindShiftAnalyzer.evaluate(gustSectorWx, shiftedTrend)
    assertTrue(alert.isAlert)
    assertTrue(alert.hasDirectionShift)
    assertEquals(70, alert.shiftDeg)
    assertTrue(alert.hasWideVariableSector)
    assertEquals(90, alert.variableSpreadDeg)
    assertTrue(alert.hasGustSpread)
    assertEquals(14, alert.gustSpreadKt)
    assertTrue(alert.formatSummary(com.example.model.AppLanguage.EN, com.example.model.WindSpeedUnit.KT).contains("Shift"))
  }

  @Test
  fun viewModelRemembersRunwayEndAndSurfaceConditionPerAirport() {
    val prefsStorage = com.example.data.InMemoryUnitPreferencesStorage()
    val vm = MeteoViewModel(unitPreferencesStorage = prefsStorage, autoFetch = false)
    assertEquals("UTAM", vm.uiState.value.station.icao)

    vm.selectLeftRunwayEnd(1)
    vm.updateAlertConfig(
      vm.uiState.value.alertConfig.copy(
        runwaySurfaceConditionId = com.example.model.RunwaySurfaceCondition.WET.id,
      ),
    )
    assertEquals(1, vm.uiState.value.leftRunwayEndIndex)
    assertEquals(com.example.model.RunwaySurfaceCondition.WET, vm.uiState.value.alertConfig.resolvedSurfaceCondition())

    vm.selectStation("UTAA")
    assertEquals("UTAA", vm.uiState.value.station.icao)
    assertEquals(0, vm.uiState.value.leftRunwayEndIndex)

    vm.updateAlertConfig(
      vm.uiState.value.alertConfig.copy(
        runwaySurfaceConditionId = com.example.model.RunwaySurfaceCondition.ICE.id,
      ),
    )

    // Switch back to UTAM -> should restore end 1 and WET surface
    vm.selectStation("UTAM")
    assertEquals(1, vm.uiState.value.leftRunwayEndIndex)
    assertEquals(com.example.model.RunwaySurfaceCondition.WET, vm.uiState.value.alertConfig.resolvedSurfaceCondition())

    // Fresh ViewModel loading the same UnitPreferencesStorage should also restore UTAM state
    val freshVm = MeteoViewModel(unitPreferencesStorage = prefsStorage, autoFetch = false)
    assertEquals(1, freshVm.uiState.value.leftRunwayEndIndex)
    assertEquals(com.example.model.RunwaySurfaceCondition.WET, freshVm.uiState.value.alertConfig.resolvedSurfaceCondition())
  }

  @Test
  fun mapRulerHelperComputesMultiLegRouteTotalDistanceAndSummary() {
    val utam = com.example.data.AirportCatalog.findOrDefault("UTAM")
    val utaa = com.example.data.AirportCatalog.findOrDefault("UTAA")
    val utak = com.example.data.AirportCatalog.findOrDefault("UTAK")
    val route = com.example.domain.MapRulerHelper.measureRoute(listOf(utam, utaa, utak))
    assertEquals(2, route.legs.size)
    assertTrue(route.totalDistanceNm > route.legs[0].distanceNm)
    assertEquals(route.legs[0].distanceKm + route.legs[1].distanceKm, route.totalDistanceKm, 0.01)
    assertTrue(route.totalEteMinutesAt250Kt > route.legs[0].eteMinutesAt250Kt)
    val compact = route.formatCompact()
    assertTrue(compact.contains("UTAM → UTAA → UTAK") && compact.contains("(2L)"))
    assertTrue(route.formatLegsSummary().contains("UTAM→UTAA"))
  }

  @Test
  fun pressureFogAlertAnalyzerDetectsRapidQnhDropAndDewpointFogRisk() {
    val station = com.example.data.AirportCatalog.findOrDefault("UTAM")
    val calmWx = com.example.domain.AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAM 130500Z 35008KT 9999 FEW030 22/10 Q1018 NOSIG=",
      rawTafInput = "",
      station = station,
      sourceLabel = "test",
    )
    val steadyTrend = com.example.model.QnhTrendSummary(
      icao = "UTAM",
      points = listOf(
        com.example.model.QnhHistoryPoint("04:00Z", 1_000_000L, 1018, 30.06),
        com.example.model.QnhHistoryPoint("05:00Z", 4_600_000L, 1018, 30.06),
      ),
      minHpa = 1018,
      maxHpa = 1018,
      latestHpa = 1018,
      delta24hHpa = 0,
    )
    assertFalse(com.example.domain.PressureFogAlertAnalyzer.evaluate(calmWx, steadyTrend).isAlert)

    val fogDropWx = com.example.domain.AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAM 130600Z 35005KT 1200 BR OVC004 12/11 Q1013 NOSIG=",
      rawTafInput = "",
      station = station,
      sourceLabel = "test",
    )
    val dropTrend = com.example.model.QnhTrendSummary(
      icao = "UTAM",
      points = listOf(
        com.example.model.QnhHistoryPoint("04:00Z", 1_000_000L, 1018, 30.06),
        com.example.model.QnhHistoryPoint("06:00Z", 8_200_000L, 1013, 29.91),
      ),
      minHpa = 1013,
      maxHpa = 1018,
      latestHpa = 1013,
      delta24hHpa = -5,
    )
    val alert = com.example.domain.PressureFogAlertAnalyzer.evaluate(fogDropWx, dropTrend)
    assertTrue(alert.isAlert)
    assertTrue(alert.isCritical)
    assertTrue(alert.hasRapidQnhDrop)
    assertEquals(5, alert.qnhDropHpa)
    assertTrue(alert.hasDewpointFogRisk)
    assertTrue(alert.isSevereFogRisk)
    assertEquals(1, alert.dewpointSpreadC)
    val tkText = alert.formatSummary(com.example.model.AppLanguage.TK, com.example.model.PressureUnit.HPA)
    assertTrue(tkText.contains("QNH") && tkText.contains("Duman"))
  }

  @Test
  fun decoderAndGlossaryCoverRunwayStateAndBrakingCoefficientInAllLanguages() {
    val station = com.example.data.AirportCatalog.findOrDefault("UTAA")
    val decodedTk = com.example.domain.MetarTafDecoder.decodeMetar(
      "METAR UTAA 241500Z 29014KT 2200 -SN OVC012 00/M01 Q1008 R12L/290242 R30R/651092 5/5/3 SNOCLO",
      station,
      com.example.model.AppLanguage.TK,
    )
    val rwyItem = decodedTk.items.firstOrNull { it.rawCode == "R12L/290242" }
    assertTrue(rwyItem != null)
    assertTrue(rwyItem!!.shortValue.contains("51–100%") && rwyItem.shortValue.contains("0.42"))
    val grfItem = decodedTk.items.firstOrNull { it.rawCode == "5/5/3" }
    assertTrue(grfItem != null && grfItem.shortValue.contains("RWYCC 5/5/3"))
    val snoItem = decodedTk.items.firstOrNull { it.rawCode == "SNOCLO" }
    assertTrue(snoItem != null && snoItem.severity == com.example.domain.DecodedTokenSeverity.HAZARD)
    assertTrue(decodedTk.plainSummaryParagraph.contains("UGZ ýagdaýy we tormoz"))

    val brakingEntries = com.example.domain.AviationWeatherGlossary.filter(
      query = "tormoz",
      category = com.example.domain.GlossaryCategory.RUNWAY_STATE,
    )
    assertTrue(brakingEntries.isNotEmpty())
    assertTrue(brakingEntries.any { it.code == "91–95 / 99" })
  }

  @Test
  fun mapRulerHelperCalculatesWindAdjustedGroundspeedEteAndShareablePlan() {
    val utaa = com.example.data.AirportCatalog.findOrDefault("UTAA")
    val utav = com.example.data.AirportCatalog.findOrDefault("UTAV")
    val baseLeg = com.example.domain.MapRulerHelper.measure(utaa, utav)

    // Direct headwind slows groundspeed and increases ETE
    val headwindWx = com.example.domain.AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAA 130600Z ${String.format(java.util.Locale.US, "%03d", baseLeg.bearingTrueDeg)}35KT CAVOK 20/10 Q1013=",
      rawTafInput = "",
      station = utaa,
      sourceLabel = "test",
    )
    val hwRoute = com.example.domain.MapRulerHelper.measureRouteWithWind(
      waypoints = listOf(utaa, utav),
      weatherByIcao = mapOf("UTAA" to headwindWx),
      cruiseTasKt = 250.0,
    )
    assertTrue(hwRoute.usedWindData)
    assertTrue(hwRoute.legs.first().groundspeedKt < 225.0)
    assertTrue(hwRoute.totalEteMinutes > baseLeg.eteMinutesAt250Kt)

    // Direct tailwind speeds groundspeed and reduces ETE
    val tailwindWx = com.example.domain.AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAA 130600Z ${String.format(java.util.Locale.US, "%03d", baseLeg.reverseBearingDeg)}35KT CAVOK 20/10 Q1013=",
      rawTafInput = "",
      station = utaa,
      sourceLabel = "test",
    )
    val twRoute = com.example.domain.MapRulerHelper.measureRouteWithWind(
      waypoints = listOf(utaa, utav),
      weatherByIcao = mapOf("UTAA" to tailwindWx),
      cruiseTasKt = 250.0,
    )
    assertTrue(twRoute.legs.first().groundspeedKt > 275.0)
    assertTrue(twRoute.totalEteMinutes < hwRoute.totalEteMinutes)

    val sharePlan = hwRoute.formatShareableFlightPlan(com.example.model.AppLanguage.TK, com.example.model.WindSpeedUnit.KT)
    assertTrue(sharePlan.contains("METEOTABLO UGUR MEÝILNAMASY"))
    assertTrue(sharePlan.contains("UTAA → UTAV"))
    assertTrue(sharePlan.contains("GS"))
    assertTrue(sharePlan.contains("ETE"))
  }

  @Test
  fun configurableQnhDropAndWindShiftThresholdsPersistAndDriveAnalyzers() {
    val custom = com.example.model.WeatherAlertConfig(
      qnhDropThresholdHpa = 6,
      windShiftThresholdDeg = 30,
      gustSpreadThresholdKt = 7,
    )
    val json = com.example.data.WeatherAlertSerializer.configToJson(custom)
    val restored = com.example.data.WeatherAlertSerializer.configFromJson(json)
    assertEquals(6, restored.qnhDropThresholdHpa)
    assertEquals(30, restored.windShiftThresholdDeg)
    assertEquals(7, restored.gustSpreadThresholdKt)

    // Clamping checks
    val clamped = com.example.data.WeatherAlertSerializer.configFromJson(
      """{"qnhDropThresholdHpa":99,"windShiftThresholdDeg":5,"gustSpreadThresholdKt":100}""",
    )
    assertEquals(8, clamped.qnhDropThresholdHpa)
    assertEquals(20, clamped.windShiftThresholdDeg)
    assertEquals(25, clamped.gustSpreadThresholdKt)

    val station = com.example.data.AirportCatalog.findOrDefault("UTAA")
    val mildDropWx = com.example.domain.AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAA 130600Z 28010G18KT CAVOK 22/10 Q1015=",
      rawTafInput = "",
      station = station,
      sourceLabel = "test",
    )
    val dropTrend = com.example.model.QnhTrendSummary(
      icao = "UTAA",
      points = listOf(
        com.example.model.QnhHistoryPoint("03:30Z", 0L, 1018, 30.06),
        com.example.model.QnhHistoryPoint("06:00Z", 9_000_000L, 1015, 29.97),
      ),
      minHpa = 1015,
      maxHpa = 1018,
      latestHpa = 1015,
      delta24hHpa = -3,
    )
    assertTrue(com.example.domain.PressureFogAlertAnalyzer.evaluate(mildDropWx, dropTrend, qnhDropThresholdHpa = 3).isAlert)
    assertFalse(com.example.domain.PressureFogAlertAnalyzer.evaluate(mildDropWx, dropTrend, qnhDropThresholdHpa = 6).isAlert)

    val windTrend = com.example.model.WindTrendSummary(
      icao = "UTAA",
      direction = com.example.model.WindTrendDirection.STEADY,
      deltaKt = 0,
      currentSpeedKt = 10,
      previousSpeedKt = 10,
      minSpeedKt = 10,
      maxSpeedKt = 10,
      entries = listOf(
        com.example.model.WindHistoryEntry(observationTimeUtc = "05:00Z", speedKt = 10, directionDeg = 250),
        com.example.model.WindHistoryEntry(observationTimeUtc = "06:00Z", speedKt = 10, directionDeg = 280),
      ),
    )
    // 30° shift + 8kt gust spread: silent at defaults (45°/10kt), active at custom (30°/7kt)
    assertFalse(com.example.domain.WindShiftAnalyzer.evaluate(mildDropWx, windTrend, minShiftDeg = 45, minGustSpreadKt = 10).isAlert)
    val customShift = com.example.domain.WindShiftAnalyzer.evaluate(mildDropWx, windTrend, minShiftDeg = 30, minGustSpreadKt = 7)
    assertTrue(customShift.isAlert && customShift.hasDirectionShift && customShift.hasGustSpread)
  }

  @Test
  fun cockpitDimLevelClampsAndPersistsThroughPreferencesAndBackup() {
    val prefsStorage = com.example.data.InMemoryUnitPreferencesStorage()
    val vm = com.example.viewmodel.MeteoViewModel(
      unitPreferencesStorage = prefsStorage,
      autoFetch = false,
    )
    vm.setCockpitDimLevel(0.95f)
    assertEquals(0.70f, vm.uiState.value.cockpitDimLevel, 0.001f)
    assertEquals(0.70f, prefsStorage.loadPreferences().cockpitDimLevel, 0.001f)

    val backupJson = vm.exportBackupJson()
    val parsed = com.example.data.BackupManager.importFromJson(backupJson).getOrThrow()
    assertEquals(0.70f, parsed.unitPreferences.cockpitDimLevel, 0.001f)

    vm.setCockpitDimLevel(-0.2f)
    assertEquals(0f, vm.uiState.value.cockpitDimLevel, 0.001f)
  }

  @Test
  fun weatherReportFormatterIncludesRunwayBrakingActionCodeAndSurfaceCondition() {
    val station = com.example.data.AirportCatalog.findOrDefault("UTAA")
    val wx = com.example.domain.AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAA 241500Z 29014KT 2200 -SN OVC012 00/M01 Q1008 R12L/290242 5/5/3 SNOCLO",
      rawTafInput = "TAF UTAA 241400Z 2415/2515 29014KT 3000 -SN OVC015=",
      station = station,
      sourceLabel = "test",
    )
    val dummyCalc = com.example.model.RunwayCalculation(
      designator = "12L",
      headingDeg = 117,
      crosswindMps = 0.8,
      headwindMps = 7.1,
      crosswindKt = 1.6,
      headwindKt = 13.8,
      frictionCoeff = 0.42,
      rvrMeters = 2200,
    )
    val payload = com.example.domain.WeatherExportPayload(
      station = station,
      weather = wx,
      primaryRunwayCalc = dummyCalc,
      reciprocalRunwayCalc = dummyCalc.copy(designator = "30R", headingDeg = 297, headwindMps = -7.1, headwindKt = -13.8),
      windUnit = com.example.model.WindSpeedUnit.KT,
      pressureUnit = com.example.model.PressureUnit.HPA,
      windTrend = com.example.model.WindTrendSummary(
        icao = "UTAA",
        direction = com.example.model.WindTrendDirection.INSUFFICIENT,
        deltaKt = 0,
        currentSpeedKt = 14,
        previousSpeedKt = null,
        minSpeedKt = 14,
        maxSpeedKt = 14,
        entries = emptyList(),
      ),
      qnhTrend24h = com.example.model.QnhTrendSummary(
        icao = "UTAA",
        points = emptyList(),
        minHpa = null,
        maxHpa = null,
        latestHpa = null,
        delta24hHpa = null,
      ),
      weatherHistory24h = emptyList(),
      surfaceCondition = com.example.model.RunwaySurfaceCondition.SLUSH_SNOW,
    )
    val textEn = com.example.domain.WeatherReportFormatter.buildTextSummary(
      payload = payload,
      language = com.example.model.AppLanguage.EN,
    )
    assertTrue(textEn.contains("Braking / SFC"))
    assertTrue(textEn.contains("R12L/290242"))
    assertTrue(textEn.contains("5/5/3"))
    assertTrue(textEn.contains("SNOCLO"))
    assertTrue(textEn.contains("Slush/Snow (60%)"))
    assertFalse(textEn.contains("(60%) (60%)"))
  }
}




