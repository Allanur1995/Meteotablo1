package com.example.data

import android.content.Context

class SharedPreferencesFavoriteStorage(
  context: Context,
) : FavoriteAirportsStorage {

  private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  override fun loadFavorites(): List<String> {
    if (!prefs.contains(KEY_FAVORITES)) {
      saveFavorites(DEFAULT_FAVORITE_ICAOS)
      return DEFAULT_FAVORITE_ICAOS
    }
    val raw = prefs.getString(KEY_FAVORITES, "").orEmpty()
    return raw
      .split(",")
      .map { it.trim().uppercase() }
      .filter { it.length == 4 }
      .distinct()
  }

  override fun saveFavorites(icaos: List<String>) {
    val clean = icaos
      .map { it.trim().uppercase() }
      .filter { it.length == 4 }
      .distinct()
    prefs.edit().putString(KEY_FAVORITES, clean.joinToString(",")).apply()
  }

  private companion object {
    const val PREFS_NAME = "meteotablo_prefs"
    const val KEY_FAVORITES = "favorite_icao_codes"
  }
}

class SharedPreferencesServerConfigStorage(
  context: Context,
) : ServerConfigStorage {

  private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  override fun loadConfig(): ServerConfig {
    if (!prefs.contains(KEY_SERVER_URL)) {
      val defaults = ServerConfig()
      saveConfig(defaults)
      return defaults
    }
    val useCustom = prefs.getBoolean(KEY_USE_CUSTOM_SERVER, true)
    val fallbackNoaa = prefs.getBoolean(KEY_FALLBACK_NOAA, true)
    val rawMode = prefs.getString(KEY_SOURCE_MODE, null)
    val parsedMode = rawMode?.let { name ->
      DataSourceMode.entries.firstOrNull { it.name == name }
    } ?: when {
      !useCustom -> DataSourceMode.INTERNET_ONLY
      !fallbackNoaa -> DataSourceMode.IP_ONLY
      else -> DataSourceMode.AUTO_IP_FIRST
    }
    val loadedUrl = prefs.getString(KEY_SERVER_URL, ServerConfig.DEFAULT_SERVER_URL)
      ?.trim()
      ?.ifBlank { ServerConfig.DEFAULT_SERVER_URL }
      ?: ServerConfig.DEFAULT_SERVER_URL
    val migratedUrl = ServerConfig.migrateLegacyUrl(loadedUrl)
    return ServerConfig(
      url = migratedUrl,
      username = prefs.getString(KEY_USERNAME, ServerConfig.DEFAULT_USERNAME).orEmpty(),
      password = prefs.getString(KEY_PASSWORD, ServerConfig.DEFAULT_PASSWORD).orEmpty(),
      useCustomServer = useCustom,
      fallbackToNoaa = fallbackNoaa,
      sourceMode = parsedMode,
      useAviationWeatherGov = prefs.getBoolean(KEY_USE_AWC, true),
      useNoaaTgftp = prefs.getBoolean(KEY_USE_TGFTP, true),
      useVatsimMetar = prefs.getBoolean(KEY_USE_VATSIM, true),
      proxyMode = ProxyMode.fromIdOrName(prefs.getString(KEY_PROXY_MODE, null)),
      proxyHost = prefs.getString(KEY_PROXY_HOST, "").orEmpty().trim(),
      proxyPort = prefs.getInt(KEY_PROXY_PORT, 8080).coerceIn(1, 65535),
      proxyUsername = prefs.getString(KEY_PROXY_USER, "").orEmpty(),
      proxyPassword = prefs.getString(KEY_PROXY_PASS, "").orEmpty(),
      proxyBypassLocalIp = prefs.getBoolean(KEY_PROXY_BYPASS_LOCAL, true),
      proxyBypassCustomServer = prefs.getBoolean(KEY_PROXY_BYPASS_CUSTOM_SERVER, false),
    )
  }

  override fun saveConfig(config: ServerConfig) {
    val normalizedUrl = normalizeServerUrl(config.url)
    val resolvedMode = config.resolvedMode()
    prefs.edit()
      .putString(KEY_SERVER_URL, normalizedUrl)
      .putString(KEY_USERNAME, config.username.trim())
      .putString(KEY_PASSWORD, config.password)
      .putBoolean(KEY_USE_CUSTOM_SERVER, config.useCustomServer)
      .putBoolean(KEY_FALLBACK_NOAA, config.fallbackToNoaa)
      .putString(KEY_SOURCE_MODE, resolvedMode.name)
      .putBoolean(KEY_USE_AWC, config.useAviationWeatherGov)
      .putBoolean(KEY_USE_TGFTP, config.useNoaaTgftp)
      .putBoolean(KEY_USE_VATSIM, config.useVatsimMetar)
      .putString(KEY_PROXY_MODE, config.proxyMode.name)
      .putString(KEY_PROXY_HOST, config.proxyHost.trim())
      .putInt(KEY_PROXY_PORT, config.proxyPort.coerceIn(1, 65535))
      .putString(KEY_PROXY_USER, config.proxyUsername.trim())
      .putString(KEY_PROXY_PASS, config.proxyPassword)
      .putBoolean(KEY_PROXY_BYPASS_LOCAL, config.proxyBypassLocalIp)
      .putBoolean(KEY_PROXY_BYPASS_CUSTOM_SERVER, config.proxyBypassCustomServer)
      .apply()
  }

  companion object {
    private const val PREFS_NAME = "meteotablo_prefs"
    private const val KEY_SERVER_URL = "custom_server_url"
    private const val KEY_USERNAME = "custom_server_user"
    private const val KEY_PASSWORD = "custom_server_pass"
    private const val KEY_USE_CUSTOM_SERVER = "use_custom_server"
    private const val KEY_FALLBACK_NOAA = "fallback_to_noaa"
    private const val KEY_SOURCE_MODE = "data_source_mode"
    private const val KEY_USE_AWC = "use_awc_gov"
    private const val KEY_USE_TGFTP = "use_noaa_tgftp"
    private const val KEY_USE_VATSIM = "use_vatsim_metar"
    private const val KEY_PROXY_MODE = "proxy_mode"
    private const val KEY_PROXY_HOST = "proxy_host"
    private const val KEY_PROXY_PORT = "proxy_port"
    private const val KEY_PROXY_USER = "proxy_user"
    private const val KEY_PROXY_PASS = "proxy_pass"
    private const val KEY_PROXY_BYPASS_LOCAL = "proxy_bypass_local_ip"
    private const val KEY_PROXY_BYPASS_CUSTOM_SERVER = "proxy_bypass_custom_server"

    fun normalizeServerUrl(raw: String): String = ServerConfig.normalizeServerUrl(raw)
  }
}

