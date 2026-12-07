package com.example.windows

import com.example.data.DataSourceMode
import com.example.data.ServerConfig
import com.example.model.PressureUnit
import com.example.model.WindSpeedUnit
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopSmokeTest {

  @Test
  fun `desktop storage persists favorites and server credentials`() {
    val tmpFile = File.createTempFile("meteotablo_win_test", ".properties")
    tmpFile.deleteOnExit()
    tmpFile.delete()

    val favStorage = DesktopFavoriteStorage(tmpFile)
    val initialFavs = favStorage.loadFavorites()
    assertTrue(initialFavs.containsAll(listOf("UTAM", "UTAA", "UTAK", "UTAN", "UTAT", "UTAV", "UTAE")))

    favStorage.saveFavorites(initialFavs - "UTAK")
    val reloadedFavs = DesktopFavoriteStorage(tmpFile).loadFavorites()
    assertFalse(reloadedFavs.contains("UTAK"))
    assertTrue(reloadedFavs.contains("UTAE"))

    val serverStorage = DesktopServerConfigStorage(tmpFile)
    val defCfg = serverStorage.loadConfig()
    assertEquals("http://217.174.229.206:8181/cgi-bin/wdr", defCfg.url)
    assertEquals("meteo", defCfg.username)
    assertEquals("meteo", defCfg.password)

    serverStorage.saveConfig(
      ServerConfig(
        url = "217.174.229.206:8181/cgi-bin/wdr",
        username = "meteo",
        password = "meteo2",
        useCustomServer = true,
        fallbackToNoaa = true,
        sourceMode = DataSourceMode.AUTO_INTERNET_FIRST,
        useAviationWeatherGov = true,
        useNoaaTgftp = false,
        useVatsimMetar = true,
      ),
    )
    val reloadedCfg = DesktopServerConfigStorage(tmpFile).loadConfig()
    assertEquals("http://217.174.229.206:8181/cgi-bin/wdr", reloadedCfg.url)
    assertEquals("meteo2", reloadedCfg.password)
    assertEquals(DataSourceMode.AUTO_INTERNET_FIRST, reloadedCfg.resolvedMode())
    assertFalse(reloadedCfg.useNoaaTgftp)
    assertTrue(reloadedCfg.useVatsimMetar)
  }

  @Test
  fun `desktop controller switches all turkmenistan stations and applies metar`() {
    val controller = DesktopController(autoFetch = false)
    try {
      listOf("UTAM", "UTAA", "UTAK", "UTAN", "UTAT", "UTAV", "UTAE").forEach { icao ->
        controller.selectStation(icao)
        assertEquals(icao, controller.state.station.icao)
        assertTrue(controller.state.weather.rawMetar.contains(icao))
      }

      controller.selectStation("UTAA")
      controller.applyCustomMetar(
        rawMetar = "METAR UTAA 141700Z 08008KT 8000 SCT040 24/09 Q1018 NOSIG",
        rawTaf = "TAF UTAA 141630Z 1418/1518 09006MPS 9999 SCT040",
      )
      assertEquals(1018, controller.state.weather.qnhHpa)
      assertEquals(24, controller.state.weather.temperatureC)
      assertEquals(8, controller.state.weather.wind.speedKt)
      assertEquals(4000, controller.state.weather.clouds.first().baseFeet)

      controller.toggleWindUnit()
      assertEquals(WindSpeedUnit.MPS, controller.state.windUnit)
      controller.togglePressureUnit()
      assertEquals(PressureUnit.INHG, controller.state.pressureUnit)

      controller.setDataSourceMode(DataSourceMode.INTERNET_ONLY, fetchNow = false)
      assertEquals(DataSourceMode.INTERNET_ONLY, controller.state.serverConfig.resolvedMode())
      controller.setDataSourceMode(DataSourceMode.AUTO_IP_FIRST, fetchNow = false)
      assertEquals(DataSourceMode.AUTO_IP_FIRST, controller.state.serverConfig.resolvedMode())
    } finally {
      controller.shutdown()
    }
  }

  @Test
  fun `desktop splash panel renders Meteotablo branding cleanly`() {
    val panel = DesktopSplashPanel()
    assertEquals("Meteotablo", panel.appTitle)
    assertTrue(com.example.model.AuthorBrand.isExpectedBrand("Meteotablo"))
    assertFalse(com.example.model.AuthorBrand.isExpectedBrand("OtherApp"))
    panel.setSize(480, 340)
    panel.progress = 0.65f
    val image = java.awt.image.BufferedImage(480, 340, java.awt.image.BufferedImage.TYPE_INT_ARGB)
    val g2 = image.createGraphics()
    try {
      panel.paint(g2)
    } finally {
      g2.dispose()
    }
  }

  @Test
  fun `desktop preset storage saves and recalls airport and runway setups`() {
    val tmpFile = File.createTempFile("meteotablo_win_presets", ".properties")
    tmpFile.deleteOnExit()
    tmpFile.delete()

    val presetStorage = DesktopWeatherPresetStorage(tmpFile)
    val controller1 = DesktopController(presetStorage = presetStorage, autoFetch = false)
    try {
      controller1.selectStation("UTAM")
      controller1.selectRunwayPair(1)
      controller1.setWindUnit(WindSpeedUnit.MPS)
      controller1.setPressureUnit(PressureUnit.INHG)
      controller1.saveCurrentSetup("Мары 35R")
      assertEquals(1, controller1.state.savedPresets.size)
      assertEquals("Мары 35R", controller1.state.savedPresets.first().name)
    } finally {
      controller1.shutdown()
    }

    val controller2 = DesktopController(presetStorage = DesktopWeatherPresetStorage(tmpFile), autoFetch = false)
    try {
      controller2.selectStation("UTAE")
      controller2.setWindUnit(WindSpeedUnit.KT)
      controller2.setPressureUnit(PressureUnit.HPA)
      val savedId = controller2.state.savedPresets.first().id
      controller2.applySavedPreset(savedId)
      assertEquals("UTAM", controller2.state.station.icao)
      assertEquals(1, controller2.state.selectedRunwayPairIndex)
      assertEquals("35R", controller2.state.activeRunwayPair.primaryDesignator)
      assertEquals(WindSpeedUnit.MPS, controller2.state.windUnit)
      assertEquals(PressureUnit.INHG, controller2.state.pressureUnit)

      controller2.deleteSavedPreset(savedId)
      assertTrue(controller2.state.savedPresets.isEmpty())
    } finally {
      controller2.shutdown()
    }
  }

  @Test
  fun `desktop controller detects significant weather changes for favorite airports and persists alerts`() {
    val tmpFile = File.createTempFile("meteotablo_win_alerts", ".properties")
    tmpFile.deleteOnExit()
    tmpFile.delete()

    val alertStorage = DesktopWeatherAlertStorage(tmpFile)
    val notifiedAlerts = mutableListOf<com.example.model.WeatherChangeAlert>()
    val fakeNotifier = object : DesktopWeatherNotifier {
      override fun notify(alert: com.example.model.WeatherChangeAlert) {
        notifiedAlerts.add(alert)
      }
    }

    val controller = DesktopController(
      favoriteStorage = DesktopFavoriteStorage(tmpFile),
      alertStorage = alertStorage,
      weatherNotifier = fakeNotifier,
      autoFetch = false,
    )
    try {
      controller.selectStation("UTAA")
      // 1. Baseline weather
      controller.applyCustomMetar(
        rawMetar = "METAR UTAA 151000Z 09006KT CAVOK 24/08 Q1016 NOSIG",
        rawTaf = "TAF UTAA",
      )
      assertTrue(notifiedAlerts.isEmpty())

      // 2. Significant deterioration
      controller.applyCustomMetar(
        rawMetar = "METAR UTAA 151030Z 31024G35KT 1200 +TSRA BKN005CB 19/17 Q1009",
        rawTaf = "TAF UTAA",
      )
      assertEquals(1, notifiedAlerts.size)
      assertEquals("UTAA", notifiedAlerts.first().icao)
      assertEquals(1, controller.state.unreadAlertCount)

      // 3. Persistence across reload
      val reloaded = DesktopWeatherAlertStorage(tmpFile).loadAlerts()
      assertEquals(1, reloaded.size)
      assertEquals("UTAA", reloaded.first().icao)

      controller.markAllAlertsRead()
      assertEquals(0, controller.state.unreadAlertCount)
    } finally {
      controller.shutdown()
    }
  }

  @Test
  fun `desktop wind history caches per airport computes trend and paints sparkline`() {
    val tmpFile = File.createTempFile("meteotablo_win_wind_hist", ".properties")
    tmpFile.deleteOnExit()
    tmpFile.delete()

    val historyStorage = DesktopWindHistoryStorage(tmpFile)
    val controller = DesktopController(windHistoryStorage = historyStorage, autoFetch = false)
    try {
      controller.selectStation("UTAA")
      controller.applyCustomMetar("METAR UTAA 150900Z 09005KT CAVOK 22/08 Q1016 NOSIG", "TAF UTAA")
      assertEquals(com.example.model.WindTrendDirection.INSUFFICIENT, controller.state.windTrend.direction)

      controller.applyCustomMetar("METAR UTAA 150930Z 09015KT CAVOK 23/08 Q1015 NOSIG", "TAF UTAA")
      assertEquals(com.example.model.WindTrendDirection.INCREASING, controller.state.windTrend.direction)
      assertEquals(10, controller.state.windTrend.deltaKt)

      controller.applyCustomMetar("METAR UTAA 151000Z 09006KT CAVOK 24/08 Q1015 NOSIG", "TAF UTAA")
      assertEquals(com.example.model.WindTrendDirection.DECREASING, controller.state.windTrend.direction)
      assertEquals(-9, controller.state.windTrend.deltaKt)

      // Paint sparkline onto Graphics2D
      val panel = WindTrendSparklinePanel()
      panel.updateData(controller.state.windTrend, WindSpeedUnit.KT, DayDesktopPalette)
      panel.setSize(280, 74)
      val image = java.awt.image.BufferedImage(280, 74, java.awt.image.BufferedImage.TYPE_INT_ARGB)
      val g2 = image.createGraphics()
      try {
        panel.paint(g2)
      } finally {
        g2.dispose()
      }
    } finally {
      controller.shutdown()
    }

    val reloaded = DesktopController(windHistoryStorage = DesktopWindHistoryStorage(tmpFile), autoFetch = false)
    try {
      reloaded.selectStation("UTAA")
      assertEquals(3, reloaded.state.windTrend.entries.size)
      assertEquals(com.example.model.WindTrendDirection.DECREASING, reloaded.state.windTrend.direction)
    } finally {
      reloaded.shutdown()
    }
  }

  @Test
  fun `server config normalization preserves php endpoints and builds retrofit base url`() {
    assertEquals(
      "http://217.174.229.206:8181/",
      ServerConfig.normalizeServerUrl("217.174.229.206:8181"),
    )
    assertEquals(
      "http://217.174.229.206:8181/cgi-bin/wlogin",
      ServerConfig.normalizeServerUrl("217.174.229.206:8181/cgi-bin/wlogin"),
    )
    assertEquals(
      "http://217.174.229.206:8181/index.php",
      ServerConfig.normalizeServerUrl("217.174.229.206:8181/index.php"),
    )
    assertEquals(
      "http://217.174.229.206:8181/meteo/svodka.php?station=UTAM",
      ServerConfig.normalizeServerUrl("http://217.174.229.206:8181/meteo/svodka.php?station=UTAM"),
    )
    assertEquals(
      "http://217.174.229.206:8181/meteo/",
      ServerConfig.retrofitBaseUrl("http://217.174.229.206:8181/meteo/svodka.php?station=UTAM"),
    )
    assertEquals(
      "http://217.174.229.206:8181/",
      ServerConfig.retrofitBaseUrl("http://217.174.229.206:8181/index.php"),
    )
  }

  @Test
  fun `custom meteo server client extracts frames meta refresh and multiline metar`() {
    val base = okhttp3.HttpUrl.Builder().scheme("http").host("217.174.229.206").port(8181).build()
    val htmlWithRefresh = """
      <html><head><meta http-equiv="refresh" content="0; url=/tablo/main.php"></head></html>
    """.trimIndent()
    assertEquals(
      "http://217.174.229.206:8181/tablo/main.php",
      com.example.data.CustomMeteoServerClient.extractMetaRefreshUrl(htmlWithRefresh, base),
    )

    val framesHtml = """
      <frameset cols="200,*"><frame src="nav.php"><iframe src="/meteo/utam.php"></iframe></frameset>
    """.trimIndent()
    val frames = com.example.data.CustomMeteoServerClient.extractFrameUrls(framesHtml, base)
    assertEquals(2, frames.size)
    assertTrue(frames.any { it.endsWith("/meteo/utam.php") })

    val tableHtml = """
      <table><tr><td>METAR<br>UTAM 231100Z 09012MPS 6000 BKN030 22/08 Q1017 NOSIG=</td></tr>
      <tr><td>TAF UTAM 231000Z 2312/2412 09010MPS 9999 SCT040=</td></tr></table>
    """.trimIndent()
    val (metar, taf) = com.example.data.CustomMeteoServerClient.extractMetarAndTaf(tableHtml, "UTAM")
    assertTrue(metar != null && metar.contains("UTAM 231100Z") && metar.contains("09012MPS"))
    assertTrue(taf != null && taf.contains("TAF UTAM 231000Z"))
  }

  @Test
  fun `desktop airport map panel computes mercator tiles caches pin weather and paints cleanly`() {
    val controller = DesktopController(autoFetch = false)
    try {
      controller.selectStation("UTAA")
      controller.applyCustomMetar("METAR UTAA 231100Z 08014KT CAVOK 26/07 Q1019 NOSIG", "TAF UTAA")
      assertTrue(controller.state.mapWeatherByIcao.containsKey("UTAA"))
      assertTrue(controller.state.mapStations.any { it.icao == "UTAM" })

      val cam = com.example.domain.AirportMapProjection.cameraForRegion(
        preset = com.example.domain.MapRegionPreset.TURKMENISTAN,
        stations = controller.state.mapStations,
        widthPx = 800f,
        heightPx = 500f,
      )
      val tiles = com.example.domain.AirportMapProjection.visibleTiles(cam, 800f, 500f)
      assertTrue(tiles.isNotEmpty())
      val panned = com.example.domain.AirportMapProjection.panCamera(cam, 120f, -60f)
      assertTrue(panned.centerLon != cam.centerLon || panned.centerLat != cam.centerLat)

      val mapPanel = AirportMapDesktopPanel(
        onBackToBoard = {},
        onOpenStationOnBoard = {},
        onRefreshAllStations = {},
        onRefreshSingleStation = {},
        onToggleFavorite = {},
      )
      mapPanel.setLiveTileFetchingEnabled(false)
      mapPanel.applyState(controller.state)
      mapPanel.selectPin("UTAA")
      mapPanel.setSize(980, 560)
      mapPanel.doLayout()
      val image = java.awt.image.BufferedImage(980, 560, java.awt.image.BufferedImage.TYPE_INT_ARGB)
      val g2 = image.createGraphics()
      try {
        mapPanel.paint(g2)
      } finally {
        g2.dispose()
      }
    } finally {
      controller.shutdown()
    }
  }

  @Test
  fun `desktop controller supports metric-imperial units auto-refresh vfr alerts coordinates and 24h trends panel`() {
    val controller = DesktopController(autoFetch = false)
    try {
      // 1. UnitSystem toggle (Metric <-> Imperial)
      controller.applyUnitSystem(com.example.model.UnitSystem.METRIC)
      assertEquals(WindSpeedUnit.MPS, controller.state.windUnit)
      assertEquals(PressureUnit.HPA, controller.state.pressureUnit)
      controller.applyUnitSystem(com.example.model.UnitSystem.IMPERIAL)
      assertEquals(WindSpeedUnit.KT, controller.state.windUnit)
      assertEquals(PressureUnit.INHG, controller.state.pressureUnit)

      // 2. Auto-refresh config (5 / 15 / 30m + disable/enable)
      controller.setAutoRefreshInterval(5)
      assertEquals(5, controller.state.autoRefreshIntervalMinutes)
      controller.setAutoRefreshEnabled(false)
      assertFalse(controller.state.autoRefreshEnabled)
      controller.setAutoRefreshInterval(30)
      assertEquals(30, controller.state.autoRefreshIntervalMinutes)

      // 3. Invalid coordinates handling
      controller.fetchWeatherByCoordinates(120.0, 50.0)
      assertTrue(controller.state.statusBanner?.contains("Некорректные координаты") == true)

      // 4. VFR minimums breach detection
      controller.selectStation("UTAA")
      controller.applyCustomMetar("METAR UTAA 251000Z 27024KT 1800 BR BKN007 10/08 Q1008", "TAF UTAA")
      controller.updateAlertConfig(
        controller.state.alertConfig.copy(
          enabled = true,
          vfrAlertsEnabled = true,
          vfrMinVisibilityMeters = 5000,
          vfrMinCeilingFeet = 1500,
          vfrMaxWindKt = 20,
          vfrMonitorAllFavorites = true,
        ),
      )
      controller.checkVfrMinimumsNow()
      assertTrue(controller.state.weatherAlerts.any { it.icao == "UTAA" })

      // 5. 24h Trends chart panel state binding & painting
      val trendsPanel = WindPressure24hChartPanel(
        onBackToBoard = {},
        onSelectAirport = {},
        onRefreshHistory = {},
        onSelectUnitSystem = {},
        onOpenExport = {},
      )
      trendsPanel.applyState(controller.state)
      trendsPanel.setSize(960, 560)
      trendsPanel.doLayout()
      val image = java.awt.image.BufferedImage(960, 560, java.awt.image.BufferedImage.TYPE_INT_ARGB)
      val g2 = image.createGraphics()
      try {
        trendsPanel.paint(g2)
      } finally {
        g2.dispose()
      }

      // 6. Decoder + Report formatter export
      val decoded = com.example.domain.MetarTafDecoder.decodeMetar(controller.state.weather.rawMetar, controller.state.station)
      assertTrue(decoded.items.isNotEmpty())
      val payload = com.example.domain.WeatherExportPayload(
        station = controller.state.station,
        weather = controller.state.weather,
        primaryRunwayCalc = controller.state.primaryRunwayCalc,
        reciprocalRunwayCalc = controller.state.reciprocalRunwayCalc,
        windUnit = controller.state.windUnit,
        pressureUnit = controller.state.pressureUnit,
        windTrend = controller.state.windTrend,
        qnhTrend24h = controller.state.qnhTrend24h,
        weatherHistory24h = controller.state.weatherHistory24h,
      )
      val summaryText = com.example.domain.WeatherReportFormatter.buildTextSummary(payload)
      assertTrue(summaryText.contains("UTAA"))
      assertTrue(summaryText.contains("DA "))
      assertFalse(summaryText.contains("Allanur"))
      assertTrue(com.example.domain.WeatherReportFormatter.buildPrintableHtml(payload).contains("<html lang=\"ru\">"))
    } finally {
      controller.shutdown()
    }
  }

  @Test
  fun `desktop recent searches storage persists last 5 ICAOs and wind rose pulses on fetch`() {
    val tmpFile = File.createTempFile("meteotablo_win_recent", ".properties")
    tmpFile.deleteOnExit()
    tmpFile.delete()

    val recentStorage = DesktopRecentSearchesStorage(tmpFile)
    val controller1 = DesktopController(recentSearchesStorage = recentStorage, autoFetch = false)
    try {
      listOf("UTAM", "UTAA", "UTAK", "UTAN", "UTAT", "UTAV").forEach { icao ->
        controller1.selectStation(icao)
      }
      controller1.selectStation("UTAA")
      assertEquals(listOf("UTAA", "UTAV", "UTAT", "UTAN", "UTAK"), controller1.state.recentSearches)

      val prevSeq = controller1.state.metarFetchSeq
      controller1.applyCustomMetar("METAR UTAA 261000Z 27012KT CAVOK 22/07 Q1018", "TAF UTAA")
      assertEquals(prevSeq + 1L, controller1.state.metarFetchSeq)

      val rose = RunwayWindRosePanel {}
      rose.updateData(
        controller1.state.primaryRunwayCalc,
        controller1.state.weather.wind,
        controller1.state.windUnit,
        DayDesktopPalette,
        controller1.state.metarFetchSeq,
      )
      assertTrue(rose.pulseDeg < 0.0)
      rose.setSize(280, 235)
      val image = java.awt.image.BufferedImage(280, 235, java.awt.image.BufferedImage.TYPE_INT_ARGB)
      val g2 = image.createGraphics()
      try {
        rose.paint(g2)
      } finally {
        g2.dispose()
      }
      rose.removeNotify()
    } finally {
      controller1.shutdown()
    }

    val controller2 = DesktopController(recentSearchesStorage = DesktopRecentSearchesStorage(tmpFile), autoFetch = false)
    try {
      assertEquals(listOf("UTAA", "UTAV", "UTAT", "UTAN", "UTAK"), controller2.state.recentSearches)
      controller2.clearRecentSearches()
      assertTrue(controller2.state.recentSearches.isEmpty())
      assertTrue(DesktopRecentSearchesStorage(tmpFile).loadRecentSearches().isEmpty())
    } finally {
      controller2.shutdown()
    }
  }

  @Test
  fun `desktop weather cache storage persists METAR offline and DesktopThemeHelper fixes Night button contrast`() {
    val cacheFile = File.createTempFile("meteotablo_win_cache", ".properties")
    cacheFile.deleteOnExit()
    cacheFile.delete()

    val cacheRepo = DesktopWeatherCacheStorage(cacheFile)
    val utam = com.example.data.AirportCatalog.findOrDefault("UTAM")
    val validWeather = com.example.domain.AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAM 270800Z 29014G22KT 9999 SCT030 20/07 Q1019 NOSIG",
      rawTafInput = "TAF UTAM 270500Z 2706/2806 29012KT CAVOK",
      station = utam,
      sourceLabel = "ведомственный сервер",
    )

    kotlinx.coroutines.runBlocking {
      cacheRepo.saveWeather(utam, validWeather, 123456789L)
    }
    val reloadedRepo = DesktopWeatherCacheStorage(cacheFile)
    val loadedRecord = kotlinx.coroutines.runBlocking {
      reloadedRepo.getCachedWeather("UTAM")
    }
    assertTrue(loadedRecord != null)
    assertEquals(validWeather.rawMetar, loadedRecord!!.rawMetar)
    assertEquals(validWeather.rawTaf, loadedRecord.rawTaf)

    // Controller preload + sanitized server log
    val controller = DesktopController(weatherCacheRepository = reloadedRepo, autoFetch = false)
    try {
      Thread.sleep(200)
      assertTrue(controller.state.weather.rawMetar.contains("270800Z"))
      assertTrue(controller.state.isOfflineCachedWeather)

      controller.updateServerConfig(
        com.example.data.ServerConfig(
          url = "http://217.174.229.206:8181/cgi-bin/wdr",
          username = "secretuser",
          password = "secretpassword",
        ),
        fetchNow = false,
      )
      val allLogs = controller.state.logs.joinToString("\n") { it.message }
      assertFalse(allLogs.contains("217.174.229.206"))
      assertFalse(allLogs.contains("secretuser"))
      assertFalse(allLogs.contains("secretpassword"))
    } finally {
      controller.shutdown()
    }

    // Verify Night mode DesktopThemeHelper applies BasicButtonUI with dark background & bright text
    val btn = javax.swing.JButton("Тест")
    val combo = javax.swing.JComboBox(arrayOf("UTAM", "UTAA"))
    val panel = javax.swing.JPanel().apply {
      add(btn)
      add(combo)
    }
    DesktopThemeHelper.applyThemeTree(panel, NightDesktopPalette)
    assertTrue(btn.ui is javax.swing.plaf.basic.BasicButtonUI)
    assertTrue(btn.isOpaque)
    assertEquals(NightDesktopPalette.buttonBackground, btn.background)
    assertEquals(NightDesktopPalette.textPrimary, btn.foreground)
    assertTrue(combo.ui is javax.swing.plaf.basic.BasicComboBoxUI)
    assertEquals(NightDesktopPalette.fieldBackground, combo.background)
    assertEquals(NightDesktopPalette.textPrimary, combo.foreground)
  }

  @Test
  fun `desktop controller defaults to 60s auto refresh manages runways and themes tabs tables popups in Night mode`() {
    val runwaysFile = File.createTempFile("meteotablo_win_runways", ".properties")
    runwaysFile.deleteOnExit()
    runwaysFile.delete()

    val controller = DesktopController(
      airportRunwaysStorage = DesktopAirportRunwaysStorage(runwaysFile),
      autoFetch = false,
    )
    try {
      assertEquals(1, com.example.data.AutoRefreshInterval.ONE_MIN.minutes)
      assertEquals(1, controller.state.autoRefreshIntervalMinutes)
      assertTrue(controller.state.nextAutoRefreshEpochMs != null)
      val baseNow = 1_700_000_000_000L
      assertEquals("05:00", com.example.data.AutoRefreshInterval.formatCountdown(baseNow + 300_000L, true, com.example.model.AppLanguage.EN, baseNow))
      assertEquals("MANUAL", com.example.data.AutoRefreshInterval.formatCountdown(null, false, com.example.model.AppLanguage.EN, baseNow))
      assertEquals("ELKI", com.example.data.AutoRefreshInterval.formatCountdown(null, false, com.example.model.AppLanguage.TK, baseNow))

      controller.setAutoRefreshInterval(15)
      assertEquals(15, controller.state.autoRefreshIntervalMinutes)
      assertTrue(controller.state.nextAutoRefreshEpochMs != null)
      controller.setAutoRefreshEnabled(false)
      assertFalse(controller.state.autoRefreshEnabled)
      assertEquals(null, controller.state.nextAutoRefreshEpochMs)
      controller.setAutoRefreshEnabled(true)
      controller.setAutoRefreshInterval(1)

      assertEquals(35, com.example.model.AircraftTypePreset.B737.defaultMaxCrosswindKt)
      assertEquals(36, com.example.model.AircraftTypePreset.B738.defaultMaxCrosswindKt)
      assertEquals(38, com.example.model.AircraftTypePreset.B773.defaultMaxCrosswindKt)

      controller.selectStation("UTAA")
      val baseCount = controller.state.station.runways.size
      controller.addRunwayPair("09L", 92)
      assertEquals(baseCount + 1, controller.state.station.runways.size)
      assertEquals("09L", controller.state.activeRunwayPair.primaryDesignator)

      val briefing = com.example.domain.DispatcherBriefingHelper.evaluate(
        controller.state.station,
        controller.state.weather,
        controller.state.alertConfig,
      )
      assertTrue(briefing.runwayEvaluations.isNotEmpty())

      controller.removeRunwayPair(baseCount)
      assertEquals(baseCount, controller.state.station.runways.size)
      controller.resetRunwaysToDefault()
      assertEquals(baseCount, controller.state.station.runways.size)
    } finally {
      controller.shutdown()
    }

    // Verify Night mode fixes previously invisible white/black text in JTabbedPane, JTableHeader, JPopupMenu, and HTML JLabels
    val tabs = javax.swing.JTabbedPane().apply {
      addTab("Станции", javax.swing.JPanel())
    }
    val table = javax.swing.JTable(arrayOf(arrayOf("Ветер", "10 kt")), arrayOf("Параметр", "Значение"))
    val htmlLabel = javax.swing.JLabel().apply {
      putClientProperty("htmlBody", "<b>SIGMET TS</b>")
    }
    val container = javax.swing.JPanel().apply {
      add(tabs)
      add(javax.swing.JScrollPane(table))
      add(htmlLabel)
    }
    DesktopThemeHelper.applyThemeTree(container, NightDesktopPalette)
    assertEquals(NightDesktopPalette.panelSurface, tabs.background)
    assertEquals(NightDesktopPalette.textPrimary, tabs.foreground)
    assertEquals(NightDesktopPalette.secondaryFieldBackground, table.tableHeader.background)
    assertEquals(NightDesktopPalette.textPrimary, table.tableHeader.foreground)
    assertTrue(htmlLabel.text.contains(DesktopThemeHelper.toHexColor(NightDesktopPalette.textPrimary)))

    val popup = javax.swing.JPopupMenu().apply {
      add(javax.swing.JMenuItem("Профиль 1"))
    }
    DesktopThemeHelper.stylePopupMenu(popup, NightDesktopPalette)
    assertEquals(NightDesktopPalette.panelSurface, popup.background)
    assertEquals(NightDesktopPalette.textPrimary, (popup.getComponent(0) as javax.swing.JMenuItem).foreground)

    // Verify radar zoom<=7 clamping & no-key NASA GIBS / LibreWXR source modes
    val rvSnap = com.example.data.WeatherRadarRepository.parseRainViewerJson(
      """{"host":"https://tilecache.rainviewer.com","radar":{"past":[{"time":1764320400,"path":"/v2/radar/1764320400"}]}}""",
    )
    val zoomedReq = rvSnap.frames.first().resolveTileRequest(rvSnap.host, z = 9, x = 340, y = 195)
    assertEquals(7, zoomedReq.fetchZ)
    assertEquals(4, zoomedReq.subGridSize)
    assertFalse(com.example.data.RadarSourceMode.AUTO.requiresKey)
    assertFalse(com.example.data.RadarSourceMode.LIBREWXR.requiresKey)
    assertFalse(com.example.data.RadarSourceMode.NASA_GIBS.requiresKey)
  }

  @Test
  fun `desktop controller persists 4 independent units and filters aviation glossary`() {
    val prefsFile = File.createTempFile("meteotablo_win_prefs", ".properties")
    prefsFile.deleteOnExit()
    prefsFile.delete()

    val prefsStorage = DesktopUnitPreferencesStorage(prefsFile)
    val controller1 = DesktopController(unitPreferencesStorage = prefsStorage, autoFetch = false)
    try {
      controller1.applyUnitSystem(com.example.model.UnitSystem.METRIC)
      controller1.setCloudAltitudeUnit(com.example.model.CloudAltitudeUnit.FEET)
      controller1.setVisibilityUnit(com.example.model.VisibilityUnit.STATUTE_MILES)
      assertEquals(WindSpeedUnit.MPS, controller1.state.windUnit)
      assertEquals(PressureUnit.HPA, controller1.state.pressureUnit)
      assertEquals(com.example.model.CloudAltitudeUnit.FEET, controller1.state.cloudAltitudeUnit)
      assertEquals(com.example.model.VisibilityUnit.STATUTE_MILES, controller1.state.visibilityUnit)
    } finally {
      controller1.shutdown()
    }

    val controller2 = DesktopController(
      unitPreferencesStorage = DesktopUnitPreferencesStorage(prefsFile),
      autoFetch = false,
    )
    try {
      assertEquals(WindSpeedUnit.MPS, controller2.state.windUnit)
      assertEquals(PressureUnit.HPA, controller2.state.pressureUnit)
      assertEquals(com.example.model.CloudAltitudeUnit.FEET, controller2.state.cloudAltitudeUnit)
      assertEquals(com.example.model.VisibilityUnit.STATUTE_MILES, controller2.state.visibilityUnit)
    } finally {
      controller2.shutdown()
    }

    val glossaryMatches = com.example.domain.AviationWeatherGlossary.filter(
      query = "FZRA",
      category = com.example.domain.GlossaryCategory.ALL,
    )
    assertTrue(glossaryMatches.any { it.code == "FZ" || it.example.contains("FZRA") })
  }

  @Test
  fun `desktop proxy storage persists settings syncs NetworkProxyHelper and never logs proxy secrets`() {
    val cfgFile = File.createTempFile("meteotablo_win_proxy", ".properties")
    cfgFile.deleteOnExit()
    cfgFile.delete()

    val serverStorage = DesktopServerConfigStorage(cfgFile)
    val proxyCfg = ServerConfig(
      url = "http://217.174.229.206:8181/cgi-bin/wdr",
      username = "meteo",
      password = "meteo",
      proxyMode = com.example.data.ProxyMode.HTTP,
      proxyHost = "10.20.30.40",
      proxyPort = 3128,
      proxyUsername = "win_proxy_user",
      proxyPassword = "win_proxy_secret_pw",
      proxyBypassLocalIp = true,
    )
    serverStorage.saveConfig(proxyCfg)

    val reloaded = DesktopServerConfigStorage(cfgFile).loadConfig()
    assertEquals(com.example.data.ProxyMode.HTTP, reloaded.proxyMode)
    assertEquals("10.20.30.40", reloaded.proxyHost)
    assertEquals(3128, reloaded.proxyPort)
    assertEquals("win_proxy_user", reloaded.proxyUsername)
    assertEquals("win_proxy_secret_pw", reloaded.proxyPassword)
    assertTrue(reloaded.proxyBypassLocalIp)

    val controller = DesktopController(
      serverConfigStorage = DesktopServerConfigStorage(cfgFile),
      autoFetch = false,
    )
    try {
      assertEquals(com.example.data.ProxyMode.HTTP, com.example.network.NetworkProxyHelper.activeConfig.proxyMode)
      assertEquals("10.20.30.40", com.example.network.NetworkProxyHelper.activeConfig.proxyHost)

      controller.updateServerConfig(
        reloaded.copy(proxyMode = com.example.data.ProxyMode.SOCKS, proxyPort = 1080),
        fetchNow = false,
      )
      assertEquals(com.example.data.ProxyMode.SOCKS, com.example.network.NetworkProxyHelper.activeConfig.proxyMode)
      assertEquals(1080, com.example.network.NetworkProxyHelper.activeConfig.proxyPort)

      val logsText = controller.state.logs.joinToString("\n") { it.message }
      assertFalse(logsText.contains("win_proxy_secret_pw"))
      assertFalse(logsText.contains("win_proxy_user"))
    } finally {
      controller.shutdown()
    }
  }

  @Test
  fun `desktop dark blue and red themes style buttons combos spinners html and render EN panels cleanly`() {
    val palettes = listOf(
      desktopPaletteFor(com.example.model.CockpitThemeMode.NIGHT_DARK_BLUE),
      desktopPaletteFor(com.example.model.CockpitThemeMode.NIGHT_RED),
    )

    palettes.forEach { pal ->
      val btn = javax.swing.JButton("Apply")
      val accentBtn = javax.swing.JButton("Accent").apply {
        putClientProperty("accentStyled", true)
      }
      val combo = javax.swing.JComboBox(arrayOf("SYSTEM", "DIRECT", "HTTP", "SOCKS"))
      val spinner = javax.swing.JSpinner(javax.swing.SpinnerNumberModel(8080, 1, 65535, 1))
      val htmlLbl = javax.swing.JLabel().apply {
        putClientProperty("htmlBody", "<b>Corporate Proxy</b>")
      }
      val root = javax.swing.JPanel().apply {
        add(btn)
        add(accentBtn)
        add(combo)
        add(spinner)
        add(htmlLbl)
      }

      DesktopThemeHelper.applyThemeTree(root, pal)

      assertTrue(btn.ui is javax.swing.plaf.basic.BasicButtonUI)
      assertTrue(btn.isOpaque)
      assertEquals(pal.buttonBackground, btn.background)
      assertEquals(pal.textPrimary, btn.foreground)
      assertTrue(accentBtn.ui is javax.swing.plaf.basic.BasicButtonUI)
      assertEquals(pal.metarAmber, accentBtn.background)

      assertTrue(combo.ui is javax.swing.plaf.basic.BasicComboBoxUI)
      assertEquals(pal.fieldBackground, combo.background)
      assertEquals(pal.textPrimary, combo.foreground)
      val popupChild = combo.accessibleContext.getAccessibleChild(0) as? javax.swing.plaf.basic.ComboPopup
      if (popupChild != null) {
        assertEquals(pal.fieldBackground, popupChild.list.background)
        assertEquals(pal.textPrimary, popupChild.list.foreground)
      }

      val spinnerField = (spinner.editor as javax.swing.JSpinner.DefaultEditor).textField
      assertEquals(pal.fieldBackground, spinnerField.background)
      assertEquals(pal.textPrimary, spinnerField.foreground)
      assertTrue(htmlLbl.text.contains(DesktopThemeHelper.toHexColor(pal.textPrimary)))
    }

    // Verify EN localization + NIGHT_DARK_BLUE painting across all major headless-safe panels
    val controller = DesktopController(autoFetch = false)
    try {
      controller.setThemeMode(com.example.model.CockpitThemeMode.NIGHT_DARK_BLUE)
      controller.setAppLanguage(com.example.model.AppLanguage.EN)
      assertEquals(com.example.model.CockpitThemeMode.NIGHT_DARK_BLUE, controller.state.themeMode)
      assertEquals(com.example.model.AppLanguage.EN, controller.state.appLanguage)
      controller.selectStation("UTAM")
      controller.applyCustomMetar("METAR UTAM 281000Z 35012KT CAVOK 24/08 Q1016 NOSIG", "TAF UTAM")

      val enPal = controller.state.palette
      val rose = RunwayWindRosePanel {}
      rose.updateData(
        calculation = controller.state.primaryRunwayCalc,
        wind = controller.state.weather.wind,
        windUnit = controller.state.windUnit,
        palette = enPal,
        metarFetchSeq = controller.state.metarFetchSeq,
        isEnglish = true,
      )
      val detailRose = WindRoseDetailPanel {}
      detailRose.updateData(
        wind = controller.state.weather.wind,
        windUnit = controller.state.windUnit,
        palette = enPal,
        metarFetchSeq = controller.state.metarFetchSeq,
        isEnglish = true,
      )
      val sparkline = WindTrendSparklinePanel()
      sparkline.updateData(controller.state.windTrend, controller.state.windUnit, enPal, isEnglish = true)
      val radarPanel = WeatherRadarDesktopPanel(onBackToBoard = {}, onSelectStationOnBoard = {})
      radarPanel.applyState(controller.state)
      val mapPanel = AirportMapDesktopPanel(
        onBackToBoard = {},
        onOpenStationOnBoard = {},
        onRefreshAllStations = {},
        onRefreshSingleStation = {},
        onToggleFavorite = {},
      ).apply {
        setLiveTileFetchingEnabled(false)
        applyState(controller.state)
      }
      val trendsPanel = WindPressure24hChartPanel(
        onBackToBoard = {},
        onSelectAirport = {},
        onRefreshHistory = {},
        onSelectUnitSystem = {},
        onOpenExport = {},
      ).apply {
        applyState(controller.state)
      }

      listOf(rose to (280 to 235), detailRose to (280 to 280), sparkline to (260 to 74), radarPanel to (800 to 480), mapPanel to (800 to 480), trendsPanel to (800 to 480)).forEach { (comp, size) ->
        comp.setSize(size.first, size.second)
        comp.doLayout()
        val img = java.awt.image.BufferedImage(size.first, size.second, java.awt.image.BufferedImage.TYPE_INT_ARGB)
        val g2 = img.createGraphics()
        try {
          comp.paint(g2)
        } finally {
          g2.dispose()
        }
      }
      rose.removeNotify()
      detailRose.removeNotify()

      // Verify UTAM telemetry on desktop controller
      assertEquals(222, controller.state.station.elevationMeters)
      assertEquals(354, controller.state.station.runways[0].primaryHeadingDeg)
      assertEquals(174, controller.state.station.runways[0].reciprocalHeadingDeg)
    } finally {
      controller.shutdown()
    }
  }

  @Test
  fun `desktop okhttp clients configure Proxy from system properties and moshi reflection deserializes DTOs`() {
    val prevCfg = com.example.network.NetworkProxyHelper.activeConfig
    val keys = listOf("http.proxyHost", "http.proxyPort", "https.proxyHost", "https.proxyPort", "http.nonProxyHosts")
    val prevProps = keys.associateWith { System.getProperty(it) }
    try {
      com.example.network.NetworkProxyHelper.updateActiveConfig(
        ServerConfig(proxyMode = com.example.data.ProxyMode.SYSTEM),
      )
      System.setProperty("http.proxyHost", "corp-http.proxy.local")
      System.setProperty("http.proxyPort", "8080")
      System.setProperty("https.proxyHost", "corp-https.proxy.local")
      System.setProperty("https.proxyPort", "8443")

      val awcClient = com.example.network.AviationWeatherGovServiceFactory.createOkHttpClient()
      assertEquals(java.net.Proxy.Type.HTTP, awcClient.proxy?.type())
      val addr = awcClient.proxy?.address() as java.net.InetSocketAddress
      assertEquals("corp-https.proxy.local", addr.hostString)
      assertEquals(8443, addr.port)

      System.setProperty("http.nonProxyHosts", "localhost|127.*|192.168.*")
      val localWdrClient = com.example.network.MeteoServerRetrofitFactory.createOkHttpClient(
        ServerConfig(url = "http://192.168.10.5:8181/cgi-bin/wdr"),
      )
      assertEquals(java.net.Proxy.NO_PROXY, localWdrClient.proxy)

      val moshi = com.example.network.AviationWeatherGovServiceFactory.createMoshi()
      val dto = moshi.adapter(com.example.network.AwcMetarDto::class.java)
        .fromJson("""{"icaoId":"UTAM","rawOb":"METAR UTAM 010000Z 35012KT CAVOK 20/08 Q1016"}""")
      assertEquals("UTAM", dto?.icaoId)
    } finally {
      com.example.network.NetworkProxyHelper.updateActiveConfig(prevCfg)
      keys.forEach { k ->
        val old = prevProps[k]
        if (old == null) System.clearProperty(k) else System.setProperty(k, old)
      }
    }
  }

  @Test
  fun `windows proxy resolver decodes IBM866 WinHTTP space-separated registry and host-port field`() {
    val ruWinHttp = "Текущие параметры прокси WinHTTP:\n" +
      "    Прокси-сервер(ы) : http=10.10.2.5:3128;https=10.10.2.5:3128\n" +
      "    Список обхода    : localhost;10.*;*.corp.local"
    val ibm866Bytes = ruWinHttp.toByteArray(java.nio.charset.Charset.forName("IBM866"))
    val decoded = WindowsSystemProxyResolver.decodeConsoleOutput(ibm866Bytes)
    assertTrue(decoded.contains("Прокси-сервер"))
    val parsedWinHttp = WindowsSystemProxyResolver.parseWinHttpOutput(decoded)
    assertEquals(true, parsedWinHttp?.proxyEnabled)
    assertEquals("10.10.2.5", parsedWinHttp?.httpProxyHost)
    assertEquals(3128, parsedWinHttp?.httpProxyPort)
    assertEquals("localhost;10.*;*.corp.local", parsedWinHttp?.bypassPatterns)

    val spaceDelimReg = """
      HKEY_CURRENT_USER\Software\Microsoft\Windows\CurrentVersion\Internet Settings
          ProxyEnable    REG_DWORD    0x1
          ProxyServer    REG_SZ    http=proxy1.local:8080 https=proxy2.local:8443 socks=socks.local:1081
          ProxyOverride    REG_SZ    localhost;<local>
    """.trimIndent()
    val parsedReg = WindowsSystemProxyResolver.parseRegistryOutput(spaceDelimReg)
    assertTrue(parsedReg.proxyEnabled)
    assertEquals("proxy1.local", parsedReg.httpProxyHost)
    assertEquals(8080, parsedReg.httpProxyPort)
    assertEquals("proxy2.local", parsedReg.httpsProxyHost)
    assertEquals(8443, parsedReg.httpsProxyPort)
    assertEquals("socks.local", parsedReg.socksProxyHost)
    assertEquals(1081, parsedReg.socksProxyPort)

    val pastedCfg = ServerConfig(
      proxyMode = com.example.data.ProxyMode.HTTP,
      proxyHost = "http://corp-gw.local:3129",
      proxyPort = 8080,
      proxyBypassLocalIp = false,
    )
    val explicit = com.example.network.NetworkProxyHelper.resolveExplicitProxy(
      config = pastedCfg,
      targetUri = java.net.URI("https://aviationweather.gov/"),
    )!!
    assertEquals(java.net.Proxy.Type.HTTP, explicit.type())
    val addr = explicit.address() as java.net.InetSocketAddress
    assertEquals("corp-gw.local", addr.hostString)
    assertEquals(3129, addr.port)
  }

  @Test
  fun `turkmen language localizes decoder report sigmet radar and desktop table rows`() {
    val tk = com.example.model.AppLanguage.TK
    val controller = DesktopController(autoFetch = false)
    try {
      controller.setAppLanguage(tk)
      assertEquals(tk, controller.state.appLanguage)
      controller.selectStation("UTAM")
      controller.applyCustomMetar(
        rawMetar = "METAR UTAM 021000Z 35018G28KT 2500 +TSRA BKN012CB 28/21 Q1011",
        rawTaf = "TAF UTAM 020900Z 0212/0312 35014KT 6000 SCT025",
      )

      val utam = controller.state.station
      val weather = controller.state.weather
      val decodedMetar = com.example.domain.MetarTafDecoder.decodeMetar(
        rawMetarInput = weather.rawMetar,
        stationHint = utam,
        language = tk,
      )
      assertTrue(decodedMetar.items.any { it.category.contains("Şemal") || it.category.contains("Görüş") })

      val sigmet = com.example.model.SigmetAlert(
        id = "sig-1",
        icaoId = "UTAA",
        firName = "Ashgabat FIR",
        qualifier = "EMBD",
        hazard = com.example.model.SigmetHazardType.TS,
        rawText = "UTAA SIGMET 1 EMBD TS",
        validFromUtc = "021000Z",
        validToUtc = "021400Z",
        minAltitudeFt = null,
        maxAltitudeFt = 42000,
        distanceKm = 250,
      )
      assertEquals("Ýyldyrym / Konweksiýa", sigmet.hazard.localizedLabel(tk))
      val altTk = sigmet.altitudeRangeLabel(PressureUnit.HPA, tk)
      assertTrue(altTk.contains("m") && !altTk.contains("м"))

      val nasaSnap = com.example.data.WeatherRadarRepository.buildNasaGibsSnapshot(language = tk)
      assertTrue(nasaSnap.sourceLabel.contains("açarsyz"))

      val rowsTk = DesktopDialogs.buildTableRows(
        station = utam,
        weather = weather,
        windUnit = WindSpeedUnit.KT,
        pressureUnit = PressureUnit.HPA,
        cloudAltitudeUnit = com.example.model.CloudAltitudeUnit.METERS,
        visibilityUnit = com.example.model.VisibilityUnit.METERS,
        language = tk,
      )
      assertEquals("Şemal", rowsTk[1][0])
      assertEquals("Görüş", rowsTk[2][0])

      val payload = com.example.domain.WeatherExportPayload(
        station = utam,
        weather = weather,
        primaryRunwayCalc = controller.state.primaryRunwayCalc,
        reciprocalRunwayCalc = controller.state.reciprocalRunwayCalc,
        windUnit = WindSpeedUnit.KT,
        pressureUnit = PressureUnit.HPA,
        windTrend = controller.state.windTrend,
        qnhTrend24h = controller.state.qnhTrend24h,
        weatherHistory24h = controller.state.weatherHistory24h,
      )
      val summaryTk = com.example.domain.WeatherReportFormatter.buildTextSummary(payload = payload, language = tk)
      assertTrue(summaryTk.contains("UTAM") && summaryTk.contains("beýiklik"))
      assertTrue(com.example.domain.WeatherReportFormatter.buildPrintableHtml(payload = payload, language = tk).contains("<html lang=\"tk\">"))
    } finally {
      controller.shutdown()
    }
  }

  private fun collectDescendants(root: java.awt.Container): List<java.awt.Component> {
    val result = mutableListOf<java.awt.Component>()
    for (i in 0 until root.componentCount) {
      val c = root.getComponent(i)
      result.add(c)
      if (c is java.awt.Container) {
        result.addAll(collectDescendants(c))
      }
    }
    return result
  }

  @Test
  fun `realistic weather radar supports NASA GIBS IR frames and Windows ESRI satellite layer`() {
    val snap = com.example.data.WeatherRadarRepository.buildNasaGibsSnapshot(language = com.example.model.AppLanguage.EN)
    assertTrue(snap.frames.isNotEmpty())
    assertTrue(snap.infraredFrames.isNotEmpty())
    assertEquals(com.example.data.RadarSourceMode.NASA_GIBS, snap.activeSourceMode)

    val controller = DesktopController(autoFetch = false)
    try {
      controller.setAppLanguage(com.example.model.AppLanguage.TK)
      controller.selectStation("UTAM")
      val radarPanel = WeatherRadarDesktopPanel(onBackToBoard = {}, onSelectStationOnBoard = {})
      radarPanel.applyState(controller.state)
      radarPanel.setSize(900, 560)
      radarPanel.doLayout()

      val satBtn = collectDescendants(radarPanel)
        .filterIsInstance<javax.swing.JButton>()
        .firstOrNull { it.text == com.example.domain.MapLayerStyle.ESRI_SATELLITE.localizedLabel(com.example.model.AppLanguage.TK) }
      assertTrue("Windows WeatherRadarDesktopPanel must expose ESRI_SATELLITE (Hemra/Satellite) button", satBtn != null)

      com.example.domain.MapLayerStyle.entries.forEach { layerStyle ->
        val layerBtn = collectDescendants(radarPanel)
          .filterIsInstance<javax.swing.JButton>()
          .first { it.text == layerStyle.localizedLabel(com.example.model.AppLanguage.TK) }
        layerBtn.doClick()
        radarPanel.doLayout()
        val img = java.awt.image.BufferedImage(900, 560, java.awt.image.BufferedImage.TYPE_INT_ARGB)
        val g2 = img.createGraphics()
        try {
          radarPanel.paint(g2)
        } finally {
          g2.dispose()
        }
      }
    } finally {
      controller.shutdown()
    }
  }

  @Test
  fun `internet-only mode skips departmental WDR connectivity probe without timeout failure`() {
    val controller = DesktopController(autoFetch = false)
    try {
      controller.setAppLanguage(com.example.model.AppLanguage.RU)
      val cfg = ServerConfig(
        url = "http://10.255.255.1:8181/cgi-bin/wdr",
        sourceMode = com.example.data.DataSourceMode.INTERNET_ONLY,
        useCustomServer = false,
        useAviationWeatherGov = false,
        useNoaaTgftp = false,
        useVatsimMetar = false,
      )
      val latch = java.util.concurrent.CountDownLatch(1)
      var report: DesktopController.CombinedConnectivityReport? = null
      controller.testFullNetworkConnectivity("UTAM", cfg) { res ->
        report = res
        latch.countDown()
      }
      assertTrue("Connectivity test timed out waiting for callback", latch.await(8, java.util.concurrent.TimeUnit.SECONDS))
      val r = report!!
      val wdrLine = r.summaryLines.first { it.startsWith("WDR:") }
      assertTrue("Expected WDR to be skipped in INTERNET_ONLY mode, got: $wdrLine", wdrLine.contains("Пропущен"))
      assertTrue("Unexpected WDR failure in INTERNET_ONLY mode: $wdrLine", !wdrLine.contains("недоступен") && !wdrLine.contains("timed out"))
      val netLine = r.summaryLines.first { it.startsWith("Internet:") }
      assertTrue("Expected Internet feeds summary line, got: $netLine", netLine.contains("Пропущен") || netLine.isNotBlank())
    } finally {
      controller.shutdown()
    }
  }

  @Test
  fun `desktop dialog clamping WrapFlowLayout and Android-parity cards prevent screen overflow and truncation`() {
    val smallScreen = java.awt.Rectangle(0, 0, 1090, 610)
    val clampedRect = computeDialogBoundsWithinWorkArea(
      desiredWidth = 980,
      desiredHeight = 640,
      workArea = smallScreen,
      ownerBounds = null,
    )
    assertTrue("Dialog width ${clampedRect.width} must stay inside workArea width ${smallScreen.width}", clampedRect.width <= smallScreen.width - 16)
    assertTrue("Dialog height ${clampedRect.height} must stay inside workArea height ${smallScreen.height}", clampedRect.height <= smallScreen.height - 16)
    assertTrue(clampedRect.x >= smallScreen.x + 8 && clampedRect.y >= smallScreen.y + 8)

    val clampedDim = DesktopDialogs.computeClampedDialogSize(980, 640, smallScreen)
    assertEquals(clampedRect.width, clampedDim.width)
    assertEquals(clampedRect.height, clampedDim.height)

    // Verify WrapFlowLayout wraps buttons onto >= 2 rows on narrow width instead of overflowing horizontally
    val wrapBar = javax.swing.JPanel(WrapFlowLayout(java.awt.FlowLayout.LEFT, 6, 4))
    repeat(6) { idx ->
      wrapBar.add(javax.swing.JButton("Action Button #$idx Long Label"))
    }
    wrapBar.setSize(360, 200)
    val wrappedPref = wrapBar.preferredSize
    assertTrue("WrapFlowLayout width ${wrappedPref.width} should stay near 360px", wrappedPref.width <= 370)
    assertTrue("WrapFlowLayout height ${wrappedPref.height} should expand for multiple rows", wrappedPref.height >= 60)

    // Verify decoder & abbreviation cards across all 3 themes & all 3 languages render wrapped text without clipping
    val decoded = com.example.domain.MetarTafDecoder.decodeMetar(
      rawMetarInput = "METAR UTAM 021000Z 35018G28KT 0600 +TSRA BKN008CB 22/20 Q1004 WS R35L",
      stationHint = com.example.data.AirportCatalog.findOrDefault("UTAM"),
      language = com.example.model.AppLanguage.TK,
    )
    val tsItem = decoded.items.first { it.rawCode.contains("TSRA") }
    val abbrEntry = com.example.domain.AviationWeatherGlossary.entries.first { it.code == "TS" }

    com.example.model.CockpitThemeMode.entries.forEach { themeMode ->
      val pal = desktopPaletteFor(themeMode)
      com.example.model.AppLanguage.entries.forEach { lang ->
        val tokenCard = DesktopDialogs.buildDecodedTokenCard(tsItem, pal)
        val abbrCard = DesktopDialogs.buildAbbreviationCard(abbrEntry, pal, lang)
        DesktopThemeHelper.applyThemeTree(tokenCard, pal)
        DesktopThemeHelper.applyThemeTree(abbrCard, pal)
        val tokenAreas = collectDescendants(tokenCard).filterIsInstance<javax.swing.JTextArea>()
        val abbrAreas = collectDescendants(abbrCard).filterIsInstance<javax.swing.JTextArea>()
        assertTrue(tokenAreas.isNotEmpty() && tokenAreas.all { it.lineWrap && it.wrapStyleWord })
        assertTrue(abbrAreas.isNotEmpty() && abbrAreas.all { it.lineWrap && it.wrapStyleWord })
      }
    }
  }

  @Test
  fun `desktop flight ops hub renders cards generates AI briefing fetches cached route and speaks cleanly`() {
    val controller = DesktopController(autoFetch = false)
    try {
      controller.selectStation("UTAM")
      controller.applyCustomMetar(
        rawMetar = "METAR UTAM 031000Z 35016G24KT 5000 -RA BKN015 16/12 Q1012 R35L/290538",
        rawTaf = "TAF UTAM 030900Z 0312/0412 35014KT 6000 TEMPO 0312/0318 -RA",
      )
      controller.generateAiBriefing()
      assertTrue(controller.state.aiSummaryText?.contains("35L") == true)

      controller.fetchRouteWeather("UTAM", "UTAA", "UTAK")
      assertFalse(controller.state.isRouteLoading)
      assertTrue(controller.state.logs.any { it.message.contains("UTAM→UTAA") })

      val opsPanel = FlightOpsDesktopPanel(
        onBackToBoard = {},
        onOpenRunways = {},
        onOpenSigmets = {},
        onOpenFullPressure = {},
        onGenerateAiBriefing = { controller.generateAiBriefing() },
        onFetchRouteWeather = { dep, dest, alt -> controller.fetchRouteWeather(dep, dest, alt) },
        onToggleWindUnit = { controller.toggleWindUnit() },
      )
      try {
        com.example.model.CockpitThemeMode.entries.forEach { themeMode ->
          controller.setThemeMode(themeMode)
          com.example.model.AppLanguage.entries.forEach { lang ->
            controller.setAppLanguage(lang)
            opsPanel.applyState(controller.state)
            opsPanel.setSize(1150, 900)
            opsPanel.doLayout()
            val img = java.awt.image.BufferedImage(1150, 900, java.awt.image.BufferedImage.TYPE_INT_ARGB)
            val g2 = img.createGraphics()
            try {
              opsPanel.paint(g2)
            } finally {
              g2.dispose()
            }
          }
        }

        // Paint custom route corridor & friction gauge panels explicitly
        val routeGraphic = RouteCorridorGraphicPanel()
        val sampleReport = com.example.domain.RouteWeatherAnalyzer.analyze(
          depStation = controller.state.station,
          depWeather = controller.state.weather,
          destStation = com.example.data.AirportCatalog.findOrDefault("UTAA"),
          destWeather = controller.state.weather,
          altStation = com.example.data.AirportCatalog.findOrDefault("UTAK"),
          altWeather = controller.state.weather,
          language = com.example.model.AppLanguage.EN,
        )
        routeGraphic.updateData(
          dep = sampleReport.departure,
          dest = sampleReport.destination,
          alt = sampleReport.alternate,
          distanceNm = sampleReport.distanceNm,
          courseDeg = sampleReport.trueCourseDeg,
          eteMinutes = sampleReport.estimatedFlightMinutes,
          palette = controller.state.palette,
        )
        routeGraphic.setSize(520, 120)

        val frictionGauge = FrictionGaugePanel()
        val brakingReport = com.example.domain.RunwayBrakingAnalyzer.analyze(
          weather = controller.state.weather,
          primaryRunwayDesignator = "35L",
          language = com.example.model.AppLanguage.EN,
        )
        frictionGauge.updateData(
          frictionCoeff = brakingReport.primaryState.frictionCoeff,
          quality = brakingReport.primaryState.quality,
          palette = controller.state.palette,
        )
        frictionGauge.setSize(420, 62)

        val windTrendCanvas = WindComponentTrendCanvasPanel()
        val windSeries = com.example.domain.WindComponentAnalysisBuilder.build(
          station = controller.state.station,
          runwayDesignator = controller.state.primaryRunwayCalc.designator,
          runwayHeadingDeg = controller.state.primaryRunwayCalc.headingDeg,
          windTrend = controller.state.windTrend,
          weatherHistory24h = controller.state.weatherHistory24h,
          liveWeather = controller.state.weather,
          windUnit = controller.state.windUnit,
          alertConfig = controller.state.alertConfig,
        )
        windTrendCanvas.updateData(windSeries, controller.state.palette, com.example.model.AppLanguage.TK)
        windTrendCanvas.setSize(520, 200)

        listOf(
          routeGraphic to (520 to 120),
          frictionGauge to (420 to 62),
          windTrendCanvas to (520 to 200),
        ).forEach { (panel, sz) ->
          val img = java.awt.image.BufferedImage(sz.first, sz.second, java.awt.image.BufferedImage.TYPE_INT_ARGB)
          val g2 = img.createGraphics()
          try {
            panel.paint(g2)
          } finally {
            g2.dispose()
          }
        }

        // Verify rapid dictation parser works with Windows controller state
        val dictated = com.example.domain.VoiceWeatherDictationParser.parse(
          transcript = "ветер 350 20 порывы 28 давление 1019",
          baseMetar = controller.state.weather.rawMetar,
          stationIcao = controller.state.station.icao,
        )
        assertTrue(dictated.hasAnyUpdate)
        controller.applyCustomMetar(dictated.updatedMetar, controller.state.weather.rawTaf)
        assertEquals(20, controller.state.weather.wind.speedKt)
        assertEquals(1019, controller.state.weather.qnhHpa)
      } finally {
        opsPanel.dispose()
      }
    } finally {
      controller.shutdown()
    }
  }

  @Test
  fun `desktop utam coordinates and unit calculator pressure speed helpers work cleanly`() {
    val utam = com.example.data.AirportCatalog.findKnown("UTAM")!!
    assertEquals(37.621667, utam.latitude, 0.0001)
    assertEquals(61.896667, utam.longitude, 0.0001)

    val controller = DesktopController(autoFetch = false)
    try {
      controller.selectStation("UTAM")
      assertEquals("UTAM", controller.state.station.icao)
      controller.selectStation("UTAA")
      controller.selectStation("UTAM")
      assertEquals("UTAM", controller.state.station.icao)
    } finally {
      controller.shutdown()
    }

    // Verify preserved map & radar panel classes remain valid in codebase even though hidden from Windows toolbar
    val mapPanel = AirportMapDesktopPanel(
      onBackToBoard = {},
      onOpenStationOnBoard = {},
      onRefreshAllStations = {},
      onRefreshSingleStation = {},
      onToggleFavorite = {},
    )
    val radarPanel = WeatherRadarDesktopPanel(
      onBackToBoard = {},
      onSelectStationOnBoard = {},
    )
    assertTrue(mapPanel.isDisplayable.not())
    assertTrue(radarPanel.isDisplayable.not())

    // Verify pressure + speed converter formulas
    assertEquals(
      29.92,
      com.example.domain.UnitConverter.convertPressureCalc(
        1013.25,
        com.example.domain.UnitConverter.PressureCalcUnit.HPA,
        com.example.domain.UnitConverter.PressureCalcUnit.INHG,
      ),
      0.02,
    )
    assertEquals(
      37.04,
      com.example.domain.UnitConverter.convertWind(20.0, WindSpeedUnit.KT, WindSpeedUnit.KPH),
      0.1,
    )
  }

  @Test
  fun `desktop persists sub-minute auto-refresh intervals and clears weather cache cleanly`() {
    val tmpFile = File.createTempFile("meteotablo_win_refresh", ".properties")
    tmpFile.deleteOnExit()
    tmpFile.delete()

    val unitStorage = DesktopUnitPreferencesStorage(tmpFile)
    val prefsTen = com.example.data.UnitPreferences(
      autoRefreshIntervalMinutes = com.example.data.AutoRefreshInterval.TEN_SEC.minutes,
      autoRefreshIntervalSeconds = com.example.data.AutoRefreshInterval.TEN_SEC.seconds,
    )
    unitStorage.savePreferences(prefsTen)
    assertEquals(com.example.data.AutoRefreshInterval.TEN_SEC, unitStorage.loadPreferences().resolvedAutoRefreshInterval())

    val prefsThirty = prefsTen.copy(
      autoRefreshIntervalMinutes = com.example.data.AutoRefreshInterval.THIRTY_SEC.minutes,
      autoRefreshIntervalSeconds = com.example.data.AutoRefreshInterval.THIRTY_SEC.seconds,
    )
    unitStorage.savePreferences(prefsThirty)
    assertEquals(com.example.data.AutoRefreshInterval.THIRTY_SEC, DesktopUnitPreferencesStorage(tmpFile).loadPreferences().resolvedAutoRefreshInterval())

    val cacheFile = File.createTempFile("meteotablo_cache_test", ".properties")
    cacheFile.deleteOnExit()
    cacheFile.delete()
    val cacheStorage = DesktopWeatherCacheStorage(cacheFile)
    val utam = com.example.data.AirportCatalog.findKnown("UTAM")!!
    val decoded = com.example.domain.AviationWeatherParser.parse(
      rawMetarInput = "METAR UTAM 041800Z 12004KT 6000 BR SCT012 06/05 Q1018",
      rawTafInput = "TAF UTAM 041635Z 0418/0518 04008KT 4000 BR BKN012",
      station = utam,
      sourceLabel = "test",
    )
    kotlinx.coroutines.runBlocking {
      cacheStorage.saveWeather(utam, decoded)
      assertTrue(cacheStorage.getCachedWeather("UTAM") != null)
      cacheStorage.clearAll()
      assertTrue(cacheStorage.getCachedWeather("UTAM") == null)
    }

    // Verify Temperature, Distance, Angle, and MPH conversions shared with Windows panels
    assertEquals(68.0, com.example.domain.UnitConverter.convertTemperature(20.0, com.example.domain.UnitConverter.TemperatureUnit.CELSIUS, com.example.domain.UnitConverter.TemperatureUnit.FAHRENHEIT), 0.01)
    assertEquals(293.15, com.example.domain.UnitConverter.convertTemperature(20.0, com.example.domain.UnitConverter.TemperatureUnit.CELSIUS, com.example.domain.UnitConverter.TemperatureUnit.KELVIN), 0.01)
    assertEquals(1852.0, com.example.domain.UnitConverter.convertLength(1.0, com.example.domain.UnitConverter.LengthUnit.NAUTICAL_MILES, com.example.domain.UnitConverter.LengthUnit.METERS), 0.1)
    assertEquals(170.0, com.example.domain.UnitConverter.reciprocalCourse(350.0), 0.01)
    assertEquals(23.02, com.example.domain.UnitConverter.convertSpeedAdvanced(20.0, com.example.domain.UnitConverter.SpeedCalcUnit.KNOTS, com.example.domain.UnitConverter.SpeedCalcUnit.MPH), 0.1)
  }

  @Test
  fun `desktop favorite runways persist across restarts and trends panel renders wind direction and hours`() {
    val favFile = File.createTempFile("meteotablo_fav_runways", ".properties")
    favFile.deleteOnExit()
    favFile.delete()

    val controller1 = DesktopController(
      favoriteRunwaysStorage = DesktopFavoriteRunwaysStorage(favFile),
      autoFetch = false,
    )
    try {
      assertTrue(controller1.addFavoriteRunway(icao = "UTAA", designator = "12L", headingDeg = 122, note = "Ashgabat"))
      controller1.toggleActiveRunwayFavorite() // saves UTAM 35L
      assertEquals(2, controller1.state.favoriteRunways.size)
    } finally {
      controller1.shutdown()
    }

    val controller2 = DesktopController(
      favoriteRunwaysStorage = DesktopFavoriteRunwaysStorage(favFile),
      autoFetch = false,
    )
    try {
      assertEquals(2, controller2.state.favoriteRunways.size)
      controller2.selectFavoriteRunway("UTAA_12L_122")
      assertEquals("UTAA", controller2.state.station.icao)
      assertEquals("12L", controller2.state.activeRunwayPair.primaryDesignator)

      assertTrue(controller2.updateFavoriteRunway("UTAA_12L_122", "12L", 124, "East"))
      assertTrue(controller2.state.favoriteRunways.any { it.id == "UTAA_12L_124" && it.note == "East" })
      controller2.removeFavoriteRunway("UTAA_12L_124")
      assertEquals(1, controller2.state.favoriteRunways.size)

      // Verify WindPressure24hChartPanel renders WIND_DIR & hour filter buttons
      val trendsPanel = WindPressure24hChartPanel(
        onBackToBoard = {},
        onSelectAirport = {},
        onRefreshHistory = {},
        onSelectUnitSystem = {},
        onOpenExport = {},
      )
      trendsPanel.applyState(controller2.state)
      val sixHourBtn = collectDescendants(trendsPanel)
        .filterIsInstance<javax.swing.JButton>()
        .firstOrNull { it.text == "6ч" || it.text == "6h" || it.text == "6 sag" }
      assertTrue(sixHourBtn != null)
      sixHourBtn!!.doClick()
      trendsPanel.setSize(900, 560)
      trendsPanel.doLayout()
      val img = java.awt.image.BufferedImage(900, 560, java.awt.image.BufferedImage.TYPE_INT_ARGB)
      val g2 = img.createGraphics()
      try {
        trendsPanel.paint(g2)
      } finally {
        g2.dispose()
      }
    } finally {
      controller2.shutdown()
    }
  }

  @Test
  fun `desktop supports multi-airport comparison, cloud base, taf timeline, daylight duration, and snowtam rvr alerts`() {
    val utam = com.example.data.AirportCatalog.findKnown("UTAM")!!
    val sun = com.example.domain.SolarCalculator.calculateSunriseSunset(
      latitude = utam.latitude,
      longitude = utam.longitude,
      utcOffsetHours = utam.utcOffsetHours,
      appendZuluSuffix = true,
    )
    assertTrue(sun.daylightMinutes in 480..960)
    assertTrue(sun.solarNoonLocal.endsWith("Z"))

    val controller = DesktopController(autoFetch = false)
    try {
      controller.setAppLanguage(com.example.model.AppLanguage.TK)
      controller.selectStation("UTAM")
      controller.applyCustomMetar(
        rawMetar = "METAR UTAM 061000Z 26024G34KT 0400 R35L/0350 +SN BKN004 02/M04 Q1004 R35L/791222",
        rawTaf = "TAF UTAM 060900Z 0612/0712 26014KT 6000 SCT020 TEMPO 0614/0618 26026G36KT 0900 +TSRA BKN006CB",
      )

      val perf = com.example.domain.AviationPerformanceCalculator.calculate(utam, controller.state.weather)
      assertEquals(750, perf.calculatedCloudBaseMeters)

      val alert = com.example.domain.RunwayBrakingAnalyzer.evaluateDispatcherAlert(
        weather = controller.state.weather,
        primaryRunwayDesignator = "35L",
        alertConfig = controller.state.alertConfig,
        language = com.example.model.AppLanguage.TK,
      )
      assertTrue(alert.isAlert)
      assertTrue(alert.snowtamBrakingAlert)
      assertTrue(alert.rvrMinimumAlert)

      val rows = DesktopDialogs.buildTableRows(
        station = utam,
        weather = controller.state.weather,
        windUnit = WindSpeedUnit.KT,
        pressureUnit = PressureUnit.HPA,
        cloudAltitudeUnit = com.example.model.CloudAltitudeUnit.METERS,
        visibilityUnit = com.example.model.VisibilityUnit.METERS,
        language = com.example.model.AppLanguage.TK,
        selectedRunwayIndex = 0,
        alertConfig = controller.state.alertConfig,
      )
      assertEquals(8, rows.size)
      assertTrue(rows[1][2].contains("⚠") || rows[2][2].contains("⚠"))
      assertTrue(rows[7][0].contains("SNOWTAM"))

      val decodedTaf = com.example.domain.TafParser.parse(
        rawTafInput = controller.state.weather.rawTaf,
        alertConfig = controller.state.alertConfig,
        language = com.example.model.AppLanguage.TK,
      )
      val timeline = com.example.domain.TafParser.buildVisualTimeline(
        decodedTaf = decodedTaf,
        alertConfig = controller.state.alertConfig,
      )
      assertTrue(timeline.slots.size >= 2)

      val comparePanel = MultiAirportComparisonPanel(
        onBackToBoard = {},
        onOpenStationOnBoard = {},
        onRefreshAirports = {},
        onFetchSingleAirport = {},
      )
      comparePanel.applyState(controller.state)
      assertEquals(11, comparePanel.tableRowCount())
      assertTrue(comparePanel.currentComparedIcaos().contains("UTAM"))
      comparePanel.setSize(1000, 620)
      comparePanel.doLayout()
      val img = java.awt.image.BufferedImage(1000, 620, java.awt.image.BufferedImage.TYPE_INT_ARGB)
      val g2 = img.createGraphics()
      try {
        comparePanel.paint(g2)
      } finally {
        g2.dispose()
      }
    } finally {
      controller.shutdown()
    }
  }

  @Test
  fun `desktop controller parses station NOTAMs paints cards and resolves voice commands`() {
    val controller = DesktopController(autoFetch = false)
    try {
      controller.setAppLanguage(com.example.model.AppLanguage.EN)
      controller.selectStation("UTAA")

      // Voice command parsing with NATO phonetic switches station and returns OPEN_NOTAMS
      val voiceCmd = controller.executeVoiceAerodromeCommand("open notams Uniform Tango Alpha Mike")
      assertEquals(com.example.domain.VoiceAerodromeAction.OPEN_NOTAMS, voiceCmd.action)
      assertEquals("UTAM", voiceCmd.resolvedIcao)
      assertEquals("UTAM", controller.state.station.icao)

      // Apply custom NOTAM bulletin filtering strictly to selected station UTAM
      controller.applyCustomNotamFeed(
        """
          (A0412/26 NOTAMN
          Q) UTAA/QMRLC/IV/NBO/A/000/999/
          A) UTAM B) 2612070600 C) 2612071800
          E) RWY 35L CLSD DUE MAINT)

          (B0999/26 NOTAMN
          A) OMDB B) 2612070600 C) 2612071800
          E) TWY K CLSD)
        """.trimIndent(),
      )
      assertEquals(1, controller.state.notamNotices.size)
      assertEquals("A0412/26", controller.state.notamNotices.first().id)
      assertEquals(com.example.model.NotamSeverity.CRITICAL, controller.state.notamNotices.first().severity)

      // Verify NotamDesktopSection binds and paints cleanly onto Graphics2D
      val notamPanel = NotamDesktopSection(onRefresh = {}, onApplyRawFeed = {})
      notamPanel.applyState(controller.state)
      notamPanel.setSize(960, 210)
      notamPanel.doLayout()
      val img = java.awt.image.BufferedImage(960, 210, java.awt.image.BufferedImage.TYPE_INT_ARGB)
      val g2 = img.createGraphics()
      try {
        notamPanel.paint(g2)
      } finally {
        g2.dispose()
      }
    } finally {
      controller.shutdown()
    }
  }
}
