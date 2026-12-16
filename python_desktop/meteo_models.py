"""
Data models, themes, localization (RU / EN / TK), and Aerodrome Catalog
for Meteotablo Python Desktop Edition.
"""
from __future__ import annotations

from dataclasses import dataclass, field
from enum import Enum
import sys
from typing import Dict, List, Optional, Tuple


APP_TITLE = "Meteotablo"
APP_VERSION = "2.5.0"
AUTHOR_NAME = "Allanur Saparow"
AUTHOR_HANDLE = "@Allanur1995"
AUTHOR_EMAIL = "allanur.saparow9509@gmail.com"
COPYRIGHT_YEAR = "2026"
COPYRIGHT_LINE = f"© {COPYRIGHT_YEAR} {AUTHOR_NAME} ({AUTHOR_HANDLE})"

UI_FONT = "Segoe UI" if sys.platform == "win32" else "DejaVu Sans"
MONO_FONT = "Consolas" if sys.platform == "win32" else "DejaVu Sans Mono"


def author_ownership_notice(lang: "AppLanguage") -> str:
    if lang == AppLanguage.EN:
        return (
            f"Developer & Rights Holder: {AUTHOR_NAME} ({AUTHOR_HANDLE}). "
            "Unauthorized renaming, removal of author attribution, or redistribution under another name is prohibited."
        )
    if lang == AppLanguage.TK:
        return (
            f"Dörediji we hukuk eýesi: {AUTHOR_NAME} ({AUTHOR_HANDLE}). "
            "Awtoryň adyny pozmak, programmanyň adyny üýtgetmek we başga at bilen ýaýratmak gadagandyr."
        )
    return (
        f"Разработчик и правообладатель: {AUTHOR_NAME} ({AUTHOR_HANDLE}). "
        "Несанкционированное переименование, удаление сведений об авторе и распространение под чужим именем запрещены."
    )


class AppLanguage(str, Enum):
    RU = "RU"
    EN = "EN"
    TK = "TK"

    def next(self) -> "AppLanguage":
        order = [AppLanguage.RU, AppLanguage.EN, AppLanguage.TK]
        return order[(order.index(self) + 1) % len(order)]


def pick(lang: AppLanguage, ru: str, en: str, tk: str) -> str:
    if lang == AppLanguage.EN:
        return en
    if lang == AppLanguage.TK:
        return tk
    return ru


class CockpitThemeMode(str, Enum):
    DAY = "day"
    NIGHT_DARK_BLUE = "night_dark_blue"
    NIGHT_RED = "night_red"

    def next(self) -> "CockpitThemeMode":
        order = [CockpitThemeMode.DAY, CockpitThemeMode.NIGHT_DARK_BLUE, CockpitThemeMode.NIGHT_RED]
        return order[(order.index(self) + 1) % len(order)]

    def label(self, lang: AppLanguage) -> str:
        if self == CockpitThemeMode.DAY:
            return pick(lang, "День", "Day", "Gündiz")
        if self == CockpitThemeMode.NIGHT_DARK_BLUE:
            return pick(lang, "Ночь (Синяя)", "Night Blue", "Gije (Gök)")
        return pick(lang, "Ночь (Красная)", "Night Red", "Gije (Gyzyl)")


@dataclass(frozen=True)
class ThemePalette:
    bg: str
    surface: str
    field_bg: str
    secondary_field_bg: str
    border: str
    border_strong: str
    text_primary: str
    text_secondary: str
    text_muted: str
    accent_cyan: str
    metar_amber: str
    positive_green: str
    negative_red: str
    button_bg: str
    button_active_bg: str
    wind_arrow: str
    runway_fill: str
    runway_stroke: str
    compass_stroke: str
    status_bg: str
    outer_frame: str


PALETTES: Dict[CockpitThemeMode, ThemePalette] = {
    CockpitThemeMode.DAY: ThemePalette(
        bg="#D5DAE1",
        surface="#F3F5F8",
        field_bg="#FFFFFF",
        secondary_field_bg="#E7EBF0",
        border="#8C96A4",
        border_strong="#525D6B",
        text_primary="#0D1117",
        text_secondary="#334155",
        text_muted="#64748B",
        accent_cyan="#0284C7",
        metar_amber="#C85A00",
        positive_green="#0D7A3E",
        negative_red="#C62828",
        button_bg="#FFFFFF",
        button_active_bg="#DBEAFE",
        wind_arrow="#D95300",
        runway_fill="#FCFDFF",
        runway_stroke="#1E293B",
        compass_stroke="#1E293B",
        status_bg="#E8ECF1",
        outer_frame="#0A0D12",
    ),
    CockpitThemeMode.NIGHT_DARK_BLUE: ThemePalette(
        bg="#090F18",
        surface="#111A27",
        field_bg="#162233",
        secondary_field_bg="#0D1521",
        border="#2B3C52",
        border_strong="#4B6584",
        text_primary="#EBF2FA",
        text_secondary="#A9B9CC",
        text_muted="#7B8FA6",
        accent_cyan="#38BDF8",
        metar_amber="#FF981A",
        positive_green="#34D399",
        negative_red="#F87171",
        button_bg="#192537",
        button_active_bg="#1E3A5F",
        wind_arrow="#FF8C1A",
        runway_fill="#1A2536",
        runway_stroke="#94A3B8",
        compass_stroke="#64748B",
        status_bg="#0C131E",
        outer_frame="#030508",
    ),
    CockpitThemeMode.NIGHT_RED: ThemePalette(
        bg="#090304",
        surface="#120709",
        field_bg="#1A0B0E",
        secondary_field_bg="#0F0507",
        border="#4B1D23",
        border_strong="#7D2932",
        text_primary="#F0C4C4",
        text_secondary="#C47F83",
        text_muted="#8F5258",
        accent_cyan="#FF7A59",
        metar_amber="#FF5252",
        positive_green="#4ADE80",
        negative_red="#FF6B6B",
        button_bg="#220E12",
        button_active_bg="#42141A",
        wind_arrow="#FF453A",
        runway_fill="#1C0C0F",
        runway_stroke="#D67878",
        compass_stroke="#8E4148",
        status_bg="#0B0405",
        outer_frame="#030102",
    ),
}


