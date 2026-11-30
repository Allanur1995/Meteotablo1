package com.example.model

data class RunwayPair(
  val primaryDesignator: String,
  val primaryHeadingDeg: Int,
  val reciprocalDesignator: String,
  val reciprocalHeadingDeg: Int,
)

data class AirportStation(
  val icao: String,
  val name: String,
  val city: String,
  val latitude: Double,
  val longitude: Double,
  val elevationMeters: Int,
  val utcOffsetHours: Int,
  val timezoneLabel: String,
  val runways: List<RunwayPair>,
) {
  fun localizedCity(isEnglish: Boolean): String {
    if (!isEnglish) return city
    return CITY_EN_MAP[city] ?: name.substringBefore(" International").substringBefore(" Airport")
  }

  private companion object {
    val CITY_EN_MAP = mapOf(
      "Мары" to "Mary",
      "Ашхабад" to "Ashgabat",
      "Туркменбаши" to "Turkmenbashi",
      "Дашогуз" to "Dashoguz",
      "Туркменабад" to "Turkmenabat",
      "Балканабат" to "Balkanabat",
      "Керки" to "Kerki",
      "Дубай" to "Dubai",
      "Москва" to "Moscow",
      "Стамбул" to "Istanbul",
      "Ташкент" to "Tashkent",
      "Самарканд" to "Samarkand",
      "Бухара" to "Bukhara",
      "Ургенч" to "Urgench",
      "Алматы" to "Almaty",
      "Астана" to "Astana",
      "Бишкек" to "Bishkek",
      "Душанбе" to "Dushanbe",
      "Баку" to "Baku",
      "Тбилиси" to "Tbilisi",
      "Ереван" to "Yerevan",
      "Москва (ШРМ)" to "Moscow (SVO)",
      "Москва (ВНК)" to "Moscow (VKO)",
      "Санкт-Петербург" to "St. Petersburg",
      "Сочи" to "Sochi",
      "Казань" to "Kazan",
      "Екатеринбург" to "Yekaterinburg",
      "Новосибирск" to "Novosibirsk",
      "Минск" to "Minsk",
      "Абу-Даби" to "Abu Dhabi",
      "Шарджа" to "Sharjah",
      "Доха" to "Doha",
      "Эр-Рияд" to "Riyadh",
      "Джидда" to "Jeddah",
      "Кувейт" to "Kuwait",
      "Маскат" to "Muscat",
      "Тегеран" to "Tehran",
      "Стамбул (SAW)" to "Istanbul (SAW)",
      "Анкара" to "Ankara",
      "Анталья" to "Antalya",
      "Лондон" to "London",
      "Лондон (LGW)" to "London (LGW)",
      "Париж" to "Paris",
      "Франкфурт" to "Frankfurt",
      "Мюнхен" to "Munich",
      "Амстердам" to "Amsterdam",
      "Мадрид" to "Madrid",
      "Рим" to "Rome",
      "Цюрих" to "Zurich",
      "Вена" to "Vienna",
      "Варшава" to "Warsaw",
      "Афины" to "Athens",
      "Дели" to "Delhi",
      "Мумбаи" to "Mumbai",
      "Бангкок" to "Bangkok",
      "Сингапур" to "Singapore",
      "Гонконг" to "Hong Kong",
      "Пекин" to "Beijing",
      "Шанхай" to "Shanghai",
      "Сеул" to "Seoul",
      "Токио" to "Tokyo",
      "Сидней" to "Sydney",
      "Нью-Йорк" to "New York",
      "Лос-Анджелес" to "Los Angeles",
      "Чикаго" to "Chicago",
      "Атланта" to "Atlanta",
      "Даллас" to "Dallas",
      "Торонто" to "Toronto",
    )
  }
}

data class WindData(
  val directionDeg: Int?,
  val isVariable: Boolean,
  val isCalm: Boolean,
  val variableFromDeg: Int? = null,
  val variableToDeg: Int? = null,
  val speedKt: Int,
  val gustKt: Int? = null,
  val speedMps: Double,
  val gustMps: Double? = null,
)

data class RunwayCalculation(
  val designator: String,
  val headingDeg: Int,
  val crosswindMps: Double,
  val headwindMps: Double,
  val crosswindKt: Double,
  val headwindKt: Double,
  val frictionCoeff: Double?,
  val rvrMeters: Int?,
)

data class CloudLayer(
  val cover: String,
  val baseFeet: Int,
  val baseMeters: Int,
  val rawToken: String,
)

