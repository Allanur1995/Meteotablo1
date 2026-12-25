package com.example.model

enum class WeatherAlertSeverity(val label: String) {
  INFO("Инфо"),
  WARNING("Внимание"),
  CRITICAL("Критично");

  fun localizedLabel(isEnglish: Boolean): String =
    localizedLabel(if (isEnglish) AppLanguage.EN else AppLanguage.RU)

  fun localizedLabel(language: AppLanguage): String = when (language) {
    AppLanguage.RU -> label
    AppLanguage.EN -> when (this) {
      INFO -> "Info"
      WARNING -> "Warning"
      CRITICAL -> "Critical"
    }
    AppLanguage.TK -> when (this) {
      INFO -> "Maglumat"
      WARNING -> "Üns beriň"
      CRITICAL -> "Howply"
    }
  }
}

enum class AircraftTypePreset(
  val id: String,
  val displayName: String,
  val defaultMaxCrosswindKt: Int,
  val defaultCruiseTasKt: Int,
) {
  CESSNA_172("CESSNA_172", "Cessna 172", 15, 115),
  AN_2("AN_2", "Ан-2", 16, 105),
  PIPER_PA28("PIPER_PA28", "Piper PA-28", 17, 120),
  BEECH_KING_AIR("BEECH_KING_AIR", "King Air 350", 25, 280),
  ATR_72("ATR_72", "ATR 72 / Ан-24", 35, 270),
  B737("B737", "B737", 35, 445),
  B738("B738", "B738", 36, 450),
  B773("B773", "B773", 38, 490),
  A320_B737("A320_B737", "A320 / B737", 38, 450),
  B777_WIDE("B777_WIDE", "B777 / A330", 40, 490),
  CUSTOM("CUSTOM", "Свой тип ВС", 20, 250);

  fun localizedDisplayName(isEnglish: Boolean): String =
    localizedDisplayName(if (isEnglish) AppLanguage.EN else AppLanguage.RU)

  fun localizedDisplayName(language: AppLanguage): String = when (language) {
    AppLanguage.RU -> displayName
    AppLanguage.EN -> when (this) {
      AN_2 -> "An-2"
      ATR_72 -> "ATR 72 / An-24"
      CUSTOM -> "Custom Aircraft"
      else -> displayName
    }
    AppLanguage.TK -> when (this) {
      AN_2 -> "An-2"
      ATR_72 -> "ATR 72 / An-24"
      CUSTOM -> "Öz uçar görnüşim"
      else -> displayName
    }
  }

  companion object {
    fun fromId(id: String?): AircraftTypePreset =
      entries.firstOrNull { it.id == id } ?: ATR_72
  }
}

enum class RunwaySurfaceCondition(
  val id: String,
  val factor: Double,
  val labelRu: String,
  val labelEn: String,
  val labelTk: String,
) {
  DRY("DRY", 1.00, "Сухая (100%)", "Dry (100%)", "Gury (100%)"),
  WET("WET", 0.80, "Мокрая (80%)", "Wet (80%)", "Öl (80%)"),
  SLUSH_SNOW("SLUSH_SNOW", 0.60, "Слякоть/снег (60%)", "Slush/Snow (60%)", "Gar/palçyk (60%)"),
  ICE("ICE", 0.40, "Лёд (40%)", "Ice (40%)", "Buz (40%)");

  fun localizedLabel(language: AppLanguage): String = when (language) {
    AppLanguage.RU -> labelRu
    AppLanguage.EN -> labelEn
    AppLanguage.TK -> labelTk
  }

  fun localizedShortLabel(language: AppLanguage): String = when (language) {
    AppLanguage.RU -> when (this) {
      DRY -> "Сухая"
      WET -> "Мокрая"
      SLUSH_SNOW -> "Снег"
      ICE -> "Лёд"
    }
    AppLanguage.EN -> when (this) {
      DRY -> "Dry"
      WET -> "Wet"
      SLUSH_SNOW -> "Snow"
      ICE -> "Ice"
    }
    AppLanguage.TK -> when (this) {
      DRY -> "Gury"
      WET -> "Öl"
      SLUSH_SNOW -> "Gar"
      ICE -> "Buz"
    }
  }

  companion object {
    fun fromId(id: String?): RunwaySurfaceCondition =
      entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: DRY
  }
}

