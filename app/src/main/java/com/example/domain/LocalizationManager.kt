package com.example.domain

import com.example.model.AppLanguage

/**
 * Centralized localization helper supporting Russian (default), English, and Turkmen.
 * Pure Kotlin/JVM so both Android (:app) and Windows Desktop (:windows) share identical
 * UI and METAR/TAF descriptor translations.
 */
object LocalizationManager {

  fun pick(lang: AppLanguage, ru: String, en: String, tk: String): String = when (lang) {
    AppLanguage.RU -> ru
    AppLanguage.EN -> en
    AppLanguage.TK -> tk
  }

  fun translateFallback(lang: AppLanguage, ru: String, en: String): String = when (lang) {
    AppLanguage.RU -> ru
    AppLanguage.EN -> en
    AppLanguage.TK -> translateToTurkmen(ru = ru, en = en)
  }

  fun translateToTurkmen(ru: String, en: String): String {
    exactRuToTk[ru]?.let { return it }
    exactEnToTk[en]?.let { return it }
    // Check trimmed / stripped colon variants
    val trimRu = ru.trim()
    val trimEn = en.trim()
    if (trimRu.endsWith(":") && exactRuToTk.containsKey(trimRu.dropLast(1))) {
      return "${exactRuToTk[trimRu.dropLast(1)]}:"
    }
    if (trimEn.endsWith(":") && exactEnToTk.containsKey(trimEn.dropLast(1))) {
      return "${exactEnToTk[trimEn.dropLast(1)]}:"
    }

    // Fallback smart phrase replacement starting from clean English or Russian text
    var result = en.ifBlank { ru }
    for ((pattern, tkReplacement) in orderedEnPhraseReplacements) {
      result = result.replace(pattern, tkReplacement, ignoreCase = false)
    }
    if (result == en) {
      for ((pattern, tkReplacement) in orderedEnWordReplacements) {
        result = pattern.replace(result, tkReplacement)
      }
    }
    return result
  }

