package com.example.data

import com.example.model.AppLanguage
import com.example.model.CloudAltitudeUnit
import com.example.model.CockpitThemeMode
import com.example.model.PressureUnit
import com.example.model.VisibilityUnit
import com.example.model.WindSpeedUnit

enum class AutoRefreshInterval(
  val seconds: Int,
  val minutes: Int,
  val label: String,
) {
  TEN_SEC(10, 0, "10 сек"),
  TWENTY_SEC(20, 0, "20 сек"),
  THIRTY_SEC(30, 0, "30 сек"),
  ONE_MIN(60, 1, "60 сек"),
  FIVE_MIN(300, 5, "5 мин"),
  FIFTEEN_MIN(900, 15, "15 мин"),
  THIRTY_MIN(1800, 30, "30 мин");

  val millis: Long
    get() = seconds * 1000L

  val stateCode: Int
    get() = if (seconds < 60) -seconds else minutes

  val tagKey: String
    get() = if (minutes >= 1) minutes.toString() else "${seconds}s"

  val shortLabel: String
    get() = if (minutes <= 1) "${seconds}с" else "${minutes}м"

  val descriptionLabel: String
    get() = if (minutes <= 1) "$seconds сек" else "$minutes мин"

  fun localizedLabel(isEnglish: Boolean): String =
    localizedLabel(if (isEnglish) AppLanguage.EN else AppLanguage.RU)

  fun localizedLabel(language: AppLanguage): String = when (language) {
    AppLanguage.RU -> label
    AppLanguage.EN -> if (minutes <= 1) "$seconds sec" else "$minutes min"
    AppLanguage.TK -> if (minutes <= 1) "$seconds sek" else "$minutes min"
  }

  fun localizedShortLabel(isEnglish: Boolean): String =
    localizedShortLabel(if (isEnglish) AppLanguage.EN else AppLanguage.RU)

  fun localizedShortLabel(language: AppLanguage): String = when (language) {
    AppLanguage.RU -> shortLabel
    AppLanguage.EN -> if (minutes <= 1) "${seconds}s" else "${minutes}m"
    AppLanguage.TK -> if (minutes <= 1) "${seconds}s" else "${minutes}m"
  }

  fun localizedDescriptionLabel(isEnglish: Boolean): String =
    localizedDescriptionLabel(if (isEnglish) AppLanguage.EN else AppLanguage.RU)

  fun localizedDescriptionLabel(language: AppLanguage): String = when (language) {
    AppLanguage.RU -> descriptionLabel
    AppLanguage.EN -> if (minutes <= 1) "$seconds sec" else "$minutes min"
    AppLanguage.TK -> if (minutes <= 1) "$seconds sek" else "$minutes min"
  }

  companion object {
    fun fromMinutes(minutes: Int): AutoRefreshInterval = when {
      minutes < 0 -> fromSeconds(-minutes)
      minutes == 0 -> ONE_MIN
      else -> entries.firstOrNull { it.minutes == minutes && it.seconds >= 60 } ?: ONE_MIN
    }

    fun fromSeconds(seconds: Int): AutoRefreshInterval =
      entries.firstOrNull { it.seconds == seconds } ?: ONE_MIN

    fun resolve(seconds: Int?, minutes: Int?): AutoRefreshInterval {
      if (seconds != null && seconds > 0) return fromSeconds(seconds)
      if (minutes != null && minutes < 0) return fromSeconds(-minutes)
      return fromMinutes(minutes ?: ONE_MIN.minutes)
    }

    fun formatCountdown(
      nextRefreshEpochMs: Long?,
      enabled: Boolean,
      language: AppLanguage,
      nowMs: Long = System.currentTimeMillis(),
    ): String {
      if (!enabled || nextRefreshEpochMs == null) {
        return when (language) {
          AppLanguage.RU -> "РУЧН."
          AppLanguage.EN -> "MANUAL"
          AppLanguage.TK -> "ELKI"
        }
      }
      val remainingSec = ((nextRefreshEpochMs - nowMs) / 1000L).coerceAtLeast(0L)
      val mins = remainingSec / 60L
      val secs = remainingSec % 60L
      return String.format(java.util.Locale.US, "%02d:%02d", mins, secs)
    }
  }
}

data class UnitPreferences(
  val windUnit: WindSpeedUnit = WindSpeedUnit.KT,
  val pressureUnit: PressureUnit = PressureUnit.HPA,
  val autoRefreshEnabled: Boolean = true,
  val autoRefreshIntervalMinutes: Int = AutoRefreshInterval.ONE_MIN.minutes,
  val isNightMode: Boolean = false,
  val cloudAltitudeUnit: CloudAltitudeUnit = CloudAltitudeUnit.METERS,
  val visibilityUnit: VisibilityUnit = VisibilityUnit.METERS,
  val themeMode: CockpitThemeMode = if (isNightMode) CockpitThemeMode.NIGHT_RED else CockpitThemeMode.DAY,
  val preferredNightTheme: CockpitThemeMode = CockpitThemeMode.NIGHT_RED,
  val appLanguage: AppLanguage = AppLanguage.RU,
  val autoRefreshIntervalSeconds: Int = 0,
  val autoThemeBySun: Boolean = false,
  val keepScreenAwake: Boolean = false,
  val lastRunwayEndByIcao: Map<String, Int> = emptyMap(),
  val lastSurfaceByIcao: Map<String, String> = emptyMap(),
  val cockpitDimLevel: Float = 0f,
  val routeCruiseTasOverrideKt: Int? = null,
) {
  fun resolvedAutoRefreshInterval(): AutoRefreshInterval =
    AutoRefreshInterval.resolve(autoRefreshIntervalSeconds, autoRefreshIntervalMinutes)

  fun resolvedThemeMode(): CockpitThemeMode =
    if (isNightMode && !themeMode.isNight) preferredNightTheme else themeMode
}

interface UnitPreferencesStorage {
  fun loadPreferences(): UnitPreferences
  fun savePreferences(preferences: UnitPreferences)
}

class InMemoryUnitPreferencesStorage : UnitPreferencesStorage {
  private var stored = UnitPreferences()

  override fun loadPreferences(): UnitPreferences = stored

  override fun savePreferences(preferences: UnitPreferences) {
    stored = preferences
  }
}
