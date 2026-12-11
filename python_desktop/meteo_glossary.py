"""
Aviation Weather Abbreviations Glossary (44+ ICAO METAR/TAF/SNOWTAM entries)
and Plain-Language Token-by-Token METAR/TAF Decoder in RU / EN / TK
for Meteotablo Python Desktop Edition.
"""
from __future__ import annotations

from dataclasses import dataclass
from enum import Enum
import re
from typing import Dict, List, Optional, Tuple

from meteo_models import AirportCatalog, AirportStation, AppLanguage, pick


class GlossaryCategory(str, Enum):
    ALL = "ALL"
    PHENOMENA = "PHENOMENA"
    DESCRIPTORS = "DESCRIPTORS"
    CLOUDS = "CLOUDS"
    VISIBILITY_RVR = "VISIBILITY_RVR"
    TRENDS_CODES = "TRENDS_CODES"

    def localized_title(self, lang: AppLanguage) -> str:
        mapping = {
            GlossaryCategory.ALL: pick(lang, "Все", "All", "Hemmesi"),
            GlossaryCategory.PHENOMENA: pick(lang, "Явления и осадки", "Phenomena & Precip", "Hadysalar we ygal"),
            GlossaryCategory.DESCRIPTORS: pick(lang, "Интенсивность", "Intensity & Desc.", "Güýji we häsiýet"),
            GlossaryCategory.CLOUDS: pick(lang, "Облачность и ВНГО", "Clouds & Ceiling", "Bulutlylyk we araçäk"),
            GlossaryCategory.VISIBILITY_RVR: pick(lang, "Видимость и RVR", "Visibility & RVR", "Görüş we RVR"),
            GlossaryCategory.TRENDS_CODES: pick(lang, "Тренды, TAF и коды", "Trends, TAF & Codes", "Trendler, TAF we kodlar"),
        }
        return mapping[self]


@dataclass(frozen=True)
class WeatherAbbreviationEntry:
    code: str
    category: GlossaryCategory
    title_ru: str
    desc_ru: str
    title_en: str
    desc_en: str
    title_tk: str
    desc_tk: str
    example: str = ""
    is_hazardous: bool = False

    def localized_title(self, lang: AppLanguage) -> str:
        return pick(lang, self.title_ru, self.title_en, self.title_tk)

    def localized_description(self, lang: AppLanguage) -> str:
        return pick(lang, self.desc_ru, self.desc_en, self.desc_tk)