  private val exactRuToTk: Map<String, String> = mapOf(
    // Navigation & Common Actions
    "Назад" to "Yza",
    "Назад к табло" to "Tablo dolan",
    "Закрыть" to "Ýapmak",
    "Отмена" to "Ýatyr",
    "Сохранить" to "Ýatda sakla",
    "Применить" to "Ulan",
    "Обновить" to "Täzele",
    "Очистить" to "Arassala",
    "Удалить" to "Poz",
    "Добавить" to "Goş",
    "Открыть" to "Aç",
    "Копировать" to "Göçür",
    "Скопировано" to "Göçürildi",
    "Ввод" to "Giriz",
    "Настроить" to "Sazla",
    "Сброс" to "Başlangyça getir",
    "Поиск" to "Gözleg",
    "Поделиться" to "Paýlaş",
    "Экспорт (PDF/TXT)" to "Eksport (PDF/TXT)",
    "Проверка..." to "Barlanýar...",
    "Загрузка..." to "Ýüklenýär...",
    "Лимиты" to "Çäkler",

    // Toolbar & Menus
    "Настройки" to "Sazlamalar",
    "Таблица METAR" to "METAR tablisa",
    "Декодер METAR" to "METAR dekoder",
    "Декодер METAR/TAF" to "METAR/TAF dekoder",
    "Справочник" to "Sözlük",
    "Справочник сокращений METAR / TAF" to "METAR / TAF gysgaltmalar sözlügi",
    "Карта" to "Karta",
    "Карта аэродромов" to "Aerodromlar kartasy",
    "Радар" to "Radar",
    "Погодный радар" to "Howa radary",
    "История 24ч" to "24 sag taryhy",
    "История 24ч · QNH" to "24 sag taryh · QNH",
    "Тренды D3" to "D3 trendler",
    "Мои аэропорты" to "Aerodromlarym",
    "Избранные" to "Saýlananlar",
    "Избранные:" to "Saýlananlar:",
    "Боковой ветер" to "Gapdal şemal",
    "ВПП" to "UGZ",
    "Сервер METAR" to "METAR serweri",
    "Оповещения" to "Duýduryşlar",
    "Логи" to "Ýazgylar",
    "Справка" to "Kömek",
    "О программе" to "Programma barada",

    // Weather Core Labels
    "Ветер" to "Şemal",
    "Штиль" to "Asuda",
    "Переменный" to "Üýtgeýän",
    "Переменный (VRB)" to "Üýtgeýän (VRB)",
    "Видимость" to "Görüş",
    "Видимость MOR" to "Görüş (MOR)",
    "Облачность" to "Bulutlylyk",
    "Облачность / ВНГО" to "Bulutlylyk / Aşaky araçäk",
    "ВНГО" to "Aşaky araçäk",
    "Явления" to "Hadysalar",
    "Явления погоды" to "Howa hadysalary",
    "Давление QNH" to "QNH basyşy",
    "Давление QFE" to "QFE basyşy",
    "QNH (Уровень моря)" to "QNH (Deňiz derejesi)",
    "QFE (Порог ВПП)" to "QFE (Zolak derejesi)",
    "Температура" to "Temperatura",
    "Точка росы" to "Çyglylyk nokady",
    "Температура / Точка росы" to "Temperatura / Çyglylyk",
    "Восход" to "Günüň dogmagy",
    "Закат" to "Günüň ýaşmagy",
    "Превышение" to "Beýiklik",
    "Порывы" to "Güýçlenmeler",
    "Встречный" to "Garşy",
    "Попутный" to "Arka",
    "Боковой" to "Gapdal",
    "Справа" to "Sagdan",
    "Слева" to "Çepden",
    "По оси" to "Ok boýunça",
    "Коэф. сцепления" to "Sürtülme koeff.",
    "Особые условия" to "Aýratyn şertler",
    "Нет значимых" to "Möhim hadysa ýok",
    "Явлений нет" to "Howa hadysasy ýok",
    "Явлений нет (CAVOK)" to "Hadysa ýok (CAVOK)",

    // Settings Screen
    "Система единиц измерения" to "Ölçeg birlikleri ulgamy",
    "Система единиц" to "Ölçeg ulgamy",
    "Метрическая (Metric)" to "Metrik (Metric)",
    "Имперская (Imperial)" to "Imperiýa (Imperial)",
    "ПРЕДПРОСМОТР ТАБЛО" to "TABLO ÖŇÜNDEN GÖRNIŞI",
    "Раздельная настройка единиц (4 параметра)" to "Birlikleri aýratyn sazlamak (4 parametr)",
    "Ограничение бокового ветра (Тип ВС)" to "Gapdal şemal çägi (Uçar görnüşi)",
    "Автообновление метеоданных" to "Howa maglumatlaryny awtomat täzelemek",
    "Интервал автоматического обновления:" to "Awtomat täzeleme aralygy:",
    "Тема интерфейса (Кокпит)" to "Interfeýs temasy (Kokpit)",
    "Дневной (Day)" to "Gündizki (Day)",
    "Высокий контраст" to "Ýokary kontrast",
    "Тёмно-синий" to "Goýy gök",
    "Синий кокпит" to "Gök kokpit",
    "Ночной (Night Red)" to "Gijeki gyzyl (Night Red)",
    "Красный кокpit" to "Gyzyl kokpit",
    "Красный кокпит" to "Gyzyl kokpit",
    "Язык интерфейса / Interface Language" to "Interfeýs dili / Ýazgy dili",
    "Отображение табло и сервисы" to "Tablo görkezişi we hyzmatlar",
    "Полноэкранный режим" to "Doly ekran tertibi",
    "Пороги тревоги в таблице METAR/TAF" to "METAR/TAF tablisasynyň duýduryş çäkleri",
    "История METAR / TAF за 24ч и тренд QNH" to "24 sag METAR / TAF taryhy we QNH trendi",
    "Экспорт сводки и трендов (PDF / TXT)" to "Maglumaty we trendleri eksport etmek (PDF / TXT)",
    "Справочник сокращений METAR / TAF (явления и коды)" to "METAR / TAF gysgaltmalar sözlügi (hadysalar we kodlar)",

    // Pressure Converter Utility
    "Калькулятор давления QNH / QFE" to "QNH / QFE Basyş Kalkulýatory",
    "Конвертер QNH / QFE" to "QNH / QFE Öwüriji",
    "Конвертер QNH/QFE" to "QNH/QFE Öwüriji",
    "Превыш. (м)" to "Beýiklik (m)",
    "Баром. высота (PA)" to "Barometrik beýiklik (PA)",
    "Поправка (QNH − QFE)" to "Düzediş (QNH − QFE)",
    "Введите корректное давление" to "Dogry basyşy giriziň",

    // Wind Rose & Crosswind
    "D3-визуализация ветра и ВПП" to "D3 Şemal we UGZ Wizualizasiýasy",
    "Роза ветров" to "Şemal güli",
    "Тренд ветра" to "Şemal trendi",

    // Dialog tabs & Server/Proxy
    "Станции / Коорд." to "Stansiýalar / Koord.",
    "Сервер и Прокси" to "Serwer we Proksi",
    "Автор" to "Awtor",
    "Определить прокси из Windows" to "Windows-dan proksini tap",
    "Проверить сервер и Интернет" to "Serweri we Internedi barla",
    "Сохранить и обновить" to "Ýatda sakla we täzele",
    "Авто по умолч." to "Başlangyç sazlama",

    // Unified Hub, Briefings, Alerts, Favorites & Widget
    "Разделы" to "Bölümler",
    "Все разделы и NOTAM" to "Ähli bölümler we NOTAM",
    "Брифинг и AI" to "Brifing we AI",
    "Погода и карты" to "Howa we kartalar",
    "Ветер и ВПП" to "Şemal we UGZ",
    "Экспорт и система" to "Eksport we ulgam",
    "Отправить PDF-брифинг смены" to "Çalşyk brifingini ibermek (PDF)",
    "Поделиться PDF-брифингом смены" to "PDF çalşyk brifingini paýlaş",
    "Брифинг смены" to "Çalşyk brifingi",
    "Избранные аэропорты" to "Saýlanan aeroportlar",
    "Просмотренные аэропорты" to "Görlen aeroportlar",
    "Ухудшение до ППП (IFR)" to "IFR şertine çenli ýaramazlaşma",
    "Превышение бокового ветра" to "Gapdal şemal çäkden geçdi",
    "Метеооповещения избранных аэродромов" to "Saýlanan aerodromlaryň howa duýduryşlary",
    "Табло METAR / TAF" to "METAR / TAF Tablo",
    "Инструменты · Конвертер · AI" to "Gurallar · Konwerter · AI",
    "Управлять ВПП" to "UGZ dolandyr",
    "Виджет METAR и QNH" to "METAR we QNH widžeti",
    "Вст." to "Gar.",
    "Поп." to "Ark.",
    "Бок." to "Gap.",
    "КСц" to "Sürt.",
    "СТАТУС" to "ÝAGDAÝ",
    "Открыть" to "Aç",
    "Настр." to "Sazl.",
    "Опов." to "Duýd.",
    "День" to "Gün",
    "Ночь" to "Gije",
  )

