package com.example.data

import com.example.model.AppLanguage
import com.example.model.CloudAltitudeUnit
import com.example.model.CockpitThemeMode
import com.example.model.FavoriteRunway
import com.example.model.PressureUnit
import com.example.model.RunwayPair
import com.example.model.SavedRoute
import com.example.model.SavedWeatherPreset
import com.example.model.VisibilityUnit
import com.example.model.WeatherAlertConfig
import com.example.model.WindSpeedUnit
import org.json.JSONArray
import org.json.JSONObject

data class MeteotabloBackupPayload(
  val version: Int = BackupManager.SCHEMA_VERSION,
  val exportedAtMillis: Long = System.currentTimeMillis(),
  val favorites: List<String>,
  val alertConfig: WeatherAlertConfig,
  val unitPreferences: UnitPreferences,
  val savedPresets: List<SavedWeatherPreset>,
  val favoriteRunways: List<FavoriteRunway>,
  val customRunwaysByIcao: Map<String, List<RunwayPair>>,
  val savedRoutes: List<SavedRoute> = emptyList(),
)

data class BackupRestoreSummary(
  val favoritesCount: Int,
  val customRunwayAirportsCount: Int,
  val favoriteRunwaysCount: Int,
  val presetsCount: Int,
  val exportedAtMillis: Long,
)

object BackupManager {
  const val SCHEMA_VERSION = 1
  const val APP_SIGNATURE = "meteotablo_backup"

  fun exportToJson(payload: MeteotabloBackupPayload): String {
    val cleanFavorites = payload.favorites
      .map { it.trim().uppercase() }
      .filter { it.length == 4 && it.all(Char::isLetter) }
      .distinct()
    val unitPrefs = payload.unitPreferences
    val resolvedTheme = unitPrefs.resolvedThemeMode()
    val resolvedInterval = unitPrefs.resolvedAutoRefreshInterval()

    val root = JSONObject().apply {
      put("app", APP_SIGNATURE)
      put("version", SCHEMA_VERSION)
      put("exportedAtMillis", payload.exportedAtMillis)
      put("favorites", JSONArray(cleanFavorites))
      put("alertConfig", JSONObject(WeatherAlertSerializer.configToJson(payload.alertConfig)))
      put(
        "unitPreferences",
        JSONObject().apply {
          put("windUnit", unitPrefs.windUnit.name)
          put("pressureUnit", unitPrefs.pressureUnit.name)
          put("cloudAltitudeUnit", unitPrefs.cloudAltitudeUnit.name)
          put("visibilityUnit", unitPrefs.visibilityUnit.name)
          put("autoRefreshEnabled", unitPrefs.autoRefreshEnabled)
          put("autoRefreshIntervalMinutes", resolvedInterval.minutes)
          put("autoRefreshIntervalSeconds", resolvedInterval.seconds)
          put("isNightMode", resolvedTheme.isNight)
          put("themeMode", resolvedTheme.id)
          put("preferredNightTheme", unitPrefs.preferredNightTheme.id)
          put("appLanguage", unitPrefs.appLanguage.code)
          put("autoThemeBySun", unitPrefs.autoThemeBySun)
          put("keepScreenAwake", unitPrefs.keepScreenAwake)
          put("cockpitDimLevel", unitPrefs.cockpitDimLevel.coerceIn(0f, 0.70f).toDouble())
          if (unitPrefs.routeCruiseTasOverrideKt != null) {
            put("routeCruiseTasOverrideKt", unitPrefs.routeCruiseTasOverrideKt.coerceIn(SavedRoute.MIN_TAS_KT, SavedRoute.MAX_TAS_KT))
          }
        },
      )
      put("savedPresets", JSONArray(WeatherPresetSerializer.toJson(payload.savedPresets)))
      put("favoriteRunways", JSONArray(FavoriteRunwaysSerializer.toJson(payload.favoriteRunways)))
      put("customRunwaysByIcao", JSONObject(AirportRunwaysSerializer.toJson(payload.customRunwaysByIcao)))
      put("savedRoutes", JSONArray(SavedRouteSerializer.toJson(payload.savedRoutes)))
    }
    return root.toString(2)
  }