class SharedPreferencesWeatherPresetStorage(
  context: Context,
) : WeatherPresetStorage {

  private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  override fun loadPresets(): List<com.example.model.SavedWeatherPreset> {
    val raw = prefs.getString(KEY_WEATHER_PRESETS, null)
    return WeatherPresetSerializer.fromJson(raw)
  }

  override fun savePresets(presets: List<com.example.model.SavedWeatherPreset>) {
    prefs.edit()
      .putString(KEY_WEATHER_PRESETS, WeatherPresetSerializer.toJson(presets))
      .apply()
  }

  private companion object {
    const val PREFS_NAME = "meteotablo_prefs"
    const val KEY_WEATHER_PRESETS = "saved_weather_presets_json"
  }
}

class SharedPreferencesWeatherAlertStorage(
  context: Context,
) : WeatherAlertStorage {

  private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  override fun loadConfig(): com.example.model.WeatherAlertConfig {
    return WeatherAlertSerializer.configFromJson(prefs.getString(KEY_ALERT_CONFIG, null))
  }

  override fun saveConfig(config: com.example.model.WeatherAlertConfig) {
    prefs.edit().putString(KEY_ALERT_CONFIG, WeatherAlertSerializer.configToJson(config)).apply()
  }

  override fun loadSnapshots(): Map<String, com.example.model.FavoriteWeatherSnapshot> {
    return WeatherAlertSerializer.snapshotsFromJson(prefs.getString(KEY_ALERT_SNAPSHOTS, null))
  }

  override fun saveSnapshots(snapshots: Map<String, com.example.model.FavoriteWeatherSnapshot>) {
    prefs.edit().putString(KEY_ALERT_SNAPSHOTS, WeatherAlertSerializer.snapshotsToJson(snapshots)).apply()
  }

  override fun loadAlerts(): List<com.example.model.WeatherChangeAlert> {
    return WeatherAlertSerializer.alertsFromJson(prefs.getString(KEY_ALERT_HISTORY, null))
  }

  override fun saveAlerts(alerts: List<com.example.model.WeatherChangeAlert>) {
    prefs.edit().putString(KEY_ALERT_HISTORY, WeatherAlertSerializer.alertsToJson(alerts)).apply()
  }

  private companion object {
    const val PREFS_NAME = "meteotablo_prefs"
    const val KEY_ALERT_CONFIG = "weather_alert_config_json"
    const val KEY_ALERT_SNAPSHOTS = "weather_alert_snapshots_json"
    const val KEY_ALERT_HISTORY = "weather_alert_history_json"
  }
}

