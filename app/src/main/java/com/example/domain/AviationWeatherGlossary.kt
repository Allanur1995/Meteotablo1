package com.example.domain

import com.example.model.AppLanguage

enum class GlossaryCategory(
  val title: String,
  val titleEn: String,
  val titleTk: String,
) {
  ALL("Все", "All", "Hemmesi"),
  PHENOMENA("Явления и осадки", "Phenomena & Precip", "Hadysalar we ygal"),
  DESCRIPTORS("Интенсивность и дескрипторы", "Intensity & Descriptors", "Güýji we häsiýetlendiriji"),
  CLOUDS("Облачность и ВНГО", "Clouds & Ceiling", "Bulutlylyk we araçäk"),
  VISIBILITY_RVR("Видимость и RVR", "Visibility & RVR", "Görüş we RVR"),
  RUNWAY_STATE("Состояние ВПП и торможение", "Runway State & Braking", "UGZ ýagdaýy we tormoz"),
  TRENDS_CODES("Тренды, TAF и коды", "Trends, TAF & Codes", "Trendler, TAF we kodlar");

  fun localizedTitle(isEnglish: Boolean): String =
    localizedTitle(if (isEnglish) AppLanguage.EN else AppLanguage.RU)

  fun localizedTitle(language: AppLanguage): String = when (language) {
    AppLanguage.RU -> title
    AppLanguage.EN -> titleEn
    AppLanguage.TK -> titleTk
  }
}

data class WeatherAbbreviationEntry(
  val code: String,
  val titleRu: String,
  val category: GlossaryCategory,
  val descriptionRu: String,
  val example: String = "",
  val isHazardous: Boolean = false,
) {
  fun localizedTitle(isEnglish: Boolean): String =
    localizedTitle(if (isEnglish) AppLanguage.EN else AppLanguage.RU)

  fun localizedTitle(language: AppLanguage): String = when (language) {
    AppLanguage.RU -> titleRu
    AppLanguage.EN -> AviationWeatherGlossary.englishMeta[code]?.first ?: titleRu
    AppLanguage.TK -> AviationWeatherGlossary.turkmenMeta[code]?.first
      ?: AviationWeatherGlossary.englishMeta[code]?.first
      ?: titleRu
  }

  fun localizedDescription(isEnglish: Boolean): String =
    localizedDescription(if (isEnglish) AppLanguage.EN else AppLanguage.RU)

  fun localizedDescription(language: AppLanguage): String = when (language) {
    AppLanguage.RU -> descriptionRu
    AppLanguage.EN -> AviationWeatherGlossary.englishMeta[code]?.second ?: descriptionRu
    AppLanguage.TK -> AviationWeatherGlossary.turkmenMeta[code]?.second
      ?: AviationWeatherGlossary.englishMeta[code]?.second
      ?: descriptionRu
  }
}

object AviationWeatherGlossary {

