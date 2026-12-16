"""
Core aviation meteorology parsers, calculators, NOTAM feed parser,
and hands-free voice command resolver for Meteotablo Python Desktop Edition.
"""
from __future__ import annotations

import datetime
import json
import math
import re
from dataclasses import dataclass
from typing import Dict, List, Optional, Tuple

from meteo_models import (
    AirportCatalog,
    AirportStation,
    AppLanguage,
    CloudAltitudeUnit,
    CloudLayer,
    DecodedWeather,
    FlightCategory,
    NotamCategory,
    NotamNotice,
    NotamSeverity,
    PressureUnit,
    RunwayCalculation,
    RunwayPair,
    VisibilityUnit,
    WindData,
    WindSpeedUnit,
    pick,
)


class UnitConverter:
    @staticmethod
    def wind_from_knots(knots: float, unit: WindSpeedUnit) -> float:
        if unit == WindSpeedUnit.KT:
            return knots
        if unit == WindSpeedUnit.MPS:
            return knots * 0.514444
        return knots * 1.852

    @staticmethod
    def format_wind_speed(knots: float, unit: WindSpeedUnit) -> str:
        val = UnitConverter.wind_from_knots(knots, unit)
        if unit == WindSpeedUnit.KT:
            return f"{round(val)}"
        return f"{val:.1f}"

    @staticmethod
    def format_qnh(weather: DecodedWeather, unit: PressureUnit, lang: AppLanguage) -> str:
        if unit == PressureUnit.HPA:
            return f"{weather.qnh_hpa} {unit.label(lang)}" if weather.qnh_hpa is not None else "--"
        return f"{weather.qnh_inhg:.2f} {unit.label(lang)}" if weather.qnh_inhg is not None else "--"

    @staticmethod
    def hpa_to_inhg(hpa: float) -> float:
        return hpa * 0.029529983

    @staticmethod
    def inhg_to_hpa(inhg: float) -> float:
        return inhg / 0.029529983

    @staticmethod
    def hpa_to_mmhg(hpa: float) -> float:
        return hpa * 0.75006168

    @staticmethod
    def feet_to_meters(feet: int) -> int:
        return round(feet * 0.3048)

    @staticmethod
    def meters_to_feet(meters: int) -> int:
        return round(meters / 0.3048)

    @staticmethod
    def convert_wind(val: float, src: str, dst: str) -> float:
        to_kt = {"kt": 1.0, "m/s": 1.943844, "km/h": 0.539957, "mph": 0.868976}
        kt = val * to_kt[src]
        return kt / to_kt[dst]

    @staticmethod
    def convert_pressure(val: float, src: str, dst: str) -> float:
        to_hpa = {"hPa": 1.0, "inHg": 33.86389, "mmHg": 1.3332237, "PSI": 68.94757}
        hpa = val * to_hpa[src]
        return hpa / to_hpa[dst]

    @staticmethod
    def convert_length(val: float, src: str, dst: str) -> float:
        to_m = {"m": 1.0, "ft": 0.3048, "km": 1000.0, "NM": 1852.0, "SM": 1609.344}
        m = val * to_m[src]
        return m / to_m[dst]

    @staticmethod
    def convert_temp(val: float, src: str, dst: str) -> float:
        if src == "°C":
            c = val
        elif src == "°F":
            c = (val - 32.0) * 5.0 / 9.0
        else:
            c = val - 273.15
        if dst == "°C":
            return c
        if dst == "°F":
            return c * 9.0 / 5.0 + 32.0
        return c + 273.15


class SolarCalculator:
    @staticmethod
    def calculate(lat: float, lon: float, date_utc: Optional[datetime.date] = None) -> Dict[str, str]:
        d = date_utc or datetime.datetime.now(datetime.timezone.utc).date()
        n = d.timetuple().tm_yday

        def calc_event(is_sunrise: bool, zenith: float = 90.833) -> Optional[float]:
            lng_hour = lon / 15.0
            t = n + (((6.0 if is_sunrise else 18.0) - lng_hour) / 24.0)
            m = (0.9856 * t) - 3.289
            l = (m + 1.916 * math.sin(math.radians(m)) + 0.020 * math.sin(math.radians(2 * m)) + 282.634) % 360.0
            ra = math.degrees(math.atan(0.91764 * math.tan(math.radians(l)))) % 360.0
            l_quad = (math.floor(l / 90.0)) * 90.0
            ra_quad = (math.floor(ra / 90.0)) * 90.0
            ra = (ra + (l_quad - ra_quad)) / 15.0
            sin_dec = 0.39782 * math.sin(math.radians(l))
            cos_dec = math.cos(math.asin(sin_dec))
            cos_h = (math.cos(math.radians(zenith)) - (sin_dec * math.sin(math.radians(lat)))) / (
                cos_dec * math.cos(math.radians(lat)) + 1e-9
            )
            if cos_h > 1.0 or cos_h < -1.0:
                return None
            h = (360.0 - math.degrees(math.acos(cos_h))) if is_sunrise else math.degrees(math.acos(cos_h))
            h /= 15.0
            t_local = h + ra - (0.06571 * t) - 6.622
            return (t_local - lng_hour) % 24.0

        def fmt_hours(h: Optional[float], z: bool = True) -> str:
            if h is None:
                return "--:--"
            total_min = round(h * 60) % 1440
            hh, mm = divmod(total_min, 60)
            return f"{hh:02d}:{mm:02d}{'Z' if z else ''}"

        rise = calc_event(True)
        set_t = calc_event(False)
        dawn = calc_event(True, 96.0)
        dusk = calc_event(False, 96.0)
        noon = None
        daylight_str = "--:--"
        if rise is not None and set_t is not None:
            span = (set_t - rise) % 24.0
            noon = (rise + span / 2.0) % 24.0
            dm = round(span * 60)
            daylight_str = f"{dm // 60:02d}h {dm % 60:02d}m"

        return {
            "sunrise": fmt_hours(rise),
            "sunset": fmt_hours(set_t),
            "dawn": fmt_hours(dawn),
            "dusk": fmt_hours(dusk),
            "noon": fmt_hours(noon),
            "daylight": daylight_str,
            "day_length": daylight_str,
        }