class SharedPreferencesWindHistoryStorage(
  context: Context,
) : WindHistoryStorage {

  private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  override fun loadAll(): Map<String, List<com.example.model.WindHistoryEntry>> {
    return WindHistorySerializer.fromJson(prefs.getString(KEY_WIND_HISTORY, null))
  }

  override fun saveAll(historyByIcao: Map<String, List<com.example.model.WindHistoryEntry>>) {
    prefs.edit().putString(KEY_WIND_HISTORY, WindHistorySerializer.toJson(historyByIcao)).apply()
  }

  private companion object {
    const val PREFS_NAME = "meteotablo_prefs"
    const val KEY_WIND_HISTORY = "wind_history_by_icao_json"
  }
}

class SharedPreferencesUnitPreferencesStorage(
  context: Context,
) : UnitPreferencesStorage {

  private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  override fun loadPreferences(): UnitPreferences {
    val rawWind = prefs.getString(KEY_WIND_UNIT, null)
    val rawPressure = prefs.getString(KEY_PRESSURE_UNIT, null)
    val rawCloudAlt = prefs.getString(KEY_CLOUD_ALTITUDE_UNIT, null)
    val rawVis = prefs.getString(KEY_VISIBILITY_UNIT, null)
    val wind = com.example.model.WindSpeedUnit.entries.firstOrNull { it.name == rawWind }
      ?: com.example.model.WindSpeedUnit.KT
    val pressure = com.example.model.PressureUnit.entries.firstOrNull { it.name == rawPressure }
      ?: com.example.model.PressureUnit.HPA
    val cloudAlt = com.example.model.CloudAltitudeUnit.entries.firstOrNull { it.name == rawCloudAlt }
      ?: if (pressure == com.example.model.PressureUnit.INHG) {
        com.example.model.CloudAltitudeUnit.FEET
      } else {
        com.example.model.CloudAltitudeUnit.METERS
      }
    val vis = com.example.model.VisibilityUnit.entries.firstOrNull { it.name == rawVis }
      ?: if (pressure == com.example.model.PressureUnit.INHG) {
        com.example.model.VisibilityUnit.STATUTE_MILES
      } else {
        com.example.model.VisibilityUnit.METERS
      }
    val autoRefreshEnabled = prefs.getBoolean(KEY_AUTO_REFRESH_ENABLED, true)
    val rawSeconds = prefs.getInt(KEY_AUTO_REFRESH_INTERVAL_SECONDS, 0)
    val rawInterval = prefs.getInt(
      KEY_AUTO_REFRESH_INTERVAL_MINUTES,
      AutoRefreshInterval.ONE_MIN.minutes,
    )
    val resolvedInterval = AutoRefreshInterval.resolve(rawSeconds, rawInterval)
    val isNightMode = prefs.getBoolean(KEY_IS_NIGHT_MODE, false)
    val preferredNightRaw = prefs.getString(KEY_PREFERRED_NIGHT_THEME, null)
    val preferredNight = com.example.model.CockpitThemeMode.fromId(preferredNightRaw, fallbackNight = true)
      .let { if (it.isNight) it else com.example.model.CockpitThemeMode.NIGHT_RED }
    val rawTheme = prefs.getString(KEY_THEME_MODE, null)
    val themeMode = if (rawTheme != null) {
      com.example.model.CockpitThemeMode.fromId(rawTheme, fallbackNight = isNightMode)
    } else if (isNightMode) {
      preferredNight
    } else {
      com.example.model.CockpitThemeMode.DAY
    }
    val appLanguage = com.example.model.AppLanguage.fromCode(prefs.getString(KEY_APP_LANGUAGE, null))
    return UnitPreferences(
      windUnit = wind,
      pressureUnit = pressure,
      autoRefreshEnabled = autoRefreshEnabled,
      autoRefreshIntervalMinutes = resolvedInterval.minutes,
      isNightMode = themeMode.isNight,
      cloudAltitudeUnit = cloudAlt,
      visibilityUnit = vis,
      themeMode = themeMode,
      preferredNightTheme = preferredNight,
      appLanguage = appLanguage,
      autoRefreshIntervalSeconds = resolvedInterval.seconds,
      autoThemeBySun = prefs.getBoolean(KEY_AUTO_THEME_BY_SUN, false),
      keepScreenAwake = prefs.getBoolean(KEY_KEEP_SCREEN_AWAKE, false),
      lastRunwayEndByIcao = decodeIntMap(prefs.getString(KEY_LAST_RUNWAY_BY_ICAO, null)),
      lastSurfaceByIcao = decodeStringMap(prefs.getString(KEY_LAST_SURFACE_BY_ICAO, null)),
      cockpitDimLevel = prefs.getFloat(KEY_COCKPIT_DIM_LEVEL, 0f).coerceIn(0f, 0.70f),
      routeCruiseTasOverrideKt = prefs.getInt(KEY_ROUTE_CRUISE_TAS_OVERRIDE, 0)
        .takeIf { it in com.example.model.SavedRoute.MIN_TAS_KT..com.example.model.SavedRoute.MAX_TAS_KT },
    )
  }

  override fun savePreferences(preferences: UnitPreferences) {
    val validInterval = preferences.resolvedAutoRefreshInterval()
    val resolvedTheme = preferences.resolvedThemeMode()
    val resolvedNightPref = if (resolvedTheme.isNight) {
      resolvedTheme
    } else if (preferences.preferredNightTheme.isNight) {
      preferences.preferredNightTheme
    } else {
      com.example.model.CockpitThemeMode.NIGHT_RED
    }
    prefs.edit()
      .putString(KEY_WIND_UNIT, preferences.windUnit.name)
      .putString(KEY_PRESSURE_UNIT, preferences.pressureUnit.name)
      .putString(KEY_CLOUD_ALTITUDE_UNIT, preferences.cloudAltitudeUnit.name)
      .putString(KEY_VISIBILITY_UNIT, preferences.visibilityUnit.name)
      .putBoolean(KEY_AUTO_REFRESH_ENABLED, preferences.autoRefreshEnabled)
      .putInt(KEY_AUTO_REFRESH_INTERVAL_MINUTES, validInterval.minutes)
      .putInt(KEY_AUTO_REFRESH_INTERVAL_SECONDS, validInterval.seconds)
      .putBoolean(KEY_IS_NIGHT_MODE, resolvedTheme.isNight)
      .putString(KEY_THEME_MODE, resolvedTheme.id)
      .putString(KEY_PREFERRED_NIGHT_THEME, resolvedNightPref.id)
      .putString(KEY_APP_LANGUAGE, preferences.appLanguage.code)
      .putBoolean(KEY_AUTO_THEME_BY_SUN, preferences.autoThemeBySun)
      .putBoolean(KEY_KEEP_SCREEN_AWAKE, preferences.keepScreenAwake)
      .putString(KEY_LAST_RUNWAY_BY_ICAO, encodeIntMap(preferences.lastRunwayEndByIcao))
      .putString(KEY_LAST_SURFACE_BY_ICAO, encodeStringMap(preferences.lastSurfaceByIcao))
      .putFloat(KEY_COCKPIT_DIM_LEVEL, preferences.cockpitDimLevel.coerceIn(0f, 0.70f))
      .putInt(
        KEY_ROUTE_CRUISE_TAS_OVERRIDE,
        preferences.routeCruiseTasOverrideKt?.coerceIn(
          com.example.model.SavedRoute.MIN_TAS_KT,
          com.example.model.SavedRoute.MAX_TAS_KT,
        ) ?: 0,
      )
      .apply()
  }

  private fun encodeIntMap(map: Map<String, Int>): String {
    val obj = org.json.JSONObject()
    map.forEach { (k, v) -> obj.put(k, v) }
    return obj.toString()
  }

  private fun decodeIntMap(raw: String?): Map<String, Int> {
    if (raw.isNullOrBlank()) return emptyMap()
    return runCatching {
      val obj = org.json.JSONObject(raw)
      buildMap {
        val keys = obj.keys()
        while (keys.hasNext()) {
          val k = keys.next().trim().uppercase()
          if (k.length == 4) put(k, obj.optInt(k, 0).coerceAtLeast(0))
        }
      }
    }.getOrDefault(emptyMap())
  }

  private fun encodeStringMap(map: Map<String, String>): String {
    val obj = org.json.JSONObject()
    map.forEach { (k, v) -> obj.put(k, v) }
    return obj.toString()
  }

  private fun decodeStringMap(raw: String?): Map<String, String> {
    if (raw.isNullOrBlank()) return emptyMap()
    return runCatching {
      val obj = org.json.JSONObject(raw)
      buildMap {
        val keys = obj.keys()
        while (keys.hasNext()) {
          val k = keys.next().trim().uppercase()
          val v = obj.optString(k, "").trim()
          if (k.length == 4 && v.isNotEmpty()) put(k, v)
        }
      }
    }.getOrDefault(emptyMap())
  }

  private companion object {
    const val PREFS_NAME = "meteotablo_prefs"
    const val KEY_WIND_UNIT = "preferred_wind_unit"
    const val KEY_PRESSURE_UNIT = "preferred_pressure_unit"
    const val KEY_CLOUD_ALTITUDE_UNIT = "preferred_cloud_altitude_unit"
    const val KEY_VISIBILITY_UNIT = "preferred_visibility_unit"
    const val KEY_AUTO_REFRESH_ENABLED = "auto_refresh_enabled"
    const val KEY_AUTO_REFRESH_INTERVAL_MINUTES = "auto_refresh_interval_minutes"
    const val KEY_AUTO_REFRESH_INTERVAL_SECONDS = "auto_refresh_interval_seconds"
    const val KEY_IS_NIGHT_MODE = "is_night_mode"
    const val KEY_THEME_MODE = "cockpit_theme_mode"
    const val KEY_PREFERRED_NIGHT_THEME = "preferred_night_theme_mode"
    const val KEY_APP_LANGUAGE = "app_language_code"
    const val KEY_AUTO_THEME_BY_SUN = "auto_theme_by_sun"
    const val KEY_KEEP_SCREEN_AWAKE = "keep_screen_awake"
    const val KEY_LAST_RUNWAY_BY_ICAO = "last_runway_end_by_icao"
    const val KEY_LAST_SURFACE_BY_ICAO = "last_surface_by_icao"
    const val KEY_COCKPIT_DIM_LEVEL = "cockpit_dim_level"
    const val KEY_ROUTE_CRUISE_TAS_OVERRIDE = "route_cruise_tas_override_kt"
  }
}

