package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AirportCatalog
import com.example.data.AirportRunwaysSerializer
import com.example.data.AirportRunwaysStorage
import com.example.data.AutoRefreshInterval
import com.example.data.AviationWeatherRepository
import com.example.data.BackupManager
import com.example.data.BackupRestoreSummary
import com.example.data.DataSourceMode
import com.example.data.MeteotabloBackupPayload
import com.example.data.FavoriteAirportsStorage
import com.example.data.FavoriteRunwaysSerializer
import com.example.data.FavoriteRunwaysStorage
import com.example.data.InMemoryAirportRunwaysStorage
import com.example.data.InMemoryFavoriteRunwaysStorage
import com.example.data.InMemoryFavoriteStorage
import com.example.data.InMemorySavedRoutesStorage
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
import com.example.data.SavedRoutesStorage
import com.example.data.ServerConfig
import com.example.data.ServerConfigStorage
import com.example.data.UnitPreferences
import com.example.data.UnitPreferencesStorage
import com.example.data.WeatherAlertStorage
import com.example.data.WeatherCacheRepository
import com.example.data.WeatherHistoryStorage
import com.example.data.WeatherPresetStorage
import com.example.data.WindHistoryStorage
import com.example.diagnostics.CrashReporter
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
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
import com.example.model.SavedRoute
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
import com.example.location.LocationService
import com.example.location.NoOpLocationService
import com.example.network.NetworkProxyHelper
import com.example.notifications.LocalWeatherNotifier
import com.example.notifications.NoOpWeatherNotifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

data class MeteoUiState(
  val station: AirportStation,
  val selectedRunwayPairIndex: Int,
  val weather: DecodedWeather,
  val primaryRunwayCalc: RunwayCalculation,
  val reciprocalRunwayCalc: RunwayCalculation,
  val leftRunwayEndIndex: Int = 0,
  val rightRunwayEndIndex: Int = 1,
  val customLeftRunwayEnd: com.example.model.RunwayEndOption? = null,
  val customRightRunwayEnd: com.example.model.RunwayEndOption? = null,
  val isNightMode: Boolean = false,
  val themeMode: CockpitThemeMode = if (isNightMode) CockpitThemeMode.NIGHT_RED else CockpitThemeMode.DAY,
  val preferredNightTheme: CockpitThemeMode = CockpitThemeMode.NIGHT_RED,
  val autoThemeBySun: Boolean = false,
  val keepScreenAwake: Boolean = false,
  val cockpitDimLevel: Float = 0f,
  val routeCruiseTasOverrideKt: Int? = null,
  val appLanguage: AppLanguage = AppLanguage.RU,
  val isFullscreen: Boolean = false,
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
  val savedRoutes: List<SavedRoute> = emptyList(),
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
  val isCheckingFavorites: Boolean = false,
  val isLoading: Boolean = false,
  val metarFetchSeq: Long = 0L,
  val isDetectingLocation: Boolean = false,
  val detectedLocationSummary: String? = null,
  val isRefreshingMap: Boolean = false,
  val loadingMapIcao: String? = null,
  val mapStations: List<AirportStation> = AirportCatalog.presets,
  val mapWeatherByIcao: Map<String, DecodedWeather> = emptyMap(),
  val isOfflineCachedWeather: Boolean = false,
  val statusBanner: String? = null,
  val liveLocalClock: String = "--:--Z",
  val logs: List<LogEntry> = emptyList(),
  val shiftLogs: List<ShiftLogEntry> = emptyList(),
  val aiSummaryText: String? = null,
  val isAiSummaryLoading: Boolean = false,
  val aiSummaryError: String? = null,
  val isRouteLoading: Boolean = false,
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

  fun resolvedAutoRefreshInterval(): AutoRefreshInterval =
    AutoRefreshInterval.resolve(autoRefreshIntervalSeconds, autoRefreshIntervalMinutes)
}