class WindSpeedUnit(str, Enum):
    KT = "kt"
    MPS = "mps"
    KPH = "kph"

    def label(self, lang: AppLanguage) -> str:
        if self == WindSpeedUnit.KT:
            return "kt"
        if self == WindSpeedUnit.MPS:
            return pick(lang, "м/с", "m/s", "m/s")
        return pick(lang, "км/ч", "km/h", "km/sag")

    def next(self) -> "WindSpeedUnit":
        order = [WindSpeedUnit.KT, WindSpeedUnit.MPS, WindSpeedUnit.KPH]
        return order[(order.index(self) + 1) % len(order)]


class PressureUnit(str, Enum):
    HPA = "hpa"
    INHG = "inhg"

    def label(self, lang: AppLanguage) -> str:
        if self == PressureUnit.HPA:
            return pick(lang, "гПа", "hPa", "gPa")
        return pick(lang, "дм", "inHg", "inHg")

    def next(self) -> "PressureUnit":
        return PressureUnit.INHG if self == PressureUnit.HPA else PressureUnit.HPA


class CloudAltitudeUnit(str, Enum):
    METERS = "m"
    FEET = "ft"

    def next(self) -> "CloudAltitudeUnit":
        return CloudAltitudeUnit.FEET if self == CloudAltitudeUnit.METERS else CloudAltitudeUnit.METERS


class VisibilityUnit(str, Enum):
    METERS = "m"
    SM = "SM"

    def next(self) -> "VisibilityUnit":
        return VisibilityUnit.SM if self == VisibilityUnit.METERS else VisibilityUnit.METERS


class DataSourceMode(str, Enum):
    AUTO_IP_FIRST = "AUTO_IP_FIRST"
    AUTO_INTERNET_FIRST = "AUTO_INTERNET_FIRST"
    IP_ONLY = "IP_ONLY"
    INTERNET_ONLY = "INTERNET_ONLY"

    def label(self, lang: AppLanguage) -> str:
        mapping = {
            DataSourceMode.AUTO_IP_FIRST: pick(lang, "Сервер → Интернет", "Server → Internet", "Serwer → Internet"),
            DataSourceMode.AUTO_INTERNET_FIRST: pick(lang, "Интернет → Сервер", "Internet → Server", "Internet → Serwer"),
            DataSourceMode.IP_ONLY: pick(lang, "Только Сервер (IP)", "Server Only (IP)", "Diňe Serwer (IP)"),
            DataSourceMode.INTERNET_ONLY: pick(lang, "Только Интернет", "Internet Only", "Diňe Internet"),
        }
        return mapping[self]


class ProxyMode(str, Enum):
    SYSTEM = "system"
    DIRECT = "direct"
    HTTP = "http"

    def label(self, lang: AppLanguage) -> str:
        if self == ProxyMode.SYSTEM:
            return pick(lang, "Системный прокси (Windows)", "System Proxy (Windows)", "Ulgam proksisi (Windows)")
        if self == ProxyMode.DIRECT:
            return pick(lang, "Напрямую (Без прокси)", "Direct (No Proxy)", "Göni (Proksisiz)")
        return pick(lang, "HTTP Прокси (напр. 197.40.0.1:8080)", "HTTP Proxy (e.g. 197.40.0.1:8080)", "HTTP Proksi (mys. 197.40.0.1:8080)")


class FlightCategory(str, Enum):
    VFR = "VFR"
    MVFR = "MVFR"
    IFR = "IFR"
    LIFR = "LIFR"
    UNKNOWN = "N/A"


class NotamSeverity(str, Enum):
    CRITICAL = "CRITICAL"
    HIGH = "HIGH"
    INFO = "INFO"

    def label(self, lang: AppLanguage) -> str:
        if self == NotamSeverity.CRITICAL:
            return pick(lang, "КРИТИЧ.", "CRITICAL", "MÖHÜM!")
        if self == NotamSeverity.HIGH:
            return pick(lang, "ВАЖНО", "HIGH", "WAJYP")
        return pick(lang, "ИНФО", "INFO", "MAGLUMAT")


class NotamCategory(str, Enum):
    RUNWAY = "RUNWAY"
    NAVAID_ILS = "NAVAID_ILS"
    LIGHTING = "LIGHTING"
    OBSTACLE_CRANE = "OBSTACLE_CRANE"
    TAXIWAY_APRON = "TAXIWAY_APRON"
    AIRSPACE_TFR = "AIRSPACE_TFR"
    AERODROME_OPS = "AERODROME_OPS"
    OTHER = "OTHER"

    def label(self, lang: AppLanguage) -> str:
        labels = {
            NotamCategory.RUNWAY: pick(lang, "ВПП", "Runway", "UGZ"),
            NotamCategory.NAVAID_ILS: pick(lang, "РТС / ILS", "Navaid / ILS", "ILS / RNS"),
            NotamCategory.LIGHTING: pick(lang, "Огни / ССО", "Lighting", "Yşyklandyryş"),
            NotamCategory.OBSTACLE_CRANE: pick(lang, "Препятствия", "Obstacle", "Päsgelçilik"),
            NotamCategory.TAXIWAY_APRON: pick(lang, "РД / Перрон", "TWY / Apron", "TWY / Perron"),
            NotamCategory.AIRSPACE_TFR: pick(lang, "Воздушн. простр.", "Airspace", "Howa giňişligi"),
            NotamCategory.AERODROME_OPS: pick(lang, "Аэродром", "Aerodrome", "Aerodrom"),
            NotamCategory.OTHER: pick(lang, "Прочее", "Other", "Beýleki"),
        }
        return labels[self]