  val entries: List<WeatherAbbreviationEntry> = listOf(
    // Intensity & Descriptors
    WeatherAbbreviationEntry(
      code = "-",
      titleRu = "Слабая интенсивность",
      category = GlossaryCategory.DESCRIPTORS,
      descriptionRu = "Префикс перед кодом явления означает слабые осадки или слабое метеоявление.",
      example = "-RA (слабый дождь), -SN (слабый снег)",
    ),
    WeatherAbbreviationEntry(
      code = "+",
      titleRu = "Сильная интенсивность",
      category = GlossaryCategory.DESCRIPTORS,
      descriptionRu = "Префикс перед кодом явления означает сильные, интенсивные осадки или опасное явление.",
      example = "+TSRA (сильная гроза с дождём), +SHRA (ливень)",
      isHazardous = true,
    ),
    WeatherAbbreviationEntry(
      code = "VC",
      titleRu = "В окрестности аэродрома (Vicinity)",
      category = GlossaryCategory.DESCRIPTORS,
      descriptionRu = "Явление наблюдается в радиусе примерно 8–16 км (5–10 NM) от контрольной точки аэродрома, но не на самой станции.",
      example = "VCSH, VCTS, VCFG",
    ),
    WeatherAbbreviationEntry(
      code = "TS",
      titleRu = "Гроза (Thunderstorm)",
      category = GlossaryCategory.DESCRIPTORS,
      descriptionRu = "Грозовая деятельность с электрическими разрядами; может сочетаться с осадками (TSRA, TSGR) или передаваться без них.",
      example = "TS, TSRA, +TSGR",
      isHazardous = true,
    ),
    WeatherAbbreviationEntry(
      code = "SH",
      titleRu = "Ливневый (Shower)",
      category = GlossaryCategory.DESCRIPTORS,
      descriptionRu = "Осадки конвективного характера с резким началом, окончанием и колебаниями интенсивности.",
      example = "SHRA (ливневый дождь), SHSN (ливневый снег)",
    ),
    WeatherAbbreviationEntry(
      code = "FZ",
      titleRu = "Переохлаждённый / Гололёд (Freezing)",
      category = GlossaryCategory.DESCRIPTORS,
      descriptionRu = "Переохлаждённые капли, замерзающие при соприкосновении с поверхностью, ВПП или конструкцией ВС (опасное обледенение).",
      example = "FZRA, FZDZ, FZFG",
      isHazardous = true,
    ),
    WeatherAbbreviationEntry(
      code = "BL",
      titleRu = "Низовая метель / Подъём ветром (Blowing)",
      category = GlossaryCategory.DESCRIPTORS,
      descriptionRu = "Снег, пыль или песок, поднятые ветром на высоту 2 м (6 ft) и более, снижающие горизонтальную видимость.",
      example = "BLSN, BLDU, BLSA",
      isHazardous = true,
    ),
    WeatherAbbreviationEntry(
      code = "DR",
      titleRu = "Поземок (Low Drifting)",
      category = GlossaryCategory.DESCRIPTORS,
      descriptionRu = "Снег, пыль или песок, переносимые ветром на высоте менее 2 м над поверхностью без существенного ухудшения видимости на уровне глаз.",
      example = "DRSN, DRSA, DRDU",
    ),
    WeatherAbbreviationEntry(
      code = "MI",
      titleRu = "Приземный / Неглубокий (Shallow)",
      category = GlossaryCategory.DESCRIPTORS,
      descriptionRu = "Слой тумана высотой менее 2 м (6 ft) над землёй — обычно указывается как MIFG.",
      example = "MIFG (приземный туман)",
    ),
    WeatherAbbreviationEntry(
      code = "PR",
      titleRu = "Частичный (Partial)",
      category = GlossaryCategory.DESCRIPTORS,
      descriptionRu = "Туман покрывает лишь часть аэродрома, тогда как остальная территория свободна от него.",
      example = "PRFG",
    ),
    WeatherAbbreviationEntry(
      code = "BC",
      titleRu = "Клочьями / Отдельные полосы (Patches)",
      category = GlossaryCategory.DESCRIPTORS,
      descriptionRu = "Отдельные клочья тумана, хаотично расположенные над аэродромом.",
      example = "BCFG",
    ),
    WeatherAbbreviationEntry(
      code = "RE",
      titleRu = "Недавнее явление (Recent)",
      category = GlossaryCategory.DESCRIPTORS,
      descriptionRu = "Явление наблюдалось после предыдущей регулярной сводки, но прекратилось к моменту текущего наблюдения.",
      example = "RERA (недавний дождь), RETS (недавняя гроза)",
    ),

    // Weather Phenomena & Precipitation
    WeatherAbbreviationEntry(
      code = "RA",
      titleRu = "Дождь (Rain)",
      category = GlossaryCategory.PHENOMENA,
      descriptionRu = "Жидкие осадки в виде капель диаметром более 0,5 мм.",
      example = "RA, -RA, +RA, SHRA",
    ),
    WeatherAbbreviationEntry(
      code = "DZ",
      titleRu = "Морось (Drizzle)",
      category = GlossaryCategory.PHENOMENA,
      descriptionRu = "Мелкие однородные жидкие капли (менее 0,5 мм), медленно оседающие в воздухе.",
      example = "DZ, -DZ, FZDZ",
    ),
    WeatherAbbreviationEntry(
      code = "SN",
      titleRu = "Снег (Snow)",
      category = GlossaryCategory.PHENOMENA,
      descriptionRu = "Твёрдые осадки в виде ледяных кристаллов или снежинок.",
      example = "SN, -SN, +SN, BLSN",
    ),
    WeatherAbbreviationEntry(
      code = "RASN / SNRA",
      titleRu = "Дождь со снегом (мокрый снег)",
      category = GlossaryCategory.PHENOMENA,
      descriptionRu = "Смешанные осадки из дождя и снега (первым указывается преобладающий вид).",
      example = "RASN, -SNRA",
    ),
    WeatherAbbreviationEntry(
      code = "GR",
      titleRu = "Град (Hail)",
      category = GlossaryCategory.PHENOMENA,
      descriptionRu = "Твёрдые осадки в виде шариков или кусков льда диаметром 5 мм и более (связаны с мощными Cb).",
      example = "TSGR, +GR",
      isHazardous = true,
    ),
    WeatherAbbreviationEntry(
      code = "GS",
      titleRu = "Мелкий град / Ледяная крупа",
      category = GlossaryCategory.PHENOMENA,
      descriptionRu = "Полупрозрачные или белые ледяные частицы диаметром менее 5 мм.",
      example = "SHGS, GS",
    ),
    WeatherAbbreviationEntry(
      code = "PL",
      titleRu = "Ледяной дождь (Ice Pellets)",
      category = GlossaryCategory.PHENOMENA,
      descriptionRu = "Прозрачные ледяные гранулы диаметром до 5 мм, образующиеся при замерзании капель в холодном приземном слое.",
      example = "PL, -PLRA",
      isHazardous = true,
    ),
    WeatherAbbreviationEntry(
      code = "SG",
      titleRu = "Снежные зёрна (Snow Grains)",
      category = GlossaryCategory.PHENOMENA,
      descriptionRu = "Очень мелкие белые непрозрачные крупинки льда (аналог мороси при отрицательной температуре).",
      example = "SG",
    ),
    WeatherAbbreviationEntry(
      code = "IC",
      titleRu = "Ледяные иглы (Diamond Dust)",
      category = GlossaryCategory.PHENOMENA,
      descriptionRu = "Мельчайшие неразветвлённые ледяные кристаллы при ясном небе и сильном морозе.",
      example = "IC",
    ),
    WeatherAbbreviationEntry(
      code = "FG",
      titleRu = "Туман (Fog)",
      category = GlossaryCategory.PHENOMENA,
      descriptionRu = "Скопление мельчайших капель воды или кристаллов льда у земли при видимости менее 1000 м.",
      example = "FG, FZFG, BCFG",
      isHazardous = true,
    ),
    WeatherAbbreviationEntry(
      code = "BR",
      titleRu = "Дымка (Mist)",
      category = GlossaryCategory.PHENOMENA,
      descriptionRu = "Помутнение воздуха из-за капель влаги при видимости от 1000 м до 5000 м (иногда до 9999 м).",
      example = "BR",
    ),
    WeatherAbbreviationEntry(
      code = "HZ",
      titleRu = "Мгла (Haze)",
      category = GlossaryCategory.PHENOMENA,
      descriptionRu = "Сухое помутнение атмосферы за счёт взвешенных микроскопических частиц пыли, дыма или аэрозоля.",
      example = "HZ",
    ),
    WeatherAbbreviationEntry(
      code = "FU",
      titleRu = "Дым (Smoke)",
      category = GlossaryCategory.PHENOMENA,
      descriptionRu = "Взвесь продуктов горения в воздухе без других примесей.",
      example = "FU",
    ),
    WeatherAbbreviationEntry(
      code = "DU / SA",
      titleRu = "Пыль / Песок в воздухе",
      category = GlossaryCategory.PHENOMENA,
      descriptionRu = "DU (Widespread Dust) — взвешенная в воздухе пыль; SA (Sand) — поднятый ветром песок, снижающий видимость.",
      example = "DU, SA, BLSA",
    ),
    WeatherAbbreviationEntry(
      code = "DS / SS",
      titleRu = "Пыльная / Песчаная буря",
      category = GlossaryCategory.PHENOMENA,
      descriptionRu = "DS (Duststorm) / SS (Sandstorm) — сильный ветер переносит плотные массы пыли или песка с резким падением видимости.",
      example = "DS, +SS",
      isHazardous = true,
    ),
    WeatherAbbreviationEntry(
      code = "SQ",
      titleRu = "Шквал (Squalls)",
      category = GlossaryCategory.PHENOMENA,
      descriptionRu = "Внезапное резкое усиление ветра не менее чем на 16 kt до скорости 22 kt и более продолжительностью от 1 минуты.",
      example = "SQ, +TSRASQ",
      isHazardous = true,
    ),
    WeatherAbbreviationEntry(
      code = "FC",
      titleRu = "Смерч / Воронкообразное облако",
      category = GlossaryCategory.PHENOMENA,
      descriptionRu = "Вихревая воронка (торнадо/смерч) под грозовым облаком; +FC означает смерч, достигший земли или воды.",
      example = "FC, +FC",
      isHazardous = true,
    ),
    WeatherAbbreviationEntry(
      code = "VA",
      titleRu = "Вулканический пепел (Volcanic Ash)",
      category = GlossaryCategory.PHENOMENA,
      descriptionRu = "Выброс вулканического пепла в атмосфере — крайне опасен для газотурбинных двигателей и остекления ВС.",
      example = "VA",
      isHazardous = true,
    ),
    WeatherAbbreviationEntry(
      code = "PO",
      titleRu = "Пыльные / песчаные вихри",
      category = GlossaryCategory.PHENOMENA,
      descriptionRu = "Хорошо развитые локальные пыльные или песчаные вихри (Dust/Sand Whirls) в сухую жаркую погоду.",
      example = "PO",
    ),
    WeatherAbbreviationEntry(
      code = "NSW",
      titleRu = "Нет особых явлений (No Significant Weather)",
      category = GlossaryCategory.PHENOMENA,
      descriptionRu = "Означает прекращение ранее наблюдавшихся или прогнозировавшихся осадков и явлений погоды (в TREND / TAF).",
      example = "BECMG 1214 NSW",
    ),

    // Clouds & Ceiling
    WeatherAbbreviationEntry(
      code = "FEW",
      titleRu = "Малооблачно (1–2 октанта)",
      category = GlossaryCategory.CLOUDS,
      descriptionRu = "Незначительная облачность, закрывающая от 1/8 до 2/8 небесной сферы. Высота указывается в сотнях футов (напр., FEW030 = 3000 ft ≈ 900 м).",
      example = "FEW033",
    ),
    WeatherAbbreviationEntry(
      code = "SCT",
      titleRu = "Рассеянная облачность (3–4 октанта)",
      category = GlossaryCategory.CLOUDS,
      descriptionRu = "Рассеянная облачность (3/8–4/8 неба). Не образует ВНГО (Ceiling).",
      example = "SCT025",
    ),
    WeatherAbbreviationEntry(
      code = "BKN",
      titleRu = "Разорванная / Значительная (5–7 октантов)",
      category = GlossaryCategory.CLOUDS,
      descriptionRu = "Значительная облачность (5/8–7/8). Нижний слой BKN определяет высоту нижней границы облаков (ВНГО / Ceiling).",
      example = "BKN012",
      isHazardous = false,
    ),
    WeatherAbbreviationEntry(
      code = "OVC",
      titleRu = "Сплошная облачность (8 октантов)",
      category = GlossaryCategory.CLOUDS,
      descriptionRu = "Сплошной покров (8/8 неба). Также определяет высоту нижней границы облаков (ВНГО / Ceiling).",
      example = "OVC006",
    ),
    WeatherAbbreviationEntry(
      code = "VV",
      titleRu = "Вертикальная видимость (Vertical Visibility)",
      category = GlossaryCategory.CLOUDS,
      descriptionRu = "Передаётся при тумане, сильном снеге или дыму, когда небо полностью скрыто (ВНГО = вертикальная видимость, VV/// — не измерена).",
      example = "VV002, VV///",
      isHazardous = true,
    ),
    WeatherAbbreviationEntry(
      code = "CB / TCU",
      titleRu = "Кучево-дождевые / Мощно-кучевые облака",
      category = GlossaryCategory.CLOUDS,
      descriptionRu = "CB (Cumulonimbus) — грозовые облака (турбулентность, сдвиг ветра, град, молнии); TCU (Towering Cumulus) — мощно-кучевые.",
      example = "SCT025CB, FEW030TCU",
      isHazardous = true,
    ),
    WeatherAbbreviationEntry(
      code = "NSC / SKC / CLR / NCD",
      titleRu = "Нет значимой облачности / Ясно",
      category = GlossaryCategory.CLOUDS,
      descriptionRu = "NSC — нет облаков ниже 1500 м (5000 ft) и нет CB/TCU; SKC/CLR — небо ясное; NCD — автостанция не обнаружила облаков.",
      example = "9999 NSC",
    ),

    // Visibility & RVR
    WeatherAbbreviationEntry(
      code = "CAVOK",
      titleRu = "Условия хорошие (Ceiling & Visibility OK)",
      category = GlossaryCategory.VISIBILITY_RVR,
      descriptionRu = "Заменяет видимость, явления и облака, когда: видимость ≥ 10 км, нет облаков ниже 1500 м (5000 ft), нет CB/TCU и нет значимых явлений погоды.",
      example = "UTAA 260900Z 11008KT CAVOK 22/06 Q1018",
    ),
    WeatherAbbreviationEntry(
      code = "9999 / SM",
      titleRu = "Преобладающая видимость (MOR)",
      category = GlossaryCategory.VISIBILITY_RVR,
      descriptionRu = "4 цифры в метрах (9999 = 10 км и более; 0800 = 800 м) или статутные мили (10SM, 1/2SM — в США/Канаде).",
      example = "9999, 1200, 3SM",
    ),
    WeatherAbbreviationEntry(
      code = "Rxx/xxxx",
      titleRu = "Дальность видимости на ВПП (RVR)",
      category = GlossaryCategory.VISIBILITY_RVR,
      descriptionRu = "R12L/0550U — видимость на ВПП 12L = 550 м. Префикс M = меньше минимума, P = больше максимума; суффикс U (растёт), D (падает), N (без изменений).",
      example = "R12L/0550U, R30R/P2000N",
    ),
    WeatherAbbreviationEntry(
      code = "Rxx/CLRDxx",
      titleRu = "ВПП очищена и коэффициент сцепления",
      category = GlossaryCategory.RUNWAY_STATE,
      descriptionRu = "CLRD означает, что загрязнение удалено (ВПП очищена/сухая). Последние 2 цифры — КСц (70 = 0.70, 95 = хорошее, // = не измерялось).",
      example = "R16R/CLRD70, R88/CLRD//",
    ),
    WeatherAbbreviationEntry(
      code = "Rxx/ErCrDrDrBrBr",
      titleRu = "Полный код состояния ВПП (MOTNE)",
      category = GlossaryCategory.RUNWAY_STATE,
      descriptionRu = "8 символов после дроби: тип отложения (Er), площадь покрытия (Cr), толщина слоя (DrDr) и коэффициент сцепления / торможение (BrBr). R88 — все ВПП, R99 — повтор.",
      example = "R12L/290242, R30R/651092",
    ),
    WeatherAbbreviationEntry(
      code = "Er (0–9)",
      titleRu = "Тип отложения на покрытии ВПП",
      category = GlossaryCategory.RUNWAY_STATE,
      descriptionRu = "0 — сухо, 1 — влажно, 2 — мокро/лужи, 3 — иней, 4 — сухой снег, 5 — мокрый снег, 6 — слякоть, 7 — лёд, 8 — укатанный снег, 9 — замёрзшие колеи.",
      example = "R12L/790522 (лёд, 51–100%, 5 мм, КСц 0.22)",
      isHazardous = true,
    ),
    WeatherAbbreviationEntry(
      code = "Cr (1 / 2 / 5 / 9)",
      titleRu = "Площадь загрязнения ВПП (%)",
      category = GlossaryCategory.RUNWAY_STATE,
      descriptionRu = "1 — ≤10% площади ВПП, 2 — 11–25%, 5 — 26–50%, 9 — 51–100% площади. Символ «/» означает, что площадь не сообщается.",
      example = "R12L/550335 (5 = 26–50% полосы)",
    ),
    WeatherAbbreviationEntry(
      code = "DrDr (00–99)",
      titleRu = "Толщина слоя загрязнения на ВПП",
      category = GlossaryCategory.RUNWAY_STATE,
      descriptionRu = "00 — менее 1 мм, 01–90 — толщина в мм, 92 = 10 см, 93 = 15 см, 94 = 20 см, 95 = 25 см, 96 = 30 см, 97 = 35 см, 98 = ≥40 см, 99 — ВПП не работает.",
      example = "R12L/691030 (слякоть 10 мм)",
    ),
    WeatherAbbreviationEntry(
      code = "μ 0.10–0.90",
      titleRu = "Коэффициент сцепления (КСц / Friction)",
      category = GlossaryCategory.RUNWAY_STATE,
      descriptionRu = "Измеренное значение КСц: ≥0.40 — хорошее, 0.36–0.39 — от среднего к хорошему, 0.30–0.35 — среднее, 0.26–0.29 — от плохого к среднему, ≤0.25 — плохое.",
      example = "R12L/290242 (42 = 0.42, хорошее)",
    ),
    WeatherAbbreviationEntry(
      code = "91–95 / 99",
      titleRu = "Коды эффективности торможения (Braking Action)",
      category = GlossaryCategory.RUNWAY_STATE,
      descriptionRu = "Расчётное торможение: 95 — хорошее (≥0.40), 94 — выше среднего (0.36–0.39), 93 — среднее (0.30–0.35), 92 — ниже среднего (0.26–0.29), 91 — плохое (≤0.25), 99 — недостоверно.",
      example = "R30R/790291 (плохое торможение)",
      isHazardous = true,
    ),
    WeatherAbbreviationEntry(
      code = "RWYCC (6 → 0)",
      titleRu = "Коды состояния ВПП ICAO GRF / RCR",
      category = GlossaryCategory.RUNWAY_STATE,
      descriptionRu = "Передаются по третям ВПП (начало/середина/конец): 6 — сухо, 5 — хорошее, 4 — выше среднего, 3 — среднее, 2 — ниже среднего, 1 — плохое, 0 — хуже плохого.",
      example = "5/5/3, 3/2/1",
    ),
    WeatherAbbreviationEntry(
      code = "SNOCLO",
      titleRu = "Аэродром закрыт из-за снега",
      category = GlossaryCategory.RUNWAY_STATE,
      descriptionRu = "Полное закрытие аэродрома для приёма и выпуска ВС вследствие снежных заносов, слякоти или интенсивной очистки ВПП.",
      example = "METAR UTTT 120500Z ... SNOCLO",
      isHazardous = true,
    ),

    // Trends, Forecast & Station Codes
    WeatherAbbreviationEntry(
      code = "METAR / SPECI",
      titleRu = "Регулярная / Специальная сводка",
      category = GlossaryCategory.TRENDS_CODES,
      descriptionRu = "METAR — регулярное наблюдение (каждые 30 или 60 мин); SPECI — внеочередная сводка при резком ухудшении или улучшении погоды.",
      example = "METAR UTAM 261000Z ...",
    ),
    WeatherAbbreviationEntry(
      code = "TAF / AMD / COR",
      titleRu = "Прогноз TAF и поправки",
      category = GlossaryCategory.TRENDS_CODES,
      descriptionRu = "TAF — прогноз по аэродрому; AMD — скорректированный (уточнённый) выпуск; COR — исправление ошибки; CNL — прогноз отменён; NIL — данных нет.",
      example = "TAF AMD UTAA 261100Z 2612/2712 ...",
    ),
    WeatherAbbreviationEntry(
      code = "NOSIG",
      titleRu = "Без существенных изменений (TREND)",
      category = GlossaryCategory.TRENDS_CODES,
      descriptionRu = "В ближайшие 2 часа после времени наблюдения существенных изменений ветра, видимости, явлений и облачности не ожидается.",
      example = "Q1020 NOSIG",
    ),
    WeatherAbbreviationEntry(
      code = "BECMG / FM",
      titleRu = "Устойчивое изменение (BECMG / From)",
      category = GlossaryCategory.TRENDS_CODES,
      descriptionRu = "BECMG — постепенный переход к новым устойчивым метеоусловиям; FM (From) — быстрое устойчивое изменение начиная с точного времени UTC.",
      example = "BECMG 1416 28015KT, FM261800",
    ),
    WeatherAbbreviationEntry(
      code = "TEMPO / PROB30 / PROB40",
      titleRu = "Временные колебания и вероятность",
      category = GlossaryCategory.TRENDS_CODES,
      descriptionRu = "TEMPO — временные колебания длительностью менее 1 ч; PROB30 / PROB40 — 30% или 40% вероятность указанных условий (часто перед TEMPO).",
      example = "PROB30 TEMPO 1620 2000 TSRA",
    ),
    WeatherAbbreviationEntry(
      code = "AT / TL",
      titleRu = "Временные границы тренда (At / Until)",
      category = GlossaryCategory.TRENDS_CODES,
      descriptionRu = "В разделе TREND: AT — ровно в указанное время UTC; FM — начиная с; TL — до указанного времени UTC.",
      example = "BECMG FM1030 TL1130 3000 BR",
    ),
    WeatherAbbreviationEntry(
      code = "VRB / G",
      titleRu = "Переменный ветер / Порывы (Gusts)",
      category = GlossaryCategory.TRENDS_CODES,
      descriptionRu = "VRB — направление ветра переменное; G — максимальные порывы ветра (напр., 27014G25KT = 270°, 14 kt, порывы 25 kt); 240V310 — переменный сектор.",
      example = "VRB04KT, 27014G25KT 240V310",
    ),
    WeatherAbbreviationEntry(
      code = "KT / MPS",
      titleRu = "Единицы ветра (Узлы / м/с)",
      category = GlossaryCategory.TRENDS_CODES,
      descriptionRu = "KT — узлы (1 kt ≈ 0.514 м/с ≈ 1.852 км/ч); MPS — метры в секунду (часто в сводках РФ и СНГ).",
      example = "09008MPS, 27015KT",
    ),
    WeatherAbbreviationEntry(
      code = "WS / WS ALL RWY",
      titleRu = "Сдвиг ветра (Wind Shear)",
      category = GlossaryCategory.TRENDS_CODES,
      descriptionRu = "Предупреждение о резком изменении направления/скорости ветра в нижнем слое на глиссаде или при взлёте.",
      example = "WS R12L, WS ALL RWY",
      isHazardous = true,
    ),
    WeatherAbbreviationEntry(
      code = "QNH / A / QFE",
      titleRu = "Барометрическое давление",
      category = GlossaryCategory.TRENDS_CODES,
      descriptionRu = "Q1013 — QNH в гПа (hPa); A2992 — альтиметр в сотых дюйма рт. ст. (29.92 inHg); QFE (в RMK) — давление на уровне порога ВПП.",
      example = "Q1018, A3006, RMK QFE744",
    ),
    WeatherAbbreviationEntry(
      code = "AUTO / RMK",
      titleRu = "Автостанция и ремарки",
      category = GlossaryCategory.TRENDS_CODES,
      descriptionRu = "AUTO — сводка сформирована автоматически без наблюдателя; RMK — национальные и локальные замечания после основной части сводки.",
      example = "METAR UTAA 260900Z AUTO ... RMK QBB090",
    ),
  )