data class DecodedWeather(
  val stationIcao: String,
  val observationTimeUtc: String,
  val localObsTime: String,
  val receivedTimeLocal: String,
  val wind: WindData,
  val visibilityMeters: Int?,
  val isCavok: Boolean,
  val rvrPrimaryMeters: Int?,
  val rvrReciprocalMeters: Int?,
  val weatherPhenomena: String,
  val clouds: List<CloudLayer>,
  val ceilingMeters: Int?,
  val ceilingFeet: Int? = null,
  val ceilingCode: String?,
  val temperatureC: Int?,
  val dewPointC: Int?,
  val qnhHpa: Int?,
  val qnhMmHg: Int?,
  val qnhInHg: Double?,
  val qfeHpa: Int?,
  val qfeMmHg: Int?,
  val qfeInHg: Double?,
  val frictionCoeff: Double?,
  val specialConditions: String,
  val rawMetar: String,
  val rawTaf: String,
  val sourceLabel: String,
  val sunriseLocal: String,
  val sunsetLocal: String,
)

enum class WindSpeedUnit(val label: String) {
  KT("kt"),
  MPS("м/с"),
  KPH("км/ч"),
}

enum class PressureUnit(val label: String) {
  HPA("гПа"),
  INHG("дм"),
}

enum class CloudAltitudeUnit(val label: String) {
  METERS("м"),
  FEET("ft"),
}

enum class VisibilityUnit(val label: String) {
  METERS("м"),
  STATUTE_MILES("SM / ft"),
}

enum class UnitSystem(
  val displayName: String,
  val shortTag: String,
  val windUnit: WindSpeedUnit,
  val pressureUnit: PressureUnit,
  val cloudAltitudeUnit: CloudAltitudeUnit,
  val visibilityUnit: VisibilityUnit,
) {
  METRIC(
    displayName = "Метрическая (hPa, м, м/с)",
    shortTag = "METRIC · hPa / м",
    windUnit = WindSpeedUnit.MPS,
    pressureUnit = PressureUnit.HPA,
    cloudAltitudeUnit = CloudAltitudeUnit.METERS,
    visibilityUnit = VisibilityUnit.METERS,
  ),
  IMPERIAL(
    displayName = "Имперская (inHg, ft, kt)",
    shortTag = "IMPERIAL · inHg / ft",
    windUnit = WindSpeedUnit.KT,
    pressureUnit = PressureUnit.INHG,
    cloudAltitudeUnit = CloudAltitudeUnit.FEET,
    visibilityUnit = VisibilityUnit.STATUTE_MILES,
  );

  fun localizedDisplayName(isEnglish: Boolean): String = if (!isEnglish) {
    displayName
  } else when (this) {
    METRIC -> "Metric (hPa, m, m/s)"
    IMPERIAL -> "Imperial (inHg, ft, kt)"
  }
}

enum class CockpitThemeMode(
  val id: String,
  val labelRu: String,
  val labelEn: String,
  val isNight: Boolean,
) {
  DAY("day", "Дневной (Day)", "Day (High Contrast)", isNight = false),
  NIGHT_DARK_BLUE("night_blue", "Тёмно-синий (Dark Blue)", "Night Dark Blue", isNight = true),
  NIGHT_RED("night_red", "Ночной красный (Night Red)", "Night Red", isNight = true);

  companion object {
    fun fromId(id: String?, fallbackNight: Boolean = false): CockpitThemeMode {
      return entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) }
        ?: if (fallbackNight) NIGHT_RED else DAY
    }
  }
}

enum class AppLanguage(
  val code: String,
  val label: String,
) {
  RU("ru", "Русский"),
  EN("en", "English");

  companion object {
    fun fromCode(code: String?): AppLanguage =
      entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: RU
  }
}

data class LogEntry(
  val timestamp: String,
  val level: String,
  val message: String,
)

enum class TafChangeType(
  val code: String,
  val label: String,
) {
  BASE("BASE", "Основной прогноз"),
  FM("FM", "С времени (FM)"),
  BECMG("BECMG", "Переход (BECMG)"),
  TEMPO("TEMPO", "Временно (TEMPO)"),
  PROB("PROB", "Вероятность (PROB)");

  fun localizedLabel(isEnglish: Boolean): String = if (!isEnglish) {
    label
  } else when (this) {
    BASE -> "Base Forecast"
    FM -> "From (FM)"
    BECMG -> "Becoming (BECMG)"
    TEMPO -> "Temporary (TEMPO)"
    PROB -> "Probability (PROB)"
  }
}

data class TafForecastPeriod(
  val type: TafChangeType,
  val badgeLabel: String,
  val validityLabel: String,
  val windSummary: String,
  val visibilitySummary: String,
  val cloudsSummary: String,
  val phenomenaSummary: String,
  val isHazardous: Boolean,
  val rawSegment: String,
  val windSpeedKt: Int? = null,
  val gustKt: Int? = null,
  val visibilityMeters: Int? = null,
  val isWindAlert: Boolean = false,
  val isVisibilityAlert: Boolean = false,
)

data class DecodedTaf(
  val stationIcao: String,
  val issuedUtc: String,
  val validityWindow: String,
  val isCancelled: Boolean,
  val isNil: Boolean,
  val periods: List<TafForecastPeriod>,
  val rawTaf: String,
)