  fun importFromJson(rawJson: String): Result<MeteotabloBackupPayload> {
    if (rawJson.isBlank()) {
      return Result.failure(IllegalArgumentException("Backup JSON is empty"))
    }
    return runCatching {
      val root = JSONObject(rawJson)
      val appTag = root.optString("app", "")
      if (appTag.isNotBlank() && appTag != APP_SIGNATURE) {
        throw IllegalArgumentException("Unrecognized backup format: $appTag")
      }
      val version = root.optInt("version", 0)
      if (version <= 0 || version > SCHEMA_VERSION) {
        throw IllegalArgumentException("Unsupported backup version: $version")
      }
      if (!root.has("favorites") && !root.has("alertConfig") && !root.has("unitPreferences") && !root.has("customRunwaysByIcao")) {
        throw IllegalArgumentException("Backup file contains no Meteotablo settings")
      }

      val favorites = buildList {
        val arr = root.optJSONArray("favorites")
        if (arr != null) {
          for (i in 0 until arr.length()) {
            val code = arr.optString(i).trim().uppercase()
            if (code.length == 4 && code.all(Char::isLetter)) add(code)
          }
        }
      }.distinct()

      val alertConfig = root.optJSONObject("alertConfig")
        ?.let { WeatherAlertSerializer.configFromJson(it.toString()) }
        ?: WeatherAlertConfig()

      val unitPrefs = root.optJSONObject("unitPreferences")?.let { obj ->
        val wind = WindSpeedUnit.entries.firstOrNull { it.name == obj.optString("windUnit") } ?: WindSpeedUnit.KT
        val pressure = PressureUnit.entries.firstOrNull { it.name == obj.optString("pressureUnit") } ?: PressureUnit.HPA
        val cloud = CloudAltitudeUnit.entries.firstOrNull { it.name == obj.optString("cloudAltitudeUnit") } ?: CloudAltitudeUnit.METERS
        val vis = VisibilityUnit.entries.firstOrNull { it.name == obj.optString("visibilityUnit") } ?: VisibilityUnit.METERS
        val autoEnabled = obj.optBoolean("autoRefreshEnabled", true)
        val interval = AutoRefreshInterval.resolve(
          seconds = obj.optInt("autoRefreshIntervalSeconds", 0),
          minutes = obj.optInt("autoRefreshIntervalMinutes", AutoRefreshInterval.ONE_MIN.minutes),
        )
        val isNight = obj.optBoolean("isNightMode", false)
        val theme = CockpitThemeMode.fromId(obj.optString("themeMode", null), fallbackNight = isNight)
        val prefNight = CockpitThemeMode.fromId(obj.optString("preferredNightTheme", null), fallbackNight = true)
          .let { if (it.isNight) it else CockpitThemeMode.NIGHT_RED }
        val lang = AppLanguage.fromCode(obj.optString("appLanguage", null))
        UnitPreferences(
          windUnit = wind,
          pressureUnit = pressure,
          autoRefreshEnabled = autoEnabled,
          autoRefreshIntervalMinutes = interval.minutes,
          isNightMode = theme.isNight,
          cloudAltitudeUnit = cloud,
          visibilityUnit = vis,
          themeMode = theme,
          preferredNightTheme = prefNight,
          appLanguage = lang,
          autoRefreshIntervalSeconds = interval.seconds,
          autoThemeBySun = obj.optBoolean("autoThemeBySun", false),
          keepScreenAwake = obj.optBoolean("keepScreenAwake", false),
          cockpitDimLevel = obj.optDouble("cockpitDimLevel", 0.0).toFloat().coerceIn(0f, 0.70f),
          routeCruiseTasOverrideKt = if (obj.has("routeCruiseTasOverrideKt") && !obj.isNull("routeCruiseTasOverrideKt")) {
            obj.optInt("routeCruiseTasOverrideKt").coerceIn(SavedRoute.MIN_TAS_KT, SavedRoute.MAX_TAS_KT)
          } else {
            null
          },
        )
      } ?: UnitPreferences()

      val savedPresets = root.optJSONArray("savedPresets")
        ?.let { WeatherPresetSerializer.fromJson(it.toString()) }
        ?: emptyList()

      val favoriteRunways = root.optJSONArray("favoriteRunways")
        ?.let { FavoriteRunwaysSerializer.fromJson(it.toString()) }
        ?: emptyList()

      val customRunways = root.optJSONObject("customRunwaysByIcao")
        ?.let { AirportRunwaysSerializer.fromJson(it.toString()) }
        ?: emptyMap()

      val savedRoutes = root.optJSONArray("savedRoutes")
        ?.let { SavedRouteSerializer.fromJson(it.toString()) }
        ?: emptyList()

      MeteotabloBackupPayload(
        version = version,
        exportedAtMillis = root.optLong("exportedAtMillis", System.currentTimeMillis()),
        favorites = favorites,
        alertConfig = alertConfig,
        unitPreferences = unitPrefs,
        savedPresets = savedPresets,
        favoriteRunways = favoriteRunways,
        customRunwaysByIcao = customRunways,
        savedRoutes = savedRoutes,
      )
    }
  }
}