@dataclass(frozen=True)
class RunwayPair:
    primary_designator: str
    primary_heading_deg: int
    reciprocal_designator: str
    reciprocal_heading_deg: int


@dataclass(frozen=True)
class AirportStation:
    icao: str
    name: str
    city: str
    city_en: str
    city_tk: str
    latitude: float
    longitude: float
    elevation_meters: int
    utc_offset_hours: float
    runways: Tuple[RunwayPair, ...]

    def localized_city(self, lang: AppLanguage) -> str:
        if lang == AppLanguage.EN:
            return self.city_en
        if lang == AppLanguage.TK:
            return self.city_tk
        return self.city

    def coordinates_dms(self) -> str:
        def fmt(val: float, pos: str, neg: str, lon: bool = False) -> str:
            hemi = pos if val >= 0 else neg
            av = abs(val)
            deg = int(av)
            rem = (av - deg) * 60.0
            mins = int(rem)
            secs = round((rem - mins) * 60.0)
            if secs == 60:
                secs = 0
                mins += 1
            if mins == 60:
                mins = 0
                deg += 1
            return f"{hemi}{deg:03d}.{mins:02d}.{secs:02d}" if lon else f"{hemi}{deg:02d}.{mins:02d}.{secs:02d}"

        return f"{fmt(self.latitude, 'N', 'S', False)} {fmt(self.longitude, 'E', 'W', True)}"

    def to_dict(self) -> dict:
        return {
            "icao": self.icao,
            "name": self.name,
            "city": self.city,
            "city_en": self.city_en,
            "city_tk": self.city_tk,
            "latitude": float(self.latitude),
            "longitude": float(self.longitude),
            "elevation_meters": int(self.elevation_meters),
            "utc_offset_hours": float(self.utc_offset_hours),
            "runways": [
                {
                    "primary_designator": r.primary_designator,
                    "primary_heading_deg": int(r.primary_heading_deg),
                    "reciprocal_designator": r.reciprocal_designator,
                    "reciprocal_heading_deg": int(r.reciprocal_heading_deg),
                }
                for r in self.runways
            ],
        }

    @classmethod
    def from_dict(cls, d: dict) -> Optional["AirportStation"]:
        if not isinstance(d, dict):
            return None
        icao = str(d.get("icao", "")).strip().upper()
        if len(icao) != 4 or not icao.isalnum():
            return None
        rwys = []
        for r in (d.get("runways") or []):
            if isinstance(r, dict) and r.get("primary_designator") and r.get("reciprocal_designator"):
                try:
                    rwys.append(
                        RunwayPair(
                            primary_designator=str(r["primary_designator"]),
                            primary_heading_deg=int(r.get("primary_heading_deg", 360)),
                            reciprocal_designator=str(r["reciprocal_designator"]),
                            reciprocal_heading_deg=int(r.get("reciprocal_heading_deg", 180)),
                        )
                    )
                except Exception:
                    pass
        if not rwys:
            rwys = [RunwayPair("36", 360, "18", 180)]
        try:
            return cls(
                icao=icao,
                name=str(d.get("name") or f"{icao} Airport"),
                city=str(d.get("city") or icao),
                city_en=str(d.get("city_en") or d.get("city") or icao),
                city_tk=str(d.get("city_tk") or d.get("city") or icao),
                latitude=float(d.get("latitude", 0.0)),
                longitude=float(d.get("longitude", 0.0)),
                elevation_meters=int(d.get("elevation_meters", 0)),
                utc_offset_hours=float(d.get("utc_offset_hours", 0.0)),
                runways=tuple(rwys),
            )
        except Exception:
            return None


@dataclass
class FavoriteRunway:
    id: str
    icao: str
    designator: str
    heading_deg: int
    note: str = ""


@dataclass
class CloudLayer:
    cover: str
    base_feet: int
    raw_token: str


@dataclass
class WindData:
    direction_deg: Optional[int]
    speed_kt: int
    gust_kt: Optional[int] = None
    is_variable: bool = False
    var_from_deg: Optional[int] = None
    var_to_deg: Optional[int] = None

    @property
    def is_calm(self) -> bool:
        return self.speed_kt <= 0


@dataclass
class RunwayCalculation:
    designator: str
    heading_deg: int
    headwind_kt: float
    crosswind_kt: float
    is_tailwind: bool = False
    rvr_meters: Optional[int] = None


@dataclass
class DecodedWeather:
    station_icao: str
    observation_time_utc: str
    wind: WindData
    visibility_meters: Optional[int]
    is_cavok: bool
    clouds: List[CloudLayer]
    ceiling_feet: Optional[int]
    ceiling_meters: Optional[int]
    ceiling_code: Optional[str]
    weather_phenomena: str
    temperature_c: Optional[int]
    dew_point_c: Optional[int]
    qnh_hpa: Optional[int]
    qnh_inhg: Optional[float]
    qfe_hpa: Optional[int]
    qfe_mmhg: Optional[int]
    rvr_primary_meters: Optional[int]
    rvr_secondary_meters: Optional[int]
    sunrise_utc: str
    sunset_utc: str
    raw_metar: str
    raw_taf: str
    source_label: str
    snowtam_token: Optional[str] = None
    friction_coeff: Optional[float] = None
    rwycc: Optional[int] = None
    flight_category: FlightCategory = FlightCategory.UNKNOWN