_WX_QUALIFIER_MAP = {
    "+": ("Сильный ", "Heavy ", "Güýçli "),
    "-": ("Слабый ", "Light ", "Gowşak "),
    "VC": ("В окрестностях: ", "In vicinity: ", "Töwerekde: "),
    "RE": ("Недавний ", "Recent ", "Ýaňy-ýakynda "),
}

_WX_DESC_MAP = {
    "MI": ("приземный ", "shallow ", "ýerüsti "),
    "PR": ("частичный ", "partial ", "bölekleýin "),
    "BC": ("клочьями ", "patches ", "bölek-bölek "),
    "DR": ("поземок ", "low drifting ", "aşakdan syrýan "),
    "BL": ("низовая метель/поднятие ", "blowing ", "syryndy/tüweleý "),
    "SH": ("ливень ", "shower ", "çabga "),
    "TS": ("гроза ", "thunderstorm ", "ýyldyrymly "),
    "FZ": ("переохлажд. ", "freezing ", "doňýan "),
}

_WX_PHENOM_MAP = {
    "DZ": ("морось", "drizzle", "çisňi"),
    "RA": ("дождь", "rain", "ýagyş"),
    "SN": ("снег", "snow", "gar"),
    "SG": ("снежные зёрна", "snow grains", "gar dänejikleri"),
    "IC": ("ледяные иглы", "ice crystals", "buz iňňeleri"),
    "PL": ("ледяной дождь", "ice pellets", "buzly ýagyş"),
    "GR": ("град", "hail", "doly"),
    "GS": ("мелкий град", "small hail", "ownuk doly"),
    "UP": ("неизвест. осадки", "unknown precip.", "näbelli ygal"),
    "BR": ("дымка", "mist", "ýeňil duman"),
    "FG": ("туман", "fog", "duman"),
    "FU": ("дым", "smoke", "tüsse"),
    "VA": ("вулкан. пепел", "volcanic ash", "wulkan küli"),
    "DU": ("пыль", "dust", "tozan"),
    "SA": ("песок", "sand", "çäge"),
    "HZ": ("мгла", "haze", "gury duman"),
    "PY": ("брызги", "spray", "syçrantgy"),
    "PO": ("пыльные вихри", "dust/sand whirls", "tozan tüweleýi"),
    "SQ": ("шквал", "squall", "tupan"),
    "FC": ("смерч", "funnel cloud", "tüweleý/smerç"),
    "SS": ("песчаная буря", "sandstorm", "çäge harasady"),
    "DS": ("пыльная буря", "duststorm", "tozan harasady"),
}


def describe_weather_token(token: str, language: AppLanguage) -> str:
    raw = (token or "").strip().upper()
    if not raw:
        return ""
    rest = raw
    prefix = ""
    for qk, qv in _WX_QUALIFIER_MAP.items():
        if rest.startswith(qk):
            prefix = pick(language, *qv)
            rest = rest[len(qk):]
            break
    desc = ""
    for dk, dv in _WX_DESC_MAP.items():
        if rest.startswith(dk):
            desc = pick(language, *dv)
            rest = rest[len(dk):]
            break
    parts: List[str] = []
    idx = 0
    while idx + 2 <= len(rest):
        pair = rest[idx:idx + 2]
        if pair in _WX_PHENOM_MAP:
            parts.append(pick(language, *_WX_PHENOM_MAP[pair]))
            idx += 2
        else:
            break
    if idx < len(rest):
        parts.append(rest[idx:])
    join_word = pick(language, " и ", " and ", " we ")
    if set(parts) == {pick(language, *_WX_PHENOM_MAP["RA"]), pick(language, *_WX_PHENOM_MAP["SN"])}:
        main_txt = pick(language, "дождь со снегом", "rain and snow", "ýagyş we gar")
    elif parts:
        main_txt = join_word.join(parts)
    else:
        main_txt = ""
    human = f"{prefix}{desc}{main_txt}".strip()
    if not human:
        return raw
    human_cap = human[0].upper() + human[1:]
    return f"{raw} · {human_cap}"


