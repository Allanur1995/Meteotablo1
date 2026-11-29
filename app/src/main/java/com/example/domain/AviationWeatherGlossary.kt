package com.example.domain

enum class GlossaryCategory(val title: String) {
  ALL("Все"),
  PHENOMENA("Явления и осадки"),
  DESCRIPTORS("Интенсивность и дескрипторы"),
  CLOUDS("Облачность и ВНГО"),
  VISIBILITY_RVR("Видимость и RVR"),
  TRENDS_CODES("Тренды, TAF и коды"),
}

data class WeatherAbbreviationEntry(
  val code: String,
  val titleRu: String,
  val category: GlossaryCategory,
  val descriptionRu: String,
  val example: String = "",
  val isHazardous: Boolean = false,
)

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
      titleRu = "Состояние ВПП и коэффициент сцепления",
      category = GlossaryCategory.VISIBILITY_RVR,
      descriptionRu = "Загрязнение ВПП (тип, покрытие, толщина) и КСц (последние 2 цифры, напр. 70 = 0.70, 95 = хорошее). CLRD — ВПП очищена.",
      example = "R16R/CLRD70, R12L/290242",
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

  fun filter(
    query: String,
    category: GlossaryCategory = GlossaryCategory.ALL,
  ): List<WeatherAbbreviationEntry> {
    val cleanQuery = query.trim()
    return entries.filter { entry ->
      val catMatch = category == GlossaryCategory.ALL || entry.category == category
      if (!catMatch) return@filter false
      if (cleanQuery.isEmpty()) return@filter true
      entry.code.contains(cleanQuery, ignoreCase = true) ||
        entry.titleRu.contains(cleanQuery, ignoreCase = true) ||
        entry.descriptionRu.contains(cleanQuery, ignoreCase = true) ||
        entry.example.contains(cleanQuery, ignoreCase = true)
    }
  }
}
