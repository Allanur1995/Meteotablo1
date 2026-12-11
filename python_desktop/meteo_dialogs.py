"""
Secondary Dialogs, Charts, Converters, Comparison Table, Flight Ops Hub,
NOTAM Inspector, Voice Input, and Corporate Proxy/Server Settings
for Meteotablo Python Desktop Edition.
"""
from __future__ import annotations

import math
import os
from pathlib import Path
import re
import sys
import threading
import tkinter as tk
from tkinter import filedialog, messagebox, scrolledtext, ttk
from typing import Callable, Dict, List, Optional

from meteo_domain import (
    SolarCalculator,
    UnitConverter,
    VoiceAerodromeCommandParser,
    build_pilot_briefing,
    calculate_runway_components,
    compute_cloud_base_and_density_altitude,
    great_circle_km,
    parse_metar_and_taf,
    parse_taf_timeline,
)
from meteo_glossary import (
    AVIATION_GLOSSARY,
    DecodedCodeItem,
    DecodedMessageResult,
    DecodedTokenSeverity,
    GlossaryCategory,
    MetarTafPlainDecoder,
    filter_glossary,
)
from meteo_models import (
    APP_TITLE,
    APP_VERSION,
    AUTHOR_EMAIL,
    AUTHOR_HANDLE,
    AUTHOR_NAME,
    COPYRIGHT_LINE,
    AirportCatalog,
    AirportStation,
    AlertConfig,
    AlertSeverity,
    AppLanguage,
    CloudAltitudeUnit,
    CockpitThemeMode,
    DataSourceMode,
    DecodedWeather,
    FavoriteRunway,
    FlightCategory,
    MONO_FONT,
    NotamCategory,
    NotamNotice,
    NotamSeverity,
    PALETTES,
    PressureUnit,
    ProxyMode,
    ServerConfig,
    ThemePalette,
    UI_FONT,
    VisibilityUnit,
    WeatherNotification,
    WindData,
    WindSpeedUnit,
    author_ownership_notice,
    pick,
)
from meteo_network import (
    GLOBAL_LOGS,
    MeteoRepository,
    WindHistoryPoint,
    WindowsProxyDetector,
    WindowsVoiceHelper,
)
from meteo_wind_rose import draw_wind_rose_anim, draw_wind_rose_dial

_ASSETS_DIR = getattr(sys, "_MEIPASS", os.path.dirname(os.path.abspath(__file__)))


def load_app_photo(filename: str) -> Optional[tk.PhotoImage]:
    """Load a bundled PNG icon via pure Tk PhotoImage (no Pillow dependency)."""
    try:
        path = os.path.join(_ASSETS_DIR, filename)
        if os.path.isfile(path):
            return tk.PhotoImage(file=path)
    except Exception:
        pass
    return None



def configure_ttk_style(master: tk.Misc, pal: ThemePalette) -> None:
    """Configure ttk Notebook, Treeview, Combobox, and Scrollbar to match active ThemePalette with large readable fonts."""
    try:
        style = ttk.Style(master)
        if "clam" in style.theme_names():
            style.theme_use("clam")
        style.configure("TNotebook", background=pal.bg, borderwidth=0)
        style.configure(
            "TNotebook.Tab",
            background=pal.button_bg,
            foreground=pal.text_secondary,
            padding=(14, 7),
            font=(UI_FONT, 11, "bold"),
        )
        style.map(
            "TNotebook.Tab",
            background=[("selected", pal.button_active_bg)],
            foreground=[("selected", pal.text_primary)],
        )
        style.configure(
            "Treeview",
            background=pal.field_bg,
            fieldbackground=pal.field_bg,
            foreground=pal.text_primary,
            rowheight=32,
            font=(UI_FONT, 11),
            bordercolor=pal.border,
        )
        style.map(
            "Treeview",
            background=[("selected", pal.button_active_bg)],
            foreground=[("selected", pal.text_primary)],
        )
        style.configure(
            "Treeview.Heading",
            background=pal.secondary_field_bg,
            foreground=pal.text_primary,
            font=(UI_FONT, 11, "bold"),
            relief="flat",
        )
        style.configure(
            "TCombobox",
            fieldbackground=pal.field_bg,
            background=pal.button_bg,
            foreground=pal.text_primary,
            arrowcolor=pal.text_primary,
        )
    except Exception:
        pass


