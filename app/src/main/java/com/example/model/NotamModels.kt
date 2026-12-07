package com.example.model

enum class NotamCategory(val code: String) {
  RUNWAY("RWY"),
  TAXIWAY_APRON("TWY"),
  NAVAID_ILS("NAV"),
  LIGHTING("LGT"),
  OBSTACLE_CRANE("OBS"),
  AIRSPACE_TFR("ASP"),
  AERODROME_OPS("AD"),
  OTHER("NTM");

  fun localizedLabel(language: AppLanguage): String = when (language) {
    AppLanguage.RU -> when (this) {
      RUNWAY -> "ВПП"
      TAXIWAY_APRON -> "РД / Перрон"
      NAVAID_ILS -> "РТО / ILS"
      LIGHTING -> "Огни ВПП"
      OBSTACLE_CRANE -> "Препятствия"
      AIRSPACE_TFR -> "Воздуш. простр."
      AERODROME_OPS -> "Аэродром"
      OTHER -> "NOTAM"
    }
    AppLanguage.EN -> when (this) {
      RUNWAY -> "Runway"
      TAXIWAY_APRON -> "TWY / Apron"
      NAVAID_ILS -> "Navaid / ILS"
      LIGHTING -> "Lighting"
      OBSTACLE_CRANE -> "Obstacle"
      AIRSPACE_TFR -> "Airspace"
      AERODROME_OPS -> "Aerodrome"
      OTHER -> "NOTAM"
    }
    AppLanguage.TK -> when (this) {
      RUNWAY -> "UGZ (Zolak)"
      TAXIWAY_APRON -> "Ýol / Perron"
      NAVAID_ILS -> "Nawigasiýa / ILS"
      LIGHTING -> "Çyralar"
      OBSTACLE_CRANE -> "Päsgelçilik"
      AIRSPACE_TFR -> "Howa giňişligi"
      AERODROME_OPS -> "Aerodrom"
      OTHER -> "NOTAM"
    }
  }
}

enum class NotamSeverity {
  CRITICAL,
  HIGH,
  INFO;

  fun localizedLabel(language: AppLanguage): String = when (language) {
    AppLanguage.RU -> when (this) {
      CRITICAL -> "КРИТИЧНО"
      HIGH -> "ВАЖНО"
      INFO -> "ИНФО"
    }
    AppLanguage.EN -> when (this) {
      CRITICAL -> "CRITICAL"
      HIGH -> "IMPORTANT"
      INFO -> "INFO"
    }
    AppLanguage.TK -> when (this) {
      CRITICAL -> "HOWPLY"
      HIGH -> "MÖHÜM"
      INFO -> "MAGLUMAT"
    }
  }
}

data class NotamNotice(
  val id: String,
  val locationIcao: String,
  val qCode: String,
  val category: NotamCategory,
  val severity: NotamSeverity,
  val headline: String,
  val summary: String,
  val rawText: String,
  val validFromUtc: String,
  val validToUtc: String,
  val lowerLimit: String? = null,
  val upperLimit: String? = null,
  val scheduleText: String? = null,
  val affectedRunways: List<String> = emptyList(),
  val isRelevantToSelectedStation: Boolean = true,
  val isImportantHighlight: Boolean = false,
  val sourceLabel: String = "NOTAM",
)