def parse_metar_and_taf(
    raw_metar: str,
    raw_taf: str,
    station: AirportStation,
    source_label: str = "",
    language: AppLanguage = AppLanguage.RU,
) -> DecodedWeather:
    clean_metar = re.sub(r"\s+", " ", (raw_metar or "").strip())
    clean_taf = re.sub(r"\s+", " ", (raw_taf or "").strip())
    main_body = re.split(r"\bRMK\b", clean_metar, maxsplit=1)[0]
    tokens = main_body.split()

    obs_time = "--:--Z"
    m_time = re.search(r"\b\d{2}(\d{2})(\d{2})Z\b", main_body)
    if m_time:
        obs_time = f"{m_time.group(1)}:{m_time.group(2)}Z"

    wind = WindData(direction_deg=None, speed_kt=0)
    for tok in tokens:
        wm = re.match(r"^(VRB|\d{3})(\d{2,3})(?:G(\d{2,3}))?(KT|MPS|KPH)$", tok, re.I)
        if wm:
            raw_d, spd_s, gst_s, unit = wm.groups()
            is_vrb = raw_d.upper() == "VRB"
            deg = None if is_vrb else int(raw_d) % 360
            spd = int(spd_s)
            gst = int(gst_s) if gst_s else None
            if unit.upper() == "MPS":
                spd = round(spd * 1.943844)
                gst = round(gst * 1.943844) if gst is not None else None
            elif unit.upper() == "KPH":
                spd = round(spd * 0.539957)
                gst = round(gst * 0.539957) if gst is not None else None
            wind = WindData(direction_deg=deg, speed_kt=spd, gust_kt=gst, is_variable=is_vrb)
            break

    for tok in tokens:
        vm = re.match(r"^(\d{3})V(\d{3})$", tok)
        if vm:
            wind.var_from_deg = int(vm.group(1))
            wind.var_to_deg = int(vm.group(2))
            break

    is_cavok = "CAVOK" in tokens
    vis_m: Optional[int] = 10000 if is_cavok else None
    if not is_cavok:
        for tok in tokens:
            if re.match(r"^\d{4}(?:[NSWE]{1,2})?$", tok):
                vis_m = int(tok[:4])
                break
            sm = re.match(r"^P?(\d+)(?:/(\d+))?SM$", tok, re.I)
            if sm:
                num = float(sm.group(1))
                den = float(sm.group(2) or 1)
                vis_m = round((num / den) * 1609.34)
                break

    rvr_list: List[int] = []
    for tok in tokens:
        rm = re.match(r"^R\d{2}[LRC]?/[PM]?(\d{4})(?:V[PM]?\d{4})?[UDN]?$", tok)
        if rm:
            rvr_list.append(int(rm.group(1)))

    clouds: List[CloudLayer] = []
    for tok in tokens:
        cm = re.match(r"^(FEW|SCT|BKN|OVC|VV)(\d{3})(?:CB|TCU|///)?$", tok, re.I)
        if cm:
            clouds.append(CloudLayer(cover=cm.group(1).upper(), base_feet=int(cm.group(2)) * 100, raw_token=tok))

    ceiling_layer = next((c for c in clouds if c.cover in ("BKN", "OVC", "VV")), None)
    ceil_ft = ceiling_layer.base_feet if ceiling_layer else None
    ceil_m = UnitConverter.feet_to_meters(ceil_ft) if ceil_ft is not None else None
    ceil_code = ceiling_layer.cover if ceiling_layer else None

    temp_c: Optional[int] = None
    dew_c: Optional[int] = None
    for tok in tokens:
        tm = re.match(r"^(M?\d{2})/(M?\d{2}|//)$", tok)
        if tm:
            t_raw, d_raw = tm.groups()
            temp_c = -int(t_raw[1:]) if t_raw.startswith("M") else int(t_raw)
            if d_raw != "//":
                dew_c = -int(d_raw[1:]) if d_raw.startswith("M") else int(d_raw)
            break

    qnh_hpa: Optional[int] = None
    qnh_inhg: Optional[float] = None
    for tok in tokens:
        qm = re.match(r"^Q(\d{4})$", tok)
        if qm:
            qnh_hpa = int(qm.group(1))
            qnh_inhg = UnitConverter.hpa_to_inhg(qnh_hpa)
            break
        am = re.match(r"^A(\d{4})$", tok)
        if am:
            qnh_inhg = int(am.group(1)) / 100.0
            qnh_hpa = round(UnitConverter.inhg_to_hpa(qnh_inhg))
            break

    qfe_hpa: Optional[int] = None
    qfe_mmhg: Optional[int] = None
    if qnh_hpa is not None:
        qfe_hpa = round(qnh_hpa - (station.elevation_meters / 8.2))
        qfe_mmhg = round(UnitConverter.hpa_to_mmhg(qfe_hpa))
    else:
        rq = re.search(r"\bQFE(\d{3})(?:/(\d{4}))?", clean_metar, re.I)
        if rq:
            qfe_mmhg = int(rq.group(1))
            qfe_hpa = int(rq.group(2)) if rq.group(2) else round(qfe_mmhg * 1.33322)

    phenomena_tokens = [
        t for t in tokens
        if re.match(r"^(?:\+|-|VC|RE)?(?:MI|PR|BC|DR|BL|SH|TS|FZ)?(?:DZ|RA|SN|SG|IC|PL|GR|GS|UP|BR|FG|FU|VA|DU|SA|HZ|PY|PO|SQ|FC|SS|DS)+$", t)
        and t not in ("METAR", "SPECI", "NOSIG", "TEMPO", "BECMG", "CAVOK", "AUTO", "COR", "NSW")
    ]
    phen_str = (
        ", ".join(describe_weather_token(t, language) for t in phenomena_tokens)
        if phenomena_tokens
        else pick(language, "Без явлений", "NSW", "Hadysa ýok")
    )

    snowtam_tok: Optional[str] = None
    fric: Optional[float] = None
    rwycc: Optional[int] = None
    for raw_tok in clean_metar.split():
        tok = raw_tok.rstrip("=")
        sm = re.match(r"^R\d{2}[LRC]?/(CLRD|(?:\d|/){2}(?:\d{2}|//))(\d{2}|//)$", tok, re.I)
        if sm:
            snowtam_tok = tok
            code2 = sm.group(2)
            if code2.isdigit():
                val = int(code2)
                fric = val / 100.0 if val <= 90 else 0.25
                if sm.group(1).upper() == "CLRD" and fric >= 0.65:
                    rwycc = 6
                elif fric >= 0.40:
                    rwycc = 5
                elif fric >= 0.36:
                    rwycc = 4
                elif fric >= 0.30:
                    rwycc = 3
                elif fric >= 0.26:
                    rwycc = 2
                else:
                    rwycc = 1
            elif sm.group(1).upper() == "CLRD":
                rwycc = 6
            break

    flight_cat = FlightCategory.UNKNOWN
    if is_cavok or ((vis_m is None or vis_m > 8000) and (ceil_ft is None or ceil_ft > 3000)):
        if vis_m is not None or is_cavok or obs_time != "--:--Z":
            flight_cat = FlightCategory.VFR
    elif (vis_m is not None and vis_m < 1600) or (ceil_ft is not None and ceil_ft < 500):
        flight_cat = FlightCategory.LIFR
    elif (vis_m is not None and vis_m < 5000) or (ceil_ft is not None and ceil_ft < 1000):
        flight_cat = FlightCategory.IFR
    elif vis_m is not None or ceil_ft is not None:
        flight_cat = FlightCategory.MVFR

    sun = SolarCalculator.calculate(station.latitude, station.longitude)

    return DecodedWeather(
        station_icao=station.icao,
        observation_time_utc=obs_time,
        wind=wind,
        visibility_meters=vis_m,
        is_cavok=is_cavok,
        clouds=clouds,
        ceiling_feet=ceil_ft,
        ceiling_meters=ceil_m,
        ceiling_code=ceil_code,
        weather_phenomena=phen_str,
        temperature_c=temp_c,
        dew_point_c=dew_c,
        qnh_hpa=qnh_hpa,
        qnh_inhg=qnh_inhg,
        qfe_hpa=qfe_hpa,
        qfe_mmhg=qfe_mmhg,
        rvr_primary_meters=rvr_list[0] if len(rvr_list) >= 1 else None,
        rvr_secondary_meters=rvr_list[1] if len(rvr_list) >= 2 else None,
        sunrise_utc=sun["sunrise"],
        sunset_utc=sun["sunset"],
        raw_metar=clean_metar or f"METAR {station.icao} --:--Z",
        raw_taf=clean_taf or f"TAF {station.icao} --",
        source_label=source_label or pick(language, "ожидание", "awaiting", "garaşylýar"),
        snowtam_token=snowtam_tok,
        friction_coeff=fric,
        rwycc=rwycc,
        flight_category=flight_cat,
    )