AVIATION_GLOSSARY: List[WeatherAbbreviationEntry] = [
    # Intensity & Descriptors
    WeatherAbbreviationEntry(
        code="-",
        category=GlossaryCategory.DESCRIPTORS,
        title_ru="Слабая интенсивность",
        desc_ru="Префикс перед кодом явления означает слабые осадки или слабое метеоявление.",
        title_en="Light Intensity",
        desc_en="Prefix before a weather code indicating light precipitation or weak weather phenomenon.",
        title_tk="Gowşak derejeli",
        desc_tk="Hadysa kodunyň öňündäki belgi gowşak ygal ýa-da gowşak howa hadysasyny aňladýar.",
        example="-RA (слабый дождь), -SN (слабый снег)",
    ),
    WeatherAbbreviationEntry(
        code="+",
        category=GlossaryCategory.DESCRIPTORS,
        title_ru="Сильная интенсивность",
        desc_ru="Префикс перед кодом явления означает сильные, интенсивные осадки или опасное явление.",
        title_en="Heavy Intensity",
        desc_en="Prefix before a weather code indicating heavy, intense precipitation or severe hazard.",
        title_tk="Güýçli derejeli",
        desc_tk="Hadysa kodunyň öňündäki belgi güýçli ygal ýa-da howply howa hadysasyny aňladýar.",
        example="+TSRA (сильная гроза с дождём), +SHRA (ливень)",
        is_hazardous=True,
    ),
    WeatherAbbreviationEntry(
        code="VC",
        category=GlossaryCategory.DESCRIPTORS,
        title_ru="В окрестности аэродрома (Vicinity)",
        desc_ru="Явление наблюдается в радиусе 8–16 км (5–10 NM) от контрольной точки аэродрома, но не на самой станции.",
        title_en="Vicinity of Aerodrome",
        desc_en="Phenomenon observed within ~8–16 km (5–10 NM) of the aerodrome reference point, not at the station.",
        title_tk="Aerodromyň töwereginde (Vicinity)",
        desc_tk="Hadysa aerodromyň gözegçilik nokadyndan ~8–16 km (5–10 NM) töwerekde synlanýar, stansiýanyň özünde däl.",
        example="VCSH, VCTS, VCFG",
    ),
    WeatherAbbreviationEntry(
        code="TS",
        category=GlossaryCategory.DESCRIPTORS,
        title_ru="Гроза (Thunderstorm)",
        desc_ru="Грозовая деятельность с электрическими разрядами; может сочетаться с осадками (TSRA, TSGR) или идти отдельно.",
        title_en="Thunderstorm",
        desc_en="Thunderstorm activity with electrical discharges; may combine with precipitation (TSRA, TSGR) or be reported alone.",
        title_tk="Ýyldyrymly ýagyş (Thunderstorm)",
        desc_tk="Elektrik razrýadlary bilen ýyldyrym işjeňligi; ygal bilen bilelikde (TSRA, TSGR) ýa-da ýeke berlip bilner.",
        example="TS, TSRA, +TSGR",
        is_hazardous=True,
    ),
    WeatherAbbreviationEntry(
        code="SH",
        category=GlossaryCategory.DESCRIPTORS,
        title_ru="Ливневый (Shower)",
        desc_ru="Осадки конвективного характера с резким началом, окончанием и колебаниями интенсивности.",
        title_en="Showers",
        desc_en="Convective precipitation with sudden onset, termination, and intensity fluctuations.",
        title_tk="Çabga (Shower)",
        desc_tk="Duýdansyz başlanýan, gutarýan we güýji üýtgeýän konwektiw ygal.",
        example="SHRA (ливневый дождь), SHSN (ливневый снег)",
    ),
    WeatherAbbreviationEntry(
        code="FZ",
        category=GlossaryCategory.DESCRIPTORS,
        title_ru="Переохлаждённый / Гололёд (Freezing)",
        desc_ru="Переохлаждённые капли, замерзающие при контакте с поверхностью, ВПП или конструкцией ВС (опасное обледенение).",
        title_en="Freezing / Supercooled",
        desc_en="Supercooled droplets freezing on contact with ground, runway, or airframe (severe icing hazard).",
        title_tk="Doňýan / Buzlama (Freezing)",
        desc_tk="Ýere, uçuş zolagyna ýa-da uçar gurluşyna degen badyna doňýan sowuk damjalar (howply buzlama).",
        example="FZRA, FZDZ, FZFG",
        is_hazardous=True,
    ),
    WeatherAbbreviationEntry(
        code="BL",
        category=GlossaryCategory.DESCRIPTORS,
        title_ru="Низовая метель / Подъём ветром (Blowing)",
        desc_ru="Снег, пыль или песок, поднятые ветром на высоту 2 м (6 ft) и более, снижающие горизонтальную видимость.",
        title_en="Blowing",
        desc_en="Snow, dust, or sand raised by wind to 2 m (6 ft) or higher, reducing horizontal visibility.",
        title_tk="Syryndy / Şemal götermegi (Blowing)",
        desc_tk="Şemal tarapyndan 2 m (6 ft) we ýokary galdyrylyp, görüşi peseldýän gar, tozan ýa-da çäge.",
        example="BLSN, BLDU, BLSA",
        is_hazardous=True,
    ),
    WeatherAbbreviationEntry(
        code="DR",
        category=GlossaryCategory.DESCRIPTORS,
        title_ru="Поземок (Low Drifting)",
        desc_ru="Снег, пыль или песок, переносимые ветром ниже 2 м над поверхностью без существенного падения видимости на уровне глаз.",
        title_en="Low Drifting",
        desc_en="Snow, dust, or sand carried by wind below 2 m above ground without significant eye-level visibility loss.",
        title_tk="Pes syryndy (Low Drifting)",
        desc_tk="Göz derejesinde görüşi düýpli peseltmän, 2 m-den pes belentlikde şemal bilen göçürilýän gar, tozan ýa-da çäge.",
        example="DRSN, DRSA, DRDU",
    ),
    WeatherAbbreviationEntry(
        code="MI",
        category=GlossaryCategory.DESCRIPTORS,
        title_ru="Приземный / Неглубокий (Shallow)",
        desc_ru="Слой тумана высотой менее 2 м (6 ft) над землёй — обычно указывается как MIFG.",
        title_en="Shallow",
        desc_en="Fog layer less than 2 m (6 ft) above ground — typically reported as MIFG.",
        title_tk="Ýerýüzleý / Ýuka (Shallow)",
        desc_tk="Ýerden 2 m-den (6 ft) pes galyňlykdaky duman gatlagy — köplenç MIFG görnüşinde berilýär.",
        example="MIFG (приземный туман)",
    ),
    WeatherAbbreviationEntry(
        code="PR",
        category=GlossaryCategory.DESCRIPTORS,
        title_ru="Частичный (Partial)",
        desc_ru="Туман покрывает лишь часть аэродрома, тогда как остальная территория свободна от него.",
        title_en="Partial",
        desc_en="Fog covering part of the aerodrome while the rest remains clear.",
        title_tk="Bölekleýin (Partial)",
        desc_tk="Duman aerodromyň diňe bir bölegini örtýär, galan ýeri açyk.",
        example="PRFG",
    ),
    WeatherAbbreviationEntry(
        code="BC",
        category=GlossaryCategory.DESCRIPTORS,
        title_ru="Клочьями / Отдельные полосы (Patches)",
        desc_ru="Отдельные клочья тумана, хаотично расположенные над аэродромом.",
        title_en="Patches",
        desc_en="Isolated patches of fog irregularly distributed across the aerodrome.",
        title_tk="Üzlem-üzlem / Bölekler (Patches)",
        desc_tk="Aerodromyň üstünde dagynyk ýerleşen aýratyn duman bölekleri.",
        example="BCFG",
    ),
    WeatherAbbreviationEntry(
        code="RE",
        category=GlossaryCategory.DESCRIPTORS,
        title_ru="Недавнее явление (Recent)",
        desc_ru="Явление наблюдалось после предыдущей регулярной сводки, но прекратилось к моменту текущего наблюдения.",
        title_en="Recent Weather",
        desc_en="Phenomenon observed since the previous routine report but ended before observation time.",
        title_tk="Ýaňy-ýakynda bolan hadysa (Recent)",
        desc_tk="Öňki yzygiderli maglumatdan soň synlanan, ýöne häzirki gözegçilik wagtyna çenli tamamlanan hadysa.",
        example="RERA (недавний дождь), RETS (недавняя гроза)",
    ),

    # Phenomena & Precipitation
    WeatherAbbreviationEntry(
        code="RA",
        category=GlossaryCategory.PHENOMENA,
        title_ru="Дождь (Rain)",
        desc_ru="Жидкие осадки в виде капель диаметром более 0,5 мм.",
        title_en="Rain",
        desc_en="Liquid precipitation in droplets larger than 0.5 mm in diameter.",
        title_tk="Ýagyş (Rain)",
        desc_tk="Diametri 0,5 mm-den uly bolan suwuk damjalar görnüşindäki ygal.",
        example="RA, -RA, +RA, SHRA",
    ),
    WeatherAbbreviationEntry(
        code="DZ",
        category=GlossaryCategory.PHENOMENA,
        title_ru="Морось (Drizzle)",
        desc_ru="Мелкие однородные жидкие капли (менее 0,5 мм), медленно оседающие в воздухе.",
        title_en="Drizzle",
        desc_en="Fine uniform liquid droplets (< 0.5 mm) slowly settling through air.",
        title_tk="Çisňi (Drizzle)",
        desc_tk="Howada haýal aşak düşýän örän ownuk suwuk damjalar (< 0,5 mm).",
        example="DZ, -DZ, FZDZ",
    ),
    WeatherAbbreviationEntry(
        code="SN",
        category=GlossaryCategory.PHENOMENA,
        title_ru="Снег (Snow)",
        desc_ru="Твёрдые осадки в виде ледяных кристаллов или снежинок.",
        title_en="Snow",
        desc_en="Solid precipitation of ice crystals or snowflakes.",
        title_tk="Gar (Snow)",
        desc_tk="Buz kristallary ýa-da gar tozgajyklary görnüşindäki gaty ygal.",
        example="SN, -SN, +SN, BLSN",
    ),
    WeatherAbbreviationEntry(
        code="RASN / SNRA",
        category=GlossaryCategory.PHENOMENA,
        title_ru="Дождь со снегом (мокрый снег)",
        desc_ru="Смешанные осадки из дождя и снега (первым указывается преобладающий вид).",
        title_en="Rain and Snow Mixed",
        desc_en="Mixed precipitation of rain and snow (predominant type listed first).",
        title_tk="Garyşyk garly ýagyş",
        desc_tk="Ýagyş we garyň garyşyk ygaly (ilki agdyklyk edýäni görkezilýär).",
        example="RASN, -SNRA",
    ),
    WeatherAbbreviationEntry(
        code="GR",
        category=GlossaryCategory.PHENOMENA,
        title_ru="Град (Hail)",
        desc_ru="Твёрдые осадки в виде шариков или кусков льда диаметром 5 мм и более (связаны с мощными Cb).",
        title_en="Hail",
        desc_en="Solid precipitation of ice balls or stones >= 5 mm in diameter associated with convective Cb clouds.",
        title_tk="Doly (Hail)",
        desc_tk="Diametri 5 mm we ondan uly buz bölekleri görnüşindäki gaty ygal (güýçli Cb bulutlary bilen bagly).",
        example="TSGR, +GR",
        is_hazardous=True,
    ),
    WeatherAbbreviationEntry(
        code="GS",
        category=GlossaryCategory.PHENOMENA,
        title_ru="Мелкий град / Ледяная крупа",
        desc_ru="Полупрозрачные или белые ледяные частицы диаметром менее 5 мм.",
        title_en="Small Hail / Snow Pellets",
        desc_en="Translucent or white ice particles less than 5 mm in diameter.",
        title_tk="Ownuk doly / Gar dänejikleri",
        desc_tk="Diametri 5 mm-den kiçi ýarym dury ýa-da ak buz bölejikleri.",
        example="SHGS, GS",
    ),
    WeatherAbbreviationEntry(
        code="PL",
        category=GlossaryCategory.PHENOMENA,
        title_ru="Ледяной дождь (Ice Pellets)",
        desc_ru="Прозрачные ледяные гранулы до 5 мм, образующиеся при замерзании капель в холодном приземном слое.",
        title_en="Ice Pellets",
        desc_en="Transparent ice pellets up to 5 mm formed when raindrops freeze in a cold surface layer.",
        title_tk="Buz ýagşy (Ice Pellets)",
        desc_tk="Ýagyş damjalarynyň sowuk gatlakda doňmagy netijesinde emele gelýän 5 mm-e çenli dury buz däneleri.",
        example="PL, -PLRA",
        is_hazardous=True,
    ),
    WeatherAbbreviationEntry(
        code="SG",
        category=GlossaryCategory.PHENOMENA,
        title_ru="Снежные зёрна (Snow Grains)",
        desc_ru="Очень мелкие белые непрозрачные крупинки льда (аналог мороси при отрицательной температуре).",
        title_en="Snow Grains",
        desc_en="Very small white opaque ice grains (frozen drizzle equivalent at sub-zero temperatures).",
        title_tk="Gar dänejikleri (Snow Grains)",
        desc_tk="Aşa sowuk howada düşýän örän kiçi ak buz dänejikleri.",
        example="SG",
    ),
    WeatherAbbreviationEntry(
        code="IC",
        category=GlossaryCategory.PHENOMENA,
        title_ru="Ледяные иглы (Diamond Dust)",
        desc_ru="Мельчайшие неразветвлённые ледяные кристаллы при ясном небе и сильном морозе.",
        title_en="Ice Crystals (Diamond Dust)",
        desc_en="Tiny unbranched ice crystals in clear sky during extreme cold.",
        title_tk="Buz iňňeleri (Diamond Dust)",
        desc_tk="Güýçli aýazda açyk asmanda synlanýan ownuk buz kristallary.",
        example="IC",
    ),
    WeatherAbbreviationEntry(
        code="FG",
        category=GlossaryCategory.PHENOMENA,
        title_ru="Туман (Fog)",
        desc_ru="Скопление мельчайших капель воды или кристаллов льда у земли при видимости менее 1000 м.",
        title_en="Fog",
        desc_en="Suspended microscopic water droplets or ice crystals near ground reducing visibility below 1000 m.",
        title_tk="Duman (Fog)",
        desc_tk="Ýerüsti gatlakda görüşi 1000 m-den aşak düşürýän ownuk suw damjalary ýa-da buz kristallary.",
        example="FG, FZFG, BCFG",
        is_hazardous=True,
    ),
    WeatherAbbreviationEntry(
        code="BR",
        category=GlossaryCategory.PHENOMENA,
        title_ru="Дымка (Mist)",
        desc_ru="Помутнение воздуха из-за капель влаги при видимости от 1000 м до 5000 м (иногда до 9999 м).",
        title_en="Mist",
        desc_en="Atmospheric obscurity from water droplets with visibility 1000 m to 5000 m.",
        title_tk="Ýeňil duman (Mist)",
        desc_tk="Görüşi 1000 m-den 5000 m-e çenli çäklendirýän çygly howa bulanmagy.",
        example="BR",
    ),
    WeatherAbbreviationEntry(
        code="HZ",
        category=GlossaryCategory.PHENOMENA,
        title_ru="Мгла (Haze)",
        desc_ru="Сухое помутнение атмосферы за счёт взвешенных микроскопических частиц пыли, дыма или аэрозоля.",
        title_en="Haze",
        desc_en="Dry atmospheric turbidity caused by suspended dust, smoke, or aerosol particles.",
        title_tk="Gury duman / Tozan (Haze)",
        desc_tk="Howada asyly duran tozan ýa-da tüsse bölejikleri sebäpli gury bulanma.",
        example="HZ",
    ),
    WeatherAbbreviationEntry(
        code="FU",
        category=GlossaryCategory.PHENOMENA,
        title_ru="Дым (Smoke)",
        desc_ru="Взвесь продуктов горения в воздухе без других примесей.",
        title_en="Smoke",
        desc_en="Suspended combustion products in air without other contaminants.",
        title_tk="Tüsse (Smoke)",
        desc_tk="Başga garyndysyz howadaky ýangyç önümleriniň tüssesi.",
        example="FU",
    ),
    WeatherAbbreviationEntry(
        code="DU / SA",
        category=GlossaryCategory.PHENOMENA,
        title_ru="Пыль / Песок в воздухе",
        desc_ru="DU (Widespread Dust) — взвешенная в воздухе пыль; SA (Sand) — поднятый ветром песок.",
        title_en="Widespread Dust / Sand",
        desc_en="DU — dust in suspension; SA — sand raised by wind reducing visibility.",
        title_tk="Tozan / Çäge",
        desc_tk="DU — howada ýaýran tozan; SA — şemal bilen galdyrylyp görüşi peseldýän çäge.",
        example="DU, SA, BLSA",
    ),
    WeatherAbbreviationEntry(
        code="DS / SS",
        category=GlossaryCategory.PHENOMENA,
        title_ru="Пыльная / Песчаная буря",
        desc_ru="DS (Duststorm) / SS (Sandstorm) — сильный ветер переносит плотные массы пыли или песка с резким падением видимости.",
        title_en="Duststorm / Sandstorm",
        desc_en="DS / SS — strong winds carrying dense dust or sand causing sharp visibility drop.",
        title_tk="Tozan / Çäge harasady",
        desc_tk="DS / SS — güýçli şemalyň dykyz tozan ýa-da çäge göterip görüşi birden peseltmegi.",
        example="DS, +SS",
        is_hazardous=True,
    ),
    WeatherAbbreviationEntry(
        code="SQ",
        category=GlossaryCategory.PHENOMENA,
        title_ru="Шквал (Squalls)",
        desc_ru="Внезапное резкое усиление ветра не менее чем на 16 kt до 22 kt и более продолжительностью от 1 минуты.",
        title_en="Squalls",
        desc_en="Sudden sharp wind speed increase of at least 16 kt reaching 22 kt or more for at least 1 minute.",
        title_tk="Tupanly şemal (Squalls)",
        desc_tk="Şemalyň tizliginiň azyndan 1 minut dowamynda birden 16 kt ýokarlanyp 22 kt we ondan geçmegi.",
        example="SQ, +TSRASQ",
        is_hazardous=True,
    ),
    WeatherAbbreviationEntry(
        code="FC",
        category=GlossaryCategory.PHENOMENA,
        title_ru="Смерч / Воронкообразное облако",
        desc_ru="Вихревая воронка (торнадо/смерч) под грозовым облаком; +FC означает смерч, достигший земли или воды.",
        title_en="Funnel Cloud / Tornado",
        desc_en="Rotating vortex funnel under a thunderstorm cloud; +FC indicates touchdown tornado/waterspout.",
        title_tk="Tüweleý sütüni / Tornado",
        desc_tk="Ýyldyrym buludynyň aşagyndaky aýlanýan howa sütüni; +FC ýere ýeten tornadony aňladýar.",
        example="FC, +FC",
        is_hazardous=True,
    ),
    WeatherAbbreviationEntry(
        code="VA",
        category=GlossaryCategory.PHENOMENA,
        title_ru="Вулканический пепел (Volcanic Ash)",
        desc_ru="Выброс вулканического пепла в атмосфере — крайне опасен для газотурбинных двигателей и остекления ВС.",
        title_en="Volcanic Ash",
        desc_en="Volcanic ash plume in atmosphere — extreme hazard to turbine engines and windshields.",
        title_tk="Wulkan küli (Volcanic Ash)",
        desc_tk="Atmosferadaky wulkan küli — turbina hereketlendirijileri we aýnalar üçin örän howply.",
        example="VA",
        is_hazardous=True,
    ),
    WeatherAbbreviationEntry(
        code="PO",
        category=GlossaryCategory.PHENOMENA,
        title_ru="Пыльные / песчаные вихри",
        desc_ru="Хорошо развитые локальные пыльные или песчаные вихри (Dust/Sand Whirls) в сухую жаркую погоду.",
        title_en="Dust / Sand Whirls",
        desc_en="Well-developed local dust or sand whirls in dry hot weather.",
        title_tk="Tozan / çäge tüweleýleri",
        desc_tk="Gury yssy howada emele gelýän ýerli tozan ýa-da çäge burulganlary.",
        example="PO",
    ),
    WeatherAbbreviationEntry(
        code="NSW",
        category=GlossaryCategory.PHENOMENA,
        title_ru="Нет особых явлений (No Significant Weather)",
        desc_ru="Означает прекращение ранее наблюдавшихся или прогнозировавшихся осадков и явлений погоды (в TREND / TAF).",
        title_en="No Significant Weather",
        desc_en="Indicates cessation of previously reported or forecast weather phenomena (TREND / TAF).",
        title_tk="Möhim hadysa ýok (No Significant Weather)",
        desc_tk="Öň synlanan ýa-da çaklanylan howa hadysalarynyň bes edilmegini aňladýar (TREND / TAF).",
        example="BECMG 1214 NSW",
    ),

    # Clouds & Ceiling
    WeatherAbbreviationEntry(
        code="FEW",
        category=GlossaryCategory.CLOUDS,
        title_ru="Малооблачно (1–2 октанта)",
        desc_ru="Незначительная облачность (1/8–2/8 неба). Высота в сотнях футов (FEW030 = 3000 ft ≈ 900 м).",
        title_en="Few Clouds (1–2 oktas)",
        desc_en="Minor cloud cover of 1/8 to 2/8 sky. Height is in hundreds of feet (e.g., FEW030 = 3000 ft).",
        title_tk="Az bulutly (1–2 oktant)",
        desc_tk="Asmanyň 1/8–2/8 bölegini örtýän az bulutlylyk. Beýikligi ýüzlerçe futda berilýär (FEW030 = 3000 ft).",
        example="FEW033",
    ),
    WeatherAbbreviationEntry(
        code="SCT",
        category=GlossaryCategory.CLOUDS,
        title_ru="Рассеянная облачность (3–4 октанта)",
        desc_ru="Рассеянная облачность (3/8–4/8 неба). Не образует ВНГО (Ceiling).",
        title_en="Scattered Clouds (3–4 oktas)",
        desc_en="Scattered cloud layer (3/8–4/8 sky). Does not constitute a ceiling.",
        title_tk="Dagynyk bulutlylyk (3–4 oktant)",
        desc_tk="Dagynyk bulut gatlagy (3/8–4/8 asman). Aşaky bulut araçägini (Ceiling) emele getirmeýär.",
        example="SCT025",
    ),
    WeatherAbbreviationEntry(
        code="BKN",
        category=GlossaryCategory.CLOUDS,
        title_ru="Разорванная / Значительная (5–7 октантов)",
        desc_ru="Значительная облачность (5/8–7/8). Нижний слой BKN определяет высоту нижней границы облаков (ВНГО / Ceiling).",
        title_en="Broken Clouds (5–7 oktas)",
        desc_en="Significant cloud cover (5/8–7/8). Lowest BKN layer defines the cloud ceiling.",
        title_tk="Üzlem-üzlem / Ep-esli (5–7 oktant)",
        desc_tk="Ep-esli bulutlylyk (5/8–7/8). Iň pes BKN gatlagy bulutlaryň aşaky araçägini (Ceiling) kesgitleýär.",
        example="BKN012",
    ),
    WeatherAbbreviationEntry(
        code="OVC",
        category=GlossaryCategory.CLOUDS,
        title_ru="Сплошная облачность (8 октантов)",
        desc_ru="Сплошной покров (8/8 неба). Также определяет высоту нижней границы облаков (ВНГО / Ceiling).",
        title_en="Overcast (8 oktas)",
        desc_en="Full cloud cover (8/8 sky). Also defines the cloud ceiling.",
        title_tk="Bütinleý bulutly (8 oktant)",
        desc_tk="Doly bulut örtügi (8/8 asman). Bulutlaryň aşaky araçägini kesgitleýär.",
        example="OVC006",
    ),
    WeatherAbbreviationEntry(
        code="VV",
        category=GlossaryCategory.CLOUDS,
        title_ru="Вертикальная видимость (Vertical Visibility)",
        desc_ru="Передаётся при тумане, сильном снеге или дыму, когда небо полностью скрыто (VV/// — не измерена).",
        title_en="Vertical Visibility",
        desc_en="Reported when sky is obscured by fog, heavy snow, or smoke (VV/// = unmeasured).",
        title_tk="Wertikal görüş (Vertical Visibility)",
        desc_tk="Duman, güýçli gar ýa-da tüsse sebäpli asman doly görünmeýärkä berilýär (VV/// — ölçenmedi).",
        example="VV002, VV///",
        is_hazardous=True,
    ),
    WeatherAbbreviationEntry(
        code="CB / TCU",
        category=GlossaryCategory.CLOUDS,
        title_ru="Кучево-дождевые / Мощно-кучевые облака",
        desc_ru="CB (Cumulonimbus) — грозовые облака (турбулентность, сдвиг ветра, град, молнии); TCU — мощно-кучевые.",
        title_en="Cumulonimbus / Towering Cumulus",
        desc_en="CB — thunderstorm clouds (turbulence, wind shear, hail, lightning); TCU — towering cumulus.",
        title_tk="Ýyldyrym / Güýçli topbak bulutlar",
        desc_tk="CB — ýyldyrym bulutlary (turbulentlik, şemal süýşmesi, doly, ýyldyrym); TCU — güýçli topbak bulutlar.",
        example="SCT025CB, FEW030TCU",
        is_hazardous=True,
    ),
    WeatherAbbreviationEntry(
        code="NSC / SKC / CLR / NCD",
        category=GlossaryCategory.CLOUDS,
        title_ru="Нет значимой облачности / Ясно",
        desc_ru="NSC — нет облаков ниже 1500 м (5000 ft) и нет CB/TCU; SKC/CLR — небо ясное; NCD — автостанция не нашла облаков.",
        title_en="No Significant Cloud / Clear",
        desc_en="NSC — no clouds below 5000 ft and no CB/TCU; SKC/CLR — sky clear; NCD — automated sensor detects no cloud.",
        title_tk="Möhim bulut ýok / Açyk",
        desc_tk="NSC — 1500 m (5000 ft) aşakda bulut we CB/TCU ýok; SKC/CLR — asman açyk; NCD — awtomat sensor bulut tapmady.",
        example="9999 NSC",
    ),

    # Visibility & RVR
    WeatherAbbreviationEntry(
        code="CAVOK",
        category=GlossaryCategory.VISIBILITY_RVR,
        title_ru="Условия хорошие (Ceiling & Visibility OK)",
        desc_ru="Заменяет видимость, явления и облака, когда: вид. >= 10 км, нет облаков < 1500 м (5000 ft), нет CB/TCU и нет явлений.",
        title_en="Ceiling And Visibility OK",
        desc_en="Replaces visibility, weather, and clouds when visibility >= 10 km, no cloud < 5000 ft, no CB/TCU, and no NSW.",
        title_tk="Şertler gowy (Ceiling & Visibility OK)",
        desc_tk="Görüş >= 10 km, 1500 m-den pes bulut ýok, CB/TCU we howply hadysa ýok bolanda görüşi we bulutlary çalşyrýar.",
        example="UTAA 260900Z 11008KT CAVOK 22/06 Q1018",
    ),
    WeatherAbbreviationEntry(
        code="9999 / SM",
        category=GlossaryCategory.VISIBILITY_RVR,
        title_ru="Преобладающая видимость (MOR)",
        desc_ru="4 цифры в метрах (9999 = 10 км и более; 0800 = 800 м) или статутные мили (10SM, 1/2SM — США/Канада).",
        title_en="Prevailing Visibility (MOR)",
        desc_en="4 digits in meters (9999 = 10 km or more; 0800 = 800 m) or statute miles (10SM, 1/2SM).",
        title_tk="Agdyklyk edýän görüş (MOR)",
        desc_tk="Metrlerde 4 san (9999 = 10 km we ýokary; 0800 = 800 m) ýa-da statut miller (10SM, 1/2SM).",
        example="9999, 1200, 3SM",
    ),
    WeatherAbbreviationEntry(
        code="Rxx/xxxx",
        category=GlossaryCategory.VISIBILITY_RVR,
        title_ru="Дальность видимости на ВПП (RVR)",
        desc_ru="R12L/0550U — видимость на ВПП 12L = 550 м. M = меньше минимума, P = больше максимума; U (растёт), D (падает), N (стабильно).",
        title_en="Runway Visual Range (RVR)",
        desc_en="R12L/0550U — RVR on RWY 12L = 550 m. M = below min, P = above max; U (up), D (down), N (no change).",
        title_tk="UGZ görüş aralygy (RVR)",
        desc_tk="R12L/0550U — 12L zolagynda görüş = 550 m. M = minimumdan az, P = maksimumdan köp; U (ösýär), D (peselýär), N (üýtgewsiz).",
        example="R12L/0550U, R30R/P2000N",
    ),
    WeatherAbbreviationEntry(
        code="Rxx/CLRDxx",
        category=GlossaryCategory.VISIBILITY_RVR,
        title_ru="Состояние ВПП и коэффициент сцепления",
        desc_ru="Загрязнение ВПП (тип, покрытие, толщина) и КСц (последние 2 цифры: 70 = 0.70, 95 = хорошее). CLRD — ВПП очищена.",
        title_en="Runway State & Braking Action",
        desc_en="Runway contamination and friction/braking code (last 2 digits: 70 = 0.70, 95 = good). CLRD = cleared.",
        title_tk="UGZ ýagdaýy we sürtülme koeff.",
        desc_tk="Uçuş zolagynyň hapalanmasy we sürtülme kody (soňky 2 san: 70 = 0.70, 95 = gowy). CLRD — zolak arassalandy.",
        example="R16R/CLRD70, R12L/290242",
    ),

    # Trends, TAF & Station Codes
    WeatherAbbreviationEntry(
        code="METAR / SPECI",
        category=GlossaryCategory.TRENDS_CODES,
        title_ru="Регулярная / Специальная сводка",
        desc_ru="METAR — регулярное наблюдение (каждые 30/60 мин); SPECI — внеочередная сводка при резком изменении погоды.",
        title_en="Routine / Special Report",
        desc_en="METAR — routine aerodrome weather report (30/60 min); SPECI — special report on rapid change.",
        title_tk="Yzygiderli / Ýörite maglumat",
        desc_tk="METAR — meýilnama boýunça gözegçilik (30/60 min); SPECI — howa birden üýtgände berilýän ýörite maglumat.",
        example="METAR UTAM 261000Z ...",
    ),
    WeatherAbbreviationEntry(
        code="TAF / AMD / COR",
        category=GlossaryCategory.TRENDS_CODES,
        title_ru="Прогноз TAF и поправки",
        desc_ru="TAF — прогноз по аэродрому; AMD — скорректированный выпуск; COR — исправление ошибки; CNL — отменён; NIL — нет данных.",
        title_en="Terminal Aerodrome Forecast",
        desc_en="TAF — aerodrome forecast; AMD — amended; COR — corrected; CNL — cancelled; NIL — missing.",
        title_tk="Aerodrom çaklamasy TAF",
        desc_tk="TAF — aerodrom çaklamasy; AMD — düzedilen; COR — ýalňyşlygy düzedilen; CNL — ýatyrylan; NIL — maglumat ýok.",
        example="TAF AMD UTAA 261100Z 2612/2712 ...",
    ),
    WeatherAbbreviationEntry(
        code="NOSIG",
        category=GlossaryCategory.TRENDS_CODES,
        title_ru="Без существенных изменений (TREND)",
        desc_ru="В ближайшие 2 часа после времени наблюдения существенных изменений ветра, видимости, явлений и облачности не ожидается.",
        title_en="No Significant Change",
        desc_en="No significant change in wind, visibility, weather, or cloud is expected within next 2 hours.",
        title_tk="Düýpli üýtgeşme ýok (TREND)",
        desc_tk="Geljek 2 sagadyň dowamynda şemalda, görüşde, hadysalarda we bulutlarda düýpli üýtgeşme garaşylmaýar.",
        example="Q1020 NOSIG",
    ),
    WeatherAbbreviationEntry(
        code="BECMG / FM",
        category=GlossaryCategory.TRENDS_CODES,
        title_ru="Устойчивое изменение (BECMG / From)",
        desc_ru="BECMG — постепенный переход к новым устойчивым метеоусловиям; FM (From) — быстрое устойчивое изменение с точного UTC.",
        title_en="Becoming / From",
        desc_en="BECMG — gradual transition to new steady conditions; FM — rapid permanent change from exact UTC time.",
        title_tk="Durnukly geçiş (BECMG / From)",
        desc_tk="BECMG — täze durnukly şertlere ýuwaş-ýuwaş geçmek; FM (From) — takyk UTC wagtyndan başlap çalt üýtgeşme.",
        example="BECMG 1416 28015KT, FM261800",
    ),
    WeatherAbbreviationEntry(
        code="TEMPO / PROB30 / PROB40",
        category=GlossaryCategory.TRENDS_CODES,
        title_ru="Временные колебания и вероятность",
        desc_ru="TEMPO — временные колебания длительностью менее 1 ч; PROB30 / PROB40 — 30% или 40% вероятность указанных условий.",
        title_en="Temporary / Probability",
        desc_en="TEMPO — temporary fluctuations < 1 hr; PROB30/40 — 30% or 40% probability of stated conditions.",
        title_tk="Wagtlaýyn we ähtimallyk",
        desc_tk="TEMPO — 1 sagatdan az wagtlaýyn üýtgemeler; PROB30 / PROB40 — görkezilen şertleriň 30% ýa-da 40% ähtimallygy.",
        example="PROB30 TEMPO 1620 2000 TSRA",
    ),
    WeatherAbbreviationEntry(
        code="AT / TL",
        category=GlossaryCategory.TRENDS_CODES,
        title_ru="Временные границы тренда (At / Until)",
        desc_ru="В разделе TREND: AT — ровно в указанное время UTC; FM — начиная с; TL — до указанного времени UTC.",
        title_en="Trend Time Boundaries (At / Until)",
        desc_en="In TREND section: AT — at exact UTC time; FM — from; TL — until UTC time.",
        title_tk="Trend wagt çäkleri (At / Until)",
        desc_tk="TREND bölüminde: AT — takyk UTC wagtynda; FM — başlap; TL — görkezilen UTC wagtyna çenli.",
        example="BECMG FM1030 TL1130 3000 BR",
    ),
    WeatherAbbreviationEntry(
        code="VRB / G",
        category=GlossaryCategory.TRENDS_CODES,
        title_ru="Переменный ветер / Порывы (Gusts)",
        desc_ru="VRB — направление ветра переменное; G — максимальные порывы ветра (27014G25KT = 270°, 14 kt, порывы 25 kt); 240V310 — сектор.",
        title_en="Variable Wind / Gusts",
        desc_en="VRB — variable wind direction; G — peak gust speed (e.g., 27014G25KT); 240V310 — variable sector.",
        title_tk="Üýtgeýän şemal / Güýçlenmeler (Gusts)",
        desc_tk="VRB — üýtgeýän şemal ugry; G — iň ýokary güýçlenmeler (mys. 27014G25KT); 240V310 — üýtgeýän sektor.",
        example="VRB04KT, 27014G25KT 240V310",
    ),
    WeatherAbbreviationEntry(
        code="KT / MPS",
        category=GlossaryCategory.TRENDS_CODES,
        title_ru="Единицы ветра (Узлы / м/с)",
        desc_ru="KT — узлы (1 kt ≈ 0.514 м/с ≈ 1.852 км/ч); MPS — метры в секунду (часто в сводках РФ и СНГ).",
        title_en="Wind Speed Units (Knots / m/s)",
        desc_en="KT — knots (1 kt ≈ 0.514 m/s); MPS — meters per second (common in CIS/RU reports).",
        title_tk="Şemal tizligi birlikleri (Uzel / m/s)",
        desc_tk="KT — uzel (1 kt ≈ 0.514 m/s); MPS — sekundda metr.",
        example="09008MPS, 27015KT",
    ),
    WeatherAbbreviationEntry(
        code="WS / WS ALL RWY",
        category=GlossaryCategory.TRENDS_CODES,
        title_ru="Сдвиг ветра (Wind Shear)",
        desc_ru="Предупреждение о резком изменении направления/скорости ветра в нижнем слое на глиссаде или при взлёте.",
        title_en="Low-Level Wind Shear",
        desc_en="Warning of sharp wind speed/direction change on approach glidepath or takeoff path.",
        title_tk="Şemal süýşmesi (Wind Shear)",
        desc_tk="Gonuş ýa-da uçuş ýolunda şemalyň ugrunyň/tizliginiň birden üýtgemegi barada duýduryş.",
        example="WS R12L, WS ALL RWY",
        is_hazardous=True,
    ),
    WeatherAbbreviationEntry(
        code="QNH / A / QFE",
        category=GlossaryCategory.TRENDS_CODES,
        title_ru="Барометрическое давление",
        desc_ru="Q1013 — QNH в гПа (hPa); A2992 — альтиметр в 0.01 inHg (29.92 inHg); QFE (в RMK) — давление на уровне порога ВПП.",
        title_en="Altimeter Pressure Settings",
        desc_en="Q1013 — QNH in hPa; A2992 — altimeter in 0.01 inHg (29.92 inHg); QFE (RMK) — field elevation pressure.",
        title_tk="Barometrik basyş sazlamalary",
        desc_tk="Q1013 — gPa-da QNH; A2992 — 0.01 inHg-da altimetr (29.92 inHg); QFE (RMK) — zolak derejesindäki basyş.",
        example="Q1018, A3006, RMK QFE744",
    ),
    WeatherAbbreviationEntry(
        code="AUTO / RMK",
        category=GlossaryCategory.TRENDS_CODES,
        title_ru="Автостанция и ремарки",
        desc_ru="AUTO — сводка сформирована автоматически без наблюдателя; RMK — национальные и локальные замечания после основной части.",
        title_en="Automated Station & Remarks",
        desc_en="AUTO — automated report without human observer; RMK — national/local remarks section.",
        title_tk="Awtomat stansiýa we bellikler",
        desc_tk="AUTO — gözegçisiz awtomat maglumat; RMK — goşmaça milli we ýerli bellikler bölümi.",
        example="METAR UTAA 260900Z AUTO ... RMK QBB090",
    ),
]


