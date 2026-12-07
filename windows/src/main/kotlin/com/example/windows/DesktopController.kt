package com.example.windows

import com.example.data.AirportCatalog
import com.example.data.AirportRunwaysSerializer
import com.example.data.AirportRunwaysStorage
import com.example.data.AutoRefreshInterval
import com.example.data.AviationWeatherRepository
import com.example.data.CustomMeteoServerClient
import com.example.data.DataSourceMode
import com.example.data.FavoriteAirportsStorage
import com.example.data.FavoriteRunwaysSerializer
import com.example.data.FavoriteRunwaysStorage
import com.example.data.InMemoryAirportRunwaysStorage
import com.example.data.InMemoryFavoriteRunwaysStorage
import com.example.data.InMemoryFavoriteStorage
import com.example.data.InMemoryServerConfigStorage
import com.example.data.InMemoryUnitPreferencesStorage
import com.example.data.InMemoryWeatherAlertStorage
import com.example.data.InMemoryWeatherCacheRepository
import com.example.data.InMemoryWeatherHistoryStorage
import com.example.data.InMemoryWeatherPresetStorage
import com.example.data.InMemoryWindHistoryStorage
import com.example.data.InMemoryRecentSearchesStorage
import com.example.data.RecentSearchSerializer
import com.example.data.RecentSearchesStorage
import com.example.data.ServerConfig
import com.example.data.ServerConfigStorage
import com.example.data.UnitPreferences
import com.example.data.UnitPreferencesStorage
import com.example.data.WeatherAlertStorage
import com.example.data.WeatherCacheRepository
import com.example.data.WeatherHistoryStorage
import com.example.data.WeatherPresetStorage
import com.example.data.WindHistoryStorage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.TimeZone
import com.example.domain.AviationBriefingSynthesizer
import com.example.domain.AviationWeatherParser
import com.example.domain.LocalizationManager
import com.example.domain.UnitConverter
import com.example.domain.WeatherChangeDetector
import com.example.domain.WeatherHistoryAnalyzer
import com.example.domain.WindTrendAnalyzer
import com.example.model.AirportStation
import com.example.model.AppLanguage
import com.example.model.CloudAltitudeUnit
import com.example.model.CockpitThemeMode
import com.example.model.DecodedWeather
import com.example.model.FavoriteRunway
import com.example.model.FavoriteWeatherSnapshot
import com.example.model.LogEntry
import com.example.model.PressureUnit
import com.example.model.QnhTrendSummary
import com.example.model.RunwayCalculation
import com.example.model.RunwayPair
import com.example.model.SavedWeatherPreset
import com.example.model.ShiftLogEntry
import com.example.model.SigmetAlert
import com.example.model.UnitSystem
import com.example.model.VisibilityUnit
import com.example.model.WeatherAlertConfig
import com.example.model.WeatherAlertSeverity
import com.example.model.WeatherChangeAlert
import com.example.model.WeatherHistoryEntry
import com.example.model.WindHistoryEntry
import com.example.model.WindSpeedUnit
import com.example.model.WindTrendSummary
import com.example.network.NetworkProxyHelper
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import javax.swing.SwingUtilities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

data class DesktopUiState(
  val station: AirportStation,
  val selectedRunwayPairIndex: Int,
  val weather: DecodedWeather,
  val primaryRunwayCalc: RunwayCalculation,
  val reciprocalRunwayCalc: RunwayCalculation,
  val isNightMode: Boolean = false,
  val themeMode: CockpitThemeMode = if (isNightMode) CockpitThemeMode.NIGHT_RED else CockpitThemeMode.DAY,
  val preferredNightTheme: CockpitThemeMode = CockpitThemeMode.NIGHT_RED,
  val appLanguage: AppLanguage = AppLanguage.RU,
  val windUnit: WindSpeedUnit = WindSpeedUnit.KT,
  val pressureUnit: PressureUnit = PressureUnit.HPA,
  val cloudAltitudeUnit: CloudAltitudeUnit = CloudAltitudeUnit.METERS,
  val visibilityUnit: VisibilityUnit = VisibilityUnit.METERS,
  val autoRefreshEnabled: Boolean = true,
  val autoRefreshIntervalMinutes: Int = AutoRefreshInterval.ONE_MIN.minutes,
  val autoRefreshIntervalSeconds: Int = AutoRefreshInterval.ONE_MIN.seconds,
  val nextAutoRefreshEpochMs: Long? = null,
  val lastAutoRefreshUtc: String? = null,
  val favoriteIcaos: List<String> = emptyList(),
  val favoriteRunways: List<FavoriteRunway> = emptyList(),
  val recentSearches: List<String> = emptyList(),
  val savedPresets: List<SavedWeatherPreset> = emptyList(),
  val serverConfig: ServerConfig = ServerConfig(),
  val alertConfig: WeatherAlertConfig = WeatherAlertConfig(),
  val weatherAlerts: List<WeatherChangeAlert> = emptyList(),
  val latestWeatherAlert: WeatherChangeAlert? = null,
  val activeSigmets: List<SigmetAlert> = emptyList(),
  val isLoadingSigmets: Boolean = false,
  val notamNotices: List<com.example.model.NotamNotice> = emptyList(),
  val isLoadingNotams: Boolean = false,
  val notamStatusMessage: String? = null,
  val windTrend: WindTrendSummary = WindTrendAnalyzer.analyze("UTAM", emptyList()),
  val weatherHistory24h: List<WeatherHistoryEntry> = emptyList(),
  val weatherHistoryByIcaoMap: Map<String, List<WeatherHistoryEntry>> = emptyMap(),
  val selectedD3TrendIcao: String = "UTAA",
  val qnhTrend24h: QnhTrendSummary = WeatherHistoryAnalyzer.buildQnhTrend("UTAM", emptyList()),
  val isLoadingHistory: Boolean = false,
  val loadingHistoryIcao: String? = null,
  val historyStatusMessage: String? = null,
  val detectedLocationSummary: String? = null,
  val isCheckingFavorites: Boolean = false,
  val isLoading: Boolean = false,
  val isOfflineCachedWeather: Boolean = false,
  val metarFetchSeq: Long = 0L,
  val isRefreshingMap: Boolean = false,
  val isRouteLoading: Boolean = false,
  val aiSummaryText: String? = null,
  val isAiSummaryLoading: Boolean = false,
  val loadingMapIcao: String? = null,
  val mapStations: List<AirportStation> = AirportCatalog.presets,
  val mapWeatherByIcao: Map<String, DecodedWeather> = emptyMap(),
  val statusBanner: String? = null,
  val liveLocalClock: String = "--:--Z",
  val logs: List<LogEntry> = emptyList(),
  val shiftLogs: List<ShiftLogEntry> = emptyList(),
) {
  val activeRunwayPair: RunwayPair
    get() = station.runways.getOrElse(selectedRunwayPairIndex) { station.runways.first() }

  val isCurrentStationFavorite: Boolean
    get() = station.icao in favoriteIcaos

  val currentSetupId: String
    get() = SavedWeatherPreset.buildId(station.icao, selectedRunwayPairIndex, windUnit, pressureUnit)

  val isCurrentSetupSaved: Boolean
    get() = savedPresets.any { it.id == currentSetupId }

  val unreadAlertCount: Int
    get() = weatherAlerts.count { !it.isRead }

  val palette: DesktopPalette
    get() = desktopPaletteFor(themeMode)

  fun resolvedAutoRefreshInterval(): AutoRefreshInterval =
    AutoRefreshInterval.resolve(autoRefreshIntervalSeconds, autoRefreshIntervalMinutes)
}