def calculate_runway_components(
    designator: str,
    heading_deg: int,
    wind: WindData,
    rvr_meters: Optional[int] = None,
) -> RunwayCalculation:
    if wind.direction_deg is None or wind.speed_kt == 0:
        return RunwayCalculation(designator=designator, heading_deg=heading_deg, headwind_kt=0.0, crosswind_kt=0.0, rvr_meters=rvr_meters)
    angle_rad = math.radians(wind.direction_deg - heading_deg)
    hw = wind.speed_kt * math.cos(angle_rad)
    xw = abs(wind.speed_kt * math.sin(angle_rad))
    return RunwayCalculation(
        designator=designator,
        heading_deg=heading_deg,
        headwind_kt=hw,
        crosswind_kt=xw,
        is_tailwind=hw < -0.5,
        rvr_meters=rvr_meters,
    )


def compute_cloud_base_and_density_altitude(station: AirportStation, weather: DecodedWeather) -> Dict[str, Optional[int]]:
    cloud_base_m = None
    if weather.temperature_c is not None and weather.dew_point_c is not None:
        spread = max(0, weather.temperature_c - weather.dew_point_c)
        cloud_base_m = round(spread * 125)
    density_alt_ft = None
    isa_dev = None
    if weather.temperature_c is not None:
        elev_ft = UnitConverter.meters_to_feet(station.elevation_meters)
        qnh = weather.qnh_hpa if weather.qnh_hpa is not None else 1013
        press_alt_ft = elev_ft + (1013 - qnh) * 30
        isa_temp = 15.0 - (1.98 * (press_alt_ft / 1000.0))
        isa_dev = round(weather.temperature_c - isa_temp)
        density_alt_ft = round(press_alt_ft + 120.0 * (weather.temperature_c - isa_temp))
    return {
        "cloud_base_m": cloud_base_m,
        "cloud_base_ft": UnitConverter.meters_to_feet(cloud_base_m) if cloud_base_m is not None else None,
        "density_alt_ft": density_alt_ft,
        "density_alt_m": UnitConverter.feet_to_meters(density_alt_ft) if density_alt_ft is not None else None,
        "isa_dev": isa_dev,
    }


def parse_taf_timeline(raw_taf: str) -> List[Dict[str, str]]:
    clean = re.sub(r"\s+", " ", (raw_taf or "").strip())
    if not clean or clean == "--":
        return []
    parts = re.split(r"\s+(?=(?:TEMPO|BECMG|FM\d{4,6}|PROB(?:30|40)(?:\s+TEMPO)?)\b)", clean)
    slots = []
    for idx, p in enumerate(parts):
        upper = p.upper()
        if idx == 0:
            kind = "BASE"
        elif "TEMPO" in upper:
            kind = "TEMPO"
        elif "BECMG" in upper:
            kind = "BECMG"
        elif upper.startswith("FM"):
            kind = "FM"
        else:
            kind = "PROB"
        hazard = any(h in upper for h in ("TS", "CB", "FZ", "SQ", "+RA", "+SN", "0400", "0800", "G3"))
        period_m = re.search(r"\b(\d{4}/\d{4})\b", p)
        period = period_m.group(1) if period_m else ("BASE" if idx == 0 else kind)
        slots.append({"kind": kind, "period": period, "text": p, "hazard": "YES" if hazard else "NO"})
    return slots


def great_circle_km(lat1: float, lon1: float, lat2: float, lon2: float) -> Tuple[float, int]:
    r = 6371.0
    phi1, phi2 = math.radians(lat1), math.radians(lat2)
    dphi = math.radians(lat2 - lat1)
    dlam = math.radians(lon2 - lon1)
    a = math.sin(dphi / 2) ** 2 + math.cos(phi1) * math.cos(phi2) * math.sin(dlam / 2) ** 2
    dist = 2 * r * math.atan2(math.sqrt(a), math.sqrt(1 - a))
    y = math.sin(dlam) * math.cos(phi2)
    x = math.cos(phi1) * math.sin(phi2) - math.sin(phi1) * math.cos(phi2) * math.cos(dlam)
    bearing = round((math.degrees(math.atan2(y, x)) + 360) % 360)
    return dist, bearing