class SharedPreferencesSchemaMigrator(
  context: Context,
) {
  private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  /**
   * Detects an upgrade from v1 (schema < [com.example.model.AuthorBrand.SCHEMA_VERSION]) and
   * marks stale v1 weather/wind caches for one-time cleanup while strictly preserving
   * server credentials, proxy configuration, favorites, and user preferences.
   */
  fun consumePendingV1CacheCleanup(): Boolean {
    val recorded = prefs.getInt(KEY_SCHEMA_VERSION, 0)
    if (recorded < com.example.model.AuthorBrand.SCHEMA_VERSION) {
      val allKeys = prefs.all.keys
      val hasPriorV1Data = allKeys.any { it != KEY_SCHEMA_VERSION && it != KEY_PENDING_V2_CLEANUP }
      val editor = prefs.edit().putInt(KEY_SCHEMA_VERSION, com.example.model.AuthorBrand.SCHEMA_VERSION)
      if (hasPriorV1Data) {
        editor
          .remove("wind_history_by_icao_json")
          .remove("weather_history_24h_by_icao_json")
          .putBoolean(KEY_PENDING_V2_CLEANUP, true)
      }
      editor.apply()
    }
    val pending = prefs.getBoolean(KEY_PENDING_V2_CLEANUP, false)
    if (pending) {
      prefs.edit().putBoolean(KEY_PENDING_V2_CLEANUP, false).apply()
    }
    return pending
  }

  private companion object {
    const val PREFS_NAME = "meteotablo_prefs"
    const val KEY_SCHEMA_VERSION = "app_schema_version"
    const val KEY_PENDING_V2_CLEANUP = "pending_v2_cache_cleanup"
  }
}