  val englishMeta: Map<String, Pair<String, String>> = mapOf(
    "-" to ("Light Intensity" to "Prefix before a weather code indicating light precipitation or weak weather phenomenon."),
    "+" to ("Heavy Intensity" to "Prefix before a weather code indicating heavy, intense precipitation or severe hazard."),
    "VC" to ("Vicinity of Aerodrome" to "Phenomenon observed within ~8–16 km (5–10 NM) of the aerodrome reference point, not at the station."),
    "TS" to ("Thunderstorm" to "Thunderstorm activity with electrical discharges; may combine with precipitation (TSRA, TSGR) or be reported alone."),
    "SH" to ("Showers" to "Convective precipitation with sudden onset, termination, and intensity fluctuations."),
    "FZ" to ("Freezing / Supercooled" to "Supercooled droplets freezing on contact with ground, runway, or airframe (severe icing hazard)."),
    "BL" to ("Blowing" to "Snow, dust, or sand raised by wind to 2 m (6 ft) or higher, reducing horizontal visibility."),
    "DR" to ("Low Drifting" to "Snow, dust, or sand carried by wind below 2 m above ground without significant eye-level visibility loss."),
    "MI" to ("Shallow" to "Fog layer less than 2 m (6 ft) above ground — typically reported as MIFG."),
    "PR" to ("Partial" to "Fog covering part of the aerodrome while the rest remains clear."),
    "BC" to ("Patches" to "Isolated patches of fog irregularly distributed across the aerodrome."),
    "RE" to ("Recent Weather" to "Phenomenon observed since the previous routine report but ended before observation time."),
    "RA" to ("Rain" to "Liquid precipitation in droplets larger than 0.5 mm in diameter."),
    "DZ" to ("Drizzle" to "Fine uniform liquid droplets (< 0.5 mm) slowly settling through air."),
    "SN" to ("Snow" to "Solid precipitation of ice crystals or snowflakes."),
    "RASN / SNRA" to ("Rain and Snow Mixed" to "Mixed precipitation of rain and snow (predominant type listed first)."),
    "GR" to ("Hail" to "Solid precipitation of ice balls or stones ≥ 5 mm in diameter associated with convective Cb clouds."),
    "GS" to ("Small Hail / Snow Pellets" to "Translucent or white ice particles less than 5 mm in diameter."),
    "PL" to ("Ice Pellets" to "Transparent ice pellets up to 5 mm formed when raindrops freeze in a cold surface layer."),
    "SG" to ("Snow Grains" to "Very small white opaque ice grains (frozen drizzle equivalent at sub-zero temperatures)."),
    "IC" to ("Ice Crystals (Diamond Dust)" to "Tiny unbranched ice crystals in clear sky during extreme cold."),
    "FG" to ("Fog" to "Suspended microscopic water droplets or ice crystals near ground reducing visibility below 1000 m."),
    "BR" to ("Mist" to "Atmospheric obscurity from water droplets with visibility 1000 m to 5000 m."),
    "HZ" to ("Haze" to "Dry atmospheric turbidity caused by suspended dust, smoke, or aerosol particles."),
    "FU" to ("Smoke" to "Suspended combustion products in air without other contaminants."),
    "DU / SA" to ("Widespread Dust / Sand" to "DU — dust in suspension; SA — sand raised by wind reducing visibility."),
    "DS / SS" to ("Duststorm / Sandstorm" to "DS / SS — strong winds carrying dense dust or sand causing sharp visibility drop."),
    "SQ" to ("Squalls" to "Sudden sharp wind speed increase of at least 16 kt reaching 22 kt or more for at least 1 minute."),
    "FC" to ("Funnel Cloud / Tornado" to "Rotating vortex funnel under a thunderstorm cloud; +FC indicates touchdown tornado/waterspout."),
    "VA" to ("Volcanic Ash" to "Volcanic ash plume in atmosphere — extreme hazard to turbine engines and windshields."),
    "PO" to ("Dust / Sand Whirls" to "Well-developed local dust or sand whirls in dry hot weather."),
    "NSW" to ("No Significant Weather" to "Indicates cessation of previously reported or forecast weather phenomena (TREND / TAF)."),
    "FEW" to ("Few Clouds (1–2 oktas)" to "Minor cloud cover of 1/8 to 2/8 sky. Height is in hundreds of feet (e.g., FEW030 = 3000 ft)."),
    "SCT" to ("Scattered Clouds (3–4 oktas)" to "Scattered cloud layer (3/8–4/8 sky). Does not constitute a ceiling."),
    "BKN" to ("Broken Clouds (5–7 oktas)" to "Significant cloud cover (5/8–7/8). Lowest BKN layer defines the ceiling."),
    "OVC" to ("Overcast (8 oktas)" to "Full cloud cover (8/8 sky). Also defines the cloud ceiling."),
    "VV" to ("Vertical Visibility" to "Reported when sky is obscured by fog, heavy snow, or smoke (VV/// = unmeasured)."),
    "CB / TCU" to ("Cumulonimbus / Towering Cumulus" to "CB — thunderstorm clouds (turbulence, wind shear, hail, lightning); TCU — towering cumulus."),
    "NSC / SKC / CLR / NCD" to ("No Significant Cloud / Clear" to "NSC — no clouds below 5000 ft and no CB/TCU; SKC/CLR — sky clear; NCD — automated sensor detects no cloud."),
    "CAVOK" to ("Ceiling And Visibility OK" to "Replaces visibility, weather, and clouds when visibility ≥ 10 km, no cloud below 5000 ft, no CB/TCU, and no significant weather."),
    "9999 / SM" to ("Prevailing Visibility (MOR)" to "4 digits in meters (9999 = 10 km or more; 0800 = 800 m) or statute miles (10SM, 1/2SM)."),
    "Rxx/xxxx" to ("Runway Visual Range (RVR)" to "R12L/0550U — RVR on RWY 12L = 550 m. M = below min, P = above max; U (up), D (down), N (no change)."),
    "Rxx/CLRDxx" to ("Runway Cleared & Friction Code" to "CLRD means contamination cleared/dry. Last 2 digits give friction coeff. (70 = 0.70, 95 = good, // = not measured)."),
    "Rxx/ErCrDrDrBrBr" to ("Full Runway State Group (MOTNE)" to "Deposit type (Er), coverage extent (Cr), depth (DrDr), and friction/braking action (BrBr). R88 = all runways, R99 = repeat."),
    "Er (0–9)" to ("Runway Deposit Type Digits" to "0 dry, 1 damp, 2 wet/patches, 3 rime/frost, 4 dry snow, 5 wet snow, 6 slush, 7 ice, 8 compacted snow, 9 frozen ruts."),
    "Cr (1 / 2 / 5 / 9)" to ("Runway Contamination Extent (%)" to "1 = ≤10%, 2 = 11–25%, 5 = 26–50%, 9 = 51–100% of runway surface covered; '/' = not reported."),
    "DrDr (00–99)" to ("Runway Deposit Depth" to "00 <1 mm, 01–90 mm, 92=10 cm, 93=15 cm, 94=20 cm, 95=25 cm, 96=30 cm, 97=35 cm, 98=≥40 cm, 99=RWY closed."),
    "μ 0.10–0.90" to ("Friction Coefficient (μ)" to "Measured friction: ≥0.40 good, 0.36–0.39 med-good, 0.30–0.35 medium, 0.26–0.29 med-poor, ≤0.25 poor."),
    "91–95 / 99" to ("Braking Action Codes" to "Estimated braking: 95 good, 94 med-good, 93 medium, 92 med-poor, 91 poor, 99 unreliable measurement."),
    "RWYCC (6 → 0)" to ("ICAO GRF Runway Condition Code" to "Reported per runway third (TDZ/MID/END): 6 dry, 5 good, 4 good-med, 3 medium, 2 med-poor, 1 poor, 0 less than poor."),
    "SNOCLO" to ("Aerodrome Closed Due to Snow" to "Aerodrome closed to takeoffs and landings due to heavy snow contamination or clearing."),
    "METAR / SPECI" to ("Routine / Special Report" to "METAR — routine aerodrome weather report (30/60 min); SPECI — special report on rapid change."),
    "TAF / AMD / COR" to ("Terminal Aerodrome Forecast" to "TAF — aerodrome forecast; AMD — amended; COR — corrected; CNL — cancelled; NIL — missing."),
    "NOSIG" to ("No Significant Change" to "No significant change in wind, visibility, weather, or cloud is expected within next 2 hours."),
    "BECMG / FM" to ("Becoming / From" to "BECMG — gradual transition to new steady conditions; FM — rapid permanent change from exact UTC time."),
    "TEMPO / PROB30 / PROB40" to ("Temporary / Probability" to "TEMPO — temporary fluctuations < 1 hr; PROB30/40 — 30% or 40% probability of stated conditions."),
    "AT / TL" to ("Trend Time Boundaries (At / Until)" to "In TREND section: AT — at exact UTC time; FM — from; TL — until UTC time."),
    "VRB / G" to ("Variable Wind / Gusts" to "VRB — variable wind direction; G — peak gust speed (e.g., 27014G25KT); 240V310 — variable sector."),
    "KT / MPS" to ("Wind Speed Units (Knots / m/s)" to "KT — knots (1 kt ≈ 0.514 m/s); MPS — meters per second (common in CIS/RU reports)."),
    "WS / WS ALL RWY" to ("Low-Level Wind Shear" to "Warning of sharp wind speed/direction change on approach glidepath or takeoff path."),
    "QNH / A / QFE" to ("Altimeter Pressure Settings" to "Q1013 — QNH in hPa; A2992 — altimeter in 0.01 inHg (29.92 inHg); QFE (RMK) — field elevation pressure."),
    "AUTO / RMK" to ("Automated Station & Remarks" to "AUTO — automated report without human observer; RMK — national/local remarks section."),
  )

