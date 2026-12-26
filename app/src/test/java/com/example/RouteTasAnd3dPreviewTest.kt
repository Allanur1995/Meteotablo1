package com.example

import com.example.data.AirportCatalog
import com.example.data.BackupManager
import com.example.data.InMemorySavedRoutesStorage
import com.example.data.InMemoryUnitPreferencesStorage
import com.example.data.InMemoryWeatherAlertStorage
import com.example.model.AircraftTypePreset
import com.example.model.AppLanguage
import com.example.model.RunwaySurfaceCondition
import com.example.model.WeatherAlertConfig
import com.example.model.WeatherAlertSeverity
import com.example.model.WeatherChangeAlert
import com.example.model.WindData
import com.example.notifications.AlertSpeechFormatter
import com.example.notifications.formatBackgroundCheckAgo
import com.example.domain.ApproachCategoryMinimum
import com.example.domain.AviationWeatherParser
import com.example.domain.Runway3dApproachAnalyzer
import com.example.domain.WindShearRiskLevel
import com.example.ui.components.Runway3dMath
import com.example.viewmodel.MeteoViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RouteTasAnd3dPreviewTest {

  @Test
  fun aircraftCruiseTasSyncAndSavedRoutesPersistAndBackup() {
    val atr = AircraftTypePreset.ATR_72
    val b738 = AircraftTypePreset.B738
    assertEquals(270, atr.defaultCruiseTasKt)
    assertEquals(450, b738.defaultCruiseTasKt)

    val routesStorage = InMemorySavedRoutesStorage()
    val prefsStorage = InMemoryUnitPreferencesStorage()
    val alertStorage = InMemoryWeatherAlertStorage(
      initialConfig = WeatherAlertConfig(aircraftTypeId = atr.id),
    )
    val vm = MeteoViewModel(
      alertStorage = alertStorage,
      unitPreferencesStorage = prefsStorage,
      savedRoutesStorage = routesStorage,
      autoFetch = false,
    )

    assertEquals(270, vm.uiState.value.alertConfig.resolvedCruiseTasKt(vm.uiState.value.routeCruiseTasOverrideKt))
    vm.setRouteCruiseTasOverride(310)
    assertEquals(310, vm.uiState.value.routeCruiseTasOverrideKt)
    assertEquals(310, prefsStorage.loadPreferences().routeCruiseTasOverrideKt)

    vm.saveRoute("North Loop", listOf("utaa", "UTAT", "UTAT", "utav"), 310)
    assertEquals(1, vm.uiState.value.savedRoutes.size)
    assertEquals(listOf("UTAA", "UTAT", "UTAV"), vm.uiState.value.savedRoutes.first().waypoints)

    // Backup round-trip includes savedRoutes and routeCruiseTasOverrideKt
    val json = vm.exportBackupJson()
    val restored = BackupManager.importFromJson(json).getOrThrow()
    assertEquals(310, restored.unitPreferences.routeCruiseTasOverrideKt)
    assertEquals(1, restored.savedRoutes.size)
    assertEquals("North Loop", restored.savedRoutes.first().name)

    // Switching aircraft clears manual TAS override so it re-syncs to new aircraft
    vm.updateAlertConfig(vm.uiState.value.alertConfig.copy(aircraftTypeId = b738.id))
    assertNull(vm.uiState.value.routeCruiseTasOverrideKt)
    assertEquals(450, vm.uiState.value.alertConfig.resolvedCruiseTasKt(vm.uiState.value.routeCruiseTasOverrideKt))

    val routeId = vm.uiState.value.savedRoutes.first().id
    vm.deleteSavedRoute(routeId)
    assertTrue(vm.uiState.value.savedRoutes.isEmpty())
    assertTrue(routesStorage.loadRoutes().isEmpty())
  }

  @Test
  fun alertSpeechFormatterAndBackgroundCheckAgoSupportAllLanguages() {
    val alert = WeatherChangeAlert(
      id = "a1",
      icao = "UTAA",
      airportName = "Ashgabat",
      severity = WeatherAlertSeverity.CRITICAL,
      title = "Crosswind exceeded",
      summary = "Wind 210/25G35kt → RWY 12",
      reasons = listOf("XW"),
      observationTimeUtc = "12:00Z",
      rawMetar = "UTAA 251200Z 21025G35KT",
      timestampLocal = "17:00",
    )
    val spokenEn = AlertSpeechFormatter.formatAlert(alert, AppLanguage.EN)
    assertTrue(spokenEn.contains("Critical"))
    assertTrue(spokenEn.contains("U T A A"))
    assertFalse(spokenEn.contains("→"))

    val spokenTk = AlertSpeechFormatter.formatAlert(alert, AppLanguage.TK)
    assertTrue(spokenTk.contains("Howply"))
    assertTrue(spokenTk.contains("Aerodrom"))

    val bannerRu = AlertSpeechFormatter.formatBanner("UTAA", "Сдвиг ветра 50°", AppLanguage.RU)
    assertTrue(bannerRu.contains("U T A A"))
    assertTrue(bannerRu.contains("Сдвиг ветра"))

    val nowMs = 10_000_000L
    assertEquals(
      "not run yet",
      formatBackgroundCheckAgo(0L, nowMs, AppLanguage.EN),
    )
    assertEquals(
      "12 мин назад",
      formatBackgroundCheckAgo(nowMs - 12 * 60_000L, nowMs, AppLanguage.RU),
    )
    assertEquals(
      "1s 30m öň",
      formatBackgroundCheckAgo(nowMs - 90 * 60_000L, nowMs, AppLanguage.TK),
    )
  }

  @Test
  fun runway3dMathComputesPapiCrabDriftAndProjection() {
    assertEquals(listOf(true, true, true, true), Runway3dMath.computePapiLights(3.8f))
    assertEquals(listOf(true, true, true, false), Runway3dMath.computePapiLights(3.3f))
    assertEquals(listOf(true, true, false, false), Runway3dMath.computePapiLights(3.0f))
    assertEquals(listOf(true, false, false, false), Runway3dMath.computePapiLights(2.6f))
    assertEquals(listOf(false, false, false, false), Runway3dMath.computePapiLights(2.1f))

    // Pure right crosswind on RWY 12 (120°) with wind 210°/20kt on icy runway for ATR 72 (35kt * 0.40 = 14kt limit)
    val metrics = Runway3dMath.computeApproachDrift(
      runwayHeadingDeg = 120,
      wind = WindData(directionDeg = 210, speedKt = 20, speedMps = 10.3, gustKt = null, isVariable = false, isCalm = false),
      alertConfig = WeatherAlertConfig(
        aircraftTypeId = AircraftTypePreset.ATR_72.id,
        maxCrosswindKt = 35,
        runwaySurfaceConditionId = RunwaySurfaceCondition.ICE.id,
      ),
      glideAngleDeg = 3.0f,
    )
    assertTrue(metrics.signedCrosswindKt > 19.0)
    assertTrue(metrics.crabAngleDeg > 9.0)
    assertTrue(metrics.isLimitExceeded)
    assertEquals(14.0, metrics.effectiveCrosswindLimitKt, 0.01)

    val proj = Runway3dMath.project(
      worldX = 0f,
      worldY = 0f,
      worldZ = 200f,
      viewportWidth = 800f,
      viewportHeight = 400f,
      yawDeg = 0f,
      pitchDeg = 7.5f,
      cameraDistanceM = 820f,
    )
    assertTrue(proj != null)
    assertEquals(400f, proj!!.x, 1.0f)
    assertTrue(proj.y in 0f..400f)
  }

  @Test
  fun runway3dApproachAnalyzerEvaluatesCatMinimumsShearAndGlideslope() {
    val utaa = AirportCatalog.findOrDefault("UTAA")
    fun parseTestMetar(raw: String) = AviationWeatherParser.parse(
      rawMetarInput = raw,
      rawTafInput = "",
      station = utaa,
      sourceLabel = "TEST",
    )

    val visLow = parseTestMetar("UTAA 251200Z 21010KT 0350 FG OVC001 05/05 Q1013")
    val cat1 = Runway3dApproachAnalyzer.evaluateCatMinimums(ApproachCategoryMinimum.CAT_I, visLow)
    val cat2 = Runway3dApproachAnalyzer.evaluateCatMinimums(ApproachCategoryMinimum.CAT_II, visLow)
    val cat3 = Runway3dApproachAnalyzer.evaluateCatMinimums(ApproachCategoryMinimum.CAT_III, visLow)
    assertFalse(cat1.isAboveMinimums)
    assertTrue(cat2.isVisibilityOk)
    assertTrue(cat2.isCeilingOk)
    assertTrue(cat2.isAboveMinimums)
    assertTrue(cat3.isAboveMinimums)

    val wsMetar = parseTestMetar("UTAA 251200Z 21014KT 9999 FEW040 15/06 Q1012 WS ALL RWY")
    val wsEval = Runway3dApproachAnalyzer.evaluateWindShear(wsMetar)
    assertEquals(WindShearRiskLevel.SEVERE, wsEval.level)
    assertTrue(wsEval.hasRawWsToken)
    assertTrue(wsEval.isActive)

    val gustSevere = parseTestMetar("UTAA 251200Z 21014G30KT 9999 FEW040 15/06 Q1012")
    val gustSevereEval = Runway3dApproachAnalyzer.evaluateWindShear(gustSevere)
    assertEquals(WindShearRiskLevel.SEVERE, gustSevereEval.level)
    assertEquals(16, gustSevereEval.gustSpreadKt)

    val gustMod = parseTestMetar("UTAA 251200Z 21014G24KT 9999 FEW040 15/06 Q1012")
    val gustModEval = Runway3dApproachAnalyzer.evaluateWindShear(gustMod)
    assertEquals(WindShearRiskLevel.MODERATE, gustModEval.level)
    assertEquals(10, gustModEval.gustSpreadKt)

    val calm = parseTestMetar("UTAA 251200Z 00000KT CAVOK 20/10 Q1018")
    assertEquals(WindShearRiskLevel.NONE, Runway3dApproachAnalyzer.evaluateWindShear(calm).level)

    val vs3deg = Runway3dApproachAnalyzer.computeGlidepathVerticalSpeedFpm(140.0, 3.0f)
    assertTrue(vs3deg in -780..-700)
    assertEquals(0, Runway3dApproachAnalyzer.classifyGlideDeviation(3.0f))
    assertEquals(1, Runway3dApproachAnalyzer.classifyGlideDeviation(3.5f))
    assertEquals(-1, Runway3dApproachAnalyzer.classifyGlideDeviation(2.4f))
  }
}