class SharedPreferencesWeatherHistoryStorage(
  context: Context,
) : WeatherHistoryStorage {

  private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  override fun loadAll(): Map<String, List<com.example.model.WeatherHistoryEntry>> {
    return WeatherHistorySerializer.fromJson(prefs.getString(KEY_WEATHER_HISTORY_24H, null))
  }

  override fun saveAll(historyByIcao: Map<String, List<com.example.model.WeatherHistoryEntry>>) {
    prefs.edit().putString(KEY_WEATHER_HISTORY_24H, WeatherHistorySerializer.toJson(historyByIcao)).apply()
  }

  private companion object {
    const val PREFS_NAME = "meteotablo_prefs"
    const val KEY_WEATHER_HISTORY_24H = "weather_history_24h_by_icao_json"
  }
}

class SharedPreferencesRecentSearchesStorage(
  context: Context,
) : RecentSearchesStorage {

  private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  override fun loadRecentSearches(): List<String> {
    val raw = prefs.getString(KEY_RECENT_SEARCHES, "").orEmpty()
    if (raw.isBlank()) return emptyList()
    return RecentSearchSerializer.normalizeIcaos(raw.split(","))
  }

  override fun saveRecentSearches(icaos: List<String>) {
    val clean = RecentSearchSerializer.normalizeIcaos(icaos)
    prefs.edit().putString(KEY_RECENT_SEARCHES, clean.joinToString(",")).apply()
  }

  private companion object {
    const val PREFS_NAME = "meteotablo_prefs"
    const val KEY_RECENT_SEARCHES = "recent_search_icao_codes"
  }
}