class MeteoViewModel(
  private val favoriteStorage: FavoriteAirportsStorage = InMemoryFavoriteStorage(),
  private val serverConfigStorage: ServerConfigStorage = InMemoryServerConfigStorage(),
  private val presetStorage: WeatherPresetStorage = InMemoryWeatherPresetStorage(),
  private val alertStorage: WeatherAlertStorage = InMemoryWeatherAlertStorage(),
  private val windHistoryStorage: WindHistoryStorage = InMemoryWindHistoryStorage(),
  private val unitPreferencesStorage: UnitPreferencesStorage = InMemoryUnitPreferencesStorage(),
  private val weatherNotifier: LocalWeatherNotifier = NoOpWeatherNotifier,
  private val autoFetch: Boolean = true,
  private val weatherHistoryStorage: WeatherHistoryStorage = InMemoryWeatherHistoryStorage(),
  private val locationService: LocationService = NoOpLocationService,
  private val recentSearchesStorage: RecentSearchesStorage = InMemoryRecentSearchesStorage(),
  private val weatherCacheRepository: WeatherCacheRepository = InMemoryWeatherCacheRepository(),
  private val airportRunwaysStorage: AirportRunwaysStorage = InMemoryAirportRunwaysStorage(),
  private val repository: AviationWeatherRepository = AviationWeatherRepository(),
  private val clearV1Caches: Boolean = false,
  private val favoriteRunwaysStorage: FavoriteRunwaysStorage = InMemoryFavoriteRunwaysStorage(),
  private val savedRoutesStorage: SavedRoutesStorage = InMemorySavedRoutesStorage(),
) : ViewModel() {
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
  private val stationLockSeq = java.util.concurrent.atomic.AtomicLong(0L)
  private var activeFetchJob: Job? = null
  private var historyFetchJob: Job? = null
  private var autoRefreshJob: Job? = null
  private var multiAirportRefreshJob: Job? = null
  private var sigmetFetchJob: Job? = null
  private var notamFetchJob: Job? = null

  private val perAirportRunwayEnd = mutableMapOf<String, Int>()
  private val perAirportSurfaceCondition = mutableMapOf<String, String>()

  private val _uiState: MutableStateFlow<MeteoUiState>
  val uiState: StateFlow<MeteoUiState>

  init {
    val initialFavorites = favoriteStorage.loadFavorites()
    val initialFavoriteRunways = favoriteRunwaysStorage.loadFavoriteRunways()
    val initialSavedRoutes = savedRoutesStorage.loadRoutes()
    val initialRecentSearches = RecentSearchSerializer.normalizeIcaos(recentSearchesStorage.loadRecentSearches())
    val initialPresets = presetStorage.loadPresets()
    val initialServerConfig = serverConfigStorage.loadConfig()
    NetworkProxyHelper.updateActiveConfig(initialServerConfig)
    val initialAlertConfig = alertStorage.loadConfig()
    val initialAlerts = alertStorage.loadAlerts()
    val initialUnitPrefs = unitPreferencesStorage.loadPreferences()
    val initialLang = initialUnitPrefs.appLanguage
    perAirportRunwayEnd.clear()
    perAirportRunwayEnd.putAll(initialUnitPrefs.lastRunwayEndByIcao)
    perAirportSurfaceCondition.clear()
    perAirportSurfaceCondition.putAll(initialUnitPrefs.lastSurfaceByIcao)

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
    val defaultEnds = defaultStation.allRunwayEnds()
    val rememberedDefaultEnd = perAirportRunwayEnd[defaultStation.icao]?.takeIf { defaultEnds.isNotEmpty() }
      ?.coerceIn(0, defaultEnds.lastIndex) ?: 0
    val pair = defaultEnds.getOrNull(rememberedDefaultEnd)?.let { endOpt ->
      defaultStation.runways.getOrElse(endOpt.pairIndex) { defaultStation.runways.first() }
    } ?: defaultStation.runways.first()
    val (primaryCalc, reciprocalCalc) = if (rememberedDefaultEnd > 0 && defaultEnds.isNotEmpty()) {
      computeRunwayEndCalc(defaultEnds[rememberedDefaultEnd], initialWeather) to
        computeRunwayCalcs(pair, initialWeather).second
    } else {
      computeRunwayCalcs(pair, initialWeather)
    }
    val effectiveInitialAlertConfig = perAirportSurfaceCondition[defaultStation.icao]?.let { savedSurfaceId ->
      initialAlertConfig.copy(
        runwaySurfaceConditionId = com.example.model.RunwaySurfaceCondition.fromId(savedSurfaceId).id,
      )
    } ?: initialAlertConfig

    val initialTrend = currentTrendFor(defaultStation.icao)
    val initialHistory24h = currentHistory24hFor(defaultStation.icao)
    val initialHistorySnapshot = snapshotAllHistory24h()
    val initialQnhTrend = WeatherHistoryAnalyzer.buildQnhTrend(defaultStation.icao, initialHistory24h)
    val initialD3Icao = initialFavorites.firstOrNull() ?: defaultStation.icao
    val initialVfrMonitored = effectiveInitialAlertConfig.resolvedVfrMonitoredIcaos(initialFavorites)
    val initialRefreshInterval = initialUnitPrefs.resolvedAutoRefreshInterval()
    _uiState = MutableStateFlow(
      MeteoUiState(
        station = defaultStation,
        selectedRunwayPairIndex = defaultEnds.getOrNull(rememberedDefaultEnd)?.pairIndex ?: 0,
        leftRunwayEndIndex = rememberedDefaultEnd,
        weather = initialWeather,
        primaryRunwayCalc = primaryCalc,
        reciprocalRunwayCalc = reciprocalCalc,
        isNightMode = initialUnitPrefs.resolvedThemeMode().isNight,
        themeMode = initialUnitPrefs.resolvedThemeMode(),
        preferredNightTheme = initialUnitPrefs.preferredNightTheme.let { if (it.isNight) it else CockpitThemeMode.NIGHT_RED },
        autoThemeBySun = initialUnitPrefs.autoThemeBySun,
        keepScreenAwake = initialUnitPrefs.keepScreenAwake,
        cockpitDimLevel = initialUnitPrefs.cockpitDimLevel.coerceIn(0f, 0.70f),
        routeCruiseTasOverrideKt = initialUnitPrefs.routeCruiseTasOverrideKt,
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
        savedRoutes = initialSavedRoutes,
        recentSearches = initialRecentSearches,
        savedPresets = initialPresets,
        serverConfig = initialServerConfig,
        alertConfig = effectiveInitialAlertConfig,
        weatherAlerts = initialAlerts,
        windTrend = initialTrend,
        weatherHistory24h = initialHistory24h,
        weatherHistoryByIcaoMap = initialHistorySnapshot,
        selectedD3TrendIcao = initialD3Icao,
        qnhTrend24h = initialQnhTrend,
        mapStations = buildMapStationList(defaultStation, initialFavorites),
        liveLocalClock = initialWeather.receivedTimeLocal,
        logs = listOf(
          LogEntry(
            timestamp = initialWeather.receivedTimeLocal,
            level = "INFO",
            message = "Инициализация станции ${defaultStation.icao}",
          ),
        ),
      ),
    )
    uiState = _uiState.asStateFlow()

    weatherNotifier.syncBackgroundSchedule(
      enabled = initialAlertConfig.enabled,
      intervalMinutes = initialAlertConfig.checkIntervalMinutes,
      hasFavorites = initialFavorites.isNotEmpty() || initialVfrMonitored.isNotEmpty(),
    )
    syncCrashStationContext()

    startClockTicker()
    preloadCachedWeather()
    scheduleAutoRefreshLoop()
    if (autoFetch) {
      fetchLiveForStation(defaultStation)
      refreshCoreAndFavoriteAirportsNow(skipActiveStation = true)
      startFavoriteMonitorLoop()
    }
  }

  private fun preloadCachedWeather() {
    viewModelScope.launch {
      if (clearV1Caches) {
        runCatching { weatherCacheRepository.clearAll() }
        return@launch
      }
      val cachedAll = runCatching { weatherCacheRepository.getAllCachedWeather() }.getOrDefault(emptyMap())
      if (cachedAll.isEmpty()) return@launch
      val lang = _uiState.value.appLanguage
      val decodedMap = LinkedHashMap<String, DecodedWeather>()
      cachedAll.forEach { (icao, rec) ->
        val canonicalStation = canonicalizeStation(rec.station)
        resolvedStationsByIcao.putIfAbsent(icao, canonicalStation)
        decodedMap[icao] = rec.toDecodedWeather(isOfflineFallback = false, language = lang)
      }
      _uiState.update { state ->
        val mergedMap = decodedMap + state.mapWeatherByIcao
        val activeRec = cachedAll[state.station.icao]
        val shouldApplyActive = activeRec != null && state.weather.observationTimeUtc == "--:--Z"
        if (shouldApplyActive && activeRec != null) {
          val resolvedActiveStation = canonicalizeStation(activeRec.station)
          resolvedStationsByIcao[resolvedActiveStation.icao] = resolvedActiveStation
          val activeDecoded = activeRec.toDecodedWeather(isOfflineFallback = false, language = state.appLanguage)
          val pair = resolvedActiveStation.runways.getOrElse(state.selectedRunwayPairIndex) {
            resolvedActiveStation.runways.first()
          }
          val (pCalc, rCalc) = computeBoardRunwayCalcs(
            station = resolvedActiveStation,
            weather = activeDecoded,
            leftEndIdx = state.leftRunwayEndIndex,
            rightEndIdx = state.rightRunwayEndIndex,
            fallbackPair = pair,
          )
          state.copy(
            station = resolvedActiveStation,
            weather = activeDecoded,
            primaryRunwayCalc = pCalc,
            reciprocalRunwayCalc = rCalc,
            isOfflineCachedWeather = !autoFetch,
            mapStations = buildMapStationList(resolvedActiveStation, state.favoriteIcaos),
            mapWeatherByIcao = mergedMap,
            logs = appendLog(state.logs, "INFO", "Загружен локальный кэш Room для ${resolvedActiveStation.icao}"),
          )
        } else {
          state.copy(
            mapStations = buildMapStationList(state.station, state.favoriteIcaos),
            mapWeatherByIcao = mergedMap,
          )
        }
      }
    }
  }

  private fun startClockTicker() {
    viewModelScope.launch {
      while (true) {
        delay(15_000L)
        val nowUtc = AviationWeatherParser.currentUtcTimeString()
        _uiState.update { it.copy(liveLocalClock = nowUtc) }
      }
    }
  }

  private fun scheduleAutoRefreshLoop() {
    autoRefreshJob?.cancel()
    val stateSnapshot = _uiState.value
    if (!stateSnapshot.autoRefreshEnabled) {
      _uiState.update { it.copy(nextAutoRefreshEpochMs = null) }
      return
    }
    val initialInterval = stateSnapshot.resolvedAutoRefreshInterval()
    val initialDeadline = System.currentTimeMillis() + initialInterval.millis
    _uiState.update { it.copy(nextAutoRefreshEpochMs = initialDeadline) }
    if (!autoFetch) return
    autoRefreshJob = viewModelScope.launch {
      while (true) {
        val currentInterval = _uiState.value.resolvedAutoRefreshInterval()
        val delayMs = currentInterval.millis
        _uiState.update { it.copy(nextAutoRefreshEpochMs = System.currentTimeMillis() + delayMs) }
        delay(delayMs)
        if (_uiState.value.autoRefreshEnabled) {
          fetchLiveForStation(_uiState.value.station)
          refreshCoreAndFavoriteAirportsNow(skipActiveStation = true)
        }
      }
    }
  }

  private fun startFavoriteMonitorLoop() {
    viewModelScope.launch {
      while (true) {
        val intervalMin = _uiState.value.alertConfig.checkIntervalMinutes.coerceIn(5, 120)
        delay(intervalMin * 60_000L)
        if (_uiState.value.alertConfig.enabled) {
          refreshCoreAndFavoriteAirportsNow(skipActiveStation = false)
        }
      }
    }
  }

  fun toggleNightMode() {
    _uiState.update { state ->
      val nextTheme = if (state.isNightMode) {
        CockpitThemeMode.DAY
      } else {
        state.preferredNightTheme.let { if (it.isNight) it else CockpitThemeMode.NIGHT_RED }
      }
      val nextNightPref = if (nextTheme.isNight) nextTheme else state.preferredNightTheme
      persistPreferences(
        windUnit = state.windUnit,
        pressureUnit = state.pressureUnit,
        autoRefreshEnabled = state.autoRefreshEnabled,
        autoRefreshIntervalMinutes = state.autoRefreshIntervalMinutes,
        isNightMode = nextTheme.isNight,
        cloudAltitudeUnit = state.cloudAltitudeUnit,
        visibilityUnit = state.visibilityUnit,
        themeMode = nextTheme,
        preferredNightTheme = nextNightPref,
        appLanguage = state.appLanguage,
      )
      state.copy(
        isNightMode = nextTheme.isNight,
        themeMode = nextTheme,
        preferredNightTheme = nextNightPref,
        logs = appendLog(
          state.logs,
          "UI",
          if (nextTheme.isNight) "Включен ночной кокпит (${nextTheme.labelRu})" else "Включен дневной кокпит (Day)",
        ),
      )
    }
  }

  fun setNightMode(nightMode: Boolean) {
    val targetTheme = if (nightMode) {
      _uiState.value.preferredNightTheme.let { if (it.isNight) it else CockpitThemeMode.NIGHT_RED }
    } else {
      CockpitThemeMode.DAY
    }
    setThemeMode(targetTheme)
  }

  fun setThemeMode(mode: CockpitThemeMode) {
    _uiState.update { state ->
      if (state.themeMode == mode) return@update state
      val nextNightPref = if (mode.isNight) mode else state.preferredNightTheme
      persistPreferences(
        windUnit = state.windUnit,
        pressureUnit = state.pressureUnit,
        autoRefreshEnabled = state.autoRefreshEnabled,
        autoRefreshIntervalMinutes = state.autoRefreshIntervalMinutes,
        isNightMode = mode.isNight,
        cloudAltitudeUnit = state.cloudAltitudeUnit,
        visibilityUnit = state.visibilityUnit,
        themeMode = mode,
        preferredNightTheme = nextNightPref,
        appLanguage = state.appLanguage,
      )
      state.copy(
        isNightMode = mode.isNight,
        themeMode = mode,
        preferredNightTheme = nextNightPref,
        logs = appendLog(state.logs, "UI", "Тема интерфейса: ${mode.labelRu}"),
      )
    }
  }

  fun setAutoThemeBySun(enabled: Boolean, nowMillis: Long = System.currentTimeMillis()) {
    _uiState.update { state ->
      val nextTheme = if (enabled) {
        val isDay = com.example.domain.SolarCalculator.isDaytimeUtc(
          latitude = state.station.latitude,
          longitude = state.station.longitude,
          nowMillis = nowMillis,
        )
        if (isDay) CockpitThemeMode.DAY else state.preferredNightTheme.let { if (it.isNight) it else CockpitThemeMode.NIGHT_RED }
      } else {
        state.themeMode
      }
      persistPreferences(
        windUnit = state.windUnit,
        pressureUnit = state.pressureUnit,
        autoRefreshEnabled = state.autoRefreshEnabled,
        autoRefreshIntervalMinutes = state.autoRefreshIntervalMinutes,
        isNightMode = nextTheme.isNight,
        cloudAltitudeUnit = state.cloudAltitudeUnit,
        visibilityUnit = state.visibilityUnit,
        themeMode = nextTheme,
        preferredNightTheme = state.preferredNightTheme,
        appLanguage = state.appLanguage,
        autoRefreshIntervalSeconds = state.autoRefreshIntervalSeconds,
        autoThemeBySun = enabled,
        keepScreenAwake = state.keepScreenAwake,
      )
      state.copy(
        autoThemeBySun = enabled,
        themeMode = nextTheme,
        isNightMode = nextTheme.isNight,
        logs = appendLog(
          state.logs,
          "UI",
          if (enabled) "Автосмена темы по восходу/закату включена (${state.station.icao})" else "Автосмена темы отключена",
        ),
      )
    }
  }

  fun applySunBasedThemeIfEnabled(nowMillis: Long = System.currentTimeMillis()) {
    val state = _uiState.value
    if (!state.autoThemeBySun) return
    val isDay = com.example.domain.SolarCalculator.isDaytimeUtc(
      latitude = state.station.latitude,
      longitude = state.station.longitude,
      nowMillis = nowMillis,
    )
    val desired = if (isDay) {
      CockpitThemeMode.DAY
    } else {
      state.preferredNightTheme.let { if (it.isNight) it else CockpitThemeMode.NIGHT_RED }
    }
    if (desired != state.themeMode) {
      setThemeMode(desired)
    }
  }

  fun setKeepScreenAwake(enabled: Boolean) {
    _uiState.update { state ->
      if (state.keepScreenAwake == enabled) return@update state
      persistPreferences(
        windUnit = state.windUnit,
        pressureUnit = state.pressureUnit,
        autoRefreshEnabled = state.autoRefreshEnabled,
        autoRefreshIntervalMinutes = state.autoRefreshIntervalMinutes,
        isNightMode = state.isNightMode,
        cloudAltitudeUnit = state.cloudAltitudeUnit,
        visibilityUnit = state.visibilityUnit,
        themeMode = state.themeMode,
        preferredNightTheme = state.preferredNightTheme,
        appLanguage = state.appLanguage,
        autoRefreshIntervalSeconds = state.autoRefreshIntervalSeconds,
        autoThemeBySun = state.autoThemeBySun,
        keepScreenAwake = enabled,
      )
      state.copy(
        keepScreenAwake = enabled,
        logs = appendLog(
          state.logs,
          "UI",
          if (enabled) "Экран не гаснет (режим дежурного табло)" else "Автоблокировка экрана восстановлена",
        ),
      )
    }
  }

  fun setCockpitDimLevel(level: Float) {
    val clamped = level.coerceIn(0f, 0.70f)
    _uiState.update { state ->
      if (kotlin.math.abs(state.cockpitDimLevel - clamped) < 0.005f) return@update state
      persistPreferences(
        windUnit = state.windUnit,
        pressureUnit = state.pressureUnit,
        autoRefreshEnabled = state.autoRefreshEnabled,
        autoRefreshIntervalMinutes = state.autoRefreshIntervalMinutes,
        isNightMode = state.isNightMode,
        cloudAltitudeUnit = state.cloudAltitudeUnit,
        visibilityUnit = state.visibilityUnit,
        themeMode = state.themeMode,
        preferredNightTheme = state.preferredNightTheme,
        appLanguage = state.appLanguage,
        autoRefreshIntervalSeconds = state.autoRefreshIntervalSeconds,
        autoThemeBySun = state.autoThemeBySun,
        keepScreenAwake = state.keepScreenAwake,
        cockpitDimLevel = clamped,
      )
      state.copy(cockpitDimLevel = clamped)
    }
  }

  fun setRouteCruiseTasOverride(tasKt: Int?) {
    val sanitized = tasKt?.coerceIn(SavedRoute.MIN_TAS_KT, SavedRoute.MAX_TAS_KT)
    _uiState.update { state ->
      if (state.routeCruiseTasOverrideKt == sanitized) return@update state
      persistPreferences(
        windUnit = state.windUnit,
        pressureUnit = state.pressureUnit,
        autoRefreshEnabled = state.autoRefreshEnabled,
        autoRefreshIntervalMinutes = state.autoRefreshIntervalMinutes,
        routeCruiseTasOverrideKt = sanitized,
      )
      state.copy(routeCruiseTasOverrideKt = sanitized)
    }
  }

  fun saveRoute(name: String, waypoints: List<String>, cruiseTasKt: Int? = _uiState.value.routeCruiseTasOverrideKt) {
    val cleanWaypoints = SavedRoute.normalizeWaypoints(waypoints)
    if (cleanWaypoints.size < 2) return
    val sanitizedTas = cruiseTasKt?.coerceIn(SavedRoute.MIN_TAS_KT, SavedRoute.MAX_TAS_KT)
    val cleanName = name.trim().ifBlank { cleanWaypoints.joinToString(" → ") }
    val id = SavedRoute.buildId(cleanWaypoints, sanitizedTas)
    val newRoute = SavedRoute(
      id = id,
      name = cleanName,
      waypoints = cleanWaypoints,
      cruiseTasKt = sanitizedTas,
      createdAtMillis = System.currentTimeMillis(),
    )
    _uiState.update { state ->
      val updated = (listOf(newRoute) + state.savedRoutes.filterNot { it.id == id }).take(25)
      savedRoutesStorage.saveRoutes(updated)
      state.copy(
        savedRoutes = updated,
        logs = appendLog(
          state.logs,
          "INFO",
          LocalizationManager.pick(
            state.appLanguage,
            "Сохранён маршрут: $cleanName",
            "Saved route: $cleanName",
            "Ýatda saklanan ugur: $cleanName",
          ),
        ),
      )
    }
  }

  fun deleteSavedRoute(routeId: String) {
    _uiState.update { state ->
      val updated = state.savedRoutes.filterNot { it.id == routeId }
      if (updated.size == state.savedRoutes.size) return@update state
      savedRoutesStorage.saveRoutes(updated)
      state.copy(savedRoutes = updated)
    }
  }

  fun setAppLanguage(language: AppLanguage) {
    _uiState.update { state ->
      if (state.appLanguage == language) return@update state
      persistPreferences(
        windUnit = state.windUnit,
        pressureUnit = state.pressureUnit,
        autoRefreshEnabled = state.autoRefreshEnabled,
        autoRefreshIntervalMinutes = state.autoRefreshIntervalMinutes,
        isNightMode = state.isNightMode,
        cloudAltitudeUnit = state.cloudAltitudeUnit,
        visibilityUnit = state.visibilityUnit,
        themeMode = state.themeMode,
        preferredNightTheme = state.preferredNightTheme,
        appLanguage = language,
      )
      val curWx = state.weather
      val isPlaceholder = curWx.observationTimeUtc == "--:--Z" ||
        curWx.rawMetar.contains("--:--Z") ||
        curWx.rawMetar.isBlank()
      val reparsedWx = if (isPlaceholder) {
        repository.createEmptyWeather(
          station = state.station,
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
          station = state.station,
          sourceLabel = curWx.sourceLabel,
          language = language,
        )
      }
      val reparsedMap = state.mapWeatherByIcao.mapValues { (icao, wx) ->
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
      val (pCalc, rCalc) = computeBoardRunwayCalcs(
        station = state.station,
        weather = reparsedWx,
        leftEndIdx = state.leftRunwayEndIndex,
        rightEndIdx = state.rightRunwayEndIndex,
        fallbackPair = state.activeRunwayPair,
      )
      state.copy(
        appLanguage = language,
        weather = reparsedWx,
        primaryRunwayCalc = pCalc,
        reciprocalRunwayCalc = rCalc,
        mapWeatherByIcao = reparsedMap,
        logs = appendLog(state.logs, "UI", "Язык / Language / Dil: ${language.label}"),
      )
    }
  }

  fun toggleAppLanguage() {
    setAppLanguage(_uiState.value.appLanguage.next())
  }

  fun toggleFullscreen() {
    _uiState.update { state ->
      state.copy(isFullscreen = !state.isFullscreen)
    }
  }

  private fun persistPreferences(
    windUnit: WindSpeedUnit,
    pressureUnit: PressureUnit,
    autoRefreshEnabled: Boolean,
    autoRefreshIntervalMinutes: Int,
    isNightMode: Boolean = _uiState.value.isNightMode,
    cloudAltitudeUnit: CloudAltitudeUnit = _uiState.value.cloudAltitudeUnit,
    visibilityUnit: VisibilityUnit = _uiState.value.visibilityUnit,
    themeMode: CockpitThemeMode = _uiState.value.themeMode,
    preferredNightTheme: CockpitThemeMode = _uiState.value.preferredNightTheme,
    appLanguage: AppLanguage = _uiState.value.appLanguage,
    autoRefreshIntervalSeconds: Int = _uiState.value.autoRefreshIntervalSeconds,
    autoThemeBySun: Boolean = _uiState.value.autoThemeBySun,
    keepScreenAwake: Boolean = _uiState.value.keepScreenAwake,
    cockpitDimLevel: Float = _uiState.value.cockpitDimLevel,
    routeCruiseTasOverrideKt: Int? = _uiState.value.routeCruiseTasOverrideKt,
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
        autoThemeBySun = autoThemeBySun,
        keepScreenAwake = keepScreenAwake,
        lastRunwayEndByIcao = perAirportRunwayEnd.toMap(),
        lastSurfaceByIcao = perAirportSurfaceCondition.toMap(),
        cockpitDimLevel = cockpitDimLevel.coerceIn(0f, 0.70f),
        routeCruiseTasOverrideKt = routeCruiseTasOverrideKt?.coerceIn(SavedRoute.MIN_TAS_KT, SavedRoute.MAX_TAS_KT),
      ),
    )
  }

  fun toggleWindUnit() {
    _uiState.update { state ->
      val next = UnitConverter.cycleWindUnit(state.windUnit)
      persistPreferences(
        next,
        state.pressureUnit,
        state.autoRefreshEnabled,
        state.autoRefreshIntervalMinutes,
        state.isNightMode,
        state.cloudAltitudeUnit,
        state.visibilityUnit,
      )
      state.copy(
        windUnit = next,
        logs = appendLog(state.logs, "UI", "Единицы ветра: ${next.label}"),
      )
    }
  }

  fun setWindUnit(unit: WindSpeedUnit) {
    _uiState.update { state ->
      if (state.windUnit == unit) return@update state
      persistPreferences(
        unit,
        state.pressureUnit,
        state.autoRefreshEnabled,
        state.autoRefreshIntervalMinutes,
        state.isNightMode,
        state.cloudAltitudeUnit,
        state.visibilityUnit,
      )
      state.copy(
        windUnit = unit,
        logs = appendLog(state.logs, "UI", "Единицы ветра: ${unit.label}"),
      )
    }
  }

  fun togglePressureUnit() {
    _uiState.update { state ->
      val next = UnitConverter.cyclePressureUnit(state.pressureUnit)
      persistPreferences(
        state.windUnit,
        next,
        state.autoRefreshEnabled,
        state.autoRefreshIntervalMinutes,
        state.isNightMode,
        state.cloudAltitudeUnit,
        state.visibilityUnit,
      )
      state.copy(
        pressureUnit = next,
        logs = appendLog(state.logs, "UI", "Единицы давления: ${next.label}"),
      )
    }
  }

  fun toggleCloudAltitudeUnit() {
    _uiState.update { state ->
      val next = UnitConverter.cycleCloudAltitudeUnit(state.cloudAltitudeUnit)
      persistPreferences(
        state.windUnit,
        state.pressureUnit,
        state.autoRefreshEnabled,
        state.autoRefreshIntervalMinutes,
        state.isNightMode,
        next,
        state.visibilityUnit,
      )
      state.copy(
        cloudAltitudeUnit = next,
        logs = appendLog(state.logs, "UI", "Высота облаков: ${next.label}"),
      )
    }
  }

  fun setCloudAltitudeUnit(unit: CloudAltitudeUnit) {
    _uiState.update { state ->
      if (state.cloudAltitudeUnit == unit) return@update state
      persistPreferences(
        state.windUnit,
        state.pressureUnit,
        state.autoRefreshEnabled,
        state.autoRefreshIntervalMinutes,
        state.isNightMode,
        unit,
        state.visibilityUnit,
      )
      state.copy(
        cloudAltitudeUnit = unit,
        logs = appendLog(state.logs, "UI", "Высота облаков: ${unit.label}"),
      )
    }
  }

  fun toggleVisibilityUnit() {
    _uiState.update { state ->
      val next = UnitConverter.cycleVisibilityUnit(state.visibilityUnit)
      persistPreferences(
        state.windUnit,
        state.pressureUnit,
        state.autoRefreshEnabled,
        state.autoRefreshIntervalMinutes,
        state.isNightMode,
        state.cloudAltitudeUnit,
        next,
      )
      state.copy(
        visibilityUnit = next,
        logs = appendLog(state.logs, "UI", "Единицы видимости: ${next.label}"),
      )
    }
  }

  fun setVisibilityUnit(unit: VisibilityUnit) {
    _uiState.update { state ->
      if (state.visibilityUnit == unit) return@update state
      persistPreferences(
        state.windUnit,
        state.pressureUnit,
        state.autoRefreshEnabled,
        state.autoRefreshIntervalMinutes,
        state.isNightMode,
        state.cloudAltitudeUnit,
        unit,
      )
      state.copy(
        visibilityUnit = unit,
        logs = appendLog(state.logs, "UI", "Единицы видимости: ${unit.label}"),
      )
    }
  }

  fun applyUnitSystem(system: UnitSystem) {
    _uiState.update { state ->
      if (state.windUnit == system.windUnit &&
        state.pressureUnit == system.pressureUnit &&
        state.cloudAltitudeUnit == system.cloudAltitudeUnit &&
        state.visibilityUnit == system.visibilityUnit
      ) {
        return@update state
      }
      persistPreferences(
        system.windUnit,
        system.pressureUnit,
        state.autoRefreshEnabled,
        state.autoRefreshIntervalMinutes,
        state.isNightMode,
        system.cloudAltitudeUnit,
        system.visibilityUnit,
      )
      CrashReporter.log("UnitSystem changed to ${system.name}")
      state.copy(
        windUnit = system.windUnit,
        pressureUnit = system.pressureUnit,
        cloudAltitudeUnit = system.cloudAltitudeUnit,
        visibilityUnit = system.visibilityUnit,
        logs = appendLog(state.logs, "UI", "Система единиц: ${system.displayName}"),
      )
    }
  }

  fun setAutoRefreshEnabled(enabled: Boolean) {
    _uiState.update { state ->
      if (state.autoRefreshEnabled == enabled) return@update state
      val interval = state.resolvedAutoRefreshInterval()
      persistPreferences(
        windUnit = state.windUnit,
        pressureUnit = state.pressureUnit,
        autoRefreshEnabled = enabled,
        autoRefreshIntervalMinutes = interval.minutes,
        isNightMode = state.isNightMode,
        cloudAltitudeUnit = state.cloudAltitudeUnit,
        visibilityUnit = state.visibilityUnit,
        themeMode = state.themeMode,
        preferredNightTheme = state.preferredNightTheme,
        appLanguage = state.appLanguage,
        autoRefreshIntervalSeconds = interval.seconds,
      )
      val intervalLabel = interval.localizedDescriptionLabel(state.appLanguage)
      val msg = if (enabled) {
        "Автообновление включено ($intervalLabel)"
      } else {
        "Автообновление отключено"
      }
      state.copy(
        autoRefreshEnabled = enabled,
        logs = appendLog(state.logs, "NET", msg),
      )
    }
    scheduleAutoRefreshLoop()
  }

  fun setAutoRefreshInterval(interval: AutoRefreshInterval) {
    setAutoRefreshInterval(interval.stateCode)
  }

  fun setAutoRefreshInterval(minutes: Int) {
    val interval = AutoRefreshInterval.fromMinutes(minutes)
    _uiState.update { state ->
      if (state.autoRefreshIntervalMinutes == interval.minutes &&
        state.autoRefreshIntervalSeconds == interval.seconds
      ) {
        return@update state
      }
      persistPreferences(
        windUnit = state.windUnit,
        pressureUnit = state.pressureUnit,
        autoRefreshEnabled = state.autoRefreshEnabled,
        autoRefreshIntervalMinutes = interval.minutes,
        isNightMode = state.isNightMode,
        cloudAltitudeUnit = state.cloudAltitudeUnit,
        visibilityUnit = state.visibilityUnit,
        themeMode = state.themeMode,
        preferredNightTheme = state.preferredNightTheme,
        appLanguage = state.appLanguage,
        autoRefreshIntervalSeconds = interval.seconds,
      )
      state.copy(
        autoRefreshIntervalMinutes = interval.minutes,
        autoRefreshIntervalSeconds = interval.seconds,
        logs = appendLog(state.logs, "NET", "Интервал автообновления: ${interval.localizedDescriptionLabel(state.appLanguage)}"),
      )
    }
    scheduleAutoRefreshLoop()
  }

  fun toggleFavorite(icao: String = _uiState.value.station.icao) {
    val clean = icao.trim().uppercase()
    if (clean.length != 4) return
    _uiState.update { state ->
      val updated = if (clean in state.favoriteIcaos) {
        state.favoriteIcaos.filterNot { it == clean }
      } else {
        (state.favoriteIcaos + clean).distinct()
      }
      favoriteStorage.saveFavorites(updated)
      weatherNotifier.syncBackgroundSchedule(
        enabled = state.alertConfig.enabled,
        intervalMinutes = state.alertConfig.checkIntervalMinutes,
        hasFavorites = updated.isNotEmpty(),
      )
      val msg = if (clean in updated) "Добавлено в избранное: $clean" else "Удалено из избранного: $clean"
      state.copy(
        favoriteIcaos = updated,
        mapStations = buildMapStationList(state.station, updated),
        logs = appendLog(state.logs, "INFO", msg),
      )
    }
  }

  fun addFavorite(icao: String, selectAfterAdd: Boolean = false) {
    val clean = icao.trim().uppercase()
    if (clean.length != 4 || !clean.all { it.isLetter() }) return
    _uiState.update { state ->
      val updated = (state.favoriteIcaos + clean).distinct()
      favoriteStorage.saveFavorites(updated)
      weatherNotifier.syncBackgroundSchedule(
        enabled = state.alertConfig.enabled,
        intervalMinutes = state.alertConfig.checkIntervalMinutes,
        hasFavorites = updated.isNotEmpty(),
      )
      state.copy(
        favoriteIcaos = updated,
        mapStations = buildMapStationList(state.station, updated),
        logs = appendLog(state.logs, "INFO", "Аэропорт $clean сохранён в избранное"),
      )
    }
    if (selectAfterAdd) {
      selectStation(clean)
    }
  }

  fun removeFavorite(icao: String) {
    val clean = icao.trim().uppercase()
    _uiState.update { state ->
      val updated = state.favoriteIcaos.filterNot { it == clean }
      favoriteStorage.saveFavorites(updated)
      weatherNotifier.syncBackgroundSchedule(
        enabled = state.alertConfig.enabled,
        intervalMinutes = state.alertConfig.checkIntervalMinutes,
        hasFavorites = updated.isNotEmpty(),
      )
      state.copy(
        favoriteIcaos = updated,
        mapStations = buildMapStationList(state.station, updated),
        logs = appendLog(state.logs, "INFO", "Удалено из избранного: $clean"),
      )
    }
  }

  fun addFavoriteRunway(
    icao: String = _uiState.value.station.icao,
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
    _uiState.update { state ->
      val updated = (listOf(entry) + state.favoriteRunways.filterNot { it.id == entry.id }).distinctBy { it.id }
      favoriteRunwaysStorage.saveFavoriteRunways(updated)
      state.copy(
        favoriteRunways = updated,
        logs = appendLog(state.logs, "INFO", "Избранная ВПП сохранена: ${entry.localizedChipLabel(state.appLanguage)}"),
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
    val existing = _uiState.value.favoriteRunways.firstOrNull { it.id == id } ?: return false
    val rebuilt = FavoriteRunwaysSerializer.createNormalized(
      icaoInput = existing.icao,
      designatorInput = designator,
      headingDegInput = headingDeg,
      noteInput = note,
      addedAtMillis = existing.addedAtMillis,
    ) ?: return false
    _uiState.update { state ->
      val updated = state.favoriteRunways.map { if (it.id == id) rebuilt else it }.distinctBy { it.id }
      favoriteRunwaysStorage.saveFavoriteRunways(updated)
      state.copy(
        favoriteRunways = updated,
        logs = appendLog(state.logs, "INFO", "Обновлена избранная ВПП: ${rebuilt.localizedChipLabel(state.appLanguage)}"),
      )
    }
    return true
  }

  fun removeFavoriteRunway(id: String) {
    _uiState.update { state ->
      val removed = state.favoriteRunways.firstOrNull { it.id == id } ?: return@update state
      val updated = state.favoriteRunways.filterNot { it.id == id }
      favoriteRunwaysStorage.saveFavoriteRunways(updated)
      state.copy(
        favoriteRunways = updated,
        logs = appendLog(state.logs, "INFO", "Удалена избранная ВПП: ${removed.localizedChipLabel(state.appLanguage)}"),
      )
    }
  }

  fun toggleActiveRunwayFavorite() {
    val state = _uiState.value
    val pair = state.activeRunwayPair
    val existing = state.favoriteRunways.firstOrNull { fav ->
      fav.icao.equals(state.station.icao, ignoreCase = true) && (
        (fav.designator.equals(pair.primaryDesignator, ignoreCase = true) && fav.normalizedHeading() == pair.primaryHeadingDeg) ||
          (fav.designator.equals(pair.reciprocalDesignator, ignoreCase = true) && fav.normalizedHeading() == pair.reciprocalHeadingDeg)
        )
    }
    if (existing != null) {
      removeFavoriteRunway(existing.id)
    } else {
      addFavoriteRunway(
        icao = state.station.icao,
        designator = pair.primaryDesignator,
        headingDeg = pair.primaryHeadingDeg,
      )
    }
  }

  fun selectFavoriteRunway(id: String) {
    val current = _uiState.value
    val fav = current.favoriteRunways.firstOrNull { it.id == id } ?: return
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

    val sameStation = current.station.icao.equals(targetIcao, ignoreCase = true)
    if (sameStation) {
      _uiState.update { state ->
        val safeIdx = matchedIdx.coerceIn(0, targetStation.runways.lastIndex)
        val (pCalc, rCalc) = computeRunwayCalcs(targetStation.runways[safeIdx], state.weather)
        state.copy(
          station = targetStation,
          selectedRunwayPairIndex = safeIdx,
          leftRunwayEndIndex = safeIdx * 2,
          rightRunwayEndIndex = safeIdx * 2 + 1,
          customLeftRunwayEnd = null,
          customRightRunwayEnd = null,
          primaryRunwayCalc = pCalc,
          reciprocalRunwayCalc = rCalc,
          mapStations = buildMapStationList(targetStation, state.favoriteIcaos),
          logs = appendLog(state.logs, "INFO", "Выбрана избранная ВПП ${fav.localizedChipLabel(state.appLanguage)}"),
        )
      }
      return
    }

    val lockSeq = stationLockSeq.incrementAndGet()
    activeFetchJob?.cancel()
    historyFetchJob?.cancel()
    notamFetchJob?.cancel()
    val cachedWeather = current.mapWeatherByIcao[targetIcao]
    val curLang = current.appLanguage
    val baseWeather = cachedWeather ?: repository.createEmptyWeather(
      station = targetStation,
      sourceLabel = if (autoFetch) {
        LocalizationManager.pick(curLang, "загрузка с сервера...", "fetching from server...", "serwerden ýüklenýär...")
      } else {
        LocalizationManager.pick(curLang, "ожидание обновления", "awaiting update", "täzelenmä garaşylýar")
      },
      language = curLang,
    )
    val safeIdx = matchedIdx.coerceIn(0, targetStation.runways.lastIndex)
    val (pCalc, rCalc) = computeRunwayCalcs(targetStation.runways[safeIdx], baseWeather)
    val nextHistory = currentHistory24hFor(targetIcao)
    _uiState.update { state ->
      val updatedRecent = RecentSearchSerializer.recordQuery(state.recentSearches, targetIcao)
      recentSearchesStorage.saveRecentSearches(updatedRecent)
      state.copy(
        station = targetStation,
        selectedRunwayPairIndex = safeIdx,
        leftRunwayEndIndex = safeIdx * 2,
        rightRunwayEndIndex = safeIdx * 2 + 1,
        customLeftRunwayEnd = null,
        customRightRunwayEnd = null,
        weather = baseWeather,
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
        mapStations = buildMapStationList(targetStation, state.favoriteIcaos),
        isOfflineCachedWeather = false,
        liveLocalClock = baseWeather.receivedTimeLocal,
        statusBanner = null,
        logs = appendLog(state.logs, "INFO", "Выбрана избранная ВПП ${fav.localizedChipLabel(state.appLanguage)}"),
      )
    }
    syncCrashStationContext()
    if (cachedWeather == null) {
      viewModelScope.launch {
        val cachedRec = runCatching { weatherCacheRepository.getCachedWeather(targetIcao) }.getOrNull()
        if (cachedRec != null) {
          val resolvedStation = canonicalizeStation(cachedRec.station)
          resolvedStationsByIcao[targetIcao] = resolvedStation
          _uiState.update { cur ->
            val decoded = cachedRec.toDecodedWeather(isOfflineFallback = !autoFetch, language = cur.appLanguage)
            val updatedMap = cur.mapWeatherByIcao + (targetIcao to decoded)
            if (stationLockSeq.get() == lockSeq &&
              cur.station.icao.equals(targetIcao, ignoreCase = true) &&
              cur.weather.observationTimeUtc == "--:--Z"
            ) {
              val pair = resolvedStation.runways.getOrElse(cur.selectedRunwayPairIndex) {
                resolvedStation.runways.first()
              }
              val (pC, rC) = computeBoardRunwayCalcs(
                resolvedStation,
                decoded,
                cur.leftRunwayEndIndex,
                cur.rightRunwayEndIndex,
                pair,
                cur.customLeftRunwayEnd,
                cur.customRightRunwayEnd,
              )
              cur.copy(
                station = resolvedStation,
                weather = decoded,
                primaryRunwayCalc = pC,
                reciprocalRunwayCalc = rC,
                isOfflineCachedWeather = !autoFetch,
                mapWeatherByIcao = updatedMap,
              )
            } else {
              cur.copy(mapWeatherByIcao = updatedMap)
            }
          }
        }
      }
    }
    if (autoFetch) {
      fetchLiveForStation(targetStation)
    }
  }

  fun saveCurrentSetup(customName: String? = null) {
    _uiState.update { state ->
      val pair = state.activeRunwayPair
      val runwayLabel = "${pair.primaryDesignator}/${pair.reciprocalDesignator}"
      val id = SavedWeatherPreset.buildId(
        icao = state.station.icao,
        runwayPairIndex = state.selectedRunwayPairIndex,
        windUnit = state.windUnit,
        pressureUnit = state.pressureUnit,
      )
      val label = customName?.trim()?.takeIf { it.isNotBlank() }
        ?: SavedWeatherPreset.defaultLabel(state.station.icao, runwayLabel, state.windUnit, state.pressureUnit)
      val preset = SavedWeatherPreset(
        id = id,
        name = label,
        icao = state.station.icao,
        runwayPairIndex = state.selectedRunwayPairIndex,
        runwayLabel = runwayLabel,
        windUnit = state.windUnit,
        pressureUnit = state.pressureUnit,
        sourceMode = state.serverConfig.resolvedMode(),
      )
      val updated = (listOf(preset) + state.savedPresets.filterNot { it.id == id }).distinctBy { it.id }
      presetStorage.savePresets(updated)
      state.copy(
        savedPresets = updated,
        logs = appendLog(state.logs, "INFO", "Сохранён профиль: $label"),
      )
    }
  }

  fun applySavedPreset(presetId: String) {
    val target = _uiState.value.savedPresets.firstOrNull { it.id == presetId } ?: return
    val station = withCustomRunways(AirportCatalog.findOrDefault(target.icao))
    val safeRunwayIdx = target.runwayPairIndex.coerceIn(0, station.runways.lastIndex)
    val current = _uiState.value
    val nextServerConfig = target.sourceMode?.let { mode ->
      val cfg = current.serverConfig.withMode(mode)
      serverConfigStorage.saveConfig(cfg)
      NetworkProxyHelper.updateActiveConfig(cfg)
      cfg
    } ?: current.serverConfig

    val sameStation = current.station.icao.equals(station.icao, ignoreCase = true)
    if (!sameStation) {
      stationLockSeq.incrementAndGet()
      activeFetchJob?.cancel()
      historyFetchJob?.cancel()
      notamFetchJob?.cancel()
    }
    val baseWeather = if (sameStation) {
      current.weather
    } else {
      val lang = current.appLanguage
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
    _uiState.update { state ->
      state.copy(
        station = station,
        selectedRunwayPairIndex = safeRunwayIdx,
        leftRunwayEndIndex = safeRunwayIdx * 2,
        rightRunwayEndIndex = safeRunwayIdx * 2 + 1,
        windUnit = target.windUnit,
        pressureUnit = target.pressureUnit,
        serverConfig = nextServerConfig,
        weather = baseWeather,
        primaryRunwayCalc = pCalc,
        reciprocalRunwayCalc = rCalc,
        windTrend = currentTrendFor(station.icao),
        weatherHistory24h = nextHistory,
        qnhTrend24h = WeatherHistoryAnalyzer.buildQnhTrend(station.icao, nextHistory),
        historyStatusMessage = null,
        notamNotices = if (sameStation) state.notamNotices else emptyList(),
        isLoadingNotams = if (sameStation) state.isLoadingNotams else false,
        notamStatusMessage = if (sameStation) state.notamStatusMessage else null,
        liveLocalClock = if (sameStation) state.liveLocalClock else baseWeather.receivedTimeLocal,
        statusBanner = null,
        logs = appendLog(state.logs, "INFO", "Загружен профиль: ${target.name}"),
      )
    }
    syncCrashStationContext()
    if (autoFetch && !sameStation) {
      fetchLiveForStation(station)
    }
  }

  fun deleteSavedPreset(presetId: String) {
    _uiState.update { state ->
      val removed = state.savedPresets.firstOrNull { it.id == presetId }
      val updated = state.savedPresets.filterNot { it.id == presetId }
      presetStorage.savePresets(updated)
      state.copy(
        savedPresets = updated,
        logs = appendLog(state.logs, "INFO", "Удалён профиль: ${removed?.name ?: presetId}"),
      )
    }
  }

  fun setPressureUnit(unit: PressureUnit) {
    _uiState.update { state ->
      if (state.pressureUnit == unit) return@update state
      persistPreferences(
        state.windUnit,
        unit,
        state.autoRefreshEnabled,
        state.autoRefreshIntervalMinutes,
        state.isNightMode,
        state.cloudAltitudeUnit,
        state.visibilityUnit,
      )
      state.copy(
        pressureUnit = unit,
        logs = appendLog(state.logs, "UI", "Единицы давления: ${unit.label}"),
      )
    }
  }

  fun setDataSourceMode(mode: DataSourceMode, fetchNow: Boolean = true) {
    val updated = _uiState.value.serverConfig.withMode(mode)
    serverConfigStorage.saveConfig(updated)
    NetworkProxyHelper.updateActiveConfig(updated)
    _uiState.update { state ->
      state.copy(
        serverConfig = updated,
        logs = appendLog(state.logs, "NET", "Источник данных: ${mode.displayName}"),
      )
    }
    if (fetchNow) {
      fetchLiveForStation(_uiState.value.station)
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
    _uiState.update { state ->
      state.copy(
        serverConfig = normalized,
        logs = appendLog(state.logs, "NET", "Сохранены настройки источников (${normalized.resolvedMode().displayName})"),
      )
    }
    if (fetchNow) {
      fetchLiveForStation(_uiState.value.station)
    }
  }

  fun selectRunwayPair(index: Int) {
    _uiState.update { state ->
      val safeIdx = index.coerceIn(0, state.station.runways.lastIndex)
      val pair = state.station.runways[safeIdx]
      val (pCalc, rCalc) = computeRunwayCalcs(pair, state.weather)
      state.copy(
        selectedRunwayPairIndex = safeIdx,
        leftRunwayEndIndex = safeIdx * 2,
        rightRunwayEndIndex = safeIdx * 2 + 1,
        customLeftRunwayEnd = null,
        customRightRunwayEnd = null,
        primaryRunwayCalc = pCalc,
        reciprocalRunwayCalc = rCalc,
        logs = appendLog(state.logs, "INFO", "Выбрана ВПП ${pair.primaryDesignator} / ${pair.reciprocalDesignator}"),
      )
    }
  }

  fun selectLeftRunwayEnd(endIndex: Int) {
    _uiState.update { state ->
      val ends = state.station.allRunwayEnds()
      if (ends.isEmpty()) return@update state
      val safeEndIdx = endIndex.coerceIn(0, ends.lastIndex)
      val chosen = ends[safeEndIdx]
      val pCalc = computeRunwayEndCalc(chosen, state.weather)
      perAirportRunwayEnd[state.station.icao] = safeEndIdx
      persistPreferences(
        windUnit = state.windUnit,
        pressureUnit = state.pressureUnit,
        autoRefreshEnabled = state.autoRefreshEnabled,
        autoRefreshIntervalMinutes = state.autoRefreshIntervalMinutes,
      )
      state.copy(
        selectedRunwayPairIndex = chosen.pairIndex,
        leftRunwayEndIndex = safeEndIdx,
        customLeftRunwayEnd = null,
        primaryRunwayCalc = pCalc,
        logs = appendLog(
          state.logs,
          "INFO",
          "Левая ВПП: ${chosen.designator} (${String.format(java.util.Locale.US, "%03d°", chosen.headingDeg)})",
        ),
      )
    }
  }

  fun selectRightRunwayEnd(endIndex: Int) {
    _uiState.update { state ->
      val ends = state.station.allRunwayEnds()
      if (ends.isEmpty()) return@update state
      val safeEndIdx = endIndex.coerceIn(0, ends.lastIndex)
      val chosen = ends[safeEndIdx]
      val rCalc = computeRunwayEndCalc(chosen, state.weather)
      state.copy(
        rightRunwayEndIndex = safeEndIdx,
        customRightRunwayEnd = null,
        reciprocalRunwayCalc = rCalc,
        logs = appendLog(
          state.logs,
          "INFO",
          "Правая ВПП: ${chosen.designator} (${String.format(java.util.Locale.US, "%03d°", chosen.headingDeg)})",
        ),
      )
    }
  }

  fun selectCustomActiveRunwayHeading(
    isLeftSide: Boolean,
    headingDeg: Int,
    designatorInput: String? = null,
    alsoSavePairToStation: Boolean = false,
  ) {
    val normHdg = ((headingDeg % 360) + 360) % 360
    val safeHdg = if (normHdg == 0) 360 else normHdg
    val pair = AirportRunwaysSerializer.buildRunwayPair(
      primaryDesignatorInput = designatorInput?.trim()?.uppercase().orEmpty(),
      primaryMagneticHeadingDeg = safeHdg,
    )
    if (alsoSavePairToStation) {
      addRunwayPair(
        primaryDesignator = pair.primaryDesignator,
        primaryHeadingDeg = pair.primaryHeadingDeg,
        reciprocalDesignator = pair.reciprocalDesignator,
        reciprocalHeadingDeg = pair.reciprocalHeadingDeg,
      )
      return
    }
    _uiState.update { state ->
      val customEnd = com.example.model.RunwayEndOption(
        pairIndex = state.selectedRunwayPairIndex,
        isPrimary = true,
        designator = pair.primaryDesignator,
        headingDeg = pair.primaryHeadingDeg,
        oppositeDesignator = pair.reciprocalDesignator,
        oppositeHeadingDeg = pair.reciprocalHeadingDeg,
      )
      val calc = computeRunwayEndCalc(customEnd, state.weather)
      val sideText = if (isLeftSide) "Левая" else "Правая"
      state.copy(
        customLeftRunwayEnd = if (isLeftSide) customEnd else state.customLeftRunwayEnd,
        customRightRunwayEnd = if (!isLeftSide) customEnd else state.customRightRunwayEnd,
        primaryRunwayCalc = if (isLeftSide) calc else state.primaryRunwayCalc,
        reciprocalRunwayCalc = if (!isLeftSide) calc else state.reciprocalRunwayCalc,
        logs = appendLog(
          state.logs,
          "INFO",
          "$sideText активная ВПП (свой курс): ${customEnd.designator} (${String.format(java.util.Locale.US, "%03d°", customEnd.headingDeg)})",
        ),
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
    _uiState.update { state ->
      val cleanIcao = state.station.icao.trim().uppercase()
      val updatedRunways = (state.station.runways + newPair).distinctBy {
        "${it.primaryDesignator}_${it.primaryHeadingDeg}_${it.reciprocalDesignator}"
      }
      synchronized(customRunwaysByIcao) {
        customRunwaysByIcao[cleanIcao] = updatedRunways
      }
      airportRunwaysStorage.saveForAirport(cleanIcao, updatedRunways)
      val updatedStation = state.station.copy(runways = updatedRunways)
      resolvedStationsByIcao[cleanIcao] = updatedStation
      val newIdx = (updatedRunways.size - 1).coerceAtLeast(0)
      val (pCalc, rCalc) = computeRunwayCalcs(updatedRunways[newIdx], state.weather)
      state.copy(
        station = updatedStation,
        selectedRunwayPairIndex = newIdx,
        leftRunwayEndIndex = newIdx * 2,
        rightRunwayEndIndex = newIdx * 2 + 1,
        customLeftRunwayEnd = null,
        customRightRunwayEnd = null,
        primaryRunwayCalc = pCalc,
        reciprocalRunwayCalc = rCalc,
        mapStations = buildMapStationList(updatedStation, state.favoriteIcaos),
        logs = appendLog(
          state.logs,
          "INFO",
          "Добавлена ВПП ${newPair.primaryDesignator}/${newPair.reciprocalDesignator} (${AirportRunwaysSerializer.formatMagneticHeading(newPair.primaryHeadingDeg)}) для $cleanIcao",
        ),
      )
    }
  }

  fun removeRunwayPair(index: Int) {
    _uiState.update { state ->
      if (state.station.runways.size <= 1 || index !in state.station.runways.indices) return@update state
      val cleanIcao = state.station.icao.trim().uppercase()
      val removed = state.station.runways[index]
      val updatedRunways = state.station.runways.filterIndexed { idx, _ -> idx != index }
      synchronized(customRunwaysByIcao) {
        customRunwaysByIcao[cleanIcao] = updatedRunways
      }
      airportRunwaysStorage.saveForAirport(cleanIcao, updatedRunways)
      val updatedStation = state.station.copy(runways = updatedRunways)
      resolvedStationsByIcao[cleanIcao] = updatedStation
      val nextIdx = state.selectedRunwayPairIndex.coerceIn(0, updatedRunways.lastIndex)
      val (pCalc, rCalc) = computeRunwayCalcs(updatedRunways[nextIdx], state.weather)
      state.copy(
        station = updatedStation,
        selectedRunwayPairIndex = nextIdx,
        leftRunwayEndIndex = nextIdx * 2,
        rightRunwayEndIndex = nextIdx * 2 + 1,
        customLeftRunwayEnd = null,
        customRightRunwayEnd = null,
        primaryRunwayCalc = pCalc,
        reciprocalRunwayCalc = rCalc,
        mapStations = buildMapStationList(updatedStation, state.favoriteIcaos),
        logs = appendLog(
          state.logs,
          "INFO",
          "Удалена ВПП ${removed.primaryDesignator}/${removed.reciprocalDesignator} для $cleanIcao",
        ),
      )
    }
  }

  fun resetRunwaysToDefault() {
    _uiState.update { state ->
      val cleanIcao = state.station.icao.trim().uppercase()
      synchronized(customRunwaysByIcao) {
        customRunwaysByIcao.remove(cleanIcao)
      }
      airportRunwaysStorage.clearForAirport(cleanIcao)
      val defaultRunways = AirportCatalog.findOrDefault(cleanIcao).runways
      val updatedStation = state.station.copy(runways = defaultRunways)
      resolvedStationsByIcao[cleanIcao] = updatedStation
      val (pCalc, rCalc) = computeRunwayCalcs(defaultRunways.first(), state.weather)
      state.copy(
        station = updatedStation,
        selectedRunwayPairIndex = 0,
        leftRunwayEndIndex = 0,
        rightRunwayEndIndex = 1,
        customLeftRunwayEnd = null,
        customRightRunwayEnd = null,
        primaryRunwayCalc = pCalc,
        reciprocalRunwayCalc = rCalc,
        mapStations = buildMapStationList(updatedStation, state.favoriteIcaos),
        logs = appendLog(state.logs, "INFO", "ВПП для $cleanIcao сброшены к справочнику"),
      )
    }
  }

  fun selectStation(icaoInput: String) {
    val clean = icaoInput.trim().uppercase()
    if (clean.length != 4) return
    val lockSeq = stationLockSeq.incrementAndGet()
    activeFetchJob?.cancel()
    historyFetchJob?.cancel()
    notamFetchJob?.cancel()
    val station = canonicalizeStation(resolvedStationsByIcao[clean] ?: AirportCatalog.findOrDefault(clean))
    resolvedStationsByIcao[clean] = station
    val cachedWeather = _uiState.value.mapWeatherByIcao[clean]
    val curLang = _uiState.value.appLanguage
    val initialStationWeather = cachedWeather ?: repository.createEmptyWeather(
      station = station,
      sourceLabel = if (autoFetch) {
        LocalizationManager.pick(curLang, "загрузка с сервера...", "fetching from server...", "serwerden ýüklenýär...")
      } else {
        LocalizationManager.pick(curLang, "ожидание обновления", "awaiting update", "täzelenmä garaşylýar")
      },
      language = curLang,
    )
    val allEnds = station.allRunwayEnds()
    val savedLeftIdx = perAirportRunwayEnd[station.icao]?.takeIf { allEnds.isNotEmpty() }
      ?.coerceIn(0, allEnds.lastIndex) ?: 0
    val selectedPairIdx = allEnds.getOrNull(savedLeftIdx)?.pairIndex ?: 0
    val pair = station.runways.getOrElse(selectedPairIdx) { station.runways.first() }
    val (basePrimaryCalc, rCalc) = computeRunwayCalcs(pair, initialStationWeather)
    val pCalc = if (savedLeftIdx > 0 && allEnds.isNotEmpty()) {
      computeRunwayEndCalc(allEnds[savedLeftIdx], initialStationWeather)
    } else {
      basePrimaryCalc
    }
    val nextHistory = currentHistory24hFor(station.icao)
    _uiState.update { state ->
      val updatedRecent = RecentSearchSerializer.recordQuery(state.recentSearches, clean)
      recentSearchesStorage.saveRecentSearches(updatedRecent)
      val restoredSurfaceId = perAirportSurfaceCondition[station.icao]
      val updatedAlertConfig = if (restoredSurfaceId != null) {
        state.alertConfig.copy(
          runwaySurfaceConditionId = com.example.model.RunwaySurfaceCondition.fromId(restoredSurfaceId).id,
        )
      } else {
        state.alertConfig
      }
      state.copy(
        station = station,
        selectedRunwayPairIndex = selectedPairIdx,
        leftRunwayEndIndex = savedLeftIdx,
        rightRunwayEndIndex = (selectedPairIdx * 2 + 1).coerceIn(0, (allEnds.size - 1).coerceAtLeast(0)),
        customLeftRunwayEnd = null,
        customRightRunwayEnd = null,
        alertConfig = updatedAlertConfig,
        weather = initialStationWeather,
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
        mapStations = buildMapStationList(station, state.favoriteIcaos),
        isOfflineCachedWeather = false,
        liveLocalClock = initialStationWeather.receivedTimeLocal,
        statusBanner = null,
        logs = appendLog(state.logs, "INFO", "Выбран аэропорт ${station.icao} (${station.name})"),
      )
    }
    syncCrashStationContext()
    if (cachedWeather == null) {
      viewModelScope.launch {
        val cachedRec = runCatching { weatherCacheRepository.getCachedWeather(clean) }.getOrNull()
        if (cachedRec != null) {
          val resolvedStation = canonicalizeStation(cachedRec.station)
          resolvedStationsByIcao[clean] = resolvedStation
          _uiState.update { cur ->
            val decoded = cachedRec.toDecodedWeather(isOfflineFallback = !autoFetch, language = cur.appLanguage)
            val updatedMap = cur.mapWeatherByIcao + (clean to decoded)
            if (stationLockSeq.get() == lockSeq &&
              cur.station.icao.equals(clean, ignoreCase = true) &&
              cur.weather.observationTimeUtc == "--:--Z"
            ) {
              val pair = resolvedStation.runways.getOrElse(cur.selectedRunwayPairIndex) {
                resolvedStation.runways.first()
              }
              val (pCalc, rCalc) = computeBoardRunwayCalcs(
                resolvedStation,
                decoded,
                cur.leftRunwayEndIndex,
                cur.rightRunwayEndIndex,
                pair,
                cur.customLeftRunwayEnd,
                cur.customRightRunwayEnd,
              )
              cur.copy(
                station = resolvedStation,
                weather = decoded,
                primaryRunwayCalc = pCalc,
                reciprocalRunwayCalc = rCalc,
                isOfflineCachedWeather = !autoFetch,
                mapWeatherByIcao = updatedMap,
              )
            } else {
              cur.copy(mapWeatherByIcao = updatedMap)
            }
          }
        }
      }
    }
    if (autoFetch) {
      fetchLiveForStation(station)
    }
  }

  fun clearRecentSearches() {
    recentSearchesStorage.saveRecentSearches(emptyList())
    _uiState.update { state ->
      state.copy(
        recentSearches = emptyList(),
        logs = appendLog(state.logs, "INFO", "История недавних поисков ICAO очищена"),
      )
    }
  }

  private val primaryAiBriefingModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-4-hydrogen",
      generationConfig = generationConfig {
        thinkingConfig = thinkingConfig {
          thinkingLevel = ThinkingLevel.LOW
        }
      }
    )
  }

  private val fallbackAiBriefingModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-3.5-flash-lite",
      generationConfig = generationConfig {
        thinkingConfig = thinkingConfig {
          thinkingLevel = ThinkingLevel.MINIMAL
        }
      }
    )
  }

  fun generateAiBriefing() {
    val curWeather = _uiState.value.weather
    val station = _uiState.value.station
    val lang = _uiState.value.appLanguage
    if (!autoFetch) {
      val synthesized = com.example.domain.AviationBriefingSynthesizer.buildPilotBriefing(
        station = station,
        weather = curWeather,
        runwayCalc = _uiState.value.primaryRunwayCalc,
        language = lang,
        windUnit = _uiState.value.windUnit,
      )
      _uiState.update {
        it.copy(
          aiSummaryText = synthesized,
          isAiSummaryLoading = false,
          aiSummaryError = null,
        )
      }
      return
    }
    val flightCat = com.example.domain.AirportMapProjection.evaluateFlightCategory(curWeather)
    val prompt = """
      You are an expert aviation meteorologist and air traffic controller.
      Analyze the following METAR and TAF for aerodrome ${station.icao} (${station.name}) and provide a concise, professional, plain-language pilot briefing summary (max 3-4 bullet points or short sentences) focusing on flight category (${flightCat.code}), ceiling, visibility, wind/crosswind conditions, and significant weather hazards.
      Language preference: ${lang.name} (RU, EN, or TK).
      METAR: ${curWeather.rawMetar}
      TAF: ${curWeather.rawTaf}
    """.trimIndent()

    viewModelScope.launch {
      _uiState.update { it.copy(isAiSummaryLoading = true, aiSummaryError = null) }
      try {
        val text = try {
          withTimeout(12_000L) {
            primaryAiBriefingModel.generateContent(prompt).text
          }
        } catch (e: TimeoutCancellationException) {
          withTimeout(10_000L) {
            fallbackAiBriefingModel.generateContent(prompt).text
          }
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          android.util.Log.w("MeteoViewModel", "Primary model exception, attempting fallback model", e)
          withTimeout(10_000L) {
            fallbackAiBriefingModel.generateContent(prompt).text
          }
        }

        val resolvedText = if (!text.isNullOrBlank()) {
          text
        } else {
          com.example.domain.AviationBriefingSynthesizer.buildPilotBriefing(
            station = station,
            weather = curWeather,
            runwayCalc = _uiState.value.primaryRunwayCalc,
            language = lang,
            windUnit = _uiState.value.windUnit,
          )
        }
        _uiState.update { it.copy(aiSummaryText = resolvedText, isAiSummaryLoading = false, aiSummaryError = null) }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        android.util.Log.w("MeteoViewModel", "AI model attestation/network exception; using deterministic aviation briefing", e)
        val synthesized = com.example.domain.AviationBriefingSynthesizer.buildPilotBriefing(
          station = station,
          weather = curWeather,
          runwayCalc = _uiState.value.primaryRunwayCalc,
          language = lang,
          windUnit = _uiState.value.windUnit,
        )
        _uiState.update {
          it.copy(
            aiSummaryText = synthesized,
            isAiSummaryLoading = false,
            aiSummaryError = null, // Clear error so user never sees 'Firebase App Check token is invalid.'
          )
        }
      }
    }
  }

  fun fetchRouteWeather(
    depIcaoInput: String,
    destIcaoInput: String,
    altIcaoInput: String? = null,
  ) {
    val icaos = listOfNotNull(depIcaoInput, destIcaoInput, altIcaoInput)
      .map { it.trim().uppercase() }
      .filter { it.length == 4 }
      .distinct()
    if (icaos.isEmpty()) return
    if (!autoFetch) {
      _uiState.update { state ->
        state.copy(
          isRouteLoading = false,
          logs = appendLog(state.logs, "ROUTE", "Маршрут ${icaos.joinToString("→")}: использованы локальные данные"),
        )
      }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isRouteLoading = true) }
      val serverCfg = _uiState.value.serverConfig
      val lang = _uiState.value.appLanguage
      val fetchedPairs = coroutineScope {
        icaos.map { code ->
          async {
            val st = withCustomRunways(resolvedStationsByIcao[code] ?: AirportCatalog.findOrDefault(code))
            code to repository.fetchLiveWeather(st, serverCfg, lang)
          }
        }.awaitAll()
      }
      val updatedMap = _uiState.value.mapWeatherByIcao.toMutableMap()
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
      _uiState.update { state ->
        state.copy(
          isRouteLoading = false,
          mapWeatherByIcao = updatedMap.toMap(),
          logs = appendLog(state.logs, "ROUTE", "Маршрут ${icaos.joinToString("→")}: загружено $okCount/${icaos.size}"),
        )
      }
    }
  }

  fun refresh() {
    fetchLiveForStation(_uiState.value.station)
    refreshCoreAndFavoriteAirportsNow(skipActiveStation = true)
    scheduleAutoRefreshLoop()
  }

  fun fetchWeatherByCoordinates(
    latitude: Double,
    longitude: Double,
    locationLabel: String? = null,
  ) {
    if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) {
      _uiState.update { state ->
        state.copy(
          statusBanner = "Некорректные координаты (широта -90..90, долгота -180..180)",
          logs = appendLog(state.logs, "ERR", "Некорректные координаты: $latitude, $longitude"),
        )
      }
      return
    }
    activeFetchJob?.cancel()
    historyFetchJob?.cancel()
    val coordLockSeq = stationLockSeq.incrementAndGet()
    activeFetchJob = viewModelScope.launch {
      val coordStr = String.format(java.util.Locale.US, "%.4f, %.4f", latitude, longitude)
      val displaySummary = locationLabel?.takeIf { it.isNotBlank() }?.let { "$it ($coordStr)" } ?: coordStr
      _uiState.update {
        it.copy(
          isLoading = true,
          statusBanner = null,
          detectedLocationSummary = displaySummary,
        )
      }
      val result = repository.fetchWeatherByCoordinates(
        latitude = latitude,
        longitude = longitude,
        locationLabel = locationLabel,
        serverConfig = _uiState.value.serverConfig,
        language = _uiState.value.appLanguage,
      )
      if (stationLockSeq.get() != coordLockSeq) return@launch
      result.onSuccess { fetched ->
        val resolved = canonicalizeStation(fetched.resolvedStation)
        resolvedStationsByIcao[resolved.icao] = resolved
        val pair = resolved.runways.first()
        val (pCalc, rCalc) = computeRunwayCalcs(pair, fetched.weather)
        val nowUtc = AviationWeatherParser.currentUtcTimeString()
        val nextTrend = recordWindObservation(resolved.icao, fetched.weather)
        val nextHistory = recordWeatherHistory(resolved.icao, fetched.weather)
        val allHistorySnapshot = snapshotAllHistory24h()
        runCatching { weatherCacheRepository.saveWeather(resolved, fetched.weather) }
        _uiState.update { state ->
          if (stationLockSeq.get() != coordLockSeq) return@update state
          var updatedLogs = state.logs
          fetched.logMessages.forEach { msg ->
            updatedLogs = appendLog(updatedLogs, "GEO", msg)
          }
          val updatedRecent = if (resolved.icao.length == 4 && resolved.icao.all { it.isLetter() }) {
            RecentSearchSerializer.recordQuery(state.recentSearches, resolved.icao).also {
              recentSearchesStorage.saveRecentSearches(it)
            }
          } else {
            state.recentSearches
          }
          state.copy(
            station = resolved,
            selectedRunwayPairIndex = 0,
            leftRunwayEndIndex = 0,
            rightRunwayEndIndex = 1,
            customLeftRunwayEnd = null,
            customRightRunwayEnd = null,
            weather = fetched.weather,
            primaryRunwayCalc = pCalc,
            reciprocalRunwayCalc = rCalc,
            recentSearches = updatedRecent,
            windTrend = nextTrend,
            weatherHistory24h = nextHistory,
            weatherHistoryByIcaoMap = allHistorySnapshot,
            selectedD3TrendIcao = resolved.icao,
            qnhTrend24h = WeatherHistoryAnalyzer.buildQnhTrend(resolved.icao, nextHistory),
            mapStations = buildMapStationList(resolved, state.favoriteIcaos),
            mapWeatherByIcao = state.mapWeatherByIcao + (resolved.icao to fetched.weather),
            isLoading = false,
            isOfflineCachedWeather = false,
            metarFetchSeq = state.metarFetchSeq + 1L,
            isDetectingLocation = false,
            statusBanner = null,
            liveLocalClock = nowUtc,
            logs = updatedLogs,
          )
        }
        syncCrashStationContext()
        evaluateFavoriteObservation(resolved, fetched.weather)
        refreshSigmets(targetStation = resolved, force = false)
        refreshNotams(targetStation = resolved, force = false)
      }.onFailure { err ->
        val msg = err.message ?: LocalizationManager.pick(
          _uiState.value.appLanguage,
          "Ошибка загрузки погоды по координатам",
          "Failed to load weather by coordinates",
          "Koordinatalar boýunça howa maglumatyny ýükläp bolmady",
        )
        val currentIcao = _uiState.value.station.icao
        val cachedFallback = runCatching { weatherCacheRepository.getCachedWeather(currentIcao) }.getOrNull()
        _uiState.update { state ->
          if (stationLockSeq.get() != coordLockSeq) return@update state
          if (cachedFallback != null && cachedFallback.station.icao.equals(state.station.icao, ignoreCase = true)) {
            val resolvedFallback = canonicalizeStation(cachedFallback.station)
            val cachedDecoded = cachedFallback.toDecodedWeather(isOfflineFallback = true, language = state.appLanguage)
            val pair = resolvedFallback.runways.getOrElse(state.selectedRunwayPairIndex) {
              resolvedFallback.runways.first()
            }
            val (pCalc, rCalc) = computeBoardRunwayCalcs(
              resolvedFallback,
              cachedDecoded,
              state.leftRunwayEndIndex,
              state.rightRunwayEndIndex,
              pair,
              state.customLeftRunwayEnd,
              state.customRightRunwayEnd,
            )
            state.copy(
              station = resolvedFallback,
              weather = cachedDecoded,
              primaryRunwayCalc = pCalc,
              reciprocalRunwayCalc = rCalc,
              isLoading = false,
              isOfflineCachedWeather = true,
              isDetectingLocation = false,
              statusBanner = LocalizationManager.pick(
                state.appLanguage,
                "Нет связи — показан сохранённый кэш (${cachedFallback.observationTimeUtc})",
                "Offline — showing saved cache (${cachedFallback.observationTimeUtc})",
                "Aragatnaşyk ýok — saklanan keş görkezilýär (${cachedFallback.observationTimeUtc})",
              ),
              logs = appendLog(state.logs, "WARN", "Оффлайн-кэш для $currentIcao: $msg"),
            )
          } else {
            state.copy(
              isLoading = false,
              isOfflineCachedWeather = false,
              isDetectingLocation = false,
              statusBanner = msg,
              logs = appendLog(state.logs, "ERR", msg),
            )
          }
        }
      }
    }
  }

  fun detectLocationAndUpdateWeather() {
    if (_uiState.value.isDetectingLocation) return
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isDetectingLocation = true,
          statusBanner = null,
          logs = appendLog(it.logs, "GEO", "Определение местоположения GPS / Сеть…"),
        )
      }
      locationService.detectNearestAirport().onSuccess { nearest ->
        val loc = nearest.location
        val coordText = String.format(java.util.Locale.US, "%.4f, %.4f", loc.latitude, loc.longitude)
        val distStr = String.format(java.util.Locale.US, "%.0f км", nearest.distanceKm)
        val label = listOfNotNull(loc.cityName, "бл. ${nearest.airport.icao} ($distStr)", loc.providerLabel)
          .joinToString(" · ")
        _uiState.update {
          it.copy(
            isDetectingLocation = false,
            detectedLocationSummary = "$label ($coordText)",
            logs = appendLog(
              it.logs,
              "GEO",
              "GPS (${loc.providerLabel}): $coordText -> ближайший аэродром ${nearest.airport.icao} ($distStr)",
            ),
          )
        }
        fetchWeatherByCoordinates(
          latitude = loc.latitude,
          longitude = loc.longitude,
          locationLabel = loc.cityName,
        )
      }.onFailure { err ->
        val msg = err.message ?: "Не удалось определить местоположение"
        _uiState.update {
          it.copy(
            isDetectingLocation = false,
            statusBanner = msg,
            logs = appendLog(it.logs, "ERR", msg),
          )
        }
      }
    }
  }

  fun applyCustomMetar(rawMetar: String, rawTaf: String) {
    val current = _uiState.value
    if (rawMetar.isBlank()) return
    activeFetchJob?.cancel()
    val parsed = AviationWeatherParser.parse(
      rawMetarInput = rawMetar,
      rawTafInput = rawTaf.ifBlank { current.weather.rawTaf },
      station = current.station,
      sourceLabel = LocalizationManager.pick(
        current.appLanguage,
        "ручной ввод METAR",
        "manual METAR",
        "elden girizilen METAR",
      ),
      language = current.appLanguage,
    )
    val pair = current.activeRunwayPair
    val (pCalc, rCalc) = computeBoardRunwayCalcs(
      current.station,
      parsed,
      current.leftRunwayEndIndex,
      current.rightRunwayEndIndex,
      pair,
      current.customLeftRunwayEnd,
      current.customRightRunwayEnd,
    )
    val nowUtc = AviationWeatherParser.currentUtcTimeString()
    val nextTrend = recordWindObservation(current.station.icao, parsed)
    val nextHistory = recordWeatherHistory(current.station.icao, parsed)
    _uiState.update { state ->
      val refreshedCalcs = computeBoardRunwayCalcs(
        state.station,
        parsed,
        state.leftRunwayEndIndex,
        state.rightRunwayEndIndex,
        pair,
        state.customLeftRunwayEnd,
        state.customRightRunwayEnd,
      )
      state.copy(
        weather = parsed,
        primaryRunwayCalc = refreshedCalcs.first,
        reciprocalRunwayCalc = refreshedCalcs.second,
        windTrend = nextTrend,
        weatherHistory24h = nextHistory,
        weatherHistoryByIcaoMap = snapshotAllHistory24h(),
        qnhTrend24h = WeatherHistoryAnalyzer.buildQnhTrend(current.station.icao, nextHistory),
        mapWeatherByIcao = state.mapWeatherByIcao + (current.station.icao to parsed),
        isOfflineCachedWeather = false,
        metarFetchSeq = state.metarFetchSeq + 1L,
        liveLocalClock = nowUtc,
        statusBanner = null,
        logs = appendLog(state.logs, "INFO", "Применён ручной METAR для ${current.station.icao}"),
        shiftLogs = appendShiftLog(
          existing = state.shiftLogs,
          icao = current.station.icao,
          eventType = if (parsed.rawMetar.contains("SPECI", ignoreCase = true)) "SPECI" else "METAR",
          summary = "${parsed.observationTimeUtc} · ${parsed.weatherPhenomena.ifBlank { "Manual" }}",
          rawPayload = parsed.rawMetar,
          severity = WeatherAlertSeverity.INFO,
        ),
      )
    }
    evaluateFavoriteObservation(current.station, parsed)
  }

  fun updateAlertConfig(config: WeatherAlertConfig) {
    val previousConfig = _uiState.value.alertConfig
    val aircraftChanged = config.aircraftTypeId != previousConfig.aircraftTypeId
    if (config.runwaySurfaceConditionId != previousConfig.runwaySurfaceConditionId || aircraftChanged) {
      if (config.runwaySurfaceConditionId != previousConfig.runwaySurfaceConditionId) {
        perAirportSurfaceCondition[_uiState.value.station.icao] = config.runwaySurfaceConditionId
      }
      persistPreferences(
        windUnit = _uiState.value.windUnit,
        pressureUnit = _uiState.value.pressureUnit,
        autoRefreshEnabled = _uiState.value.autoRefreshEnabled,
        autoRefreshIntervalMinutes = _uiState.value.autoRefreshIntervalMinutes,
        routeCruiseTasOverrideKt = if (aircraftChanged) null else _uiState.value.routeCruiseTasOverrideKt,
      )
    }
    alertStorage.saveConfig(config)
    val vfrConfigChanged = config.vfrAlertsEnabled != previousConfig.vfrAlertsEnabled ||
      config.vfrMinVisibilityMeters != previousConfig.vfrMinVisibilityMeters ||
      config.vfrMinCeilingFeet != previousConfig.vfrMinCeilingFeet ||
      config.vfrMaxWindKt != previousConfig.vfrMaxWindKt ||
      config.vfrMonitorAllFavorites != previousConfig.vfrMonitorAllFavorites ||
      config.vfrMonitoredIcaos != previousConfig.vfrMonitoredIcaos

    _uiState.update { state ->
      val vfrAirports = config.resolvedVfrMonitoredIcaos(state.favoriteIcaos)
      weatherNotifier.syncBackgroundSchedule(
        enabled = config.enabled,
        intervalMinutes = config.checkIntervalMinutes,
        hasFavorites = state.favoriteIcaos.isNotEmpty() || vfrAirports.isNotEmpty(),
      )
      state.copy(
        alertConfig = config,
        routeCruiseTasOverrideKt = if (aircraftChanged) null else state.routeCruiseTasOverrideKt,
        logs = appendLog(
          state.logs,
          "INFO",
          if (config.enabled) "Уведомления о погоде и минимумах ПВП (VFR) обновлены"
          else "Уведомления о погоде отключены",
        ),
      )
    }
    if (vfrConfigChanged && config.enabled && config.vfrAlertsEnabled) {
      evaluateCachedAirportsAgainstVfr(config)
    }
  }

  fun toggleVfrMonitoredAirport(icaoInput: String) {
    val clean = icaoInput.trim().uppercase()
    if (clean.length != 4 || !clean.all(Char::isLetter)) return
    val current = _uiState.value
    val cfg = current.alertConfig
    val baseSet = cfg.resolvedVfrMonitoredIcaos(current.favoriteIcaos).toMutableSet()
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
    val cfg = _uiState.value.alertConfig
    updateAlertConfig(cfg.copy(vfrMonitorAllFavorites = useAll))
  }

  fun checkVfrMinimumsNow() {
    val state = _uiState.value
    evaluateCachedAirportsAgainstVfr(state.alertConfig)
    if (autoFetch) {
      checkFavoritesWeatherNow()
    }
  }

  private fun evaluateCachedAirportsAgainstVfr(config: WeatherAlertConfig) {
    if (!config.enabled || !config.vfrAlertsEnabled) return
    val stateSnapshot = _uiState.value
    val selectedAirports = config.resolvedVfrMonitoredIcaos(stateSnapshot.favoriteIcaos)
    if (selectedAirports.isEmpty()) return

    val newlyFiredAlerts = mutableListOf<WeatherChangeAlert>()
    selectedAirports.forEach { icao ->
      val station = resolvedStationsByIcao[icao] ?: AirportCatalog.findOrDefault(icao)
      val weather = when {
        stateSnapshot.station.icao.equals(icao, ignoreCase = true) -> stateSnapshot.weather
        else -> stateSnapshot.mapWeatherByIcao[icao]
      } ?: return@forEach

      val directAlert = WeatherChangeDetector.evaluateVfrBreachDirect(
        station = station,
        current = weather,
        config = config,
      ) ?: return@forEach

      var added = false
      _uiState.update { state ->
        if (state.weatherAlerts.any { it.id == directAlert.id }) return@update state
        added = true
        val updated = (listOf(directAlert) + state.weatherAlerts).take(40)
        alertStorage.saveAlerts(updated)
        state.copy(
          weatherAlerts = updated,
          latestWeatherAlert = directAlert,
          logs = appendLog(state.logs, "ALERT", "VFR ${directAlert.icao}: ${directAlert.summary}"),
        )
      }
      if (added) {
        newlyFiredAlerts.add(directAlert)
      }
    }
    newlyFiredAlerts.forEach { weatherNotifier.notify(it) }
  }

  fun checkFavoritesWeatherNow() {
    refreshCoreAndFavoriteAirportsNow(skipActiveStation = false)
  }

  private fun refreshCoreAndFavoriteAirportsNow(skipActiveStation: Boolean = false) {
    val stateSnapshot = _uiState.value
    val vfrSelected = stateSnapshot.alertConfig.resolvedVfrMonitoredIcaos(stateSnapshot.favoriteIcaos)
    val allTargets = (AirportCatalog.coreTurkmenIcaos + stateSnapshot.favoriteIcaos + vfrSelected).distinct()
    val activeIcao = stateSnapshot.station.icao.trim().uppercase()
    val targets = if (skipActiveStation) {
      allTargets.filterNot { it.equals(activeIcao, ignoreCase = true) }
    } else {
      allTargets
    }
    if (targets.isEmpty()) return
    evaluateCachedAirportsAgainstVfr(stateSnapshot.alertConfig)
    if (!autoFetch) return

    multiAirportRefreshJob?.cancel()
    multiAirportRefreshJob = viewModelScope.launch {
      _uiState.update { it.copy(isCheckingFavorites = true) }
      val serverCfg = _uiState.value.serverConfig
      val lang = _uiState.value.appLanguage
      val batchResults = coroutineScope {
        targets.map { icao ->
          async {
            val station = canonicalizeStation(resolvedStationsByIcao[icao] ?: AirportCatalog.findOrDefault(icao))
            icao to repository.fetchLiveWeather(station, serverCfg, lang)
          }
        }.awaitAll()
      }

      var alertsTriggered = 0
      var loadedCount = 0
      val freshWeatherMap = LinkedHashMap<String, DecodedWeather>()
      var activeFavTrend: WindTrendSummary? = null
      var activeFavHist: List<WeatherHistoryEntry>? = null
      var activeResolvedStation: AirportStation? = null

      batchResults.forEach { (icao, result) ->
        result.onSuccess { fetched ->
          loadedCount++
          val canonical = canonicalizeStation(fetched.resolvedStation)
          resolvedStationsByIcao[canonical.icao] = canonical
          runCatching { weatherCacheRepository.saveWeather(canonical, fetched.weather) }
          val favTrend = recordWindObservation(canonical.icao, fetched.weather)
          val favHist = recordWeatherHistory(canonical.icao, fetched.weather)
          freshWeatherMap[canonical.icao] = fetched.weather
          if (canonical.icao.equals(_uiState.value.station.icao, ignoreCase = true)) {
            activeFavTrend = favTrend
            activeFavHist = favHist
            activeResolvedStation = canonical
          }
          val fired = evaluateFavoriteObservation(canonical, fetched.weather)
          if (fired) alertsTriggered++
        }.onFailure { err ->
          CrashReporter.recordNonFatal(
            tag = "favorite_weather_check",
            throwable = err,
            extras = mapOf("icao" to icao),
          )
        }
      }

      val allHistSnapshot = snapshotAllHistory24h()
      _uiState.update { state ->
        val updatedCache = state.mapWeatherByIcao + freshWeatherMap
        val updatedStations = buildMapStationList(state.station, state.favoriteIcaos)
        val summaryMsg = if (alertsTriggered > 0) {
          "Автообновление станций ($loadedCount/${targets.size}): предупреждений — $alertsTriggered"
        } else {
          "Автообновление станций ($loadedCount/${targets.size}): данные актуальны"
        }
        val activeWx = freshWeatherMap[state.station.icao]
        if (activeWx != null && activeFavTrend != null && activeFavHist != null && activeResolvedStation != null) {
          val pair = activeResolvedStation!!.runways.getOrElse(state.selectedRunwayPairIndex) {
            activeResolvedStation!!.runways.first()
          }
          val (pCalc, rCalc) = computeBoardRunwayCalcs(
            activeResolvedStation!!,
            activeWx,
            state.leftRunwayEndIndex,
            state.rightRunwayEndIndex,
            pair,
            state.customLeftRunwayEnd,
            state.customRightRunwayEnd,
          )
          state.copy(
            station = activeResolvedStation!!,
            weather = activeWx,
            primaryRunwayCalc = pCalc,
            reciprocalRunwayCalc = rCalc,
            windTrend = activeFavTrend!!,
            weatherHistory24h = activeFavHist!!,
            weatherHistoryByIcaoMap = allHistSnapshot,
            qnhTrend24h = WeatherHistoryAnalyzer.buildQnhTrend(state.station.icao, activeFavHist!!),
            mapWeatherByIcao = updatedCache,
            mapStations = updatedStations,
            isCheckingFavorites = false,
            logs = appendLog(state.logs, "INFO", summaryMsg),
          )
        } else {
          state.copy(
            weatherHistoryByIcaoMap = allHistSnapshot,
            mapWeatherByIcao = updatedCache,
            mapStations = updatedStations,
            isCheckingFavorites = false,
            logs = appendLog(state.logs, "INFO", summaryMsg),
          )
        }
      }
    }
  }

  fun markAllAlertsRead() {
    _uiState.update { state ->
      val updated = state.weatherAlerts.map { it.copy(isRead = true) }
      alertStorage.saveAlerts(updated)
      state.copy(
        weatherAlerts = updated,
        latestWeatherAlert = null,
      )
    }
  }

  fun clearWeatherAlerts() {
    _uiState.update { state ->
      alertStorage.saveAlerts(emptyList())
      state.copy(
        weatherAlerts = emptyList(),
        latestWeatherAlert = null,
        logs = appendLog(state.logs, "INFO", "История метеооповещений очищена"),
      )
    }
  }

  fun dismissLatestWeatherAlert() {
    _uiState.update { it.copy(latestWeatherAlert = null) }
  }

  fun openAlertStation(icao: String) {
    val clean = icao.trim().uppercase()
    _uiState.update { state ->
      val updated = state.weatherAlerts.map { alert ->
        if (alert.icao == clean) alert.copy(isRead = true) else alert
      }
      alertStorage.saveAlerts(updated)
      state.copy(
        weatherAlerts = updated,
        latestWeatherAlert = if (state.latestWeatherAlert?.icao == clean) null else state.latestWeatherAlert,
      )
    }
    selectStation(clean)
  }

  fun dismissBanner() {
    _uiState.update { it.copy(statusBanner = null) }
  }

  private fun evaluateFavoriteObservation(
    station: AirportStation,
    weather: DecodedWeather,
  ): Boolean {
    val cleanIcao = station.icao.trim().uppercase()
    val current = _uiState.value
    val vfrMonitored = current.alertConfig.resolvedVfrMonitoredIcaos(current.favoriteIcaos)
    val isFav = cleanIcao in current.favoriteIcaos
    val isVfr = cleanIcao in vfrMonitored
    if (!isFav && !isVfr) return false

    val result = WeatherChangeDetector.evaluate(
      station = station,
      previous = weatherSnapshots[cleanIcao],
      current = weather,
      config = current.alertConfig,
      isVfrMonitored = isVfr,
      language = current.appLanguage,
    )
    result.snapshot?.let { snap ->
      weatherSnapshots[cleanIcao] = snap
      alertStorage.saveSnapshots(weatherSnapshots.toMap())
    }
    val alert = result.alert ?: return false
    var recorded = false
    _uiState.update { state ->
      if (state.weatherAlerts.any { it.id == alert.id }) return@update state
      recorded = true
      val updatedAlerts = (listOf(alert) + state.weatherAlerts).take(40)
      alertStorage.saveAlerts(updatedAlerts)
      state.copy(
        weatherAlerts = updatedAlerts,
        latestWeatherAlert = alert,
        logs = appendLog(state.logs, "ALERT", "${alert.icao}: ${alert.summary}"),
        shiftLogs = appendShiftLog(
          existing = state.shiftLogs,
          icao = alert.icao,
          eventType = "ALERT",
          summary = alert.summary,
          rawPayload = alert.rawMetar,
          severity = alert.severity,
        ),
      )
    }
    if (recorded) {
      weatherNotifier.notify(alert)
    }
    return recorded
  }

  private fun fetchLiveForStation(station: AirportStation) {
    activeFetchJob?.cancel()
    val targetIcao = station.icao.trim().uppercase()
    val requestSeq = stationLockSeq.get()
    activeFetchJob = viewModelScope.launch {
      _uiState.update { cur ->
        if (stationLockSeq.get() != requestSeq || !cur.station.icao.equals(targetIcao, ignoreCase = true)) {
          cur
        } else {
          cur.copy(isLoading = true, statusBanner = null)
        }
      }
      val result = repository.fetchLiveWeather(station, _uiState.value.serverConfig, _uiState.value.appLanguage)
      result.onSuccess { fetched ->
        val resolved = canonicalizeStation(fetched.resolvedStation)
        resolvedStationsByIcao[resolved.icao] = resolved
        runCatching { weatherCacheRepository.saveWeather(resolved, fetched.weather) }
        val nextTrend = recordWindObservation(resolved.icao, fetched.weather)
        val nextHistory = recordWeatherHistory(resolved.icao, fetched.weather)
        val stillActive = stationLockSeq.get() == requestSeq &&
          _uiState.value.station.icao.equals(targetIcao, ignoreCase = true)
        _uiState.update { state ->
          if (stationLockSeq.get() != requestSeq || !state.station.icao.equals(targetIcao, ignoreCase = true)) {
            return@update state.copy(
              mapWeatherByIcao = state.mapWeatherByIcao + (resolved.icao to fetched.weather),
              weatherHistoryByIcaoMap = snapshotAllHistory24h(),
            )
          }
          val pair = resolved.runways.getOrElse(state.selectedRunwayPairIndex) { resolved.runways.first() }
          val (pCalc, rCalc) = computeBoardRunwayCalcs(
            resolved,
            fetched.weather,
            state.leftRunwayEndIndex,
            state.rightRunwayEndIndex,
            pair,
            state.customLeftRunwayEnd,
            state.customRightRunwayEnd,
          )
          val nowUtc = AviationWeatherParser.currentUtcTimeString()
          var updatedLogs = state.logs
          fetched.logMessages.forEach { msg ->
            updatedLogs = appendLog(updatedLogs, "NET", msg)
          }
          val autoBriefing = state.aiSummaryText ?: com.example.domain.AviationBriefingSynthesizer.buildPilotBriefing(
            station = resolved,
            weather = fetched.weather,
            runwayCalc = pCalc,
            language = state.appLanguage,
            windUnit = state.windUnit,
          )
          state.copy(
            station = resolved,
            weather = fetched.weather,
            primaryRunwayCalc = pCalc,
            reciprocalRunwayCalc = rCalc,
            windTrend = nextTrend,
            weatherHistory24h = nextHistory,
            weatherHistoryByIcaoMap = snapshotAllHistory24h(),
            qnhTrend24h = WeatherHistoryAnalyzer.buildQnhTrend(resolved.icao, nextHistory),
            mapStations = buildMapStationList(resolved, state.favoriteIcaos),
            mapWeatherByIcao = state.mapWeatherByIcao + (resolved.icao to fetched.weather),
            isLoading = false,
            isOfflineCachedWeather = false,
            metarFetchSeq = state.metarFetchSeq + 1L,
            statusBanner = null,
            liveLocalClock = nowUtc,
            lastAutoRefreshUtc = nowUtc,
            logs = updatedLogs,
            shiftLogs = appendShiftLog(
              existing = state.shiftLogs,
              icao = resolved.icao,
              eventType = if (fetched.weather.rawMetar.contains("SPECI", ignoreCase = true)) "SPECI" else "METAR",
              summary = "${fetched.weather.observationTimeUtc} · ${fetched.weather.weatherPhenomena.ifBlank { "Updated" }}",
              rawPayload = fetched.weather.rawMetar,
              severity = if (fetched.weather.rawMetar.contains("SPECI", ignoreCase = true)) {
                WeatherAlertSeverity.WARNING
              } else {
                WeatherAlertSeverity.INFO
              },
            ),
            aiSummaryText = autoBriefing,
            aiSummaryError = null,
          )
        }
        evaluateFavoriteObservation(resolved, fetched.weather)
        if (stillActive) {
          refreshSigmets(targetStation = resolved, force = false)
          refreshNotams(targetStation = resolved, force = false)
        }
      }.onFailure { err ->
        val msg = err.message ?: LocalizationManager.pick(
          _uiState.value.appLanguage,
          "Ошибка загрузки METAR",
          "METAR load error",
          "METAR ýükleme ýalňyşlygy",
        )
        CrashReporter.recordNonFatal(
          tag = "metar_fetch",
          throwable = err,
          extras = mapOf(
            "icao" to station.icao,
            "source_mode" to _uiState.value.serverConfig.resolvedMode().name,
          ),
        )
        val cachedFallback = runCatching { weatherCacheRepository.getCachedWeather(station.icao) }.getOrNull()
        _uiState.update { state ->
          if (stationLockSeq.get() != requestSeq || !state.station.icao.equals(targetIcao, ignoreCase = true)) {
            return@update state
          }
          if (cachedFallback != null && state.station.icao.equals(station.icao, ignoreCase = true)) {
            val resolvedFallback = canonicalizeStation(cachedFallback.station)
            val cachedDecoded = cachedFallback.toDecodedWeather(isOfflineFallback = true, language = state.appLanguage)
            val pair = resolvedFallback.runways.getOrElse(state.selectedRunwayPairIndex) {
              resolvedFallback.runways.first()
            }
            val (pCalc, rCalc) = computeBoardRunwayCalcs(
              resolvedFallback,
              cachedDecoded,
              state.leftRunwayEndIndex,
              state.rightRunwayEndIndex,
              pair,
              state.customLeftRunwayEnd,
              state.customRightRunwayEnd,
            )
            state.copy(
              station = resolvedFallback,
              weather = cachedDecoded,
              primaryRunwayCalc = pCalc,
              reciprocalRunwayCalc = rCalc,
              isLoading = false,
              isOfflineCachedWeather = true,
              mapWeatherByIcao = state.mapWeatherByIcao + (resolvedFallback.icao to cachedDecoded),
              statusBanner = LocalizationManager.pick(
                state.appLanguage,
                "Нет интернета/ответа сервера — показан кэш Room от ${cachedFallback.observationTimeUtc}",
                "No internet/server response — showing cached METAR from ${cachedFallback.observationTimeUtc}",
                "Internet/serwer jogap bermeýär — ${cachedFallback.observationTimeUtc} keşi görkezilýär",
              ),
              logs = appendLog(state.logs, "WARN", "Оффлайн-кэш Room (${station.icao}): $msg"),
            )
          } else {
            state.copy(
              isLoading = false,
              isOfflineCachedWeather = false,
              statusBanner = msg,
              logs = appendLog(state.logs, "ERR", msg),
            )
          }
        }
      }
    }
  }

  fun refreshSigmets(
    targetStation: AirportStation = _uiState.value.station,
    force: Boolean = true,
  ) {
    if (!autoFetch && !force) return
    sigmetFetchJob?.cancel()
    sigmetFetchJob = viewModelScope.launch {
      _uiState.update { it.copy(isLoadingSigmets = true) }
      val res = repository.fetchActiveSigmets(targetStation, _uiState.value.serverConfig)
      res.onSuccess { sigmets ->
        _uiState.update { state ->
          if (!state.station.icao.equals(targetStation.icao, ignoreCase = true)) {
            state.copy(isLoadingSigmets = false)
          } else {
            state.copy(
              activeSigmets = sigmets,
              isLoadingSigmets = false,
              logs = appendLog(state.logs, "SIGMET", "SIGMET для ${targetStation.icao}: ${sigmets.size}"),
            )
          }
        }
      }.onFailure { err ->
        _uiState.update { state ->
          state.copy(
            isLoadingSigmets = false,
            logs = appendLog(state.logs, "SIGMET", "SIGMET ошибка: ${err.message ?: "нет данных"}"),
          )
        }
      }
    }
  }

  fun refreshNotams(
    targetStation: AirportStation = _uiState.value.station,
    force: Boolean = true,
  ) {
    if (!autoFetch && !force) return
    notamFetchJob?.cancel()
    val lockSeq = stationLockSeq.get()
    notamFetchJob = viewModelScope.launch {
      _uiState.update { cur ->
        if (!cur.station.icao.equals(targetStation.icao, ignoreCase = true)) {
          cur
        } else {
          cur.copy(isLoadingNotams = true, notamStatusMessage = null)
        }
      }
      val lang = _uiState.value.appLanguage
      val res = repository.fetchActiveNotams(
        station = targetStation,
        serverConfig = _uiState.value.serverConfig,
        language = lang,
      )
      res.onSuccess { notices ->
        _uiState.update { state ->
          if (stationLockSeq.get() != lockSeq || !state.station.icao.equals(targetStation.icao, ignoreCase = true)) {
            state.copy(isLoadingNotams = false)
          } else {
            val status = if (notices.isEmpty()) {
              LocalizationManager.pick(
                state.appLanguage,
                "Активных NOTAM для ${targetStation.icao} в источнике не обнаружено",
                "No active NOTAMs returned for ${targetStation.icao}",
                "${targetStation.icao} üçin işjeň NOTAM tapylmady",
              )
            } else {
              LocalizationManager.pick(
                state.appLanguage,
                "NOTAM (${targetStation.icao}): ${notices.size}",
                "NOTAMs (${targetStation.icao}): ${notices.size}",
                "NOTAM (${targetStation.icao}): ${notices.size}",
              )
            }
            state.copy(
              notamNotices = notices,
              isLoadingNotams = false,
              notamStatusMessage = status,
              logs = appendLog(state.logs, "NOTAM", "NOTAM для ${targetStation.icao}: ${notices.size}"),
            )
          }
        }
      }.onFailure { err ->
        _uiState.update { state ->
          if (!state.station.icao.equals(targetStation.icao, ignoreCase = true)) {
            state.copy(isLoadingNotams = false)
          } else {
            val errMsg = err.message ?: LocalizationManager.pick(
              state.appLanguage,
              "Ошибка загрузки NOTAM",
              "NOTAM load error",
              "NOTAM ýükleme ýalňyşlygy",
            )
            state.copy(
              isLoadingNotams = false,
              notamStatusMessage = errMsg,
              logs = appendLog(state.logs, "NOTAM", "NOTAM ошибка: $errMsg"),
            )
          }
        }
      }
    }
  }

  fun applyCustomNotamFeed(rawNotamText: String) {
    if (rawNotamText.isBlank()) return
    _uiState.update { state ->
      val parsed = com.example.domain.NotamFeedParser.parseFeed(
        rawFeed = rawNotamText,
        station = state.station,
        sourceLabel = LocalizationManager.pick(
          state.appLanguage,
          "импорт бюллетеня",
          "bulletin import",
          "býulleten importy",
        ),
        language = state.appLanguage,
        onlyRelevantToStation = true,
      )
      val status = if (parsed.isEmpty()) {
        LocalizationManager.pick(
          state.appLanguage,
          "Вставленный бюллетень не содержит NOTAM для ${state.station.icao}",
          "No NOTAMs matching ${state.station.icao} found in pasted bulletin",
          "Girizilen tekstde ${state.station.icao} üçin NOTAM tapylmady",
        )
      } else {
        LocalizationManager.pick(
          state.appLanguage,
          "Разобрано NOTAM для ${state.station.icao}: ${parsed.size}",
          "Parsed ${parsed.size} NOTAMs for ${state.station.icao}",
          "${state.station.icao} üçin ${parsed.size} NOTAM derňeldi",
        )
      }
      state.copy(
        notamNotices = parsed,
        isLoadingNotams = false,
        notamStatusMessage = status,
        logs = appendLog(state.logs, "NOTAM", status),
      )
    }
  }

  private fun canonicalizeStation(station: AirportStation): AirportStation {
    val clean = station.icao.trim().uppercase()
    val preset = AirportCatalog.findPreset(clean)
    val base = when {
      preset != null -> preset
      !AirportCatalog.isPlaceholderStation(station) -> {
        AirportCatalog.registerDynamic(station.copy(icao = clean))
      }
      else -> AirportCatalog.findKnown(clean) ?: station.copy(icao = clean)
    }
    return withCustomRunways(base)
  }

  private fun withCustomRunways(station: AirportStation): AirportStation {
    val clean = station.icao.trim().uppercase()
    val custom = synchronized(customRunwaysByIcao) { customRunwaysByIcao[clean] }
    return if (!custom.isNullOrEmpty()) station.copy(runways = custom) else station
  }

  private fun syncCrashStationContext() {
    val state = _uiState.value
    val pair = state.activeRunwayPair
    val runwayLabel = "${pair.primaryDesignator}/${pair.reciprocalDesignator}"
    CrashReporter.setStationContext(
      icao = state.station.icao,
      runwayLabel = runwayLabel,
      sourceMode = state.serverConfig.resolvedMode().name,
      favoriteCount = state.favoriteIcaos.size,
    )
  }

  private fun computeRunwayEndCalc(
    endOption: com.example.model.RunwayEndOption,
    weather: DecodedWeather,
  ): RunwayCalculation = AviationWeatherParser.calculateRunwayComponents(
    designator = endOption.designator,
    runwayHeadingDeg = endOption.headingDeg,
    wind = weather.wind,
    frictionCoeff = weather.frictionCoeff,
    rvrMeters = if (endOption.isPrimary) weather.rvrPrimaryMeters else weather.rvrReciprocalMeters,
  )

  private fun computeBoardRunwayCalcs(
    station: AirportStation,
    weather: DecodedWeather,
    leftEndIdx: Int,
    rightEndIdx: Int,
    fallbackPair: RunwayPair,
    customLeftEnd: com.example.model.RunwayEndOption? = null,
    customRightEnd: com.example.model.RunwayEndOption? = null,
  ): Pair<RunwayCalculation, RunwayCalculation> {
    val ends = station.allRunwayEnds()
    if (ends.isEmpty()) {
      val (baseL, baseR) = computeRunwayCalcs(fallbackPair, weather)
      val finalL = if (customLeftEnd != null) computeRunwayEndCalc(customLeftEnd, weather) else baseL
      val finalR = if (customRightEnd != null) computeRunwayEndCalc(customRightEnd, weather) else baseR
      return finalL to finalR
    }
    val leftOpt = customLeftEnd ?: ends[leftEndIdx.coerceIn(0, ends.lastIndex)]
    val rightOpt = customRightEnd ?: ends[rightEndIdx.coerceIn(0, ends.lastIndex)]
    return computeRunwayEndCalc(leftOpt, weather) to computeRunwayEndCalc(rightOpt, weather)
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
      val currentEntries = weatherHistoryByIcao[clean].orEmpty()
      val nextEntries = WeatherHistoryAnalyzer.appendObservation(currentEntries, weather)
      if (nextEntries != currentEntries) {
        weatherHistoryByIcao[clean] = nextEntries
        weatherHistoryStorage.saveAll(weatherHistoryByIcao.toMap())
      }
      nextEntries
    }
  }

  fun mergeExternal24hHistory(
    icao: String,
    entries: List<WeatherHistoryEntry>,
  ) {
    val clean = icao.trim().uppercase()
    if (clean.length != 4 || entries.isEmpty()) return
    val merged = synchronized(weatherHistoryByIcao) {
      val currentEntries = weatherHistoryByIcao[clean].orEmpty()
      val nextEntries = WeatherHistoryAnalyzer.mergeHistory(currentEntries, entries)
      weatherHistoryByIcao[clean] = nextEntries
      weatherHistoryStorage.saveAll(weatherHistoryByIcao.toMap())
      nextEntries
    }
    val allSnapshot = snapshotAllHistory24h()
    _uiState.update { state ->
      val isActive = state.station.icao.equals(clean, ignoreCase = true)
      state.copy(
        weatherHistory24h = if (isActive) merged else state.weatherHistory24h,
        weatherHistoryByIcaoMap = allSnapshot,
        qnhTrend24h = if (isActive) WeatherHistoryAnalyzer.buildQnhTrend(clean, merged) else state.qnhTrend24h,
      )
    }
  }

  fun selectD3TrendAirport(icaoInput: String, fetchIfMissing: Boolean = true) {
    val clean = icaoInput.trim().uppercase()
    if (clean.length != 4) return
    _uiState.update { it.copy(selectedD3TrendIcao = clean) }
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
    viewModelScope.launch {
      _uiState.update { it.copy(loadingHistoryIcao = clean) }
      val result = repository.fetch24hHistory(targetStation, _uiState.value.serverConfig)
      result.onSuccess { fetched ->
        val merged = synchronized(weatherHistoryByIcao) {
          val currentEntries = weatherHistoryByIcao[clean].orEmpty()
          val nextEntries = WeatherHistoryAnalyzer.mergeHistory(currentEntries, fetched.entries)
          weatherHistoryByIcao[clean] = nextEntries
          weatherHistoryStorage.saveAll(weatherHistoryByIcao.toMap())
          nextEntries
        }
        val allSnapshot = snapshotAllHistory24h()
        _uiState.update { state ->
          val isCurrent = state.station.icao.equals(clean, ignoreCase = true)
          state.copy(
            weatherHistory24h = if (isCurrent) merged else state.weatherHistory24h,
            weatherHistoryByIcaoMap = allSnapshot,
            qnhTrend24h = if (isCurrent) WeatherHistoryAnalyzer.buildQnhTrend(clean, merged) else state.qnhTrend24h,
            loadingHistoryIcao = if (state.loadingHistoryIcao == clean) null else state.loadingHistoryIcao,
            logs = appendLog(state.logs, "HIST", "D3 24ч: загружено ${merged.size} зап. для $clean"),
          )
        }
      }.onFailure { err ->
        _uiState.update { state ->
          state.copy(
            loadingHistoryIcao = if (state.loadingHistoryIcao == clean) null else state.loadingHistoryIcao,
            logs = appendLog(state.logs, "HIST", "D3 24ч ($clean): ${err.message ?: "нет данных"}"),
          )
        }
      }
    }
  }

  fun load24hHistory(force: Boolean = false) {
    val station = _uiState.value.station
    if (!autoFetch && !force) return
    historyFetchJob?.cancel()
    historyFetchJob = viewModelScope.launch {
      _uiState.update { it.copy(isLoadingHistory = true, historyStatusMessage = null) }
      val result = repository.fetch24hHistory(station, _uiState.value.serverConfig)
      result.onSuccess { fetched ->
        val merged = synchronized(weatherHistoryByIcao) {
          val currentEntries = weatherHistoryByIcao[station.icao].orEmpty()
          val nextEntries = WeatherHistoryAnalyzer.mergeHistory(currentEntries, fetched.entries)
          weatherHistoryByIcao[station.icao] = nextEntries
          weatherHistoryStorage.saveAll(weatherHistoryByIcao.toMap())
          nextEntries
        }
        val allSnapshot = snapshotAllHistory24h()
        _uiState.update { state ->
          var updatedLogs = state.logs
          fetched.logMessages.forEach { msg ->
            updatedLogs = appendLog(updatedLogs, "HIST", msg)
          }
          if (state.station.icao.equals(station.icao, ignoreCase = true)) {
            state.copy(
              weatherHistory24h = merged,
              weatherHistoryByIcaoMap = allSnapshot,
              qnhTrend24h = WeatherHistoryAnalyzer.buildQnhTrend(station.icao, merged),
              isLoadingHistory = false,
              historyStatusMessage = "Загружено записей за 24ч: ${merged.size}",
              logs = updatedLogs,
            )
          } else {
            state.copy(
              weatherHistoryByIcaoMap = allSnapshot,
              isLoadingHistory = false,
              logs = updatedLogs,
            )
          }
        }
      }.onFailure { err ->
        val localCount = currentHistory24hFor(station.icao).size
        _uiState.update { state ->
          state.copy(
            isLoadingHistory = false,
            historyStatusMessage = if (localCount > 0) {
              "Показан локальный кэш ($localCount зап.): ${err.message ?: "сервер недоступен"}"
            } else {
              err.message ?: "Нет данных истории за 24ч"
            },
            logs = appendLog(state.logs, "HIST", err.message ?: "Ошибка загрузки 24ч истории"),
          )
        }
      }
    }
  }

  fun fetchStationWeatherForMap(icaoInput: String) {
    val clean = icaoInput.trim().uppercase()
    if (clean.length != 4 || !autoFetch) return
    val target = resolvedStationsByIcao[clean] ?: AirportCatalog.findOrDefault(clean)
    viewModelScope.launch {
      _uiState.update { it.copy(loadingMapIcao = clean) }
      repository.fetchLiveWeather(target, _uiState.value.serverConfig, _uiState.value.appLanguage).onSuccess { fetched ->
        val resolved = fetched.resolvedStation
        resolvedStationsByIcao[resolved.icao] = resolved
        runCatching { weatherCacheRepository.saveWeather(resolved, fetched.weather) }
        val nextTrend = recordWindObservation(resolved.icao, fetched.weather)
        val nextHist = recordWeatherHistory(resolved.icao, fetched.weather)
        val allHistSnapshot = snapshotAllHistory24h()
        _uiState.update { state ->
          val isCurrent = state.station.icao.equals(resolved.icao, ignoreCase = true)
          state.copy(
            station = if (isCurrent) resolved else state.station,
            weather = if (isCurrent) fetched.weather else state.weather,
            windTrend = if (isCurrent) nextTrend else state.windTrend,
            weatherHistory24h = if (isCurrent) nextHist else state.weatherHistory24h,
            weatherHistoryByIcaoMap = allHistSnapshot,
            qnhTrend24h = if (isCurrent) WeatherHistoryAnalyzer.buildQnhTrend(resolved.icao, nextHist) else state.qnhTrend24h,
            mapStations = buildMapStationList(if (isCurrent) resolved else state.station, state.favoriteIcaos),
            mapWeatherByIcao = state.mapWeatherByIcao + (resolved.icao to fetched.weather),
            loadingMapIcao = if (state.loadingMapIcao == clean) null else state.loadingMapIcao,
          )
        }
        evaluateFavoriteObservation(resolved, fetched.weather)
      }.onFailure { err ->
        CrashReporter.recordNonFatal(
          tag = "map_station_preview_fetch",
          throwable = err,
          extras = mapOf("icao" to clean),
        )
        _uiState.update { state ->
          state.copy(
            loadingMapIcao = if (state.loadingMapIcao == clean) null else state.loadingMapIcao,
            logs = appendLog(state.logs, "MAP", "Нет ответа METAR для $clean на карте"),
          )
        }
      }
    }
  }

  fun refreshMapWeather() {
    if (!autoFetch) return
    val stations = _uiState.value.mapStations
    if (stations.isEmpty()) return
    viewModelScope.launch {
      _uiState.update { it.copy(isRefreshingMap = true) }
      val serverCfg = _uiState.value.serverConfig
      val lang = _uiState.value.appLanguage
      val results = coroutineScope {
        stations.map { st ->
          async {
            st.icao to repository.fetchLiveWeather(st, serverCfg, lang)
          }
        }.awaitAll()
      }
      var loadedCount = 0
      val updatedWeather = _uiState.value.mapWeatherByIcao.toMutableMap()
      results.forEach { (icao, res) ->
        res.onSuccess { fetched ->
          loadedCount++
          resolvedStationsByIcao[icao] = fetched.resolvedStation
          updatedWeather[icao] = fetched.weather
          runCatching { weatherCacheRepository.saveWeather(fetched.resolvedStation, fetched.weather) }
          recordWindObservation(icao, fetched.weather)
          recordWeatherHistory(icao, fetched.weather)
          evaluateFavoriteObservation(fetched.resolvedStation, fetched.weather)
        }
      }
      val allHistSnapshot = snapshotAllHistory24h()
      _uiState.update { state ->
        state.copy(
          isRefreshingMap = false,
          weatherHistoryByIcaoMap = allHistSnapshot,
          mapStations = buildMapStationList(state.station, state.favoriteIcaos),
          mapWeatherByIcao = updatedWeather.toMap(),
          logs = appendLog(state.logs, "MAP", "Карта: загружена погода для $loadedCount из ${stations.size} аэродромов"),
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
    viewModelScope.launch {
      _uiState.update { it.copy(isRefreshingMap = true) }
      val serverCfg = _uiState.value.serverConfig
      val lang = _uiState.value.appLanguage
      val results = coroutineScope {
        targets.map { st ->
          async {
            st.icao to repository.fetchLiveWeather(st, serverCfg, lang)
          }
        }.awaitAll()
      }
      var loadedCount = 0
      val updatedWeather = _uiState.value.mapWeatherByIcao.toMutableMap()
      var activeResolvedStation: AirportStation? = null
      var activeFetchedWeather: DecodedWeather? = null
      val activeIcao = _uiState.value.station.icao
      results.forEach { (icao, res) ->
        res.onSuccess { fetched ->
          loadedCount++
          resolvedStationsByIcao[icao] = fetched.resolvedStation
          updatedWeather[icao] = fetched.weather
          if (icao.equals(activeIcao, ignoreCase = true)) {
            activeResolvedStation = fetched.resolvedStation
            activeFetchedWeather = fetched.weather
          }
          runCatching { weatherCacheRepository.saveWeather(fetched.resolvedStation, fetched.weather) }
          recordWindObservation(icao, fetched.weather)
          recordWeatherHistory(icao, fetched.weather)
          evaluateFavoriteObservation(fetched.resolvedStation, fetched.weather)
        }
      }
      val allHistSnapshot = snapshotAllHistory24h()
      _uiState.update { state ->
        val nextStation = activeResolvedStation ?: state.station
        val nextWeather = activeFetchedWeather ?: state.weather
        val pair = nextStation.runways.getOrElse(state.selectedRunwayPairIndex) { nextStation.runways.first() }
        val (pCalc, rCalc) = computeBoardRunwayCalcs(
          nextStation,
          nextWeather,
          state.leftRunwayEndIndex,
          state.rightRunwayEndIndex,
          pair,
          state.customLeftRunwayEnd,
          state.customRightRunwayEnd,
        )
        state.copy(
          station = nextStation,
          weather = nextWeather,
          primaryRunwayCalc = pCalc,
          reciprocalRunwayCalc = rCalc,
          isRefreshingMap = false,
          weatherHistoryByIcaoMap = allHistSnapshot,
          mapStations = buildMapStationList(nextStation, state.favoriteIcaos),
          mapWeatherByIcao = updatedWeather.toMap(),
          logs = appendLog(state.logs, "CMP", "Сравнение: обновлено $loadedCount из ${targets.size} аэродромов"),
        )
      }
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

  fun exportBackupJson(): String {
    val state = _uiState.value
    val payload = MeteotabloBackupPayload(
      favorites = state.favoriteIcaos,
      alertConfig = state.alertConfig,
      unitPreferences = UnitPreferences(
        windUnit = state.windUnit,
        pressureUnit = state.pressureUnit,
        autoRefreshEnabled = state.autoRefreshEnabled,
        autoRefreshIntervalMinutes = state.autoRefreshIntervalMinutes,
        isNightMode = state.isNightMode,
        cloudAltitudeUnit = state.cloudAltitudeUnit,
        visibilityUnit = state.visibilityUnit,
        themeMode = state.themeMode,
        preferredNightTheme = state.preferredNightTheme,
        appLanguage = state.appLanguage,
        autoRefreshIntervalSeconds = state.autoRefreshIntervalSeconds,
        autoThemeBySun = state.autoThemeBySun,
        keepScreenAwake = state.keepScreenAwake,
        cockpitDimLevel = state.cockpitDimLevel.coerceIn(0f, 0.70f),
        routeCruiseTasOverrideKt = state.routeCruiseTasOverrideKt,
      ),
      savedPresets = state.savedPresets,
      favoriteRunways = state.favoriteRunways,
      customRunwaysByIcao = customRunwaysByIcao.toMap(),
      savedRoutes = state.savedRoutes,
    )
    return BackupManager.exportToJson(payload)
  }

  fun importBackupJson(rawJson: String): Result<BackupRestoreSummary> {
    val parsedResult = BackupManager.importFromJson(rawJson)
    val payload = parsedResult.getOrElse { return Result.failure(it) }

    favoriteStorage.saveFavorites(payload.favorites)
    presetStorage.savePresets(payload.savedPresets)
    favoriteRunwaysStorage.saveFavoriteRunways(payload.favoriteRunways)
    savedRoutesStorage.saveRoutes(payload.savedRoutes)
    alertStorage.saveConfig(payload.alertConfig)
    unitPreferencesStorage.savePreferences(payload.unitPreferences)

    val existingCustomIcaos = customRunwaysByIcao.keys.toList()
    existingCustomIcaos.forEach { airportRunwaysStorage.clearForAirport(it) }
    customRunwaysByIcao.clear()
    payload.customRunwaysByIcao.forEach { (icao, runways) ->
      if (runways.isNotEmpty()) {
        customRunwaysByIcao[icao] = runways
        airportRunwaysStorage.saveForAirport(icao, runways)
      }
    }

    val resolvedTheme = payload.unitPreferences.resolvedThemeMode()
    val resolvedInterval = payload.unitPreferences.resolvedAutoRefreshInterval()
    val resolvedPrefNight = payload.unitPreferences.preferredNightTheme.let {
      if (it.isNight) it else CockpitThemeMode.NIGHT_RED
    }

    _uiState.update { state ->
      val updatedStation = withCustomRunways(state.station)
      resolvedStationsByIcao[updatedStation.icao] = updatedStation
      val safeIdx = state.selectedRunwayPairIndex.coerceIn(0, (updatedStation.runways.size - 1).coerceAtLeast(0))
      val pair = updatedStation.runways.getOrElse(safeIdx) { updatedStation.runways.first() }
      val (pCalc, rCalc) = computeBoardRunwayCalcs(
        updatedStation,
        state.weather,
        state.leftRunwayEndIndex,
        state.rightRunwayEndIndex,
        pair,
        state.customLeftRunwayEnd,
        state.customRightRunwayEnd,
      )
      val vfrAirports = payload.alertConfig.resolvedVfrMonitoredIcaos(payload.favorites)
      weatherNotifier.syncBackgroundSchedule(
        enabled = payload.alertConfig.enabled,
        intervalMinutes = payload.alertConfig.checkIntervalMinutes,
        hasFavorites = payload.favorites.isNotEmpty() || vfrAirports.isNotEmpty(),
      )
      state.copy(
        station = updatedStation,
        selectedRunwayPairIndex = safeIdx,
        primaryRunwayCalc = pCalc,
        reciprocalRunwayCalc = rCalc,
        favoriteIcaos = payload.favorites,
        favoriteRunways = payload.favoriteRunways,
        savedRoutes = payload.savedRoutes,
        savedPresets = payload.savedPresets,
        alertConfig = payload.alertConfig,
        windUnit = payload.unitPreferences.windUnit,
        pressureUnit = payload.unitPreferences.pressureUnit,
        cloudAltitudeUnit = payload.unitPreferences.cloudAltitudeUnit,
        visibilityUnit = payload.unitPreferences.visibilityUnit,
        autoRefreshEnabled = payload.unitPreferences.autoRefreshEnabled,
        autoRefreshIntervalMinutes = resolvedInterval.minutes,
        autoRefreshIntervalSeconds = resolvedInterval.seconds,
        isNightMode = resolvedTheme.isNight,
        themeMode = resolvedTheme,
        preferredNightTheme = resolvedPrefNight,
        autoThemeBySun = payload.unitPreferences.autoThemeBySun,
        keepScreenAwake = payload.unitPreferences.keepScreenAwake,
        cockpitDimLevel = payload.unitPreferences.cockpitDimLevel.coerceIn(0f, 0.70f),
        routeCruiseTasOverrideKt = payload.unitPreferences.routeCruiseTasOverrideKt,
        appLanguage = payload.unitPreferences.appLanguage,
        mapStations = buildMapStationList(updatedStation, payload.favorites),
        logs = appendLog(
          state.logs,
          "INFO",
          LocalizationManager.pick(
            payload.unitPreferences.appLanguage,
            "Резервная копия восстановлена (${payload.favorites.size} избр., ${payload.customRunwaysByIcao.size} ВПП)",
            "Backup restored (${payload.favorites.size} favs, ${payload.customRunwaysByIcao.size} RWY)",
            "Ätiýaçlyk nusga dikeldildi (${payload.favorites.size} saýl., ${payload.customRunwaysByIcao.size} UGZ)",
          ),
        ),
      )
    }

    return Result.success(
      BackupRestoreSummary(
        favoritesCount = payload.favorites.size,
        customRunwayAirportsCount = payload.customRunwaysByIcao.size,
        favoriteRunwaysCount = payload.favoriteRunways.size,
        presetsCount = payload.savedPresets.size,
        exportedAtMillis = payload.exportedAtMillis,
      ),
    )
  }

  fun addShiftNote(noteText: String, icao: String = _uiState.value.station.icao) {
    val trimmed = noteText.trim()
    if (trimmed.isEmpty()) return
    _uiState.update { state ->
      state.copy(
        shiftLogs = appendShiftLog(
          existing = state.shiftLogs,
          icao = icao.trim().uppercase().ifBlank { state.station.icao },
          eventType = "NOTE",
          summary = trimmed,
          rawPayload = "",
          severity = WeatherAlertSeverity.INFO,
        ),
      )
    }
  }

  fun clearShiftLogs() {
    _uiState.update { it.copy(shiftLogs = emptyList()) }
  }

  private fun appendShiftLog(
    existing: List<ShiftLogEntry>,
    icao: String,
    eventType: String,
    summary: String,
    rawPayload: String,
    severity: WeatherAlertSeverity,
  ): List<ShiftLogEntry> {
    val nowMs = System.currentTimeMillis()
    val ts = AviationWeatherParser.currentUtcTimeString()
    val entry = ShiftLogEntry(
      id = "${nowMs}_${existing.size}_${eventType}_${icao}",
      timestampLocal = ts,
      timestampMillis = nowMs,
      icao = icao,
      eventType = eventType,
      summary = summary,
      rawPayload = rawPayload,
      severity = severity,
    )
    // Avoid duplicating identical consecutive METAR observations
    val last = existing.lastOrNull()
    if (last != null &&
      eventType != "NOTE" &&
      last.icao == icao &&
      last.eventType == eventType &&
      last.rawPayload.isNotBlank() &&
      last.rawPayload == rawPayload
    ) {
      return existing
    }
    return (existing + entry).takeLast(120)
  }

  private fun appendLog(
    existing: List<LogEntry>,
    level: String,
    message: String,
  ): List<LogEntry> {
    val ts = AviationWeatherParser.currentUtcTimeString()
    return (listOf(LogEntry(ts, level, message)) + existing).take(50)
  }
}
