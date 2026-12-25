package com.example.widget

import android.content.Context
import com.example.domain.AirportMapProjection
import com.example.domain.FlightCategory
import com.example.domain.LocalizationManager
import com.example.domain.UnitConverter
import com.example.model.AirportStation
import com.example.model.AppLanguage
import com.example.model.CockpitThemeMode
import com.example.model.DecodedWeather
import com.example.model.PressureUnit
import com.example.model.WindSpeedUnit
import java.util.Locale

data class WidgetSnapshot(
  val icao: String,
  val city: String,
  val categoryCode: String,
  val windText: String,
  val qnhText: String,
  val rawMetar: String,
  val obsTimeUtc: String,
  val crosswindAlert: Boolean = false,
  val themeModeId: String = CockpitThemeMode.NIGHT_DARK_BLUE.id,
)

object WidgetSnapshotStore {
  private const val PREFS_NAME = "meteotablo_widget_snapshot"
  private const val KEY_ICAO = "icao"
  private const val KEY_CITY = "city"
  private const val KEY_CATEGORY = "category"
  private const val KEY_WIND = "wind"
  private const val KEY_QNH = "qnh"
  private const val KEY_METAR = "raw_metar"
  private const val KEY_OBS_TIME = "obs_time"
  private const val KEY_XW_ALERT = "xw_alert"
  private const val KEY_THEME_MODE = "theme_mode_id"

  fun buildSnapshot(
    station: AirportStation,
    weather: DecodedWeather,
    windUnit: WindSpeedUnit,
    pressureUnit: PressureUnit,
    language: AppLanguage,
    crosswindAlert: Boolean = false,
    themeMode: CockpitThemeMode = CockpitThemeMode.NIGHT_DARK_BLUE,
  ): WidgetSnapshot {
    val category = AirportMapProjection.evaluateFlightCategory(weather)
    val calmWord = LocalizationManager.pick(language, "Штиль", "Calm", "Asuda")
    val wUnit = windUnit.localizedLabel(language)
    val windText = when {
      weather.wind.isCalm -> "$calmWord 0 $wUnit"
      weather.wind.isVariable -> {
        val spd = UnitConverter.formatWindSpeedValue(weather.wind.speedKt, windUnit)
        val g = weather.wind.gustKt?.let { "G${UnitConverter.formatWindSpeedValue(it, windUnit)}" }.orEmpty()
        "VRB $spd$g $wUnit"
      }
      weather.wind.directionDeg != null -> {
        val spd = UnitConverter.formatWindSpeedValue(weather.wind.speedKt, windUnit)
        val g = weather.wind.gustKt?.let { "G${UnitConverter.formatWindSpeedValue(it, windUnit)}" }.orEmpty()
        String.format(Locale.US, "%03d° %s%s %s", weather.wind.directionDeg, spd, g, wUnit)
      }
      else -> "--- / -- $wUnit"
    }
    val (qnhVal, qnhUnit) = UnitConverter.formatPressurePrimary(
      hpa = weather.qnhHpa,
      inHg = weather.qnhInHg,
      unit = pressureUnit,
      locale = Locale.US,
    )
    return WidgetSnapshot(
      icao = station.icao.trim().uppercase(),
      city = station.localizedCity(language),
      categoryCode = if (category == FlightCategory.UNKNOWN) "---" else category.code,
      windText = windText,
      qnhText = "QNH $qnhVal $qnhUnit",
      rawMetar = weather.rawMetar.ifBlank { "${station.icao} METAR" },
      obsTimeUtc = weather.observationTimeUtc,
      crosswindAlert = crosswindAlert,
      themeModeId = themeMode.id,
    )
  }

  fun save(context: Context, snapshot: WidgetSnapshot) {
    val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    prefs.edit()
      .putString(KEY_ICAO, snapshot.icao)
      .putString(KEY_CITY, snapshot.city)
      .putString(KEY_CATEGORY, snapshot.categoryCode)
      .putString(KEY_WIND, snapshot.windText)
      .putString(KEY_QNH, snapshot.qnhText)
      .putString(KEY_METAR, snapshot.rawMetar)
      .putString(KEY_OBS_TIME, snapshot.obsTimeUtc)
      .putBoolean(KEY_XW_ALERT, snapshot.crosswindAlert)
      .putString(KEY_THEME_MODE, snapshot.themeModeId)
      .apply()
  }

  fun load(context: Context): WidgetSnapshot? {
    val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val icao = prefs.getString(KEY_ICAO, null)?.takeIf { it.isNotBlank() } ?: return null
    return WidgetSnapshot(
      icao = icao,
      city = prefs.getString(KEY_CITY, icao).orEmpty(),
      categoryCode = prefs.getString(KEY_CATEGORY, "---").orEmpty(),
      windText = prefs.getString(KEY_WIND, "---").orEmpty(),
      qnhText = prefs.getString(KEY_QNH, "QNH ----").orEmpty(),
      rawMetar = prefs.getString(KEY_METAR, "").orEmpty(),
      obsTimeUtc = prefs.getString(KEY_OBS_TIME, "--:--Z").orEmpty(),
      crosswindAlert = prefs.getBoolean(KEY_XW_ALERT, false),
      themeModeId = prefs.getString(KEY_THEME_MODE, CockpitThemeMode.NIGHT_DARK_BLUE.id)
        ?: CockpitThemeMode.NIGHT_DARK_BLUE.id,
    )
  }

  fun saveAndRefresh(
    context: Context,
    station: AirportStation,
    weather: DecodedWeather,
    windUnit: WindSpeedUnit,
    pressureUnit: PressureUnit,
    language: AppLanguage,
    crosswindAlert: Boolean = false,
    themeMode: CockpitThemeMode = CockpitThemeMode.NIGHT_DARK_BLUE,
  ) {
    val snap = buildSnapshot(
      station = station,
      weather = weather,
      windUnit = windUnit,
      pressureUnit = pressureUnit,
      language = language,
      crosswindAlert = crosswindAlert,
      themeMode = themeMode,
    )
    save(context, snap)
    MeteotabloWidgetProvider.updateAllWidgets(context)
  }
}