class SharedPreferencesAirportRunwaysStorage(
  context: Context,
) : AirportRunwaysStorage {

  private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  override fun loadAll(): Map<String, List<com.example.model.RunwayPair>> {
    return AirportRunwaysSerializer.fromJson(prefs.getString(KEY_CUSTOM_RUNWAYS, null))
  }

  override fun saveForAirport(icao: String, runways: List<com.example.model.RunwayPair>) {
    val clean = icao.trim().uppercase()
    if (clean.length != 4 || runways.isEmpty()) return
    val current = loadAll().toMutableMap()
    current[clean] = runways.toList()
    prefs.edit().putString(KEY_CUSTOM_RUNWAYS, AirportRunwaysSerializer.toJson(current)).apply()
  }

  override fun clearForAirport(icao: String) {
    val clean = icao.trim().uppercase()
    if (clean.length != 4) return
    val current = loadAll().toMutableMap()
    if (current.remove(clean) != null) {
      prefs.edit().putString(KEY_CUSTOM_RUNWAYS, AirportRunwaysSerializer.toJson(current)).apply()
    }
  }

  private companion object {
    const val PREFS_NAME = "meteotablo_prefs"
    const val KEY_CUSTOM_RUNWAYS = "custom_airport_runways_json"
  }
}

class SharedPreferencesFavoriteRunwaysStorage(
  context: Context,
) : FavoriteRunwaysStorage {

  private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  override fun loadFavoriteRunways(): List<com.example.model.FavoriteRunway> {
    return FavoriteRunwaysSerializer.fromJson(prefs.getString(KEY_FAVORITE_RUNWAYS, null))
  }

  override fun saveFavoriteRunways(runways: List<com.example.model.FavoriteRunway>) {
    prefs.edit().putString(KEY_FAVORITE_RUNWAYS, FavoriteRunwaysSerializer.toJson(runways)).apply()
  }

  private companion object {
    const val PREFS_NAME = "meteotablo_prefs"
    const val KEY_FAVORITE_RUNWAYS = "favorite_runways_json"
  }
}

class SharedPreferencesSavedRoutesStorage(
  context: Context,
) : SavedRoutesStorage {

  private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  override fun loadRoutes(): List<com.example.model.SavedRoute> {
    return SavedRouteSerializer.fromJson(prefs.getString(KEY_SAVED_ROUTES, null))
  }

  override fun saveRoutes(routes: List<com.example.model.SavedRoute>) {
    prefs.edit()
      .putString(KEY_SAVED_ROUTES, SavedRouteSerializer.toJson(routes))
      .apply()
  }

  private companion object {
    const val PREFS_NAME = "meteotablo_prefs"
    const val KEY_SAVED_ROUTES = "saved_multi_leg_routes_json"
  }
}