data class WeatherAlertConfig(
  val enabled: Boolean = true,
  val windChangeThresholdKt: Int = 8,
  val visibilityThresholdMeters: Int = 3000,
  val ceilingThresholdMeters: Int = 300,
  val checkIntervalMinutes: Int = 15,
  val tableAlertsEnabled: Boolean = true,
  val tableWindAlertKt: Int = 20,
  val tableVisibilityAlertMeters: Int = 3000,
  val vfrAlertsEnabled: Boolean = true,
  val vfrMinVisibilityMeters: Int = 5000,
  val vfrMinCeilingFeet: Int = 1500,
  val vfrMaxWindKt: Int = 25,
  val vfrMonitorAllFavorites: Boolean = true,
  val vfrMonitoredIcaos: List<String> = emptyList(),
  val crosswindWarningEnabled: Boolean = true,
  val aircraftTypeId: String = AircraftTypePreset.ATR_72.id,
  val customAircraftName: String = "Мой самолёт",
  val maxCrosswindKt: Int = AircraftTypePreset.ATR_72.defaultMaxCrosswindKt,
  val runwaySurfaceConditionId: String = RunwaySurfaceCondition.DRY.id,
  val rvrAlertMeters: Int = 550,
  val minRwyccAlert: Int = 3,
  val snowtamAlertsEnabled: Boolean = true,
  val alertSoundEnabled: Boolean = false,
  val qnhDropThresholdHpa: Int = 3,
  val windShiftThresholdDeg: Int = 45,
  val gustSpreadThresholdKt: Int = 10,
) {
  fun resolvedVfrMonitoredIcaos(favoriteIcaos: List<String>): List<String> {
    val source = if (vfrMonitorAllFavorites) favoriteIcaos else vfrMonitoredIcaos
    return source
      .map { it.trim().uppercase() }
      .filter { it.length == 4 && it.all(Char::isLetter) }
      .distinct()
  }

  fun resolvedAircraftName(): String = resolvedAircraftName(AppLanguage.RU)

  fun resolvedAircraftName(language: AppLanguage): String {
    return if (aircraftTypeId == AircraftTypePreset.CUSTOM.id) {
      val fallback = when (language) {
        AppLanguage.RU -> AircraftTypePreset.CUSTOM.displayName
        AppLanguage.EN -> "Custom Aircraft"
        AppLanguage.TK -> "Öz uçar görnüşim"
      }
      customAircraftName.trim().ifBlank { fallback }
    } else {
      AircraftTypePreset.fromId(aircraftTypeId).localizedDisplayName(language)
    }
  }

  fun resolvedSurfaceCondition(): RunwaySurfaceCondition =
    RunwaySurfaceCondition.fromId(runwaySurfaceConditionId)

  fun effectiveMaxCrosswindKt(): Double =
    (maxCrosswindKt.toDouble() * resolvedSurfaceCondition().factor).coerceAtLeast(1.0)

  fun isCrosswindExceeded(crosswindKt: Double, gustCrosswindKt: Double? = null): Boolean {
    if (!crosswindWarningEnabled) return false
    val limit = effectiveMaxCrosswindKt() + 0.05
    return crosswindKt > limit || (gustCrosswindKt != null && gustCrosswindKt > limit)
  }

  fun resolvedCruiseTasKt(overrideTasKt: Int? = null): Int =
    overrideTasKt?.coerceIn(SavedRoute.MIN_TAS_KT, SavedRoute.MAX_TAS_KT)
      ?: AircraftTypePreset.fromId(aircraftTypeId).defaultCruiseTasKt
}

data class FavoriteWeatherSnapshot(
  val icao: String,
  val observationTimeUtc: String,
  val windSpeedKt: Int,
  val gustKt: Int?,
  val windDirectionDeg: Int?,
  val visibilityMeters: Int?,
  val ceilingMeters: Int?,
  val weatherPhenomena: String,
  val qnhHpa: Int?,
  val rawMetar: String,
  val updatedAtMillis: Long = System.currentTimeMillis(),
)

data class WeatherChangeAlert(
  val id: String,
  val icao: String,
  val airportName: String,
  val severity: WeatherAlertSeverity,
  val title: String,
  val summary: String,
  val reasons: List<String>,
  val observationTimeUtc: String,
  val rawMetar: String,
  val timestampLocal: String,
  val createdAtMillis: Long = System.currentTimeMillis(),
  val isRead: Boolean = false,
)