class NotamFeedParser:
    _ID_RE = re.compile(r"(?:\(\s*)?([A-Z]\d{3,4}/\d{2}|\d{2}/\d{3,4})\s+NOTAM([NRC])", re.I)
    _RWY_RE = re.compile(r"\b(?:RWY|RUNWAY|ВПП)\s*(\d{2}[LRC]?(?:/\d{2}[LRC]?)?)", re.I)

    @classmethod
    def parse_feed(
        cls,
        raw_feed: str,
        station: AirportStation,
        source_label: str = "NOTAM",
        language: AppLanguage = AppLanguage.RU,
        only_relevant: bool = True,
    ) -> List[NotamNotice]:
        text = cls._strip_html(raw_feed).strip()
        if not text:
            return []
        if text.startswith("{") or text.startswith("["):
            parsed = cls._parse_json(text, station, source_label, language)
        else:
            parsed = cls._parse_text(text, station, source_label, language)
        if only_relevant:
            parsed = [n for n in parsed if n.is_relevant_to_station]
        seen = set()
        dedup = []
        for n in parsed:
            k = (n.id, n.location_icao, n.raw_text[:64])
            if k not in seen:
                seen.add(k)
                dedup.append(n)
        sev_rank = {NotamSeverity.CRITICAL: 0, NotamSeverity.HIGH: 1, NotamSeverity.INFO: 2}
        dedup.sort(key=lambda n: (not n.is_relevant_to_station, sev_rank[n.severity], not n.is_important_highlight, not n.affected_runways, n.id))
        return dedup

    @classmethod
    def _parse_text(cls, text: str, station: AirportStation, source_label: str, lang: AppLanguage) -> List[NotamNotice]:
        matches = list(cls._ID_RE.finditer(text))
        if not matches:
            out = []
            for idx, line in enumerate(text.splitlines()):
                ln = line.strip()
                if len(ln) >= 15 and ("NOTAM" in ln.upper() or station.icao in ln.upper() or re.match(r"^!?[A-Z]{4}\s+\d{2}/\d{3,4}\b", ln)):
                    nid = (re.search(r"([A-Z]\d{3,4}/\d{2}|\d{2}/\d{3,4})", ln) or [None, f"NTM-{idx+1}"])[1]
                    icao = station.icao
                    for tok in re.findall(r"\b([A-Z]{4})\b", ln.upper()):
                        if tok not in ("NOTAM", "RWY", "CLSD", "PERM", "UTC"):
                            icao = tok
                            break
                    out.append(cls._build_notice(nid, icao, "", ln, None, None, None, None, None, ln, station, source_label, lang))
            return out

        blocks = []
        for i, m in enumerate(matches):
            end = matches[i + 1].start() if i + 1 < len(matches) else len(text)
            blk = text[m.start():end].strip()
            if len(blk) >= 16:
                blocks.append(blk)
        return [n for n in (cls._parse_block(b, station, source_label, lang) for b in blocks) if n is not None]

    @classmethod
    def _parse_json(cls, raw_json: str, station: AirportStation, source_label: str, lang: AppLanguage) -> List[NotamNotice]:
        try:
            obj = json.loads(raw_json)
        except Exception:
            return []
        if isinstance(obj, list):
            items = obj
        elif isinstance(obj, dict):
            items = obj.get("items") or obj.get("notams") or obj.get("features") or obj.get("data") or []
        else:
            return []
        out = []
        for idx, item in enumerate(items):
            if not isinstance(item, dict):
                continue
            props = item.get("properties") if isinstance(item.get("properties"), dict) else {}
            core = (
                props.get("coreNOTAMData", {}).get("notam")
                if isinstance(props.get("coreNOTAMData"), dict)
                else item.get("coreNOTAMData", {}).get("notam")
                if isinstance(item.get("coreNOTAMData"), dict)
                else props or item
            )
            if not isinstance(core, dict):
                core = item
            raw = next((str(v).strip() for v in (
                item.get("properties_raw"), core.get("all"), core.get("rawText"),
                core.get("icaoMessage"), core.get("text"), item.get("text")
            ) if v and str(v).strip()), "")
            if "Q)" in raw and "E)" in raw:
                blk = cls._parse_block(raw, station, source_label, lang)
                if blk:
                    out.append(blk)
                continue
            nid = str(core.get("number") or core.get("id") or f"NTM-{idx+1}").strip()
            loc = str(core.get("icaoLocation") or core.get("location") or core.get("icaoId") or station.icao).strip().upper()
            qcode = str(core.get("qCode") or core.get("classification") or "").strip()
            body = str(core.get("text") or raw).strip()
            if not body:
                continue
            out.append(cls._build_notice(
                nid, loc, qcode, body,
                core.get("effectiveStart") or core.get("validFrom"),
                core.get("effectiveEnd") or core.get("validTo"),
                core.get("minimumFL"), core.get("maximumFL"), core.get("schedule"),
                raw or f"{nid} {loc}: {body}", station, source_label, lang,
            ))
        return out

    @classmethod
    def _parse_block(cls, blk: str, station: AirportStation, source_label: str, lang: AppLanguage) -> Optional[NotamNotice]:
        m = cls._ID_RE.search(blk)
        nid = m.group(1).upper() if m else None
        if not nid:
            return None
        q_line = (re.search(r"\bQ\)\s*([^\n\r]+)", blk) or [None, ""])[1].strip()
        q_parts = q_line.split("/")
        qcode = q_parts[1].strip() if len(q_parts) > 1 else ""
        a_field = (re.search(r"\bA\)\s*([A-Z]{4}(?:\s+[A-Z]{4})*)", blk) or [None, ""])[1].strip()
        loc = a_field.split()[0].upper() if a_field else station.icao
        b_raw = (re.search(r"\bB\)\s*(\d{10})", blk) or [None, None])[1]
        c_raw = (re.search(r"\bC\)\s*(\d{10}(?:\s*EST)?|PERM)", blk) or [None, None])[1]
        d_raw = (re.search(r"\bD\)\s*([\s\S]*?)(?=\b[EFG]\)|\Z)", blk) or [None, None])[1]
        if d_raw:
            d_raw = re.sub(r"\s+", " ", d_raw).strip()
        e_raw = (re.search(r"\bE\)\s*([\s\S]*?)(?=\b[FG]\)|CREATED:|SOURCE:|\)\s*(?:[A-Z]\d{3,4}/\d{2}|\Z)|\Z)", blk) or [None, blk])[1]
        e_raw = re.sub(r"\s+", " ", e_raw).strip()
        f_raw = (re.search(r"\bF\)\s*([^\n\rG)]+)", blk) or [None, None])[1]
        g_raw = (re.search(r"\bG\)\s*([^\n\r)]+)", blk) or [None, None])[1]
        return cls._build_notice(nid, loc, qcode, e_raw, b_raw, c_raw, f_raw, g_raw, d_raw, blk, station, source_label, lang, a_field)

    @classmethod
    def _build_notice(
        cls, nid, loc, qcode, body, vfrom, vto, lower, upper, sched, raw_text, station: AirportStation, source_label: str, lang: AppLanguage, a_field: str = ""
    ) -> NotamNotice:
        u_q = qcode.upper()
        u_b = body.upper()
        rwys = []
        for rm in cls._RWY_RE.finditer(u_b):
            if rm.group(1).upper() not in rwys:
                rwys.append(rm.group(1).upper())
        for pair in station.runways:
            for d in (pair.primary_designator, pair.reciprocal_designator):
                if re.search(rf"\b{re.escape(d)}\b", u_b) and d not in rwys:
                    rwys.append(d)

        if u_q.startswith(("QIC", "QIG", "QIL", "QNV", "QND")):
            cat = NotamCategory.NAVAID_ILS
        elif u_q.startswith("QL"):
            cat = NotamCategory.LIGHTING
        elif u_q.startswith("QMR"):
            cat = NotamCategory.RUNWAY
        elif u_q.startswith(("QOB", "QOL")):
            cat = NotamCategory.OBSTACLE_CRANE
        elif u_q.startswith(("QMX", "QMA", "QMP")):
            cat = NotamCategory.TAXIWAY_APRON
        elif u_q.startswith(("QR", "QW", "QA")):
            cat = NotamCategory.AIRSPACE_TFR
        elif re.search(r"\b(ILS|LOC|LLZ|GP|VOR|DME|NDB)\b", u_b):
            cat = NotamCategory.NAVAID_ILS
        elif re.search(r"\b(PAPI|ALS|REIL|LIGHTS|LGT)\b", u_b):
            cat = NotamCategory.LIGHTING
        elif re.search(r"\b(RWY|RUNWAY|ВПП|TODA|TORA|LDA)\b", u_b):
            cat = NotamCategory.RUNWAY
        elif re.search(r"\b(OBST|CRANE|TOWER|КРАН)\b", u_b):
            cat = NotamCategory.OBSTACLE_CRANE
        elif re.search(r"\b(TWY|TAXIWAY|APRON|STAND|РД)\b", u_b):
            cat = NotamCategory.TAXIWAY_APRON
        elif re.search(r"\b(TFR|PROHIBITED|RESTRICTED|MILITARY)\b", u_b):
            cat = NotamCategory.AIRSPACE_TFR
        elif u_q.startswith("QF") or re.search(r"\b(AD CLSD|AERODROME|ATS|FUEL|RFFS)\b", u_b):
            cat = NotamCategory.AERODROME_OPS
        else:
            cat = NotamCategory.OTHER

        is_closed = bool(re.search(r"\b(CLSD|CLOSED|AD CLSD|ЗАКРЫТ)\b", u_b)) or u_q.endswith(("LC", "XX"))
        is_us = bool(re.search(r"\b(U/S|UNSERVICEABLE|INOP|NOT AVBL)\b", u_b)) or u_q.endswith(("AS", "AU"))
        if (is_closed and (rwys or "RWY" in u_b or "AD " in u_b)) or ("ILS" in u_b and is_us) or "TFR" in u_b or "PROHIBITED" in u_b:
            sev = NotamSeverity.CRITICAL
        elif is_closed or is_us or rwys or re.search(r"\b(CRANE|OBST|WIP|DISPLACED|PAPI|BRAKING)\b", u_b):
            sev = NotamSeverity.HIGH
        else:
            sev = NotamSeverity.INFO

        hint = (
            pick(lang, "ЗАКРЫТО", "CLOSED", "ÝAPYK") if re.search(r"\b(CLSD|CLOSED)\b", u_b)
            else pick(lang, "НЕ РАБОТАЕТ", "U/S", "IŞLEMEÝÄR") if re.search(r"\b(U/S|UNSERVICEABLE)\b", u_b)
            else pick(lang, "ПРЕПЯТСТВИЕ", "OBSTACLE", "PÄSGELÇILIK") if re.search(r"\b(CRANE|OBST)\b", u_b)
            else pick(lang, "РАБОТЫ (WIP)", "WIP", "ABATLAÝYŞ") if re.search(r"\b(WIP|MAINT)\b", u_b)
            else sev.label(lang)
        )
        rwy_part = f" {'/'.join(rwys)}" if rwys else ""
        headline = f"{cat.label(lang)}{rwy_part} · {hint}"
        relevant = (
            loc.upper() == station.icao.upper()
            or station.icao.upper() in a_field.upper().split()
            or bool(re.search(rf"\b{re.escape(station.icao.upper())}\b", raw_text.upper()))
        )
        return NotamNotice(
            id=nid,
            location_icao=loc,
            q_code=u_q,
            category=cat,
            severity=sev,
            headline=headline,
            summary=body[:180] + ("…" if len(body) > 180 else ""),
            raw_text=raw_text,
            valid_from_utc=cls._fmt_ts(vfrom),
            valid_to_utc=cls._fmt_ts(vto),
            lower_limit=str(lower).strip() if lower else None,
            upper_limit=str(upper).strip() if upper else None,
            schedule_text=sched,
            affected_runways=rwys,
            is_relevant_to_station=relevant,
            is_important_highlight=(sev != NotamSeverity.INFO or bool(rwys)),
            source_label=source_label,
        )

    @staticmethod
    def _fmt_ts(raw: Optional[str]) -> str:
        c = str(raw or "").strip().upper()
        if not c:
            return "--"
        if c == "PERM":
            return "PERM"
        digits = "".join(ch for ch in c if ch.isdigit())
        if len(digits) >= 10:
            return f"{digits[4:6]}/{digits[2:4]} {digits[6:8]}:{digits[8:10]}Z" + (" EST" if "EST" in c else "")
        return c

    @staticmethod
    def _strip_html(raw: str) -> str:
        if "<" not in raw:
            return raw
        t = re.sub(r"<br\s*/?>", "\n", raw, flags=re.I)
        t = re.sub(r"</?(?:pre|p|div|tr|td|li)[^>]*>", "\n", t, flags=re.I)
        t = re.sub(r"<[^>]+>", " ", t)
        return t.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")