def _center_window(win: tk.Toplevel, width: int, height: int) -> None:
    win.update_idletasks()
    sw = max(640, win.winfo_screenwidth())
    sh = max(480, win.winfo_screenheight())
    w = min(width, max(540, sw - 36))
    h = min(height, max(420, sh - 76))
    x = max(12, (sw - w) // 2)
    y = max(12, (sh - h) // 2)
    win.geometry(f"{w}x{h}+{x}+{y}")


def _make_scrollable_body(parent: tk.Misc, bg: str) -> tuple[tk.Canvas, tk.Frame]:
    """Create a vertically scrollable inner frame inside `parent` with mousewheel support."""
    wrap = tk.Frame(parent, bg=bg)
    wrap.pack(fill="both", expand=True)
    cv = tk.Canvas(wrap, bg=bg, highlightthickness=0)
    sb = ttk.Scrollbar(wrap, orient="vertical", command=cv.yview)
    cv.configure(yscrollcommand=sb.set)
    sb.pack(side="right", fill="y")
    cv.pack(side="left", fill="both", expand=True)

    inner = tk.Frame(cv, bg=bg)
    win_id = cv.create_window((0, 0), window=inner, anchor="nw")
    inner.bind("<Configure>", lambda _e: cv.configure(scrollregion=cv.bbox("all")))
    cv.bind("<Configure>", lambda e: cv.itemconfigure(win_id, width=e.width))

    def _on_wheel(event) -> None:
        if not cv.winfo_exists():
            return
        delta = getattr(event, "delta", 0)
        if delta:
            step = (-1 if delta > 0 else 1) if abs(delta) < 120 else int(-delta / 120)
            cv.yview_scroll(step, "units")

    cv.bind("<Enter>", lambda _e: cv.bind_all("<MouseWheel>", _on_wheel))
    cv.bind("<Leave>", lambda _e: cv.unbind_all("<MouseWheel>"))
    return cv, inner


def _flight_cat_color(cat: FlightCategory, pal: ThemePalette) -> str:
    return {
        FlightCategory.VFR: pal.positive_green,
        FlightCategory.MVFR: pal.accent_cyan,
        FlightCategory.IFR: pal.metar_amber,
        FlightCategory.LIFR: pal.negative_red,
    }.get(cat, pal.text_secondary)



class ConverterDialog(tk.Toplevel):
    """Multi-unit Aviation & General Calculator Converter."""

    def __init__(self, parent: tk.Misc, pal: ThemePalette, lang: AppLanguage) -> None:
        super().__init__(parent)
        self.pal = pal
        self.lang = lang
        self.title(pick(lang, "Конвертер величин", "Unit Converter", "Ölçeg konwerteri"))
        self.configure(bg=pal.bg)
        _center_window(self, 680, 560)

        self.tabs = ttk.Notebook(self)
        self.tabs.pack(fill="both", expand=True, padx=12, pady=12)

        self._build_unit_tab(
            pick(lang, "Ветер", "Wind", "Şemal"),
            ["kt", "m/s", "km/h", "mph"],
            UnitConverter.convert_wind,
            default_val="20",
        )
        self._build_unit_tab(
            pick(lang, "Давление", "Pressure", "Basyş"),
            ["hPa", "inHg", "mmHg", "PSI"],
            UnitConverter.convert_pressure,
            default_val="1013.25",
        )
        self._build_unit_tab(
            pick(lang, "Длина / Высота", "Length / Alt", "Uzynlyk / Belentlik"),
            ["m", "ft", "km", "NM", "SM"],
            UnitConverter.convert_length,
            default_val="1000",
        )
        self._build_unit_tab(
            pick(lang, "Температура", "Temperature", "Temperatura"),
            ["°C", "°F", "K"],
            UnitConverter.convert_temp,
            default_val="15",
        )
        self._build_reciprocal_tab()
        self._build_crosswind_tab()

    def _build_unit_tab(self, title: str, units: List[str], fn: Callable[[float, str, str], float], default_val: str) -> None:
        frame = tk.Frame(self.tabs, bg=self.pal.surface, padx=16, pady=16)
        self.tabs.add(frame, text=title)

        top = tk.Frame(frame, bg=self.pal.surface)
        top.pack(fill="x", pady=(0, 12))

        val_var = tk.StringVar(value=default_val)
        unit_var = tk.StringVar(value=units[0])
        tk.Label(top, text=pick(self.lang, "Значение:", "Value:", "Baha:"), bg=self.pal.surface, fg=self.pal.text_secondary, font=(UI_FONT, 12, "bold")).pack(side="left")
        entry = tk.Entry(top, textvariable=val_var, width=14, font=(MONO_FONT, 15, "bold"), bg=self.pal.field_bg, fg=self.pal.text_primary, insertbackground=self.pal.text_primary)
        entry.pack(side="left", padx=8)
        cmb = ttk.Combobox(top, textvariable=unit_var, values=units, state="readonly", width=8, font=(UI_FONT, 12, "bold"))
        cmb.pack(side="left", padx=4)

        out_frame = tk.Frame(frame, bg=self.pal.surface)
        out_frame.pack(fill="both", expand=True)
        labels: Dict[str, tk.Label] = {}
        for u in units:
            card = tk.Frame(out_frame, bg=self.pal.field_bg, highlightbackground=self.pal.border, highlightthickness=1, padx=14, pady=12)
            card.pack(fill="x", pady=5)
            tk.Label(card, text=u, bg=self.pal.field_bg, fg=self.pal.text_secondary, font=(UI_FONT, 13, "bold"), width=10, anchor="w").pack(side="left")
            lbl = tk.Label(card, text="--", bg=self.pal.field_bg, fg=self.pal.accent_cyan, font=(MONO_FONT, 16, "bold"), anchor="e")
            lbl.pack(side="right")
            labels[u] = lbl

        def recalc(*_args) -> None:
            try:
                raw = float(val_var.get().strip().replace(",", "."))
            except ValueError:
                for lbl in labels.values():
                    lbl.config(text="--")
                return
            src = unit_var.get()
            for u, lbl in labels.items():
                res = fn(raw, src, u)
                fmt = f"{res:.2f}" if abs(res) < 10000 else f"{res:,.1f}".replace(",", " ")
                lbl.config(text=f"{fmt} {u}")

        val_var.trace_add("write", recalc)
        unit_var.trace_add("write", recalc)
        recalc()

    def _build_reciprocal_tab(self) -> None:
        frame = tk.Frame(self.tabs, bg=self.pal.surface, padx=16, pady=16)
        self.tabs.add(frame, text=pick(self.lang, "Обратный курс", "Reciprocal Course", "Ters ugur"))

        hdg_var = tk.StringVar(value="354")
        tk.Label(frame, text=pick(self.lang, "Курс ВПП (001–360°):", "Heading (001–360°):", "UGZ ugry (001–360°):"), bg=self.pal.surface, fg=self.pal.text_secondary, font=(UI_FONT, 13, "bold")).pack(anchor="w")
        tk.Entry(frame, textvariable=hdg_var, font=(MONO_FONT, 18, "bold"), bg=self.pal.field_bg, fg=self.pal.text_primary, width=10).pack(anchor="w", pady=8)
        out = tk.Label(frame, text="174°", bg=self.pal.field_bg, fg=self.pal.positive_green, font=(MONO_FONT, 28, "bold"), padx=24, pady=20, highlightbackground=self.pal.border, highlightthickness=1)
        out.pack(fill="x", pady=12)

        def calc(*_args) -> None:
            try:
                v = int(float(hdg_var.get().strip()))
                rec = ((v + 179) % 360) + 1
                out.config(text=f"{v:03d}°  ⇄  {rec:03d}°  (RWY {round(rec / 10.0) or 36:02d})")
            except ValueError:
                out.config(text="--")

        hdg_var.trace_add("write", calc)
        calc()

    def _build_crosswind_tab(self) -> None:
        fr = tk.Frame(self.tabs, bg=self.pal.surface, padx=12, pady=10)
        self.tabs.add(fr, text=pick(self.lang, "Боковой ветер", "Crosswind Calc", "Gapdal şemal"))

        inp = tk.Frame(fr, bg=self.pal.field_bg, highlightbackground=self.pal.border, highlightthickness=1, padx=10, pady=8)
        inp.pack(fill="x", pady=(0, 8))
        rwy_var = tk.StringVar(value="354")
        wdir_var = tk.StringVar(value="270")
        wspd_var = tk.StringVar(value="18")
        wgst_var = tk.StringVar(value="")

        for lbl, var in [
            (pick(self.lang, "Курс ВПП°:", "RWY Hdg°:", "UGZ°:"), rwy_var),
            (pick(self.lang, "Напр.°:", "Wind°:", "Şemal°:"), wdir_var),
            (pick(self.lang, "Скор.(kt):", "Spd(kt):", "Tizl.(kt):"), wspd_var),
            (pick(self.lang, "Пор.(kt):", "Gst(kt):", "Güýç(kt):"), wgst_var),
        ]:
            tk.Label(inp, text=lbl, bg=self.pal.field_bg, fg=self.pal.text_secondary, font=(UI_FONT, 10, "bold")).pack(side="left")
            tk.Entry(inp, textvariable=var, width=5, font=(MONO_FONT, 12, "bold"), bg=self.pal.secondary_field_bg, fg=self.pal.text_primary, insertbackground=self.pal.text_primary).pack(side="left", padx=(3, 9))

        def flip_180() -> None:
            try:
                cur = int(float(rwy_var.get().strip()))
                rwy_var.set(f"{((cur + 179) % 360) + 1:03d}")
            except ValueError:
                rwy_var.set("174")

        tk.Button(
            inp,
            text="⇄ 180°",
            command=flip_180,
            bg=self.pal.button_active_bg,
            fg=self.pal.metar_amber,
            relief="flat",
            padx=9,
            pady=3,
            cursor="hand2",
            font=(UI_FONT, 10, "bold"),
        ).pack(side="right")

        quick = tk.Frame(fr, bg=self.pal.surface)
        quick.pack(fill="x", pady=(0, 6))
        tk.Label(quick, text=pick(self.lang, "Быстрые курсы:", "Quick RWY:", "Çalt UGZ:"), bg=self.pal.surface, fg=self.pal.text_muted, font=(UI_FONT, 9, "bold")).pack(side="left", padx=(0, 6))
        for q_lbl, q_deg in [("35L · 354°", "354"), ("17R · 174°", "174"), ("11R · 118°", "118"), ("29L · 298°", "298")]:
            tk.Button(
                quick,
                text=q_lbl,
                command=lambda d=q_deg: rwy_var.set(d),
                bg=self.pal.button_bg,
                fg=self.pal.text_primary,
                relief="flat",
                padx=8,
                pady=2,
                cursor="hand2",
                font=(MONO_FONT, 9, "bold"),
            ).pack(side="left", padx=2)

        res_lbl = tk.Label(fr, text="--", bg=self.pal.field_bg, fg=self.pal.accent_cyan, font=(MONO_FONT, 12, "bold"), padx=12, pady=8, highlightbackground=self.pal.border, highlightthickness=1)
        res_lbl.pack(fill="x", pady=(0, 8))
        cv = tk.Canvas(fr, bg=self.pal.surface, height=270, highlightbackground=self.pal.border_strong, highlightthickness=1)
        cv.pack(fill="both", expand=True)

        demo_alerts = AlertConfig(enabled=True, max_wind_kt=35, max_crosswind_kt=20)

        def calc_xw(*_args) -> None:
            cv.delete("all")
            try:
                r_hdg = int(float(rwy_var.get().strip())) % 360 or 360
                w_dir = int(float(wdir_var.get().strip())) % 360
                w_spd = max(0, int(float(wspd_var.get().strip())))
                g_raw = wgst_var.get().strip()
                w_gst = max(w_spd, int(float(g_raw))) if g_raw else None
            except ValueError:
                res_lbl.config(text="--")
                return

            r_des = f"{round(r_hdg / 10.0) or 36:02d}"
            opp_hdg = ((r_hdg + 179) % 360) + 1
            opp_des = f"{round(opp_hdg / 10.0) or 36:02d}"
            w_data = WindData(direction_deg=w_dir, speed_kt=w_spd, gust_kt=w_gst, is_variable=False)
            c = calculate_runway_components(r_des, r_hdg, w_data)
            hw_txt = pick(self.lang, "Попутный", "Tailwind", "Arka") if c.is_tailwind else pick(self.lang, "Встречный", "Headwind", "Garşy")
            res_lbl.config(
                text=f"RWY {r_des} ({r_hdg:03d}°)  |  {hw_txt}: {abs(c.headwind_kt):.1f} kt ({abs(c.headwind_kt)*0.5144:.1f} m/s)  |  "
                     + pick(self.lang, "Боковой", "Crosswind", "Gapdal")
                     + f": {c.crosswind_kt:.1f} kt ({c.crosswind_kt*0.5144:.1f} m/s)"
            )
            fake_wx = DecodedWeather(
                station_icao="CALC",
                observation_time_utc="--:--Z",
                wind=w_data,
                visibility_meters=9999,
                is_cavok=True,
                clouds=[],
                ceiling_feet=None,
                ceiling_meters=None,
                ceiling_code=None,
                weather_phenomena="",
                temperature_c=15,
                dew_point_c=5,
                qnh_hpa=1013,
                qnh_inhg=29.92,
                qfe_hpa=1013,
                qfe_mmhg=760,
                rvr_primary_meters=None,
                rvr_secondary_meters=None,
                sunrise_utc="06:00Z",
                sunset_utc="18:00Z",
                raw_metar="",
                raw_taf="",
                source_label="CALC",
            )
            draw_wind_rose_dial(
                cv,
                self.pal,
                self.lang,
                WindSpeedUnit.KT,
                demo_alerts,
                fake_wx,
                r_des,
                r_hdg,
                opp_des,
                opp_hdg,
                None,
                0.0,
            )

        for v in (rwy_var, wdir_var, wspd_var, wgst_var):
            v.trace_add("write", calc_xw)
        cv.bind("<Configure>", calc_xw)
        calc_xw()


class ComparisonDialog(tk.Toplevel):
    """Side-by-side Aerodrome Weather Comparison Table."""

    def __init__(
        self,
        parent: tk.Misc,
        pal: ThemePalette,
        lang: AppLanguage,
        repo: MeteoRepository,
        cfg: ServerConfig,
        alerts: AlertConfig,
        wind_unit: WindSpeedUnit,
        icaos: List[str],
        cache: Dict[str, DecodedWeather],
        on_select_station: Callable[[str], None],
    ) -> None:
        super().__init__(parent)
        self.pal = pal
        self.lang = lang
        self.repo = repo
        self.cfg = cfg
        self.alerts = alerts
        self.wind_unit = wind_unit
        self.icaos = list(dict.fromkeys(icaos))
        self.cache = cache
        self.on_select_station = on_select_station

        self.title(pick(lang, "Сравнение аэродромов (Основной / Запасные)", "Aerodrome Comparison (Main / Alternate)", "Aerodromlary deňeşdirmek"))
        self.configure(bg=pal.bg)
        _center_window(self, 1020, 560)

        hdr = tk.Frame(self, bg=pal.bg, padx=12, pady=10)
        hdr.pack(fill="x")
        tk.Label(hdr, text=pick(lang, "Двойной клик по строке открывает аэродром на главном табло", "Double-click a row to open station on main board", "Setire iki gezek bassaňyz esasy ekrana geçer"), bg=pal.bg, fg=pal.text_secondary, font=(UI_FONT, 11, "bold")).pack(side="left")
        self.status_lbl = tk.Label(hdr, text="", bg=pal.bg, fg=pal.accent_cyan, font=(UI_FONT, 11, "bold"))
        self.status_lbl.pack(side="left", padx=16)
        tk.Button(hdr, text=pick(lang, "Обновить все", "Refresh All", "Ählisini täzele"), command=self._refresh_all, bg=pal.button_active_bg, fg=pal.text_primary, relief="flat", padx=14, pady=6, cursor="hand2", font=(UI_FONT, 11, "bold")).pack(side="right")

        cols = ("icao", "city", "cat", "wind", "xwind", "vis", "ceil", "qnh", "temp", "alert")
        self.tree = ttk.Treeview(self, columns=cols, show="headings", height=16)
        headings = {
            "icao": "ICAO",
            "city": pick(lang, "Аэродром", "Aerodrome", "Aerodrom"),
            "cat": pick(lang, "Кат.", "Cat", "Kat"),
            "wind": pick(lang, "Ветер", "Wind", "Şemal"),
            "xwind": pick(lang, "Бок. max", "Max XW", "Gapdal"),
            "vis": pick(lang, "Видимость", "Visibility", "Görüş"),
            "ceil": pick(lang, "ВНГО", "Ceiling", "Bulut"),
            "qnh": "QNH / QFE",
            "temp": "T / Td",
            "alert": pick(lang, "Лимиты", "Limits", "Çäkler"),
        }
        widths = {"icao": 65, "city": 150, "cat": 65, "wind": 135, "xwind": 85, "vis": 95, "ceil": 85, "qnh": 115, "temp": 85, "alert": 130}
        for c in cols:
            self.tree.heading(c, text=headings[c])
            self.tree.column(c, width=widths[c], anchor="center" if c != "city" else "w")
        self.tree.pack(fill="both", expand=True, padx=12, pady=(0, 12))
        self.tree.bind("<Double-1>", self._on_double)

        self._populate()

    def _populate(self) -> None:
        self.tree.delete(*self.tree.get_children())
        for code in self.icaos:
            st = AirportCatalog.find_or_default(code)
            w = self.cache.get(code)
            if not w:
                self.tree.insert("", "end", iid=code, values=(code, st.localized_city(self.lang), "--", "--", "--", "--", "--", "--", "--", pick(self.lang, "Нет данных", "No data", "Maglumat ýok")))
                continue
            max_xw = 0.0
            for pair in st.runways:
                c1 = calculate_runway_components(pair.primary_designator, pair.primary_heading_deg, w.wind)
                max_xw = max(max_xw, c1.crosswind_kt)
            w_dir = "VRB" if w.wind.is_variable else (f"{w.wind.direction_deg:03d}°" if w.wind.direction_deg is not None else "--")
            w_spd = UnitConverter.format_wind_speed(w.wind.speed_kt, self.wind_unit)
            g_str = f"G{UnitConverter.format_wind_speed(w.wind.gust_kt, self.wind_unit)}" if w.wind.gust_kt else ""
            wind_txt = f"{w_dir} {w_spd}{g_str} {self.wind_unit.label(self.lang)}"
            xw_txt = f"{UnitConverter.wind_from_knots(max_xw, self.wind_unit):.1f}"
            vis_txt = "CAVOK" if w.is_cavok else (f"{w.visibility_meters} м" if w.visibility_meters is not None else "--")
            ceil_txt = f"{w.ceiling_meters} м" if w.ceiling_meters is not None else "--"
            qnh_txt = f"{w.qnh_hpa or '--'} / {w.qfe_hpa or '--'}"
            t_txt = f"{w.temperature_c if w.temperature_c is not None else '--'}/{w.dew_point_c if w.dew_point_c is not None else '--'}°"

            breaches = []
            if self.alerts.enabled:
                if max(w.wind.speed_kt, w.wind.gust_kt or 0) > self.alerts.max_wind_kt:
                    breaches.append("WIND")
                if max_xw > self.alerts.max_crosswind_kt:
                    breaches.append("XW")
                if w.visibility_meters is not None and w.visibility_meters < self.alerts.min_visibility_m:
                    breaches.append("VIS")
                if w.ceiling_feet is not None and w.ceiling_feet < self.alerts.min_ceiling_ft:
                    breaches.append("CEIL")
            alert_txt = ", ".join(breaches) if breaches else "OK"
            self.tree.insert("", "end", iid=code, values=(code, st.localized_city(self.lang), w.flight_category.value, wind_txt, xw_txt, vis_txt, ceil_txt, qnh_txt, t_txt, alert_txt))

    def _on_double(self, _evt=None) -> None:
        sel = self.tree.selection()
        if sel:
            self.on_select_station(sel[0])
            self.destroy()

    def _refresh_all(self) -> None:
        self.status_lbl.config(text=pick(self.lang, "Загрузка...", "Fetching...", "Ýüklenýär..."))

        def worker() -> None:
            for code in self.icaos:
                st = AirportCatalog.find_or_default(code)
                out = self.repo.fetch_station_weather(st, self.cfg, self.lang)
                if out.weather:
                    self.cache[code] = out.weather
            if self.winfo_exists():
                self.after(0, self._finish_refresh)

        threading.Thread(target=worker, daemon=True).start()

    def _finish_refresh(self) -> None:
        self._populate()
        self.status_lbl.config(text=pick(self.lang, "Обновлено", "Updated", "Täzelendi"))


class TrendsDialog(tk.Toplevel):
    """24-Hour Historical METAR Wind Speed / Gusts / Direction / QNH Canvas Chart."""

    def __init__(
        self,
        parent: tk.Misc,
        pal: ThemePalette,
        lang: AppLanguage,
        station: AirportStation,
        wind_unit: WindSpeedUnit,
        max_wind_kt: int,
        points: List[WindHistoryPoint],
        on_refresh_history: Callable[[Callable[[List[WindHistoryPoint]], None]], None],
    ) -> None:
        super().__init__(parent)
        self.pal = pal
        self.lang = lang
        self.station = station
        self.wind_unit = wind_unit
        self.max_wind_kt = max_wind_kt
        self.points = points
        self.on_refresh_history = on_refresh_history
        self.window_hours = 24

        self.title(f"{station.icao} · " + pick(lang, "Графики ветра и давления (24 ч)", "Wind & QNH Trends (24h)", "Şemal we basyş grafigi (24 sag)"))
        self.configure(bg=pal.bg)
        _center_window(self, 940, 620)

        top = tk.Frame(self, bg=pal.bg, padx=12, pady=10)
        top.pack(fill="x")
        tk.Label(top, text=f"{station.icao} ({station.localized_city(lang)})", bg=pal.bg, fg=pal.text_primary, font=(UI_FONT, 14, "bold")).pack(side="left")

        for hrs in (3, 6, 12, 24):
            tk.Button(top, text=f"{hrs}h", command=lambda h=hrs: self._set_hours(h), bg=pal.button_bg, fg=pal.text_primary, relief="flat", padx=11, pady=5, cursor="hand2", font=(UI_FONT, 11, "bold")).pack(side="left", padx=4)

        self.info_lbl = tk.Label(top, text=f"{len(self.points)} obs", bg=pal.bg, fg=pal.accent_cyan, font=(UI_FONT, 11, "bold"))
        self.info_lbl.pack(side="left", padx=12)
        tk.Button(top, text=pick(lang, "Загрузить историю 24ч", "Fetch 24h History", "24 sag taryhy al"), command=self._reload, bg=pal.button_active_bg, fg=pal.text_primary, relief="flat", padx=14, pady=5, cursor="hand2", font=(UI_FONT, 11, "bold")).pack(side="right")

        nb = ttk.Notebook(self)
        nb.pack(fill="both", expand=True, padx=12, pady=(0, 12))

        charts_fr = tk.Frame(nb, bg=pal.bg)
        nb.add(charts_fr, text=pick(lang, "Графики ветра и QNH", "Wind & QNH Charts", "Şemal we QNH grafik"))
        raw_fr = tk.Frame(nb, bg=pal.surface, padx=10, pady=10)
        nb.add(raw_fr, text=pick(lang, "Сводки за 24 часа", "24h METAR Feed", "24 sag METAR sanawy"))

        self.wind_canvas = tk.Canvas(charts_fr, bg=pal.surface, highlightthickness=1, highlightbackground=pal.border, height=260)
        self.wind_canvas.pack(fill="both", expand=True, pady=(4, 6))

        self.qnh_canvas = tk.Canvas(charts_fr, bg=pal.surface, highlightthickness=1, highlightbackground=pal.border, height=180)
        self.qnh_canvas.pack(fill="both", expand=True)

        self.raw_hist_box = scrolledtext.ScrolledText(raw_fr, wrap="word", bg=pal.field_bg, fg=pal.text_primary, font=(MONO_FONT, 12))
        self.raw_hist_box.pack(fill="both", expand=True)

        self.wind_canvas.bind("<Configure>", lambda _e: self._draw())
        self.qnh_canvas.bind("<Configure>", lambda _e: self._draw())
        self._draw()

    def _set_hours(self, h: int) -> None:
        self.window_hours = h
        self._draw()

    def _reload(self) -> None:
        self.info_lbl.config(text=pick(self.lang, "Загрузка 24ч...", "Loading 24h...", "Ýüklenýär..."))

        def cb(new_pts: List[WindHistoryPoint]) -> None:
            if not self.winfo_exists():
                return
            self.points = new_pts
            self.info_lbl.config(text=f"{len(self.points)} obs")
            self._draw()

        self.on_refresh_history(cb)

    def _filtered_points(self) -> List[WindHistoryPoint]:
        if not self.points:
            return []
        latest = max(p.epoch_sec for p in self.points)
        cutoff = latest - self.window_hours * 3600
        pts = [p for p in self.points if p.epoch_sec >= cutoff]
        return pts if pts else self.points[-8:]

    def _draw(self) -> None:
        self.wind_canvas.delete("all")
        self.qnh_canvas.delete("all")
        pts = self._filtered_points()

        for cv, title in (
            (self.wind_canvas, pick(self.lang, f"Скорость и порывы ветра ({self.wind_unit.label(self.lang)}) + Направление", f"Wind Speed & Gusts ({self.wind_unit.label(self.lang)}) + Direction", f"Şemal tizligi we ugry ({self.wind_unit.label(self.lang)})")),
            (self.qnh_canvas, pick(self.lang, "Давление QNH (гПа)", "Pressure QNH (hPa)", "QNH basyşy (gPa)")),
        ):
            w = max(cv.winfo_width(), 300)
            h = max(cv.winfo_height(), 140)
            cv.create_text(14, 12, text=title, anchor="nw", fill=self.pal.text_primary, font=(UI_FONT, 12, "bold"))
            if len(pts) < 1:
                cv.create_text(w / 2, h / 2, text=pick(self.lang, "Нажмите «Загрузить историю 24ч» или обновите погоду", "Click 'Fetch 24h History' or refresh weather", "«24 sag taryhy al» düwmesine basyň"), fill=self.pal.text_muted, font=(UI_FONT, 12, "bold"))

        self.raw_hist_box.configure(state="normal")
        self.raw_hist_box.delete("1.0", "end")
        if pts:
            for p in reversed(pts):
                fallback_txt = f"{p.direction_deg if p.direction_deg is not None else 'VRB'}° {p.speed_kt}kt QNH {p.qnh_hpa}"
                line = f"[{p.timestamp_utc}] {p.raw_metar or fallback_txt}\n"
                self.raw_hist_box.insert("end", line)
        else:
            self.raw_hist_box.insert("end", pick(self.lang, "Нет истории. Нажмите «Загрузить историю 24ч».", "No history yet. Click 'Fetch 24h History'.", "Taryh ýok. «24 sag taryhy al» düwmesine basyň."))
        self.raw_hist_box.configure(state="disabled")

        if not pts:
            return

        # Draw Wind Chart
        w = max(self.wind_canvas.winfo_width(), 400)
        h = max(self.wind_canvas.winfo_height(), 220)
        pad_l, pad_r, pad_t, pad_b = 54, 24, 36, 42
        plot_w = max(40, w - pad_l - pad_r)
        plot_h = max(40, h - pad_t - pad_b)

        vals_spd = [UnitConverter.wind_from_knots(p.speed_kt, self.wind_unit) for p in pts]
        vals_gst = [UnitConverter.wind_from_knots(p.gust_kt, self.wind_unit) if p.gust_kt else None for p in pts]
        thresh = UnitConverter.wind_from_knots(self.max_wind_kt, self.wind_unit)
        max_y = max([10.0, thresh * 1.1] + vals_spd + [g for g in vals_gst if g is not None])

        for i in range(5):
            frac = i / 4.0
            y = pad_t + plot_h - frac * plot_h
            self.wind_canvas.create_line(pad_l, y, pad_l + plot_w, y, fill=self.pal.border, dash=(2, 4))
            self.wind_canvas.create_text(pad_l - 8, y, text=f"{frac * max_y:.0f}", anchor="e", fill=self.pal.text_muted, font=("Consolas", 9))

        # Threshold dashed line
        y_th = pad_t + plot_h - (thresh / max_y) * plot_h
        self.wind_canvas.create_line(pad_l, y_th, pad_l + plot_w, y_th, fill=self.pal.negative_red, dash=(6, 4), width=1.5)
        self.wind_canvas.create_text(pad_l + plot_w - 4, y_th - 8, text=f"Limit {thresh:.0f}", anchor="e", fill=self.pal.negative_red, font=("Segoe UI", 8, "bold"))

        coords_spd = []
        coords_gst = []
        n = len(pts)
        for idx, p in enumerate(pts):
            x = pad_l + (plot_w * 0.5 if n == 1 else (idx / (n - 1)) * plot_w)
            y = pad_t + plot_h - (vals_spd[idx] / max_y) * plot_h
            coords_spd.append((x, y))
            if vals_gst[idx] is not None:
                yg = pad_t + plot_h - (vals_gst[idx] / max_y) * plot_h
                coords_gst.append((x, yg))

            # Time labels (sparse)
            step = max(1, n // 6)
            if idx % step == 0 or idx == n - 1:
                self.wind_canvas.create_text(x, pad_t + plot_h + 14, text=p.timestamp_utc.replace(" UTC", ""), fill=self.pal.text_muted, font=("Consolas", 8))

            # Direction arrow above point
            if p.direction_deg is not None:
                rad = math.radians((p.direction_deg + 180) % 360)
                dx = math.sin(rad) * 8
                dy = -math.cos(rad) * 8
                self.wind_canvas.create_line(x - dx, pad_t - 10 - dy, x + dx, pad_t - 10 + dy, arrow=tk.LAST, fill=self.pal.accent_cyan, width=1.6)

        if len(coords_spd) >= 2:
            flat = [v for xy in coords_spd for v in xy]
            self.wind_canvas.create_line(*flat, fill=self.pal.accent_cyan, width=2.4, smooth=False)
        for _idx, (x, y) in enumerate(coords_spd):
            self.wind_canvas.create_oval(x - 3.5, y - 3.5, x + 3.5, y + 3.5, fill=self.pal.accent_cyan, outline=self.pal.surface)
        for x, yg in coords_gst:
            self.wind_canvas.create_oval(x - 4, yg - 4, x + 4, yg + 4, fill=self.pal.metar_amber, outline=self.pal.surface)

        # Draw QNH Chart
        qw = max(self.qnh_canvas.winfo_width(), 400)
        qh = max(self.qnh_canvas.winfo_height(), 160)
        q_pad_t, q_pad_b = 34, 28
        q_plot_w = max(40, qw - pad_l - pad_r)
        q_plot_h = max(30, qh - q_pad_t - q_pad_b)
        q_vals = [(idx, p.qnh_hpa) for idx, p in enumerate(pts) if p.qnh_hpa is not None]
        if q_vals:
            q_min = min(v for _, v in q_vals) - 2
            q_max = max(v for _, v in q_vals) + 2
            span = max(4, q_max - q_min)
            for frac in (0.0, 0.5, 1.0):
                y = q_pad_t + q_plot_h - frac * q_plot_h
                self.qnh_canvas.create_line(pad_l, y, pad_l + q_plot_w, y, fill=self.pal.border, dash=(2, 4))
                self.qnh_canvas.create_text(pad_l - 8, y, text=f"{q_min + frac * span:.0f}", anchor="e", fill=self.pal.text_muted, font=("Consolas", 9))

            q_coords = []
            for idx, v in q_vals:
                x = pad_l + (q_plot_w * 0.5 if n == 1 else (idx / (n - 1)) * q_plot_w)
                y = q_pad_t + q_plot_h - ((v - q_min) / span) * q_plot_h
                q_coords.append((x, y))
            if len(q_coords) >= 2:
                self.qnh_canvas.create_line(*[c for xy in q_coords for c in xy], fill=self.pal.positive_green, width=2.2)
            for x, y in q_coords:
                self.qnh_canvas.create_oval(x - 3, y - 3, x + 3, y + 3, fill=self.pal.positive_green, outline="")


class MetarTableDialog(tk.Toplevel):
    """Structured METAR & TAF Table matching Android MetarTableScreen & AviationWeatherTable."""

    def __init__(
        self,
        parent: tk.Misc,
        pal: ThemePalette,
        lang: AppLanguage,
        station: AirportStation,
        weather: DecodedWeather,
        wind_unit: WindSpeedUnit,
        pressure_unit: PressureUnit,
        cloud_unit: CloudAltitudeUnit = CloudAltitudeUnit.METERS,
        visibility_unit: VisibilityUnit = VisibilityUnit.METERS,
        alert_cfg: Optional[AlertConfig] = None,
        on_open_decoder: Optional[Callable[[], None]] = None,
        on_open_abbreviations: Optional[Callable[[], None]] = None,
    ) -> None:
        super().__init__(parent)
        self.pal = pal
        self.lang = lang
        self.station = station
        self.weather = weather
        self.wind_unit = wind_unit
        self.pressure_unit = pressure_unit
        self.cloud_unit = cloud_unit
        self.visibility_unit = visibility_unit
        self.alert_cfg = alert_cfg or AlertConfig()
        self.on_open_decoder = on_open_decoder
        self.on_open_abbreviations = on_open_abbreviations
        self.active_tab = "ALL"

        self.title(f"{station.icao} · " + pick(lang, "Таблица METAR и TAF", "METAR & TAF Table", "METAR we TAF tablisasy"))
        self.configure(bg=pal.bg)
        _center_window(self, 980, 720)

        # Header + unit toggles + quick actions
        hdr = tk.Frame(self, bg=pal.surface, highlightbackground=pal.border_strong, highlightthickness=1, padx=12, pady=8)
        hdr.pack(fill="x", padx=10, pady=(10, 6))

        top_row = tk.Frame(hdr, bg=pal.surface)
        top_row.pack(fill="x")
        tk.Label(
            top_row,
            text=f"☰ {pick(lang, 'Таблица METAR / TAF', 'METAR / TAF Table', 'METAR / TAF Tablisasy')} · {station.icao}",
            bg=pal.surface,
            fg=pal.text_primary,
            font=(UI_FONT, 13, "bold"),
        ).pack(side="left")

        cat_col = _flight_cat_color(weather.flight_category, pal)
        tk.Label(
            top_row,
            text=weather.flight_category.value,
            bg=cat_col,
            fg="#FFFFFF",
            font=(MONO_FONT, 10, "bold"),
            padx=8,
            pady=2,
        ).pack(side="left", padx=10)

        tk.Label(
            top_row,
            text=f"{station.localized_city(lang)} · {station.elevation_meters}m · METAR {weather.observation_time_utc}",
            bg=pal.surface,
            fg=pal.text_secondary,
            font=(UI_FONT, 10, "bold"),
        ).pack(side="left")

        if on_open_abbreviations is not None:
            tk.Button(
                top_row,
                text="▤ " + pick(lang, "Коды", "Codes", "Kodlar"),
                command=lambda: (self.destroy(), on_open_abbreviations()),
                bg=pal.button_bg,
                fg=pal.text_primary,
                highlightbackground=pal.border,
                highlightthickness=1,
                relief="flat",
                padx=9,
                pady=3,
                cursor="hand2",
                font=(UI_FONT, 10, "bold"),
            ).pack(side="right", padx=(4, 0))
        if on_open_decoder is not None:
            tk.Button(
                top_row,
                text="◈ " + pick(lang, "Декодер", "Decoder", "Dekoder"),
                command=lambda: (self.destroy(), on_open_decoder()),
                bg=pal.button_active_bg,
                fg=pal.accent_cyan,
                highlightbackground=pal.accent_cyan,
                highlightthickness=1,
                relief="flat",
                padx=9,
                pady=3,
                cursor="hand2",
                font=(UI_FONT, 10, "bold"),
            ).pack(side="right", padx=(4, 0))

        # Controls + tabs row
        ctrl = tk.Frame(hdr, bg=pal.surface)
        ctrl.pack(fill="x", pady=(6, 0))

        self.tab_btns: Dict[str, tk.Button] = {}
        for mode, lbl in [
            ("ALL", pick(lang, "Все (METAR + TAF)", "All (METAR + TAF)", "Ählisi (METAR + TAF)")),
            ("METAR", "METAR"),
            ("TAF", "TAF"),
        ]:
            b = tk.Button(
                ctrl,
                text=lbl,
                command=lambda m=mode: self._set_tab(m),
                bg=pal.button_bg,
                fg=pal.text_primary,
                highlightbackground=pal.border,
                highlightthickness=1,
                relief="flat",
                padx=11,
                pady=4,
                cursor="hand2",
                font=(UI_FONT, 10, "bold"),
            )
            b.pack(side="left", padx=(0, 5))
            self.tab_btns[mode] = b

        self.wind_btn = tk.Button(ctrl, text="", command=self._cycle_wind, bg=pal.secondary_field_bg, fg=pal.text_primary, relief="flat", padx=8, pady=4, cursor="hand2", font=(UI_FONT, 10, "bold"))
        self.wind_btn.pack(side="right", padx=2)
        self.press_btn = tk.Button(ctrl, text="", command=self._cycle_press, bg=pal.secondary_field_bg, fg=pal.text_primary, relief="flat", padx=8, pady=4, cursor="hand2", font=(UI_FONT, 10, "bold"))
        self.press_btn.pack(side="right", padx=2)
        self.cloud_btn = tk.Button(ctrl, text="", command=self._cycle_cloud, bg=pal.secondary_field_bg, fg=pal.text_primary, relief="flat", padx=8, pady=4, cursor="hand2", font=(UI_FONT, 10, "bold"))
        self.cloud_btn.pack(side="right", padx=2)
        self.vis_btn = tk.Button(ctrl, text="", command=self._cycle_vis, bg=pal.secondary_field_bg, fg=pal.text_primary, relief="flat", padx=8, pady=4, cursor="hand2", font=(UI_FONT, 10, "bold"))
        self.vis_btn.pack(side="right", padx=2)

        body_host = tk.Frame(self, bg=pal.bg)
        body_host.pack(fill="both", expand=True, padx=10, pady=(0, 8))
        _cv, self.scroll_box = _make_scrollable_body(body_host, pal.bg)

        foot = tk.Frame(self, bg=pal.bg, padx=10, pady=6)
        foot.pack(fill="x")
        tk.Label(
            foot,
            text=pick(lang, f"Источник: {weather.source_label} · {weather.observation_time_utc}", f"Source: {weather.source_label} · {weather.observation_time_utc}", f"Çeşme: {weather.source_label} · {weather.observation_time_utc}"),
            bg=pal.bg,
            fg=pal.text_secondary,
            font=(UI_FONT, 10),
        ).pack(side="left")
        tk.Button(
            foot,
            text=pick(lang, "Закрыть", "Close", "Ýap"),
            command=self.destroy,
            bg=pal.button_bg,
            fg=pal.text_primary,
            relief="flat",
            padx=14,
            pady=4,
            cursor="hand2",
            font=(UI_FONT, 10, "bold"),
        ).pack(side="right")

        self._render()

    def _set_tab(self, m: str) -> None:
        self.active_tab = m
        self._render()

    def _cycle_wind(self) -> None:
        self.wind_unit = self.wind_unit.next()
        self._render()

    def _cycle_press(self) -> None:
        self.pressure_unit = self.pressure_unit.next()
        self._render()

    def _cycle_cloud(self) -> None:
        self.cloud_unit = self.cloud_unit.next()
        self._render()

    def _cycle_vis(self) -> None:
        self.visibility_unit = self.visibility_unit.next()
        self._render()

    @staticmethod
    def _classify_token(tok: str, lang: AppLanguage) -> tuple[str, bool]:
        u = tok.upper().rstrip("=")
        if u in ("METAR", "SPECI", "TAF"):
            return pick(lang, "Тип", "Type", "Görnüş"), False
        if re.match(r"^[A-Z]{4}$", u) and u not in ("CAVOK", "NOSIG", "TEMPO", "BECMG", "AUTO"):
            return "ICAO", False
        if re.match(r"^\d{6}Z$", u):
            return pick(lang, "Время", "Time", "Wagt"), False
        if re.match(r"^(\d{3}|VRB)\d{2,3}(G\d{2,3})?(KT|MPS|KPH)$", u):
            return pick(lang, "Ветер", "Wind", "Şemal"), True
        if re.match(r"^\d{3}V\d{3}$", u):
            return pick(lang, "Сектор", "Sector", "Sektor"), False
        if u == "CAVOK" or re.match(r"^(\d{4}|\d+SM)$", u):
            return pick(lang, "Видим.", "Visib.", "Görüş"), True
        if re.match(r"^(FEW|SCT|BKN|OVC|VV)\d{3}", u) or u in ("NSC", "SKC", "CLR"):
            return pick(lang, "Облака", "Clouds", "Bulut"), False
        if re.match(r"^M?\d{2}/(M?\d{2}|//)$", u):
            return "T / DP", False
        if re.match(r"^[QA]\d{4}$", u):
            return "QNH", True
        if re.match(r"^R\d{2}[LRC]?/", u):
            return pick(lang, "ВПП", "RWY", "UGZ"), False
        if u in ("NOSIG", "TEMPO", "BECMG"):
            return pick(lang, "Тренд", "Trend", "Trend"), False
        return pick(lang, "Явление", "Wx/Code", "Kod"), False

    def _build_metar_rows(self) -> List[dict]:
        w = self.weather
        st = self.station
        L = self.lang
        ac = self.alert_cfg

        tokens = [t for t in w.raw_metar.split() if t.strip()]
        wind_tok = next((t for t in tokens if re.match(r"^(\d{3}|VRB)\d{2,3}(G\d{2,3})?(KT|MPS|KPH)$", t, re.I)), "---")
        vis_tok = "CAVOK" if w.is_cavok else next((t for t in tokens if t != wind_tok and re.match(r"^(\d{4}|\d+SM)$", t, re.I)), "---")
        qnh_tok = next((t for t in tokens if re.match(r"^[QA]\d{4}$", t)), "---")
        obs_tok = next((t for t in tokens if re.match(r"^\d{6}Z$", t)), "---")
        tmp_tok = next((t for t in tokens if re.match(r"^M?\d{2}/(M?\d{2}|//)$", t)), "---")
        rwy_tok = w.snowtam_token or next((t for t in tokens if re.match(r"^R\d{2}[LRC]?/", t)), "---")
        cld_tok = " ".join(c.raw_token for c in w.clouds) or ("CAVOK" if w.is_cavok else "NSC")

        wu = self.wind_unit.label(L)
        if w.wind.speed_kt == 0 and not w.wind.is_variable and w.wind.direction_deg is None:
            wdir = pick(L, "Штиль", "Calm", "Asuda")
        elif w.wind.is_variable:
            wdir = pick(L, "Переменный (VRB)", "Variable (VRB)", "Üýtgeýän (VRB)")
        elif w.wind.direction_deg is not None:
            wdir = f"{w.wind.direction_deg:03d}°"
        else:
            wdir = "--"

        spd_val = UnitConverter.format_wind_speed(w.wind.speed_kt, self.wind_unit)
        spd_mps = round(w.wind.speed_kt * 0.514444)
        spd_kph = round(w.wind.speed_kt * 1.852)
        wind_all = f"{w.wind.speed_kt} kt · {spd_mps} {pick(L, 'м/с', 'm/s', 'm/s')} · {spd_kph} {pick(L, 'км/ч', 'km/h', 'km/sag')}"
        if w.wind.gust_kt:
            g_v = UnitConverter.format_wind_speed(w.wind.gust_kt, self.wind_unit)
            wind_all += f" · {pick(L, 'порывы', 'gusts', 'güýçlenme')} {g_v} {wu}"

        pair = st.runways[0] if st.runways else None
        xw_breach = False
        if pair:
            c1 = calculate_runway_components(pair.primary_designator, pair.primary_heading_deg, w.wind)
            xw_d = UnitConverter.wind_from_knots(c1.crosswind_kt, self.wind_unit)
            hw_d = UnitConverter.wind_from_knots(c1.headwind_kt, self.wind_unit)
            wind_all += f" · {pick(L, 'ВПП', 'RWY', 'UGZ')} {pair.primary_designator}: HW {abs(hw_d):.1f} / XW {xw_d:.1f} {wu}"
            xw_breach = ac.enabled and c1.crosswind_kt > ac.max_crosswind_kt

        peak_kt = max(w.wind.speed_kt, w.wind.gust_kt or 0)
        wind_breach = ac.enabled and peak_kt > ac.max_wind_kt
        wind_sev = "ALERT" if (wind_breach or xw_breach) else ("CAUTION" if peak_kt >= 15 else "NORMAL")
        wind_badge = []
        if wind_breach:
            wind_badge.append(f"⚠ WIND > {ac.max_wind_kt} kt")
        if xw_breach:
            wind_badge.append(f"⚠ XW > {ac.max_crosswind_kt} kt")

        mu = pick(L, "м", "m", "m")
        kmu = pick(L, "км", "km", "km")
        if w.is_cavok:
            vis_prim = ">= 10 SM (CAVOK)" if self.visibility_unit == VisibilityUnit.SM else f">= 10 {kmu} (CAVOK)"
        elif w.visibility_meters is not None:
            if self.visibility_unit == VisibilityUnit.SM:
                vis_prim = f"{w.visibility_meters / 1609.34:.1f} SM ({w.visibility_meters} {mu})"
            elif w.visibility_meters >= 9999:
                vis_prim = f">= 10 {kmu} (9999 {mu})"
            else:
                vis_prim = f"{w.visibility_meters} {mu}"
        else:
            vis_prim = pick(L, "Нет данных", "No data", "Maglumat ýok")

        vis_det = f"{pick(L, 'Явления', 'Weather', 'Hadysa')}: {w.weather_phenomena}"
        if w.rvr_primary_meters is not None:
            vis_det += f" · RVR {w.rvr_primary_meters} {mu}"
        vis_breach = ac.enabled and not w.is_cavok and w.visibility_meters is not None and w.visibility_meters < ac.min_visibility_m
        rvr_breach = ac.enabled and w.rvr_primary_meters is not None and w.rvr_primary_meters < ac.min_rvr_m
        vis_sev = "ALERT" if (vis_breach or rvr_breach) else ("CAUTION" if (w.visibility_meters and w.visibility_meters < 5000) else "NORMAL")
        vis_badge = []
        if vis_breach:
            vis_badge.append(f"⚠ VIS < {ac.min_visibility_m} {mu}")
        if rvr_breach:
            vis_badge.append(f"⚠ RVR < {ac.min_rvr_m} {mu}")

        qnh_prim = UnitConverter.format_qnh(w, self.pressure_unit, L)
        qnh_mm = round(UnitConverter.hpa_to_mmhg(w.qnh_hpa)) if w.qnh_hpa else "--"
        qnh_alt = f"{w.qnh_inhg:.2f} inHg" if (self.pressure_unit == PressureUnit.HPA and w.qnh_inhg) else f"{w.qnh_hpa or '--'} hPa"
        qnh_sec = f"{qnh_mm} {pick(L, 'мм рт.ст.', 'mmHg', 'mm s.s.')} · {qnh_alt}"
        if w.qfe_hpa:
            qnh_sec += f" · QFE: {w.qfe_hpa} hPa / {w.qfe_mmhg or '--'} mmHg"

        if self.cloud_unit == CloudAltitudeUnit.FEET:
            ceil_prim = f"{pick(L, 'ВНГО', 'Ceiling', 'Araçäk')} {w.ceiling_feet} ft" if w.ceiling_feet is not None else ("CAVOK" if w.is_cavok else pick(L, "Без ВНГО", "No Ceiling", "Araçäk ýok"))
            cld_det = ", ".join(f"{c.cover} {c.base_feet} ft" for c in w.clouds) or pick(L, "Слои не зафиксированы", "No cloud layers", "Bulut gatlagy ýok")
        else:
            ceil_prim = f"{pick(L, 'ВНГО', 'Ceiling', 'Araçäk')} {w.ceiling_meters} {mu}" if w.ceiling_meters is not None else ("CAVOK" if w.is_cavok else pick(L, "Без ВНГО", "No Ceiling", "Araçäk ýok"))
            cld_det = ", ".join(f"{c.cover} {UnitConverter.feet_to_meters(c.base_feet)} {mu}" for c in w.clouds) or pick(L, "Слои не зафиксированы", "No cloud layers", "Bulut gatlagy ýok")
        ceil_breach = ac.enabled and w.ceiling_feet is not None and w.ceiling_feet < ac.min_ceiling_ft
        cld_sev = "ALERT" if ceil_breach else ("CAUTION" if (w.ceiling_feet and w.ceiling_feet <= 1500) else "NORMAL")
        cld_badge = [f"⚠ CEIL < {ac.min_ceiling_ft} ft"] if ceil_breach else []

        if w.temperature_c is not None and w.dew_point_c is not None:
            t_prim = f"{w.temperature_c} °C / {w.dew_point_c} °C"
            spread = w.temperature_c - w.dew_point_c
            t_det = pick(L, f"Дефицит точки росы: {spread} °C", f"Dewpoint spread: {spread} °C", f"Çyglylyk aralygy: {spread} °C")
            t_sev = "CAUTION" if spread <= 2 else "NORMAL"
        else:
            t_prim, t_det, t_sev = "-- / --", "", "NORMAL"

        fr_breach = ac.enabled and w.friction_coeff is not None and w.friction_coeff < ac.min_friction_coeff
        rwy_prim = f"μ = {w.friction_coeff:.2f} (RWYCC {w.rwycc or '--'})" if w.friction_coeff is not None else pick(L, "Без замечаний", "Normal / Dry", "Kada görä")
        rwy_det = w.snowtam_token or pick(L, "Код состояния ВПП в сводке не указан", "No SNOWTAM/state group in report", "Maglumatda UGZ kody ýok")
        rwy_badge = [f"⚠ μ < {ac.min_friction_coeff:.2f}"] if fr_breach else []

        sun = SolarCalculator.calculate(st.latitude, st.longitude)
        return [
            {"label": pick(L, "Ветер", "Wind", "Şemal"), "sub": "Wind / HW / XW", "val": f"{wdir}, {spd_val} {wu}", "det": wind_all, "tok": wind_tok, "sev": wind_sev, "badge": " · ".join(wind_badge)},
            {"label": pick(L, "Видимость", "Visibility", "Görüş"), "sub": "MOR / RVR", "val": vis_prim, "det": vis_det, "tok": vis_tok, "sev": vis_sev, "badge": " · ".join(vis_badge)},
            {"label": pick(L, "Давление QNH", "Pressure QNH", "QNH basyşy"), "sub": "QNH / QFE", "val": qnh_prim, "det": qnh_sec, "tok": qnh_tok, "sev": "NORMAL", "badge": ""},
            {"label": pick(L, "Облачность", "Clouds", "Bulutlylyk"), "sub": "Clouds / Ceiling", "val": ceil_prim, "det": cld_det, "tok": cld_tok, "sev": cld_sev, "badge": " · ".join(cld_badge)},
            {"label": pick(L, "Темп. / Роса", "Temp / DP", "Temp / Çyg"), "sub": "T / Dewpoint", "val": t_prim, "det": t_det, "tok": tmp_tok, "sev": t_sev, "badge": ""},
            {"label": pick(L, "Состояние ВПП", "Runway State", "UGZ ýagdaýy"), "sub": "SNOWTAM / μ", "val": rwy_prim, "det": rwy_det, "tok": rwy_tok, "sev": "ALERT" if fr_breach else "NORMAL", "badge": " · ".join(rwy_badge)},
            {"label": pick(L, "Время (UTC)", "Obs Time", "Wagt (UTC)"), "sub": "UTC / Solar", "val": w.observation_time_utc, "det": f"{pick(L, 'Восход', 'Sunrise', 'Doguş')} {sun['sunrise']} · {pick(L, 'Заход', 'Sunset', 'Ýaşyş')} {sun['sunset']}", "tok": obs_tok, "sev": "NORMAL", "badge": ""},
        ]

    def _render(self) -> None:
        pal = self.pal
        L = self.lang
        for m, b in self.tab_btns.items():
            act = m == self.active_tab
            b.config(bg=pal.button_active_bg if act else pal.button_bg, fg=pal.accent_cyan if act else pal.text_primary, highlightbackground=pal.accent_cyan if act else pal.border)
        self.wind_btn.config(text=self.wind_unit.label(L))
        self.press_btn.config(text=self.pressure_unit.label(L))
        self.cloud_btn.config(text=pick(L, "Обл:", "Cld:", "Bul:") + self.cloud_unit.value)
        self.vis_btn.config(text=pick(L, "Вид:", "Vis:", "Gör:") + ("m" if self.visibility_unit == VisibilityUnit.METERS else "SM"))

        for ch in self.scroll_box.winfo_children():
            ch.destroy()

        w = self.weather
        rows = self._build_metar_rows()
        alerts = [f"{r['label']}: {r['badge']}" for r in rows if r["badge"]]
        if alerts:
            ab = tk.Frame(self.scroll_box, bg=pal.field_bg, highlightbackground=pal.negative_red, highlightthickness=2, padx=12, pady=8)
            ab.pack(fill="x", pady=(0, 8))
            tk.Label(
                ab,
                text="⚠ " + pick(L, "ПРЕВЫШЕНИЕ ПОРОГОВ: ", "THRESHOLD ALERT: ", "ÇÄK GEÇILDI: ") + " · ".join(alerts),
                bg=pal.field_bg,
                fg=pal.negative_red,
                font=(UI_FONT, 11, "bold"),
                anchor="w",
                wraplength=880,
            ).pack(fill="x")

        # Raw METAR + Token chips strip
        raw_box = tk.Frame(self.scroll_box, bg=pal.surface, highlightbackground=pal.border_strong, highlightthickness=1, padx=12, pady=8)
        raw_box.pack(fill="x", pady=(0, 8))
        rt = tk.Frame(raw_box, bg=pal.surface)
        rt.pack(fill="x")
        tk.Label(rt, text=pick(L, "ИСХОДНАЯ СВОДКА METAR", "RAW METAR REPORT", "ASYL METAR MAGLUMATY"), bg=pal.surface, fg=pal.metar_amber, font=(UI_FONT, 10, "bold")).pack(side="left")
        tk.Button(rt, text=pick(L, "Копировать METAR", "Copy METAR", "METAR kopiýala"), command=lambda: (self.clipboard_clear(), self.clipboard_append(w.raw_metar)), bg=pal.button_bg, fg=pal.text_primary, relief="flat", padx=8, pady=2, cursor="hand2", font=(UI_FONT, 9, "bold")).pack(side="right")
        tk.Label(raw_box, text=w.raw_metar or "--", bg=pal.field_bg, fg=pal.text_primary, font=(MONO_FONT, 12, "bold"), anchor="w", justify="left", wraplength=900, padx=8, pady=6).pack(fill="x", pady=(4, 6))

        tok_grid = tk.Frame(raw_box, bg=pal.surface)
        tok_grid.pack(fill="x")
        toks = [t for t in (w.raw_metar or "").split() if t.strip()][:18]
        for idx, tok in enumerate(toks):
            cat_name, is_key = self._classify_token(tok, L)
            r_i, c_i = divmod(idx, 6)
            chip = tk.Frame(tok_grid, bg=pal.button_active_bg if is_key else pal.secondary_field_bg, highlightbackground=pal.accent_cyan if is_key else pal.border, highlightthickness=1, padx=6, pady=3)
            chip.grid(row=r_i, column=c_i, sticky="ew", padx=2, pady=2)
            tk.Label(chip, text=tok, bg=chip.cget("bg"), fg=pal.text_primary, font=(MONO_FONT, 10, "bold")).pack(anchor="w")
            tk.Label(chip, text=cat_name, bg=chip.cget("bg"), fg=pal.metar_amber if is_key else pal.text_muted, font=(UI_FONT, 8, "bold")).pack(anchor="w")
        for c_i in range(6):
            tok_grid.columnconfigure(c_i, weight=1)

        if self.active_tab in ("ALL", "METAR"):
            sec = tk.Frame(self.scroll_box, bg=pal.surface, highlightbackground=pal.border_strong, highlightthickness=1)
            sec.pack(fill="x", pady=(0, 8))
            sh = tk.Frame(sec, bg=pal.status_bg, padx=12, pady=6)
            sh.pack(fill="x")
            tk.Label(sh, text=f"✈ METAR · {self.station.icao} ({w.observation_time_utc})", bg=pal.status_bg, fg=pal.text_primary, font=(UI_FONT, 11, "bold")).pack(side="left")
            tk.Label(sh, text=pick(L, "ПАРАМЕТР / ЗНАЧЕНИЕ / КОД", "PARAMETER / DECODED / TOKEN", "PARAMETR / BAHASY / KOD"), bg=pal.status_bg, fg=pal.text_secondary, font=(UI_FONT, 9, "bold")).pack(side="right")

            for idx, r in enumerate(rows):
                col = pal.negative_red if r["sev"] == "ALERT" else (pal.metar_amber if r["sev"] == "CAUTION" else pal.accent_cyan)
                row_bg = pal.field_bg if idx % 2 == 0 else pal.secondary_field_bg
                rf = tk.Frame(sec, bg=row_bg)
                rf.pack(fill="x", pady=(0, 1))
                tk.Frame(rf, bg=col, width=4).pack(side="left", fill="y")
                inner = tk.Frame(rf, bg=row_bg, padx=10, pady=7)
                inner.pack(side="left", fill="both", expand=True)
                inner.columnconfigure(0, weight=2, uniform="tbl")
                inner.columnconfigure(1, weight=4, uniform="tbl")
                inner.columnconfigure(2, weight=2, uniform="tbl")

                c0 = tk.Frame(inner, bg=row_bg)
                c0.grid(row=0, column=0, sticky="w", padx=(0, 8))
                tk.Label(c0, text=r["label"], bg=row_bg, fg=pal.text_primary, font=(UI_FONT, 11, "bold"), anchor="w").pack(anchor="w")
                tk.Label(c0, text=r["sub"], bg=row_bg, fg=pal.text_muted, font=(UI_FONT, 9), anchor="w").pack(anchor="w")

                c1 = tk.Frame(inner, bg=row_bg)
                c1.grid(row=0, column=1, sticky="ew", padx=(0, 8))
                tk.Label(c1, text=r["val"], bg=row_bg, fg=pal.negative_red if r["sev"] == "ALERT" else pal.text_primary, font=(UI_FONT, 12, "bold"), anchor="w").pack(anchor="w")
                if r["det"]:
                    tk.Label(c1, text=r["det"], bg=row_bg, fg=pal.text_secondary, font=(UI_FONT, 10), anchor="w", justify="left", wraplength=420).pack(anchor="w")
                if r["badge"]:
                    tk.Label(c1, text=r["badge"], bg=pal.negative_red, fg="#FFFFFF", font=(MONO_FONT, 9, "bold"), padx=6, pady=1).pack(anchor="w", pady=(2, 0))

                tk.Label(inner, text=r["tok"], bg=pal.surface, fg=pal.metar_amber, highlightbackground=pal.border, highlightthickness=1, font=(MONO_FONT, 10, "bold"), padx=8, pady=4, anchor="e").grid(row=0, column=2, sticky="e")

        if self.active_tab in ("ALL", "TAF"):
            tsec = tk.Frame(self.scroll_box, bg=pal.surface, highlightbackground=pal.border_strong, highlightthickness=1, padx=12, pady=8)
            tsec.pack(fill="x")
            th = tk.Frame(tsec, bg=pal.surface)
            th.pack(fill="x", pady=(0, 4))
            tk.Label(th, text=f"▤ TAF · {self.station.icao}", bg=pal.surface, fg=pal.accent_cyan, font=(UI_FONT, 11, "bold")).pack(side="left")
            tk.Button(th, text=pick(L, "Копировать TAF", "Copy TAF", "TAF kopiýala"), command=lambda: (self.clipboard_clear(), self.clipboard_append(w.raw_taf)), bg=pal.button_bg, fg=pal.text_primary, relief="flat", padx=8, pady=2, cursor="hand2", font=(UI_FONT, 9, "bold")).pack(side="right")
            tk.Label(tsec, text=w.raw_taf or "--", bg=pal.field_bg, fg=pal.text_primary, font=(MONO_FONT, 11, "bold"), anchor="w", justify="left", wraplength=900, padx=8, pady=6).pack(fill="x", pady=(0, 6))

            periods = parse_taf_timeline(w.raw_taf)
            bar_cv = tk.Canvas(tsec, bg=pal.field_bg, height=84, highlightthickness=1, highlightbackground=pal.border)
            bar_cv.pack(fill="x", pady=(0, 8))

            def draw_bar(_e=None) -> None:
                if not bar_cv.winfo_exists():
                    return
                bar_cv.delete("all")
                bw = max(bar_cv.winfo_width(), 400)
                if not periods:
                    bar_cv.create_text(bw / 2, 42, text="TAF --", fill=pal.text_muted, font=(UI_FONT, 11, "bold"))
                    return
                slot_w = (bw - 20) / len(periods)
                for idx, p in enumerate(periods):
                    x0 = 10 + idx * slot_w
                    x1 = x0 + slot_w - 4
                    fill = (
                        pal.negative_red if p["hazard"] == "YES"
                        else pal.metar_amber if p["kind"] == "TEMPO"
                        else pal.accent_cyan if p["kind"] in ("BECMG", "FM")
                        else pal.positive_green
                    )
                    bar_cv.create_rectangle(x0, 10, x1, 56, fill=fill, outline=pal.surface, width=2)
                    bar_cv.create_text((x0 + x1) / 2, 24, text=p["kind"], fill="#FFFFFF", font=(UI_FONT, 10, "bold"))
                    bar_cv.create_text((x0 + x1) / 2, 43, text=p["period"], fill="#FFFFFF", font=(MONO_FONT, 9, "bold"))
                    bar_cv.create_text((x0 + x1) / 2, 70, text=("! HAZARD" if p["hazard"] == "YES" else "OK"), fill=pal.text_secondary, font=(UI_FONT, 9, "bold"))

            bar_cv.bind("<Configure>", draw_bar)
            draw_bar()

            for idx, p in enumerate(periods):
                pcol = (
                    pal.negative_red if p["hazard"] == "YES"
                    else pal.metar_amber if p["kind"] == "TEMPO"
                    else pal.accent_cyan if p["kind"] in ("BECMG", "FM")
                    else pal.positive_green
                )
                pf = tk.Frame(tsec, bg=pal.field_bg if idx % 2 == 0 else pal.secondary_field_bg, highlightbackground=pal.border, highlightthickness=1)
                pf.pack(fill="x", pady=3)
                tk.Frame(pf, bg=pcol, width=4).pack(side="left", fill="y")
                pin = tk.Frame(pf, bg=pf.cget("bg"), padx=10, pady=6)
                pin.pack(side="left", fill="both", expand=True)
                ph = tk.Frame(pin, bg=pin.cget("bg"))
                ph.pack(fill="x")
                tk.Label(ph, text=p["kind"], bg=pcol, fg="#FFFFFF", font=(MONO_FONT, 9, "bold"), padx=6, pady=1).pack(side="left")
                tk.Label(ph, text=f" {p['period']}", bg=pin.cget("bg"), fg=pal.text_primary, font=(MONO_FONT, 10, "bold")).pack(side="left", padx=6)
                if p["hazard"] == "YES":
                    tk.Label(ph, text="! HAZARD / IMC", bg=pal.negative_red, fg="#FFFFFF", font=(MONO_FONT, 9, "bold"), padx=6, pady=1).pack(side="right")
                tk.Label(pin, text=p["text"], bg=pin.cget("bg"), fg=pal.text_secondary, font=(MONO_FONT, 11), anchor="w", justify="left", wraplength=860).pack(fill="x", pady=(3, 0))


class MetarTafDecoderDialog(tk.Toplevel):
    """Interactive Plain-Language Token-by-Token METAR & TAF Decoder matching Android MetarTafDecoderScreen."""

    def __init__(
        self,
        parent: tk.Misc,
        pal: ThemePalette,
        lang: AppLanguage,
        station: AirportStation,
        weather: DecodedWeather,
        wind_unit: WindSpeedUnit = WindSpeedUnit.KT,
        pressure_unit: PressureUnit = PressureUnit.HPA,
        on_open_abbreviations: Optional[Callable[[], None]] = None,
    ) -> None:
        super().__init__(parent)
        self.pal = pal
        self.lang = lang
        self.station = station
        self.weather = weather
        self.on_open_abbreviations = on_open_abbreviations
        self.scope = "ALL"

        self.title(f"{station.icao} · " + pick(lang, "Декодер METAR и TAF (Простой язык)", "METAR & TAF Plain Decoder", "METAR we TAF Dekoder"))
        self.configure(bg=pal.bg)
        _center_window(self, 960, 720)

        hdr = tk.Frame(self, bg=pal.surface, highlightbackground=pal.border_strong, highlightthickness=1, padx=12, pady=8)
        hdr.pack(fill="x", padx=10, pady=(10, 6))

        top_r = tk.Frame(hdr, bg=pal.surface)
        top_r.pack(fill="x")
        tk.Label(
            top_r,
            text="◈ " + pick(lang, f"Открытый декодер METAR / TAF · {station.icao}", f"Plain-Language METAR / TAF Decoder · {station.icao}", f"METAR / TAF Dekoder · {station.icao}"),
            bg=pal.surface,
            fg=pal.text_primary,
            font=(UI_FONT, 13, "bold"),
        ).pack(side="left")

        if on_open_abbreviations is not None:
            tk.Button(
                top_r,
                text="▤ " + pick(lang, "Сокращения", "Abbreviations", "Gysgaltmalar"),
                command=lambda: (self.destroy(), on_open_abbreviations()),
                bg=pal.button_bg,
                fg=pal.accent_cyan,
                highlightbackground=pal.accent_cyan,
                highlightthickness=1,
                relief="flat",
                padx=10,
                pady=3,
                cursor="hand2",
                font=(UI_FONT, 10, "bold"),
            ).pack(side="right", padx=(6, 0))

        tk.Button(
            top_r,
            text=pick(lang, "Копировать расшифровку", "Copy Report", "Hasabaty kopiýala"),
            command=self._copy_report,
            bg=pal.button_active_bg,
            fg=pal.text_primary,
            highlightbackground=pal.border_strong,
            highlightthickness=1,
            relief="flat",
            padx=10,
            pady=3,
            cursor="hand2",
            font=(UI_FONT, 10, "bold"),
        ).pack(side="right")

        tab_r = tk.Frame(hdr, bg=pal.surface)
        tab_r.pack(fill="x", pady=(6, 0))
        self.scope_btns: Dict[str, tk.Button] = {}
        for m, lbl in [("ALL", "METAR + TAF"), ("METAR", "METAR"), ("TAF", "TAF")]:
            b = tk.Button(tab_r, text=lbl, command=lambda mode=m: self._set_scope(mode), bg=pal.button_bg, fg=pal.text_primary, highlightbackground=pal.border, highlightthickness=1, relief="flat", padx=12, pady=3, cursor="hand2", font=(UI_FONT, 10, "bold"))
            b.pack(side="left", padx=(0, 6))
            self.scope_btns[m] = b

        tk.Button(tab_r, text="↻ " + pick(lang, "Текущая сводка", "Load Current", "Häzirki maglumat"), command=self._reset_current, bg=pal.button_bg, fg=pal.text_primary, relief="flat", padx=10, pady=3, cursor="hand2", font=(UI_FONT, 10, "bold")).pack(side="right", padx=(4, 0))
        tk.Button(tab_r, text="× " + pick(lang, "Очистить", "Clear", "Arassala"), command=self._clear_inputs, bg=pal.button_bg, fg=pal.negative_red, relief="flat", padx=10, pady=3, cursor="hand2", font=(UI_FONT, 10, "bold")).pack(side="right", padx=4)
        tk.Button(tab_r, text="✓ " + pick(lang, "Расшифровать", "Decode", "Dekoderle"), command=self._decode_and_render, bg=pal.button_active_bg, fg=pal.metar_amber, highlightbackground=pal.metar_amber, highlightthickness=1, relief="flat", padx=12, pady=3, cursor="hand2", font=(UI_FONT, 10, "bold")).pack(side="right")

        # Editable raw inputs panel
        inp = tk.Frame(self, bg=pal.surface, highlightbackground=pal.border, highlightthickness=1, padx=10, pady=8)
        inp.pack(fill="x", padx=10, pady=(0, 6))
        inp.columnconfigure(0, weight=1, uniform="decin")
        inp.columnconfigure(1, weight=1, uniform="decin")

        f_m = tk.Frame(inp, bg=pal.surface)
        f_m.grid(row=0, column=0, sticky="nsew", padx=(0, 6))
        tk.Label(f_m, text="METAR (edit / paste):", bg=pal.surface, fg=pal.metar_amber, font=(UI_FONT, 10, "bold")).pack(anchor="w")
        self.metar_txt = tk.Text(f_m, height=3, wrap="word", bg=pal.field_bg, fg=pal.text_primary, insertbackground=pal.text_primary, font=(MONO_FONT, 10, "bold"))
        self.metar_txt.pack(fill="x", pady=(2, 0))
        self.metar_txt.insert("1.0", weather.raw_metar or f"METAR {station.icao} --")

        f_t = tk.Frame(inp, bg=pal.surface)
        f_t.grid(row=0, column=1, sticky="nsew", padx=(6, 0))
        tk.Label(f_t, text="TAF (edit / paste):", bg=pal.surface, fg=pal.accent_cyan, font=(UI_FONT, 10, "bold")).pack(anchor="w")
        self.taf_txt = tk.Text(f_t, height=3, wrap="word", bg=pal.field_bg, fg=pal.text_primary, insertbackground=pal.text_primary, font=(MONO_FONT, 10, "bold"))
        self.taf_txt.pack(fill="x", pady=(2, 0))
        self.taf_txt.insert("1.0", weather.raw_taf or f"TAF {station.icao} --")

        # Scrollable decoded token cards
        out_host = tk.Frame(self, bg=pal.bg)
        out_host.pack(fill="both", expand=True, padx=10, pady=(0, 6))
        _cv, self.cards_box = _make_scrollable_body(out_host, pal.bg)

        foot = tk.Frame(self, bg=pal.bg, padx=10, pady=4)
        foot.pack(fill="x")
        tk.Button(foot, text=pick(lang, "Закрыть", "Close", "Ýap"), command=self.destroy, bg=pal.button_bg, fg=pal.text_primary, relief="flat", padx=14, pady=4, cursor="hand2", font=(UI_FONT, 10, "bold")).pack(side="right")

        self._decode_and_render()

    def _set_scope(self, mode: str) -> None:
        self.scope = mode
        self._decode_and_render()

    def _reset_current(self) -> None:
        self.metar_txt.delete("1.0", "end")
        self.metar_txt.insert("1.0", self.weather.raw_metar or "")
        self.taf_txt.delete("1.0", "end")
        self.taf_txt.insert("1.0", self.weather.raw_taf or "")
        self._decode_and_render()

    def _clear_inputs(self) -> None:
        self.metar_txt.delete("1.0", "end")
        self.taf_txt.delete("1.0", "end")
        self._decode_and_render()

    def _copy_report(self) -> None:
        raw_m = self.metar_txt.get("1.0", "end").strip()
        raw_t = self.taf_txt.get("1.0", "end").strip()
        rep = MetarTafPlainDecoder.format_plain_text_report(raw_m, raw_t, self.station, self.lang)
        self.clipboard_clear()
        self.clipboard_append(rep)
        messagebox.showinfo(APP_TITLE, pick(self.lang, "Расшифровка скопирована в буфер обмена", "Plain-language report copied to clipboard", "Dekoder hasabaty kopiýalandy"), parent=self)

    def _render_result_section(self, res: DecodedMessageResult, title_col: str) -> None:
        pal = self.pal
        L = self.lang
        hdr = tk.Frame(self.cards_box, bg=pal.surface, highlightbackground=title_col, highlightthickness=1, padx=12, pady=8)
        hdr.pack(fill="x", pady=(4, 6))
        tk.Label(hdr, text=f"{res.message_type} · {pick(L, 'Сводка простым языком', 'Plain-Language Summary', 'Ýönekeý dilde gysgaça')}", bg=pal.surface, fg=title_col, font=(UI_FONT, 11, "bold"), anchor="w").pack(fill="x")
        tk.Label(hdr, text=res.plain_summary_paragraph, bg=pal.field_bg, fg=pal.text_primary, font=(UI_FONT, 11), anchor="w", justify="left", wraplength=880, padx=10, pady=8).pack(fill="x", pady=(4, 0))

        for it in res.items:
            col = pal.negative_red if it.severity == DecodedTokenSeverity.HAZARD else (pal.metar_amber if it.severity == DecodedTokenSeverity.CAUTION else pal.positive_green)
            card = tk.Frame(self.cards_box, bg=pal.surface, highlightbackground=pal.border, highlightthickness=1)
            card.pack(fill="x", pady=3)
            tk.Frame(card, bg=col, width=4).pack(side="left", fill="y")
            body = tk.Frame(card, bg=pal.surface, padx=10, pady=6)
            body.pack(side="left", fill="both", expand=True)

            top = tk.Frame(body, bg=pal.surface)
            top.pack(fill="x")
            tk.Label(top, text=it.raw_code, bg=pal.secondary_field_bg, fg=col, highlightbackground=col, highlightthickness=1, font=(MONO_FONT, 10, "bold"), padx=7, pady=1).pack(side="left")
            tk.Label(top, text=it.category, bg=pal.surface, fg=pal.text_secondary, font=(UI_FONT, 10, "bold")).pack(side="left", padx=8)
            tk.Label(top, text=it.short_value, bg=pal.surface, fg=pal.text_primary, font=(UI_FONT, 10, "bold")).pack(side="right")

            tk.Label(body, text=it.full_explanation, bg=pal.surface, fg=pal.text_secondary, font=(UI_FONT, 10), anchor="w", justify="left", wraplength=860).pack(fill="x", pady=(4, 0))

    def _decode_and_render(self) -> None:
        pal = self.pal
        for m, b in self.scope_btns.items():
            act = m == self.scope
            b.config(bg=pal.button_active_bg if act else pal.button_bg, fg=pal.accent_cyan if act else pal.text_primary, highlightbackground=pal.accent_cyan if act else pal.border)

        for ch in self.cards_box.winfo_children():
            ch.destroy()

        raw_m = self.metar_txt.get("1.0", "end").strip()
        raw_t = self.taf_txt.get("1.0", "end").strip()
        if self.scope in ("ALL", "METAR"):
            res_m = MetarTafPlainDecoder.decode_metar(raw_m, self.station, self.lang)
            self._render_result_section(res_m, pal.metar_amber)
        if self.scope in ("ALL", "TAF"):
            res_t = MetarTafPlainDecoder.decode_taf(raw_t, self.station, self.lang)
            self._render_result_section(res_t, pal.accent_cyan)


class FlightOpsDialog(tk.Toplevel):
    """Cloud Base & Density Altitude, Route Weather, Pilot Briefing, and Alert Thresholds."""

    def __init__(
        self,
        parent: tk.Misc,
        pal: ThemePalette,
        lang: AppLanguage,
        station: AirportStation,
        weather: Optional[DecodedWeather],
        alerts: AlertConfig,
        wind_unit: WindSpeedUnit,
        repo: MeteoRepository,
        cfg: ServerConfig,
        cache: Dict[str, DecodedWeather],
        on_save_alerts: Callable[[AlertConfig], None],
    ) -> None:
        super().__init__(parent)
        self.pal = pal
        self.lang = lang
        self.station = station
        self.weather = weather
        self.alerts = alerts
        self.wind_unit = wind_unit
        self.repo = repo
        self.cfg = cfg
        self.cache = cache
        self.on_save_alerts = on_save_alerts

        self.title(pick(lang, "Лётные расчёты, Брифинг и Лимиты", "Flight Ops, Briefing & Alerts", "Uçuş hasaplamalary we Çäkler"))
        self.configure(bg=pal.bg)
        _center_window(self, 860, 620)

        nb = ttk.Notebook(self)
        nb.pack(fill="both", expand=True, padx=12, pady=12)

        self._build_perf_tab(nb)
        self._build_route_tab(nb)
        self._build_briefing_tab(nb)
        self._build_alerts_tab(nb)

    def _build_perf_tab(self, nb: ttk.Notebook) -> None:
        fr = tk.Frame(nb, bg=self.pal.surface, padx=16, pady=16)
        nb.add(fr, text=pick(self.lang, "Облачность / DA / SNOWTAM", "Cloud Base / DA / SNOWTAM", "Bulut esasy / DA"))

        w = self.weather
        if not w:
            tk.Label(fr, text=pick(self.lang, "Нет актуальных данных погоды", "No weather loaded", "Howa maglumaty ýok"), bg=self.pal.surface, fg=self.pal.text_secondary, font=("Segoe UI", 12)).pack(pady=30)
            return

        perf = compute_cloud_base_and_density_altitude(self.station, w)
        sun = SolarCalculator.calculate(self.station.latitude, self.station.longitude)
        items = [
            (pick(self.lang, "Превышение аэродрома", "Field Elevation", "Aerodrom belentligi"), f"{self.station.elevation_meters} м ({UnitConverter.meters_to_feet(self.station.elevation_meters)} ft)"),
            (pick(self.lang, "Расчётная база облаков (LCL)", "Estimated Cloud Base (LCL)", "Bulut esasy (LCL)"), f"{perf['cloud_base_m'] or '--'} м ({perf['cloud_base_ft'] or '--'} ft)"),
            (pick(self.lang, "Плотностная высота (Density Alt)", "Density Altitude", "Dykyzlyk belentligi (DA)"), f"{perf['density_alt_ft'] or '--'} ft ({perf['density_alt_m'] or '--'} м)"),
            (pick(self.lang, "Отклонение от МСА (ISA Dev)", "ISA Deviation", "ISA tapawudy"), f"{perf['isa_dev']:+d}°C" if perf["isa_dev"] is not None else "--"),
            ("SNOWTAM / MOTNE", w.snowtam_token or pick(self.lang, "Замечаний нет", "No braking/contaminant token", "Bellilik ýok")),
            (pick(self.lang, "Коэффициент сцепления / RWYCC", "Braking μ / RWYCC", "Tormozlaşma μ / RWYCC"), f"μ = {w.friction_coeff:.2f} | RWYCC {w.rwycc}" if w.friction_coeff is not None else "--"),
            (pick(self.lang, "Гражданские сумерки / Полдень UTC", "Civil Dawn / Solar Noon / Dusk UTC", "Daň / Günorta / Iňrik UTC"), f"{sun['dawn']} / {sun['noon']} / {sun['dusk']} ({sun['daylight']})"),
        ]
        for k, v in items:
            row = tk.Frame(fr, bg=self.pal.field_bg, highlightbackground=self.pal.border, highlightthickness=1, padx=14, pady=10)
            row.pack(fill="x", pady=4)
            tk.Label(row, text=k, bg=self.pal.field_bg, fg=self.pal.text_secondary, font=(UI_FONT, 11, "bold")).pack(side="left")
            tk.Label(row, text=v, bg=self.pal.field_bg, fg=self.pal.accent_cyan, font=(MONO_FONT, 12, "bold")).pack(side="right")

    def _build_route_tab(self, nb: ttk.Notebook) -> None:
        fr = tk.Frame(nb, bg=self.pal.surface, padx=16, pady=16)
        nb.add(fr, text=pick(self.lang, "Погода по маршруту", "Route Weather", "Ugur howasy"))

        top = tk.Frame(fr, bg=self.pal.surface)
        top.pack(fill="x", pady=(0, 10))
        dep_var = tk.StringVar(value=self.station.icao)
        dst_var = tk.StringVar(value="UTAA" if self.station.icao != "UTAA" else "UTAM")
        alt_var = tk.StringVar(value="UTAK")

        for lbl, var in [("DEP", dep_var), ("DEST", dst_var), ("ALT", alt_var)]:
            tk.Label(top, text=lbl, bg=self.pal.surface, fg=self.pal.text_secondary, font=(UI_FONT, 11, "bold")).pack(side="left")
            tk.Entry(top, textvariable=var, width=7, font=(MONO_FONT, 13, "bold"), bg=self.pal.field_bg, fg=self.pal.text_primary).pack(side="left", padx=(4, 12))

        out_box = scrolledtext.ScrolledText(fr, wrap="word", bg=self.pal.field_bg, fg=self.pal.text_primary, font=(MONO_FONT, 12))

        def eval_route() -> None:
            dep = AirportCatalog.find_or_default(dep_var.get())
            dst = AirportCatalog.find_or_default(dst_var.get())
            alt = AirportCatalog.find_or_default(alt_var.get())
            dist_km, brg = great_circle_km(dep.latitude, dep.longitude, dst.latitude, dst.longitude)
            dist_nm = dist_km / 1.852
            ete_hr = dist_nm / 430.0
            out_box.configure(state="normal")
            out_box.delete("1.0", "end")
            out_box.insert("end", f"{dep.icao} → {dst.icao} (ALT: {alt.icao})\n")
            out_box.insert("end", f"Distance: {dist_km:.0f} km / {dist_nm:.0f} NM | Course: {brg:03d}° | Est ETE (430kt): {ete_hr:.1f} h\n" + "-" * 60 + "\n\n")

            def worker() -> None:
                lines = []
                for role, st in [("DEP", dep), ("DEST", dst), ("ALT", alt)]:
                    w = self.cache.get(st.icao)
                    if not w:
                        res = self.repo.fetch_station_weather(st, self.cfg, self.lang)
                        w = res.weather
                        if w:
                            self.cache[st.icao] = w
                    if w:
                        lines.append(f"[{role}] {st.icao} ({w.flight_category.value}): {w.raw_metar}\nTAF: {w.raw_taf}\n")
                    else:
                        lines.append(f"[{role}] {st.icao}: NO DATA\n")
                if self.winfo_exists():
                    self.after(0, lambda: _fill(lines))

            def _fill(lines: List[str]) -> None:
                out_box.configure(state="normal")
                for ln in lines:
                    out_box.insert("end", ln + "\n")
                out_box.configure(state="disabled")

            out_box.configure(state="disabled")
            threading.Thread(target=worker, daemon=True).start()

        tk.Button(top, text=pick(self.lang, "Проверить маршрут", "Check Route", "Ugry barla"), command=eval_route, bg=self.pal.button_active_bg, fg=self.pal.text_primary, relief="flat", padx=14, pady=6, cursor="hand2", font=(UI_FONT, 11, "bold")).pack(side="left")
        out_box.pack(fill="both", expand=True)
        eval_route()

    def _build_briefing_tab(self, nb: ttk.Notebook) -> None:
        fr = tk.Frame(nb, bg=self.pal.surface, padx=16, pady=16)
        nb.add(fr, text=pick(self.lang, "Брифинг / Экспорт", "Briefing / Export", "Brifing / Eksport"))

        txt = scrolledtext.ScrolledText(fr, wrap="word", bg=self.pal.field_bg, fg=self.pal.text_primary, font=(MONO_FONT, 12))
        txt.pack(fill="both", expand=True, pady=(0, 10))
        if self.weather and self.station.runways:
            pair = self.station.runways[0]
            calc = calculate_runway_components(pair.primary_designator, pair.primary_heading_deg, self.weather.wind, self.weather.rvr_primary_meters)
            briefing = build_pilot_briefing(self.station, self.weather, calc, self.lang, self.wind_unit) + f"\n\nMETAR: {self.weather.raw_metar}\nTAF: {self.weather.raw_taf}"
        else:
            briefing = pick(self.lang, "Нет загруженных данных", "No weather loaded", "Maglumat ýok")
        txt.insert("end", briefing)

        btns = tk.Frame(fr, bg=self.pal.surface)
        btns.pack(fill="x")

        def copy_text() -> None:
            self.clipboard_clear()
            self.clipboard_append(txt.get("1.0", "end").strip())
            messagebox.showinfo(APP_TITLE, pick(self.lang, "Скопировано в буфер", "Copied to clipboard", "Kopiýa edildi"), parent=self)

        def export_html() -> None:
            path = filedialog.asksaveasfilename(defaultextension=".html", initialfile=f"briefing_{self.station.icao}.html", filetypes=[("HTML", "*.html"), ("Text", "*.txt")], parent=self)
            if path:
                content = txt.get("1.0", "end").strip()
                if path.lower().endswith(".html"):
                    body = f"<html><body style='font-family:monospace;padding:24px'><h2>{APP_TITLE} Briefing {self.station.icao}</h2><pre>{content}</pre></body></html>"
                else:
                    body = content
                Path(path).write_text(body, encoding="utf-8")
                messagebox.showinfo(APP_TITLE, f"Saved: {path}", parent=self)

        tk.Button(btns, text=pick(self.lang, "Копировать", "Copy", "Kopiýala"), command=copy_text, bg=self.pal.button_bg, fg=self.pal.text_primary, relief="flat", padx=14, pady=6, font=(UI_FONT, 11, "bold")).pack(side="left", padx=(0, 8))
        tk.Button(btns, text=pick(self.lang, "Экспорт HTML/TXT", "Export HTML/TXT", "HTML/TXT eksport"), command=export_html, bg=self.pal.button_active_bg, fg=self.pal.text_primary, relief="flat", padx=14, pady=6, font=(UI_FONT, 11, "bold")).pack(side="left")

    def _build_alerts_tab(self, nb: ttk.Notebook) -> None:
        fr = tk.Frame(nb, bg=self.pal.surface, padx=16, pady=16)
        nb.add(fr, text=pick(self.lang, "Лимиты диспетчера", "Alert Limits", "Duýduryş çäkleri"))

        en_var = tk.BooleanVar(value=self.alerts.enabled)
        tk.Checkbutton(fr, text=pick(self.lang, "Включить визуальные оповещения при превышении лимитов", "Enable threshold exceedance alerts", "Çäk geçilende duýduryşy aç"), variable=en_var, bg=self.pal.surface, fg=self.pal.text_primary, selectcolor=self.pal.field_bg, font=(UI_FONT, 12, "bold")).pack(anchor="w", pady=(0, 12))

        fields = [
            (pick(self.lang, "Макс. ветер / порывы (kt):", "Max Wind / Gust (kt):", "Iň ýokary şemal (kt):"), tk.StringVar(value=str(self.alerts.max_wind_kt))),
            (pick(self.lang, "Макс. боковой ветер (kt):", "Max Crosswind (kt):", "Iň ýokary gapdal şemal (kt):"), tk.StringVar(value=str(self.alerts.max_crosswind_kt))),
            (pick(self.lang, "Мин. видимость (м):", "Min Visibility (m):", "Iň pes görüş (m):"), tk.StringVar(value=str(self.alerts.min_visibility_m))),
            (pick(self.lang, "Мин. ВНГО / Ceiling (ft):", "Min Ceiling (ft):", "Iň pes bulut araçägi (ft):"), tk.StringVar(value=str(self.alerts.min_ceiling_ft))),
            (pick(self.lang, "Мин. RVR (м):", "Min RVR (m):", "Iň pes RVR (m):"), tk.StringVar(value=str(self.alerts.min_rvr_m))),
            (pick(self.lang, "Мин. сцепление μ (0.00–1.00):", "Min Braking μ:", "Iň pes tormozlaşma μ:"), tk.StringVar(value=str(self.alerts.min_friction_coeff))),
        ]
        for label, var in fields:
            r = tk.Frame(fr, bg=self.pal.surface)
            r.pack(fill="x", pady=5)
            tk.Label(r, text=label, bg=self.pal.surface, fg=self.pal.text_secondary, font=(UI_FONT, 11, "bold"), width=32, anchor="w").pack(side="left")
            tk.Entry(r, textvariable=var, width=12, font=(MONO_FONT, 13, "bold"), bg=self.pal.field_bg, fg=self.pal.text_primary).pack(side="left")

        def save() -> None:
            try:
                new_cfg = AlertConfig(
                    enabled=en_var.get(),
                    max_wind_kt=int(fields[0][1].get()),
                    max_crosswind_kt=int(fields[1][1].get()),
                    min_visibility_m=int(fields[2][1].get()),
                    min_ceiling_ft=int(fields[3][1].get()),
                    min_rvr_m=int(fields[4][1].get()),
                    min_friction_coeff=float(fields[5][1].get().replace(",", ".")),
                    notify_sound=self.alerts.notify_sound,
                    notify_wind_change_kt=self.alerts.notify_wind_change_kt,
                    monitor_all_favorites=self.alerts.monitor_all_favorites,
                )
                self.on_save_alerts(new_cfg)
                messagebox.showinfo(APP_TITLE, pick(self.lang, "Лимиты сохранены", "Limits saved", "Çäkler ýatda saklandy"), parent=self)
            except Exception as exc:
                messagebox.showerror(APP_TITLE, str(exc), parent=self)

        tk.Button(fr, text=pick(self.lang, "Сохранить лимиты", "Save Limits", "Çäkleri ýatda sakla"), command=save, bg=self.pal.button_active_bg, fg=self.pal.text_primary, relief="flat", padx=18, pady=8, font=(UI_FONT, 12, "bold")).pack(anchor="w", pady=14)


class SettingsProxyDialog(tk.Toplevel):
    """Server URL, Source Mode, Corporate Proxy (e.g. 197.40.0.1:8080), Logs, and Author/About tab."""

    def __init__(
        self,
        parent: tk.Misc,
        pal: ThemePalette,
        lang: AppLanguage,
        cfg: ServerConfig,
        icao: str,
        repo: MeteoRepository,
        on_save: Callable[[ServerConfig], None],
        initial_tab: int = 0,
    ) -> None:
        super().__init__(parent)
        self.pal = pal
        self.lang = lang
        self.cfg = cfg
        self.icao = icao
        self.repo = repo
        self.on_save = on_save

        self.title(pick(lang, "Настройки сети, Прокси и Автор", "Network, Proxy & About", "Tor sazlamalary, Proksi we Awtor"))
        self.configure(bg=pal.bg)
        _center_window(self, 860, 620)

        nb = ttk.Notebook(self)
        nb.pack(fill="both", expand=True, padx=10, pady=10)
        self.nb = nb

        # Tab 1: Server & Proxy (compact 2-column layout + scrollable form + PINNED bottom action bar!)
        t1_root = tk.Frame(nb, bg=pal.surface)
        nb.add(t1_root, text=pick(lang, "Настройки сети", "Network Settings", "Tor sazlamalary"))

        # Pinned action bar at the bottom so Save / Test / Close NEVER disappear off small screens
        btn_row = tk.Frame(t1_root, bg=pal.secondary_field_bg, highlightbackground=pal.border_strong, highlightthickness=1, padx=12, pady=8)
        btn_row.pack(side="bottom", fill="x")
        tk.Button(btn_row, text=pick(lang, "Тест связи (Сервер + Интернет)", "Test Connection (Server + Net)", "Baglanyşygy barla"), command=self._run_test, bg=pal.button_bg, fg=pal.text_primary, highlightbackground=pal.border_strong, highlightthickness=1, relief="flat", padx=12, pady=6, cursor="hand2", font=(UI_FONT, 10, "bold")).pack(side="left")
        tk.Button(btn_row, text=pick(lang, "Закрыть", "Close", "Ýap"), command=self.destroy, bg=pal.button_bg, fg=pal.text_primary, highlightbackground=pal.border, highlightthickness=1, relief="flat", padx=12, pady=6, cursor="hand2", font=(UI_FONT, 10, "bold")).pack(side="right", padx=(8, 0))
        tk.Button(btn_row, text=pick(lang, "Сохранить настройки", "Save Settings", "Ýatda sakla"), command=self._save, bg=pal.button_active_bg, fg=pal.text_primary, highlightbackground=pal.accent_cyan, highlightthickness=1, relief="flat", padx=16, pady=6, cursor="hand2", font=(UI_FONT, 10, "bold")).pack(side="right")

        _cv1, t1_scroll = _make_scrollable_body(t1_root, pal.surface)
        t1 = tk.Frame(t1_scroll, bg=pal.surface, padx=14, pady=10)
        t1.pack(fill="both", expand=True)

        self.source_var = tk.StringVar(value=cfg.source_mode.value)
        self.url_var = tk.StringVar(value=cfg.url)
        self.user_var = tk.StringVar(value=cfg.username)
        self.pass_var = tk.StringVar(value=cfg.password)
        self.awc_var = tk.BooleanVar(value=cfg.use_awc)
        self.noaa_var = tk.BooleanVar(value=cfg.use_noaa)
        self.vat_var = tk.BooleanVar(value=cfg.use_vatsim)

        self.pmode_var = tk.StringVar(value=cfg.proxy_mode.value)
        self.phost_var = tk.StringVar(value=cfg.proxy_host)
        self.pport_var = tk.StringVar(value=str(cfg.proxy_port))
        self.puser_var = tk.StringVar(value=cfg.proxy_username)
        self.ppass_var = tk.StringVar(value=cfg.proxy_password)
        self.pbypass_loc = tk.BooleanVar(value=cfg.proxy_bypass_local)
        self.pbypass_srv = tk.BooleanVar(value=cfg.proxy_bypass_custom_server)

        def row_entry(parent_f, label, var, show="") -> None:
            r = tk.Frame(parent_f, bg=pal.surface)
            r.pack(fill="x", pady=3)
            tk.Label(r, text=label, bg=pal.surface, fg=pal.text_secondary, width=20, anchor="w", font=(UI_FONT, 10, "bold")).pack(side="left")
            tk.Entry(r, textvariable=var, show=show, bg=pal.field_bg, fg=pal.text_primary, insertbackground=pal.text_primary, font=(MONO_FONT, 11)).pack(side="left", fill="x", expand=True)

        def row_pair(parent_f, l1, v1, l2, v2, show2="", w2=14) -> None:
            r = tk.Frame(parent_f, bg=pal.surface)
            r.pack(fill="x", pady=3)
            tk.Label(r, text=l1, bg=pal.surface, fg=pal.text_secondary, width=20, anchor="w", font=(UI_FONT, 10, "bold")).pack(side="left")
            tk.Entry(r, textvariable=v1, bg=pal.field_bg, fg=pal.text_primary, insertbackground=pal.text_primary, font=(MONO_FONT, 11)).pack(side="left", fill="x", expand=True, padx=(0, 12))
            tk.Label(r, text=l2, bg=pal.surface, fg=pal.text_secondary, width=16, anchor="w", font=(UI_FONT, 10, "bold")).pack(side="left")
            tk.Entry(r, textvariable=v2, show=show2, width=w2, bg=pal.field_bg, fg=pal.text_primary, insertbackground=pal.text_primary, font=(MONO_FONT, 11)).pack(side="left")

        tk.Label(t1, text=pick(lang, "1. Источники данных и Метеосервер WDR", "1. Data Sources & WDR Server", "1. Maglumat çeşmeleri we WDR Serweri"), bg=pal.surface, fg=pal.accent_cyan, font=(UI_FONT, 11, "bold")).pack(anchor="w")
        modes_fr = tk.Frame(t1, bg=pal.surface)
        modes_fr.pack(fill="x", pady=(2, 4))
        for m in DataSourceMode:
            tk.Radiobutton(modes_fr, text=m.label(lang), variable=self.source_var, value=m.value, bg=pal.surface, fg=pal.text_primary, selectcolor=pal.field_bg, activebackground=pal.surface, activeforeground=pal.text_primary, font=(UI_FONT, 10, "bold")).pack(side="left", padx=(0, 8))

        row_entry(t1, "URL (WDR / Server):", self.url_var)
        row_pair(t1, pick(lang, "Логин WDR:", "WDR User:", "WDR login:"), self.user_var, pick(lang, "Пароль WDR:", "WDR Pass:", "WDR parol:"), self.pass_var, show2="*", w2=16)

        inet_fr = tk.Frame(t1, bg=pal.surface)
        inet_fr.pack(fill="x", pady=3)
        tk.Label(inet_fr, text=pick(lang, "Интернет-источники:", "Internet feeds:", "Internet çeşmeleri:"), bg=pal.surface, fg=pal.text_secondary, font=(UI_FONT, 10, "bold")).pack(side="left", padx=(0, 8))
        for txt, v in [("AWC", self.awc_var), ("NOAA", self.noaa_var), ("VATSIM", self.vat_var)]:
            tk.Checkbutton(inet_fr, text=txt, variable=v, bg=pal.surface, fg=pal.text_primary, selectcolor=pal.field_bg, activebackground=pal.surface, activeforeground=pal.text_primary, font=(UI_FONT, 10, "bold")).pack(side="left", padx=6)

        ttk.Separator(t1, orient="horizontal").pack(fill="x", pady=6)

        sys_p, _ = WindowsProxyDetector.detect_system_proxy()
        det_txt = f"{sys_p[0]}:{sys_p[1]}" if sys_p else pick(lang, "не найден", "none detected", "tapylmady")
        px_hdr = tk.Frame(t1, bg=pal.surface)
        px_hdr.pack(fill="x", pady=(0, 2))
        tk.Label(px_hdr, text=pick(lang, f"2. Прокси (Windows: {det_txt})", f"2. Proxy (Windows: {det_txt})", f"2. Proksi (Windows: {det_txt})"), bg=pal.surface, fg=pal.accent_cyan, font=(UI_FONT, 11, "bold")).pack(side="left")
        tk.Button(px_hdr, text=pick(lang, "Пресет 197.40.0.1:8080", "Preset 197.40.0.1:8080", "197.40.0.1:8080 goý"), command=self._apply_corp_preset, bg=pal.button_bg, fg=pal.metar_amber, highlightbackground=pal.border, highlightthickness=1, relief="flat", padx=10, pady=2, cursor="hand2", font=(UI_FONT, 10, "bold")).pack(side="right")

        pm_fr = tk.Frame(t1, bg=pal.surface)
        pm_fr.pack(fill="x", pady=2)
        for pm in ProxyMode:
            tk.Radiobutton(pm_fr, text=pm.label(lang), variable=self.pmode_var, value=pm.value, bg=pal.surface, fg=pal.text_primary, selectcolor=pal.field_bg, activebackground=pal.surface, activeforeground=pal.text_primary, font=(UI_FONT, 10, "bold")).pack(side="left", padx=(0, 10))

        row_pair(t1, pick(lang, "Хост прокси:", "Proxy Host:", "Proksi host:"), self.phost_var, pick(lang, "Порт:", "Port:", "Port:"), self.pport_var, w2=10)
        row_pair(t1, pick(lang, "Логин прокси:", "Proxy User:", "Proksi login:"), self.puser_var, pick(lang, "Пароль прокси:", "Proxy Pass:", "Proksi parol:"), self.ppass_var, show2="*", w2=16)

        byp_fr = tk.Frame(t1, bg=pal.surface)
        byp_fr.pack(fill="x", pady=(3, 4))
        tk.Checkbutton(byp_fr, text=pick(lang, "Обходить для локальных IP", "Bypass local IPs", "Ýerli IP-lere proksisiz"), variable=self.pbypass_loc, bg=pal.surface, fg=pal.text_primary, selectcolor=pal.field_bg, activebackground=pal.surface, activeforeground=pal.text_primary, font=(UI_FONT, 10)).pack(side="left", padx=(0, 14))
        tk.Checkbutton(byp_fr, text=pick(lang, "Прямой доступ к метеосерверу WDR", "Direct to departmental WDR server", "WDR serwere göni"), variable=self.pbypass_srv, bg=pal.surface, fg=pal.text_primary, selectcolor=pal.field_bg, activebackground=pal.surface, activeforeground=pal.text_primary, font=(UI_FONT, 10)).pack(side="left")

        # Compact diagnostics output box inside scroll area
        self.diag_box = scrolledtext.ScrolledText(t1, height=5, wrap="word", bg=pal.field_bg, fg=pal.text_primary, font=(MONO_FONT, 10))
        self.diag_box.pack(fill="both", expand=True, pady=(4, 2))

        # Tab 2: Network Logs
        t2 = tk.Frame(nb, bg=pal.surface, padx=12, pady=12)
        nb.add(t2, text=pick(lang, "Журнал сети", "Network Logs", "Tor ýazgylary"))
        self.log_box = scrolledtext.ScrolledText(t2, wrap="word", bg=pal.field_bg, fg=pal.text_primary, font=(MONO_FONT, 11))
        self.log_box.pack(fill="both", expand=True)
        self._load_logs()

        # Tab 3: Author / About (scrollable cleanly on small screens)
        t3_root = tk.Frame(nb, bg=pal.surface)
        nb.add(t3_root, text="ℹ " + pick(lang, "Автор", "About", "Awtor"))
        _cv3, t3_scroll = _make_scrollable_body(t3_root, pal.surface)
        t3 = tk.Frame(t3_scroll, bg=pal.surface, padx=16, pady=14)
        t3.pack(fill="both", expand=True)

        card = tk.Frame(t3, bg=pal.secondary_field_bg, highlightbackground=pal.border_strong, highlightthickness=1, padx=18, pady=14)
        card.pack(fill="x", pady=(0, 10))

        hero = tk.Frame(card, bg=pal.secondary_field_bg)
        hero.pack(fill="x", pady=(0, 6))
        self._about_logo = load_app_photo("meteotablo_icon.png")
        if self._about_logo is not None:
            tk.Label(hero, image=self._about_logo, bg=pal.secondary_field_bg).pack(side="left", padx=(0, 14))
        hero_txt = tk.Frame(hero, bg=pal.secondary_field_bg)
        hero_txt.pack(side="left", fill="x", expand=True)
        tk.Label(hero_txt, text=f"{APP_TITLE} v{APP_VERSION}", bg=pal.secondary_field_bg, fg=pal.text_primary, font=(UI_FONT, 17, "bold"), anchor="w").pack(fill="x", pady=(0, 3))
        tk.Label(
            hero_txt,
            text=f"{pick(lang, 'Автор', 'Author', 'Awtor')}: {AUTHOR_NAME} ({AUTHOR_HANDLE})",
            bg=pal.secondary_field_bg,
            fg=pal.metar_amber,
            font=(UI_FONT, 14, "bold"),
            anchor="w",
        ).pack(fill="x")
        tk.Label(card, text=f"Email: {AUTHOR_EMAIL}", bg=pal.secondary_field_bg, fg=pal.accent_cyan, font=(MONO_FONT, 12, "bold"), anchor="w").pack(fill="x", pady=(0, 8))
        tk.Label(
            card,
            text=author_ownership_notice(lang),
            bg=pal.secondary_field_bg,
            fg=pal.text_secondary,
            font=(UI_FONT, 11),
            justify="left",
            anchor="w",
            wraplength=720,
        ).pack(fill="x", pady=(0, 8))
        tk.Label(card, text=COPYRIGHT_LINE, bg=pal.secondary_field_bg, fg=pal.text_muted, font=(UI_FONT, 11, "bold"), anchor="w").pack(fill="x")

        import sys as _sys
        from meteo_network import StateStorage as _StateStorage
        info_card = tk.Frame(t3, bg=pal.field_bg, highlightbackground=pal.border, highlightthickness=1, padx=14, pady=10)
        info_card.pack(fill="x")
        st_dir = _StateStorage().base_dir
        tk.Label(
            info_card,
            text=f"Python {_sys.version.split()[0]} · {_sys.platform} · Storage: {st_dir}",
            bg=pal.field_bg,
            fg=pal.text_secondary,
            font=(MONO_FONT, 10),
            anchor="w",
            justify="left",
            wraplength=720,
        ).pack(fill="x")

        ab_btns = tk.Frame(t3, bg=pal.surface, pady=10)
        ab_btns.pack(fill="x")
        tk.Button(
            ab_btns,
            text=pick(lang, "Копировать Email автора", "Copy Author Email", "Awtor poçtasyny kopiýala"),
            command=lambda: (self.clipboard_clear(), self.clipboard_append(AUTHOR_EMAIL)),
            bg=pal.button_bg,
            fg=pal.text_primary,
            relief="flat",
            padx=14,
            pady=6,
            cursor="hand2",
            font=(UI_FONT, 11, "bold"),
        ).pack(side="left")

        if 0 <= initial_tab < nb.index("end"):
            nb.select(initial_tab)

    def _apply_corp_preset(self) -> None:
        self.pmode_var.set(ProxyMode.HTTP.value)
        self.phost_var.set("197.40.0.1")
        self.pport_var.set("8080")
        self.pbypass_loc.set(True)

    def _build_cfg(self) -> ServerConfig:
        return ServerConfig(
            url=self.url_var.get().strip(),
            username=self.user_var.get().strip(),
            password=self.pass_var.get().strip(),
            source_mode=DataSourceMode(self.source_var.get()),
            use_awc=self.awc_var.get(),
            use_noaa=self.noaa_var.get(),
            use_vatsim=self.vat_var.get(),
            proxy_mode=ProxyMode(self.pmode_var.get()),
            proxy_host=self.phost_var.get().strip(),
            proxy_port=int(self.pport_var.get().strip() or 8080),
            proxy_username=self.puser_var.get().strip(),
            proxy_password=self.ppass_var.get().strip(),
            proxy_bypass_local=self.pbypass_loc.get(),
            proxy_bypass_custom_server=self.pbypass_srv.get(),
        )

    def _run_test(self) -> None:
        cfg = self._build_cfg()
        self.diag_box.delete("1.0", "end")
        self.diag_box.insert("end", pick(self.lang, "Тестирование маршрутов…\n", "Testing routes…\n", "Baglanyşyk barlanýar…\n"))

        def worker() -> None:
            report = self.repo.test_connectivity(self.icao, cfg, self.lang)
            if self.winfo_exists():
                self.after(0, lambda: self._show_test_result(report))

        threading.Thread(target=worker, daemon=True).start()

    def _show_test_result(self, report: str) -> None:
        self.diag_box.delete("1.0", "end")
        self.diag_box.insert("end", report)
        self._load_logs()

    def _load_logs(self) -> None:
        self.log_box.delete("1.0", "end")
        self.log_box.insert("end", "\n".join(GLOBAL_LOGS.snapshot()[-150:]))

    def _save(self) -> None:
        try:
            cfg = self._build_cfg()
        except Exception as exc:
            messagebox.showerror(APP_TITLE, str(exc), parent=self)
            return
        self.on_save(cfg)
        self.destroy()


class AirportsRunwaysDialog(tk.Toplevel):
    """Manage Favorite Airports and Favorite Runways."""

    def __init__(
        self,
        parent: tk.Misc,
        pal: ThemePalette,
        lang: AppLanguage,
        favorites: List[str],
        fav_runways: List[FavoriteRunway],
        current_icao: str,
        on_update: Callable[[List[str], List[FavoriteRunway], Optional[str]], None],
    ) -> None:
        super().__init__(parent)
        self.pal = pal
        self.lang = lang
        self.favorites = list(favorites)
        self.fav_runways = list(fav_runways)
        self.current_icao = current_icao
        self.on_update = on_update

        self.title(pick(lang, "Аэродромы и Избранные ВПП", "Airports & Favorite Runways", "Aerodromlar we Saýlanan UGZ"))
        self.configure(bg=pal.bg)
        _center_window(self, 780, 560)

        nb = ttk.Notebook(self)
        nb.pack(fill="both", expand=True, padx=12, pady=12)

        # Tab 1: Favorite Airports
        t1 = tk.Frame(nb, bg=pal.surface, padx=12, pady=12)
        nb.add(t1, text=pick(lang, "Избранные аэродромы", "Favorite Airports", "Saýlanan aerodromlar"))

        add_fr = tk.Frame(t1, bg=pal.surface)
        add_fr.pack(fill="x", pady=(0, 8))
        new_icao_var = tk.StringVar()
        tk.Label(add_fr, text="ICAO:", bg=pal.surface, fg=pal.text_secondary, font=(UI_FONT, 11, "bold")).pack(side="left")
        tk.Entry(add_fr, textvariable=new_icao_var, width=8, font=(MONO_FONT, 13, "bold"), bg=pal.field_bg, fg=pal.text_primary).pack(side="left", padx=6)

        lb = tk.Listbox(t1, bg=pal.field_bg, fg=pal.text_primary, font=(MONO_FONT, 13))
        lb.pack(fill="both", expand=True, pady=6)

        def reload_airports() -> None:
            lb.delete(0, "end")
            for code in self.favorites:
                st = AirportCatalog.find_or_default(code)
                lb.insert("end", f"{code}  —  {st.localized_city(lang)} ({st.name})")

        def add_ap() -> None:
            c = new_icao_var.get().strip().upper()
            if len(c) == 4 and c.isalnum() and c not in self.favorites:
                self.favorites.append(c)
                new_icao_var.set("")
                reload_airports()
                self.on_update(self.favorites, self.fav_runways, None)

        def rem_ap() -> None:
            sel = lb.curselection()
            if sel and len(self.favorites) > 1:
                self.favorites.pop(sel[0])
                reload_airports()
                self.on_update(self.favorites, self.fav_runways, None)

        def open_ap() -> None:
            sel = lb.curselection()
            if sel:
                self.on_update(self.favorites, self.fav_runways, self.favorites[sel[0]])
                self.destroy()

        tk.Button(add_fr, text="+ " + pick(lang, "Добавить", "Add", "Goş"), command=add_ap, bg=pal.button_active_bg, fg=pal.text_primary, relief="flat", padx=12, pady=5, font=(UI_FONT, 11, "bold")).pack(side="left", padx=4)
        tk.Button(add_fr, text=pick(lang, "Открыть выбранный", "Open Selected", "Saýlanany aç"), command=open_ap, bg=pal.button_bg, fg=pal.text_primary, relief="flat", padx=12, pady=5, font=(UI_FONT, 11, "bold")).pack(side="left", padx=4)
        tk.Button(add_fr, text=pick(lang, "Удалить", "Remove", "Poz"), command=rem_ap, bg=pal.button_bg, fg=pal.negative_red, relief="flat", padx=12, pady=5, font=(UI_FONT, 11, "bold")).pack(side="right")
        reload_airports()

        # Tab 2: Favorite Runways
        t2 = tk.Frame(nb, bg=pal.surface, padx=12, pady=12)
        nb.add(t2, text=pick(lang, "Избранные ВПП", "Favorite Runways", "Saýlanan UGZ"))

        r_add = tk.Frame(t2, bg=pal.surface)
        r_add.pack(fill="x", pady=(0, 8))
        r_icao = tk.StringVar(value=current_icao)
        r_des = tk.StringVar(value="35L")
        r_hdg = tk.StringVar(value="354")
        r_note = tk.StringVar(value="")

        for lbl, v, w in [("ICAO", r_icao, 6), ("RWY", r_des, 6), ("HDG°", r_hdg, 5), ("Note", r_note, 18)]:
            tk.Label(r_add, text=lbl, bg=pal.surface, fg=pal.text_secondary, font=(UI_FONT, 11, "bold")).pack(side="left")
            tk.Entry(r_add, textvariable=v, width=w, font=(MONO_FONT, 12, "bold"), bg=pal.field_bg, fg=pal.text_primary).pack(side="left", padx=(3, 8))

        rlb = tk.Listbox(t2, bg=pal.field_bg, fg=pal.text_primary, font=(MONO_FONT, 13))
        rlb.pack(fill="both", expand=True, pady=6)

        def reload_rwys() -> None:
            rlb.delete(0, "end")
            for rw in self.fav_runways:
                rlb.insert("end", f"{rw.icao} · RWY {rw.designator} ({rw.heading_deg:03d}°)  {rw.note}")

        def add_rwy() -> None:
            c = r_icao.get().strip().upper()
            d = r_des.get().strip().upper()
            try:
                h = int(r_hdg.get().strip())
                h = ((h - 1) % 360) + 1
            except ValueError:
                return
            if len(c) == 4 and d:
                rid = f"{c}_{d}_{h}"
                self.fav_runways = [r for r in self.fav_runways if r.id != rid]
                self.fav_runways.append(FavoriteRunway(id=rid, icao=c, designator=d, heading_deg=h, note=r_note.get().strip()))
                reload_rwys()
                self.on_update(self.favorites, self.fav_runways, None)

        def rem_rwy() -> None:
            sel = rlb.curselection()
            if sel:
                self.fav_runways.pop(sel[0])
                reload_rwys()
                self.on_update(self.favorites, self.fav_runways, None)

        tk.Button(r_add, text="+ RWY", command=add_rwy, bg=pal.button_active_bg, fg=pal.text_primary, relief="flat", padx=12, pady=5, font=(UI_FONT, 11, "bold")).pack(side="left", padx=4)
        tk.Button(r_add, text=pick(lang, "Удалить", "Remove", "Poz"), command=rem_rwy, bg=pal.button_bg, fg=pal.negative_red, relief="flat", padx=12, pady=5, font=(UI_FONT, 11, "bold")).pack(side="right")
        reload_rwys()


class NotamDetailDialog(tk.Toplevel):
    def __init__(self, parent: tk.Misc, pal: ThemePalette, lang: AppLanguage, notice: NotamNotice) -> None:
        super().__init__(parent)
        self.title(f"NOTAM {notice.id} · {notice.location_icao}")
        self.configure(bg=pal.bg)
        _center_window(self, 720, 500)

        top = tk.Frame(self, bg=pal.surface, padx=14, pady=12)
        top.pack(fill="x", padx=12, pady=(12, 6))
        sev_col = pal.negative_red if notice.severity == NotamSeverity.CRITICAL else (pal.metar_amber if notice.severity == NotamSeverity.HIGH else pal.accent_cyan)
        tk.Label(top, text=f"[{notice.severity.label(lang)}] {notice.id} · {notice.location_icao}", bg=pal.surface, fg=sev_col, font=(UI_FONT, 14, "bold")).pack(anchor="w")
        tk.Label(top, text=notice.headline, bg=pal.surface, fg=pal.text_primary, font=(UI_FONT, 13, "bold")).pack(anchor="w", pady=(2, 4))
        tk.Label(top, text=f"UTC: {notice.valid_from_utc} → {notice.valid_to_utc}" + (f" | D) {notice.schedule_text}" if notice.schedule_text else "") + (f" | {notice.lower_limit or ''}..{notice.upper_limit or ''}" if notice.lower_limit or notice.upper_limit else ""), bg=pal.surface, fg=pal.text_secondary, font=(MONO_FONT, 11)).pack(anchor="w")

        txt = scrolledtext.ScrolledText(self, wrap="word", bg=pal.field_bg, fg=pal.text_primary, font=(MONO_FONT, 12))
        txt.pack(fill="both", expand=True, padx=12, pady=6)
        txt.insert("end", notice.raw_text)
        txt.configure(state="disabled")

        btns = tk.Frame(self, bg=pal.bg, padx=12, pady=8)
        btns.pack(fill="x")
        tk.Button(btns, text=pick(lang, "Копировать NOTAM", "Copy NOTAM", "NOTAM kopiýala"), command=lambda: (self.clipboard_clear(), self.clipboard_append(notice.raw_text)), bg=pal.button_active_bg, fg=pal.text_primary, relief="flat", padx=14, pady=6, font=(UI_FONT, 11, "bold")).pack(side="left")
        tk.Button(btns, text=pick(lang, "Закрыть", "Close", "Ýap"), command=self.destroy, bg=pal.button_bg, fg=pal.text_primary, relief="flat", padx=14, pady=6, font=(UI_FONT, 11, "bold")).pack(side="right")


class NotamPasteDialog(tk.Toplevel):
    def __init__(self, parent: tk.Misc, pal: ThemePalette, lang: AppLanguage, station: AirportStation, on_parse: Callable[[str], None]) -> None:
        super().__init__(parent)
        self.title(pick(lang, f"Вставить сырой NOTAM ({station.icao})", f"Paste Raw NOTAM ({station.icao})", f"NOTAM goýmak ({station.icao})"))
        self.configure(bg=pal.bg)
        _center_window(self, 700, 460)

        tk.Label(self, text=pick(lang, "Вставьте AFTN / ICAO / FAA NOTAM текст:", "Paste raw AFTN / ICAO / FAA NOTAM feed:", "AFTN / ICAO / FAA NOTAM tekstini goýuň:"), bg=pal.bg, fg=pal.text_secondary, font=(UI_FONT, 12, "bold")).pack(anchor="w", padx=12, pady=(12, 4))
        txt = scrolledtext.ScrolledText(self, wrap="word", bg=pal.field_bg, fg=pal.text_primary, font=(MONO_FONT, 12))
        txt.pack(fill="both", expand=True, padx=12, pady=6)

        btns = tk.Frame(self, bg=pal.bg, padx=12, pady=8)
        btns.pack(fill="x")
        tk.Button(btns, text=pick(lang, "Разобрать NOTAM", "Parse Feed", "NOTAM seljer"), command=lambda: (on_parse(txt.get("1.0", "end")), self.destroy()), bg=pal.button_active_bg, fg=pal.text_primary, relief="flat", padx=14, pady=6, font=(UI_FONT, 11, "bold")).pack(side="right")
        tk.Button(btns, text=pick(lang, "Отмена", "Cancel", "Ýatyr"), command=self.destroy, bg=pal.button_bg, fg=pal.text_primary, relief="flat", padx=14, pady=6, font=(UI_FONT, 11, "bold")).pack(side="right", padx=8)


class VoiceInputDialog(tk.Toplevel):
    """Hands-free Windows SAPI5 Voice Search + Quick Phonetic Command Console."""

    def __init__(self, parent: tk.Misc, pal: ThemePalette, lang: AppLanguage, on_execute: Callable[[str], None]) -> None:
        super().__init__(parent)
        self.pal = pal
        self.lang = lang
        self.on_execute = on_execute
        self.title(pick(lang, "Голосовой ввод диспетчера", "Hands-Free Voice Search", "Sesli gözleg"))
        self.configure(bg=pal.bg)
        _center_window(self, 640, 420)

        tk.Label(self, text=pick(lang, "Скажите ICAO фонетически («Alfa Mike Bravo»), город («Mary», «Ashgabat») или команду («Open NOTAMs», «Compare», «Refresh»):", "Speak NATO phonetic ICAO, city name, or command ('Open NOTAMs', 'Compare', 'Refresh'):", "ICAO harp («Alfa Mike Bravo»), şäher («Mary», «Aşgabat») ýa-da buýruk aýdyň:"), bg=pal.bg, fg=pal.text_secondary, wraplength=600, justify="left", font=(UI_FONT, 11)).pack(anchor="w", padx=14, pady=(12, 8))

        self.status_lbl = tk.Label(self, text=("Windows Speech API OK" if WindowsVoiceHelper.is_supported() else pick(lang, "Микрофон SAPI доступен на Windows (доступен ручной ввод)", "Windows SAPI mic on Windows (text input ready)", "Mikrofon Windows-da işleýär")), bg=pal.bg, fg=pal.accent_cyan, font=(UI_FONT, 12, "bold"))
        self.status_lbl.pack(anchor="w", padx=14)

        self.cmd_var = tk.StringVar()
        ent = tk.Entry(self, textvariable=self.cmd_var, bg=pal.field_bg, fg=pal.text_primary, font=(MONO_FONT, 15, "bold"))
        ent.pack(fill="x", padx=14, pady=8)
        ent.focus_set()

        self.preview_lbl = tk.Label(self, text="", bg=pal.surface, fg=pal.positive_green, font=(UI_FONT, 12, "bold"), padx=12, pady=10)
        self.preview_lbl.pack(fill="x", padx=14, pady=(0, 8))

        chips_fr = tk.Frame(self, bg=pal.bg)
        chips_fr.pack(fill="x", padx=14, pady=4)
        for sample in ("Mary", "UTAA", "Alfa Mike Bravo", "Open NOTAMs", "Compare", "Refresh"):
            tk.Button(chips_fr, text=sample, command=lambda s=sample: self.cmd_var.set(s), bg=pal.button_bg, fg=pal.text_primary, relief="flat", padx=10, pady=4, font=(UI_FONT, 10, "bold")).pack(side="left", padx=3)

        def on_change(*_args) -> None:
            res = VoiceAerodromeCommandParser.parse(self.cmd_var.get())
            self.preview_lbl.config(text=res.summary(self.lang))

        self.cmd_var.trace_add("write", on_change)
        ent.bind("<Return>", lambda _e: self._apply())

        btns = tk.Frame(self, bg=pal.bg, padx=14, pady=12)
        btns.pack(fill="x")
        tk.Button(btns, text="[MIC] " + pick(lang, "Слушать микрофон", "Listen Mic", "Mikrofony diňle"), command=self._listen, bg=pal.button_bg, fg=pal.text_primary, relief="flat", padx=14, pady=6, font=(UI_FONT, 11, "bold")).pack(side="left")
        tk.Button(btns, text=pick(lang, "Выполнить", "Execute", "Ýerine ýetir"), command=self._apply, bg=pal.button_active_bg, fg=pal.text_primary, relief="flat", padx=16, pady=6, font=(UI_FONT, 11, "bold")).pack(side="right")

    def _listen(self) -> None:
        self.status_lbl.config(text=pick(self.lang, "Говорите в микрофон (до 9 сек)…", "Listening (up to 9s)…", "Diňlenýär (9 sek)…"))

        def cb(text: Optional[str], err: Optional[str]) -> None:
            if not self.winfo_exists():
                return
            self.after(0, lambda: self._on_voice(text, err))

        WindowsVoiceHelper.listen_once_async(cb)

    def _on_voice(self, text: Optional[str], err: Optional[str]) -> None:
        if text:
            self.cmd_var.set(text)
            self.status_lbl.config(text=pick(self.lang, "Распознано!", "Recognized!", "Tapylly!"))
            self._apply()
        else:
            self.status_lbl.config(text=err or "No speech")

    def _apply(self) -> None:
        val = self.cmd_var.get().strip()
        if val:
            self.on_execute(val)
            self.destroy()


class NotamSectionDialog(tk.Toplevel):
    """Dedicated Full-Screen/Window NOTAM Section (moved off main board footer)."""

    def __init__(
        self,
        parent: tk.Misc,
        pal: ThemePalette,
        lang: AppLanguage,
        station: AirportStation,
        notices: List[NotamNotice],
        on_refresh: Callable[[Callable[[List[NotamNotice]], None]], None],
        on_paste: Callable[[str], List[NotamNotice]],
    ) -> None:
        super().__init__(parent)
        self.pal = pal
        self.lang = lang
        self.station = station
        self.notices = list(notices)
        self.on_refresh = on_refresh
        self.on_paste = on_paste
        self.filter_mode = "ALL"

        self.title(f"NOTAM · {station.icao} ({station.localized_city(lang)})")
        self.configure(bg=pal.bg)
        _center_window(self, 900, 640)

        top = tk.Frame(self, bg=pal.surface, highlightbackground=pal.border, highlightthickness=1, padx=12, pady=10)
        top.pack(fill="x", padx=12, pady=(12, 6))
        self.count_lbl = tk.Label(top, text="", bg=pal.surface, fg=pal.text_primary, font=(UI_FONT, 13, "bold"))
        self.count_lbl.pack(side="left")

        for mode, lbl in [
            ("ALL", pick(lang, "Все", "All", "Hemmesi")),
            ("IMPORTANT", pick(lang, "Важные", "Important", "Möhüm")),
            ("RUNWAY", pick(lang, "ВПП", "Runways", "UGZ")),
        ]:
            tk.Button(top, text=lbl, command=lambda m=mode: self._set_filter(m), bg=pal.button_bg, fg=pal.text_primary, relief="flat", padx=11, pady=5, cursor="hand2", font=(UI_FONT, 11, "bold")).pack(side="left", padx=4)

        tk.Button(top, text="[+] " + pick(lang, "Вставить NOTAM", "Paste NOTAM", "NOTAM goý"), command=self._open_paste, bg=pal.button_bg, fg=pal.text_primary, relief="flat", padx=11, pady=5, cursor="hand2", font=(UI_FONT, 11, "bold")).pack(side="right", padx=3)
        tk.Button(top, text="↻ " + pick(lang, "Обновить", "Refresh", "Täzele"), command=self._refresh, bg=pal.button_active_bg, fg=pal.text_primary, relief="flat", padx=12, pady=5, cursor="hand2", font=(UI_FONT, 11, "bold")).pack(side="right", padx=3)

        # Scrollable cards canvas
        wrap = tk.Frame(self, bg=pal.bg)
        wrap.pack(fill="both", expand=True, padx=12, pady=(0, 12))
        cv = tk.Canvas(wrap, bg=pal.bg, highlightthickness=0)
        sb = ttk.Scrollbar(wrap, orient="vertical", command=cv.yview)
        cv.configure(yscrollcommand=sb.set)
        sb.pack(side="right", fill="y")
        cv.pack(side="left", fill="both", expand=True)

        self.cards_box = tk.Frame(cv, bg=pal.bg)
        win_id = cv.create_window((0, 0), window=self.cards_box, anchor="nw")
        self.cards_box.bind("<Configure>", lambda _e: cv.configure(scrollregion=cv.bbox("all")))
        cv.bind("<Configure>", lambda e: cv.itemconfigure(win_id, width=e.width))
        self._render()

    def _set_filter(self, m: str) -> None:
        self.filter_mode = m
        self._render()

    def _refresh(self) -> None:
        self.count_lbl.config(text=pick(self.lang, "Загрузка NOTAM…", "Fetching NOTAMs…", "NOTAM ýüklenýär…"))

        def cb(new_list: List[NotamNotice]) -> None:
            if self.winfo_exists():
                self.notices = new_list
                self._render()

        self.on_refresh(cb)

    def _open_paste(self) -> None:
        def parsed_cb(raw: str) -> None:
            self.notices = self.on_paste(raw)
            self._render()

        NotamPasteDialog(self, self.pal, self.lang, self.station, parsed_cb)

    def _render(self) -> None:
        for ch in self.cards_box.winfo_children():
            ch.destroy()

        if self.filter_mode == "IMPORTANT":
            filtered = [n for n in self.notices if n.severity != NotamSeverity.INFO]
        elif self.filter_mode == "RUNWAY":
            filtered = [n for n in self.notices if n.affected_runways]
        else:
            filtered = self.notices

        crit = sum(1 for n in self.notices if n.severity == NotamSeverity.CRITICAL)
        self.count_lbl.config(text=f"NOTAM {self.station.icao}: {len(filtered)}/{len(self.notices)}  (CRIT: {crit})")

        if not filtered:
            tk.Label(
                self.cards_box,
                text=pick(
                    self.lang,
                    f"Активных NOTAM для {self.station.icao} не найдено.\nНажмите «↻ Обновить» или вставьте текст через «[+] Вставить NOTAM».",
                    f"No active NOTAMs found for {self.station.icao}.\nClick '↻ Refresh' or paste raw AFTN text via '[+] Paste NOTAM'.",
                    f"{self.station.icao} üçin işjeň NOTAM tapylmady.\n«↻ Täzele» ýa-da «[+] NOTAM goý» düwmesini ulanyň.",
                ),
                bg=self.pal.surface,
                fg=self.pal.text_secondary,
                font=(UI_FONT, 12),
                padx=20,
                pady=24,
                justify="left",
            ).pack(fill="x", pady=8)
            return

        for n in filtered:
            sev_col = self.pal.negative_red if n.severity == NotamSeverity.CRITICAL else (self.pal.metar_amber if n.severity == NotamSeverity.HIGH else self.pal.accent_cyan)
            card = tk.Frame(self.cards_box, bg=self.pal.surface, highlightbackground=sev_col, highlightthickness=2, padx=14, pady=10, cursor="hand2")
            card.pack(fill="x", pady=5)
            tk.Label(card, text=f"[{n.severity.label(self.lang)}] {n.id} · {n.category.label(self.lang)} · {n.valid_from_utc} → {n.valid_to_utc}", bg=self.pal.surface, fg=sev_col, font=(MONO_FONT, 11, "bold"), anchor="w").pack(fill="x")
            tk.Label(card, text=n.headline, bg=self.pal.surface, fg=self.pal.text_primary, font=(UI_FONT, 12, "bold"), anchor="w").pack(fill="x", pady=(2, 2))
            tk.Label(card, text=n.summary, bg=self.pal.surface, fg=self.pal.text_secondary, font=(UI_FONT, 11), justify="left", anchor="w", wraplength=780).pack(fill="x")
            for w in [card] + list(card.winfo_children()):
                w.bind("<Button-1>", lambda _e, notice=n: NotamDetailDialog(self, self.pal, self.lang, notice))


class SigmetDialog(tk.Toplevel):
    """Live SIGMET / AIRMET Hazardous Weather Advisories."""

    def __init__(self, parent: tk.Misc, pal: ThemePalette, lang: AppLanguage, repo: MeteoRepository, cfg: ServerConfig) -> None:
        super().__init__(parent)
        self.pal = pal
        self.lang = lang
        self.repo = repo
        self.cfg = cfg
        self.items: List[dict] = []

        self.title(pick(lang, "SIGMET / AIRMET (Опасные явления)", "SIGMET / AIRMET Advisories", "SIGMET / AIRMET (Howply hadysalar)"))
        self.configure(bg=pal.bg)
        _center_window(self, 860, 600)

        top = tk.Frame(self, bg=pal.surface, padx=12, pady=10)
        top.pack(fill="x", padx=12, pady=(12, 6))
        tk.Label(top, text=pick(lang, "Фильтр:", "Filter:", "Gözleg:"), bg=pal.surface, fg=pal.text_secondary, font=(UI_FONT, 11, "bold")).pack(side="left")
        self.flt_var = tk.StringVar()
        tk.Entry(top, textvariable=self.flt_var, bg=pal.field_bg, fg=pal.text_primary, font=(MONO_FONT, 12, "bold"), width=18).pack(side="left", padx=8)
        self.status_lbl = tk.Label(top, text="", bg=pal.surface, fg=pal.accent_cyan, font=(UI_FONT, 11, "bold"))
        self.status_lbl.pack(side="left", padx=8)
        tk.Button(top, text="↻ " + pick(lang, "Загрузить SIGMET", "Fetch SIGMETs", "SIGMET al"), command=self._load, bg=pal.button_active_bg, fg=pal.text_primary, relief="flat", padx=14, pady=6, font=(UI_FONT, 11, "bold")).pack(side="right")

        self.box = scrolledtext.ScrolledText(self, wrap="word", bg=pal.field_bg, fg=pal.text_primary, font=(MONO_FONT, 12))
        self.box.pack(fill="both", expand=True, padx=12, pady=(0, 12))
        self.flt_var.trace_add("write", lambda *_: self._render())
        self._load()

    def _load(self) -> None:
        self.status_lbl.config(text=pick(self.lang, "Загрузка…", "Fetching…", "Ýüklenýär…"))

        def worker() -> None:
            data = self.repo.fetch_sigmets(self.cfg)
            if self.winfo_exists():
                self.after(0, lambda: self._loaded(data))

        threading.Thread(target=worker, daemon=True).start()

    def _loaded(self, data: List[dict]) -> None:
        self.items = data
        self.status_lbl.config(text=f"{len(data)} advisories")
        self._render()

    def _render(self) -> None:
        q = self.flt_var.get().strip().upper()
        self.box.configure(state="normal")
        self.box.delete("1.0", "end")
        shown = 0
        for obj in self.items:
            raw = str(obj.get("rawSigmet") or obj.get("rawAirSigmet") or obj.get("rawText") or "").strip()
            fir = str(obj.get("firId") or obj.get("icaoId") or obj.get("seriesId") or "")
            haz = str(obj.get("hazard") or obj.get("phenomenon") or "")
            line = f"[{obj.get('_kind', 'SIGMET')}] {fir} {haz}\n{raw}\n"
            if q and q not in line.upper():
                continue
            self.box.insert("end", line + "-" * 60 + "\n")
            shown += 1
        if shown == 0:
            self.box.insert("end", pick(self.lang, "Совпадений не найдено.", "No matching SIGMET/AIRMET entries.", "SIGMET tapylmady."))
        self.box.configure(state="disabled")


class AbbreviationsDialog(tk.Toplevel):
    """Searchable 44+ Aviation METAR / TAF Abbreviations Glossary matching Android WeatherAbbreviationsScreen."""

    def __init__(self, parent: tk.Misc, pal: ThemePalette, lang: AppLanguage) -> None:
        super().__init__(parent)
        self.pal = pal
        self.lang = lang
        self.selected_cat = GlossaryCategory.ALL

        self.title("▤ " + pick(lang, "Сокращения METAR / TAF (Справочник)", "METAR / TAF Abbreviations Glossary", "METAR / TAF Gysgaltmalar sözlügi"))
        self.configure(bg=pal.bg)
        _center_window(self, 920, 680)

        top = tk.Frame(self, bg=pal.surface, highlightbackground=pal.border_strong, highlightthickness=1, padx=12, pady=8)
        top.pack(fill="x", padx=10, pady=(10, 6))

        sr = tk.Frame(top, bg=pal.surface)
        sr.pack(fill="x")
        tk.Label(sr, text=pick(lang, "Поиск:", "Search:", "Gözle:"), bg=pal.surface, fg=pal.text_secondary, font=(UI_FONT, 11, "bold")).pack(side="left")
        self.q_var = tk.StringVar()
        tk.Entry(sr, textvariable=self.q_var, bg=pal.field_bg, fg=pal.text_primary, insertbackground=pal.text_primary, font=(MONO_FONT, 12, "bold"), width=28).pack(side="left", padx=8)
        tk.Button(sr, text="×", command=lambda: self.q_var.set(""), bg=pal.button_bg, fg=pal.text_primary, relief="flat", padx=8, pady=2, cursor="hand2", font=(UI_FONT, 10, "bold")).pack(side="left")
        self.count_lbl = tk.Label(sr, text="", bg=pal.secondary_field_bg, fg=pal.accent_cyan, font=(MONO_FONT, 10, "bold"), padx=8, pady=2)
        self.count_lbl.pack(side="right")

        cat_r = tk.Frame(top, bg=pal.surface)
        cat_r.pack(fill="x", pady=(6, 0))
        self.cat_btns: Dict[GlossaryCategory, tk.Button] = {}
        for cat in GlossaryCategory:
            b = tk.Button(
                cat_r,
                text=cat.localized_title(lang),
                command=lambda c=cat: self._set_cat(c),
                bg=pal.button_bg,
                fg=pal.text_primary,
                highlightbackground=pal.border,
                highlightthickness=1,
                relief="flat",
                padx=8,
                pady=3,
                cursor="hand2",
                font=(UI_FONT, 9, "bold"),
            )
            b.pack(side="left", padx=(0, 4))
            self.cat_btns[cat] = b

        host = tk.Frame(self, bg=pal.bg)
        host.pack(fill="both", expand=True, padx=10, pady=(0, 6))
        _cv, self.cards_box = _make_scrollable_body(host, pal.bg)

        foot = tk.Frame(self, bg=pal.bg, padx=10, pady=4)
        foot.pack(fill="x")
        tk.Button(foot, text=pick(lang, "Закрыть", "Close", "Ýap"), command=self.destroy, bg=pal.button_bg, fg=pal.text_primary, relief="flat", padx=14, pady=4, cursor="hand2", font=(UI_FONT, 10, "bold")).pack(side="right")

        self.q_var.trace_add("write", lambda *_: self._render())
        self._render()

    def _set_cat(self, cat: GlossaryCategory) -> None:
        self.selected_cat = cat
        self._render()

    def _render(self) -> None:
        pal = self.pal
        L = self.lang
        for c, b in self.cat_btns.items():
            act = c == self.selected_cat
            b.config(bg=pal.button_active_bg if act else pal.button_bg, fg=pal.accent_cyan if act else pal.text_primary, highlightbackground=pal.accent_cyan if act else pal.border)

        for ch in self.cards_box.winfo_children():
            ch.destroy()

        entries = filter_glossary(self.q_var.get(), self.selected_cat)
        self.count_lbl.config(text=f"{len(entries)} / {len(AVIATION_GLOSSARY)}")

        if not entries:
            tk.Label(
                self.cards_box,
                text=pick(L, "По вашему запросу коды не найдены.", "No matching abbreviations found.", "Gözleg boýunça kod tapylmady."),
                bg=pal.surface,
                fg=pal.text_secondary,
                font=(UI_FONT, 12, "bold"),
                padx=16,
                pady=24,
            ).pack(fill="x", pady=8)
            return

        for e in entries:
            col = pal.negative_red if e.is_hazardous else pal.metar_amber
            card = tk.Frame(self.cards_box, bg=pal.surface, highlightbackground=col if e.is_hazardous else pal.border, highlightthickness=1)
            card.pack(fill="x", pady=3)
            tk.Frame(card, bg=col, width=4).pack(side="left", fill="y")
            body = tk.Frame(card, bg=pal.surface, padx=10, pady=7)
            body.pack(side="left", fill="both", expand=True)

            hdr = tk.Frame(body, bg=pal.surface)
            hdr.pack(fill="x")
            tk.Label(hdr, text=e.code, bg=pal.secondary_field_bg, fg=col, highlightbackground=col, highlightthickness=1, font=(MONO_FONT, 11, "bold"), padx=8, pady=1).pack(side="left")
            if e.is_hazardous:
                tk.Label(hdr, text="HAZARD", bg=pal.negative_red, fg="#FFFFFF", font=(MONO_FONT, 9, "bold"), padx=6, pady=1).pack(side="left", padx=6)
            tk.Label(hdr, text=e.localized_title(L), bg=pal.surface, fg=pal.text_primary, font=(UI_FONT, 11, "bold")).pack(side="left", padx=8)
            tk.Label(hdr, text=e.category.localized_title(L), bg=pal.surface, fg=pal.accent_cyan, font=(UI_FONT, 9, "bold")).pack(side="right")

            tk.Label(body, text=e.localized_description(L), bg=pal.surface, fg=pal.text_secondary, font=(UI_FONT, 10), anchor="w", justify="left", wraplength=840).pack(fill="x", pady=(4, 2))
            if e.example:
                tk.Label(body, text=f"{pick(L, 'Пример', 'Example', 'Mysal')}: {e.example}", bg=pal.field_bg, fg=pal.positive_green, font=(MONO_FONT, 10, "bold"), anchor="w", padx=8, pady=2).pack(anchor="w")


class ShiftLogbookDialog(tk.Toplevel):
    """Persistent Dispatcher Shift Logbook."""

    def __init__(
        self,
        parent: tk.Misc,
        pal: ThemePalette,
        lang: AppLanguage,
        entries: List[str],
        station: AirportStation,
        on_save_entries: Callable[[List[str]], None],
    ) -> None:
        super().__init__(parent)
        self.pal = pal
        self.lang = lang
        self.entries = list(entries)
        self.station = station
        self.on_save_entries = on_save_entries

        self.title(pick(lang, "Журнал смены диспетчера", "Dispatcher Shift Logbook", "Smena žurnaly"))
        self.configure(bg=pal.bg)
        _center_window(self, 800, 580)

        top = tk.Frame(self, bg=pal.surface, padx=12, pady=10)
        top.pack(fill="x", padx=12, pady=(12, 6))
        note_var = tk.StringVar()
        ent = tk.Entry(top, textvariable=note_var, bg=pal.field_bg, fg=pal.text_primary, font=(UI_FONT, 12))
        ent.pack(side="left", fill="x", expand=True, padx=(0, 8))

        def add_note() -> None:
            txt = note_var.get().strip()
            if not txt:
                return
            from datetime import datetime, timezone
            stamp = datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%MZ")
            self.entries.insert(0, f"[{stamp} · {self.station.icao}] {txt}")
            self.entries = self.entries[:200]
            note_var.set("")
            self.on_save_entries(self.entries)
            refresh()

        def clear_notes() -> None:
            self.entries.clear()
            self.on_save_entries(self.entries)
            refresh()

        def export_notes() -> None:
            path = filedialog.asksaveasfilename(defaultextension=".txt", initialfile="shift_logbook.txt", parent=self)
            if path:
                Path(path).write_text("\n".join(self.entries), encoding="utf-8")
                messagebox.showinfo(APP_TITLE, f"Saved: {path}", parent=self)

        ent.bind("<Return>", lambda _e: add_note())
        tk.Button(top, text="+ " + pick(lang, "Запись", "Add Note", "Ýazgy goş"), command=add_note, bg=pal.button_active_bg, fg=pal.text_primary, relief="flat", padx=12, pady=5, font=(UI_FONT, 11, "bold")).pack(side="left", padx=2)
        tk.Button(top, text=pick(lang, "Экспорт", "Export", "Eksport"), command=export_notes, bg=pal.button_bg, fg=pal.text_primary, relief="flat", padx=10, pady=5, font=(UI_FONT, 11, "bold")).pack(side="left", padx=2)
        tk.Button(top, text=pick(lang, "Очистить", "Clear", "Arassala"), command=clear_notes, bg=pal.button_bg, fg=pal.negative_red, relief="flat", padx=10, pady=5, font=(UI_FONT, 11, "bold")).pack(side="left", padx=2)

        box = scrolledtext.ScrolledText(self, wrap="word", bg=pal.field_bg, fg=pal.text_primary, font=(MONO_FONT, 12))
        box.pack(fill="both", expand=True, padx=12, pady=(0, 12))

        def refresh() -> None:
            box.configure(state="normal")
            box.delete("1.0", "end")
            box.insert("end", "\n".join(self.entries) if self.entries else pick(lang, "Журнал пуст.", "Logbook empty.", "Žurnal boş."))
            box.configure(state="disabled")

        refresh()


class DualRunwayRoseDialog(tk.Toplevel):
    """
    Dual Opposing Runway Wind Rose Dialog ("Двойная Роза Ветров ВПП")
    showing BOTH reciprocal ends of the selected runway pair side-by-side
    with live animated wind vectors, corner badges, and headwind/crosswind comparison.
    """

    def __init__(
        self,
        parent: tk.Misc,
        pal: ThemePalette,
        lang: AppLanguage,
        station: AirportStation,
        weather: Optional[DecodedWeather],
        alert_cfg: AlertConfig,
        wind_unit: WindSpeedUnit,
        runway_pool: List[tuple],
        initial_pair_idx: int = 0,
        on_toggle_unit: Optional[Callable[[], WindSpeedUnit]] = None,
    ) -> None:
        super().__init__(parent)
        self.pal = pal
        self.lang = lang
        self.station = station
        self.weather = weather
        self.alert_cfg = alert_cfg
        self.wind_unit = wind_unit
        self.runway_pool = runway_pool or [("36", 360, "18", 180)]
        self.pair_idx = initial_pair_idx % len(self.runway_pool)
        self.on_toggle_unit = on_toggle_unit
        self._anim_phase = 0.0

        self.title(
            pick(
                lang,
                f"Двойная Роза Ветров ВПП · {station.icao}",
                f"Dual Runway Wind Rose · {station.icao}",
                f"Goşa şemal rozasy UGZ · {station.icao}",
            )
        )
        self.configure(bg=pal.bg)
        _center_window(self, 920, 620)

        # Top control bar
        top = tk.Frame(self, bg=pal.surface, highlightbackground=pal.border_strong, highlightthickness=1, padx=14, pady=8)
        top.pack(fill="x", padx=12, pady=(12, 8))

        tk.Label(
            top,
            text=pick(lang, "Полоса ВПП:", "Runway Pair:", "Zolak jübüti:"),
            bg=pal.surface,
            fg=pal.text_secondary,
            font=(UI_FONT, 11, "bold"),
        ).pack(side="left", padx=(0, 8))

        self.pair_btn = tk.Menubutton(
            top,
            text="",
            bg=pal.button_active_bg,
            fg=pal.text_primary,
            activebackground=pal.button_active_bg,
            activeforeground=pal.text_primary,
            highlightbackground=pal.accent_cyan,
            highlightthickness=1,
            relief="flat",
            padx=12,
            pady=5,
            cursor="hand2",
            font=(MONO_FONT, 12, "bold"),
        )
        pair_menu = tk.Menu(
            self.pair_btn,
            tearoff=0,
            bg=pal.field_bg,
            fg=pal.text_primary,
            activebackground=pal.button_active_bg,
            activeforeground=pal.text_primary,
            font=(MONO_FONT, 11, "bold"),
        )
        for idx, p in enumerate(self.runway_pool):
            pair_menu.add_command(
                label=f"{p[0]} ({p[1]:03d}°) / {p[2]} ({p[3]:03d}°)",
                command=lambda i=idx: self._select_pair(i),
            )
        self.pair_btn.configure(menu=pair_menu)
        self.pair_btn.pack(side="left", padx=(0, 12))

        self.unit_btn = tk.Button(
            top,
            text="",
            command=self._cycle_unit,
            bg=pal.button_bg,
            fg=pal.text_primary,
            highlightbackground=pal.border_strong,
            highlightthickness=1,
            relief="flat",
            padx=12,
            pady=5,
            cursor="hand2",
            font=(UI_FONT, 11, "bold"),
        )
        self.unit_btn.pack(side="left")

        self.wx_summary_lbl = tk.Label(
            top,
            text="",
            bg=pal.surface,
            fg=pal.metar_amber,
            font=(MONO_FONT, 11, "bold"),
            anchor="e",
        )
        self.wx_summary_lbl.pack(side="right")

        # Main side-by-side dual canvas area
        body = tk.Frame(self, bg=pal.bg)
        body.pack(fill="both", expand=True, padx=12, pady=(0, 8))
        body.columnconfigure(0, weight=1, uniform="dual")
        body.columnconfigure(1, weight=1, uniform="dual")
        body.rowconfigure(0, weight=1)

        l_card = tk.Frame(body, bg=pal.surface, highlightbackground=pal.border_strong, highlightthickness=1, padx=8, pady=8)
        l_card.grid(row=0, column=0, sticky="nsew", padx=(0, 6))
        self.left_hdr = tk.Label(l_card, text="", bg=pal.field_bg, fg=pal.text_primary, font=(UI_FONT, 13, "bold"), highlightbackground=pal.border, highlightthickness=1, pady=4)
        self.left_hdr.pack(fill="x", pady=(0, 6))
        self.left_canvas = tk.Canvas(l_card, bg=pal.surface, highlightthickness=0, cursor="hand2")
        self.left_canvas.pack(fill="both", expand=True)
        self.left_canvas.bind("<Configure>", lambda _e: self._redraw())
        self.left_canvas.bind("<Button-1>", lambda _e: self._cycle_unit())

        r_card = tk.Frame(body, bg=pal.surface, highlightbackground=pal.border_strong, highlightthickness=1, padx=8, pady=8)
        r_card.grid(row=0, column=1, sticky="nsew", padx=(6, 0))
        self.right_hdr = tk.Label(r_card, text="", bg=pal.field_bg, fg=pal.text_primary, font=(UI_FONT, 13, "bold"), highlightbackground=pal.border, highlightthickness=1, pady=4)
        self.right_hdr.pack(fill="x", pady=(0, 6))
        self.right_canvas = tk.Canvas(r_card, bg=pal.surface, highlightthickness=0, cursor="hand2")
        self.right_canvas.pack(fill="both", expand=True)
        self.right_canvas.bind("<Configure>", lambda _e: self._redraw())
        self.right_canvas.bind("<Button-1>", lambda _e: self._cycle_unit())

        # Bottom summary strip matching screenshot 2 + Close button
        bot = tk.Frame(self, bg=pal.surface, highlightbackground=pal.border_strong, highlightthickness=1, padx=14, pady=8)
        bot.pack(fill="x", padx=12, pady=(0, 12))
        self.summary_lbl = tk.Label(bot, text="", bg=pal.surface, fg=pal.text_primary, font=(MONO_FONT, 12, "bold"), anchor="w")
        self.summary_lbl.pack(side="left", fill="x", expand=True)
        tk.Button(
            bot,
            text=pick(lang, "Закрыть", "Close", "Ýap"),
            command=self.destroy,
            bg=pal.button_bg,
            fg=pal.text_primary,
            highlightbackground=pal.border_strong,
            highlightthickness=1,
            relief="flat",
            padx=16,
            pady=5,
            cursor="hand2",
            font=(UI_FONT, 11, "bold"),
        ).pack(side="right")

        self._redraw()
        self._tick()

    def _select_pair(self, idx: int) -> None:
        self.pair_idx = idx % len(self.runway_pool)
        self._redraw()

    def _cycle_unit(self) -> None:
        if self.on_toggle_unit is not None:
            res = self.on_toggle_unit()
            self.wind_unit = res if isinstance(res, WindSpeedUnit) else self.wind_unit.next()
        else:
            self.wind_unit = self.wind_unit.next()
        self._redraw()

    def _redraw(self) -> None:
        if not self.winfo_exists():
            return
        pal = self.pal
        lang = self.lang
        p = self.runway_pool[self.pair_idx]
        d1, h1, d2, h2 = p[0], p[1], p[2], p[3]
        self.pair_btn.config(text=f"{d1} / {d2} ▾")
        wu = self.wind_unit.label(lang)
        self.unit_btn.config(text=pick(lang, f"Сменить ед. ветра ({wu})", f"Wind Unit ({wu})", f"Şemal birligi ({wu})"))

        w = self.weather
        if w:
            spd = UnitConverter.format_wind_speed(w.wind.speed_kt, self.wind_unit)
            gst = f"G{UnitConverter.format_wind_speed(w.wind.gust_kt, self.wind_unit)}" if w.wind.gust_kt else ""
            d_s = "VRB" if w.wind.is_variable else (f"{w.wind.direction_deg:03d}°" if w.wind.direction_deg is not None else "---°")
            self.wx_summary_lbl.config(text=f"{self.station.icao} · {w.observation_time_utc} · {d_s} {spd}{gst} {wu}")
        else:
            self.wx_summary_lbl.config(text=f"{self.station.icao} · --")

        c1 = draw_wind_rose_dial(
            self.left_canvas,
            pal,
            lang,
            self.wind_unit,
            self.alert_cfg,
            w,
            d1,
            h1,
            d2,
            h2,
            w.rvr_primary_meters if w else None,
            self._anim_phase,
        )
        c2 = draw_wind_rose_dial(
            self.right_canvas,
            pal,
            lang,
            self.wind_unit,
            self.alert_cfg,
            w,
            d2,
            h2,
            d1,
            h1,
            w.rvr_secondary_meters if w else None,
            self._anim_phase,
        )

        if c1 and c2:
            hw1 = UnitConverter.wind_from_knots(c1.headwind_kt, self.wind_unit)
            xw1 = UnitConverter.wind_from_knots(c1.crosswind_kt, self.wind_unit)
            hw2 = UnitConverter.wind_from_knots(c2.headwind_kt, self.wind_unit)
            xw2 = UnitConverter.wind_from_knots(c2.crosswind_kt, self.wind_unit)
            s1 = f"-{abs(hw1):.1f}" if c1.is_tailwind else f"+{abs(hw1):.1f}"
            s2 = f"-{abs(hw2):.1f}" if c2.is_tailwind else f"+{abs(hw2):.1f}"
            rec1 = " ★" if (not c1.is_tailwind and c2.is_tailwind) else ""
            rec2 = " ★" if (not c2.is_tailwind and c1.is_tailwind) else ""
            self.left_hdr.config(
                text=f"{pick(lang, 'ВПП', 'RWY', 'UGZ')} {d1} ({h1:03d}°){rec1}",
                fg=pal.positive_green if not c1.is_tailwind else pal.negative_red,
            )
            self.right_hdr.config(
                text=f"{pick(lang, 'ВПП', 'RWY', 'UGZ')} {d2} ({h2:03d}°){rec2}",
                fg=pal.positive_green if not c2.is_tailwind else pal.negative_red,
            )
            w_tag = pick(lang, "Встр", "HW", "Garşy")
            x_tag = pick(lang, "Бок", "XW", "Gapd")
            self.summary_lbl.config(
                text=f"{d1}: {w_tag} {s1} / {x_tag} {xw1:.1f} {wu}    |    {d2}: {w_tag} {s2} / {x_tag} {xw2:.1f} {wu}"
            )
        else:
            self.left_hdr.config(text=f"{pick(lang, 'ВПП', 'RWY', 'UGZ')} {d1} ({h1:03d}°)", fg=pal.text_primary)
            self.right_hdr.config(text=f"{pick(lang, 'ВПП', 'RWY', 'UGZ')} {d2} ({h2:03d}°)", fg=pal.text_primary)
            self.summary_lbl.config(text=pick(lang, "Ожидание METAR…", "Awaiting METAR…", "METAR garaşylýar…"))

    def _tick(self) -> None:
        if not self.winfo_exists():
            return
        self._anim_phase = (self._anim_phase + 0.065) % 1.0
        if self.weather and (self.weather.wind.speed_kt > 0 or self.weather.wind.is_variable):
            p = self.runway_pool[self.pair_idx]
            draw_wind_rose_anim(self.left_canvas, self.pal, self.alert_cfg, self.weather, p[0], p[1], self._anim_phase)
            draw_wind_rose_anim(self.right_canvas, self.pal, self.alert_cfg, self.weather, p[2], p[3], self._anim_phase)
        self.after(75, self._tick)


class ToolsHubDialog(tk.Toplevel):
    """
    Consolidated Aviation Tools & Sections Hub ("Все разделы и инструменты")
    so the top cockpit toolbar remains sleek and fits on one screen without clutter.
    """

    def __init__(
        self,
        parent: tk.Misc,
        pal: ThemePalette,
        lang: AppLanguage,
        items: List[tuple],
    ) -> None:
        super().__init__(parent)
        self.pal = pal
        self.lang = lang
        self.title(pick(lang, "Разделы и инструменты", "Sections & Aviation Tools", "Bölümler we gurallar"))
        self.configure(bg=pal.bg)
        _center_window(self, 820, 620)

        hdr = tk.Frame(self, bg=pal.surface, highlightbackground=pal.border_strong, highlightthickness=1, padx=16, pady=9)
        hdr.pack(fill="x", padx=12, pady=(10, 6))
        tk.Label(
            hdr,
            text="☰ " + pick(lang, "Все разделы и авиационные инструменты", "All Sections & Aviation Tools", "Ähli bölümler we gurallar"),
            bg=pal.surface,
            fg=pal.text_primary,
            font=(UI_FONT, 13, "bold"),
        ).pack(side="left")
        tk.Label(
            hdr,
            text=f"{APP_TITLE} v{APP_VERSION} · {AUTHOR_HANDLE}",
            bg=pal.surface,
            fg=pal.metar_amber,
            font=(MONO_FONT, 11, "bold"),
        ).pack(side="right")

        foot = tk.Frame(self, bg=pal.bg)
        foot.pack(side="bottom", fill="x", padx=12, pady=(4, 10))
        tk.Label(foot, text=f"{APP_TITLE} v{APP_VERSION} · {COPYRIGHT_LINE}", bg=pal.bg, fg=pal.text_muted, font=(UI_FONT, 10, "bold")).pack(side="left")
        tk.Button(
            foot,
            text=pick(lang, "Закрыть", "Close", "Ýap"),
            command=self.destroy,
            bg=pal.button_bg,
            fg=pal.text_primary,
            relief="flat",
            padx=16,
            pady=5,
            cursor="hand2",
            font=(UI_FONT, 11, "bold"),
        ).pack(side="right")

        body_host = tk.Frame(self, bg=pal.bg)
        body_host.pack(fill="both", expand=True, padx=12, pady=(0, 4))
        _cv_hub, grid = _make_scrollable_body(body_host, pal.bg)
        cols = 2
        for c in range(cols):
            grid.columnconfigure(c, weight=1, uniform="toolgrid")

        for idx, (title, subtitle, accent_col, cmd) in enumerate(items):
            r, c = divmod(idx, cols)
            card = tk.Frame(grid, bg=pal.surface, highlightbackground=pal.border_strong, highlightthickness=1, cursor="hand2")
            card.grid(row=r, column=c, sticky="nsew", padx=4, pady=4)
            tk.Frame(card, bg=accent_col or pal.accent_cyan, width=5).pack(side="left", fill="y")
            body = tk.Frame(card, bg=pal.surface, padx=10, pady=6)
            body.pack(side="left", fill="both", expand=True)
            t_lbl = tk.Label(body, text=title, bg=pal.surface, fg=pal.text_primary, font=(UI_FONT, 11, "bold"), anchor="w")
            t_lbl.pack(fill="x")
            s_lbl = tk.Label(body, text=subtitle, bg=pal.surface, fg=pal.text_secondary, font=(UI_FONT, 10), anchor="w", justify="left", wraplength=330)
            s_lbl.pack(fill="x", pady=(1, 0))

            def _launch(fn=cmd) -> None:
                self.destroy()
                fn()

            for w in (card, body, t_lbl, s_lbl):
                w.bind("<Button-1>", lambda _e, fn=_launch: fn())


class NotificationsDialog(tk.Toplevel):
    """Weather Alerts & Notification Center + Configurable Dispatcher Thresholds."""

    def __init__(
        self,
        parent: tk.Misc,
        pal: ThemePalette,
        lang: AppLanguage,
        notifications: List[WeatherNotification],
        alert_cfg: AlertConfig,
        on_mark_all_read: Callable[[], None],
        on_clear_all: Callable[[], None],
        on_save_config: Callable[[AlertConfig], None],
        on_open_station: Callable[[str], None],
        initial_tab: int = 0,
    ) -> None:
        super().__init__(parent)
        self.pal = pal
        self.lang = lang
        self.notifications = list(notifications)
        self.alert_cfg = alert_cfg
        self.on_mark_all_read = on_mark_all_read
        self.on_clear_all = on_clear_all
        self.on_save_config = on_save_config
        self.on_open_station = on_open_station
        self.filter_mode = "ALL"

        self.title("⚠ " + pick(lang, "Уведомления и оповещения погоды", "Weather Notifications & Alerts", "Howa duýduryşlary"))
        self.configure(bg=pal.bg)
        _center_window(self, 820, 580)

        nb = ttk.Notebook(self)
        nb.pack(fill="both", expand=True, padx=10, pady=10)

        # Tab 1: Notification Feed
        t_feed = tk.Frame(nb, bg=pal.surface)
        nb.add(t_feed, text="⚠ " + pick(lang, "Лента уведомлений", "Notification Feed", "Duýduryş sanawy"))

        bar = tk.Frame(t_feed, bg=pal.secondary_field_bg, highlightbackground=pal.border, highlightthickness=1, padx=10, pady=8)
        bar.pack(fill="x", padx=10, pady=(10, 6))
        self.count_lbl = tk.Label(bar, text="", bg=pal.secondary_field_bg, fg=pal.text_primary, font=(UI_FONT, 12, "bold"))
        self.count_lbl.pack(side="left", padx=(0, 12))

        for mode, lbl in [
            ("ALL", pick(lang, "Все", "All", "Hemmesi")),
            ("UNREAD", pick(lang, "Новые", "Unread", "Täzeler")),
            ("CRITICAL", pick(lang, "Критичные", "Critical", "Howply")),
        ]:
            tk.Button(
                bar,
                text=lbl,
                command=lambda m=mode: self._set_filter(m),
                bg=pal.button_bg,
                fg=pal.text_primary,
                relief="flat",
                padx=10,
                pady=4,
                cursor="hand2",
                font=(UI_FONT, 10, "bold"),
            ).pack(side="left", padx=3)

        tk.Button(
            bar,
            text=pick(lang, "Очистить", "Clear", "Arassala"),
            command=self._clear,
            bg=pal.button_bg,
            fg=pal.negative_red,
            relief="flat",
            padx=10,
            pady=4,
            cursor="hand2",
            font=(UI_FONT, 10, "bold"),
        ).pack(side="right", padx=(4, 0))
        tk.Button(
            bar,
            text="✓ " + pick(lang, "Прочитать все", "Mark All Read", "Hemmesini okaldy"),
            command=self._mark_read,
            bg=pal.button_active_bg,
            fg=pal.text_primary,
            relief="flat",
            padx=10,
            pady=4,
            cursor="hand2",
            font=(UI_FONT, 10, "bold"),
        ).pack(side="right", padx=3)

        feed_host = tk.Frame(t_feed, bg=pal.surface, padx=10, pady=(0, 10))
        feed_host.pack(fill="both", expand=True)
        _cv_f, self.cards_box = _make_scrollable_body(feed_host, pal.surface)
        self._render_feed()

        # Tab 2: Alert Limits & Sound Settings
        t_cfg = tk.Frame(nb, bg=pal.surface)
        nb.add(t_cfg, text="⚙ " + pick(lang, "Лимиты и звук", "Thresholds & Sound", "Çäkler we ses"))

        cfg_btns = tk.Frame(t_cfg, bg=pal.secondary_field_bg, highlightbackground=pal.border_strong, highlightthickness=1, padx=12, pady=8)
        cfg_btns.pack(side="bottom", fill="x")
        tk.Button(cfg_btns, text=pick(lang, "Закрыть", "Close", "Ýap"), command=self.destroy, bg=pal.button_bg, fg=pal.text_primary, relief="flat", padx=14, pady=6, cursor="hand2", font=(UI_FONT, 10, "bold")).pack(side="right", padx=(8, 0))

        _cv_c, cfg_scroll = _make_scrollable_body(t_cfg, pal.surface)
        fr = tk.Frame(cfg_scroll, bg=pal.surface, padx=16, pady=12)
        fr.pack(fill="both", expand=True)

        en_var = tk.BooleanVar(value=alert_cfg.enabled)
        snd_var = tk.BooleanVar(value=alert_cfg.notify_sound)
        mon_var = tk.BooleanVar(value=alert_cfg.monitor_all_favorites)

        for txt, v in [
            (pick(lang, "Включить уведомления о погоде и лимитах", "Enable weather & limit notifications", "Howa we çäk duýduryşlaryny aç"), en_var),
            (pick(lang, "Звуковой сигнал при новом предупреждении", "Play chime on new warning/critical alert", "Täze duýduryşda ses ber"), snd_var),
            (pick(lang, "Отслеживать изменения на всех избранных аэродромах", "Monitor weather changes across favorite airports", "Halanýan aerodromlary yzarla"), mon_var),
        ]:
            tk.Checkbutton(fr, text=txt, variable=v, bg=pal.surface, fg=pal.text_primary, selectcolor=pal.field_bg, activebackground=pal.surface, activeforeground=pal.text_primary, font=(UI_FONT, 11, "bold")).pack(anchor="w", pady=3)

        ttk.Separator(fr, orient="horizontal").pack(fill="x", pady=8)

        fields = [
            (pick(lang, "Макс. ветер / порывы (kt):", "Max Wind / Gust (kt):", "Iň ýokary şemal (kt):"), tk.StringVar(value=str(alert_cfg.max_wind_kt))),
            (pick(lang, "Макс. боковой ветер (kt):", "Max Crosswind (kt):", "Iň ýokary gapdal şemal (kt):"), tk.StringVar(value=str(alert_cfg.max_crosswind_kt))),
            (pick(lang, "Скачок ветра для уведомления (kt):", "Wind Change Alert Delta (kt):", "Şemal üýtgemegi (kt):"), tk.StringVar(value=str(alert_cfg.notify_wind_change_kt))),
            (pick(lang, "Мин. видимость (м):", "Min Visibility (m):", "Iň pes görüş (m):"), tk.StringVar(value=str(alert_cfg.min_visibility_m))),
            (pick(lang, "Мин. ВНГО / Ceiling (ft):", "Min Ceiling (ft):", "Iň pes bulut araçägi (ft):"), tk.StringVar(value=str(alert_cfg.min_ceiling_ft))),
            (pick(lang, "Мин. RVR (м):", "Min RVR (m):", "Iň pes RVR (m):"), tk.StringVar(value=str(alert_cfg.min_rvr_m))),
            (pick(lang, "Мин. сцепление μ (0.00–1.00):", "Min Braking μ:", "Iň pes tormozlaşma μ:"), tk.StringVar(value=str(alert_cfg.min_friction_coeff))),
        ]
        for label, var in fields:
            r = tk.Frame(fr, bg=pal.surface)
            r.pack(fill="x", pady=4)
            tk.Label(r, text=label, bg=pal.surface, fg=pal.text_secondary, font=(UI_FONT, 11, "bold"), width=34, anchor="w").pack(side="left")
            tk.Entry(r, textvariable=var, width=12, font=(MONO_FONT, 12, "bold"), bg=pal.field_bg, fg=pal.text_primary, insertbackground=pal.text_primary).pack(side="left")

        def save_cfg() -> None:
            try:
                new_cfg = AlertConfig(
                    enabled=en_var.get(),
                    max_wind_kt=int(fields[0][1].get()),
                    max_crosswind_kt=int(fields[1][1].get()),
                    notify_wind_change_kt=max(2, int(fields[2][1].get())),
                    min_visibility_m=int(fields[3][1].get()),
                    min_ceiling_ft=int(fields[4][1].get()),
                    min_rvr_m=int(fields[5][1].get()),
                    min_friction_coeff=float(fields[6][1].get().replace(",", ".")),
                    notify_sound=snd_var.get(),
                    monitor_all_favorites=mon_var.get(),
                )
                self.on_save_config(new_cfg)
                messagebox.showinfo(APP_TITLE, pick(self.lang, "Настройки уведомлений сохранены", "Notification settings saved", "Duýduryş sazlamalary ýatda saklandy"), parent=self)
            except Exception as exc:
                messagebox.showerror(APP_TITLE, str(exc), parent=self)

        tk.Button(cfg_btns, text=pick(lang, "Сохранить настройки", "Save Settings", "Ýatda sakla"), command=save_cfg, bg=pal.button_active_bg, fg=pal.text_primary, highlightbackground=pal.accent_cyan, highlightthickness=1, relief="flat", padx=16, pady=6, cursor="hand2", font=(UI_FONT, 10, "bold")).pack(side="right")

        if 0 <= initial_tab < nb.index("end"):
            nb.select(initial_tab)

    def _set_filter(self, m: str) -> None:
        self.filter_mode = m
        self._render_feed()

    def _mark_read(self) -> None:
        for n in self.notifications:
            n.is_read = True
        self.on_mark_all_read()
        self._render_feed()

    def _clear(self) -> None:
        self.notifications.clear()
        self.on_clear_all()
        self._render_feed()

    def _render_feed(self) -> None:
        for ch in self.cards_box.winfo_children():
            ch.destroy()

        unread = sum(1 for n in self.notifications if not n.is_read)
        if self.filter_mode == "UNREAD":
            shown = [n for n in self.notifications if not n.is_read]
        elif self.filter_mode == "CRITICAL":
            shown = [n for n in self.notifications if n.severity == AlertSeverity.CRITICAL]
        else:
            shown = self.notifications

        self.count_lbl.config(
            text=pick(
                self.lang,
                f"Уведомления: {len(shown)} (новых: {unread})",
                f"Alerts: {len(shown)} (unread: {unread})",
                f"Duýduryşlar: {len(shown)} (täze: {unread})",
            )
        )

        if not shown:
            tk.Label(
                self.cards_box,
                text=pick(
                    self.lang,
                    "Активных уведомлений пока нет.\nПри смене категории полётов, резком изменении ветра/видимости или превышении лимитов уведомление появится здесь и на главном табло.",
                    "No notifications yet.\nCategory changes, sharp wind/visibility shifts, or limit exceedances will appear here and on the main ticker.",
                    "Häzirlikçe täze duýduryş ýok.\nHowa ýagdaýy ýa-da şemal çägi üýtgese, şu ýerde we esasy ekranda görkeziler.",
                ),
                bg=self.pal.field_bg,
                fg=self.pal.text_secondary,
                font=(UI_FONT, 11),
                padx=18,
                pady=22,
                justify="left",
                wraplength=720,
            ).pack(fill="x", pady=8)
            return

        for n in shown:
            col = (
                self.pal.negative_red
                if n.severity == AlertSeverity.CRITICAL
                else (self.pal.metar_amber if n.severity == AlertSeverity.WARNING else self.pal.accent_cyan)
            )
            card = tk.Frame(self.cards_box, bg=self.pal.field_bg, highlightbackground=col if not n.is_read else self.pal.border, highlightthickness=2 if not n.is_read else 1)
            card.pack(fill="x", pady=4)
            tk.Frame(card, bg=col, width=5).pack(side="left", fill="y")
            body = tk.Frame(card, bg=self.pal.field_bg, padx=12, pady=8)
            body.pack(side="left", fill="both", expand=True)

            top = tk.Frame(body, bg=self.pal.field_bg)
            top.pack(fill="x")
            dot = "● " if not n.is_read else ""
            tk.Label(top, text=f"{dot}[{n.severity.label(self.lang)}] {n.icao} · {n.obs_time_utc}", bg=self.pal.field_bg, fg=col, font=(MONO_FONT, 10, "bold")).pack(side="left")
            tk.Label(top, text=n.created_utc, bg=self.pal.field_bg, fg=self.pal.text_muted, font=(MONO_FONT, 9)).pack(side="right")

            tk.Label(body, text=n.title, bg=self.pal.field_bg, fg=self.pal.text_primary, font=(UI_FONT, 12, "bold"), anchor="w").pack(fill="x", pady=(2, 1))
            tk.Label(body, text=n.summary, bg=self.pal.field_bg, fg=self.pal.text_secondary, font=(UI_FONT, 10), anchor="w", justify="left", wraplength=620).pack(fill="x")

            right_act = tk.Frame(card, bg=self.pal.field_bg, padx=8, pady=8)
            right_act.pack(side="right", fill="y")
            tk.Button(
                right_act,
                text=pick(self.lang, f"Открыть {n.icao}", f"Open {n.icao}", f"{n.icao} aç"),
                command=lambda code=n.icao: (self.on_open_station(code), self.destroy()),
                bg=self.pal.button_active_bg,
                fg=self.pal.text_primary,
                relief="flat",
                padx=10,
                pady=4,
                cursor="hand2",
                font=(UI_FONT, 9, "bold"),
            ).pack(anchor="e")


class CrosswindBreakdownDialog(tk.Toplevel):
    """
    Detailed Configured Runways Crosswind & Headwind Breakdown Dialog
    with Interactive Graphical Wind Vector HSI Visualizer.
    """

    def __init__(
        self,
        parent: tk.Misc,
        pal: ThemePalette,
        lang: AppLanguage,
        station: AirportStation,
        weather: Optional[DecodedWeather],
        alert_cfg: AlertConfig,
        wind_unit: WindSpeedUnit,
        fav_runways: Optional[List[FavoriteRunway]] = None,
        initial_runway_idx: int = 0,
        on_toggle_unit: Optional[Callable[[], Optional[WindSpeedUnit]]] = None,
    ) -> None:
        super().__init__(parent)
        self.pal = pal
        self.lang = lang
        self.station = station
        self.weather = weather
        self.alert_cfg = alert_cfg
        self.wind_unit = wind_unit
        self.fav_runways = list(fav_runways or [])
        self.on_toggle_unit = on_toggle_unit
        self._anim_phase = 0.0

        self.runway_ends = self._build_runway_ends()
        safe_idx = initial_runway_idx % len(self.runway_ends)
        self.selected_idx = safe_idx
        self.custom_hdg: Optional[int] = None
        self.custom_wind: Optional[WindData] = None

        self.title(
            "⊕ "
            + pick(
                lang,
                f"Разбор бокового и встречного ветра · {station.icao}",
                f"Runway Crosswind & Headwind Breakdown · {station.icao}",
                f"Gapdal we garşy şemal seljermesi · {station.icao}",
            )
        )
        self.configure(bg=pal.bg)
        _center_window(self, 1020, 690)

        # Header
        hdr = tk.Frame(self, bg=pal.surface, highlightbackground=pal.border_strong, highlightthickness=1, padx=14, pady=9)
        hdr.pack(fill="x", padx=10, pady=(10, 6))
        tk.Label(
            hdr,
            text="⊕ "
            + pick(
                lang,
                f"ВСЕ ВПП {station.icao} · Встречный / Попутный и Боковой ветер",
                f"ALL RUNWAYS {station.icao} · Headwind / Tailwind & Crosswind",
                f"ÄHLI UGZ {station.icao} · Garşy / Arka we Gapdal şemal",
            ),
            bg=pal.surface,
            fg=pal.text_primary,
            font=(UI_FONT, 13, "bold"),
        ).pack(side="left")

        self.unit_btn = tk.Button(
            hdr,
            text=wind_unit.label(lang),
            command=self._cycle_unit,
            bg=pal.button_active_bg,
            fg=pal.metar_amber,
            relief="flat",
            padx=12,
            pady=4,
            cursor="hand2",
            font=(MONO_FONT, 10, "bold"),
        )
        self.unit_btn.pack(side="right", padx=(8, 0))

        self.wx_summary_lbl = tk.Label(hdr, text="", bg=pal.surface, fg=pal.accent_cyan, font=(MONO_FONT, 11, "bold"))
        self.wx_summary_lbl.pack(side="right")

        # Main 2-column content: Left = Configured Runways Breakdown List, Right = Graphical Vector Dial + Controls
        body = tk.Frame(self, bg=pal.bg)
        body.pack(fill="both", expand=True, padx=10, pady=(0, 6))
        body.columnconfigure(0, weight=11, uniform="xwcols")
        body.columnconfigure(1, weight=12, uniform="xwcols")
        body.rowconfigure(0, weight=1)

        left_box = tk.Frame(body, bg=pal.surface, highlightbackground=pal.border_strong, highlightthickness=1, padx=8, pady=8)
        left_box.grid(row=0, column=0, sticky="nsew", padx=(0, 5))
        tk.Label(
            left_box,
            text=pick(
                lang,
                f"Настроенные ВПП ({len(self.runway_ends)}) · нажмите для вектора",
                f"Configured Runways ({len(self.runway_ends)}) · click for vector",
                f"Sazlanan UGZ-lar ({len(self.runway_ends)}) · wektor üçin saýlaň",
            ),
            bg=pal.surface,
            fg=pal.metar_amber,
            font=(UI_FONT, 11, "bold"),
            anchor="w",
        ).pack(fill="x", pady=(0, 6))
        list_host = tk.Frame(left_box, bg=pal.surface)
        list_host.pack(fill="both", expand=True)
        _cv_list, self.rows_box = _make_scrollable_body(list_host, pal.surface)

        right_box = tk.Frame(body, bg=pal.surface, highlightbackground=pal.border_strong, highlightthickness=1, padx=10, pady=8)
        right_box.grid(row=0, column=1, sticky="nsew", padx=(5, 0))

        self.sel_title_lbl = tk.Label(right_box, text="", bg=pal.surface, fg=pal.accent_cyan, font=(MONO_FONT, 12, "bold"))
        self.sel_title_lbl.pack(fill="x", pady=(0, 4))

        self.vector_canvas = tk.Canvas(
            right_box,
            bg=pal.surface,
            height=300,
            highlightbackground=pal.border,
            highlightthickness=1,
            cursor="hand2",
        )
        self.vector_canvas.pack(fill="both", expand=True)
        self.vector_canvas.bind("<Configure>", lambda _e: self._draw_vector())
        self.vector_canvas.bind("<Button-1>", lambda _e: self._cycle_unit())

        self.comp_banner = tk.Label(
            right_box,
            text="",
            bg=pal.field_bg,
            fg=pal.text_primary,
            font=(MONO_FONT, 10, "bold"),
            padx=8,
            pady=6,
            highlightbackground=pal.border,
            highlightthickness=1,
        )
        self.comp_banner.pack(fill="x", pady=(6, 6))

        # Heading & Manual Test Wind controls
        ctrl = tk.Frame(right_box, bg=pal.field_bg, highlightbackground=pal.border, highlightthickness=1, padx=8, pady=6)
        ctrl.pack(fill="x")

        rwy_ctrl = tk.Frame(ctrl, bg=pal.field_bg)
        rwy_ctrl.pack(fill="x", pady=(0, 5))
        tk.Label(rwy_ctrl, text=pick(lang, "Курс°:", "Hdg°:", "UGZ°:"), bg=pal.field_bg, fg=pal.text_secondary, font=(UI_FONT, 9, "bold")).pack(side="left")
        self.hdg_var = tk.StringVar(value=f"{self.runway_ends[safe_idx][1]:03d}")
        tk.Entry(rwy_ctrl, textvariable=self.hdg_var, width=5, font=(MONO_FONT, 11, "bold"), bg=pal.secondary_field_bg, fg=pal.text_primary).pack(side="left", padx=(4, 6))
        for btxt, delta in [("-10°", -10), ("+10°", 10), ("⇄ 180°", 180)]:
            tk.Button(
                rwy_ctrl,
                text=btxt,
                command=lambda d=delta: self._nudge_heading(d),
                bg=pal.button_bg,
                fg=pal.metar_amber if delta == 180 else pal.text_primary,
                relief="flat",
                padx=7,
                pady=2,
                cursor="hand2",
                font=(MONO_FONT, 9, "bold"),
            ).pack(side="left", padx=2)
        tk.Button(
            rwy_ctrl,
            text=pick(lang, "Прим.", "Apply", "Ulan"),
            command=self._on_manual_wind,
            bg=pal.button_active_bg,
            fg=pal.accent_cyan,
            relief="flat",
            padx=8,
            pady=2,
            cursor="hand2",
            font=(UI_FONT, 9, "bold"),
        ).pack(side="right")

        wind_ctrl = tk.Frame(ctrl, bg=pal.field_bg)
        wind_ctrl.pack(fill="x")
        base_w = weather.wind if weather else WindData(direction_deg=270, speed_kt=15)
        self.wdir_var = tk.StringVar(value=f"{base_w.direction_deg if base_w.direction_deg is not None else 270:03d}")
        self.wspd_var = tk.StringVar(value=str(base_w.speed_kt))
        self.wgst_var = tk.StringVar(value=str(base_w.gust_kt) if base_w.gust_kt else "")
        for lbl, var in [
            (pick(lang, "Ветер°:", "Dir°:", "Şemal°:"), self.wdir_var),
            (pick(lang, "kt:", "kt:", "kt:"), self.wspd_var),
            (pick(lang, "Пор:", "Gst:", "Güýç:"), self.wgst_var),
        ]:
            tk.Label(wind_ctrl, text=lbl, bg=pal.field_bg, fg=pal.text_secondary, font=(UI_FONT, 9, "bold")).pack(side="left")
            tk.Entry(wind_ctrl, textvariable=var, width=4, font=(MONO_FONT, 10, "bold"), bg=pal.secondary_field_bg, fg=pal.text_primary).pack(side="left", padx=(2, 7))
        tk.Button(
            wind_ctrl,
            text="METAR",
            command=self._reset_to_metar,
            bg=pal.button_bg,
            fg=pal.positive_green,
            relief="flat",
            padx=8,
            pady=2,
            cursor="hand2",
            font=(MONO_FONT, 9, "bold"),
        ).pack(side="right")

        foot = tk.Frame(self, bg=pal.bg)
        foot.pack(fill="x", padx=10, pady=(0, 10))
        tk.Button(
            foot,
            text=pick(lang, "Закрыть", "Close", "Ýap"),
            command=self.destroy,
            bg=pal.button_bg,
            fg=pal.text_primary,
            relief="flat",
            padx=16,
            pady=5,
            cursor="hand2",
            font=(UI_FONT, 11, "bold"),
        ).pack(side="right")

        self._render_all()
        self._tick()

    def _build_runway_ends(self) -> List[tuple]:
        out: List[tuple] = []
        seen = set()
        for pair in self.station.runways:
            k1 = (pair.primary_designator, pair.primary_heading_deg)
            if k1 not in seen:
                seen.add(k1)
                out.append((pair.primary_designator, pair.primary_heading_deg, pair.reciprocal_designator, pair.reciprocal_heading_deg))
            k2 = (pair.reciprocal_designator, pair.reciprocal_heading_deg)
            if k2 not in seen:
                seen.add(k2)
                out.append((pair.reciprocal_designator, pair.reciprocal_heading_deg, pair.primary_designator, pair.primary_heading_deg))
        for fav in self.fav_runways:
            if fav.icao == self.station.icao:
                rec_h = ((fav.heading_deg + 179) % 360) + 1
                rec_d = f"{round(rec_h / 10.0) or 36:02d}"
                if (fav.designator, fav.heading_deg) not in seen:
                    seen.add((fav.designator, fav.heading_deg))
                    out.append((fav.designator, fav.heading_deg, rec_d, rec_h))
                if (rec_d, rec_h) not in seen:
                    seen.add((rec_d, rec_h))
                    out.append((rec_d, rec_h, fav.designator, fav.heading_deg))
        if not out:
            out = [("36", 360, "18", 180), ("18", 180, "36", 360)]
        return out

    def _effective_wind(self) -> WindData:
        if self.custom_wind is not None:
            return self.custom_wind
        if self.weather is not None:
            return self.weather.wind
        return WindData(direction_deg=270, speed_kt=15, is_variable=False)

    def _nudge_heading(self, delta: int) -> None:
        try:
            cur = int(float(self.hdg_var.get().strip()))
        except ValueError:
            cur = self.runway_ends[self.selected_idx][1]
        nxt = ((cur + delta - 1) % 360) + 1
        self.custom_hdg = nxt
        self.hdg_var.set(f"{nxt:03d}")
        self._render_all()

    def _on_manual_wind(self) -> None:
        try:
            hdg = int(float(self.hdg_var.get().strip())) % 360 or 360
            wdir = int(float(self.wdir_var.get().strip())) % 360
            wspd = max(0, int(float(self.wspd_var.get().strip())))
            graw = self.wgst_var.get().strip()
            wgst = max(wspd, int(float(graw))) if graw else None
        except ValueError:
            return
        self.custom_hdg = hdg
        self.custom_wind = WindData(direction_deg=wdir, speed_kt=wspd, gust_kt=wgst, is_variable=False)
        self._render_all()

    def _reset_to_metar(self) -> None:
        self.custom_hdg = None
        self.custom_wind = None
        des, hdg, _od, _oh = self.runway_ends[self.selected_idx]
        self.hdg_var.set(f"{hdg:03d}")
        w = self.weather.wind if self.weather else WindData(direction_deg=270, speed_kt=15)
        self.wdir_var.set(f"{w.direction_deg if w.direction_deg is not None else 270:03d}")
        self.wspd_var.set(str(w.speed_kt))
        self.wgst_var.set(str(w.gust_kt) if w.gust_kt else "")
        self._render_all()

    def _select_runway(self, idx: int) -> None:
        self.selected_idx = idx % len(self.runway_ends)
        self.custom_hdg = None
        self.hdg_var.set(f"{self.runway_ends[self.selected_idx][1]:03d}")
        self._render_all()

    def _cycle_unit(self) -> None:
        if self.on_toggle_unit is not None:
            res = self.on_toggle_unit()
            self.wind_unit = res if isinstance(res, WindSpeedUnit) else self.wind_unit.next()
        else:
            self.wind_unit = self.wind_unit.next()
        self._render_all()

    def _render_all(self) -> None:
        if not self.winfo_exists():
            return
        pal = self.pal
        lang = self.lang
        eff_wind = self._effective_wind()
        wu = self.wind_unit.label(lang)
        self.unit_btn.config(text=pick(lang, f"Ед. ({wu})", f"Unit ({wu})", f"Birlik ({wu})"))
        if eff_wind.is_calm:
            w_desc = pick(lang, f"Штиль · 0 {wu}", f"Calm · 0 {wu}", f"Asuda · 0 {wu}")
        elif eff_wind.is_variable:
            w_desc = f"VRB {UnitConverter.format_wind_speed(eff_wind.speed_kt, self.wind_unit)} {wu}"
        else:
            gst = f" G{UnitConverter.format_wind_speed(eff_wind.gust_kt, self.wind_unit)}" if eff_wind.gust_kt else ""
            w_desc = f"{eff_wind.direction_deg or 0:03d}° · {UnitConverter.format_wind_speed(eff_wind.speed_kt, self.wind_unit)}{gst} {wu}"
        src_tag = pick(lang, "ТЕСТ", "SIM", "SYN") if self.custom_wind is not None else (self.weather.observation_time_utc if self.weather else "--:--Z")
        self.wx_summary_lbl.config(text=f"{src_tag}  |  {w_desc}")

        for ch in self.rows_box.winfo_children():
            ch.destroy()

        lim_xw = max(5.0, float(self.alert_cfg.max_crosswind_kt))
        calcs = [
            (idx, d, h, calculate_runway_components(d, h, eff_wind))
            for idx, (d, h, _od, _oh) in enumerate(self.runway_ends)
        ]
        opt_idx = max(calcs, key=lambda t: (t[3].headwind_kt, -t[3].crosswind_kt))[0] if calcs else 0

        for idx, des, hdg, comp in calcs:
            is_sel = idx == self.selected_idx and self.custom_hdg is None
            is_opt = idx == opt_idx and not eff_wind.is_calm
            xw_pct = round(comp.crosswind_kt * 100.0 / lim_xw)
            if comp.crosswind_kt > lim_xw + 0.05:
                st_col, st_txt = pal.negative_red, pick(lang, "ЛИМИТ", "LIMIT", "ÇÄK")
            elif comp.crosswind_kt >= lim_xw * 0.75:
                st_col, st_txt = pal.metar_amber, pick(lang, "ВНИМ", "WARN", "ÜNS")
            else:
                st_col, st_txt = pal.positive_green, pick(lang, "НОРМА", "SAFE", "GOWY")

            card = tk.Frame(
                self.rows_box,
                bg=pal.button_active_bg if is_sel else pal.field_bg,
                highlightbackground=pal.accent_cyan if is_sel else pal.border,
                highlightthickness=2 if is_sel else 1,
                cursor="hand2",
                padx=8,
                pady=6,
            )
            card.pack(fill="x", pady=3)
            top = tk.Frame(card, bg=card.cget("bg"))
            top.pack(fill="x")

            star = " ★" if is_opt else ""
            l_des = tk.Label(
                top,
                text=f"{des} · {hdg:03d}°{star}",
                bg=card.cget("bg"),
                fg=pal.accent_cyan if is_sel else pal.text_primary,
                font=(MONO_FONT, 11, "bold"),
            )
            l_des.pack(side="left")

            hw_v = UnitConverter.wind_from_knots(abs(comp.headwind_kt), self.wind_unit)
            xw_v = UnitConverter.wind_from_knots(comp.crosswind_kt, self.wind_unit)
            hw_s = f"↓ TW -{hw_v:.1f}" if comp.is_tailwind else f"↑ HW +{hw_v:.1f}"
            hw_lbl = tk.Label(
                top,
                text=f"{hw_s} {wu}",
                bg=card.cget("bg"),
                fg=pal.negative_red if comp.is_tailwind else pal.positive_green,
                font=(MONO_FONT, 10, "bold"),
            )
            hw_lbl.pack(side="left", padx=(10, 8))

            xw_lbl = tk.Label(
                top,
                text=f"XW {xw_v:.1f} {wu}",
                bg=card.cget("bg"),
                fg=st_col,
                font=(MONO_FONT, 10, "bold"),
            )
            xw_lbl.pack(side="left")

            badge_lbl = tk.Label(
                top,
                text=f"{st_txt} {xw_pct}%",
                bg=pal.secondary_field_bg,
                fg=st_col,
                font=(MONO_FONT, 9, "bold"),
                padx=6,
                pady=1,
            )
            badge_lbl.pack(side="right")

            bar_cv = tk.Canvas(card, bg=pal.secondary_field_bg, height=6, highlightthickness=0)
            bar_cv.pack(fill="x", pady=(4, 0))
            frac = min(1.0, max(0.0, comp.crosswind_kt / lim_xw))
            bar_cv.bind(
                "<Configure>",
                lambda e, cv=bar_cv, f=frac, col=st_col: (
                    cv.delete("all"),
                    cv.create_rectangle(0, 0, max(4, e.width * f), 6, fill=col, outline=""),
                ),
            )

            for w in (card, top, l_des, hw_lbl, xw_lbl, badge_lbl, bar_cv):
                w.bind("<Button-1>", lambda _e, r_i=idx: self._select_runway(r_i))

        self._draw_vector()

    def _active_pair_for_dial(self) -> tuple:
        d, h, od, oh = self.runway_ends[self.selected_idx]
        if self.custom_hdg is not None:
            hdg = self.custom_hdg
            des = f"{round(hdg / 10.0) or 36:02d}"
            opp_h = ((hdg + 179) % 360) + 1
            opp_d = f"{round(opp_h / 10.0) or 36:02d}"
            return (des, hdg, opp_d, opp_h)
        return (d, h, od, oh)

    def _draw_vector(self) -> None:
        if not self.winfo_exists():
            return
        d1, h1, d2, h2 = self._active_pair_for_dial()
        eff_wind = self._effective_wind()
        if self.weather is not None and self.custom_wind is None:
            dial_wx = self.weather
            rvr_v = self.weather.rvr_primary_meters
        else:
            dial_wx = DecodedWeather(
                station_icao=self.station.icao,
                observation_time_utc="SIM",
                wind=eff_wind,
                visibility_meters=9999,
                is_cavok=True,
                clouds=[],
                ceiling_feet=None,
                ceiling_meters=None,
                ceiling_code=None,
                weather_phenomena="",
                temperature_c=self.weather.temperature_c if self.weather else 20,
                dew_point_c=self.weather.dew_point_c if self.weather else 8,
                qnh_hpa=self.weather.qnh_hpa if self.weather else 1013,
                qnh_inhg=self.weather.qnh_inhg if self.weather else 29.92,
                qfe_hpa=self.weather.qfe_hpa if self.weather else 1013,
                qfe_mmhg=self.weather.qfe_mmhg if self.weather else 760,
                rvr_primary_meters=None,
                rvr_secondary_meters=None,
                sunrise_utc="06:00Z",
                sunset_utc="18:00Z",
                raw_metar="",
                raw_taf="",
                source_label="SIM",
            )
            rvr_v = None

        self.sel_title_lbl.config(text=f"{self.station.icao}  RWY {d1} ({h1:03d}°)  /  {d2} ({h2:03d}°)")
        calc = draw_wind_rose_dial(
            self.vector_canvas,
            self.pal,
            self.lang,
            self.wind_unit,
            self.alert_cfg,
            dial_wx,
            d1,
            h1,
            d2,
            h2,
            rvr_v,
            self._anim_phase,
        )
        if calc is not None:
            wu = self.wind_unit.label(self.lang)
            hw_v = UnitConverter.wind_from_knots(abs(calc.headwind_kt), self.wind_unit)
            xw_v = UnitConverter.wind_from_knots(calc.crosswind_kt, self.wind_unit)
            hw_word = pick(self.lang, "Попутный", "Tailwind", "Arka") if calc.is_tailwind else pick(self.lang, "Встречный", "Headwind", "Garşy")
            xw_word = pick(self.lang, "Боковой", "Crosswind", "Gapdal")
            self.comp_banner.config(
                text=f"{hw_word}: {hw_v:.1f} {wu}   |   {xw_word}: {xw_v:.1f} {wu}",
                fg=self.pal.negative_red if calc.is_tailwind else self.pal.positive_green,
            )

    def _tick(self) -> None:
        if not self.winfo_exists():
            return
        self._anim_phase = (self._anim_phase + 0.065) % 1.0
        eff_wind = self._effective_wind()
        if eff_wind.speed_kt > 0 or eff_wind.is_variable:
            d1, h1, _d2, _h2 = self._active_pair_for_dial()
            dial_wx = self.weather if (self.weather is not None and self.custom_wind is None) else DecodedWeather(
                station_icao=self.station.icao,
                observation_time_utc="SIM",
                wind=eff_wind,
                visibility_meters=9999,
                is_cavok=True,
                clouds=[],
                ceiling_feet=None,
                ceiling_meters=None,
                ceiling_code=None,
                weather_phenomena="",
                temperature_c=20,
                dew_point_c=8,
                qnh_hpa=1013,
                qnh_inhg=29.92,
                qfe_hpa=1013,
                qfe_mmhg=760,
                rvr_primary_meters=None,
                rvr_secondary_meters=None,
                sunrise_utc="06:00Z",
                sunset_utc="18:00Z",
                raw_metar="",
                raw_taf="",
                source_label="SIM",
            )
            draw_wind_rose_anim(self.vector_canvas, self.pal, self.alert_cfg, dial_wx, d1, h1, self._anim_phase)
        self.after(75, self._tick)