@dataclass
class NotamNotice:
    id: str
    location_icao: str
    q_code: str
    category: NotamCategory
    severity: NotamSeverity
    headline: str
    summary: str
    raw_text: str
    valid_from_utc: str
    valid_to_utc: str
    lower_limit: Optional[str] = None
    upper_limit: Optional[str] = None
    schedule_text: Optional[str] = None
    affected_runways: List[str] = field(default_factory=list)
    is_relevant_to_station: bool = True
    is_important_highlight: bool = False
    source_label: str = "NOTAM"


@dataclass
class ServerConfig:
    url: str = "http://217.174.229.206:8181/cgi-bin/wdr"
    username: str = "meteo"
    password: str = "meteo"
    source_mode: DataSourceMode = DataSourceMode.AUTO_IP_FIRST
    use_awc: bool = True
    use_noaa: bool = True
    use_vatsim: bool = True
    proxy_mode: ProxyMode = ProxyMode.SYSTEM
    proxy_host: str = ""
    proxy_port: int = 8080
    proxy_username: str = ""
    proxy_password: str = ""
    proxy_bypass_local: bool = True
    proxy_bypass_custom_server: bool = False

    def to_dict(self) -> dict:
        return {
            "url": self.url,
            "username": self.username,
            "password": self.password,
            "source_mode": self.source_mode.value,
            "use_awc": self.use_awc,
            "use_noaa": self.use_noaa,
            "use_vatsim": self.use_vatsim,
            "proxy_mode": self.proxy_mode.value,
            "proxy_host": self.proxy_host,
            "proxy_port": self.proxy_port,
            "proxy_username": self.proxy_username,
            "proxy_password": self.proxy_password,
            "proxy_bypass_local": self.proxy_bypass_local,
            "proxy_bypass_custom_server": self.proxy_bypass_custom_server,
        }

    @classmethod
    def from_dict(cls, d: dict) -> "ServerConfig":
        def enum_val(enum_cls, val, default):
            try:
                return enum_cls(val)
            except Exception:
                return default

        return cls(
            url=str(d.get("url", "http://217.174.229.206:8181/cgi-bin/wdr")),
            username=str(d.get("username", "meteo")),
            password=str(d.get("password", "meteo")),
            source_mode=enum_val(DataSourceMode, d.get("source_mode"), DataSourceMode.AUTO_IP_FIRST),
            use_awc=bool(d.get("use_awc", True)),
            use_noaa=bool(d.get("use_noaa", True)),
            use_vatsim=bool(d.get("use_vatsim", True)),
            proxy_mode=enum_val(ProxyMode, d.get("proxy_mode"), ProxyMode.SYSTEM),
            proxy_host=str(d.get("proxy_host", "")),
            proxy_port=int(d.get("proxy_port", 8080) or 8080),
            proxy_username=str(d.get("proxy_username", "")),
            proxy_password=str(d.get("proxy_password", "")),
            proxy_bypass_local=bool(d.get("proxy_bypass_local", True)),
            proxy_bypass_custom_server=bool(d.get("proxy_bypass_custom_server", False)),
        )


class AlertSeverity(str, Enum):
    INFO = "INFO"
    WARNING = "WARNING"
    CRITICAL = "CRITICAL"

    def label(self, lang: AppLanguage) -> str:
        if self == AlertSeverity.CRITICAL:
            return pick(lang, "Критично", "Critical", "Howply")
        if self == AlertSeverity.WARNING:
            return pick(lang, "Внимание", "Warning", "Üns beriň")
        return pick(lang, "Инфо", "Info", "Maglumat")


@dataclass
class WeatherNotification:
    id: str
    icao: str
    severity: AlertSeverity
    title: str
    summary: str
    obs_time_utc: str
    created_utc: str
    is_read: bool = False

    def to_dict(self) -> dict:
        return {
            "id": self.id,
            "icao": self.icao,
            "severity": self.severity.value,
            "title": self.title,
            "summary": self.summary,
            "obs_time_utc": self.obs_time_utc,
            "created_utc": self.created_utc,
            "is_read": self.is_read,
        }

    @classmethod
    def from_dict(cls, d: dict) -> "WeatherNotification":
        try:
            sev = AlertSeverity(str(d.get("severity", "INFO")))
        except Exception:
            sev = AlertSeverity.INFO
        return cls(
            id=str(d.get("id", "")),
            icao=str(d.get("icao", "")).upper(),
            severity=sev,
            title=str(d.get("title", "")),
            summary=str(d.get("summary", "")),
            obs_time_utc=str(d.get("obs_time_utc", "")),
            created_utc=str(d.get("created_utc", "")),
            is_read=bool(d.get("is_read", False)),
        )