class VoiceAerodromeAction(str):
    SWITCH_AIRPORT = "SWITCH_AIRPORT"
    OPEN_NOTAMS = "OPEN_NOTAMS"
    OPEN_TAF_FORECAST = "OPEN_TAF_FORECAST"
    OPEN_METAR_TABLE = "OPEN_METAR_TABLE"
    OPEN_COMPARISON = "OPEN_COMPARISON"
    OPEN_RUNWAY_WIND = "OPEN_RUNWAY_WIND"
    REFRESH_WEATHER = "REFRESH_WEATHER"
    UNKNOWN = "UNKNOWN"


@dataclass
class VoiceCommandResult:
    raw_transcript: str
    resolved_icao: Optional[str]
    action: str
    summary_ru: str
    summary_en: str
    summary_tk: str

    @property
    def has_match(self) -> bool:
        return self.action != VoiceAerodromeAction.UNKNOWN or self.resolved_icao is not None

    def summary(self, lang: AppLanguage) -> str:
        return self.summary_en if lang == AppLanguage.EN else (self.summary_tk if lang == AppLanguage.TK else self.summary_ru)


class VoiceAerodromeCommandParser:
    _NATO = {
        "alfa": "A", "alpha": "A", "альфа": "A", "bravo": "B", "браво": "B",
        "charlie": "C", "чарли": "C", "delta": "D", "дельта": "D", "echo": "E", "эхо": "E",
        "foxtrot": "F", "фокстрот": "F", "golf": "G", "гольф": "G", "hotel": "H", "отель": "H",
        "india": "I", "индия": "I", "juliet": "J", "juliett": "J", "джульетта": "J",
        "kilo": "K", "кило": "K", "lima": "L", "лима": "L", "mike": "M", "майк": "M",
        "november": "N", "новембер": "N", "oscar": "O", "оскар": "O", "papa": "P", "папа": "P",
        "quebec": "Q", "квебек": "Q", "romeo": "R", "ромео": "R", "sierra": "S", "сьерра": "S",
        "tango": "T", "танго": "T", "uniform": "U", "юниформ": "U", "victor": "V", "виктор": "V",
        "whiskey": "W", "виски": "W", "xray": "X", "x-ray": "X", "yankee": "Y", "янки": "Y",
        "zulu": "Z", "зулу": "Z",
    }
    _ALIASES = [
        (["мары", "mary", "utam"], "UTAM"),
        (["ашхабад", "ашгабад", "ashgabat", "aşgabat", "utaa"], "UTAA"),
        (["туркменбаши", "turkmenbashi", "türkmenbaşy", "utak"], "UTAK"),
        (["дашогуз", "dashoguz", "daşoguz", "utat"], "UTAT"),
        (["туркменабад", "туркменабат", "turkmenabat", "türkmenabat", "utav"], "UTAV"),
        (["балканабат", "balkanabat", "utan"], "UTAN"),
        (["керки", "kerki", "utae"], "UTAE"),
        (["дубай", "dubai", "omdb"], "OMDB"),
        (["стамбул", "istanbul", "ltfm"], "LTFM"),
        (["москва", "домодедово", "moscow", "uudd"], "UUDD"),
        (["ташкент", "tashkent", "uttt"], "UTTT"),
        (["баку", "baku", "ubbb"], "UBBB"),
        (["алматы", "almaty", "uaaa"], "UAAA"),
    ]
    _SKIP = {
        "NOTAM", "METAR", "TAF", "OPEN", "SHOW", "WIND", "CITY", "LOAD", "AUTO",
        "ALFA", "ECHO", "GOLF", "KILO", "LIMA", "MIKE", "PAPA", "XRAY", "ZULU",
    }

    @classmethod
    def parse(cls, transcript: str, favorites: Optional[List[str]] = None) -> VoiceCommandResult:
        clean = re.sub(r"\s+", " ", (transcript or "").strip())
        if not clean:
            return VoiceCommandResult(clean, None, VoiceAerodromeAction.UNKNOWN, "Ожидание команды…", "Waiting for voice…", "Ses garaşylýar…")
        lower = clean.lower()
        upper = clean.upper()

        words = [w for w in re.split(r"[\s,.;:!?-]+", lower) if w]
        streak = []
        icao = None
        for w in words:
            if w in cls._NATO:
                streak.append(cls._NATO[w])
                if len(streak) >= 4:
                    cand = "".join(streak[-4:])
                    if cand not in cls._SKIP:
                        icao = cand
                        break
            else:
                streak.clear()

        if not icao:
            for keys, code in cls._ALIASES:
                if any(re.search(rf"(?<!\w){re.escape(k)}(?!\w)", lower) for k in keys):
                    icao = code
                    break

        if not icao:
            for tok in re.findall(r"\b([A-Z]{4})\b", upper):
                if tok not in cls._SKIP:
                    icao = tok
                    break

        if any(k in upper for k in ("NOTAM", "НОТАМ", "DUÝDUR")):
            act = VoiceAerodromeAction.OPEN_NOTAMS
        elif any(k in upper for k in ("COMPAR", "СРАВН", "DEŇEŞ", "ALTERNATE")):
            act = VoiceAerodromeAction.OPEN_COMPARISON
        elif any(k in upper for k in ("TAF", "FORECAST", "ПРОГНОЗ", "ÇAKLAM")):
            act = VoiceAerodromeAction.OPEN_TAF_FORECAST
        elif any(k in upper for k in ("CROSSWIND", "БОКОВ", "GAPDAL", "RUNWAY")):
            act = VoiceAerodromeAction.OPEN_RUNWAY_WIND
        elif any(k in upper for k in ("TABL", "ТАБЛИЦ", "DECOD", "РАСШИФР")):
            act = VoiceAerodromeAction.OPEN_METAR_TABLE
        elif any(k in upper for k in ("REFRESH", "UPDATE", "ОБНОВ", "TÄZELE")):
            act = VoiceAerodromeAction.REFRESH_WEATHER
        elif icao:
            act = VoiceAerodromeAction.SWITCH_AIRPORT
        else:
            act = VoiceAerodromeAction.UNKNOWN

        suffix = f" ({icao})" if icao else ""
        return VoiceCommandResult(
            raw_transcript=transcript,
            resolved_icao=icao,
            action=act,
            summary_ru=f"{act}{suffix}" if act != VoiceAerodromeAction.UNKNOWN else f"Не распознано: «{clean}»",
            summary_en=f"{act}{suffix}" if act != VoiceAerodromeAction.UNKNOWN else f"Not matched: \"{clean}\"",
            summary_tk=f"{act}{suffix}" if act != VoiceAerodromeAction.UNKNOWN else f"Tapylmady: \"{clean}\"",
        )