  private val exactEnToTk: Map<String, String> = mapOf(
    "Back" to "Yza",
    "Back to board" to "Tablo dolan",
    "Close" to "Ýapmak",
    "Cancel" to "Ýatyr",
    "Save" to "Ýatda sakla",
    "Apply" to "Ulan",
    "Refresh" to "Täzele",
    "Clear" to "Arassala",
    "Delete" to "Poz",
    "Add" to "Goş",
    "Open" to "Aç",
    "Copy" to "Göçür",
    "Copied" to "Göçürildi",
    "Input" to "Giriz",
    "Configure" to "Sazla",
    "Reset" to "Başlangyça getir",
    "Search" to "Gözleg",
    "Share" to "Paýlaş",
    "Settings" to "Sazlamalar",
    "METAR Table" to "METAR Tablisa",
    "METAR Decoder" to "METAR Dekoder",
    "METAR/TAF Decoder" to "METAR/TAF Dekoder",
    "Wind" to "Şemal",
    "Calm" to "Asuda",
    "Visibility" to "Görüş",
    "Clouds" to "Bulutlar",
    "Clouds / Ceiling" to "Bulutlylyk / Aşaky araçäk",
    "Ceiling" to "Aşaky araçäk",
    "QNH Pressure" to "QNH basyşy",
    "Visibility MOR" to "Görüş (MOR)",
    "Day" to "Gündizki",
    "High contrast" to "Ýokary kontrast",
    "Dark Blue" to "Goýy gök",
    "Night Red" to "Gijeki gyzyl",
    "Fullscreen Mode" to "Doly ekran tertibi",
    "Alerts" to "Duýduryşlar",
    "Limits" to "Çäkler",
    "Example:" to "Mysal:",
    "HAZARD / IMC" to "HOWPLY / IMC",
    "Source" to "Çeşme",
    "Runway" to "UGZ",
    "RWY" to "UGZ",
    "QNH (Sea Level)" to "QNH (Deňiz derejesi)",
    "QFE (Field Level)" to "QFE (Zolak derejesi)",
    "Pressure Altitude (PA)" to "Barometrik beýiklik (PA)",
    "Offset (QNH − QFE)" to "Düzediş (QNH − QFE)",
    "Elev. (m)" to "Beýik. (m)",
    "RAW METAR REPORT" to "ASYL METAR MAGLUMATY (RAW)",
    "Nothing found" to "Hiç zat tapylmady",
    "Sections" to "Bölümler",
    "All sections & NOTAM" to "Ähli bölümler we NOTAM",
    "Briefing & AI" to "Brifing we AI",
    "Weather & Maps" to "Howa we kartalar",
    "Wind & Runways" to "Şemal we UGZ",
    "Export & System" to "Eksport we ulgam",
    "Share Shift Briefing (PDF)" to "Çalşyk brifingini ibermek (PDF)",
    "Shift Briefing" to "Çalşyk brifingi",
    "Favorite airports" to "Saýlanan aeroportlar",
    "Seen airports" to "Görlen aeroportlar",
    "Dropped to IFR (IMC)" to "IFR (IMC) derejesine düşdi",
    "Crosswind limit exceeded" to "Gapdal şemal çäkden geçdi",
    "METAR & QNH Widget" to "METAR we QNH widžeti",
    "Report preview:" to "Hasabatyň öňünden görnüşi:",
    "Save as PDF" to "PDF görnüşinde ýatda sakla",
    "Save as TXT" to "TXT görnüşinde ýatda sakla",
    "Copy summary" to "Hasabaty göçür",
    "Share text summary" to "Tekst hasabatyny paýlaş",
    "Select airport" to "Aeroport saýla",
    "Select data source" to "Maglumat çeşmesini saýla",
    "STATUS" to "ÝAGDAÝ",
    "BA/MU" to "Sürt.",
    "XW" to "Gap.",
    "HW" to "Gar.",
    "TW" to "Ark.",
  )