class DesktopController(
  private val favoriteStorage: FavoriteAirportsStorage = InMemoryFavoriteStorage(),
  private val serverConfigStorage: ServerConfigStorage = InMemoryServerConfigStorage(),
  private val presetStorage: WeatherPresetStorage = InMemoryWeatherPresetStorage(),
  private val alertStorage: WeatherAlertStorage = InMemoryWeatherAlertStorage(),
  private val windHistoryStorage: WindHistoryStorage = InMemoryWindHistoryStorage(),
  private val weatherNotifier: DesktopWeatherNotifier = NoOpDesktopWeatherNotifier,
  private val autoFetch: Boolean = true,
  private val unitPreferencesStorage: UnitPreferencesStorage = InMemoryUnitPreferencesStorage(),
  private val weatherHistoryStorage: WeatherHistoryStorage = InMemoryWeatherHistoryStorage(),
  private val recentSearchesStorage: RecentSearchesStorage = InMemoryRecentSearchesStorage(),
  private val weatherCacheRepository: WeatherCacheRepository = InMemoryWeatherCacheRepository(),
  private val airportRunwaysStorage: AirportRunwaysStorage = InMemoryAirportRunwaysStorage(),
  private val favoriteRunwaysStorage: FavoriteRunwaysStorage = InMemoryFavoriteRunwaysStorage(),
) {
  private val repository = AviationWeatherRepository()
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val scheduler = Executors.newSingleThreadScheduledExecutor { r ->
    Thread(r, "MeteotabloClock").apply { isDaemon = true }
  }
  private val listeners = CopyOnWriteArrayList<(DesktopUiState) -> Unit>()
  private val weatherSnapshots: MutableMap<String, FavoriteWeatherSnapshot> =
    alertStorage.loadSnapshots().toMutableMap()
  private val windHistoryByIcao: MutableMap<String, List<WindHistoryEntry>> =
    windHistoryStorage.loadAll().toMutableMap()
  private val weatherHistoryByIcao: MutableMap<String, List<WeatherHistoryEntry>> =
    weatherHistoryStorage.loadAll().toMutableMap()
  private val customRunwaysByIcao: MutableMap<String, List<RunwayPair>> =
    airportRunwaysStorage.loadAll().toMutableMap()
  private val resolvedStationsByIcao: MutableMap<String, AirportStation> =
    AirportCatalog.presets.associateBy { it.icao }.toMutableMap()
  private val stationLockSeq = AtomicLong(0L)
  @Volatile
  private var activeFetchJob: Job? = null
  @Volatile
  private var activeCoordFetchJob: Job? = null
  @Volatile
  private var notamFetchJob: Job? = null
  private var autoRefreshFuture: ScheduledFuture<*>? = null

  @Volatile
  var state: DesktopUiState
    private set

  init {
    val initialFavorites = favoriteStorage.loadFavorites()
    val initialFavoriteRunways = favoriteRunwaysStorage.loadFavoriteRunways()
    val initialRecentSearches = RecentSearchSerializer.normalizeIcaos(recentSearchesStorage.loadRecentSearches())
    val initialUnitPrefs = unitPreferencesStorage.loadPreferences()
    val initialLang = initialUnitPrefs.appLanguage

    val defaultStation = withCustomRunways(AirportCatalog.findOrDefault("UTAM"))
    resolvedStationsByIcao[defaultStation.icao] = defaultStation
    val initialWeather = repository.createEmptyWeather(
      station = defaultStation,
      sourceLabel = if (autoFetch) {
        LocalizationManager.pick(initialLang, "загрузка с сервера...", "fetching from server...", "serwerden ýüklenýär...")
      } else {
        LocalizationManager.pick(initialLang, "ожидание обновления", "awaiting update", "täzelenmä garaşylýar")
      },
      language = initialLang,
    )
    val pair = defaultStation.runways.first()
    val (pCalc, rCalc) = computeRunwayCalcs(pair, initialWeather)
    val initialHistory24h = currentHistory24hFor(defaultStation.icao)
    val initialAllHist = snapshotAllHistory24h()
    val initialD3Icao = initialFavorites.firstOrNull() ?: defaultStation.icao

    val initialRefreshInterval = initialUnitPrefs.resolvedAutoRefreshInterval()
    state = DesktopUiState(
      station = defaultStation,
      selectedRunwayPairIndex = 0,
      weather = initialWeather,
      primaryRunwayCalc = pCalc,
      reciprocalRunwayCalc = rCalc,
      isNightMode = initialUnitPrefs.resolvedThemeMode().isNight,
      themeMode = initialUnitPrefs.resolvedThemeMode(),
      preferredNightTheme = initialUnitPrefs.preferredNightTheme,
      appLanguage = initialUnitPrefs.appLanguage,
      windUnit = initialUnitPrefs.windUnit,
      pressureUnit = initialUnitPrefs.pressureUnit,
      cloudAltitudeUnit = initialUnitPrefs.cloudAltitudeUnit,
      visibilityUnit = initialUnitPrefs.visibilityUnit,
      autoRefreshEnabled = initialUnitPrefs.autoRefreshEnabled,
      autoRefreshIntervalMinutes = initialRefreshInterval.minutes,
      autoRefreshIntervalSeconds = initialRefreshInterval.seconds,
      favoriteIcaos = initialFavorites,
      favoriteRunways = initialFavoriteRunways,
      recentSearches = initialRecentSearches,
      savedPresets = presetStorage.loadPresets(),
      serverConfig = serverConfigStorage.loadConfig().also { NetworkProxyHelper.updateActiveConfig(it) },
      alertConfig = alertStorage.loadConfig(),
      weatherAlerts = alertStorage.loadAlerts(),
      windTrend = currentTrendFor(defaultStation.icao),
      weatherHistory24h = initialHistory24h,
      weatherHistoryByIcaoMap = initialAllHist,
      selectedD3TrendIcao = initialD3Icao,
      qnhTrend24h = WeatherHistoryAnalyzer.buildQnhTrend(defaultStation.icao, initialHistory24h),
      mapStations = buildMapStationList(defaultStation, initialFavorites),
      liveLocalClock = initialWeather.receivedTimeLocal,
      logs = listOf(
        LogEntry(
          timestamp = initialWeather.receivedTimeLocal,
          level = "INFO",
          message = "Инициализация станции ${defaultStation.icao} (Windows Desktop)",
        ),
      ),
    )

    scheduler.scheduleAtFixedRate(
      {
        val nowUtc = AviationWeatherParser.currentUtcTimeString()
        updateState { it.copy(liveLocalClock = nowUtc) }
      },
      15,
      15,
      TimeUnit.SECONDS,
    )

    preloadCachedWeather()

    rescheduleAutoRefreshLoop()

    if (autoFetch) {
      fetchLiveForStation(defaultStation)
    }
  }

  private fun preloadCachedWeather() {
    scope.launch {
      val cachedMap = runCatching { weatherCacheRepository.getAllCachedWeather() }.getOrDefault(emptyMap())
      if (cachedMap.isEmpty()) return@launch
      val curLang = state.appLanguage
      val decodedByIcao = cachedMap.mapValues { (_, record) ->
        val canonical = canonicalizeStation(record.station)
        resolvedStationsByIcao.putIfAbsent(canonical.icao, canonical)
        val cachedLabel = if (record.sourceLabel.contains("кэш", ignoreCase = true) ||
          record.sourceLabel.contains("cache", ignoreCase = true) ||
          record.sourceLabel.contains("keş", ignoreCase = true)
        ) {
          record.sourceLabel
        } else {
          LocalizationManager.pick(
            curLang,
            "кэш (${record.sourceLabel})",
            "cache (${record.sourceLabel})",
            "keş (${record.sourceLabel})",
          )
        }
        AviationWeatherParser.parse(
          rawMetarInput = record.rawMetar,
          rawTafInput = record.rawTaf,
          station = canonical,
          sourceLabel = cachedLabel,
          language = curLang,
        )
      }
      updateState { cur ->
        val mergedMap = decodedByIcao + cur.mapWeatherByIcao
        val isPlaceholder = cur.weather.observationTimeUtc == "--:--Z" ||
          cur.weather.rawMetar.contains("--:--Z") ||
          cur.weather.rawMetar.contains("нет данных", ignoreCase = true) ||
          cur.weather.rawMetar.isBlank()
        val cachedCur = decodedByIcao[cur.station.icao]
        if (isPlaceholder && cachedCur != null) {
          val resolved = canonicalizeStation(resolvedStationsByIcao[cur.station.icao] ?: cur.station)
          val (pCalc, rCalc) = computeRunwayCalcs(resolved.runways.getOrElse(cur.selectedRunwayPairIndex) { resolved.runways.first() }, cachedCur)
          cur.copy(
            station = resolved,
            weather = cachedCur,
            primaryRunwayCalc = pCalc,
            reciprocalRunwayCalc = rCalc,
            isOfflineCachedWeather = true,
            mapWeatherByIcao = mergedMap,
          )
        } else {
          cur.copy(mapWeatherByIcao = mergedMap)
        }
      }
    }
  }

  private fun rescheduleAutoRefreshLoop() {
    autoRefreshFuture?.cancel(false)
    autoRefreshFuture = null
    if (!state.autoRefreshEnabled) {
      updateState { it.copy(nextAutoRefreshEpochMs = null) }
      return
    }
    val resolvedInterval = state.resolvedAutoRefreshInterval()
    val intervalMs = resolvedInterval.millis
    updateState { it.copy(nextAutoRefreshEpochMs = System.currentTimeMillis() + intervalMs) }
    if (!autoFetch) return
    val intervalSec = resolvedInterval.seconds.toLong()
    autoRefreshFuture = scheduler.scheduleAtFixedRate(
      {
        if (state.autoRefreshEnabled) {
          val nextMs = System.currentTimeMillis() + intervalMs
          updateState { it.copy(nextAutoRefreshEpochMs = nextMs) }
          fetchLiveForStation(state.station)
          if (state.alertConfig.enabled &&
            (state.favoriteIcaos.isNotEmpty() || state.alertConfig.resolvedVfrMonitoredIcaos(state.favoriteIcaos).isNotEmpty())
          ) {
            checkFavoritesWeatherNow()
          }
        }
      },
      intervalSec,
      intervalSec,
      TimeUnit.SECONDS,
    )
  }

  fun addListener(listener: (DesktopUiState) -> Unit) {
    listeners.add(listener)
    listener(state)
  }

  fun removeListener(listener: (DesktopUiState) -> Unit) {
    listeners.remove(listener)
  }

  fun shutdown() {
    autoRefreshFuture?.cancel(true)
    scheduler.shutdownNow()
    weatherNotifier.dispose()
  }

  private fun persistUnitPreferences(
    windUnit: WindSpeedUnit,
    pressureUnit: PressureUnit,
    autoRefreshEnabled: Boolean,
    autoRefreshIntervalMinutes: Int,
    isNightMode: Boolean,
    cloudAltitudeUnit: CloudAltitudeUnit,
    visibilityUnit: VisibilityUnit,
    themeMode: CockpitThemeMode = state.themeMode,
    preferredNightTheme: CockpitThemeMode = state.preferredNightTheme,
    appLanguage: AppLanguage = state.appLanguage,
    autoRefreshIntervalSeconds: Int = state.autoRefreshIntervalSeconds,
  ) {
    val resolvedInterval = AutoRefreshInterval.resolve(autoRefreshIntervalSeconds, autoRefreshIntervalMinutes)
    unitPreferencesStorage.savePreferences(
      UnitPreferences(
        windUnit = windUnit,
        pressureUnit = pressureUnit,
        autoRefreshEnabled = autoRefreshEnabled,
        autoRefreshIntervalMinutes = resolvedInterval.minutes,
        isNightMode = themeMode.isNight,
        cloudAltitudeUnit = cloudAltitudeUnit,
        visibilityUnit = visibilityUnit,
        themeMode = themeMode,
        preferredNightTheme = preferredNightTheme,
        appLanguage = appLanguage,
        autoRefreshIntervalSeconds = resolvedInterval.seconds,
      ),
    )
  }

  fun toggleNightMode() {
    setNightMode(!state.isNightMode)
  }

  fun setNightMode(nightMode: Boolean) {
    val targetTheme = if (nightMode) {
      if (state.preferredNightTheme.isNight) state.preferredNightTheme else CockpitThemeMode.NIGHT_RED
    } else {
      CockpitThemeMode.DAY
    }
    setThemeMode(targetTheme)
  }

  fun cycleThemeMode() {
    val next = when (state.themeMode) {
      CockpitThemeMode.DAY -> CockpitThemeMode.NIGHT_DARK_BLUE
      CockpitThemeMode.NIGHT_DARK_BLUE -> CockpitThemeMode.NIGHT_RED
      CockpitThemeMode.NIGHT_RED -> CockpitThemeMode.DAY
    }
    setThemeMode(next)
  }

  fun setThemeMode(mode: CockpitThemeMode) {
    updateState { cur ->
      if (cur.themeMode == mode) return@updateState cur
      val nextPreferredNight = if (mode.isNight) mode else cur.preferredNightTheme
      persistUnitPreferences(
        cur.windUnit,
        cur.pressureUnit,
        cur.autoRefreshEnabled,
        cur.autoRefreshIntervalMinutes,
        mode.isNight,
        cur.cloudAltitudeUnit,
        cur.visibilityUnit,
        mode,
        nextPreferredNight,
        cur.appLanguage,
      )
      cur.copy(
        isNightMode = mode.isNight,
        themeMode = mode,
        preferredNightTheme = nextPreferredNight,
        logs = appendLog(
          cur.logs,
          "UI",
          LocalizationManager.pick(
            cur.appLanguage,
            "Тема: ${mode.localizedLabel(cur.appLanguage)}",
            "Theme: ${mode.localizedLabel(cur.appLanguage)}",
            "Tema: ${mode.localizedLabel(cur.appLanguage)}",
          ),
          cur.station,
        ),
      )
    }
  }

  fun setAppLanguage(language: AppLanguage) {
    updateState { cur ->
      if (cur.appLanguage == language) return@updateState cur
      persistUnitPreferences(
        cur.windUnit,
        cur.pressureUnit,
        cur.autoRefreshEnabled,
        cur.autoRefreshIntervalMinutes,
        cur.isNightMode,
        cur.cloudAltitudeUnit,
        cur.visibilityUnit,
        cur.themeMode,
        cur.preferredNightTheme,
        language,
      )
      val curWx = cur.weather
      val isPlaceholder = curWx.observationTimeUtc == "--:--Z" ||
        curWx.rawMetar.contains("--:--Z") ||
        curWx.rawMetar.isBlank()
      val reparsedWx = if (isPlaceholder) {
        repository.createEmptyWeather(
          station = cur.station,
          sourceLabel = if (autoFetch) {
            LocalizationManager.pick(language, "загрузка с сервера...", "fetching from server...", "serwerden ýüklenýär...")
          } else {
            LocalizationManager.pick(language, "ожидание обновления", "awaiting update", "täzelenmä garaşylýar")
          },
          language = language,
        )
      } else {
        AviationWeatherParser.parse(
          rawMetarInput = curWx.rawMetar,
          rawTafInput = curWx.rawTaf,
          station = cur.station,
          sourceLabel = curWx.sourceLabel,
          language = language,
        )
      }
      val reparsedMap = cur.mapWeatherByIcao.mapValues { (icao, wx) ->
        if (wx.observationTimeUtc == "--:--Z" || wx.rawMetar.isBlank()) {
          wx
        } else {
          val st = resolvedStationsByIcao[icao] ?: AirportCatalog.findOrDefault(icao)
          AviationWeatherParser.parse(
            rawMetarInput = wx.rawMetar,
            rawTafInput = wx.rawTaf,
            station = st,
            sourceLabel = wx.sourceLabel,
            language = language,
          )
        }
      }
      val (pCalc, rCalc) = computeRunwayCalcs(cur.activeRunwayPair, reparsedWx)
      cur.copy(
        appLanguage = language,
        weather = reparsedWx,
        primaryRunwayCalc = pCalc,
        reciprocalRunwayCalc = rCalc,
        mapWeatherByIcao = reparsedMap,
        logs = appendLog(cur.logs, "UI", "Язык / Language / Dil: ${language.label}", cur.station),
      )
    }
  }

  fun cycleAppLanguage() {
    setAppLanguage(state.appLanguage.next())
  }

  fun toggleWindUnit() {
    updateState { cur ->
      val next = UnitConverter.cycleWindUnit(cur.windUnit)
      persistUnitPreferences(
        next,
        cur.pressureUnit,
        cur.autoRefreshEnabled,
        cur.autoRefreshIntervalMinutes,
        cur.isNightMode,
        cur.cloudAltitudeUnit,
        cur.visibilityUnit,
      )
      cur.copy(
        windUnit = next,
        logs = appendLog(cur.logs, "UI", "Единицы ветра: ${next.label}", cur.station),
      )
    }
  }

  fun setWindUnit(unit: WindSpeedUnit) {
    updateState { cur ->
      if (cur.windUnit == unit) return@updateState cur
      persistUnitPreferences(
        unit,
        cur.pressureUnit,
        cur.autoRefreshEnabled,
        cur.autoRefreshIntervalMinutes,
        cur.isNightMode,
        cur.cloudAltitudeUnit,
        cur.visibilityUnit,
      )
      cur.copy(
        windUnit = unit,
        logs = appendLog(cur.logs, "UI", "Единицы ветра: ${unit.label}", cur.station),
      )
    }
  }

  fun togglePressureUnit() {
    updateState { cur ->
      val next = UnitConverter.cyclePressureUnit(cur.pressureUnit)
      persistUnitPreferences(
        cur.windUnit,
        next,
        cur.autoRefreshEnabled,
        cur.autoRefreshIntervalMinutes,
        cur.isNightMode,
        cur.cloudAltitudeUnit,
        cur.visibilityUnit,
      )
      cur.copy(
        pressureUnit = next,
        logs = appendLog(cur.logs, "UI", "Единицы давления: ${next.label}", cur.station),
      )
    }
  }

  fun setPressureUnit(unit: PressureUnit) {
    updateState { cur ->
      if (cur.pressureUnit == unit) return@updateState cur
      persistUnitPreferences(
        cur.windUnit,
        unit,
        cur.autoRefreshEnabled,
        cur.autoRefreshIntervalMinutes,
        cur.isNightMode,
        cur.cloudAltitudeUnit,
        cur.visibilityUnit,
      )
      cur.copy(
        pressureUnit = unit,
        logs = appendLog(cur.logs, "UI", "Единицы давления: ${unit.label}", cur.station),
      )
    }
  }

  fun toggleCloudAltitudeUnit() {
    updateState { cur ->
      val next = UnitConverter.cycleCloudAltitudeUnit(cur.cloudAltitudeUnit)
      persistUnitPreferences(
        cur.windUnit,
        cur.pressureUnit,
        cur.autoRefreshEnabled,
        cur.autoRefreshIntervalMinutes,
        cur.isNightMode,
        next,
        cur.visibilityUnit,
      )
      cur.copy(
        cloudAltitudeUnit = next,
        logs = appendLog(cur.logs, "UI", "Высота облаков: ${next.label}", cur.station),
      )
    }
  }

  fun setCloudAltitudeUnit(unit: CloudAltitudeUnit) {
    updateState { cur ->
      if (cur.cloudAltitudeUnit == unit) return@updateState cur
      persistUnitPreferences(
        cur.windUnit,
        cur.pressureUnit,
        cur.autoRefreshEnabled,
        cur.autoRefreshIntervalMinutes,
        cur.isNightMode,
        unit,
        cur.visibilityUnit,
      )
      cur.copy(
        cloudAltitudeUnit = unit,
        logs = appendLog(cur.logs, "UI", "Высота облаков: ${unit.label}", cur.station),
      )
    }
  }

  fun toggleVisibilityUnit() {
    updateState { cur ->
      val next = UnitConverter.cycleVisibilityUnit(cur.visibilityUnit)
      persistUnitPreferences(
        cur.windUnit,
        cur.pressureUnit,
        cur.autoRefreshEnabled,
        cur.autoRefreshIntervalMinutes,
        cur.isNightMode,
        cur.cloudAltitudeUnit,
        next,
      )
      cur.copy(
        visibilityUnit = next,
        logs = appendLog(cur.logs, "UI", "Единицы видимости: ${next.label}", cur.station),
      )
    }
  }

  fun setVisibilityUnit(unit: VisibilityUnit) {
    updateState { cur ->
      if (cur.visibilityUnit == unit) return@updateState cur
      persistUnitPreferences(
        cur.windUnit,
        cur.pressureUnit,
        cur.autoRefreshEnabled,
        cur.autoRefreshIntervalMinutes,
        cur.isNightMode,
        cur.cloudAltitudeUnit,
        unit,
      )
      cur.copy(
        visibilityUnit = unit,
        logs = appendLog(cur.logs, "UI", "Единицы видимости: ${unit.label}", cur.station),
      )
    }
  }

  fun applyUnitSystem(system: UnitSystem) {
    updateState { cur ->
      if (cur.windUnit == system.windUnit &&
        cur.pressureUnit == system.pressureUnit &&
        cur.cloudAltitudeUnit == system.cloudAltitudeUnit &&
        cur.visibilityUnit == system.visibilityUnit
      ) {
        return@updateState cur
      }
      persistUnitPreferences(
        system.windUnit,
        system.pressureUnit,
        cur.autoRefreshEnabled,
        cur.autoRefreshIntervalMinutes,
        cur.isNightMode,
        system.cloudAltitudeUnit,
        system.visibilityUnit,
      )
      cur.copy(
        windUnit = system.windUnit,
        pressureUnit = system.pressureUnit,
        cloudAltitudeUnit = system.cloudAltitudeUnit,
        visibilityUnit = system.visibilityUnit,
        logs = appendLog(cur.logs, "UI", "Система единиц: ${system.displayName}", cur.station),
      )
    }
  }

  fun setAutoRefreshEnabled(enabled: Boolean) {
    updateState { cur ->
      if (cur.autoRefreshEnabled == enabled) return@updateState cur
      val interval = cur.resolvedAutoRefreshInterval()
      persistUnitPreferences(
        windUnit = cur.windUnit,
        pressureUnit = cur.pressureUnit,
        autoRefreshEnabled = enabled,
        autoRefreshIntervalMinutes = interval.minutes,
        isNightMode = cur.isNightMode,
        cloudAltitudeUnit = cur.cloudAltitudeUnit,
        visibilityUnit = cur.visibilityUnit,
        themeMode = cur.themeMode,
        preferredNightTheme = cur.preferredNightTheme,
        appLanguage = cur.appLanguage,
        autoRefreshIntervalSeconds = interval.seconds,
      )
      val intervalLabel = interval.localizedDescriptionLabel(cur.appLanguage)
      val msg = if (enabled) {
        "Автообновление включено ($intervalLabel)"
      } else {
        "Автообновление отключено"
      }
      cur.copy(
        autoRefreshEnabled = enabled,
        logs = appendLog(cur.logs, "NET", msg, cur.station),
      )
    }
    rescheduleAutoRefreshLoop()
  }

  fun setAutoRefreshInterval(interval: AutoRefreshInterval) {
    setAutoRefreshInterval(interval.stateCode)
  }

  fun setAutoRefreshInterval(minutes: Int) {
    val interval = AutoRefreshInterval.fromMinutes(minutes)
    updateState { cur ->
      if (cur.autoRefreshIntervalMinutes == interval.minutes &&
        cur.autoRefreshIntervalSeconds == interval.seconds
      ) {
        return@updateState cur
      }
      persistUnitPreferences(
        windUnit = cur.windUnit,
        pressureUnit = cur.pressureUnit,
        autoRefreshEnabled = cur.autoRefreshEnabled,
        autoRefreshIntervalMinutes = interval.minutes,
        isNightMode = cur.isNightMode,
        cloudAltitudeUnit = cur.cloudAltitudeUnit,
        visibilityUnit = cur.visibilityUnit,
        themeMode = cur.themeMode,
        preferredNightTheme = cur.preferredNightTheme,
        appLanguage = cur.appLanguage,
        autoRefreshIntervalSeconds = interval.seconds,
      )
      cur.copy(
        autoRefreshIntervalMinutes = interval.minutes,
        autoRefreshIntervalSeconds = interval.seconds,
        logs = appendLog(cur.logs, "NET", "Интервал автообновления: ${interval.localizedDescriptionLabel(cur.appLanguage)}", cur.station),
      )
    }
    rescheduleAutoRefreshLoop()
  }

  fun selectRunwayPair(index: Int) {
    updateState { cur ->
      val safeIdx = index.coerceIn(0, cur.station.runways.lastIndex)
      val pair = cur.station.runways[safeIdx]
      val (pCalc, rCalc) = computeRunwayCalcs(pair, cur.weather)
      cur.copy(
        selectedRunwayPairIndex = safeIdx,
        primaryRunwayCalc = pCalc,
        reciprocalRunwayCalc = rCalc,
        logs = appendLog(cur.logs, "INFO", "Выбрана ВПП ${pair.primaryDesignator} / ${pair.reciprocalDesignator}", cur.station),
      )
    }
  }

  fun addRunwayPair(
    primaryDesignator: String,
    primaryHeadingDeg: Int,
    reciprocalDesignator: String? = null,
    reciprocalHeadingDeg: Int? = null,
  ) {
    val newPair = AirportRunwaysSerializer.buildRunwayPair(
      primaryDesignatorInput = primaryDesignator,
      primaryMagneticHeadingDeg = primaryHeadingDeg,
      reciprocalDesignatorInput = reciprocalDesignator,
      reciprocalMagneticHeadingDegInput = reciprocalHeadingDeg,
    )
    updateState { cur ->
      val cleanIcao = cur.station.icao.trim().uppercase()
      val updatedRunways = (cur.station.runways + newPair).distinctBy {
        "${it.primaryDesignator}_${it.primaryHeadingDeg}_${it.reciprocalDesignator}"
      }
      synchronized(customRunwaysByIcao) {
        customRunwaysByIcao[cleanIcao] = updatedRunways
      }
      airportRunwaysStorage.saveForAirport(cleanIcao, updatedRunways)
      val updatedStation = cur.station.copy(runways = updatedRunways)
      resolvedStationsByIcao[cleanIcao] = updatedStation
      val newIdx = (updatedRunways.size - 1).coerceAtLeast(0)
      val (pCalc, rCalc) = computeRunwayCalcs(updatedRunways[newIdx], cur.weather)
      cur.copy(
        station = updatedStation,
        selectedRunwayPairIndex = newIdx,
        primaryRunwayCalc = pCalc,
        reciprocalRunwayCalc = rCalc,
        mapStations = buildMapStationList(updatedStation, cur.favoriteIcaos),
        logs = appendLog(
          cur.logs,
          "INFO",
          "Добавлена ВПП ${newPair.primaryDesignator}/${newPair.reciprocalDesignator} (${AirportRunwaysSerializer.formatMagneticHeading(newPair.primaryHeadingDeg)})",
          updatedStation,
        ),
      )
    }
  }

  fun removeRunwayPair(index: Int) {
    updateState { cur ->
      if (cur.station.runways.size <= 1 || index !in cur.station.runways.indices) return@updateState cur
      val cleanIcao = cur.station.icao.trim().uppercase()
      val removed = cur.station.runways[index]
      val updatedRunways = cur.station.runways.filterIndexed { idx, _ -> idx != index }
      synchronized(customRunwaysByIcao) {
        customRunwaysByIcao[cleanIcao] = updatedRunways
      }
      airportRunwaysStorage.saveForAirport(cleanIcao, updatedRunways)
      val updatedStation = cur.station.copy(runways = updatedRunways)
      resolvedStationsByIcao[cleanIcao] = updatedStation
      val nextIdx = cur.selectedRunwayPairIndex.coerceIn(0, updatedRunways.lastIndex)
      val (pCalc, rCalc) = computeRunwayCalcs(updatedRunways[nextIdx], cur.weather)
      cur.copy(
        station = updatedStation,
        selectedRunwayPairIndex = nextIdx,
        primaryRunwayCalc = pCalc,
        reciprocalRunwayCalc = rCalc,
        mapStations = buildMapStationList(updatedStation, cur.favoriteIcaos),
        logs = appendLog(cur.logs, "INFO", "Удалена ВПП ${removed.primaryDesignator}/${removed.reciprocalDesignator}", updatedStation),
      )
    }
  }

  fun resetRunwaysToDefault() {
    updateState { cur ->
      val cleanIcao = cur.station.icao.trim().uppercase()
      synchronized(customRunwaysByIcao) {
        customRunwaysByIcao.remove(cleanIcao)
      }
      airportRunwaysStorage.clearForAirport(cleanIcao)
      val defaultRunways = AirportCatalog.findOrDefault(cleanIcao).runways
      val updatedStation = cur.station.copy(runways = defaultRunways)
      resolvedStationsByIcao[cleanIcao] = updatedStation
      val (pCalc, rCalc) = computeRunwayCalcs(defaultRunways.first(), cur.weather)
      cur.copy(
        station = updatedStation,
        selectedRunwayPairIndex = 0,
        primaryRunwayCalc = pCalc,
        reciprocalRunwayCalc = rCalc,
        mapStations = buildMapStationList(updatedStation, cur.favoriteIcaos),
        logs = appendLog(cur.logs, "INFO", "ВПП для $cleanIcao сброшены к справочнику", updatedStation),
      )
    }
  }

  fun selectStation(icaoInput: String) {
    val clean = icaoInput.trim().uppercase()
    if (clean.length != 4) return
    stationLockSeq.incrementAndGet()
    activeFetchJob?.cancel()
    activeCoordFetchJob?.cancel()
    notamFetchJob?.cancel()
    val station = canonicalizeStation(resolvedStationsByIcao[clean] ?: AirportCatalog.findOrDefault(clean))
    resolvedStationsByIcao[clean] = station
    val cachedWeather = state.mapWeatherByIcao[station.icao]
    val curLang = state.appLanguage
    val emptyWeather = cachedWeather ?: repository.createEmptyWeather(
      station = station,
      sourceLabel = if (autoFetch) {
        LocalizationManager.pick(curLang, "загрузка с сервера...", "fetching from server...", "serwerden ýüklenýär...")
      } else {
        LocalizationManager.pick(curLang, "ожидание обновления", "awaiting update", "täzelenmä garaşylýar")
      },
      language = curLang,
    )
    val pair = station.runways.first()
    val (pCalc, rCalc) = computeRunwayCalcs(pair, emptyWeather)
    val nextHistory = currentHistory24hFor(station.icao)
    updateState { cur ->
      val updatedRecent = RecentSearchSerializer.recordQuery(cur.recentSearches, clean)
      recentSearchesStorage.saveRecentSearches(updatedRecent)
      cur.copy(
        station = station,
        selectedRunwayPairIndex = 0,
        weather = emptyWeather,
        primaryRunwayCalc = pCalc,
        reciprocalRunwayCalc = rCalc,
        recentSearches = updatedRecent,
        windTrend = currentTrendFor(station.icao),
        weatherHistory24h = nextHistory,
        qnhTrend24h = WeatherHistoryAnalyzer.buildQnhTrend(station.icao, nextHistory),
        historyStatusMessage = null,
        notamNotices = emptyList(),
        isLoadingNotams = false,
        notamStatusMessage = null,
        mapStations = buildMapStationList(station, cur.favoriteIcaos),
        liveLocalClock = AviationWeatherParser.currentUtcTimeString(),
        aiSummaryText = null,
        statusBanner = null,
        logs = appendLog(cur.logs, "INFO", "Выбран аэропорт ${station.icao} (${station.name})", station),
      )
    }
    if (autoFetch) {
      fetchLiveForStation(station)
    }
  }

  fun clearRecentSearches() {
    recentSearchesStorage.saveRecentSearches(emptyList())
    updateState { cur ->
      cur.copy(
        recentSearches = emptyList(),
        logs = appendLog(cur.logs, "INFO", "История недавних поисков ICAO очищена", cur.station),
      )
    }
  }

  fun refresh() {
    fetchLiveForStation(state.station)
    rescheduleAutoRefreshLoop()
  }

  fun fetchWeatherByCoordinates(
    latitude: Double,
    longitude: Double,
    locationLabel: String? = null,
  ) {
    if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) {
      updateState { cur ->
        cur.copy(
          statusBanner = LocalizationManager.pick(
            cur.appLanguage,
            "Некорректные координаты (широта -90..90, долгота -180..180)",
            "Invalid coordinates (latitude -90..90, longitude -180..180)",
            "Nädogry koordinatalar (giňlik -90..90, uzynlyk -180..180)",
          ),
          logs = appendLog(cur.logs, "ERR", "Некорректные координаты: $latitude, $longitude", cur.station),
        )
      }
      return
    }
    activeFetchJob?.cancel()
    activeCoordFetchJob?.cancel()
    val coordLockSeq = stationLockSeq.incrementAndGet()
    activeCoordFetchJob = scope.launch {
      val coordText = String.format(Locale.US, "%.4f, %.4f", latitude, longitude)
      val summary = locationLabel?.takeIf { it.isNotBlank() }?.let { "$it ($coordText)" } ?: coordText
      updateState { it.copy(isLoading = true, statusBanner = null, detectedLocationSummary = summary) }
      val result = repository.fetchWeatherByCoordinates(
        latitude = latitude,
        longitude = longitude,
        locationLabel = locationLabel,
        serverConfig = state.serverConfig,
        language = state.appLanguage,
      )
      if (stationLockSeq.get() != coordLockSeq) return@launch
      result.onSuccess { fetched ->
        val resolved = canonicalizeStation(fetched.resolvedStation)
        resolvedStationsByIcao[resolved.icao] = resolved
        runCatching { weatherCacheRepository.saveWeather(resolved, fetched.weather) }
        val nextTrend = recordWindObservation(resolved.icao, fetched.weather)
        val nextHist = recordWeatherHistory(resolved.icao, fetched.weather)
        val allHist = snapshotAllHistory24h()
        updateState { cur ->
          if (stationLockSeq.get() != coordLockSeq) return@updateState cur
          val pair = resolved.runways.first()
          val (pCalc, rCalc) = computeRunwayCalcs(pair, fetched.weather)
          val nowUtc = AviationWeatherParser.currentUtcTimeString()
          var updatedLogs = cur.logs
          fetched.logMessages.forEach { msg ->
            updatedLogs = appendLog(updatedLogs, "GEO", msg, resolved)
          }
          val updatedRecent = if (resolved.icao.length == 4 && resolved.icao.all { it.isLetter() }) {
            RecentSearchSerializer.recordQuery(cur.recentSearches, resolved.icao).also {
              recentSearchesStorage.saveRecentSearches(it)
            }
          } else {
            cur.recentSearches
          }
          cur.copy(
            station = resolved,
            selectedRunwayPairIndex = 0,
            weather = fetched.weather,
            primaryRunwayCalc = pCalc,
            reciprocalRunwayCalc = rCalc,
            recentSearches = updatedRecent,
            windTrend = nextTrend,
            weatherHistory24h = nextHist,
            weatherHistoryByIcaoMap = allHist,
            selectedD3TrendIcao = resolved.icao,
            qnhTrend24h = WeatherHistoryAnalyzer.buildQnhTrend(resolved.icao, nextHist),
            mapStations = buildMapStationList(resolved, cur.favoriteIcaos),
            mapWeatherByIcao = cur.mapWeatherByIcao + (resolved.icao to fetched.weather),
            isLoading = false,
            isOfflineCachedWeather = false,
            metarFetchSeq = cur.metarFetchSeq + 1L,
            statusBanner = null,
            liveLocalClock = nowUtc,
            logs = updatedLogs,
          )
        }
        evaluateFavoriteObservation(resolved, fetched.weather)
        if (stationLockSeq.get() == coordLockSeq) {
          refreshSigmets(targetStation = resolved, force = false)
          refreshNotams(targetStation = resolved, force = false)
        }
      }.onFailure { err ->
        val msg = err.message ?: LocalizationManager.pick(
          state.appLanguage,
          "Ошибка загрузки погоды по координатам",
          "Error loading weather by coordinates",
          "Koordinatalar boýunça howa maglumatyny ýükläp bolmady",
        )
        val fallbackRecord = runCatching { weatherCacheRepository.getCachedWeather(state.station.icao) }.getOrNull()
        updateState { cur ->
          if (stationLockSeq.get() != coordLockSeq) return@updateState cur
          val lang = cur.appLanguage
          if (fallbackRecord != null && fallbackRecord.station.icao.equals(cur.station.icao, ignoreCase = true)) {
            val cachedWeather = AviationWeatherParser.parse(
              rawMetarInput = fallbackRecord.rawMetar,
              rawTafInput = fallbackRecord.rawTaf,
              station = cur.station,
              sourceLabel = LocalizationManager.pick(
                lang,
                "офлайн-кэш (${formatCacheTimestamp(fallbackRecord.cachedAtMillis)})",
                "offline cache (${formatCacheTimestamp(fallbackRecord.cachedAtMillis)})",
                "oflaýn keş (${formatCacheTimestamp(fallbackRecord.cachedAtMillis)})",
              ),
              language = lang,
            )
            val pair = cur.station.runways.getOrElse(cur.selectedRunwayPairIndex) { cur.station.runways.first() }
            val (pCalc, rCalc) = computeRunwayCalcs(pair, cachedWeather)
            cur.copy(
              weather = cachedWeather,
              primaryRunwayCalc = pCalc,
              reciprocalRunwayCalc = rCalc,
              isLoading = false,
              isOfflineCachedWeather = true,
              statusBanner = LocalizationManager.pick(
                lang,
                "Нет связи с сервером — показан последний кэш от ${formatCacheTimestamp(fallbackRecord.cachedAtMillis)}",
                "Server unavailable — showing cached data from ${formatCacheTimestamp(fallbackRecord.cachedAtMillis)}",
                "Serwer bilen aragatnaşyk ýok — ${formatCacheTimestamp(fallbackRecord.cachedAtMillis)} keşi görkezilýär",
              ),
              logs = appendLog(cur.logs, "ERR", msg, cur.station),
            )
          } else {
            cur.copy(
              isLoading = false,
              statusBanner = msg,
              logs = appendLog(cur.logs, "ERR", msg, cur.station),
            )
          }
        }
      }
    }
  }

  fun toggleFavorite(icao: String = state.station.icao) {
    val clean = icao.trim().uppercase()
    if (clean.length != 4) return
    updateState { cur ->
      val updated = if (clean in cur.favoriteIcaos) {
        cur.favoriteIcaos.filterNot { it == clean }
      } else {
        (cur.favoriteIcaos + clean).distinct()
      }
      favoriteStorage.saveFavorites(updated)
      val msg = if (clean in updated) "Добавлено в избранное: $clean" else "Удалено из избранного: $clean"
      cur.copy(
        favoriteIcaos = updated,
        mapStations = buildMapStationList(cur.station, updated),
        logs = appendLog(cur.logs, "INFO", msg, cur.station),
      )
    }
  }

  fun addFavorite(icao: String, selectAfterAdd: Boolean = false) {
    val clean = icao.trim().uppercase()
    if (clean.length != 4 || !clean.all { it.isLetter() }) return
    updateState { cur ->
      val updated = (cur.favoriteIcaos + clean).distinct()
      favoriteStorage.saveFavorites(updated)
      cur.copy(
        favoriteIcaos = updated,
        mapStations = buildMapStationList(cur.station, updated),
        logs = appendLog(cur.logs, "INFO", "Аэропорт $clean сохранён в избранное", cur.station),
      )
    }
    if (selectAfterAdd) {
      selectStation(clean)
    }
  }

  fun removeFavorite(icao: String) {
    val clean = icao.trim().uppercase()
    updateState { cur ->
      val updated = cur.favoriteIcaos.filterNot { it == clean }
      favoriteStorage.saveFavorites(updated)
      cur.copy(
        favoriteIcaos = updated,
        mapStations = buildMapStationList(cur.station, updated),
        logs = appendLog(cur.logs, "INFO", "Удалено из избранного: $clean", cur.station),
      )
    }
  }

  fun addFavoriteRunway(
    icao: String = state.station.icao,
    designator: String,
    headingDeg: Int,
    note: String = "",
    selectAfterAdd: Boolean = false,
  ): Boolean {
    val entry = FavoriteRunwaysSerializer.createNormalized(
      icaoInput = icao,
      designatorInput = designator,
      headingDegInput = headingDeg,
      noteInput = note,
    ) ?: return false
    updateState { cur ->
      val updated = (listOf(entry) + cur.favoriteRunways.filterNot { it.id == entry.id }).distinctBy { it.id }
      favoriteRunwaysStorage.saveFavoriteRunways(updated)
      cur.copy(
        favoriteRunways = updated,
        logs = appendLog(cur.logs, "INFO", "Избранная ВПП сохранена: ${entry.localizedChipLabel(cur.appLanguage)}", cur.station),
      )
    }
    if (selectAfterAdd) {
      selectFavoriteRunway(entry.id)
    }
    return true
  }

  fun updateFavoriteRunway(
    id: String,
    designator: String,
    headingDeg: Int,
    note: String = "",
  ): Boolean {
    val existing = state.favoriteRunways.firstOrNull { it.id == id } ?: return false
    val rebuilt = FavoriteRunwaysSerializer.createNormalized(
      icaoInput = existing.icao,
      designatorInput = designator,
      headingDegInput = headingDeg,
      noteInput = note,
      addedAtMillis = existing.addedAtMillis,
    ) ?: return false
    updateState { cur ->
      val updated = cur.favoriteRunways.map { if (it.id == id) rebuilt else it }.distinctBy { it.id }
      favoriteRunwaysStorage.saveFavoriteRunways(updated)
      cur.copy(
        favoriteRunways = updated,
        logs = appendLog(cur.logs, "INFO", "Обновлена избранная ВПП: ${rebuilt.localizedChipLabel(cur.appLanguage)}", cur.station),
      )
    }
    return true
  }

  fun removeFavoriteRunway(id: String) {
    updateState { cur ->
      val removed = cur.favoriteRunways.firstOrNull { it.id == id } ?: return@updateState cur
      val updated = cur.favoriteRunways.filterNot { it.id == id }
      favoriteRunwaysStorage.saveFavoriteRunways(updated)
      cur.copy(
        favoriteRunways = updated,
        logs = appendLog(cur.logs, "INFO", "Удалена избранная ВПП: ${removed.localizedChipLabel(cur.appLanguage)}", cur.station),
      )
    }
  }

  fun toggleActiveRunwayFavorite() {
    val cur = state
    val pair = cur.activeRunwayPair
    val existing = cur.favoriteRunways.firstOrNull { fav ->
      fav.icao.equals(cur.station.icao, ignoreCase = true) && (
        (fav.designator.equals(pair.primaryDesignator, ignoreCase = true) && fav.normalizedHeading() == pair.primaryHeadingDeg) ||
          (fav.designator.equals(pair.reciprocalDesignator, ignoreCase = true) && fav.normalizedHeading() == pair.reciprocalHeadingDeg)
        )
    }
    if (existing != null) {
      removeFavoriteRunway(existing.id)
    } else {
      addFavoriteRunway(
        icao = cur.station.icao,
        designator = pair.primaryDesignator,
        headingDeg = pair.primaryHeadingDeg,
      )
    }
  }

  fun selectFavoriteRunway(id: String) {
    val cur = state
    val fav = cur.favoriteRunways.firstOrNull { it.id == id } ?: return
    val targetIcao = fav.icao.trim().uppercase()
    var targetStation = canonicalizeStation(resolvedStationsByIcao[targetIcao] ?: AirportCatalog.findOrDefault(targetIcao))
    val normHeading = fav.normalizedHeading()
    val cleanDes = fav.designator.trim().uppercase()
    var matchedIdx = targetStation.runways.indexOfFirst { pair ->
      (pair.primaryDesignator.equals(cleanDes, ignoreCase = true) && pair.primaryHeadingDeg == normHeading) ||
        (pair.reciprocalDesignator.equals(cleanDes, ignoreCase = true) && pair.reciprocalHeadingDeg == normHeading)
    }
    if (matchedIdx < 0) {
      val byDes = targetStation.runways.indexOfFirst { pair ->
        pair.primaryDesignator.equals(cleanDes, ignoreCase = true) ||
          pair.reciprocalDesignator.equals(cleanDes, ignoreCase = true)
      }
      if (byDes >= 0) {
        matchedIdx = byDes
      } else {
        val newPair = AirportRunwaysSerializer.buildRunwayPair(cleanDes, normHeading)
        val updatedRunways = targetStation.runways + newPair
        synchronized(customRunwaysByIcao) {
          customRunwaysByIcao[targetIcao] = updatedRunways
        }
        airportRunwaysStorage.saveForAirport(targetIcao, updatedRunways)
        targetStation = targetStation.copy(runways = updatedRunways)
        matchedIdx = updatedRunways.lastIndex
      }
    }
    resolvedStationsByIcao[targetIcao] = targetStation

    val sameStation = cur.station.icao.equals(targetIcao, ignoreCase = true)
    if (sameStation) {
      updateState { current ->
        val safeIdx = matchedIdx.coerceIn(0, targetStation.runways.lastIndex)
        val (pCalc, rCalc) = computeRunwayCalcs(targetStation.runways[safeIdx], current.weather)
        current.copy(
          station = targetStation,
          selectedRunwayPairIndex = safeIdx,
          primaryRunwayCalc = pCalc,
          reciprocalRunwayCalc = rCalc,
          mapStations = buildMapStationList(targetStation, current.favoriteIcaos),
          logs = appendLog(current.logs, "INFO", "Выбрана избранная ВПП ${fav.localizedChipLabel(current.appLanguage)}", targetStation),
        )
      }
      return
    }

    stationLockSeq.incrementAndGet()
    activeFetchJob?.cancel()
    activeCoordFetchJob?.cancel()
    notamFetchJob?.cancel()
    val cachedWeather = cur.mapWeatherByIcao[targetIcao]
    val curLang = cur.appLanguage
    val emptyWeather = cachedWeather ?: repository.createEmptyWeather(
      station = targetStation,
      sourceLabel = if (autoFetch) {
        LocalizationManager.pick(curLang, "загрузка с сервера...", "fetching from server...", "serwerden ýüklenýär...")
      } else {
        LocalizationManager.pick(curLang, "ожидание обновления", "awaiting update", "täzelenmä garaşylýar")
      },
      language = curLang,
    )
    val safeIdx = matchedIdx.coerceIn(0, targetStation.runways.lastIndex)
    val (pCalc, rCalc) = computeRunwayCalcs(targetStation.runways[safeIdx], emptyWeather)
    val nextHistory = currentHistory24hFor(targetIcao)
    updateState { current ->
      val updatedRecent = RecentSearchSerializer.recordQuery(current.recentSearches, targetIcao)
      recentSearchesStorage.saveRecentSearches(updatedRecent)
      current.copy(
        station = targetStation,
        selectedRunwayPairIndex = safeIdx,
        weather = emptyWeather,
        primaryRunwayCalc = pCalc,
        reciprocalRunwayCalc = rCalc,
        recentSearches = updatedRecent,
        windTrend = currentTrendFor(targetIcao),
        weatherHistory24h = nextHistory,
        qnhTrend24h = WeatherHistoryAnalyzer.buildQnhTrend(targetIcao, nextHistory),
        historyStatusMessage = null,
        notamNotices = emptyList(),
        isLoadingNotams = false,
        notamStatusMessage = null,
        mapStations = buildMapStationList(targetStation, current.favoriteIcaos),
        liveLocalClock = AviationWeatherParser.currentUtcTimeString(),
        aiSummaryText = null,
        statusBanner = null,
        logs = appendLog(current.logs, "INFO", "Выбрана избранная ВПП ${fav.localizedChipLabel(current.appLanguage)}", targetStation),
      )
    }
    if (autoFetch) {
      fetchLiveForStation(targetStation)
    }
  }

  fun saveCurrentSetup(customName: String? = null) {
    updateState { cur ->
      val pair = cur.activeRunwayPair
      val runwayLabel = "${pair.primaryDesignator}/${pair.reciprocalDesignator}"
      val id = SavedWeatherPreset.buildId(
        icao = cur.station.icao,
        runwayPairIndex = cur.selectedRunwayPairIndex,
        windUnit = cur.windUnit,
        pressureUnit = cur.pressureUnit,
      )
      val label = customName?.trim()?.takeIf { it.isNotBlank() }
        ?: SavedWeatherPreset.defaultLabel(cur.station.icao, runwayLabel, cur.windUnit, cur.pressureUnit)
      val preset = SavedWeatherPreset(
        id = id,
        name = label,
        icao = cur.station.icao,
        runwayPairIndex = cur.selectedRunwayPairIndex,
        runwayLabel = runwayLabel,
        windUnit = cur.windUnit,
        pressureUnit = cur.pressureUnit,
        sourceMode = cur.serverConfig.resolvedMode(),
      )
      val updated = (listOf(preset) + cur.savedPresets.filterNot { it.id == id }).distinctBy { it.id }
      presetStorage.savePresets(updated)
      cur.copy(
        savedPresets = updated,
        logs = appendLog(cur.logs, "INFO", "Сохранён профиль: $label", cur.station),
      )
    }
  }

  fun applySavedPreset(presetId: String) {
    val target = state.savedPresets.firstOrNull { it.id == presetId } ?: return
    val station = withCustomRunways(AirportCatalog.findOrDefault(target.icao))
    val safeRunwayIdx = target.runwayPairIndex.coerceIn(0, station.runways.lastIndex)
    val sameStation = state.station.icao.equals(station.icao, ignoreCase = true)
    if (!sameStation) {
      stationLockSeq.incrementAndGet()
      activeFetchJob?.cancel()
      activeCoordFetchJob?.cancel()
      notamFetchJob?.cancel()
    }
    val nextServerConfig = target.sourceMode?.let { mode ->
      val cfg = state.serverConfig.withMode(mode)
      serverConfigStorage.saveConfig(cfg)
      NetworkProxyHelper.updateActiveConfig(cfg)
      cfg
    } ?: state.serverConfig
    val baseWeather = if (sameStation) {
      state.weather
    } else {
      val lang = state.appLanguage
      repository.createEmptyWeather(
        station = station,
        sourceLabel = if (autoFetch) {
          LocalizationManager.pick(lang, "загрузка с сервера...", "fetching from server...", "serwerden ýüklenýär...")
        } else {
          LocalizationManager.pick(lang, "ожидание обновления", "awaiting update", "täzelenmä garaşylýar")
        },
        language = lang,
      )
    }
    val pair = station.runways[safeRunwayIdx]
    val (pCalc, rCalc) = computeRunwayCalcs(pair, baseWeather)
    val nextHistory = currentHistory24hFor(station.icao)

    updateState { cur ->
      cur.copy(
        station = station,
        selectedRunwayPairIndex = safeRunwayIdx,
        windUnit = target.windUnit,
        pressureUnit = target.pressureUnit,
        serverConfig = nextServerConfig,
        weather = baseWeather,
        primaryRunwayCalc = pCalc,
        reciprocalRunwayCalc = rCalc,
        windTrend = currentTrendFor(station.icao),
        weatherHistory24h = nextHistory,
        qnhTrend24h = WeatherHistoryAnalyzer.buildQnhTrend(station.icao, nextHistory),
        notamNotices = if (sameStation) cur.notamNotices else emptyList(),
        isLoadingNotams = if (sameStation) cur.isLoadingNotams else false,
        notamStatusMessage = if (sameStation) cur.notamStatusMessage else null,
        liveLocalClock = if (sameStation) cur.liveLocalClock else baseWeather.receivedTimeLocal,
        statusBanner = null,
        logs = appendLog(cur.logs, "INFO", "Загружен профиль: ${target.name}", station),
      )
    }
    if (autoFetch && !sameStation) {
      fetchLiveForStation(station)
    }
  }

  fun deleteSavedPreset(presetId: String) {
    updateState { cur ->
      val removed = cur.savedPresets.firstOrNull { it.id == presetId }
      val updated = cur.savedPresets.filterNot { it.id == presetId }
      presetStorage.savePresets(updated)
      cur.copy(
        savedPresets = updated,
        logs = appendLog(cur.logs, "INFO", "Удалён профиль: ${removed?.name ?: presetId}", cur.station),
      )
    }
  }

  fun applyCustomMetar(rawMetar: String, rawTaf: String) {
    val cur = state
    if (rawMetar.isBlank()) return
    val parsed = AviationWeatherParser.parse(
      rawMetarInput = rawMetar,
      rawTafInput = rawTaf.ifBlank { cur.weather.rawTaf },
      station = cur.station,
      sourceLabel = LocalizationManager.pick(
        cur.appLanguage,
        "ручной ввод METAR",
        "manual METAR",
        "elden girizilen METAR",
      ),
      language = cur.appLanguage,
    )
    val (pCalc, rCalc) = computeRunwayCalcs(cur.activeRunwayPair, parsed)
    val nowUtc = AviationWeatherParser.currentUtcTimeString()
    val nextTrend = recordWindObservation(cur.station.icao, parsed)
    val nextHist = recordWeatherHistory(cur.station.icao, parsed)
    val allHist = snapshotAllHistory24h()
    updateState { s ->
      s.copy(
        weather = parsed,
        primaryRunwayCalc = pCalc,
        reciprocalRunwayCalc = rCalc,
        windTrend = nextTrend,
        weatherHistory24h = nextHist,
        weatherHistoryByIcaoMap = allHist,
        qnhTrend24h = WeatherHistoryAnalyzer.buildQnhTrend(cur.station.icao, nextHist),
        mapStations = buildMapStationList(s.station, s.favoriteIcaos),
        mapWeatherByIcao = s.mapWeatherByIcao + (s.station.icao to parsed),
        metarFetchSeq = s.metarFetchSeq + 1L,
        liveLocalClock = nowUtc,
        statusBanner = null,
        logs = appendLog(s.logs, "INFO", "Применён ручной METAR для ${cur.station.icao}", cur.station),
      )
    }
    evaluateFavoriteObservation(cur.station, parsed)
  }

  fun updateAlertConfig(config: WeatherAlertConfig) {
    val previousConfig = state.alertConfig
    alertStorage.saveConfig(config)
    val vfrChanged = config.vfrAlertsEnabled != previousConfig.vfrAlertsEnabled ||
      config.vfrMinVisibilityMeters != previousConfig.vfrMinVisibilityMeters ||
      config.vfrMinCeilingFeet != previousConfig.vfrMinCeilingFeet ||
      config.vfrMaxWindKt != previousConfig.vfrMaxWindKt ||
      config.vfrMonitorAllFavorites != previousConfig.vfrMonitorAllFavorites ||
      config.vfrMonitoredIcaos != previousConfig.vfrMonitoredIcaos
    updateState { cur ->
      cur.copy(
        alertConfig = config,
        logs = appendLog(
          cur.logs,
          "INFO",
          if (config.enabled) "Уведомления и пороги VFR обновлены"
          else "Уведомления о погоде отключены",
          cur.station,
        ),
      )
    }
    if (vfrChanged && config.enabled && config.vfrAlertsEnabled) {
      evaluateCachedAirportsAgainstVfr(config)
    }
  }

  fun toggleVfrMonitoredAirport(icaoInput: String) {
    val clean = icaoInput.trim().uppercase()
    if (clean.length != 4 || !clean.all(Char::isLetter)) return
    val cfg = state.alertConfig
    val baseSet = cfg.resolvedVfrMonitoredIcaos(state.favoriteIcaos).toMutableSet()
    if (!baseSet.add(clean)) {
      baseSet.remove(clean)
    }
    updateAlertConfig(
      cfg.copy(
        vfrMonitorAllFavorites = false,
        vfrMonitoredIcaos = baseSet.toList(),
      ),
    )
  }

  fun setVfrMonitorAllFavorites(useAll: Boolean) {
    updateAlertConfig(state.alertConfig.copy(vfrMonitorAllFavorites = useAll))
  }

  fun checkVfrMinimumsNow() {
    evaluateCachedAirportsAgainstVfr(state.alertConfig)
    if (autoFetch) {
      checkFavoritesWeatherNow()
    }
  }

  private fun evaluateCachedAirportsAgainstVfr(config: WeatherAlertConfig) {
    if (!config.enabled || !config.vfrAlertsEnabled) return
    val snapshot = state
    val selectedAirports = config.resolvedVfrMonitoredIcaos(snapshot.favoriteIcaos)
    if (selectedAirports.isEmpty()) return

    val fired = mutableListOf<WeatherChangeAlert>()
    selectedAirports.forEach { icao ->
      val station = resolvedStationsByIcao[icao] ?: AirportCatalog.findOrDefault(icao)
      val weather = when {
        snapshot.station.icao.equals(icao, ignoreCase = true) -> snapshot.weather
        else -> snapshot.mapWeatherByIcao[icao]
      } ?: return@forEach

      val directAlert = WeatherChangeDetector.evaluateVfrBreachDirect(
        station = station,
        current = weather,
        config = config,
      ) ?: return@forEach

      var added = false
      updateState { cur ->
        if (cur.weatherAlerts.any { it.id == directAlert.id }) return@updateState cur
        added = true
        val updated = (listOf(directAlert) + cur.weatherAlerts).take(40)
        alertStorage.saveAlerts(updated)
        cur.copy(
          weatherAlerts = updated,
          latestWeatherAlert = directAlert,
          logs = appendLog(cur.logs, "ALERT", "VFR ${directAlert.icao}: ${directAlert.summary}", station),
        )
      }
      if (added) fired.add(directAlert)
    }
    fired.forEach { weatherNotifier.notify(it) }
  }

  fun checkFavoritesWeatherNow() {
    val snapshot = state
    val vfrSelected = snapshot.alertConfig.resolvedVfrMonitoredIcaos(snapshot.favoriteIcaos)
    val targets = (snapshot.favoriteIcaos + vfrSelected).distinct()
    if (targets.isEmpty()) return
    evaluateCachedAirportsAgainstVfr(snapshot.alertConfig)
    if (!autoFetch) return
    scope.launch {
      updateState { it.copy(isCheckingFavorites = true) }
      var alertsTriggered = 0
      targets.forEach { icao ->
        val station = AirportCatalog.findOrDefault(icao)
        repository.fetchLiveWeather(station, state.serverConfig, state.appLanguage).onSuccess { fetched ->
          val resolved = fetched.resolvedStation
          resolvedStationsByIcao[resolved.icao] = resolved
          runCatching { weatherCacheRepository.saveWeather(resolved, fetched.weather) }
          val favTrend = recordWindObservation(resolved.icao, fetched.weather)
          val favHist = recordWeatherHistory(resolved.icao, fetched.weather)
          val allHist = snapshotAllHistory24h()
          updateState { cur ->
            val updatedMap = cur.mapWeatherByIcao + (resolved.icao to fetched.weather)
            if (cur.station.icao.equals(resolved.icao, ignoreCase = true)) {
              cur.copy(
                windTrend = favTrend,
                weatherHistory24h = favHist,
                weatherHistoryByIcaoMap = allHist,
                qnhTrend24h = WeatherHistoryAnalyzer.buildQnhTrend(resolved.icao, favHist),
                mapStations = buildMapStationList(cur.station, cur.favoriteIcaos),
                mapWeatherByIcao = updatedMap,
              )
            } else {
              cur.copy(
                weatherHistoryByIcaoMap = allHist,
                mapStations = buildMapStationList(cur.station, cur.favoriteIcaos),
                mapWeatherByIcao = updatedMap,
              )
            }
          }
          if (evaluateFavoriteObservation(resolved, fetched.weather)) {
            alertsTriggered++
          }
        }
      }
      updateState { cur ->
        val msg = if (alertsTriggered > 0) {
          "Проверка станций (${targets.size}): предупреждений — $alertsTriggered"
        } else {
          "Проверка станций (${targets.size}): значимых изменений не выявлено"
        }
        cur.copy(
          isCheckingFavorites = false,
          logs = appendLog(cur.logs, "INFO", msg, cur.station),
        )
      }
    }
  }

  fun markAllAlertsRead() {
    updateState { cur ->
      val updated = cur.weatherAlerts.map { it.copy(isRead = true) }
      alertStorage.saveAlerts(updated)
      cur.copy(weatherAlerts = updated, latestWeatherAlert = null)
    }
  }

  fun clearWeatherAlerts() {
    updateState { cur ->
      alertStorage.saveAlerts(emptyList())
      cur.copy(
        weatherAlerts = emptyList(),
        latestWeatherAlert = null,
        logs = appendLog(cur.logs, "INFO", "История метеооповещений очищена", cur.station),
      )
    }
  }

  fun dismissLatestWeatherAlert() {
    updateState { it.copy(latestWeatherAlert = null) }
  }

  fun openAlertStation(icao: String) {
    val clean = icao.trim().uppercase()
    updateState { cur ->
      val updated = cur.weatherAlerts.map { alert ->
        if (alert.icao == clean) alert.copy(isRead = true) else alert
      }
      alertStorage.saveAlerts(updated)
      cur.copy(
        weatherAlerts = updated,
        latestWeatherAlert = if (cur.latestWeatherAlert?.icao == clean) null else cur.latestWeatherAlert,
      )
    }
    selectStation(clean)
  }

  fun setDataSourceMode(mode: DataSourceMode, fetchNow: Boolean = true) {
    val updated = state.serverConfig.withMode(mode)
    serverConfigStorage.saveConfig(updated)
    NetworkProxyHelper.updateActiveConfig(updated)
    updateState { cur ->
      cur.copy(
        serverConfig = updated,
        logs = appendLog(cur.logs, "NET", "Источник данных: ${mode.displayName}", cur.station),
      )
    }
    if (fetchNow) {
      fetchLiveForStation(state.station)
    }
  }

  fun updateServerConfig(config: ServerConfig, fetchNow: Boolean = true) {
    val normalized = config.copy(
      url = ServerConfig.normalizeServerUrl(config.url),
      username = config.username.trim(),
      proxyHost = config.proxyHost.trim(),
      proxyPort = config.proxyPort.coerceIn(1, 65535),
      proxyUsername = config.proxyUsername.trim(),
    )
    serverConfigStorage.saveConfig(normalized)
    NetworkProxyHelper.updateActiveConfig(normalized)
    updateState { cur ->
      cur.copy(
        serverConfig = normalized,
        logs = appendLog(cur.logs, "NET", "Сохранены настройки сервера (${normalized.resolvedMode().displayName})", cur.station),
      )
    }
    if (fetchNow) {
      fetchLiveForStation(state.station)
    }
  }

  fun showStatusMessage(message: String) {
    updateState { it.copy(statusBanner = message) }
  }

  fun dismissBanner() {
    updateState { it.copy(statusBanner = null) }
  }

  private fun evaluateFavoriteObservation(
    station: AirportStation,
    weather: DecodedWeather,
  ): Boolean {
    val cleanIcao = station.icao.trim().uppercase()
    val current = state
    val vfrMonitored = current.alertConfig.resolvedVfrMonitoredIcaos(current.favoriteIcaos)
    val isFav = cleanIcao in current.favoriteIcaos
    val isVfr = cleanIcao in vfrMonitored
    if (!isFav && !isVfr) return false

    val result = synchronized(weatherSnapshots) {
      val eval = WeatherChangeDetector.evaluate(
        station = station,
        previous = weatherSnapshots[cleanIcao],
        current = weather,
        config = current.alertConfig,
        isVfrMonitored = isVfr,
      )
      eval.snapshot?.let { snap ->
        weatherSnapshots[cleanIcao] = snap
        alertStorage.saveSnapshots(weatherSnapshots.toMap())
      }
      eval
    }
    val alert = result.alert ?: return false
    var recorded = false
    updateState { cur ->
      if (cur.weatherAlerts.any { it.id == alert.id }) return@updateState cur
      recorded = true
      val updatedAlerts = (listOf(alert) + cur.weatherAlerts).take(40)
      alertStorage.saveAlerts(updatedAlerts)
      cur.copy(
        weatherAlerts = updatedAlerts,
        latestWeatherAlert = alert,
        logs = appendLog(cur.logs, "ALERT", "${alert.icao}: ${alert.summary}", station),
      )
    }
    if (recorded) {
      weatherNotifier.notify(alert)
    }
    return recorded
  }

  private fun canonicalizeStation(station: AirportStation): AirportStation {
    val clean = station.icao.trim().uppercase()
    val known = AirportCatalog.findKnown(clean)
    val base = if (known != null) {
      known.copy(runways = station.runways.ifEmpty { known.runways })
    } else {
      station.copy(icao = clean)
    }
    return withCustomRunways(base)
  }

  private fun fetchLiveForStation(station: AirportStation) {
    activeFetchJob?.cancel()
    val targetIcao = station.icao.trim().uppercase()
    val requestSeq = stationLockSeq.get()
    activeFetchJob = scope.launch {
      val preCachedRecord = runCatching { weatherCacheRepository.getCachedWeather(station.icao) }.getOrNull()
      if (stationLockSeq.get() != requestSeq || !state.station.icao.equals(targetIcao, ignoreCase = true)) {
        return@launch
      }
      if (preCachedRecord != null) {
        val lang = state.appLanguage
        val preCachedWeather = AviationWeatherParser.parse(
          rawMetarInput = preCachedRecord.rawMetar,
          rawTafInput = preCachedRecord.rawTaf,
          station = station,
          sourceLabel = LocalizationManager.pick(
            lang,
            "кэш (${formatCacheTimestamp(preCachedRecord.cachedAtMillis)})",
            "cache (${formatCacheTimestamp(preCachedRecord.cachedAtMillis)})",
            "keş (${formatCacheTimestamp(preCachedRecord.cachedAtMillis)})",
          ),
          language = lang,
        )
        updateState { cur ->
          if (stationLockSeq.get() != requestSeq || !cur.station.icao.equals(targetIcao, ignoreCase = true)) {
            return@updateState cur
          }
          val shouldPreload = cur.weather.rawMetar.contains("--:--Z") || cur.weather.rawMetar.isBlank()
          val pair = cur.station.runways.getOrElse(cur.selectedRunwayPairIndex) { cur.station.runways.first() }
          val (pCalc, rCalc) = computeRunwayCalcs(pair, preCachedWeather)
          cur.copy(
            weather = if (shouldPreload) preCachedWeather else cur.weather,
            primaryRunwayCalc = if (shouldPreload) pCalc else cur.primaryRunwayCalc,
            reciprocalRunwayCalc = if (shouldPreload) rCalc else cur.reciprocalRunwayCalc,
            isLoading = true,
            isOfflineCachedWeather = if (shouldPreload) true else cur.isOfflineCachedWeather,
            statusBanner = null,
          )
        }
      } else {
        updateState { cur ->
          if (stationLockSeq.get() != requestSeq || !cur.station.icao.equals(targetIcao, ignoreCase = true)) {
            cur
          } else {
            cur.copy(isLoading = true, statusBanner = null)
          }
        }
      }
      val result = repository.fetchLiveWeather(station, state.serverConfig, state.appLanguage)
      result.onSuccess { fetched ->
        val resolved = canonicalizeStation(fetched.resolvedStation)
        resolvedStationsByIcao[resolved.icao] = resolved
        runCatching { weatherCacheRepository.saveWeather(resolved, fetched.weather) }
        val nextTrend = recordWindObservation(resolved.icao, fetched.weather)
        val nextHist = recordWeatherHistory(resolved.icao, fetched.weather)
        val allHist = snapshotAllHistory24h()
        val stillActive = stationLockSeq.get() == requestSeq &&
          state.station.icao.equals(targetIcao, ignoreCase = true)
        updateState { cur ->
          if (stationLockSeq.get() != requestSeq || !cur.station.icao.equals(targetIcao, ignoreCase = true)) {
            return@updateState cur.copy(
              mapWeatherByIcao = cur.mapWeatherByIcao + (resolved.icao to fetched.weather),
              weatherHistoryByIcaoMap = allHist,
            )
          }
          val pair = resolved.runways.getOrElse(cur.selectedRunwayPairIndex) { resolved.runways.first() }
          val (pCalc, rCalc) = computeRunwayCalcs(pair, fetched.weather)
          val nowUtc = AviationWeatherParser.currentUtcTimeString()
          var updatedLogs = cur.logs
          fetched.logMessages.forEach { msg ->
            updatedLogs = appendLog(updatedLogs, "NET", msg, resolved)
          }
          cur.copy(
            station = resolved,
            weather = fetched.weather,
            primaryRunwayCalc = pCalc,
            reciprocalRunwayCalc = rCalc,
            windTrend = nextTrend,
            weatherHistory24h = nextHist,
            weatherHistoryByIcaoMap = allHist,
            qnhTrend24h = WeatherHistoryAnalyzer.buildQnhTrend(resolved.icao, nextHist),
            mapStations = buildMapStationList(resolved, cur.favoriteIcaos),
            mapWeatherByIcao = cur.mapWeatherByIcao + (resolved.icao to fetched.weather),
            isLoading = false,
            isOfflineCachedWeather = false,
            metarFetchSeq = cur.metarFetchSeq + 1L,
            statusBanner = null,
            liveLocalClock = nowUtc,
            lastAutoRefreshUtc = nowUtc,
            logs = updatedLogs,
          )
        }
        evaluateFavoriteObservation(resolved, fetched.weather)
        if (stillActive) {
          refreshSigmets(targetStation = resolved, force = false)
          refreshNotams(targetStation = resolved, force = false)
        }
      }.onFailure { err ->
        val msg = err.message ?: LocalizationManager.pick(
          state.appLanguage,
          "Ошибка загрузки METAR",
          "METAR fetch failed",
          "METAR ýükleme ýalňyşlygy",
        )
        val fallbackRecord = preCachedRecord ?: runCatching { weatherCacheRepository.getCachedWeather(station.icao) }.getOrNull()
        updateState { cur ->
          if (stationLockSeq.get() != requestSeq || !cur.station.icao.equals(targetIcao, ignoreCase = true)) {
            return@updateState cur
          }
          val lang = cur.appLanguage
          if (fallbackRecord != null && cur.station.icao.equals(station.icao, ignoreCase = true)) {
            val cachedWeather = AviationWeatherParser.parse(
              rawMetarInput = fallbackRecord.rawMetar,
              rawTafInput = fallbackRecord.rawTaf,
              station = cur.station,
              sourceLabel = LocalizationManager.pick(
                lang,
                "офлайн-кэш (${formatCacheTimestamp(fallbackRecord.cachedAtMillis)})",
                "offline cache (${formatCacheTimestamp(fallbackRecord.cachedAtMillis)})",
                "oflaýn keş (${formatCacheTimestamp(fallbackRecord.cachedAtMillis)})",
              ),
              language = lang,
            )
            val pair = cur.station.runways.getOrElse(cur.selectedRunwayPairIndex) { cur.station.runways.first() }
            val (pCalc, rCalc) = computeRunwayCalcs(pair, cachedWeather)
            val cacheBanner = LocalizationManager.pick(
              lang,
              "Нет интернета/ответа сервера — показан кэш от ${formatCacheTimestamp(fallbackRecord.cachedAtMillis)}",
              "Offline/no server response — showing cache from ${formatCacheTimestamp(fallbackRecord.cachedAtMillis)}",
              "Internet/serwer jogap bermeýär — ${formatCacheTimestamp(fallbackRecord.cachedAtMillis)} keşi görkezilýär",
            )
            cur.copy(
              weather = cachedWeather,
              primaryRunwayCalc = pCalc,
              reciprocalRunwayCalc = rCalc,
              isLoading = false,
              isOfflineCachedWeather = true,
              statusBanner = cacheBanner,
              logs = appendLog(cur.logs, "ERR", "$msg -> загружен кэш ${station.icao}", cur.station),
            )
          } else {
            cur.copy(
              isLoading = false,
              statusBanner = msg,
              logs = appendLog(cur.logs, "ERR", msg, cur.station),
            )
          }
        }
      }
    }
  }

  fun refreshSigmets(
    targetStation: AirportStation = state.station,
    force: Boolean = true,
  ) {
    if (!autoFetch && !force) return
    scope.launch {
      updateState { it.copy(isLoadingSigmets = true) }
      repository.fetchActiveSigmets(targetStation, state.serverConfig).onSuccess { sigmets ->
        updateState { cur ->
          if (!cur.station.icao.equals(targetStation.icao, ignoreCase = true)) {
            cur.copy(isLoadingSigmets = false)
          } else {
            cur.copy(
              activeSigmets = sigmets,
              isLoadingSigmets = false,
              logs = appendLog(cur.logs, "SIGMET", "SIGMET для ${targetStation.icao}: ${sigmets.size}", targetStation),
            )
          }
        }
      }.onFailure { err ->
        updateState { cur ->
          cur.copy(
            isLoadingSigmets = false,
            logs = appendLog(cur.logs, "SIGMET", "SIGMET ошибка: ${err.message ?: "нет данных"}", targetStation),
          )
        }
      }
    }
  }

  fun refreshNotams(
    targetStation: AirportStation = state.station,
    force: Boolean = true,
  ) {
    if (!autoFetch && !force) return
    notamFetchJob?.cancel()
    val lockSeq = stationLockSeq.get()
    notamFetchJob = scope.launch {
      updateState { cur ->
        if (!cur.station.icao.equals(targetStation.icao, ignoreCase = true)) {
          cur
        } else {
          cur.copy(isLoadingNotams = true, notamStatusMessage = null)
        }
      }
      val lang = state.appLanguage
      repository.fetchActiveNotams(targetStation, state.serverConfig, lang).onSuccess { notices ->
        updateState { cur ->
          if (stationLockSeq.get() != lockSeq || !cur.station.icao.equals(targetStation.icao, ignoreCase = true)) {
            cur.copy(isLoadingNotams = false)
          } else {
            val status = if (notices.isEmpty()) {
              LocalizationManager.pick(
                cur.appLanguage,
                "Активных NOTAM для ${targetStation.icao} в источнике не обнаружено",
                "No active NOTAMs returned for ${targetStation.icao}",
                "${targetStation.icao} üçin işjeň NOTAM tapylmady",
              )
            } else {
              LocalizationManager.pick(
                cur.appLanguage,
                "NOTAM (${targetStation.icao}): ${notices.size}",
                "NOTAMs (${targetStation.icao}): ${notices.size}",
                "NOTAM (${targetStation.icao}): ${notices.size}",
              )
            }
            cur.copy(
              notamNotices = notices,
              isLoadingNotams = false,
              notamStatusMessage = status,
              logs = appendLog(cur.logs, "NOTAM", "NOTAM для ${targetStation.icao}: ${notices.size}", targetStation),
            )
          }
        }
      }.onFailure { err ->
        updateState { cur ->
          if (!cur.station.icao.equals(targetStation.icao, ignoreCase = true)) {
            cur.copy(isLoadingNotams = false)
          } else {
            val msg = err.message ?: LocalizationManager.pick(
              cur.appLanguage,
              "Ошибка загрузки NOTAM",
              "NOTAM load error",
              "NOTAM ýükleme ýalňyşlygy",
            )
            cur.copy(
              isLoadingNotams = false,
              notamStatusMessage = msg,
              logs = appendLog(cur.logs, "NOTAM", "NOTAM ошибка: $msg", targetStation),
            )
          }
        }
      }
    }
  }

  fun applyCustomNotamFeed(rawNotamText: String) {
    if (rawNotamText.isBlank()) return
    updateState { cur ->
      val parsed = com.example.domain.NotamFeedParser.parseFeed(
        rawFeed = rawNotamText,
        station = cur.station,
        sourceLabel = LocalizationManager.pick(
          cur.appLanguage,
          "импорт бюллетеня",
          "bulletin import",
          "býulleten importy",
        ),
        language = cur.appLanguage,
        onlyRelevantToStation = true,
      )
      val status = if (parsed.isEmpty()) {
        LocalizationManager.pick(
          cur.appLanguage,
          "Вставленный бюллетень не содержит NOTAM для ${cur.station.icao}",
          "No NOTAMs matching ${cur.station.icao} found in pasted bulletin",
          "Girizilen tekstde ${cur.station.icao} üçin NOTAM tapylmady",
        )
      } else {
        LocalizationManager.pick(
          cur.appLanguage,
          "Разобрано NOTAM для ${cur.station.icao}: ${parsed.size}",
          "Parsed ${parsed.size} NOTAMs for ${cur.station.icao}",
          "${cur.station.icao} üçin ${parsed.size} NOTAM derňeldi",
        )
      }
      cur.copy(
        notamNotices = parsed,
        isLoadingNotams = false,
        notamStatusMessage = status,
        logs = appendLog(cur.logs, "NOTAM", status, cur.station),
      )
    }
  }

  fun executeVoiceAerodromeCommand(spokenPhrase: String): com.example.domain.VoiceAerodromeCommandResult {
    val cur = state
    val cmd = com.example.domain.VoiceAerodromeCommandParser.parse(spokenPhrase, cur.favoriteIcaos)
    if (cmd.resolvedIcao != null && !cmd.resolvedIcao.equals(cur.station.icao, ignoreCase = true)) {
      selectStation(cmd.resolvedIcao)
    }
    if (cmd.action == com.example.domain.VoiceAerodromeAction.REFRESH_WEATHER) {
      refresh()
    } else if (cmd.action == com.example.domain.VoiceAerodromeAction.OPEN_NOTAMS) {
      refreshNotams(force = true)
    }
    updateState { latest ->
      latest.copy(
        logs = appendLog(latest.logs, "VOICE", "${cmd.localizedSummary(latest.appLanguage)} («$spokenPhrase»)", latest.station),
      )
    }
    return cmd
  }

  private fun withCustomRunways(station: AirportStation): AirportStation {
    val clean = station.icao.trim().uppercase()
    val custom = synchronized(customRunwaysByIcao) { customRunwaysByIcao[clean] }
    return if (!custom.isNullOrEmpty()) station.copy(runways = custom) else station
  }

  fun selectD3TrendAirport(icaoInput: String, fetchIfMissing: Boolean = true) {
    val clean = icaoInput.trim().uppercase()
    if (clean.length != 4) return
    updateState { it.copy(selectedD3TrendIcao = clean) }
    val existing = currentHistory24hFor(clean)
    if (fetchIfMissing && existing.size < 2) {
      load24hHistoryForIcao(clean, force = false)
    }
  }

  fun load24hHistoryForIcao(icaoInput: String, force: Boolean = false) {
    val clean = icaoInput.trim().uppercase()
    if (clean.length != 4) return
    if (!autoFetch && !force) return
    val targetStation = resolvedStationsByIcao[clean] ?: AirportCatalog.findOrDefault(clean)
    scope.launch {
      updateState { it.copy(loadingHistoryIcao = clean) }
      val result = repository.fetch24hHistory(targetStation, state.serverConfig)
      result.onSuccess { fetched ->
        val merged = synchronized(weatherHistoryByIcao) {
          val curEntries = weatherHistoryByIcao[clean].orEmpty()
          val nextEntries = WeatherHistoryAnalyzer.mergeHistory(curEntries, fetched.entries)
          weatherHistoryByIcao[clean] = nextEntries
          weatherHistoryStorage.saveAll(weatherHistoryByIcao.toMap())
          nextEntries
        }
        val allSnap = snapshotAllHistory24h()
        updateState { cur ->
          val isCur = cur.station.icao.equals(clean, ignoreCase = true)
          cur.copy(
            weatherHistory24h = if (isCur) merged else cur.weatherHistory24h,
            weatherHistoryByIcaoMap = allSnap,
            qnhTrend24h = if (isCur) WeatherHistoryAnalyzer.buildQnhTrend(clean, merged) else cur.qnhTrend24h,
            loadingHistoryIcao = if (cur.loadingHistoryIcao == clean) null else cur.loadingHistoryIcao,
            logs = appendLog(cur.logs, "HIST", "24ч график ($clean): загружено ${merged.size} зап.", cur.station),
          )
        }
      }.onFailure { err ->
        updateState { cur ->
          cur.copy(
            loadingHistoryIcao = if (cur.loadingHistoryIcao == clean) null else cur.loadingHistoryIcao,
            logs = appendLog(cur.logs, "HIST", "24ч ($clean): ${err.message ?: "нет данных"}", cur.station),
          )
        }
      }
    }
  }

  fun load24hHistory(force: Boolean = false) {
    val target = state.station
    if (!autoFetch && !force) return
    scope.launch {
      updateState { it.copy(isLoadingHistory = true, historyStatusMessage = null) }
      val result = repository.fetch24hHistory(target, state.serverConfig)
      result.onSuccess { fetched ->
        val merged = synchronized(weatherHistoryByIcao) {
          val curEntries = weatherHistoryByIcao[target.icao].orEmpty()
          val nextEntries = WeatherHistoryAnalyzer.mergeHistory(curEntries, fetched.entries)
          weatherHistoryByIcao[target.icao] = nextEntries
          weatherHistoryStorage.saveAll(weatherHistoryByIcao.toMap())
          nextEntries
        }
        val allSnap = snapshotAllHistory24h()
        updateState { cur ->
          var updatedLogs = cur.logs
          fetched.logMessages.forEach { msg ->
            updatedLogs = appendLog(updatedLogs, "HIST", msg, target)
          }
          val lang = cur.appLanguage
          if (cur.station.icao.equals(target.icao, ignoreCase = true)) {
            cur.copy(
              weatherHistory24h = merged,
              weatherHistoryByIcaoMap = allSnap,
              qnhTrend24h = WeatherHistoryAnalyzer.buildQnhTrend(target.icao, merged),
              isLoadingHistory = false,
              historyStatusMessage = LocalizationManager.pick(
                lang,
                "Загружено записей за 24ч: ${merged.size}",
                "Loaded 24h records: ${merged.size}",
                "24 sagat ýazgylar ýüklendi: ${merged.size}",
              ),
              logs = updatedLogs,
            )
          } else {
            cur.copy(
              weatherHistoryByIcaoMap = allSnap,
              isLoadingHistory = false,
              logs = updatedLogs,
            )
          }
        }
      }.onFailure { err ->
        val localCount = currentHistory24hFor(target.icao).size
        updateState { cur ->
          val lang = cur.appLanguage
          cur.copy(
            isLoadingHistory = false,
            historyStatusMessage = if (localCount > 0) {
              LocalizationManager.pick(
                lang,
                "Локальный кэш ($localCount зап.): ${err.message ?: "сервер недоступен"}",
                "Local cache ($localCount rec.): ${err.message ?: "server unavailable"}",
                "Ýerli keş ($localCount ýazgy): ${err.message ?: "serwer elýeterli däl"}",
              )
            } else {
              err.message ?: LocalizationManager.pick(
                lang,
                "Нет данных истории за 24ч",
                "No 24h history data",
                "24 sagatlyk taryh maglumaty ýok",
              )
            },
            logs = appendLog(cur.logs, "HIST", err.message ?: "Ошибка загрузки 24ч", target),
          )
        }
      }
    }
  }

  fun mergeExternal24hHistory(icao: String, entries: List<WeatherHistoryEntry>) {
    val clean = icao.trim().uppercase()
    if (clean.length != 4 || entries.isEmpty()) return
    val merged = synchronized(weatherHistoryByIcao) {
      val curEntries = weatherHistoryByIcao[clean].orEmpty()
      val nextEntries = WeatherHistoryAnalyzer.mergeHistory(curEntries, entries)
      weatherHistoryByIcao[clean] = nextEntries
      weatherHistoryStorage.saveAll(weatherHistoryByIcao.toMap())
      nextEntries
    }
    val allSnap = snapshotAllHistory24h()
    updateState { cur ->
      val isActive = cur.station.icao.equals(clean, ignoreCase = true)
      cur.copy(
        weatherHistory24h = if (isActive) merged else cur.weatherHistory24h,
        weatherHistoryByIcaoMap = allSnap,
        qnhTrend24h = if (isActive) WeatherHistoryAnalyzer.buildQnhTrend(clean, merged) else cur.qnhTrend24h,
      )
    }
  }

  private fun updateState(transform: (DesktopUiState) -> DesktopUiState) {
    synchronized(this) {
      val next = transform(state)
      state = next
      if (SwingUtilities.isEventDispatchThread()) {
        listeners.forEach { it(next) }
      } else {
        SwingUtilities.invokeLater {
          listeners.forEach { it(state) }
        }
      }
    }
  }

  private fun computeRunwayCalcs(
    pair: RunwayPair,
    weather: DecodedWeather,
  ): Pair<RunwayCalculation, RunwayCalculation> {
    val pCalc = AviationWeatherParser.calculateRunwayComponents(
      designator = pair.primaryDesignator,
      runwayHeadingDeg = pair.primaryHeadingDeg,
      wind = weather.wind,
      frictionCoeff = weather.frictionCoeff,
      rvrMeters = weather.rvrPrimaryMeters,
    )
    val rCalc = AviationWeatherParser.calculateRunwayComponents(
      designator = pair.reciprocalDesignator,
      runwayHeadingDeg = pair.reciprocalHeadingDeg,
      wind = weather.wind,
      frictionCoeff = weather.frictionCoeff,
      rvrMeters = weather.rvrReciprocalMeters,
    )
    return pCalc to rCalc
  }

  private fun currentTrendFor(icao: String): WindTrendSummary {
    val entries = synchronized(windHistoryByIcao) {
      windHistoryByIcao[icao.trim().uppercase()].orEmpty()
    }
    return WindTrendAnalyzer.analyze(icao, entries)
  }

  private fun recordWindObservation(
    icao: String,
    weather: DecodedWeather,
  ): WindTrendSummary {
    val clean = icao.trim().uppercase()
    val updatedEntries = synchronized(windHistoryByIcao) {
      val currentEntries = windHistoryByIcao[clean].orEmpty()
      val nextEntries = WindTrendAnalyzer.appendObservation(currentEntries, weather)
      if (nextEntries != currentEntries) {
        windHistoryByIcao[clean] = nextEntries
        windHistoryStorage.saveAll(windHistoryByIcao.toMap())
      }
      nextEntries
    }
    return WindTrendAnalyzer.analyze(clean, updatedEntries)
  }

  private fun snapshotAllHistory24h(): Map<String, List<WeatherHistoryEntry>> {
    val cutoff = System.currentTimeMillis() - WeatherHistoryAnalyzer.WINDOW_24H_MILLIS
    return synchronized(weatherHistoryByIcao) {
      weatherHistoryByIcao.mapValues { (_, list) ->
        list.filter { it.observedAtMillis >= cutoff }.sortedBy { it.observedAtMillis }
      }
    }
  }

  private fun currentHistory24hFor(icao: String): List<WeatherHistoryEntry> {
    val clean = icao.trim().uppercase()
    val cutoff = System.currentTimeMillis() - WeatherHistoryAnalyzer.WINDOW_24H_MILLIS
    return synchronized(weatherHistoryByIcao) {
      weatherHistoryByIcao[clean]
        .orEmpty()
        .filter { it.observedAtMillis >= cutoff }
        .sortedBy { it.observedAtMillis }
    }
  }

  private fun recordWeatherHistory(
    icao: String,
    weather: DecodedWeather,
  ): List<WeatherHistoryEntry> {
    val clean = icao.trim().uppercase()
    return synchronized(weatherHistoryByIcao) {
      val curEntries = weatherHistoryByIcao[clean].orEmpty()
      val nextEntries = WeatherHistoryAnalyzer.appendObservation(curEntries, weather)
      if (nextEntries != curEntries) {
        weatherHistoryByIcao[clean] = nextEntries
        weatherHistoryStorage.saveAll(weatherHistoryByIcao.toMap())
      }
      nextEntries
    }
  }

  fun fetchStationWeatherForMap(icaoInput: String) {
    val clean = icaoInput.trim().uppercase()
    if (clean.length != 4 || !autoFetch) return
    val target = resolvedStationsByIcao[clean] ?: AirportCatalog.findOrDefault(clean)
    scope.launch {
      updateState { it.copy(loadingMapIcao = clean) }
      repository.fetchLiveWeather(target, state.serverConfig, state.appLanguage).onSuccess { fetched ->
        val resolved = fetched.resolvedStation
        resolvedStationsByIcao[resolved.icao] = resolved
        runCatching { weatherCacheRepository.saveWeather(resolved, fetched.weather) }
        val nextTrend = recordWindObservation(resolved.icao, fetched.weather)
        val nextHist = recordWeatherHistory(resolved.icao, fetched.weather)
        val allHist = snapshotAllHistory24h()
        updateState { cur ->
          val isCurrent = cur.station.icao.equals(resolved.icao, ignoreCase = true)
          cur.copy(
            station = if (isCurrent) resolved else cur.station,
            weather = if (isCurrent) fetched.weather else cur.weather,
            windTrend = if (isCurrent) nextTrend else cur.windTrend,
            weatherHistory24h = if (isCurrent) nextHist else cur.weatherHistory24h,
            weatherHistoryByIcaoMap = allHist,
            qnhTrend24h = if (isCurrent) WeatherHistoryAnalyzer.buildQnhTrend(resolved.icao, nextHist) else cur.qnhTrend24h,
            mapStations = buildMapStationList(if (isCurrent) resolved else cur.station, cur.favoriteIcaos),
            mapWeatherByIcao = cur.mapWeatherByIcao + (resolved.icao to fetched.weather),
            loadingMapIcao = if (cur.loadingMapIcao == clean) null else cur.loadingMapIcao,
          )
        }
        evaluateFavoriteObservation(resolved, fetched.weather)
      }.onFailure {
        updateState { cur ->
          cur.copy(
            loadingMapIcao = if (cur.loadingMapIcao == clean) null else cur.loadingMapIcao,
            logs = appendLog(cur.logs, "MAP", "Нет ответа METAR для $clean на карте", cur.station),
          )
        }
      }
    }
  }

  fun refreshMapWeather() {
    if (!autoFetch) return
    val stations = state.mapStations
    if (stations.isEmpty()) return
    scope.launch {
      updateState { it.copy(isRefreshingMap = true) }
      val serverCfg = state.serverConfig
      val lang = state.appLanguage
      val results = coroutineScope {
        stations.map { st ->
          async {
            st.icao to repository.fetchLiveWeather(st, serverCfg, lang)
          }
        }.awaitAll()
      }
      var loadedCount = 0
      val updatedWeather = state.mapWeatherByIcao.toMutableMap()
      results.forEach { (icao, res) ->
        res.onSuccess { fetched ->
          loadedCount++
          resolvedStationsByIcao[icao] = fetched.resolvedStation
          runCatching { weatherCacheRepository.saveWeather(fetched.resolvedStation, fetched.weather) }
          updatedWeather[icao] = fetched.weather
          recordWindObservation(icao, fetched.weather)
          recordWeatherHistory(icao, fetched.weather)
          evaluateFavoriteObservation(fetched.resolvedStation, fetched.weather)
        }
      }
      val allHist = snapshotAllHistory24h()
      updateState { cur ->
        cur.copy(
          isRefreshingMap = false,
          weatherHistoryByIcaoMap = allHist,
          mapStations = buildMapStationList(cur.station, cur.favoriteIcaos),
          mapWeatherByIcao = updatedWeather.toMap(),
          logs = appendLog(cur.logs, "MAP", "Карта: загружена погода для $loadedCount из ${stations.size} аэродромов", cur.station),
        )
      }
    }
  }

  fun refreshComparisonAirports(icaos: List<String>) {
    if (!autoFetch) return
    val cleanIcaos = icaos
      .map { it.trim().uppercase() }
      .filter { it.length == 4 && it.all { ch -> ch.isLetter() } }
      .distinct()
    if (cleanIcaos.isEmpty()) return
    val targets = cleanIcaos.map { code ->
      resolvedStationsByIcao[code] ?: AirportCatalog.findOrDefault(code)
    }
    scope.launch {
      updateState { it.copy(isRefreshingMap = true) }
      val serverCfg = state.serverConfig
      val lang = state.appLanguage
      val results = coroutineScope {
        targets.map { st ->
          async {
            st.icao to repository.fetchLiveWeather(st, serverCfg, lang)
          }
        }.awaitAll()
      }
      var loadedCount = 0
      val updatedWeather = state.mapWeatherByIcao.toMutableMap()
      var activeResolvedStation: AirportStation? = null
      var activeFetchedWeather: DecodedWeather? = null
      val activeIcao = state.station.icao
      results.forEach { (icao, res) ->
        res.onSuccess { fetched ->
          loadedCount++
          resolvedStationsByIcao[icao] = fetched.resolvedStation
          runCatching { weatherCacheRepository.saveWeather(fetched.resolvedStation, fetched.weather) }
          updatedWeather[icao] = fetched.weather
          if (icao.equals(activeIcao, ignoreCase = true)) {
            activeResolvedStation = fetched.resolvedStation
            activeFetchedWeather = fetched.weather
          }
          recordWindObservation(icao, fetched.weather)
          recordWeatherHistory(icao, fetched.weather)
          evaluateFavoriteObservation(fetched.resolvedStation, fetched.weather)
        }
      }
      val allHist = snapshotAllHistory24h()
      updateState { cur ->
        val nextStation = activeResolvedStation ?: cur.station
        val nextWeather = activeFetchedWeather ?: cur.weather
        val pair = nextStation.runways.getOrElse(cur.selectedRunwayPairIndex) { nextStation.runways.first() }
        val (pCalc, rCalc) = computeRunwayCalcs(pair, nextWeather)
        cur.copy(
          station = nextStation,
          weather = nextWeather,
          primaryRunwayCalc = pCalc,
          reciprocalRunwayCalc = rCalc,
          isRefreshingMap = false,
          weatherHistoryByIcaoMap = allHist,
          mapStations = buildMapStationList(nextStation, cur.favoriteIcaos),
          mapWeatherByIcao = updatedWeather.toMap(),
          logs = appendLog(cur.logs, "CMP", "Сравнение: обновлено $loadedCount из ${targets.size} аэродромов", nextStation),
        )
      }
    }
  }

  data class CombinedConnectivityReport(
    val serverOk: Boolean,
    val internetOk: Boolean,
    val summaryLines: List<String>,
    val logs: List<String>,
  )

  fun testIpServerConnection(
    icao: String,
    config: ServerConfig,
    onResult: (CustomMeteoServerClient.ConnectionTestReport) -> Unit,
  ) {
    scope.launch {
      val report = CustomMeteoServerClient().testConnection(icao, config)
      SwingUtilities.invokeLater { onResult(report) }
    }
  }

  fun testFullNetworkConnectivity(
    icao: String,
    config: ServerConfig,
    onResult: (CombinedConnectivityReport) -> Unit,
  ) {
    scope.launch {
      val mode = config.resolvedMode()
      val lang = state.appLanguage
      val osSnap = WindowsSystemProxyResolver.detectSnapshot(forceRefresh = true)
      val wdrReport = if (mode == DataSourceMode.INTERNET_ONLY) {
        null
      } else {
        CustomMeteoServerClient().testConnection(icao, config)
      }
      val skipInternet = mode == DataSourceMode.IP_ONLY &&
        !config.useAviationWeatherGov && !config.useNoaaTgftp && !config.useVatsimMetar
      val netReport = if (skipInternet) {
        null
      } else {
        com.example.network.AviationWeatherNetworkManager().testInternetConnectivity(icao, config)
      }
      val serverOk = when {
        mode == DataSourceMode.INTERNET_ONLY -> false
        wdrReport != null -> wdrReport.metarFound || wdrReport.reachable
        else -> false
      }
      val internetOk = netReport?.metarFound == true
      val wdrLine = if (wdrReport == null) {
        LocalizationManager.pick(
          lang,
          "WDR: Пропущен (активен режим «Только Интернет»)",
          "WDR: Skipped (Internet-only mode active)",
          "WDR: Geçildi («Diňe Internet» tertibi işjeň)",
        )
      } else {
        "WDR: ${wdrReport.summary}"
      }
      val netLine = if (netReport == null) {
        LocalizationManager.pick(
          lang,
          "Internet: Пропущен (интернет-источники отключены)",
          "Internet: Skipped (internet feeds disabled)",
          "Internet: Geçildi (internet çeşmeleri öçürilen)",
        )
      } else {
        "Internet: ${netReport.summary}"
      }
      val combined = CombinedConnectivityReport(
        serverOk = serverOk,
        internetOk = internetOk,
        summaryLines = listOf(
          "OS Proxy: ${osSnap.primaryDisplaySummary()}",
          wdrLine,
          netLine,
        ),
        logs = ((wdrReport?.logs ?: emptyList()) + (netReport?.logs ?: emptyList())).takeLast(12),
      )
      SwingUtilities.invokeLater { onResult(combined) }
    }
  }

  private fun buildMapStationList(
    activeStation: AirportStation,
    favoriteIcaos: List<String>,
  ): List<AirportStation> {
    val combined = LinkedHashMap<String, AirportStation>()
    AirportCatalog.presets.forEach { preset ->
      combined[preset.icao] = resolvedStationsByIcao[preset.icao] ?: preset
    }
    favoriteIcaos.forEach { raw ->
      val code = raw.trim().uppercase()
      if (code.length == 4 && code !in combined) {
        combined[code] = resolvedStationsByIcao[code] ?: AirportCatalog.findOrDefault(code)
      }
    }
    combined[activeStation.icao] = resolvedStationsByIcao[activeStation.icao] ?: activeStation
    return combined.values.toList()
  }

  private fun formatCacheTimestamp(epochMillis: Long): String {
    if (epochMillis <= 0L) return "--:--Z"
    val fmt = SimpleDateFormat("dd.MM HH:mm'Z'", Locale.US).apply {
      timeZone = TimeZone.getTimeZone("UTC")
    }
    return fmt.format(Date(epochMillis))
  }

  private fun appendLog(
    existing: List<LogEntry>,
    level: String,
    message: String,
    station: AirportStation,
  ): List<LogEntry> {
    val ts = AviationWeatherParser.currentUtcTimeString()
    return (listOf(LogEntry(ts, level, message)) + existing).take(60)
  }

  fun generateAiBriefing() {
    updateState { cur ->
      val text = AviationBriefingSynthesizer.buildPilotBriefing(
        station = cur.station,
        weather = cur.weather,
        runwayCalc = cur.primaryRunwayCalc,
        language = cur.appLanguage,
        windUnit = cur.windUnit,
      )
      cur.copy(
        aiSummaryText = text,
        isAiSummaryLoading = false,
        logs = appendLog(cur.logs, "AI", "Сводка пилота обновлена для ${cur.station.icao}", cur.station),
      )
    }
  }

  fun fetchRouteWeather(
    depIcaoInput: String,
    destIcaoInput: String,
    altIcaoInput: String? = null,
  ) {
    val icaos = listOfNotNull(depIcaoInput, destIcaoInput, altIcaoInput)
      .map { it.trim().uppercase() }
      .filter { it.length == 4 && it.all(Char::isLetterOrDigit) }
      .distinct()
    if (icaos.isEmpty()) return

    if (!autoFetch) {
      updateState { cur ->
        cur.copy(
          isRouteLoading = false,
          logs = appendLog(cur.logs, "ROUTE", "Маршрут ${icaos.joinToString("→")}: использованы локальные данные", cur.station),
        )
      }
      return
    }

    scope.launch {
      updateState { it.copy(isRouteLoading = true) }
      val serverCfg = state.serverConfig
      val lang = state.appLanguage
      val fetchedPairs = coroutineScope {
        icaos.map { code ->
          async {
            val st = withCustomRunways(resolvedStationsByIcao[code] ?: AirportCatalog.findOrDefault(code))
            code to repository.fetchLiveWeather(st, serverCfg, lang)
          }
        }.awaitAll()
      }
      val updatedMap = state.mapWeatherByIcao.toMutableMap()
      var okCount = 0
      fetchedPairs.forEach { (code, result) ->
        result.onSuccess { res ->
          okCount++
          resolvedStationsByIcao[code] = res.resolvedStation
          updatedMap[code] = res.weather
          runCatching { weatherCacheRepository.saveWeather(res.resolvedStation, res.weather) }
          recordWindObservation(code, res.weather)
          recordWeatherHistory(code, res.weather)
        }
      }
      updateState { cur ->
        cur.copy(
          isRouteLoading = false,
          mapWeatherByIcao = updatedMap.toMap(),
          logs = appendLog(cur.logs, "ROUTE", "Маршрут ${icaos.joinToString("→")}: загружено $okCount/${icaos.size}", cur.station),
        )
      }
    }
  }

  fun clearShiftLogs() {
    updateState { it.copy(shiftLogs = emptyList()) }
  }
}