def filter_glossary(
    query: str,
    category: GlossaryCategory = GlossaryCategory.ALL,
) -> List[WeatherAbbreviationEntry]:
    clean = (query or "").strip().lower()
    out: List[WeatherAbbreviationEntry] = []
    for entry in AVIATION_GLOSSARY:
        if category != GlossaryCategory.ALL and entry.category != category:
            continue
        if not clean:
            out.append(entry)
            continue
        haystack = " ".join(
            [
                entry.code,
                entry.title_ru,
                entry.desc_ru,
                entry.title_en,
                entry.desc_en,
                entry.title_tk,
                entry.desc_tk,
                entry.example,
            ]
        ).lower()
        if clean in haystack:
            out.append(entry)
    return out


class DecodedTokenSeverity(str, Enum):
    NORMAL = "NORMAL"
    CAUTION = "CAUTION"
    HAZARD = "HAZARD"


@dataclass(frozen=True)
class DecodedCodeItem:
    raw_code: str
    category: str
    short_value: str
    full_explanation: str
    severity: DecodedTokenSeverity = DecodedTokenSeverity.NORMAL


@dataclass(frozen=True)
class DecodedMessageResult:
    message_type: str
    raw_text: str
    plain_summary_paragraph: str
    items: List[DecodedCodeItem]