@dataclass
class AlertConfig:
    enabled: bool = True
    max_wind_kt: int = 35
    max_crosswind_kt: int = 20
    min_visibility_m: int = 1500
    min_ceiling_ft: int = 500
    min_rvr_m: int = 550
    min_friction_coeff: float = 0.35
    notify_sound: bool = True
    notify_wind_change_kt: int = 8
    monitor_all_favorites: bool = True

    def to_dict(self) -> dict:
        return {
            "enabled": self.enabled,
            "max_wind_kt": self.max_wind_kt,
            "max_crosswind_kt": self.max_crosswind_kt,
            "min_visibility_m": self.min_visibility_m,
            "min_ceiling_ft": self.min_ceiling_ft,
            "min_rvr_m": self.min_rvr_m,
            "min_friction_coeff": self.min_friction_coeff,
            "notify_sound": self.notify_sound,
            "notify_wind_change_kt": self.notify_wind_change_kt,
            "monitor_all_favorites": self.monitor_all_favorites,
        }

    @classmethod
    def from_dict(cls, d: dict) -> "AlertConfig":
        return cls(
            enabled=bool(d.get("enabled", True)),
            max_wind_kt=int(d.get("max_wind_kt", 35)),
            max_crosswind_kt=int(d.get("max_crosswind_kt", 20)),
            min_visibility_m=int(d.get("min_visibility_m", 1500)),
            min_ceiling_ft=int(d.get("min_ceiling_ft", 500)),
            min_rvr_m=int(d.get("min_rvr_m", 550)),
            min_friction_coeff=float(d.get("min_friction_coeff", 0.35)),
            notify_sound=bool(d.get("notify_sound", True)),
            notify_wind_change_kt=int(d.get("notify_wind_change_kt", 8)),
            monitor_all_favorites=bool(d.get("monitor_all_favorites", True)),
        )


CORE_TURKMEN_ICAOS: Tuple[str, ...] = ("UTAA", "UTAK", "UTAT", "UTAN", "UTAV", "UTAE", "UTAM")


KNOWN_AIRPORTS: List[AirportStation] = [
    # UTAM Mary exact coordinates N37.37.18 E061.53.48 = 37.6217, 61.8967
    AirportStation(
        icao="UTAM",
        name="Mary International",
        city="Мары",
        city_en="Mary",
        city_tk="Mary",
        latitude=37.621667,
        longitude=61.896667,
        elevation_meters=222,
        utc_offset_hours=5.0,
        runways=(
            RunwayPair("35L", 354, "17R", 174),
            RunwayPair("35R", 354, "17L", 174),
        ),
    ),
    AirportStation(
        icao="UTAA",
        name="Ashgabat International",
        city="Ашхабад",
        city_en="Ashgabat",
        city_tk="Aşgabat",
        latitude=37.9868,
        longitude=58.3610,
        elevation_meters=211,
        utc_offset_hours=5.0,
        runways=(
            RunwayPair("11R", 118, "29L", 298),
            RunwayPair("11L", 118, "29R", 298),
        ),
    ),
    AirportStation(
        icao="UTAK",
        name="Turkmenbashi International",
        city="Туркменбаши",
        city_en="Turkmenbashi",
        city_tk="Türkmenbaşy",
        latitude=40.0633,
        longitude=53.0072,
        elevation_meters=85,
        utc_offset_hours=5.0,
        runways=(
            RunwayPair("34L", 341, "16R", 161),
            RunwayPair("34R", 341, "16L", 161),
        ),
    ),
    AirportStation(
        icao="UTAT",
        name="Dashoguz Airport",
        city="Дашогуз",
        city_en="Dashoguz",
        city_tk="Daşoguz",
        latitude=41.7647,
        longitude=59.8331,
        elevation_meters=88,
        utc_offset_hours=5.0,
        runways=(RunwayPair("09", 92, "27", 272),),
    ),
    AirportStation(
        icao="UTAV",
        name="Turkmenabat International",
        city="Туркменабад",
        city_en="Turkmenabat",
        city_tk="Türkmenabat",
        latitude=39.0833,
        longitude=63.6133,
        elevation_meters=192,
        utc_offset_hours=5.0,
        runways=(RunwayPair("13", 133, "31", 313),),
    ),
    AirportStation(
        icao="UTAN",
        name="Balkanabat Airport",
        city="Балканабат",
        city_en="Balkanabat",
        city_tk="Balkanabat",
        latitude=39.4819,
        longitude=54.3642,
        elevation_meters=2,
        utc_offset_hours=5.0,
        runways=(RunwayPair("16", 163, "34", 343),),
    ),
    AirportStation(
        icao="UTAE",
        name="Kerki International",
        city="Керки",
        city_en="Kerki",
        city_tk="Kerki",
        latitude=37.8086,
        longitude=65.2125,
        elevation_meters=242,
        utc_offset_hours=5.0,
        runways=(RunwayPair("15", 150, "33", 330),),
    ),
    AirportStation(
        icao="OMDB",
        name="Dubai International",
        city="Дубай",
        city_en="Dubai",
        city_tk="Dubaý",
        latitude=25.2528,
        longitude=55.3644,
        elevation_meters=19,
        utc_offset_hours=4.0,
        runways=(
            RunwayPair("12L", 120, "30R", 300),
            RunwayPair("12R", 120, "30L", 300),
        ),
    ),
    AirportStation(
        icao="LTFM",
        name="Istanbul Airport",
        city="Стамбул",
        city_en="Istanbul",
        city_tk="Stambul",
        latitude=41.2753,
        longitude=28.7519,
        elevation_meters=99,
        utc_offset_hours=3.0,
        runways=(
            RunwayPair("35L", 355, "17R", 175),
            RunwayPair("35R", 355, "17L", 175),
            RunwayPair("36", 2, "18", 182),
        ),
    ),
    AirportStation(
        icao="UUDD",
        name="Moscow Domodedovo",
        city="Москва ДМЕ",
        city_en="Moscow DME",
        city_tk="Moskwa DME",
        latitude=55.4088,
        longitude=37.9063,
        elevation_meters=181,
        utc_offset_hours=3.0,
        runways=(
            RunwayPair("14L", 137, "32R", 317),
            RunwayPair("14R", 137, "32L", 317),
        ),
    ),
    AirportStation(
        icao="UTTT",
        name="Tashkent International",
        city="Ташкент",
        city_en="Tashkent",
        city_tk="Daşkent",
        latitude=41.2579,
        longitude=69.2812,
        elevation_meters=432,
        utc_offset_hours=5.0,
        runways=(
            RunwayPair("08L", 78, "26R", 258),
            RunwayPair("08R", 78, "26L", 258),
        ),
    ),
    AirportStation(
        icao="UBBB",
        name="Baku Heydar Aliyev",
        city="Баку",
        city_en="Baku",
        city_tk="Baku",
        latitude=40.4675,
        longitude=50.0467,
        elevation_meters=3,
        utc_offset_hours=4.0,
        runways=(
            RunwayPair("16", 160, "34", 340),
            RunwayPair("17", 173, "35", 353),
        ),
    ),
    AirportStation(
        icao="UAAA",
        name="Almaty International",
        city="Алматы",
        city_en="Almaty",
        city_tk="Almaty",
        latitude=43.3521,
        longitude=77.0405,
        elevation_meters=681,
        utc_offset_hours=5.0,
        runways=(
            RunwayPair("05R", 52, "23L", 232),
            RunwayPair("05L", 52, "23R", 232),
        ),
    ),
    AirportStation(
        icao="EDDF",
        name="Frankfurt am Main",
        city="Франкфурт",
        city_en="Frankfurt",
        city_tk="Frankfurt",
        latitude=50.0333,
        longitude=8.5706,
        elevation_meters=111,
        utc_offset_hours=1.0,
        runways=(
            RunwayPair("07C", 69, "25C", 249),
            RunwayPair("07R", 69, "25L", 249),
        ),
    ),
    AirportStation(
        icao="EGLL",
        name="London Heathrow",
        city="Лондон Хитроу",
        city_en="London LHR",
        city_tk="London LHR",
        latitude=51.4775,
        longitude=-0.4614,
        elevation_meters=25,
        utc_offset_hours=0.0,
        runways=(
            RunwayPair("09L", 90, "27R", 270),
            RunwayPair("09R", 90, "27L", 270),
        ),
    ),
    AirportStation(
        icao="KJFK",
        name="New York JFK",
        city="Нью-Йорк JFK",
        city_en="New York JFK",
        city_tk="Nýu-Ýork JFK",
        latitude=40.6398,
        longitude=-73.7789,
        elevation_meters=4,
        utc_offset_hours=-5.0,
        runways=(
            RunwayPair("04L", 44, "22R", 224),
            RunwayPair("13R", 134, "31L", 314),
        ),
    ),
    AirportStation(
        icao="VTBD",
        name="Don Mueang International",
        city="Бангкок (Донмыанг)",
        city_en="Bangkok (Don Mueang)",
        city_tk="Bangkok (Don Mueang)",
        latitude=13.9111,
        longitude=100.6051,
        elevation_meters=6,
        utc_offset_hours=7.0,
        runways=(
            RunwayPair("03L", 29, "21R", 209),
            RunwayPair("03R", 28, "21L", 208),
        ),
    ),
]


