package com.example.model

data class RunwayPair(
  val primaryDesignator: String,
  val primaryHeadingDeg: Int,
  val reciprocalDesignator: String,
  val reciprocalHeadingDeg: Int,
)

data class RunwayEndOption(
  val pairIndex: Int,
  val isPrimary: Boolean,
  val designator: String,
  val headingDeg: Int,
  val oppositeDesignator: String,
  val oppositeHeadingDeg: Int,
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
  fun allRunwayEnds(): List<RunwayEndOption> = buildList {
    runways.forEachIndexed { idx, pair ->
      add(
        RunwayEndOption(
          pairIndex = idx,
          isPrimary = true,
          designator = pair.primaryDesignator,
          headingDeg = pair.primaryHeadingDeg,
          oppositeDesignator = pair.reciprocalDesignator,
          oppositeHeadingDeg = pair.reciprocalHeadingDeg,
        ),
      )
      add(
        RunwayEndOption(
          pairIndex = idx,
          isPrimary = false,
          designator = pair.reciprocalDesignator,
          headingDeg = pair.reciprocalHeadingDeg,
          oppositeDesignator = pair.primaryDesignator,
          oppositeHeadingDeg = pair.primaryHeadingDeg,
        ),
      )
    }
  }

  fun localizedCity(isEnglish: Boolean): String =
    localizedCity(if (isEnglish) AppLanguage.EN else AppLanguage.RU)

  fun localizedCity(language: AppLanguage): String = when (language) {
    AppLanguage.RU -> city
    AppLanguage.EN -> CITY_EN_MAP[city] ?: name.substringBefore(" International").substringBefore(" Airport")
    AppLanguage.TK -> CITY_TK_MAP[city] ?: CITY_EN_MAP[city] ?: name.substringBefore(" International").substringBefore(" Airport")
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

    val CITY_TK_MAP = mapOf(
      "Мары" to "Mary",
      "Ашхабад" to "Aşgabat",
      "Туркменбаши" to "Türkmenbaşy",
      "Дашогуз" to "Daşoguz",
      "Туркменабад" to "Türkmenabat",
      "Балканабат" to "Balkanabat",
      "Керки" to "Kerki",
      "Дубай" to "Dubaý",
      "Москва" to "Moskwa",
      "Стамбул" to "Stambul",
      "Ташкент" to "Daşkent",
      "Самарканд" to "Samarkand",
      "Бухара" to "Buhara",
      "Ургенч" to "Ürgenç",
      "Алматы" to "Almaty",
      "Астана" to "Astana",
      "Бишкек" to "Bişkek",
      "Душанбе" to "Duşenbe",
      "Баку" to "Baku",
      "Тбилиси" to "Tbilisi",
      "Ереван" to "Ýerewan",
      "Москва (ШРМ)" to "Moskwa (SVO)",
      "Москва (ВНК)" to "Moskwa (VKO)",
      "Санкт-Петербург" to "Sankt-Peterburg",
      "Сочи" to "Soçi",
      "Казань" to "Kazan",
      "Екатеринбург" to "Ýekaterinburg",
      "Новосибирск" to "Nowosibirsk",
      "Минск" to "Minsk",
      "Абу-Даби" to "Abu-Dabi",
      "Шарджа" to "Şarja",
      "Доха" to "Doha",
      "Эр-Рияд" to "Er-Riýad",
      "Джидда" to "Jidda",
      "Кувейт" to "Kuweýt",
      "Маскат" to "Maskat",
      "Тегеран" to "Tähran",
      "Стамбул (SAW)" to "Stambul (SAW)",
      "Анкара" to "Ankara",
      "Анталья" to "Antalýa",
      "Лондон" to "London",
      "Лондон (LGW)" to "London (LGW)",
      "Париж" to "Pariž",
      "Франкфурт" to "Frankfurt",
      "Мюнхен" to "Mýunhen",
      "Амстердам" to "Amsterdam",
      "Мадрид" to "Madrid",
      "Рим" to "Rim",
      "Цюрих" to "Sýurih",
      "Вена" to "Wena",
      "Варшава" to "Warşawa",
      "Афины" to "Afiny",
      "Дели" to "Deli",
      "Мумбаи" to "Mumbaý",
      "Бангкок" to "Bangkok",
      "Сингапур" to "Singapur",
      "Гонконг" to "Gonkong",
      "Пекин" to "Pekin",
      "Шанхай" to "Şanhaý",
      "Сеул" to "Seul",
      "Токио" to "Tokio",
      "Сидней" to "Sidneý",
      "Нью-Йорк" to "Nýu-Ýork",
      "Лос-Анджелес" to "Los-Anjeles",
      "Чикаго" to "Çikago",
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
  KPH("км/ч");

  fun localizedLabel(language: AppLanguage): String = when (language) {
    AppLanguage.RU -> label
    AppLanguage.EN -> when (this) {
      KT -> "kt"
      MPS -> "m/s"
      KPH -> "km/h"
    }
    AppLanguage.TK -> when (this) {
      KT -> "kt"
      MPS -> "m/s"
      KPH -> "km/sag"
    }
  }
}

enum class PressureUnit(val label: String) {
  HPA("гПа"),
  INHG("дм");

  fun localizedLabel(language: AppLanguage): String = when (language) {
    AppLanguage.RU -> label
    AppLanguage.EN -> when (this) {
      HPA -> "hPa"
      INHG -> "inHg"
    }
    AppLanguage.TK -> when (this) {
      HPA -> "gPa"
      INHG -> "inHg"
    }
  }
}

enum class CloudAltitudeUnit(val label: String) {
  METERS("м"),
  FEET("ft");

  fun localizedLabel(language: AppLanguage): String = when (language) {
    AppLanguage.RU -> label
    AppLanguage.EN -> if (this == METERS) "m" else "ft"
    AppLanguage.TK -> if (this == METERS) "m" else "ft"
  }
}

enum class VisibilityUnit(val label: String) {
  METERS("м"),
  STATUTE_MILES("SM / ft");

  fun localizedLabel(language: AppLanguage): String = when (language) {
    AppLanguage.RU -> label
    AppLanguage.EN -> if (this == METERS) "m" else "SM / ft"
    AppLanguage.TK -> if (this == METERS) "m" else "SM / ft"
  }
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

  fun localizedDisplayName(isEnglish: Boolean): String =
    localizedDisplayName(if (isEnglish) AppLanguage.EN else AppLanguage.RU)

  fun localizedDisplayName(language: AppLanguage): String = when (language) {
    AppLanguage.RU -> displayName
    AppLanguage.EN -> when (this) {
      METRIC -> "Metric (hPa, m, m/s)"
      IMPERIAL -> "Imperial (inHg, ft, kt)"
    }
    AppLanguage.TK -> when (this) {
      METRIC -> "Metrik (gPa, m, m/s)"
      IMPERIAL -> "Imperiýa (inHg, ft, kt)"
    }
  }
}

enum class CockpitThemeMode(
  val id: String,
  val labelRu: String,
  val labelEn: String,
  val labelTk: String,
  val isNight: Boolean,
) {
  DAY("day", "Дневной (Day)", "Day (High Contrast)", "Gündizki (Day)", isNight = false),
  NIGHT_DARK_BLUE("night_blue", "Тёмно-синий (Dark Blue)", "Night Dark Blue", "Gijeki Goýy Gök", isNight = true),
  NIGHT_RED("night_red", "Ночной красный (Night Red)", "Night Red", "Gijeki Gyzyl", isNight = true);

  fun localizedLabel(language: AppLanguage): String = when (language) {
    AppLanguage.RU -> labelRu
    AppLanguage.EN -> labelEn
    AppLanguage.TK -> labelTk
  }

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
  EN("en", "English"),
  TK("tk", "Türkmençe");

  fun next(): AppLanguage = when (this) {
    RU -> EN
    EN -> TK
    TK -> RU
  }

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

  fun localizedLabel(isEnglish: Boolean): String =
    localizedLabel(if (isEnglish) AppLanguage.EN else AppLanguage.RU)

  fun localizedLabel(language: AppLanguage): String = when (language) {
    AppLanguage.RU -> label
    AppLanguage.EN -> when (this) {
      BASE -> "Base Forecast"
      FM -> "From (FM)"
      BECMG -> "Becoming (BECMG)"
      TEMPO -> "Temporary (TEMPO)"
      PROB -> "Probability (PROB)"
    }
    AppLanguage.TK -> when (this) {
      BASE -> "Esasy çaklama"
      FM -> "Wagtdan başlap (FM)"
      BECMG -> "Geçiş (BECMG)"
      TEMPO -> "Wagtlaýyn (TEMPO)"
      PROB -> "Ähtimallyk (PROB)"
    }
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