  private val orderedEnPhraseReplacements: List<Pair<String, String>> = listOf(
    "CROSSWIND LIMIT EXCEEDED" to "GAPDAL ŞEMAL ÇÄGI GEÇILDI",
    "Crosswind limit exceeded" to "Gapdal şemal çägi geçildi",
    "Within limits" to "Çäkleriň içinde",
    "Auto-sync from METAR" to "METAR-dan awto-sinhron",
    "Pressure Calculator" to "Basyş Kalkulýatory",
    "Measurement Unit System" to "Ölçeg birlikleri ulgamy",
    "Weather phenomena" to "Howa hadysalary",
    "METAR / TAF Abbreviations Glossary" to "METAR / TAF gysgaltmalar sözlügi",
    "Interface Language" to "Interfeýs dili",
    "Cockpit Interface Theme" to "Kokpit interfeýs temasy",
    "Automatic Weather Refresh" to "Howany awtomat täzelemek",
    "Crosswind Safety Limit" to "Gapdal şemal howpsuzlyk çägi",
    "Alert Thresholds" to "Duýduryş çäkleri",
    "24h History" to "24 sag taryh",
    "Share weather report" to "Howa maglumatyny paýlaş",
    "Aviation Weather Abbreviations" to "Awiasiýa howa gysgaltmalary",
    "Aerodrome Runways" to "Aerodrom zolaklary",
    "Flight Category" to "Uçuş kategoriýasy",
    "Active METAR" to "İşjeň METAR",
    "Active TAF" to "İşjeň TAF",
    "Recommended Runway" to "Maslahat berilýän UGZ",
    "Precipitation" to "Ygal",
    "Wind Speed" to "Şemal tizligi",
    "Thunderstorm" to "Ýyldyrymly ýagyş",
    "Cloud Cover" to "Bulutlylyk",
    "No significant change" to "Düýpli üýtgeşme ýok",
  )

  private val orderedEnWordReplacements: List<Pair<Regex, String>> = listOf(
    Regex("\\bBack to board\\b") to "Tablo dolan",
    Regex("\\bSettings\\b") to "Sazlamalar",
    Regex("\\bRefresh\\b") to "Täzele",
    Regex("\\bSearch\\b") to "Gözleg",
    Regex("\\bServer\\b") to "Serwer",
    Regex("\\bInternet\\b") to "Internet",
    Regex("\\bProxy\\b") to "Proksi",
    Regex("\\bStations\\b") to "Stansiýalar",
    Regex("\\bFavorites\\b") to "Saýlananlar",
    Regex("\\bRadar\\b") to "Radar",
    Regex("\\bMap\\b") to "Karta",
    Regex("\\bWind\\b") to "Şemal",
    Regex("\\bGusts\\b", RegexOption.IGNORE_CASE) to "güýçlenmeler",
    Regex("\\bVisibility\\b") to "Görüş",
    Regex("\\bPressure\\b") to "Basyş",
    Regex("\\bTemperature\\b") to "Temperatura",
    Regex("\\bClouds\\b") to "Bulutlar",
    Regex("\\bCeiling\\b") to "Aşaky araçäk",
    Regex("\\bRunway\\b") to "UGZ",
    Regex("\\bElevation\\b") to "Beýiklik",
    Regex("\\bCancel\\b") to "Ýatyr",
    Regex("\\bClose\\b") to "Ýapmak",
    Regex("\\bSave\\b") to "Ýatda sakla",
    Regex("\\bApply\\b") to "Ulan",
    Regex("\\bClear\\b") to "Arassala",
    Regex("\\bActive\\b") to "Işjeň",
    Regex("\\bDisabled\\b") to "Öçürilen",
    Regex("\\bEnabled\\b") to "Açyk",
    Regex("\\bOffline\\b") to "Oflaýn",
    Regex("\\bSource\\b") to "Çeşme",
    Regex("\\bobserved\\b") to "gözegçilik",
    Regex("\\breceived\\b") to "alynan",
  )
}