import re as _re
import threading as _threading


class AirportCatalog:
    _BY_ICAO: Dict[str, AirportStation] = {a.icao: a for a in KNOWN_AIRPORTS}
    _PRESET_ICAOS = frozenset({"UTAM", "UTAA", "UTAK", "UTAT", "UTAV", "UTAN", "UTAE", "OMDB", "LTFM", "UUDD"})
    _DYNAMIC_BY_ICAO: Dict[str, AirportStation] = {}
    _LOCK = _threading.Lock()

    @classmethod
    def is_preset(cls, icao: str) -> bool:
        return icao.strip().upper() in cls._PRESET_ICAOS

    @classmethod
    def is_default_runway_tuple(cls, runways: Tuple[RunwayPair, ...]) -> bool:
        return (
            len(runways) == 1
            and runways[0].primary_designator == "36"
            and runways[0].reciprocal_designator == "18"
        )

    @classmethod
    def is_placeholder_station(cls, st: AirportStation) -> bool:
        clean = st.icao.strip().upper()
        default_lat_lon = (
            abs(st.latitude - 37.621667) < 1e-4 and abs(st.longitude - 61.896667) < 1e-4
        ) or (abs(st.latitude - 37.9868) < 1e-4 and abs(st.longitude - 58.3610) < 1e-4)
        return (
            st.city.strip().upper() == clean
            and (st.name == f"{clean} Aerodrome" or st.name == f"{clean} Airport" or st.name == f"{clean} Station")
            and cls.is_default_runway_tuple(st.runways)
            and (default_lat_lon or (st.latitude == 0.0 and st.longitude == 0.0))
        )

    @classmethod
    def register_dynamic(cls, st: AirportStation) -> AirportStation:
        clean = st.icao.strip().upper()
        if len(clean) != 4 or not clean.isalnum():
            return st
        if cls.is_preset(clean):
            return cls._BY_ICAO[clean]
        if cls.is_placeholder_station(st):
            return st
        with cls._LOCK:
            existing = cls._DYNAMIC_BY_ICAO.get(clean)
            if existing is not None:
                use_rwys = (
                    existing.runways
                    if (not st.runways or (cls.is_default_runway_tuple(st.runways) and not cls.is_default_runway_tuple(existing.runways)))
                    else st.runways
                )
                use_city = existing.city if (st.city.strip().upper() == clean and existing.city.strip().upper() != clean) else st.city
                use_city_en = existing.city_en if (st.city_en.strip().upper() == clean and existing.city_en.strip().upper() != clean) else st.city_en
                use_city_tk = existing.city_tk if (st.city_tk.strip().upper() == clean and existing.city_tk.strip().upper() != clean) else st.city_tk
                use_name = existing.name if (st.name.startswith(f"{clean} ") and not existing.name.startswith(f"{clean} ")) else st.name
                merged = AirportStation(
                    icao=clean,
                    name=use_name,
                    city=use_city,
                    city_en=use_city_en,
                    city_tk=use_city_tk,
                    latitude=st.latitude,
                    longitude=st.longitude,
                    elevation_meters=st.elevation_meters,
                    utc_offset_hours=st.utc_offset_hours,
                    runways=use_rwys,
                )
            else:
                merged = AirportStation(
                    icao=clean,
                    name=st.name,
                    city=st.city,
                    city_en=st.city_en,
                    city_tk=st.city_tk,
                    latitude=st.latitude,
                    longitude=st.longitude,
                    elevation_meters=st.elevation_meters,
                    utc_offset_hours=st.utc_offset_hours,
                    runways=st.runways or (RunwayPair("36", 360, "18", 180),),
                )
            cls._DYNAMIC_BY_ICAO[clean] = merged
            return merged

    @classmethod
    def export_dynamic_dicts(cls) -> Dict[str, dict]:
        with cls._LOCK:
            return {k: v.to_dict() for k, v in cls._DYNAMIC_BY_ICAO.items()}

    @classmethod
    def load_dynamic_dicts(cls, raw_map: object) -> None:
        if not isinstance(raw_map, dict):
            return
        for _, v in raw_map.items():
            st = AirportStation.from_dict(v)
            if st is not None:
                cls.register_dynamic(st)

    @classmethod
    def clear_dynamic_for_test(cls) -> None:
        with cls._LOCK:
            cls._DYNAMIC_BY_ICAO.clear()

    @classmethod
    def all_stations(cls) -> List[AirportStation]:
        with cls._LOCK:
            dyn = dict(cls._DYNAMIC_BY_ICAO)
        seen = set()
        out: List[AirportStation] = []
        for st in list(KNOWN_AIRPORTS):
            if st.icao in cls._PRESET_ICAOS:
                out.append(st)
                seen.add(st.icao)
            elif st.icao in dyn:
                out.append(dyn[st.icao])
                seen.add(st.icao)
            else:
                out.append(st)
                seen.add(st.icao)
        for code, st in dyn.items():
            if code not in seen:
                out.append(st)
                seen.add(code)
        return out

    @classmethod
    def find_known(cls, icao: str) -> Optional[AirportStation]:
        clean = icao.strip().upper()
        if clean in cls._PRESET_ICAOS and clean in cls._BY_ICAO:
            return cls._BY_ICAO[clean]
        with cls._LOCK:
            if clean in cls._DYNAMIC_BY_ICAO:
                return cls._DYNAMIC_BY_ICAO[clean]
        return cls._BY_ICAO.get(clean)

    @classmethod
    def find_or_default(cls, icao: str) -> AirportStation:
        clean = icao.strip().upper()
        known = cls.find_known(clean)
        if known is not None:
            return known
        return AirportStation(
            icao=clean if len(clean) == 4 else "UTAM",
            name=f"{clean} Aerodrome",
            city=clean,
            city_en=clean,
            city_tk=clean,
            latitude=37.621667,
            longitude=61.896667,
            elevation_meters=100,
            utc_offset_hours=0.0,
            runways=(RunwayPair("36", 360, "18", 180),),
        )

    @classmethod
    def search(cls, query: str, extra_icaos: Optional[List[str]] = None) -> List[AirportStation]:
        q = query.strip().upper()
        pool = cls.all_stations()
        known_codes = {s.icao for s in pool}
        for ex in (extra_icaos or []):
            c = ex.strip().upper()
            if len(c) == 4 and c not in known_codes:
                pool.append(cls.find_or_default(c))
                known_codes.add(c)
        if not q:
            return pool[:8]
        return [
            st for st in pool
            if q in st.icao.upper()
            or q in st.name.upper()
            or q in st.city.upper()
            or q in st.city_en.upper()
            or q in st.city_tk.upper()
        ]

    @staticmethod
    def parse_awc_runway_id_pair(raw_id: object, alignment: object = None) -> Optional[RunwayPair]:
        clean = str(raw_id or "").strip().upper().replace(" ", "")
        if "/" not in clean:
            return None
        parts = [p for p in clean.split("/") if p]
        if len(parts) != 2:
            return None
        p_des, r_des = parts[0], parts[1]
        mp = _re.match(r"^(\d{2})([LRC]?)$", p_des)
        mr = _re.match(r"^(\d{2})([LRC]?)$", r_des)
        if not mp or not mr:
            return None
        p_num = int(mp.group(1))
        r_num = int(mr.group(1))
        if not (1 <= p_num <= 36) or not (1 <= r_num <= 36):
            return None
        expected_def = p_num * 10
        align_val: Optional[int] = None
        if alignment is not None:
            try:
                wrapped = int(round(float(alignment))) % 360
                align_val = 360 if wrapped == 0 else wrapped
            except Exception:
                align_val = None
        if align_val is not None and (align_val != 360 or p_num in (36, 18, 35, 1)):
            diff = abs(((align_val - expected_def + 540) % 360) - 180)
            p_hdg = align_val if diff <= 35 else expected_def
        else:
            p_hdg = expected_def
        r_hdg = ((p_hdg + 179) % 360) + 1
        return RunwayPair(p_des, p_hdg, r_des, r_hdg)

    @staticmethod
    def format_awc_name_and_city(raw_name: object, icao: str) -> Tuple[str, str]:
        clean_icao = icao.strip().upper()
        raw = str(raw_name or "").strip()
        if not raw or raw.upper() == clean_icao:
            return (f"{clean_icao} Airport", clean_icao)

        acronyms = {"AB", "AFB", "RAF", "RNAS", "JFK", "LAX", "ORD", "DFW", "DMK", "BKK"}

        def title_tok(tok: str) -> str:
            up = tok.upper()
            if up in ("INTL", "INTERNTL"):
                return "International"
            if up == "ARPT":
                return "Airport"
            if up in acronyms:
                return up
            if "-" in tok:
                return "-".join(title_tok(x) for x in tok.split("-"))
            return tok[:1].upper() + tok[1:].lower()

        def pretty_phrase(txt: str) -> str:
            return " ".join(title_tok(t) for t in _re.sub(r"\s+", " ", txt.strip()).split(" ") if t)

        def strip_suffix(txt: str) -> str:
            s = _re.sub(
                r"\b(International\s+Airport|International|Airport|Intl|Regional|Municipal|Airfield|Aerodrome|Airstrip|Air\s+Base|AFB)\b",
                "",
                txt,
                flags=_re.IGNORECASE,
            )
            return _re.sub(r"\s+", " ", s).strip(" -,/")

        norm = _re.sub(r"\s*/\s*", "/", raw)
        slash_parts = [p.strip() for p in norm.split("/") if p.strip()]
        if len(slash_parts) >= 2:
            c_part = strip_suffix(pretty_phrase(slash_parts[0]))
            a_raw = pretty_phrase(" / ".join(slash_parts[1:]))
            a_short = strip_suffix(a_raw)
            full_name = f"{pretty_phrase(slash_parts[0])} / {a_raw}"
            if c_part and a_short and a_short.lower() != c_part.lower():
                city_lbl = f"{c_part} ({a_short})"
            elif c_part:
                city_lbl = c_part
            elif a_short:
                city_lbl = a_short
            else:
                city_lbl = full_name
            return (full_name, city_lbl)

        comma_parts = [p.strip() for p in norm.split(",") if p.strip()]
        primary = pretty_phrase(comma_parts[0])
        stripped = strip_suffix(primary)
        return (primary, stripped or primary)

    @classmethod
    def build_resolved_station(
        cls,
        icao: str,
        raw_name: object = None,
        lat: Optional[float] = None,
        lon: Optional[float] = None,
        elev_meters: Optional[int] = None,
        runways: Optional[List[RunwayPair]] = None,
        fallback: Optional[AirportStation] = None,
    ) -> AirportStation:
        clean = icao.strip().upper()
        if cls.is_preset(clean) and clean in cls._BY_ICAO:
            return cls._BY_ICAO[clean]
        with cls._LOCK:
            dyn_prev = cls._DYNAMIC_BY_ICAO.get(clean)
        static_ext = cls._BY_ICAO.get(clean)
        base = (fallback if (fallback is not None and not cls.is_placeholder_station(fallback)) else None) or dyn_prev or static_ext
        pretty_name, pretty_city = cls.format_awc_name_and_city(raw_name, clean)
        final_lat = float(lat) if lat is not None else (base.latitude if base else 0.0)
        final_lon = float(lon) if lon is not None else (base.longitude if base else 0.0)
        final_elev = int(elev_meters) if elev_meters is not None else (base.elevation_meters if base else 0)
        approx_utc = float(max(-12, min(14, round(final_lon / 15.0))))
        raw_name_str = str(raw_name or "").strip()
        final_name = pretty_name if raw_name_str else (base.name if base else f"{clean} Airport")
        if raw_name_str and pretty_city != clean:
            final_city = pretty_city
            final_city_en = pretty_city
            final_city_tk = pretty_city
        elif base is not None and base.city.strip().upper() != clean:
            final_city = base.city
            final_city_en = base.city_en
            final_city_tk = base.city_tk
        else:
            final_city = pretty_city
            final_city_en = pretty_city
            final_city_tk = pretty_city

        dedup_rwys: List[RunwayPair] = []
        seen_r = set()
        for r in (runways or []):
            key = (r.primary_designator, r.reciprocal_designator)
            if key not in seen_r:
                seen_r.add(key)
                dedup_rwys.append(r)
        if dedup_rwys:
            final_rwys = tuple(dedup_rwys)
        elif base is not None and base.runways and not cls.is_default_runway_tuple(base.runways):
            final_rwys = base.runways
        else:
            final_rwys = (RunwayPair("36", 360, "18", 180),)

        built = AirportStation(
            icao=clean,
            name=final_name,
            city=final_city,
            city_en=final_city_en,
            city_tk=final_city_tk,
            latitude=final_lat,
            longitude=final_lon,
            elevation_meters=final_elev,
            utc_offset_hours=approx_utc,
            runways=final_rwys,
        )
        return cls.register_dynamic(built)

    @classmethod
    def from_awc_dict(cls, item: dict, fallback: Optional[AirportStation] = None) -> Optional[AirportStation]:
        if not isinstance(item, dict):
            return None
        code = str(item.get("icaoId") or "").strip().upper()
        if len(code) != 4 or not code.isalnum():
            return None
        lat = None
        lon = None
        elev = None
        try:
            if item.get("lat") is not None:
                lat = float(item["lat"])
            if item.get("lon") is not None:
                lon = float(item["lon"])
            if item.get("elev") is not None:
                elev = round(float(item["elev"]))
        except Exception:
            pass
        rwys: List[RunwayPair] = []
        for r in (item.get("runways") or []):
            if isinstance(r, dict):
                pair = cls.parse_awc_runway_id_pair(r.get("id"), r.get("alignment"))
                if pair is not None:
                    rwys.append(pair)
        return cls.build_resolved_station(
            icao=code,
            raw_name=item.get("name"),
            lat=lat,
            lon=lon,
            elev_meters=elev,
            runways=rwys,
            fallback=fallback,
        )