_RE_WIND = re.compile(r"^(\d{3}|VRB)(\d{2,3})(G(\d{2,3}))?(KT|MPS|KMH|KPH)$")
_RE_VAR_WIND = re.compile(r"^(\d{3})V(\d{3})$")
_RE_OBS_TIME = re.compile(r"^(\d{2})(\d{2})(\d{2})Z$")
_RE_TAF_PERIOD = re.compile(r"^(\d{2})(\d{2})/(\d{2})(\d{2})$")
_RE_FM = re.compile(r"^FM(\d{2})(\d{2})(\d{2})$")
_RE_PROB = re.compile(r"^PROB(30|40)$")
_RE_VIS_M = re.compile(r"^(\d{4})(N|NE|E|SE|S|SW|W|NW|NDV)?$")
_RE_VIS_SM = re.compile(r"^([PM]?\d+(?:/\d+)?)SM$")
_RE_RVR = re.compile(r"^R(\d{2}[LRC]?)/([PM]?)(\d{4})(?:V([PM]?)(\d{4}))?([UDN]?)$")
_RE_RWY_STATE = re.compile(r"^R(\d{2}[LRC]?)/(CLRD|\d{4})(\d{2}|//)$")
_RE_CLOUD = re.compile(r"^(FEW|SCT|BKN|OVC|VV)(\d{3}|///)(CB|TCU)?$")
_RE_TEMP_DEW = re.compile(r"^(M?\d{2}|//)/(M?\d{2}|//)$")
_RE_TAF_TEMP = re.compile(r"^(TX|TN)(M?\d{2})/(\d{2})(\d{2})Z$")
_RE_QNH_HPA = re.compile(r"^Q(\d{4})$")
_RE_ALT_INHG = re.compile(r"^A(\d{4})$")
_RE_QFE_RMK = re.compile(r"^QFE(\d{3,4})(?:/(\d{4}))?$")
_RE_WS_ALT = re.compile(r"^WS(\d{3})/(\d{3})(\d{2,3})(G\d{2,3})?(KT|MPS)$")
_RE_WX = re.compile(
    r"^([+-]|VC)?((?:MI|PR|BC|DR|BL|SH|TS|FZ)?(?:DZ|RA|SN|SG|IC|PL|GR|GS|UP|BR|FG|FU|VA|DU|SA|HZ|PY|PO|SQ|FC|SS|DS|NSW))+$"
)
_RE_RECENT_WX = re.compile(
    r"^RE((?:MI|PR|BC|DR|BL|SH|TS|FZ)?(?:DZ|RA|SN|SG|IC|PL|GR|GS|UP|BR|FG|FU|VA|DU|SA|HZ|SQ|FC|SS|DS)+)$"
)


