package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.AirportCatalog
import com.example.data.AviationWeatherRepository
import com.example.data.SharedPreferencesFavoriteStorage
import com.example.data.SharedPreferencesServerConfigStorage
import com.example.data.SharedPreferencesUnitPreferencesStorage
import com.example.data.SharedPreferencesWeatherAlertStorage
import com.example.domain.MetarFreshness
import com.example.domain.MetarStalenessHelper
import com.example.model.CockpitThemeMode
import com.example.notifications.AndroidWeatherNotifier
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MeteotabloWidgetProvider : AppWidgetProvider() {

  override fun onUpdate(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetIds: IntArray,
  ) {
    val snapshot = WidgetSnapshotStore.load(context)
    appWidgetIds.forEach { widgetId ->
      renderWidget(context, appWidgetManager, widgetId, snapshot)
    }
  }

  override fun onReceive(context: Context, intent: Intent) {
    super.onReceive(context, intent)
    when (intent.action) {
      ACTION_REFRESH_WIDGET -> {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
          try {
            refreshFromNetwork(context.applicationContext, overrideIcao = null)
          } finally {
            pending.finish()
          }
        }
      }
      ACTION_CYCLE_FAVORITE -> {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
          try {
            val nextIcao = computeNextFavoriteIcao(context.applicationContext)
            if (nextIcao != null) {
              val existing = WidgetSnapshotStore.load(context.applicationContext)
              val station = AirportCatalog.findOrDefault(nextIcao)
              val prefs = SharedPreferencesUnitPreferencesStorage(context.applicationContext).loadPreferences()
              // Update widget immediately with target station header while fetching live weather
              WidgetSnapshotStore.save(
                context.applicationContext,
                com.example.widget.WidgetSnapshot(
                  icao = nextIcao,
                  city = station.localizedCity(prefs.appLanguage),
                  categoryCode = "...",
                  windText = existing?.windText ?: "---",
                  qnhText = existing?.qnhText ?: "QNH ----",
                  rawMetar = "Loading $nextIcao…",
                  obsTimeUtc = "--:--Z",
                  crosswindAlert = false,
                  themeModeId = prefs.resolvedThemeMode().id,
                ),
              )
              updateAllWidgets(context.applicationContext)
              refreshFromNetwork(context.applicationContext, overrideIcao = nextIcao)
            }
          } finally {
            pending.finish()
          }
        }
      }
    }
  }

  private fun computeNextFavoriteIcao(context: Context): String? {
    val favorites = runCatching {
      SharedPreferencesFavoriteStorage(context).loadFavorites()
    }.getOrDefault(emptyList())
      .map { it.trim().uppercase() }
      .filter { it.length == 4 }
      .distinct()
    if (favorites.isEmpty()) return null
    val current = WidgetSnapshotStore.load(context)?.icao?.trim()?.uppercase()
    val idx = favorites.indexOf(current)
    return if (idx == -1) favorites.first() else favorites[(idx + 1) % favorites.size]
  }

  private suspend fun refreshFromNetwork(context: Context, overrideIcao: String? = null) {
    val stored = WidgetSnapshotStore.load(context)
    val favorites = runCatching { SharedPreferencesFavoriteStorage(context).loadFavorites() }.getOrDefault(emptyList())
    val targetIcao = overrideIcao ?: stored?.icao ?: favorites.firstOrNull() ?: "UTAM"
    val station = AirportCatalog.findOrDefault(targetIcao)
    val serverConfig = SharedPreferencesServerConfigStorage(context).loadConfig()
    val prefs = SharedPreferencesUnitPreferencesStorage(context).loadPreferences()
    val alertConfig = SharedPreferencesWeatherAlertStorage(context).loadConfig()

    val repo = AviationWeatherRepository()
    repo.fetchLiveWeather(station, serverConfig, prefs.appLanguage).onSuccess { fetched ->
      val wind = fetched.weather.wind
      val peakKt = maxOf(wind.speedKt, wind.gustKt ?: 0).toDouble()
      val bestXw = fetched.resolvedStation.allRunwayEnds().minOfOrNull { end ->
        if (wind.isVariable || wind.directionDeg == null) peakKt
        else abs(peakKt * sin((wind.directionDeg - end.headingDeg) * PI / 180.0))
      } ?: 0.0
      val xwAlert = alertConfig.crosswindWarningEnabled && bestXw > alertConfig.maxCrosswindKt + 0.05
      WidgetSnapshotStore.saveAndRefresh(
        context = context,
        station = fetched.resolvedStation,
        weather = fetched.weather,
        windUnit = prefs.windUnit,
        pressureUnit = prefs.pressureUnit,
        language = prefs.appLanguage,
        crosswindAlert = xwAlert,
        themeMode = prefs.resolvedThemeMode(),
      )
    }.onFailure {
      updateAllWidgets(context)
    }
  }

  companion object {
    const val ACTION_REFRESH_WIDGET = "com.example.widget.ACTION_REFRESH_METEOTABLO"
    const val ACTION_CYCLE_FAVORITE = "com.example.widget.ACTION_CYCLE_FAVORITE_METEOTABLO"

    fun updateAllWidgets(context: Context) {
      runCatching {
        val manager = AppWidgetManager.getInstance(context)
        val component = ComponentName(context, MeteotabloWidgetProvider::class.java)
        val ids = manager.getAppWidgetIds(component)
        if (ids.isEmpty()) return
        val snapshot = WidgetSnapshotStore.load(context)
        ids.forEach { id ->
          renderWidget(context, manager, id, snapshot)
        }
      }
    }

    private fun renderWidget(
      context: Context,
      manager: AppWidgetManager,
      widgetId: Int,
      snapshot: WidgetSnapshot?,
    ) {
      val views = RemoteViews(context.packageName, R.layout.widget_meteotablo)
      val themeMode = CockpitThemeMode.fromId(
        snapshot?.themeModeId,
        fallbackNight = true,
      )
      val bgRes = when (themeMode) {
        CockpitThemeMode.DAY -> R.drawable.widget_bg_day
        CockpitThemeMode.NIGHT_RED -> R.drawable.widget_bg_night_red
        CockpitThemeMode.NIGHT_DARK_BLUE -> R.drawable.widget_bg_dark
      }
      val badgeBgRes = when (themeMode) {
        CockpitThemeMode.DAY -> R.drawable.widget_badge_bg_day
        CockpitThemeMode.NIGHT_RED -> R.drawable.widget_badge_bg_night_red
        CockpitThemeMode.NIGHT_DARK_BLUE -> R.drawable.widget_badge_bg
      }
      val textPrimary = when (themeMode) {
        CockpitThemeMode.DAY -> Color.parseColor("#FF0F172A")
        CockpitThemeMode.NIGHT_RED -> Color.parseColor("#FFFFD6D6")
        CockpitThemeMode.NIGHT_DARK_BLUE -> Color.parseColor("#FFF1F6FC")
      }
      val textSecondary = when (themeMode) {
        CockpitThemeMode.DAY -> Color.parseColor("#FF475569")
        CockpitThemeMode.NIGHT_RED -> Color.parseColor("#FFC98A8A")
        CockpitThemeMode.NIGHT_DARK_BLUE -> Color.parseColor("#FFB4C5D8")
      }
      val textMuted = when (themeMode) {
        CockpitThemeMode.DAY -> Color.parseColor("#FF64748B")
        CockpitThemeMode.NIGHT_RED -> Color.parseColor("#FFA66B6B")
        CockpitThemeMode.NIGHT_DARK_BLUE -> Color.parseColor("#FF8399B2")
      }
      val windAccent = when (themeMode) {
        CockpitThemeMode.DAY -> Color.parseColor("#FFC85A00")
        CockpitThemeMode.NIGHT_RED -> Color.parseColor("#FFFF7A59")
        CockpitThemeMode.NIGHT_DARK_BLUE -> Color.parseColor("#FFFFA31A")
      }
      val qnhAccent = when (themeMode) {
        CockpitThemeMode.DAY -> Color.parseColor("#FF0369A1")
        CockpitThemeMode.NIGHT_RED -> Color.parseColor("#FFFFB4A2")
        CockpitThemeMode.NIGHT_DARK_BLUE -> Color.parseColor("#FF38BDF8")
      }

      views.setInt(R.id.widget_root, "setBackgroundResource", bgRes)
      views.setInt(R.id.widget_category_badge, "setBackgroundResource", badgeBgRes)
      views.setInt(R.id.widget_age_badge, "setBackgroundResource", badgeBgRes)
      views.setTextColor(R.id.widget_icao, textPrimary)
      views.setTextColor(R.id.widget_city, textSecondary)
      views.setTextColor(R.id.widget_wind, windAccent)
      views.setTextColor(R.id.widget_cycle_fav_btn, qnhAccent)
      views.setTextColor(R.id.widget_refresh_btn, windAccent)
      views.setTextColor(R.id.widget_qnh, qnhAccent)
      views.setTextColor(R.id.widget_raw_metar, textSecondary)
      views.setTextColor(R.id.widget_obs_time, textMuted)

      val icao = snapshot?.icao ?: "UTAM"
      views.setTextViewText(R.id.widget_icao, icao)
      views.setTextViewText(R.id.widget_city, snapshot?.city ?: "Mary")
      val cat = snapshot?.categoryCode ?: "---"
      val catLabel = if (snapshot?.crosswindAlert == true) "$cat !" else cat
      views.setTextViewText(R.id.widget_category_badge, catLabel)
      val catColor = when {
        snapshot?.crosswindAlert == true -> if (themeMode == CockpitThemeMode.DAY) Color.parseColor("#FFDC2626") else Color.parseColor("#FFFF5C5C")
        cat == "VFR" -> if (themeMode == CockpitThemeMode.DAY) Color.parseColor("#FF047857") else Color.parseColor("#FF22E59B")
        cat == "MVFR" -> windAccent
        cat == "IFR" -> if (themeMode == CockpitThemeMode.DAY) Color.parseColor("#FFDC2626") else Color.parseColor("#FFFF5C5C")
        else -> textSecondary
      }
      views.setTextColor(R.id.widget_category_badge, catColor)
      views.setTextViewText(R.id.widget_wind, snapshot?.windText ?: "--- / -- kt")
      views.setTextViewText(R.id.widget_qnh, snapshot?.qnhText ?: "QNH ----")
      views.setTextViewText(
        R.id.widget_raw_metar,
        snapshot?.rawMetar?.takeIf { it.isNotBlank() } ?: context.getString(R.string.widget_open_app_hint),
      )
      views.setTextViewText(R.id.widget_obs_time, snapshot?.obsTimeUtc ?: "--:--Z")

      val prefsLang = runCatching {
        SharedPreferencesUnitPreferencesStorage(context).loadPreferences().appLanguage
      }.getOrDefault(com.example.model.AppLanguage.RU)
      val staleness = MetarStalenessHelper.evaluate(
        observationTimeUtc = snapshot?.obsTimeUtc.orEmpty(),
        rawMetar = snapshot?.rawMetar.orEmpty(),
      )
      val ageText = if (staleness.freshness == MetarFreshness.UNKNOWN) "--" else staleness.shortLabel(prefsLang)
      val ageColor = when (staleness.freshness) {
        MetarFreshness.FRESH -> if (themeMode == CockpitThemeMode.DAY) Color.parseColor("#FF047857") else Color.parseColor("#FF22E59B")
        MetarFreshness.AGING -> windAccent
        MetarFreshness.STALE -> if (themeMode == CockpitThemeMode.DAY) Color.parseColor("#FFDC2626") else Color.parseColor("#FFFF5C5C")
        MetarFreshness.UNKNOWN -> textMuted
      }
      views.setTextViewText(R.id.widget_age_badge, ageText)
      views.setTextColor(R.id.widget_age_badge, ageColor)

      val openIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(AndroidWeatherNotifier.EXTRA_ALERT_ICAO, icao)
      }
      val openPending = PendingIntent.getActivity(
        context,
        widgetId,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
      views.setOnClickPendingIntent(R.id.widget_root, openPending)

      val cycleIntent = Intent(context, MeteotabloWidgetProvider::class.java).apply {
        action = ACTION_CYCLE_FAVORITE
      }
      val cyclePending = PendingIntent.getBroadcast(
        context,
        widgetId + 20_000,
        cycleIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
      views.setOnClickPendingIntent(R.id.widget_cycle_fav_btn, cyclePending)

      val refreshIntent = Intent(context, MeteotabloWidgetProvider::class.java).apply {
        action = ACTION_REFRESH_WIDGET
      }
      val refreshPending = PendingIntent.getBroadcast(
        context,
        widgetId + 10_000,
        refreshIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
      views.setOnClickPendingIntent(R.id.widget_refresh_btn, refreshPending)

      manager.updateAppWidget(widgetId, views)
    }
  }
}