  val turkmenMeta: Map<String, Pair<String, String>> = mapOf(
    "-" to ("Gowşak derejeli" to "Hadysa kodunyň öňündäki belgi gowşak ygal ýa-da gowşak howa hadysasyny aňladýar."),
    "+" to ("Güýçli derejeli" to "Hadysa kodunyň öňündäki belgi güýçli ygal ýa-da howply howa hadysasyny aňladýar."),
    "VC" to ("Aerodromyň töwereginde (Vicinity)" to "Hadysa aerodromyň gözegçilik nokadyndan ~8–16 km (5–10 NM) töwerekde synlanýar, stansiýanyň özünde däl."),
    "TS" to ("Ýyldyrymly ýagyş (Thunderstorm)" to "Elektrik razrýadlary bilen ýyldyrym işjeňligi; ygal bilen bilelikde (TSRA, TSGR) ýa-da ýeke berlip bilner."),
    "SH" to ("Çabga (Shower)" to "Duýdansyz başlanýan, gutarýan we güýji üýtgeýän konwektiw ygal."),
    "FZ" to ("Doňýan / Buzlama (Freezing)" to "Ýere, uçuş zolagyna ýa-da uçar gurluşyna degen badyna doňýan sowuk damjalar (howply buzlama)."),
    "BL" to ("Syryndy / Şemal götermegi (Blowing)" to "Şemal tarapyndan 2 m (6 ft) we ýokary galdyrylyp, görüşi peseldýän gar, tozan ýa-da çäge."),
    "DR" to ("Pes syryndy (Low Drifting)" to "Göz derejesinde görüşi düýpli peseltmän, 2 m-den pes belentlikde şemal bilen göçürilýän gar, tozan ýa-da çäge."),
    "MI" to ("Ýerýüzleý / Ýuka (Shallow)" to "Ýerden 2 m-den (6 ft) pes galyňlykdaky duman gatlagy — köplenç MIFG görnüşinde berilýär."),
    "PR" to ("Bölekleýin (Partial)" to "Duman aerodromyň diňe bir bölegini örtýär, galan ýeri açyk."),
    "BC" to ("Üzlem-üzlem / Bölekler (Patches)" to "Aerodromyň üstünde dagynyk ýerleşen aýratyn duman bölekleri."),
    "RE" to ("Ýaňy-ýakynda bolan hadysa (Recent)" to "Öňki yzygiderli maglumatdan soň synlanan, ýöne häzirki gözegçilik wagtyna çenli tamamlanan hadysa."),
    "RA" to ("Ýagyş (Rain)" to "Diametri 0,5 mm-den uly bolan suwuk damjalar görnüşindäki ygal."),
    "DZ" to ("Çisňi (Drizzle)" to "Howada haýal aşak düşýän örän ownuk suwuk damjalar (< 0,5 mm)."),
    "SN" to ("Gar (Snow)" to "Buz kristallary ýa-da gar tozgajyklary görnüşindäki gaty ygal."),
    "RASN / SNRA" to ("Garyşyk garly ýagyş" to "Ýagyş we garyň garyşyk ygaly (ilki agdyklyk edýäni görkezilýär)."),
    "GR" to ("Doly (Hail)" to "Diametri 5 mm we ondan uly buz bölekleri görnüşindäki gaty ygal (güýçli Cb bulutlary bilen bagly)."),
    "GS" to ("Ownuk doly / Gar dänejikleri" to "Diametri 5 mm-den kiçi ýarym dury ýa-da ak buz bölejikleri."),
    "PL" to ("Buz ýagşy (Ice Pellets)" to "Ýagyş damjalarynyň sowuk gatlakda doňmagy netijesinde emele gelýän 5 mm-e çenli dury buz däneleri."),
    "SG" to ("Gar dänejikleri (Snow Grains)" to "Aşa sowuk howada düşýän örän kiçi ak buz dänejikleri."),
    "IC" to ("Buz iňňeleri (Diamond Dust)" to "Güýçli aýazda açyk asmanda synlanýan ownuk buz kristallary."),
    "FG" to ("Duman (Fog)" to "Ýerüsti gatlakda görüşi 1000 m-den aşak düşürýän ownuk suw damjalary ýa-da buz kristallary."),
    "BR" to ("Ýeňil duman (Mist)" to "Görüşi 1000 m-den 5000 m-e çenli çäklendirýän çygly howa bulanmagy."),
    "HZ" to ("Gury duman / Tozan (Haze)" to "Howada asyly duran tozan ýa-da tüsse bölejikleri sebäpli gury bulanma."),
    "FU" to ("Tüsse (Smoke)" to "Başga garyndysyz howadaky ýangyç önümleriniň tüssesi."),
    "DU / SA" to ("Tozan / Çäge" to "DU — howada ýaýran tozan; SA — şemal bilen galdyrylyp görüşi peseldýän çäge."),
    "DS / SS" to ("Tozan / Çäge harasady" to "DS / SS — güýçli şemalyň dykyz tozan ýa-da çäge göterip görüşi birden peseltmegi."),
    "SQ" to ("Tupanly şemal (Squalls)" to "Şemalyň tizliginiň azyndan 1 minut dowamynda birden 16 kt ýokarlanyp 22 kt we ondan geçmegi."),
    "FC" to ("Tüweleý sütüni / Tornado" to "Ýyldyrym buludynyň aşagyndaky aýlanýan howa sütüni; +FC ýere ýeten tornadony aňladýar."),
    "VA" to ("Wulkan küli (Volcanic Ash)" to "Atmosferadaky wulkan küli — turbina hereketlendirijileri we aýnalar üçin örän howply."),
    "PO" to ("Tozan / çäge tüweleýleri" to "Gury yssy howada emele gelýän ýerli tozan ýa-da çäge burulganlary."),
    "NSW" to ("Möhim hadysa ýok (No Significant Weather)" to "Öň synlanan ýa-da çaklanylan howa hadysalarynyň bes edilmegini aňladýar (TREND / TAF)."),
    "FEW" to ("Az bulutly (1–2 oktant)" to "Asmanyň 1/8–2/8 bölegini örtýän az bulutlylyk. Beýikligi ýüzlerçe futda berilýär (mys. FEW030 = 3000 ft)."),
    "SCT" to ("Dagynyk bulutlylyk (3–4 oktant)" to "Dagynyk bulut gatlagy (3/8–4/8 asman). Aşaky bulut araçägini (Ceiling) emele getirmeýär."),
    "BKN" to ("Üzlem-üzlem / Ep-esli (5–7 oktant)" to "Ep-esli bulutlylyk (5/8–7/8). Iň pes BKN gatlagy bulutlaryň aşaky araçägini (Ceiling) kesgitleýär."),
    "OVC" to ("Bütinleý bulutly (8 oktant)" to "Doly bulut örtügi (8/8 asman). Bulutlaryň aşaky araçägini kesgitleýär."),
    "VV" to ("Wertikal görüş (Vertical Visibility)" to "Duman, güýçli gar ýa-da tüsse sebäpli asman doly görünmeýärkä berilýär (VV/// — ölçenmedi)."),
    "CB / TCU" to ("Ýyldyrym / Güýçli topbak bulutlar" to "CB — ýyldyrym bulutlary (turbulentlik, şemal süýşmesi, doly, ýyldyrym); TCU — güýçli topbak bulutlar."),
    "NSC / SKC / CLR / NCD" to ("Möhim bulut ýok / Açyk" to "NSC — 1500 m (5000 ft) aşakda bulut we CB/TCU ýok; SKC/CLR — asman açyk; NCD — awtomat sensor bulut tapmady."),
    "CAVOK" to ("Şertler gowy (Ceiling & Visibility OK)" to "Görüş ≥ 10 km, 1500 m-den pes bulut ýok, CB/TCU we howply hadysa ýok bolanda görüşi we bulutlary çalşyrýar."),
    "9999 / SM" to ("Agdyklyk edýän görüş (MOR)" to "Metrlerde 4 san (9999 = 10 km we ýokary; 0800 = 800 m) ýa-da statut miller (10SM, 1/2SM)."),
    "Rxx/xxxx" to ("UGZ görüş aralygy (RVR)" to "R12L/0550U — 12L zolagynda görüş = 550 m. M = minimumdan az, P = maksimumdan köp; U (ösýär), D (peselýär), N (üýtgewsiz)."),
    "Rxx/CLRDxx" to ("UGZ arassalandy we tormoz koeff." to "CLRD — zolak arassalandy/gury. Soňky 2 san — sürtülme koeffisiyenti (70 = 0.70, 95 = gowy, // = ölçenmedi)."),
    "Rxx/ErCrDrDrBrBr" to ("UGZ ýagdaýynyň doly kody (MOTNE)" to "Çökündi görnüşi (Er), örtük meýdany (Cr), galyňlygy (DrDr) we sürtülme/tormozlama (BrBr). R88 — ähli UGZ, R99 — gaýtalamak."),
    "Er (0–9)" to ("UGZ örtük/çökündi görnüşi (0–9)" to "0 gury, 1 çygly, 2 öl/gölçe, 3 gyraw, 4 gury gar, 5 öl gar, 6 palçykly gar, 7 buz, 8 dykyzlanan gar, 9 doňan oýluklar."),
    "Cr (1 / 2 / 5 / 9)" to ("UGZ hapalanma meýdany (%)" to "1 = ≤10%, 2 = 11–25%, 5 = 26–50%, 9 = 51–100% meýdan örtülen. «/» — habar berilmedi."),
    "DrDr (00–99)" to ("UGZ çökündi galyňlygy" to "00 <1 mm, 01–90 mm, 92=10 sm, 93=15 sm, 94=20 sm, 95=25 sm, 96=30 sm, 97=35 sm, 98=≥40 sm, 99=UGZ ýapyk."),
    "μ 0.10–0.90" to ("Tormoz / sürtülme koeffisiyenti (μ)" to "Ölçenen bahasy: ≥0.40 gowy, 0.36–0.39 ortadan gowy, 0.30–0.35 ortaça, 0.26–0.29 ortadan pes, ≤0.25 erbet."),
    "91–95 / 99" to ("Tormozlama netijeliligi kodlary" to "Hasaplanan tormozlama: 95 gowy, 94 ortadan gowy, 93 ortaça, 92 ortadan pes, 91 erbet, 99 ölçeg ygtybarly däl."),
    "RWYCC (6 → 0)" to ("IKAO GRF/RCR UGZ ýagdaý kody" to "Zolagyň üç bölegi (başy/ortasy/ahyry): 6 gury, 5 gowy, 4 ortadan gowy, 3 ortaça, 2 ortadan pes, 1 erbet, 0 örän erbet."),
    "SNOCLO" to ("Gar sebäpli aerodrom ýapyk" to "Güýçli gar ýa-da zolagy arassalamak sebäpli uçuş we gonuş üçin aerodromyň doly ýapylmagy."),
    "METAR / SPECI" to ("Yzygiderli / Ýörite maglumat" to "METAR — meýilnama boýunça gözegçilik (30/60 min); SPECI — howa birden üýtgände berilýän ýörite maglumat."),
    "TAF / AMD / COR" to ("Aerodrom çaklamasy TAF" to "TAF — aerodrom çaklamasy; AMD — düzedilen; COR — ýalňyşlygy düzedilen; CNL — ýatyrylan; NIL — maglumat ýok."),
    "NOSIG" to ("Düýpli üýtgeşme ýok (TREND)" to "Geljek 2 sagadyň dowamynda şemalda, görüşde, hadysalarda we bulutlarda düýpli üýtgeşme garaşylmaýar."),
    "BECMG / FM" to ("Durnukly geçiş (BECMG / From)" to "BECMG — täze durnukly şertlere ýuwaş-ýuwaş geçmek; FM (From) — takyk UTC wagtyndan başlap çalt üýtgeşme."),
    "TEMPO / PROB30 / PROB40" to ("Wagtlaýyn we ähtimallyk" to "TEMPO — 1 sagatdan az wagtlaýyn üýtgemeler; PROB30 / PROB40 — görkezilen şertleriň 30% ýa-da 40% ähtimallygy."),
    "AT / TL" to ("Trend wagt çäkleri (At / Until)" to "TREND bölüminde: AT — takyk UTC wagtynda; FM — başlap; TL — görkezilen UTC wagtyna çenli."),
    "VRB / G" to ("Üýtgeýän şemal / Güýçlenmeler (Gusts)" to "VRB — üýtgeýän şemal ugry; G — iň ýokary güýçlenmeler (mys. 27014G25KT); 240V310 — üýtgeýän sektor."),
    "KT / MPS" to ("Şemal tizligi birlikleri (Uzel / m/s)" to "KT — uzel (1 kt ≈ 0.514 m/s); MPS — sekundda metr."),
    "WS / WS ALL RWY" to ("Şemal süýşmesi (Wind Shear)" to "Gonuş ýa-da uçuş ýolunda şemalyň ugrunyň/tizliginiň birden üýtgemegi barada duýduryş."),
    "QNH / A / QFE" to ("Barometrik basyş sazlamalary" to "Q1013 — gPa-da QNH; A2992 — 0.01 inHg-da altimetr (29.92 inHg); QFE (RMK) — zolak derejesindäki basyş."),
    "AUTO / RMK" to ("Awtomat stansiýa we bellikler" to "AUTO — gözegçisiz awtomat maglumat; RMK — goşmaça milli we ýerli bellikler bölümi."),
  )

  fun filter(
    query: String,
    category: GlossaryCategory = GlossaryCategory.ALL,
  ): List<WeatherAbbreviationEntry> {
    val cleanQuery = query.trim()
    return entries.filter { entry ->
      val catMatch = category == GlossaryCategory.ALL || entry.category == category
      if (!catMatch) return@filter false
      if (cleanQuery.isEmpty()) return@filter true
      val en = englishMeta[entry.code]
      val tk = turkmenMeta[entry.code]
      entry.code.contains(cleanQuery, ignoreCase = true) ||
        entry.titleRu.contains(cleanQuery, ignoreCase = true) ||
        entry.descriptionRu.contains(cleanQuery, ignoreCase = true) ||
        (en?.first?.contains(cleanQuery, ignoreCase = true) == true) ||
        (en?.second?.contains(cleanQuery, ignoreCase = true) == true) ||
        (tk?.first?.contains(cleanQuery, ignoreCase = true) == true) ||
        (tk?.second?.contains(cleanQuery, ignoreCase = true) == true) ||
        entry.example.contains(cleanQuery, ignoreCase = true)
    }
  }
}