def build_pilot_briefing(station: AirportStation, weather: DecodedWeather, calc: RunwayCalculation, lang: AppLanguage, wind_unit: WindSpeedUnit) -> str:
    spd = UnitConverter.format_wind_speed(weather.wind.speed_kt, wind_unit)
    wu = wind_unit.label(lang)
    wdir = "VRB" if weather.wind.is_variable else f"{weather.wind.direction_deg:03d}°" if weather.wind.direction_deg is not None else "--"
    gust = f" G{UnitConverter.format_wind_speed(weather.wind.gust_kt, wind_unit)}" if weather.wind.gust_kt else ""
    perf = compute_cloud_base_and_density_altitude(station, weather)
    xw = UnitConverter.wind_from_knots(calc.crosswind_kt, wind_unit)
    hw = UnitConverter.wind_from_knots(calc.headwind_kt, wind_unit)
    return pick(
        lang,
        f"[{station.icao} · {station.localized_city(lang)}] Категория {weather.flight_category.value}\n"
        f"• Ветер: {wdir} {spd}{gust} {wu} | ВПП {calc.designator}: {'попутный' if calc.is_tailwind else 'встречный'} {abs(hw):.1f} {wu}, боковой {xw:.1f} {wu}\n"
        f"• Видимость: {'CAVOK' if weather.is_cavok else str(weather.visibility_meters or '--') + ' м'} | ВНГО: {weather.ceiling_meters or '--'} м | QNH: {weather.qnh_hpa or '--'} гПа\n"
        f"• Расчёт: база облаков ~{perf['cloud_base_m'] or '--'} м | Плотн. высота DA: {perf['density_alt_ft'] or '--'} ft (ISA {perf['isa_dev'] or 0:+d}°C)\n"
        f"• Восход/Заход UTC: {weather.sunrise_utc} / {weather.sunset_utc}\n"
        f"• Рекомендация: контроль параметров захода на ВПП {calc.designator}.",
        f"[{station.icao} · {station.localized_city(lang)}] Flight Cat {weather.flight_category.value}\n"
        f"• Wind: {wdir} {spd}{gust} {wu} | RWY {calc.designator}: {'Tailwind' if calc.is_tailwind else 'Headwind'} {abs(hw):.1f} {wu}, Crosswind {xw:.1f} {wu}\n"
        f"• Visibility: {'CAVOK' if weather.is_cavok else str(weather.visibility_meters or '--') + ' m'} | Ceiling: {weather.ceiling_feet or '--'} ft | QNH: {weather.qnh_hpa or '--'} hPa\n"
        f"• Perf: Cloud Base ~{perf['cloud_base_m'] or '--'} m | Density Alt: {perf['density_alt_ft'] or '--'} ft (ISA {perf['isa_dev'] or 0:+d}°C)\n"
        f"• Sunrise/Sunset UTC: {weather.sunrise_utc} / {weather.sunset_utc}\n"
        f"• Advisory: monitor RWY {calc.designator} crosswind and approach minimums.",
        f"[{station.icao} · {station.localized_city(lang)}] Kategoriýa {weather.flight_category.value}\n"
        f"• Şemal: {wdir} {spd}{gust} {wu} | UGZ {calc.designator}: {'arka' if calc.is_tailwind else 'garşy'} {abs(hw):.1f} {wu}, gapdal {xw:.1f} {wu}\n"
        f"• Görüş: {'CAVOK' if weather.is_cavok else str(weather.visibility_meters or '--') + ' m'} | Araçäk: {weather.ceiling_meters or '--'} m | QNH: {weather.qnh_hpa or '--'} gPa\n"
        f"• Hasaplama: bulut esasy ~{perf['cloud_base_m'] or '--'} m | DA belentligi: {perf['density_alt_ft'] or '--'} ft (ISA {perf['isa_dev'] or 0:+d}°C)\n"
        f"• Gün doguşy/ýaşyşy UTC: {weather.sunrise_utc} / {weather.sunset_utc}\n"
        f"• Maslahat: UGZ {calc.designator} üçin şemal we gonuş çäklerini gözegçilikde saklaň.",
    )