class MetarTafPlainDecoder:
    KT_TO_MPS = 0.514444
    KMH_TO_KT = 0.539957
    FEET_TO_METERS = 0.3048

    @classmethod
    def decode_metar(
        cls,
        raw_metar: str,
        station_hint: Optional[AirportStation] = None,
        language: AppLanguage = AppLanguage.RU,
    ) -> DecodedMessageResult:
        return cls._decode_tokens(raw_metar, "METAR", station_hint, language)

    @classmethod
    def decode_taf(
        cls,
        raw_taf: str,
        station_hint: Optional[AirportStation] = None,
        language: AppLanguage = AppLanguage.RU,
    ) -> DecodedMessageResult:
        return cls._decode_tokens(raw_taf, "TAF", station_hint, language)

    @classmethod
    def format_plain_text_report(
        cls,
        raw_metar: str,
        raw_taf: str,
        station_hint: Optional[AirportStation] = None,
        language: AppLanguage = AppLanguage.RU,
    ) -> str:
        metar = cls.decode_metar(raw_metar, station_hint, language)
        taf = cls.decode_taf(raw_taf, station_hint, language)
        mh = pick(
            language,
            "=== ОТКРЫТАЯ РАСШИФРОВКА METAR ===",
            "=== PLAIN-LANGUAGE METAR DECODER ===",
            "=== METAR AÇYK DEKODERLEME ===",
        )
        th = pick(
            language,
            "=== ОТКРЫТАЯ РАСШИФРОВКА TAF ===",
            "=== PLAIN-LANGUAGE TAF DECODER ===",
            "=== TAF AÇYK DEKODERLEME ===",
        )
        code_lbl = pick(language, "Код:", "Code:", "Kod:")
        sum_lbl = pick(language, "Сводка простым языком:", "Plain-language summary:", "Ýönekeý dilde gysgaça:")
        fc_lbl = pick(language, "Прогноз простым языком:", "Plain-language forecast:", "Ýönekeý dilde çaklama:")

        lines: List[str] = [
            mh,
            f"{code_lbl} {metar.raw_text}",
            sum_lbl,
            metar.plain_summary_paragraph,
            "",
        ]
        for it in metar.items:
            lines.append(f"• [{it.raw_code}] ({it.category}): {it.full_explanation}")
        if taf.raw_text and "нет данных" not in taf.raw_text.lower() and not taf.raw_text.endswith("--"):
            lines.extend(["", th, f"{code_lbl} {taf.raw_text}", fc_lbl, taf.plain_summary_paragraph, ""])
            for it in taf.items:
                lines.append(f"• [{it.raw_code}] ({it.category}): {it.full_explanation}")
        return "\n".join(lines).strip()

    @classmethod
    def _decode_tokens(
        cls,
        raw_input: str,
        default_type: str,
        station_hint: Optional[AirportStation],
        lang: AppLanguage,
    ) -> DecodedMessageResult:
        clean = re.sub(r"\s+", " ", (raw_input or "").strip()).rstrip("=")
        if not clean or "нет данных" in clean.lower():
            return DecodedMessageResult(
                message_type=default_type,
                raw_text=clean,
                plain_summary_paragraph=pick(
                    lang,
                    f"Данные {default_type} отсутствуют или не загружены.",
                    f"{default_type} data missing or not loaded yet.",
                    f"{default_type} maglumaty ýok ýa-da entek ýüklenmedi.",
                ),
                items=[],
            )

        tokens = [t.upper() for t in clean.split(" ") if t.strip()]
        items: List[DecodedCodeItem] = []
        in_remarks = False
        icao_found = False
        detected_type = default_type

        i = 0
        while i < len(tokens):
            token = tokens[i]
            if token == "RMK":
                in_remarks = True
                items.append(
                    DecodedCodeItem(
                        raw_code=token,
                        category=pick(lang, "Ремарки (RMK)", "Remarks (RMK)", "Bellikler (RMK)"),
                        short_value=pick(lang, "Начало дополнительных замечаний", "Start of remarks section", "Goşmaça bellikleriň başy"),
                        full_explanation=pick(
                            lang,
                            "RMK — разделитель, после которого следуют национальные и местные замечания (например QFE, порывы ветра, облачность).",
                            "RMK — delimiter preceding national and local remarks (such as QFE, gusts, cloud layers).",
                            "RMK — milli we ýerli goşmaça bellikleriň öňünden gelýän bölüji (mys. QFE, şemal güýçlenmeleri, bulutlylyk).",
                        ),
                    )
                )
                i += 1
                continue

            if in_remarks:
                items.append(cls._decode_remark_token(token, lang))
                i += 1
                continue

            if token == "WS" and i + 1 < len(tokens):
                nxt = tokens[i + 1]
                nxt2 = tokens[i + 2] if i + 2 < len(tokens) else None
                if nxt == "ALL" and nxt2 == "RWY":
                    items.append(
                        DecodedCodeItem(
                            raw_code="WS ALL RWY",
                            category=pick(lang, "Сдвиг ветра", "Wind Shear", "Şemal süýşmesi"),
                            short_value=pick(lang, "Опасный сдвиг ветра на всех ВПП", "Severe wind shear on all runways", "Ähli UGZ-lerde howply şemal süýşmesi"),
                            full_explanation=pick(
                                lang,
                                "WS ALL RWY — зафиксирован или прогнозируется опасный сдвиг ветра в приземном слое на всех ВПП.",
                                "WS ALL RWY — hazardous low-level wind shear reported or forecast across all runways.",
                                "WS ALL RWY — ähli uçuş-gonuş zolaklarynda howply pes gatlak şemal süýşmesi hasaba alyndy.",
                            ),
                            severity=DecodedTokenSeverity.HAZARD,
                        )
                    )
                    i += 3
                    continue
                if re.match(r"^R\d{2}[LRC]?$", nxt):
                    rname = nxt[1:]
                    items.append(
                        DecodedCodeItem(
                            raw_code=f"WS {nxt}",
                            category=pick(lang, "Сдвиг ветра", "Wind Shear", "Şemal süýşmesi"),
                            short_value=pick(lang, f"Сдвиг ветра на ВПП {rname}", f"Wind shear on RWY {rname}", f"UGZ {rname} boýunça şemal süýşmesi"),
                            full_explanation=pick(
                                lang,
                                f"WS {nxt} — сдвиг ветра (резкое изменение направления/скорости ветра на захода/взлёте) на ВПП {rname}.",
                                f"WS {nxt} — wind shear (abrupt wind direction/speed change on approach/departure) on RWY {rname}.",
                                f"WS {nxt} — UGZ {rname} gonuş/uçuş ýolunda şemal süýşmesi.",
                            ),
                            severity=DecodedTokenSeverity.HAZARD,
                        )
                    )
                    i += 2
                    continue

            if token in ("AT", "FM", "TL") and i + 1 < len(tokens) and re.match(r"^\d{4}$", tokens[i + 1]):
                hhmm = tokens[i + 1]
                hh, mm = hhmm[:2], hhmm[2:4]
                if token == "AT":
                    pdesc = pick(lang, f"ровно в {hh}:{mm}Z", f"at {hh}:{mm}Z", f"takyk {hh}:{mm}Z-da")
                elif token == "FM":
                    pdesc = pick(lang, f"начиная с {hh}:{mm}Z", f"from {hh}:{mm}Z", f"{hh}:{mm}Z-dan başlap")
                else:
                    pdesc = pick(lang, f"до {hh}:{mm}Z", f"until {hh}:{mm}Z", f"{hh}:{mm}Z-a çenli")
                items.append(
                    DecodedCodeItem(
                        raw_code=f"{token} {hhmm}",
                        category=pick(lang, "Время изменения", "Change Time", "Üýtgeşme wagty"),
                        short_value=pdesc,
                        full_explanation=pick(
                            lang,
                            f"{token} {hhmm} — уточнение времени ожидаемого изменения погоды: {pdesc} (UTC).",
                            f"{token} {hhmm} — expected weather change timing: {pdesc} (UTC).",
                            f"{token} {hhmm} — garaşylýan howa üýtgeşmesiniň wagty: {pdesc} (UTC).",
                        ),
                    )
                )
                i += 2
                continue

            item = cls._decode_single_token(token, detected_type, icao_found, station_hint, lang)
            if token in ("METAR", "SPECI", "TAF"):
                detected_type = token
            if not icao_found and re.match(r"^[A-Z]{4}$", token) and token not in ("CAVOK", "NOSIG", "TEMPO", "BECMG", "CNL", "AUTO"):
                icao_found = True
            items.append(item)
            i += 1

        summary = cls._build_plain_summary_paragraph(detected_type, items, lang)
        return DecodedMessageResult(
            message_type=detected_type,
            raw_text=clean,
            plain_summary_paragraph=summary,
            items=items,
        )

    @classmethod
    def _decode_single_token(
        cls,
        token: str,
        detected_type: str,
        icao_found: bool,
        station_hint: Optional[AirportStation],
        lang: AppLanguage,
    ) -> DecodedCodeItem:
        if token == "METAR":
            return DecodedCodeItem(
                raw_code=token,
                category=pick(lang, "Тип сводки", "Report Type", "Maglumat görnüşi"),
                short_value=pick(lang, "Регулярная метеосводка аэродрома", "Routine aerodrome weather report", "Aerodromyň yzygiderli howa maglumaty"),
                full_explanation=pick(
                    lang,
                    "METAR — регулярная фактическая авиационная метеорологическая сводка (обычно каждые 30 или 60 минут).",
                    "METAR — routine actual aviation weather report issued on schedule (typically every 30 or 60 minutes).",
                    "METAR — meýilnama boýunça her 30 ýa-da 60 minutda çykarylýan hakyky awiasiýa howa maglumaty.",
                ),
            )
        if token == "SPECI":
            return DecodedCodeItem(
                raw_code=token,
                category=pick(lang, "Тип сводки", "Report Type", "Maglumat görnüşi"),
                short_value=pick(lang, "Специальная внеочередная сводка", "Special unscheduled report", "Nobatdan daşary ýörite maglumat"),
                full_explanation=pick(
                    lang,
                    "SPECI — специальная метеосводка, выпущенная вне расписания из-за существенного ухудшения или улучшения погоды.",
                    "SPECI — special weather report issued off-schedule due to significant deterioration or improvement.",
                    "SPECI — howa şertleriniň düýpli erbetleşmegi ýa-da gowulaşmagy sebäpli nobatdan daşary berilýän ýörite maglumat.",
                ),
                severity=DecodedTokenSeverity.CAUTION,
            )
        if token == "TAF":
            return DecodedCodeItem(
                raw_code=token,
                category=pick(lang, "Тип прогноза", "Forecast Type", "Çaklama görnüşi"),
                short_value=pick(lang, "Прогноз погоды по аэродрому (TAF)", "Terminal Aerodrome Forecast (TAF)", "Aerodrom boýunça howa çaklamasy (TAF)"),
                full_explanation=pick(
                    lang,
                    "TAF (Terminal Aerodrome Forecast) — официальный авиационный прогноз погоды по аэродрому (обычно на 9–30 часов).",
                    "TAF (Terminal Aerodrome Forecast) — official aviation aerodrome forecast typically covering 9 to 30 hours.",
                    "TAF (Terminal Aerodrome Forecast) — adatça 9–30 sagatlyk döwür üçin resmi aerodrom howa çaklamasy.",
                ),
            )
        if token == "AMD":
            return DecodedCodeItem(
                raw_code=token,
                category=pick(lang, "Статус выпуска", "Issue Status", "Çykaryş ýagdaýy"),
                short_value=pick(lang, "Скорректированный прогноз", "Amended forecast", "Düzedilen çaklama"),
                full_explanation=pick(
                    lang,
                    "AMD (Amended) — скорректированный (уточнённый) прогноз TAF, заменяющий предыдущий выпуск.",
                    "AMD (Amended) — amended TAF forecast superseding the previous issuance.",
                    "AMD (Amended) — öňki çykaryşyň ornuny tutýan düzedilen TAF çaklamasy.",
                ),
                severity=DecodedTokenSeverity.CAUTION,
            )
        if token == "COR":
            return DecodedCodeItem(
                raw_code=token,
                category=pick(lang, "Статус выпуска", "Issue Status", "Çykaryş ýagdaýy"),
                short_value=pick(lang, "Исправленная сводка", "Corrected report", "Düzedilen maglumat"),
                full_explanation=pick(
                    lang,
                    "COR (Correction) — исправленная сводка/прогноз (устранена ошибка передачи или наблюдения).",
                    "COR (Correction) — corrected report/forecast fixing an observation or transmission error.",
                    "COR (Correction) — geçiriliş ýa-da gözegçilik ýalňyşlygy düzedilen maglumat/çaklama.",
                ),
            )
        if token == "RTD":
            return DecodedCodeItem(
                raw_code=token,
                category=pick(lang, "Статус выпуска", "Issue Status", "Çykaryş ýagdaýy"),
                short_value=pick(lang, "Задержанная сводка (RTD)", "Retarded / delayed report (RTD)", "Gijikdirilen maglumat (RTD)"),
                full_explanation=pick(
                    lang,
                    "RTD (Retarded) — задержанная метеосводка, переданная позже установленного срока.",
                    "RTD (Retarded) — delayed weather report transmitted after scheduled time.",
                    "RTD (Retarded) — bellenen wagtdan giç geçirilen howa maglumaty.",
                ),
            )
        if token == "AUTO":
            return DecodedCodeItem(
                raw_code=token,
                category=pick(lang, "Режим наблюдения", "Observation Mode", "Gözegçilik tertibi"),
                short_value=pick(lang, "Автоматическая метеостанция", "Automated weather station", "Awtomatik howa stansiýasy"),
                full_explanation=pick(
                    lang,
                    "AUTO — сводка сформирована полностью автоматической станцией без участия или коррекции метеоролога.",
                    "AUTO — report generated fully automatically without human observer intervention.",
                    "AUTO — meteorologyň gatnaşmagy bolmazdan doly awtomat stansiýa tarapyndan döredilen maglumat.",
                ),
            )
        if token == "NIL":
            return DecodedCodeItem(
                raw_code=token,
                category=pick(lang, "Статус данных", "Data Status", "Maglumat ýagdaýy"),
                short_value=pick(lang, "Сводка отсутствует (NIL)", "Missing report (NIL)", "Maglumat ýok (NIL)"),
                full_explanation=pick(lang, "NIL — данные сводки или прогноза отсутствуют.", "NIL — weather report or forecast data is missing.", "NIL — howa maglumaty ýa-da çaklamasy ýok."),
                severity=DecodedTokenSeverity.CAUTION,
            )
        if token == "CNL":
            return DecodedCodeItem(
                raw_code=token,
                category=pick(lang, "Статус прогноза", "Forecast Status", "Çaklama ýagdaýy"),
                short_value=pick(lang, "Прогноз отменён (CNL)", "Forecast cancelled (CNL)", "Çaklama ýatyryldy (CNL)"),
                full_explanation=pick(lang, "CNL (Cancelled) — ранее выпущенный прогноз TAF официально отменён.", "CNL (Cancelled) — previously issued TAF forecast has been officially cancelled.", "CNL (Cancelled) — öň çykarylan TAF çaklamasy resmi taýdan ýatyryldy."),
                severity=DecodedTokenSeverity.HAZARD,
            )

        if not icao_found and re.match(r"^[A-Z]{4}$", token) and token not in ("CAVOK", "NOSIG", "TEMPO", "BECMG"):
            matched = station_hint if (station_hint and station_hint.icao == token) else AirportCatalog.find_known(token)
            elev_u = "м" if lang == AppLanguage.RU else "m"
            if matched is not None:
                city_str = matched.localized_city(lang)
                ew = pick(lang, "выс.", "elev.", "beýik.")
                ap_label = f"{matched.name} ({city_str}, {ew} {matched.elevation_meters} {elev_u})"
                expl = pick(
                    lang,
                    f"{token} — четырёхбуквенный код ИКАО аэродрома: {matched.name}, г. {city_str}, превышение {matched.elevation_meters} м.",
                    f"{token} — four-letter ICAO aerodrome identifier: {matched.name}, {city_str}, elevation {matched.elevation_meters} m.",
                    f"{token} — aerodromyň dört harply IKAO kody: {matched.name}, {city_str}, beýikligi {matched.elevation_meters} m.",
                )
            else:
                ap_label = pick(lang, f"Индекс ИКАО {token}", f"ICAO code {token}", f"IKAO kody {token}")
                expl = pick(
                    lang,
                    f"{token} — четырёхбуквенный международный идентификатор ИКАО метеостанции/аэродрома.",
                    f"{token} — four-letter international ICAO station/aerodrome identifier.",
                    f"{token} — howa stansiýasynyň/aerodromyň dört harply halkara IKAO belgisi.",
                )
            return DecodedCodeItem(
                raw_code=token,
                category=pick(lang, "Аэродром (ICAO)", "Aerodrome (ICAO)", "Aerodrom (ICAO)"),
                short_value=ap_label,
                full_explanation=expl,
            )

        m = _RE_OBS_TIME.match(token)
        if m:
            d, hh, mm = m.groups()
            return DecodedCodeItem(
                raw_code=token,
                category=pick(lang, "Дата и время (UTC)", "Date & Time (UTC)", "Sene we wagt (UTC)"),
                short_value=pick(lang, f"{d}-е число, {hh}:{mm} UTC", f"Day {d}, {hh}:{mm} UTC", f"Aýyň {d}-i, {hh}:{mm} UTC"),
                full_explanation=pick(
                    lang,
                    f"{token} — время наблюдения/выпуска: {d}-й день месяца в {hh}:{mm} по всемирному времени (UTC / Zulu).",
                    f"{token} — observation/issue time: day {d} of the month at {hh}:{mm} Coordinated Universal Time (UTC / Zulu).",
                    f"{token} — gözegçilik/çykaryş wagty: aýyň {d}-nji güni, Bütindünýä utgaşdyrylan wagt boýunça {hh}:{mm} (UTC).",
                ),
            )

        m = _RE_TAF_PERIOD.match(token)
        if m:
            d1, h1, d2, h2 = m.groups()
            return DecodedCodeItem(
                raw_code=token,
                category=pick(lang, "Период действия", "Validity Period", "Güýç möhleti"),
                short_value=pick(lang, f"с {d1}-го {h1}:00Z до {d2}-го {h2}:00Z", f"{d1} {h1}:00Z to {d2} {h2}:00Z", f"{d1} ({h1}:00Z) - {d2} ({h2}:00Z)"),
                full_explanation=pick(
                    lang,
                    f"{token} — временной интервал прогноза: с {h1}:00 UTC {d1}-го числа по {h2}:00 UTC {d2}-го числа.",
                    f"{token} — forecast validity window: from {h1}:00 UTC on day {d1} until {h2}:00 UTC on day {d2}.",
                    f"{token} — çaklamanyň güýç möhleti: aýyň {d1}-inden {h1}:00 UTC-dan {d2}-sine {h2}:00 UTC-a çenli.",
                ),
            )

        m = _RE_FM.match(token)
        if m:
            d, hh, mm = m.groups()
            return DecodedCodeItem(
                raw_code=token,
                category=pick(lang, "Смена с времени (FM)", "From Time (FM)", "Wagtdan başlap (FM)"),
                short_value=pick(lang, f"С {d}-го {hh}:{mm}Z", f"From {d} {hh}:{mm}Z", f"{d}-i {hh}:{mm}Z-dan başlap"),
                full_explanation=pick(
                    lang,
                    f"{token} (From) — быстрое и постоянное изменение всех погодных параметров начиная с {hh}:{mm} UTC {d}-го числа.",
                    f"{token} (From) — rapid permanent change of all weather parameters beginning at {hh}:{mm} UTC on day {d}.",
                    f"{token} (From) — aýyň {d}-inden {hh}:{mm} UTC-dan başlap ähli howa görkezijileriniň çalt we hemişelik üýtgemegi.",
                ),
                severity=DecodedTokenSeverity.CAUTION,
            )

        m = _RE_PROB.match(token)
        if m:
            pct = m.group(1)
            return DecodedCodeItem(
                raw_code=token,
                category=pick(lang, "Вероятность", "Probability", "Ähtimallyk"),
                short_value=pick(lang, f"Вероятность {pct}%", f"Probability {pct}%", f"Ähtimallyk {pct}%"),
                full_explanation=pick(
                    lang,
                    f"{token} — прогнозируемое изменение погоды ожидается с вероятностью {pct}%.",
                    f"{token} — forecast weather change expected with {pct}% probability.",
                    f"{token} — çaklanylýan howa üýtgeşmesi {pct}% ähtimallyk bilen garaşylýar.",
                ),
                severity=DecodedTokenSeverity.CAUTION,
            )

        if token == "TEMPO":
            return DecodedCodeItem(
                raw_code=token,
                category=pick(lang, "Группа изменений", "Change Group", "Üýtgeşme topary"),
                short_value=pick(lang, "Временные колебания погоды", "Temporary weather fluctuations", "Wagtlaýyn howa üýtgemeleri"),
                full_explanation=pick(
                    lang,
                    "TEMPO — ожидаются временные флуктуации метеоусловий продолжительностью каждый раз менее 1 часа.",
                    "TEMPO — temporary weather fluctuations lasting less than 1 hour at a time.",
                    "TEMPO — her gezek 1 sagatdan az dowam edýän wagtlaýyn howa üýtgemeleri garaşylýar.",
                ),
                severity=DecodedTokenSeverity.CAUTION,
            )

        if token == "BECMG":
            return DecodedCodeItem(
                raw_code=token,
                category=pick(lang, "Группа изменений", "Change Group", "Üýtgeşme topary"),
                short_value=pick(lang, "Постепенный устойчивый переход", "Gradual steady change", "Ýuwaş-ýuwaş durnukly geçiş"),
                full_explanation=pick(
                    lang,
                    "BECMG (Becoming) — постепенное изменение метеоусловий, которые после указанного окна станут постоянными.",
                    "BECMG (Becoming) — gradual transition to new weather conditions that become permanent after the period.",
                    "BECMG (Becoming) — görkezilen döwürden soň hemişelik boljak täze howa şertlerine kem-kemden geçmek.",
                ),
                severity=DecodedTokenSeverity.CAUTION,
            )

        if token == "NOSIG":
            return DecodedCodeItem(
                raw_code=token,
                category=pick(lang, "Тренд (TREND)", "Trend (TREND)", "Trend (TREND)"),
                short_value=pick(lang, "Без существенных изменений", "No significant change", "Düýpli üýtgeşme ýok"),
                full_explanation=pick(
                    lang,
                    "NOSIG (No Significant Change) — существенных изменений погоды в ближайшие 2 часа после времени наблюдения не ожидается.",
                    "NOSIG (No Significant Change) — no significant change expected during the next 2 hours.",
                    "NOSIG (No Significant Change) — indiki 2 sagadyň dowamynda howada düýpli üýtgeşme garaşylmaýar.",
                ),
            )

        if _RE_WIND.match(token):
            return cls._decode_wind_token(token, lang)
        if _RE_VAR_WIND.match(token):
            return cls._decode_var_wind_token(token, lang)
        if _RE_WS_ALT.match(token):
            return cls._decode_ws_alt_token(token, lang)
        if token == "CAVOK":
            return DecodedCodeItem(
                raw_code=token,
                category=pick(lang, "Видимость и облака", "Visibility & Clouds", "Görüş we bulutlar"),
                short_value=pick(lang, "Видимость ≥ 10 км, нет значимых облаков и явлений", "Visibility ≥ 10 km, no significant clouds or weather", "Görüş ≥ 10 km, möhim bulut we hadysa ýok"),
                full_explanation=pick(
                    lang,
                    "CAVOK (Ceiling And Visibility OK): видимость 10 км и более, отсутствуют облака ниже 1500 м (5000 ft) и CB/TCU, нет опасных явлений погоды.",
                    "CAVOK (Ceiling And Visibility OK): visibility ≥ 10 km, no cloud below 1500 m (5000 ft), no CB/TCU, and no significant weather.",
                    "CAVOK (Ceiling And Visibility OK): görüş ≥ 10 km, 1500 m (5000 ft) aşakda bulut ýok, CB/TCU we howply hadysa ýok.",
                ),
            )
        if _RE_VIS_M.match(token):
            return cls._decode_vis_m_token(token, lang)
        if _RE_VIS_SM.match(token):
            return cls._decode_vis_sm_token(token, lang)
        if _RE_RVR.match(token):
            return cls._decode_rvr_token(token, lang)
        if _RE_RWY_STATE.match(token):
            return cls._decode_rwy_state_token(token, lang)
        if _RE_CLOUD.match(token):
            return cls._decode_cloud_token(token, lang)
        if token in ("NSC", "SKC", "CLR", "NCD"):
            return cls._decode_sky_clear_token(token, lang)
        if _RE_TEMP_DEW.match(token):
            return cls._decode_temp_dew_token(token, lang)
        if _RE_TAF_TEMP.match(token):
            return cls._decode_taf_temp_token(token, lang)
        if _RE_QNH_HPA.match(token):
            return cls._decode_qnh_token(token, lang)
        if _RE_ALT_INHG.match(token):
            return cls._decode_alt_inhg_token(token, lang)
        if token == "NSW":
            return DecodedCodeItem(
                raw_code=token,
                category=pick(lang, "Явления погоды", "Weather Phenomena", "Howa hadysalary"),
                short_value=pick(lang, "Окончание особых явлений погоды", "Cessation of significant weather", "Möhim howa hadysalarynyň bes edilmegi"),
                full_explanation=pick(
                    lang,
                    "NSW (No Significant Weather) — прекращение ранее наблюдавшихся или прогнозировавшихся особых явлений погоды.",
                    "NSW (No Significant Weather) — cessation of previously reported or forecast weather phenomena.",
                    "NSW (No Significant Weather) — öň synlanan ýa-da çaklanylan aýratyn howa hadysalarynyň durmagy.",
                ),
            )
        if _RE_RECENT_WX.match(token):
            return cls._decode_recent_wx_token(token, lang)
        if _RE_WX.match(token):
            return cls._decode_wx_token(token, lang)

        return DecodedCodeItem(
            raw_code=token,
            category=pick(lang, "Доп. группа", "Extra Group", "Goşmaça topar"),
            short_value=token,
            full_explanation=pick(
                lang,
                f"{token} — специальная/дополнительная группа сводки (нестандартный или региональный код).",
                f"{token} — special/supplemental report group (non-standard or regional code).",
                f"{token} — ýörite ýa-da sebit goşmaça maglumat topary.",
            ),
        )

    @classmethod
    def _decode_wind_token(cls, token: str, lang: AppLanguage) -> DecodedCodeItem:
        m = _RE_WIND.match(token)
        assert m is not None
        d, spd_s, _, gst_s, unit = m.groups()
        spd = int(spd_s)
        gst = int(gst_s) if gst_s else None

        def to_kt(v: int) -> int:
            if unit == "MPS":
                return round(v / cls.KT_TO_MPS)
            if unit in ("KMH", "KPH"):
                return round(v * cls.KMH_TO_KT)
            return v

        spd_kt = to_kt(spd)
        spd_mps = round(spd_kt * cls.KT_TO_MPS)
        gst_kt = to_kt(gst) if gst is not None else None
        gst_mps = round(gst_kt * cls.KT_TO_MPS) if gst_kt is not None else None
        mps_u = "м/с" if lang == AppLanguage.RU else "m/s"

        if d == "000" and spd == 0:
            return DecodedCodeItem(
                raw_code=token,
                category=pick(lang, "Приземный ветер", "Surface Wind", "Ýerüsti şemal"),
                short_value=pick(lang, "Штиль (0 узлов / 0 м/с)", "Calm (0 kt / 0 m/s)", "Asuda (0 kt / 0 m/s)"),
                full_explanation=pick(lang, f"{token} — полный штиль у земли (скорость 0).", f"{token} — calm surface wind (speed 0).", f"{token} — ýer üstünde doly asudalyk (tizligi 0)."),
            )

        if d == "VRB":
            dir_lbl = pick(lang, "переменный по направлению (VRB)", "variable in direction (VRB)", "ugry üýtgeýän (VRB)")
            dir_short = "VRB"
        else:
            deg = int(d) % 360
            sector = cls._compass_sector(deg, lang)
            dir_lbl = pick(lang, f"из направления {d}° ({sector})", f"from {d}° ({sector})", f"{d}° ugrundan ({sector})")
            dir_short = f"{d}°"

        kt_word = pick(lang, "узлов", "kt", "kt")
        spd_lbl = f"{spd_kt} {kt_word} ({spd_mps} {mps_u})"
        gust_txt = ""
        if gst_kt is not None:
            gust_txt = pick(lang, f", порывы до {gst_kt} узлов ({gst_mps} м/с)", f", gusts up to {gst_kt} kt ({gst_mps} m/s)", f", {gst_kt} kt ({gst_mps} m/s) çenli güýçlenmeler")
        peak = gst_kt if gst_kt is not None else spd_kt
        sev = DecodedTokenSeverity.HAZARD if (peak >= 25 or spd_kt >= 20) else (DecodedTokenSeverity.CAUTION if peak >= 15 else DecodedTokenSeverity.NORMAL)
        short_g = f", G{gst_kt} kt" if gst_kt is not None else ""
        return DecodedCodeItem(
            raw_code=token,
            category=pick(lang, "Приземный ветер", "Surface Wind", "Ýerüsti şemal"),
            short_value=f"{dir_short} · {spd_lbl}{short_g}",
            full_explanation=pick(
                lang,
                f"{token} — ветер {dir_lbl}, средняя скорость {spd_lbl}{gust_txt} (исходно в {unit}).",
                f"{token} — wind {dir_lbl}, mean speed {spd_lbl}{gust_txt} (reported in {unit}).",
                f"{token} — şemal {dir_lbl}, ortaça tizligi {spd_lbl}{gust_txt} (asyl birligi {unit}).",
            ),
            severity=sev,
        )

    @classmethod
    def _decode_var_wind_token(cls, token: str, lang: AppLanguage) -> DecodedCodeItem:
        m = _RE_VAR_WIND.match(token)
        assert m is not None
        f_deg, t_deg = m.groups()
        return DecodedCodeItem(
            raw_code=token,
            category=pick(lang, "Сектор ветра", "Wind Sector", "Şemal sektory"),
            short_value=pick(lang, f"Меняется от {f_deg}° до {t_deg}°", f"Varies from {f_deg}° to {t_deg}°", f"{f_deg}°-dan {t_deg}°-a çenli üýtgeýär"),
            full_explanation=pick(
                lang,
                f"{token} — направление ветра неустойчивое и колеблется в секторе от {f_deg}° до {t_deg}°.",
                f"{token} — variable wind direction fluctuating between {f_deg}° and {t_deg}°.",
                f"{token} — şemalyň ugry durnuksyz bolup, {f_deg}° bilen {t_deg}° aralygynda üýtgeýär.",
            ),
            severity=DecodedTokenSeverity.CAUTION,
        )

    @classmethod
    def _decode_ws_alt_token(cls, token: str, lang: AppLanguage) -> DecodedCodeItem:
        m = _RE_WS_ALT.match(token)
        assert m is not None
        alt_ft = int(m.group(1)) * 100
        alt_m = round(alt_ft * cls.FEET_TO_METERS)
        d, spd, _, unit = m.group(2), m.group(3), m.group(4), m.group(5)
        mu = "м" if lang == AppLanguage.RU else "m"
        return DecodedCodeItem(
            raw_code=token,
            category=pick(lang, "Сдвиг ветра (LLWS)", "Wind Shear (LLWS)", "Şemal süýşmesi (LLWS)"),
            short_value=pick(lang, f"На {alt_ft} ft ({alt_m} {mu}): {d}° {spd} {unit}", f"At {alt_ft} ft ({alt_m} {mu}): {d}° {spd} {unit}", f"{alt_ft} ft ({alt_m} {mu}) belentlikde: {d}° {spd} {unit}"),
            full_explanation=pick(
                lang,
                f"{token} — неконвективный сдвиг ветра на высоте {alt_ft} футов ({alt_m} м): ветер {d}° скоростью {spd} {unit}.",
                f"{token} — low-level wind shear at {alt_ft} ft ({alt_m} m): wind {d}° at {spd} {unit}.",
                f"{token} — {alt_ft} ft ({alt_m} m) belentlikde şemal süýşmesi: şemal {d}°, tizligi {spd} {unit}.",
            ),
            severity=DecodedTokenSeverity.HAZARD,
        )

    @classmethod
    def _decode_vis_m_token(cls, token: str, lang: AppLanguage) -> DecodedCodeItem:
        m = _RE_VIS_M.match(token)
        assert m is not None
        meters = int(m.group(1))
        suf = m.group(2) or ""
        mu = "м" if lang == AppLanguage.RU else "m"
        kmu = "км" if lang == AppLanguage.RU else "km"
        if meters >= 9999:
            return DecodedCodeItem(
                raw_code=token,
                category=pick(lang, "Видимость (MOR)", "Visibility (MOR)", "Görüş (MOR)"),
                short_value=pick(lang, "10 км и более (отличная)", "10 km or more (good)", "10 km we ondan ýokary (gowy)"),
                full_explanation=pick(
                    lang,
                    f"{token} — преобладающая горизонтальная видимость у земли составляет 10 км и более.",
                    f"{token} — prevailing horizontal surface visibility is 10 km or more.",
                    f"{token} — ýer üstündäki agdyklyk edýän gorizontal görüş 10 km we ondan köp.",
                ),
            )
        dir_txt = ""
        if suf == "NDV":
            dir_txt = pick(lang, " (без направленности — датчик)", " (no directional variation — sensor)", " (ugur görkezmesiz — datçik)")
        elif suf:
            dir_txt = pick(lang, f" в направлении {suf}", f" towards {suf}", f" {suf} ugrunda")
        sev = DecodedTokenSeverity.HAZARD if meters < 1500 else (DecodedTokenSeverity.CAUTION if meters < 5000 else DecodedTokenSeverity.NORMAL)
        km_str = f" ({meters // 1000} {kmu})" if (meters >= 1000 and meters % 1000 == 0) else ""
        return DecodedCodeItem(
            raw_code=token,
            category=pick(lang, "Видимость (MOR)", "Visibility (MOR)", "Görüş (MOR)"),
            short_value=f"{meters} {mu}{km_str}{dir_txt}",
            full_explanation=pick(
                lang,
                f"{token} — горизонтальная метеорологическая оптическая дальность видимости равна {meters} метров{km_str}{dir_txt}.",
                f"{token} — prevailing horizontal visibility (MOR) is {meters} meters{km_str}{dir_txt}.",
                f"{token} — gorizontal meteorologik görüş aralygy {meters} metr{km_str}{dir_txt}.",
            ),
            severity=sev,
        )

    @classmethod
    def _decode_vis_sm_token(cls, token: str, lang: AppLanguage) -> DecodedCodeItem:
        clean = token[:-2]
        qual = pick(lang, "более ", "more than ", "ýokary: ") if clean.startswith("P") else (pick(lang, "менее ", "less than ", "pes: ") if clean.startswith("M") else "")
        val_s = clean.lstrip("PM")
        if "/" in val_s:
            p = val_s.split("/")
            miles = float(p[0]) / max(1.0, float(p[1]))
        else:
            miles = float(val_s or 0)
        approx_m = round(miles * 1609.34)
        sev = DecodedTokenSeverity.HAZARD if approx_m < 1500 else (DecodedTokenSeverity.CAUTION if approx_m < 5000 else DecodedTokenSeverity.NORMAL)
        mu = "м" if lang == AppLanguage.RU else "m"
        return DecodedCodeItem(
            raw_code=token,
            category=pick(lang, "Видимость (SM)", "Visibility (SM)", "Görüş (SM)"),
            short_value=pick(lang, f"{qual}{val_s} миль (~{approx_m} {mu})", f"{qual}{val_s} SM (~{approx_m} {mu})", f"{qual}{val_s} SM (~{approx_m} {mu})"),
            full_explanation=pick(
                lang,
                f"{token} — горизонтальная видимость составляет {qual}{val_s} статутных миль (примерно {approx_m} метров).",
                f"{token} — horizontal visibility is {qual}{val_s} statute miles (approx. {approx_m} meters).",
                f"{token} — gorizontal görüş {qual}{val_s} statut mil (takmynan {approx_m} metr).",
            ),
            severity=sev,
        )

    @classmethod
    def _decode_rvr_token(cls, token: str, lang: AppLanguage) -> DecodedCodeItem:
        m = _RE_RVR.match(token)
        assert m is not None
        rwy, p1c, v1s, p2c, v2s, trc = m.groups()
        more_s = pick(lang, "более ", "more than ", "köp ")
        less_s = pick(lang, "менее ", "less than ", "az ")
        mu = "м" if lang == AppLanguage.RU else "m"
        p1 = more_s if p1c == "P" else (less_s if p1c == "M" else "")
        v1 = int(v1s)
        trend_map = {
            "U": pick(lang, ", тенденция к росту (U)", ", upward trend (U)", ", ýokarlanma tendensiýasy (U)"),
            "D": pick(lang, ", тенденция к падению (D)", ", downward trend (D)", ", peselme tendensiýasy (D)"),
            "N": pick(lang, ", без изменений (N)", ", no distinct change (N)", ", üýtgewsiz (N)"),
        }
        trend = trend_map.get(trc or "", "")
        if v2s:
            p2 = more_s if p2c == "P" else (less_s if p2c == "M" else "")
            rng = pick(lang, f"от {p1}{v1} {mu} до {p2}{v2s} {mu}", f"varying {p1}{v1} {mu} to {p2}{v2s} {mu}", f"{p1}{v1} {mu} - {p2}{v2s} {mu}")
        else:
            rng = f"{p1}{v1} {mu}"
        sev = DecodedTokenSeverity.HAZARD if v1 < 550 else (DecodedTokenSeverity.CAUTION if v1 < 1200 else DecodedTokenSeverity.NORMAL)
        rl = pick(lang, "ВПП", "RWY", "UGZ")
        return DecodedCodeItem(
            raw_code=token,
            category=pick(lang, "Видимость на ВПП (RVR)", "Runway Visual Range (RVR)", "UGZ görüş aralygy (RVR)"),
            short_value=f"{rl} {rwy}: {rng}",
            full_explanation=pick(lang, f"{token} — дальность видимости на ВПП {rwy} равна {rng}{trend}.", f"{token} — runway visual range on RWY {rwy} is {rng}{trend}.", f"{token} — UGZ {rwy} zolagyndaky görüş {rng}{trend}."),
            severity=sev,
        )

    @classmethod
    def _decode_rwy_state_token(cls, token: str, lang: AppLanguage) -> DecodedCodeItem:
        m = _RE_RWY_STATE.match(token)
        assert m is not None
        rwy_raw, st_code, fr_s = m.groups()
        rl = pick(lang, "ВПП", "RWY", "UGZ")
        if rwy_raw == "88":
            rwy_desc = pick(lang, "для всех ВПП", "all runways", "ähli UGZ-ler üçin")
        elif rwy_raw == "99":
            rwy_desc = pick(lang, "повтор отчёта ВПП", "repetition of previous report", "öňki maglumatyň gaýtalanmagy")
        else:
            rwy_desc = f"{rl} {rwy_raw}"

        if fr_s == "//":
            fr_desc = pick(lang, "сцепление не измерялось", "friction not measured", "sürtülme ölçenmedi")
        else:
            code = int(fr_s)
            if 10 <= code <= 90:
                qual = cls._braking_quality(code, lang)
                fr_desc = pick(lang, f"КСц {code/100:.2f} ({qual})", f"friction {code/100:.2f} ({qual})", f"sürtülme {code/100:.2f} ({qual})")
            elif code == 91:
                fr_desc = pick(lang, "торможение плохое (0.25)", "braking action poor (0.25)", "tormozlama erbet (0.25)")
            elif code == 92:
                fr_desc = pick(lang, "торможение ниже среднего (0.28)", "braking medium-poor (0.28)", "tormozlama ortadan pes (0.28)")
            elif code == 93:
                fr_desc = pick(lang, "торможение среднее (0.33)", "braking action medium (0.33)", "tormozlama ortaça (0.33)")
            elif code == 94:
                fr_desc = pick(lang, "торможение выше среднего (0.38)", "braking medium-good (0.38)", "tormozlama ortadan gowy (0.38)")
            elif code == 95:
                fr_desc = pick(lang, "торможение хорошее (0.45)", "braking action good (0.45)", "tormozlama gowy (0.45)")
            else:
                fr_desc = pick(lang, f"код сцепления {fr_s}", f"braking code {fr_s}", f"sürtülme kody {fr_s}")

        if st_code == "CLRD":
            return DecodedCodeItem(
                raw_code=token,
                category=pick(lang, "Состояние ВПП", "Runway State", "UGZ ýagdaýy"),
                short_value=pick(lang, f"{rwy_desc} чистая · {fr_desc}", f"{rwy_desc} cleared · {fr_desc}", f"{rwy_desc} arassa · {fr_desc}"),
                full_explanation=pick(lang, f"{token} — покрытие {rwy_desc} очищено/сухое (CLRD), {fr_desc}.", f"{token} — {rwy_desc} surface cleared/dry (CLRD), {fr_desc}.", f"{token} — {rwy_desc} örtügi arassalandy/gury (CLRD), {fr_desc}."),
            )

        dep_map = {
            "0": pick(lang, "чисто и сухо", "clear and dry", "arassa we gury"),
            "1": pick(lang, "влажно", "damp", "çygly"),
            "2": pick(lang, "мокро или лужи", "wet or water patches", "öl ýa-da gölçeli"),
            "3": pick(lang, "иней или изморозь", "rime or frost", "gyraw"),
            "4": pick(lang, "сухой снег", "dry snow", "gury gar"),
            "5": pick(lang, "мокрый снег", "wet snow", "öl gar"),
            "6": pick(lang, "слякоть", "slush", "palçykly gar"),
            "7": pick(lang, "лёд", "ice", "buz"),
            "8": pick(lang, "уплотнённый снег", "compacted snow", "dykyzlanan gar"),
            "9": pick(lang, "замёрзшие колеи", "frozen ruts", "doňan oýluklar"),
        }
        deposit = dep_map.get(st_code[0], pick(lang, "не сообщается", "not reported", "habar berilmeýär"))
        sev = DecodedTokenSeverity.HAZARD if st_code[0] in ("6", "7", "8", "9") else DecodedTokenSeverity.NORMAL
        return DecodedCodeItem(
            raw_code=token,
            category=pick(lang, "Состояние ВПП", "Runway State", "UGZ ýagdaýy"),
            short_value=f"{rwy_desc}: {deposit} · {fr_desc}",
            full_explanation=pick(lang, f"{token} — {rwy_desc}: покрытие «{deposit}», {fr_desc}.", f"{token} — {rwy_desc}: deposit '{deposit}', {fr_desc}.", f"{token} — {rwy_desc}: örtük görnüşi «{deposit}», {fr_desc}."),
            severity=sev,
        )

    @classmethod
    def _decode_cloud_token(cls, token: str, lang: AppLanguage) -> DecodedCodeItem:
        m = _RE_CLOUD.match(token)
        assert m is not None
        cover, h_code, mod = m.group(1), m.group(2), m.group(3) or ""
        cover_map = {
            "FEW": pick(lang, "Незначительная (1–2 октанта)", "Few clouds (1–2 oktas)", "Az bulutly (1–2 oktant)"),
            "SCT": pick(lang, "Рассеянная (3–4 октанта)", "Scattered clouds (3–4 oktas)", "Dagynyk bulutly (3–4 oktant)"),
            "BKN": pick(lang, "Разорванная (5–7 октантов)", "Broken clouds (5–7 oktas)", "Üzlem-üzlem (5–7 oktant)"),
            "OVC": pick(lang, "Сплошная (8 октантов)", "Overcast (8 oktas)", "Bütinleý bulutly (8 oktant)"),
            "VV": pick(lang, "Вертикальная видимость (небо скрыто)", "Vertical visibility (sky obscured)", "Wertikal görüş (asman ýapyk)"),
        }
        cover_txt = cover_map.get(cover, cover)
        if h_code.isdigit():
            h_ft = int(h_code) * 100
            h_m = round(h_ft * cls.FEET_TO_METERS)
            alt_txt = pick(lang, f"на высоте {h_ft} ft (~{h_m} м)", f"at {h_ft} ft (~{h_m} m)", f"{h_ft} ft (~{h_m} m) belentlikde")
            h_short = f"{h_ft} ft (~{h_m}m)"
        else:
            h_ft = None
            alt_txt = pick(lang, "высота не измерена (///)", "height unmeasured (///)", "beýikligi ölçenmedi (///)")
            h_short = "///"

        mod_txt = ""
        if mod == "CB":
            mod_txt = pick(lang, ", кучево-дождевая (CB — гроза/турбулентность)", ", Cumulonimbus (CB — thunderstorm/turbulence)", ", ýyldyrym buludy (CB — ýyldyrym/turbulentlik)")
        elif mod == "TCU":
            mod_txt = pick(lang, ", мощно-кучевая (TCU)", ", Towering Cumulus (TCU)", ", güýçli topbak bulut (TCU)")

        sev = DecodedTokenSeverity.NORMAL
        if mod == "CB" or (cover in ("BKN", "OVC", "VV") and h_ft is not None and h_ft <= 1000):
            sev = DecodedTokenSeverity.HAZARD
        elif (cover in ("BKN", "OVC", "VV") and h_ft is not None and h_ft <= 2000) or mod == "TCU":
            sev = DecodedTokenSeverity.CAUTION

        return DecodedCodeItem(
            raw_code=token,
            category=pick(lang, "Облачность", "Clouds", "Bulutlylyk"),
            short_value=f"{cover}: {h_short} {mod}".strip(),
            full_explanation=f"{token} — {cover_txt} {alt_txt}{mod_txt}.",
            severity=sev,
        )

    @classmethod
    def _decode_sky_clear_token(cls, token: str, lang: AppLanguage) -> DecodedCodeItem:
        expl_map = {
            "NSC": pick(lang, "NSC (No Significant Cloud) — значимая облачность ниже 1500 м (5000 ft) отсутствует, нет CB/TCU.", "NSC (No Significant Cloud) — no clouds below 1500 m (5000 ft) and no CB/TCU.", "NSC (No Significant Cloud) — 1500 m (5000 ft) aşakda möhim bulut we CB/TCU ýok."),
            "SKC": pick(lang, "SKC (Sky Clear) — ясное небо, облаков нет (0 октантов).", "SKC (Sky Clear) — sky completely clear (0 oktas).", "SKC (Sky Clear) — asman doly açyk, bulut ýok (0 oktant)."),
            "CLR": pick(lang, "CLR (Clear) — автостанция не зафиксировала облаков ниже 12 000 ft.", "CLR (Clear) — automated station detects no clouds below 12,000 ft.", "CLR (Clear) — awtomat stansiýa 12 000 ft aşakda bulut tapmady."),
            "NCD": pick(lang, "NCD (No Cloud Detected) — автоматическим датчиком облачность не обнаружена.", "NCD (No Cloud Detected) — automated sensor detects no cloud.", "NCD (No Cloud Detected) — awtomat sensor bulut tapmady."),
        }
        return DecodedCodeItem(
            raw_code=token,
            category=pick(lang, "Облачность", "Clouds", "Bulutlylyk"),
            short_value=pick(lang, "Ясно / без значимой облачности", "Clear / no significant cloud", "Açyk / möhim bulut ýok"),
            full_explanation=expl_map.get(token, token),
        )

    @classmethod
    def _decode_temp_dew_token(cls, token: str, lang: AppLanguage) -> DecodedCodeItem:
        m = _RE_TEMP_DEW.match(token)
        assert m is not None
        t = cls._parse_signed_temp(m.group(1))
        dp = cls._parse_signed_temp(m.group(2))
        ts = cls._fmt_c(t) if t is not None else "//"
        ds = cls._fmt_c(dp) if dp is not None else "//"
        spread = (t - dp) if (t is not None and dp is not None) else None
        if spread is not None and spread <= 2:
            snote = pick(lang, f" (дефицит {spread} °C — высокая влажность, риск тумана)", f" (spread {spread} °C — high humidity, fog risk)", f" (aralyk {spread} °C — ýokary çyglylyk, duman howpy)")
            sev = DecodedTokenSeverity.CAUTION
        elif spread is not None:
            snote = pick(lang, f" (дефицит точки росы {spread} °C)", f" (dew point spread {spread} °C)", f" (çyglylyk nokadynyň aralygy {spread} °C)")
            sev = DecodedTokenSeverity.NORMAL
        else:
            snote = ""
            sev = DecodedTokenSeverity.NORMAL
        return DecodedCodeItem(
            raw_code=token,
            category=pick(lang, "Температура / Точка росы", "Temperature / Dew Point", "Temperatura / Çyglylyk"),
            short_value=f"T {ts} · DP {ds}",
            full_explanation=pick(lang, f"{token} — температура воздуха {ts}, точка росы {ds}{snote}.", f"{token} — air temperature {ts}, dew point {ds}{snote}.", f"{token} — howanyň temperaturasy {ts}, çyglylyk nokady {ds}{snote}."),
            severity=sev,
        )

    @classmethod
    def _decode_taf_temp_token(cls, token: str, lang: AppLanguage) -> DecodedCodeItem:
        m = _RE_TAF_TEMP.match(token)
        assert m is not None
        is_max = m.group(1) == "TX"
        t = cls._parse_signed_temp(m.group(2))
        d, hh = m.group(3), m.group(4)
        lbl = pick(lang, "Максимальная", "Maximum", "Iň ýokary") if is_max else pick(lang, "Минимальная", "Minimum", "Iň pes")
        ts = cls._fmt_c(t) if t is not None else "--"
        return DecodedCodeItem(
            raw_code=token,
            category=pick(lang, "Прогноз температуры (TAF)", "Temperature Forecast (TAF)", "Temperatura çaklamasy (TAF)"),
            short_value=f"{lbl} {ts} ({d} {hh}:00Z)",
            full_explanation=pick(lang, f"{token} — прогнозируемая температура ({lbl.lower()}) {ts} к {hh}:00 UTC {d}-го числа.", f"{token} — forecast {lbl.lower()} air temperature of {ts} by {hh}:00 UTC on day {d}.", f"{token} — aýyň {d}-inde {hh}:00 UTC töweregi garaşylýan temperatura ({lbl.lower()}): {ts}."),
        )

    @classmethod
    def _decode_qnh_token(cls, token: str, lang: AppLanguage) -> DecodedCodeItem:
        hpa = int(token[1:])
        inhg = hpa * 0.029529983
        mmhg = round(hpa * 0.75006168)
        hu = pick(lang, "гПа", "hPa", "gPa")
        return DecodedCodeItem(
            raw_code=token,
            category=pick(lang, "Давление QNH", "QNH Pressure", "QNH basyşy"),
            short_value=f"{hpa} {hu} · {inhg:.2f} inHg",
            full_explanation=pick(
                lang,
                f"{token} — приведённое к уровню моря давление QNH = {hpa} гПа ({inhg:.2f} дюймов рт. ст. / {mmhg} мм рт. ст.).",
                f"{token} — sea-level pressure QNH = {hpa} hPa ({inhg:.2f} inHg / {mmhg} mmHg).",
                f"{token} — deňiz derejesine getirilen QNH basyşy = {hpa} gPa ({inhg:.2f} inHg / {mmhg} mm s.s.).",
            ),
        )

    @classmethod
    def _decode_alt_inhg_token(cls, token: str, lang: AppLanguage) -> DecodedCodeItem:
        inhg = int(token[1:]) / 100.0
        hpa = round(inhg / 0.029529983)
        mmhg = round(hpa * 0.75006168)
        hu = pick(lang, "гПа", "hPa", "gPa")
        return DecodedCodeItem(
            raw_code=token,
            category=pick(lang, "Давление (Altimeter)", "Altimeter Setting", "Basyş (Altimeter)"),
            short_value=f"{inhg:.2f} inHg · {hpa} {hu}",
            full_explanation=pick(
                lang,
                f"{token} — установка высотомера QNH = {inhg:.2f} inHg (эквивалент {hpa} гПа / {mmhg} мм рт. ст.).",
                f"{token} — altimeter setting QNH = {inhg:.2f} inHg (equivalent to {hpa} hPa / {mmhg} mmHg).",
                f"{token} — belentlik ölçeýjiniň QNH sazlamasy = {inhg:.2f} inHg ({hpa} gPa / {mmhg} mm s.s.).",
            ),
        )

    @classmethod
    def _decode_wx_token(cls, token: str, lang: AppLanguage) -> DecodedCodeItem:
        desc, haz = cls._decode_wx_plain(token, lang)
        return DecodedCodeItem(
            raw_code=token,
            category=pick(lang, "Явления погоды", "Weather Phenomena", "Howa hadysalary"),
            short_value=desc,
            full_explanation=f"{token} — {desc}.",
            severity=DecodedTokenSeverity.HAZARD if haz else DecodedTokenSeverity.CAUTION,
        )

    @classmethod
    def _decode_recent_wx_token(cls, token: str, lang: AppLanguage) -> DecodedCodeItem:
        inner = token[2:]
        desc, haz = cls._decode_wx_plain(inner, lang)
        pref = pick(lang, "Недавно:", "Recent:", "Ýaňy-ýakynda:")
        return DecodedCodeItem(
            raw_code=token,
            category=pick(lang, "Недавняя погода", "Recent Weather", "Ýaňy-ýakyndaky howa"),
            short_value=f"{pref} {desc}",
            full_explanation=pick(lang, f"{token} — недавнее (окончившееся до сводки) явление: {desc}.", f"{token} — recent weather (ended before report): {desc}.", f"{token} — maglumatdan öň tamamlanan howa hadysasy: {desc}."),
            severity=DecodedTokenSeverity.CAUTION if haz else DecodedTokenSeverity.NORMAL,
        )

    @classmethod
    def _decode_remark_token(cls, token: str, lang: AppLanguage) -> DecodedCodeItem:
        m = _RE_QFE_RMK.match(token)
        if m:
            raw_p = int(m.group(1))
            if raw_p < 900:
                hpa = round(raw_p / 0.750062)
                desc = pick(lang, f"QFE = {raw_p} мм рт. ст. (~{hpa} гПа)", f"QFE = {raw_p} mmHg (~{hpa} hPa)", f"QFE = {raw_p} mm s.s. (~{hpa} gPa)")
            else:
                mm = round(raw_p * 0.750062)
                desc = pick(lang, f"QFE = {raw_p} гПа ({mm} мм рт. ст.)", f"QFE = {raw_p} hPa ({mm} mmHg)", f"QFE = {raw_p} gPa ({mm} mm s.s.)")
            return DecodedCodeItem(
                raw_code=token,
                category=pick(lang, "Ремарка QFE", "QFE Remark", "QFE bellik"),
                short_value=desc,
                full_explanation=pick(lang, f"{token} — местное давление на аэродроме: {desc}.", f"{token} — local aerodrome pressure: {desc}.", f"{token} — aerodromyň ýerli basyşy: {desc}."),
            )
        if token == "NOSIG":
            return DecodedCodeItem(raw_code=token, category=pick(lang, "Ремарка / Тренд", "Remark / Trend", "Bellik / Trend"), short_value=pick(lang, "Без существенных изменений", "No significant change", "Düýpli üýtgeşme ýok"), full_explanation=pick(lang, "NOSIG — значительных изменений в ближайшие 2 часа не ожидается.", "NOSIG — no significant weather changes expected in next 2 hours.", "NOSIG — indiki 2 sagatda düýpli üýtgeşme garaşylmaýar."))
        if token == "AO1":
            return DecodedCodeItem(raw_code=token, category=pick(lang, "Ремарка станции", "Station Remark", "Stansiýa belligi"), short_value=pick(lang, "Автостанция без датчика осадков", "Auto station w/o precip discriminator", "Ygal datçiksiz awtomat stansiýa"), full_explanation=pick(lang, "AO1 — автоматическая станция без дискриминатора осадков.", "AO1 — automated weather station without precipitation discriminator.", "AO1 — ygal görnüşini saýgarmaýan awtomat stansiýa."))
        if token == "AO2":
            return DecodedCodeItem(raw_code=token, category=pick(lang, "Ремарка станции", "Station Remark", "Stansiýa belligi"), short_value=pick(lang, "Автостанция с датчиком осадков", "Auto station with precip discriminator", "Ygal datçikli awtomat stansiýa"), full_explanation=pick(lang, "AO2 — автоматическая станция с определением типа осадков (дождь/снег).", "AO2 — automated weather station with precipitation discriminator.", "AO2 — ygal görnüşini (ýagyş/gar) kesgitleýji datçikli awtomat stansiýa."))
        return DecodedCodeItem(
            raw_code=token,
            category=pick(lang, "Ремарка", "Remark", "Bellik"),
            short_value=token,
            full_explanation=pick(lang, f"{token} — дополнительная группа раздела ремарок (RMK).", f"{token} — supplemental group in remarks (RMK) section.", f"{token} — bellikler (RMK) bölüminiň goşmaça topary."),
        )

    @classmethod
    def _decode_wx_plain(cls, token: str, lang: AppLanguage) -> Tuple[str, bool]:
        rest = token
        intensity = ""
        if rest.startswith("+"):
            rest = rest[1:]
            intensity = pick(lang, "Сильные/интенсивные: ", "Heavy/intense: ", "Güýçli: ")
        elif rest.startswith("-"):
            rest = rest[1:]
            intensity = pick(lang, "Слабые: ", "Light: ", "Gowşak: ")
        elif rest.startswith("VC"):
            rest = rest[2:]
            intensity = pick(lang, "В окрестностях: ", "In vicinity: ", "Töwerekde: ")

        desc_map = {
            "TS": pick(lang, "гроза с осадками: ", "thunderstorm with: ", "ygal bilen ýyldyrym: "),
            "SH": pick(lang, "ливневые: ", "showers of: ", "çabga: "),
            "FZ": pick(lang, "переохлаждённые (обледенение): ", "freezing (icing hazard): ", "doňýan (buzlama): "),
            "BL": pick(lang, "низовой перенос / метель: ", "blowing: ", "syryndy / tüweleý: "),
            "DR": pick(lang, "поземок: ", "low drifting: ", "pes syryndy: "),
            "MI": pick(lang, "поземный: ", "shallow: ", "ýerýüzleý: "),
            "BC": pick(lang, "клочья: ", "patches of: ", "bölek-bölek: "),
            "PR": pick(lang, "частичный: ", "partial: ", "bölekleýin: "),
        }
        descriptor = ""
        if rest[:2] in desc_map:
            descriptor = desc_map[rest[:2]]
            rest = rest[2:]

        phen_map = {
            "RA": pick(lang, "дождь", "rain", "ýagyş"),
            "SN": pick(lang, "снег", "snow", "gar"),
            "DZ": pick(lang, "морось", "drizzle", "çisňi"),
            "SG": pick(lang, "снежные зёрна", "snow grains", "gar dänejikleri"),
            "IC": pick(lang, "ледяные иглы", "ice crystals", "buz iňňeleri"),
            "PL": pick(lang, "ледяной дождь", "ice pellets", "buz ýagşy"),
            "GR": pick(lang, "град", "hail", "doly"),
            "GS": pick(lang, "мелкий град", "small hail", "ownuk doly"),
            "UP": pick(lang, "неопознанные осадки", "unknown precipitation", "näbelli ygal"),
            "FG": pick(lang, "туман", "fog", "duman"),
            "BR": pick(lang, "дымка", "mist", "ýeňil duman"),
            "HZ": pick(lang, "мгла", "haze", "gury duman"),
            "FU": pick(lang, "дым", "smoke", "tüsse"),
            "VA": pick(lang, "вулканический пепел", "volcanic ash", "wulkan küli"),
            "DU": pick(lang, "пыль", "dust", "tozan"),
            "SA": pick(lang, "песок", "sand", "çäge"),
            "PY": pick(lang, "водяная пыль", "spray", "suw syçrantgysy"),
            "PO": pick(lang, "пыльные вихри", "dust whirls", "tozan burulganlary"),
            "SQ": pick(lang, "шквал", "squall", "tupan"),
            "FC": pick(lang, "смерч", "funnel cloud / tornado", "tüweleý sütüni"),
            "SS": pick(lang, "песчаная буря", "sandstorm", "çäge harasady"),
            "DS": pick(lang, "пыльная буря", "duststorm", "tozan harasady"),
        }
        parts: List[str] = []
        while len(rest) >= 2:
            chunk, rest = rest[:2], rest[2:]
            parts.append(phen_map.get(chunk, chunk))
        conj = pick(lang, " и ", " and ", " we ")
        body = descriptor.rstrip(": ") if (not parts and descriptor) else (descriptor + conj.join(parts)).rstrip(": ")
        txt = (intensity + body).strip()
        if txt:
            txt = txt[0].upper() + txt[1:]
        is_haz = any(k in token for k in ("TS", "FZ", "FG", "GR", "SQ", "SS", "DS", "FC")) or token.startswith("+")
        return txt, is_haz

    @classmethod
    def _build_plain_summary_paragraph(
        cls,
        msg_type: str,
        items: List[DecodedCodeItem],
        lang: AppLanguage,
    ) -> str:
        if not items:
            return pick(lang, "Нет данных для расшифровки.", "No data to decode.", "Dekoderlemek üçin maglumat ýok.")

        cat_ap = pick(lang, "Аэродром", "Aerodrome", "Aerodrom")
        cat_tm = pick(lang, "Дата и время", "Date & Time", "Sene we wagt")
        cat_per = pick(lang, "Период действия", "Validity Period", "Güýç möhleti")
        cat_wnd = pick(lang, "Приземный ветер", "Surface Wind", "Ýerüsti şemal")
        cat_vis = pick(lang, "Видимость", "Visibility", "Görüş")
        cat_wx = pick(lang, "Явления погоды", "Weather Phenomena", "Howa hadysalary")
        cat_cld = pick(lang, "Облачность", "Clouds", "Bulutlylyk")
        cat_tmp = pick(lang, "Температура", "Temperature", "Temperatura")
        cat_chg = pick(lang, "Группа изменений", "Change Group", "Üýtgeşme topary")
        cat_fm = pick(lang, "Смена с времени", "From Time", "Wagtdan başlap")

        sentences: List[str] = []
        ap = next((it.short_value for it in items if it.category.startswith(cat_ap)), None)
        tm = next((it.short_value for it in items if it.category.startswith(cat_tm)), None)
        for_prep = pick(lang, "для", "for", "üçin")
        hdr_parts = [
            pick(lang, "Прогноз TAF", "TAF Forecast", "TAF Çaklamasy") if msg_type == "TAF"
            else pick(lang, f"Фактическая сводка {msg_type}", f"Actual {msg_type} report", f"Hakyky {msg_type} maglumaty")
        ]
        if ap:
            hdr_parts.append(f"{ap} boýunça" if lang == AppLanguage.TK else f"{for_prep} {ap}")
        if tm:
            hdr_parts.append(f"({tm})")
        sentences.append(" ".join(hdr_parts) + ".")

        per = next((it for it in items if it.category.startswith(cat_per)), None)
        if per:
            sentences.append(f"{pick(lang, 'Срок действия:', 'Forecast validity:', 'Çaklama möhleti:')} {per.short_value}.")
        wnd = next((it for it in items if it.category.startswith(cat_wnd)), None)
        if wnd:
            sentences.append(f"{pick(lang, 'Ветер:', 'Wind:', 'Şemal:')} {wnd.short_value}.")
        vis = next((it for it in items if it.category.startswith(cat_vis)), None)
        if vis:
            sentences.append(f"{pick(lang, 'Видимость:', 'Visibility:', 'Görüş:')} {vis.short_value}.")
        wxs = [it.short_value for it in items if it.category == cat_wx]
        if wxs:
            sentences.append(f"{pick(lang, 'Явления:', 'Weather:', 'Hadysalar:')} {'; '.join(wxs)}.")
        clds = [it.short_value for it in items if it.category == cat_cld]
        if clds:
            sentences.append(f"{pick(lang, 'Облачность:', 'Clouds:', 'Bulutlylyk:')} {'; '.join(clds)}.")
        tmp = next((it for it in items if it.category.startswith(cat_tmp)), None)
        if tmp:
            sentences.append(f"{pick(lang, 'Температура и точка росы:', 'Temp & dew point:', 'Temperatura we çyglylyk:')} {tmp.short_value}.")
        prs = next((it for it in items if it.category.startswith(("Давление QNH", "QNH", "Давление (", "Altimeter", "Basyş"))), None)
        if prs:
            sentences.append(f"{pick(lang, 'Давление:', 'Pressure:', 'Basyş:')} {prs.short_value}.")
        chg_cnt = sum(1 for it in items if it.category == cat_chg or it.category.startswith(cat_fm))
        if chg_cnt > 0:
            sentences.append(pick(lang, f"В прогнозе групп изменения условий: {chg_cnt}.", f"Change groups included in forecast: {chg_cnt}.", f"Çaklamada görkezilen üýtgeşme toparlary: {chg_cnt}."))
        if any(it.raw_code == "NOSIG" for it in items):
            sentences.append(pick(lang, "В ближайшие 2 часа значительных изменений не ожидается (NOSIG).", "No significant changes expected within next 2 hours (NOSIG).", "Indiki 2 sagatda düýpli üýtgeşme garaşylmaýar (NOSIG)."))
        return " ".join(sentences)

    @staticmethod
    def _parse_signed_temp(raw: str) -> Optional[int]:
        if raw == "//":
            return None
        if raw.startswith("M"):
            return -int(raw[1:]) if raw[1:].isdigit() else None
        return int(raw) if raw.isdigit() else None

    @staticmethod
    def _fmt_c(t: int) -> str:
        return f"+{t} °C" if t > 0 else f"{t} °C"

    @staticmethod
    def _compass_sector(deg: int, lang: AppLanguage) -> str:
        n = deg % 360
        if n < 23 or n >= 338:
            return pick(lang, "северный", "northerly", "demirgazyk")
        if n < 68:
            return pick(lang, "северо-восточный", "northeasterly", "demirgazyk-gündogar")
        if n < 113:
            return pick(lang, "восточный", "easterly", "gündogar")
        if n < 158:
            return pick(lang, "юго-восточный", "southeasterly", "günorta-gündogar")
        if n < 203:
            return pick(lang, "южный", "southerly", "günorta")
        if n < 248:
            return pick(lang, "юго-западный", "southwesterly", "günorta-günbatar")
        if n < 293:
            return pick(lang, "западный", "westerly", "günbatar")
        return pick(lang, "северо-западный", "northwesterly", "demirgazyk-günbatar")

    @staticmethod
    def _braking_quality(code: int, lang: AppLanguage) -> str:
        if code >= 40:
            return pick(lang, "хорошее торможение", "good braking", "gowy tormozlama")
        if code >= 36:
            return pick(lang, "от среднего к хорошему", "medium to good", "ortadan gowy")
        if code >= 30:
            return pick(lang, "среднее торможение", "medium braking", "ortaça tormozlama")
        if code >= 26:
            return pick(lang, "от плохого к среднему", "medium to poor", "erbetden orta")
        return pick(lang, "плохое торможение", "poor braking", "erbet tormozlama")
