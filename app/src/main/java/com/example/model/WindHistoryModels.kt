package com.example.model

enum class WindTrendDirection(
  val arrow: String,
  val label: String,
  val labelEn: String,
  val labelTk: String,
) {
  INCREASING("↑", "Усиление", "Increasing", "Güýçlenýär"),
  DECREASING("↓", "Ослабление", "Decreasing", "Gowşaýar"),
  STEADY("→", "Стабильно", "Steady", "Durnukly"),
  INSUFFICIENT("•", "Мало данных", "Insufficient data", "Maglumat az");

  fun localizedLabel(isEnglish: Boolean): String =
    localizedLabel(if (isEnglish) AppLanguage.EN else AppLanguage.RU)

  fun localizedLabel(language: AppLanguage): String = when (language) {
    AppLanguage.RU -> label
    AppLanguage.EN -> labelEn
    AppLanguage.TK -> labelTk
  }
}

data class WindHistoryEntry(
  val observationTimeUtc: String,
  val speedKt: Int,
  val gustKt: Int? = null,
  val directionDeg: Int? = null,
  val rawMetar: String = "",
  val recordedAtMillis: Long = System.currentTimeMillis(),
)

data class WindTrendSummary(
  val icao: String,
  val direction: WindTrendDirection,
  val deltaKt: Int,
  val currentSpeedKt: Int,
  val previousSpeedKt: Int?,
  val minSpeedKt: Int,
  val maxSpeedKt: Int,
  val entries: List<WindHistoryEntry>,
)
