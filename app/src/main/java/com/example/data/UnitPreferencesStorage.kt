package com.example.data

import com.example.model.AppLanguage
import com.example.model.CloudAltitudeUnit
import com.example.model.CockpitThemeMode
import com.example.model.PressureUnit
import com.example.model.VisibilityUnit
import com.example.model.WindSpeedUnit

enum class AutoRefreshInterval(
  val minutes: Int,
  val label: String,
) {
  ONE_MIN(1, "60 сек"),
  FIVE_MIN(5, "5 мин"),
  FIFTEEN_MIN(15, "15 мин"),
  THIRTY_MIN(30, "30 мин");

  val shortLabel: String
    get() = if (minutes == 1) "60с" else "${minutes}м"

  val descriptionLabel: String
    get() = if (minutes == 1) "60 сек" else "$minutes мин"

  fun localizedLabel(isEnglish: Boolean): String =
    localizedLabel(if (isEnglish) AppLanguage.EN else AppLanguage.RU)

  fun localizedLabel(language: AppLanguage): String = when (language) {
    AppLanguage.RU -> label
    AppLanguage.EN -> if (minutes == 1) "60 sec" else "$minutes min"
    AppLanguage.TK -> if (minutes == 1) "60 sek" else "$minutes min"
  }

  fun localizedShortLabel(isEnglish: Boolean): String =
    localizedShortLabel(if (isEnglish) AppLanguage.EN else AppLanguage.RU)

  fun localizedShortLabel(language: AppLanguage): String = when (language) {
    AppLanguage.RU -> shortLabel
    AppLanguage.EN -> if (minutes == 1) "60s" else "${minutes}m"
    AppLanguage.TK -> if (minutes == 1) "60s" else "${minutes}m"
  }

  fun localizedDescriptionLabel(isEnglish: Boolean): String =
    localizedDescriptionLabel(if (isEnglish) AppLanguage.EN else AppLanguage.RU)

  fun localizedDescriptionLabel(language: AppLanguage): String = when (language) {
    AppLanguage.RU -> descriptionLabel
    AppLanguage.EN -> if (minutes == 1) "60 sec" else "$minutes min"
    AppLanguage.TK -> if (minutes == 1) "60 sek" else "$minutes min"
  }

  companion object {
    fun fromMinutes(minutes: Int): AutoRefreshInterval =
      entries.firstOrNull { it.minutes == minutes } ?: ONE_MIN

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
) {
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
