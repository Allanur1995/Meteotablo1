"""
Meteotablo Python Desktop & Mobile-Friendly Edition
Pure Python 3 standard library GUI matching the Android Meteotablo cockpit visual design:
- Crisp Day / Night Blue / Night Red aviation cockpit palettes with dark outer bezel
- High-legibility enlarged typography across desktop & Pydroid3 mobile screens
- Dedicated NOTAM Section Dialog (removed from bottom of main board)
- Left/Right Dual Runway Wind Rose Cards with 4 corner instrument badges, center Wind Box,
  white/high-contrast runway strip, warm wind arrow, animated crosswind vectors & safety corridor
- Center Telemetry Panel: Large UTC Clock, QNH, T, DP, Weather, MOR, Ceiling, Cloud Layers, DA/SNOWTAM, Sunrise/Sunset
- Full-width wrapped TAF & clickable METAR cards + 24h Trends, Comparison, SIGMET, Flight Ops & Alerts,
  Converter, Airports/Runways, Shift Logbook, Codes, Voice Search & Corporate Proxy Diagnostics.
"""
from __future__ import annotations

from datetime import datetime, timezone
import math
import os
from pathlib import Path
import sys
import tempfile
import threading
import tkinter as tk
from tkinter import messagebox, ttk
import traceback
from typing import Dict, List, Optional

_THIS_DIR = getattr(sys, "_MEIPASS", os.path.dirname(os.path.abspath(__file__)))
if _THIS_DIR not in sys.path:
    sys.path.insert(0, _THIS_DIR)

from meteo_dialogs import (
    AbbreviationsDialog,
    AirportsRunwaysDialog,
    ComparisonDialog,
    ConverterDialog,
    CrosswindBreakdownDialog,
    DualRunwayRoseDialog,
    FlightOpsDialog,
    MetarTableDialog,
    MetarTafDecoderDialog,
    NotamSectionDialog,
    NotificationsDialog,
    SettingsProxyDialog,
    ShiftLogbookDialog,
    SigmetDialog,
    ToolsHubDialog,
    TrendsDialog,
    configure_ttk_style,
    load_app_photo,
)
from meteo_wind_rose import draw_wind_rose_anim, draw_wind_rose_dial
from meteo_domain import (
    NotamFeedParser,
    SolarCalculator,
    UnitConverter,
    calculate_runway_components,
    compute_cloud_base_and_density_altitude,
    parse_metar_and_taf,
)
from meteo_models import (
    APP_TITLE,
    APP_VERSION,
    AUTHOR_HANDLE,
    AUTHOR_NAME,
    AirportCatalog,
    AirportStation,
    AlertConfig,
    AlertSeverity,
    AppLanguage,
    CORE_TURKMEN_ICAOS,
    CloudAltitudeUnit,
    CockpitThemeMode,
    DecodedWeather,
    FavoriteRunway,
    FlightCategory,
    MONO_FONT,
    NotamNotice,
    NotamSeverity,
    PALETTES,
    PressureUnit,
    ServerConfig,
    ThemePalette,
    UI_FONT,
    VisibilityUnit,
    WeatherNotification,
    WindSpeedUnit,
    pick,
)
from meteo_network import (
    GLOBAL_LOGS,
    MeteoRepository,
    StateStorage,
    WeatherFetchOutcome,
    WindHistoryPoint,
)


AUTO_REFRESH_OPTIONS = [0, 10, 20, 30, 60, 300, 900, 1800]


class FlowFrame(tk.Frame):
    """Automatically wraps child widgets onto new rows when viewport width narrows."""

    def __init__(self, master: tk.Misc, bg: str, hgap: int = 6, vgap: int = 5, **kw) -> None:
        super().__init__(master, bg=bg, **kw)
        self.pack_propagate(False)
        self._hgap = hgap
        self._vgap = vgap
        self._items: List[tk.Widget] = []
        self.bind("<Configure>", self._relayout)
        self.bind("<Map>", self._relayout)

    def add_item(self, w: tk.Widget) -> tk.Widget:
        self._items.append(w)
        self.after_idle(self._relayout)
        return w

    def relayout(self) -> None:
        self._relayout()

    def _relayout(self, _e=None) -> None:
        if not self.winfo_exists():
            return
        avail = max(self.winfo_width(), 240)
        x = 0
        y = 0
        row_h = 0
        for w in self._items:
            if not w.winfo_exists():
                continue
            req_w = max(w.winfo_reqwidth(), 24)
            req_h = max(w.winfo_reqheight(), 28)
            if x > 0 and (x + req_w) > avail:
                x = 0
                y += row_h + self._vgap
                row_h = 0
            w.place(x=x, y=y, width=min(req_w, avail), height=req_h)
            x += min(req_w, avail) + self._hgap
            row_h = max(row_h, req_h)
        total_h = max(34, y + row_h + 2)
        try:
            cur_h = int(float(self.cget("height") or 0))
        except Exception:
            cur_h = -1
        if cur_h != total_h:
            self.configure(height=total_h)


class MeteoTabloApp(tk.Tk):
    def __init__(self) -> None:
        super().__init__()
        self.storage = StateStorage()
        self.repo = MeteoRepository()

        saved = self.storage.load()
        AirportCatalog.load_dynamic_dicts(saved.get("dynamic_stations"))
        self.lang = self._enum(AppLanguage, saved.get("language"), AppLanguage.RU)
        self.theme_mode = self._enum(CockpitThemeMode, saved.get("theme_mode"), CockpitThemeMode.DAY)
        self.wind_unit = self._enum(WindSpeedUnit, saved.get("wind_unit"), WindSpeedUnit.KT)
        self.pressure_unit = self._enum(PressureUnit, saved.get("pressure_unit"), PressureUnit.HPA)
        self.cloud_unit = self._enum(CloudAltitudeUnit, saved.get("cloud_unit"), CloudAltitudeUnit.METERS)
        self.visibility_unit = self._enum(VisibilityUnit, saved.get("visibility_unit"), VisibilityUnit.METERS)

        self.server_cfg = ServerConfig.from_dict(saved.get("server_cfg", {}))
        self.alert_cfg = AlertConfig.from_dict(saved.get("alert_cfg", {}))

        self.current_icao: str = str(saved.get("current_icao", "UTAM") or "UTAM").upper()
        self.favorites: List[str] = list(saved.get("favorites") or ["UTAM", "UTAA", "UTAK", "UTAT", "UTAV", "UTAN", "UTAE", "OMDB", "LTFM"])
        self.recent_searches: List[str] = list(saved.get("recent_searches") or ["UTAM", "UTAA", "UTAK"])
        raw_seen = saved.get("seen_airports") or []
        self.seen_airports: List[str] = []
        for s_code in ([self.current_icao] + list(raw_seen)):
            up = str(s_code).strip().upper()
            if len(up) == 4 and up.isalnum() and up not in self.seen_airports:
                self.seen_airports.append(up)
        self.fav_runways: List[FavoriteRunway] = []
        for rw in (saved.get("fav_runways") or []):
            if isinstance(rw, dict) and "icao" in rw and "designator" in rw:
                try:
                    self.fav_runways.append(
                        FavoriteRunway(
                            id=str(rw.get("id") or f"{rw['icao']}_{rw['designator']}_{rw.get('heading_deg', 360)}"),
                            icao=str(rw["icao"]),
                            designator=str(rw["designator"]),
                            heading_deg=int(rw.get("heading_deg", 360)),
                            note=str(rw.get("note", "")),
                        )
                    )
                except Exception:
                    pass
        self.shift_logbook: List[str] = list(saved.get("shift_logbook") or [])
        self.show_coordinates: bool = bool(saved.get("show_coordinates", True))
        self.auto_refresh_sec: int = int(saved.get("auto_refresh_sec", 30) if saved.get("auto_refresh_sec", 30) in AUTO_REFRESH_OPTIONS else 30)
        self.seconds_until_refresh: int = self.auto_refresh_sec

        self.weather_cache: Dict[str, DecodedWeather] = {}
        self.history_cache: Dict[str, List[WindHistoryPoint]] = {}
        for k, pts in (saved.get("history_cache") or {}).items():
            if isinstance(pts, list):
                self.history_cache[k] = [WindHistoryPoint.from_dict(p) for p in pts if isinstance(p, dict)]

        self.notam_cache: Dict[str, List[NotamNotice]] = {}
        self.notifications: List[WeatherNotification] = []
        for nd in (saved.get("notifications") or []):
            if isinstance(nd, dict) and nd.get("icao"):
                try:
                    self.notifications.append(WeatherNotification.from_dict(nd))
                except Exception:
                    pass
        self.notifications = self.notifications[:40]
        self._prev_weather_snap: Dict[str, DecodedWeather] = {}

        self._request_seq: int = 0
        self._is_loading: bool = False
        self._status_msg: str = ""
        self._left_rwy_idx: int = int(saved.get("left_rwy_idx", 0) or 0)
        self._right_rwy_idx: int = int(saved.get("right_rwy_idx", 1) if saved.get("right_rwy_idx") is not None else 1)
        self._anim_phase: float = 0.0
        self._widgets_root: Optional[tk.Frame] = None
        self._outer_canvas: Optional[tk.Canvas] = None
        self._flow_bars: List[FlowFrame] = []
        self._win_icon_img: Optional[tk.PhotoImage] = None
        self._badge_img: Optional[tk.PhotoImage] = None

        self.title(f"{APP_TITLE} v{APP_VERSION}")
        self._apply_window_icon()
        sw = max(780, min(1360, self.winfo_screenwidth() - 32))
        sh = max(560, min(920, self.winfo_screenheight() - 48))
        self.geometry(f"{sw}x{sh}")
        self.minsize(500, 440)

        self._build_ui()
        self._refresh_display()
        self._tick_clock()
        self._tick_anim()
        self.after(250, lambda: self.trigger_refresh(force=True))

    def _apply_window_icon(self) -> None:
        try:
            ico_path = os.path.join(_THIS_DIR, "meteotablo_icon.ico")
            if os.path.isfile(ico_path):
                self.iconbitmap(default=ico_path)
        except Exception:
            pass
        try:
            img = load_app_photo("meteotablo_icon.png")
            if img is not None:
                self._win_icon_img = img
                self.iconphoto(True, img)
        except Exception:
            pass

    @staticmethod
    def _enum(enum_cls, val, default):
        try:
            return enum_cls(val)
        except Exception:
            return default

    @property
    def pal(self) -> ThemePalette:
        return PALETTES[self.theme_mode]

    @property
    def station(self) -> AirportStation:
        return AirportCatalog.find_or_default(self.current_icao)

    @property
    def current_weather(self) -> Optional[DecodedWeather]:
        return self.weather_cache.get(self.current_icao)

    def _save_state(self) -> None:
        try:
            self.storage.save({
                "language": self.lang.value,
                "theme_mode": self.theme_mode.value,
                "wind_unit": self.wind_unit.value,
                "pressure_unit": self.pressure_unit.value,
                "cloud_unit": self.cloud_unit.value,
                "visibility_unit": self.visibility_unit.value,
                "server_cfg": self.server_cfg.to_dict(),
                "alert_cfg": self.alert_cfg.to_dict(),
                "current_icao": self.current_icao,
                "favorites": self.favorites,
                "recent_searches": self.recent_searches,
                "seen_airports": self.seen_airports[:24],
                "left_rwy_idx": self._left_rwy_idx,
                "right_rwy_idx": self._right_rwy_idx,
                "fav_runways": [rw.__dict__ for rw in self.fav_runways],
                "shift_logbook": self.shift_logbook[:200],
                "show_coordinates": self.show_coordinates,
                "auto_refresh_sec": self.auto_refresh_sec,
                "history_cache": {k: [p.to_dict() for p in pts[-48:]] for k, pts in self.history_cache.items()},
                "notifications": [n.to_dict() for n in self.notifications[:40]],
                "dynamic_stations": AirportCatalog.export_dynamic_dicts(),
            })
        except Exception:
            pass

    def _toolbar_btn(
        self,
        parent: tk.Misc,
        text: str,
        cmd,
        active: bool = False,
        fg_override: Optional[str] = None,
        font_tuple=None,
        padx: int = 10,
        pady: int = 5,
    ) -> tk.Button:
        pal = self.pal
        bg = pal.button_active_bg if active else pal.button_bg
        bd_col = pal.border_strong if active else pal.border
        return tk.Button(
            parent,
            text=text,
            command=cmd,
            bg=bg,
            fg=fg_override or pal.text_primary,
            activebackground=pal.button_active_bg,
            activeforeground=pal.text_primary,
            highlightbackground=bd_col,
            highlightthickness=1,
            relief="flat",
            bd=0,
            padx=padx,
            pady=pady,
            cursor="hand2",
            font=font_tuple or (UI_FONT, 10, "bold"),
        )

    def _make_instrument_row(
        self,
        parent: tk.Misc,
        label: str,
        unit_text: str = "",
        highlighted: bool = True,
        clickable_cmd=None,
        label_w: int = 5,
        unit_w: int = 4,
        val_font_size: int = 16,
    ) -> tuple:
        pal = self.pal
        row = tk.Frame(parent, bg=pal.surface)
        lbl = tk.Label(
            row,
            text=label,
            bg=pal.surface,
            fg=pal.text_secondary,
            font=(UI_FONT, 12, "bold"),
            width=label_w,
            anchor="w",
        )
        lbl.pack(side="left")

        box = tk.Frame(
            row,
            bg=pal.field_bg if highlighted else pal.secondary_field_bg,
            highlightbackground=pal.border_strong if highlighted else pal.border,
            highlightthickness=1,
            padx=8,
            pady=5 if highlighted else 3,
        )
        box.pack(side="left", fill="x", expand=True)

        val_lbl = tk.Label(
            box,
            text="--",
            bg=box.cget("bg"),
            fg=pal.text_primary if highlighted else pal.text_secondary,
            font=(MONO_FONT, val_font_size, "bold"),
            anchor="center",
        )
        val_lbl.pack(fill="x")

        u_lbl = tk.Label(
            row,
            text=unit_text,
            bg=pal.surface,
            fg=pal.text_secondary,
            font=(UI_FONT, 11, "bold"),
            width=unit_w,
            anchor="w",
            padx=5,
        )
        u_lbl.pack(side="left")

        if clickable_cmd is not None:
            for w in (row, lbl, box, val_lbl, u_lbl):
                w.configure(cursor="hand2")
                w.bind("<Button-1>", lambda _e: clickable_cmd())

        return row, val_lbl, u_lbl

    def _build_ui(self) -> None:
        if self._widgets_root is not None:
            self._widgets_root.destroy()
        self._flow_bars = []

        pal = self.pal
        configure_ttk_style(self, pal)
        self.configure(bg=pal.outer_frame)

        # Outer dark aviation bezel frame matching Android MeteoTabloScreen
        bezel = tk.Frame(self, bg=pal.outer_frame, padx=4, pady=4)
        bezel.pack(fill="both", expand=True)
        self._widgets_root = bezel

        inner_shell = tk.Frame(bezel, bg=pal.bg, highlightbackground=pal.border_strong, highlightthickness=1)
        inner_shell.pack(fill="both", expand=True)

        outer_canvas = tk.Canvas(inner_shell, bg=pal.bg, highlightthickness=0)
        vbar = ttk.Scrollbar(inner_shell, orient="vertical", command=outer_canvas.yview)
        outer_canvas.configure(yscrollcommand=vbar.set)
        vbar.pack(side="right", fill="y")
        outer_canvas.pack(side="left", fill="both", expand=True)

        content = tk.Frame(outer_canvas, bg=pal.bg, padx=8, pady=5)
        win_id = outer_canvas.create_window((0, 0), window=content, anchor="nw")

        def _on_content_cfg(_e=None) -> None:
            outer_canvas.configure(scrollregion=outer_canvas.bbox("all"))

        def _on_canvas_cfg(e) -> None:
            outer_canvas.itemconfigure(win_id, width=e.width)
            self._apply_responsive_sizes(e.width, max(e.height, self.winfo_height()))

        content.bind("<Configure>", _on_content_cfg)
        outer_canvas.bind("<Configure>", _on_canvas_cfg)
        self._outer_canvas = outer_canvas
        self.bind_all("<MouseWheel>", self._on_mousewheel)

        # ── ROW 1: Compact Single-Line Cockpit Header + Consolidated "Sections" Hub ─
        r1_wrap = tk.Frame(content, bg=pal.surface, highlightbackground=pal.border, highlightthickness=1, padx=6, pady=3)
        r1_wrap.pack(fill="x", pady=(0, 3))
        r1 = FlowFrame(r1_wrap, bg=pal.surface, hgap=4, vgap=2)
        r1.pack(fill="x")
        self._flow_bars.append(r1)

        self._badge_img = load_app_photo("meteotablo_badge.png")
        if self._badge_img is not None:
            r1.add_item(tk.Label(r1, image=self._badge_img, bg=pal.surface, padx=0, pady=0))
        r1.add_item(tk.Label(r1, text=APP_TITLE, bg=pal.surface, fg=pal.text_primary, font=(UI_FONT, 13, "bold")))

        self.station_menu_btn = tk.Menubutton(
            r1,
            text=f"{self.current_icao} ▾",
            bg=pal.secondary_field_bg,
            fg=pal.accent_cyan,
            activebackground=pal.button_active_bg,
            activeforeground=pal.text_primary,
            highlightbackground=pal.border_strong,
            highlightthickness=1,
            relief="flat",
            padx=7,
            pady=2,
            cursor="hand2",
            font=(MONO_FONT, 10, "bold"),
        )
        r1.add_item(self.station_menu_btn)

        self.seen_airports_btn = tk.Menubutton(
            r1,
            text=pick(
                self.lang,
                f"◷ Просм. ({len(self.seen_airports)}) ▾",
                f"◷ Seen ({len(self.seen_airports)}) ▾",
                f"◷ Görlen ({len(self.seen_airports)}) ▾",
            ),
            bg=pal.button_bg,
            fg=pal.text_primary,
            activebackground=pal.button_active_bg,
            activeforeground=pal.text_primary,
            highlightbackground=pal.border_strong,
            highlightthickness=1,
            relief="flat",
            padx=7,
            pady=2,
            cursor="hand2",
            font=(UI_FONT, 9, "bold"),
        )
        r1.add_item(self.seen_airports_btn)
        self._rebuild_seen_airports_menus()

        self.refresh_btn = self._toolbar_btn(
            r1,
            "↻ " + pick(self.lang, "Обн.", "Refr.", "Täz."),
            lambda: self.trigger_refresh(force=True),
            active=True,
            fg_override=pal.metar_amber,
            font_tuple=(UI_FONT, 9, "bold"),
            padx=7,
            pady=2,
        )
        r1.add_item(self.refresh_btn)

        # Custom palette-matched Auto-Refresh selector (no glaring white ttk Combobox!)
        self.auto_btn = tk.Menubutton(
            r1,
            text=self._auto_label(self.auto_refresh_sec) + " ▾",
            bg=pal.button_bg,
            fg=pal.text_primary,
            activebackground=pal.button_active_bg,
            activeforeground=pal.text_primary,
            highlightbackground=pal.border,
            highlightthickness=1,
            relief="flat",
            padx=7,
            pady=2,
            cursor="hand2",
            font=(UI_FONT, 9, "bold"),
        )
        auto_menu = tk.Menu(
            self.auto_btn,
            tearoff=0,
            bg=pal.field_bg,
            fg=pal.text_primary,
            activebackground=pal.button_active_bg,
            activeforeground=pal.text_primary,
            font=(UI_FONT, 9, "bold"),
        )
        for sec_opt in AUTO_REFRESH_OPTIONS:
            auto_menu.add_command(
                label=self._auto_label(sec_opt),
                command=lambda s=sec_opt: self._select_auto(s),
            )
        self.auto_btn.configure(menu=auto_menu)
        r1.add_item(self.auto_btn)

        self.countdown_lbl = tk.Label(
            r1,
            text="",
            bg=pal.secondary_field_bg,
            fg=pal.positive_green,
            highlightbackground=pal.border_strong,
            highlightthickness=1,
            font=(MONO_FONT, 9, "bold"),
            padx=6,
            pady=2,
        )
        r1.add_item(self.countdown_lbl)

        for label, cmd, active in [
            (self.wind_unit.label(self.lang), self._cycle_wind, self.wind_unit != WindSpeedUnit.KT),
            (self.pressure_unit.label(self.lang), self._cycle_pressure, self.pressure_unit != PressureUnit.HPA),
            (pick(self.lang, "Обл:", "Cld:", "Bul:") + self.cloud_unit.value, self._cycle_cloud_unit, self.cloud_unit != CloudAltitudeUnit.METERS),
            (pick(self.lang, "Вид:", "Vis:", "Gör:") + (pick(self.lang, "м", "m", "m") if self.visibility_unit == VisibilityUnit.METERS else "SM"), self._cycle_vis_unit, self.visibility_unit != VisibilityUnit.METERS),
            (self.theme_mode.label(self.lang), self._cycle_theme, False),
            (self.lang.value, self._cycle_lang, False),
        ]:
            r1.add_item(self._toolbar_btn(r1, label, cmd, active=active, font_tuple=(UI_FONT, 9, "bold"), padx=6, pady=2))

        # Consolidated "All Sections / Tools" button + fast Settings & Author buttons
        r1.add_item(
            self._toolbar_btn(
                r1,
                "☰ " + pick(self.lang, "Разделы", "Tools", "Bölümler"),
                self._open_tools_hub,
                active=True,
                fg_override=pal.accent_cyan,
                font_tuple=(UI_FONT, 9, "bold"),
                padx=8,
                pady=2,
            )
        )
        r1.add_item(self._toolbar_btn(r1, "⚙", self._open_settings, font_tuple=(UI_FONT, 10, "bold"), padx=6, pady=1))
        r1.add_item(self._toolbar_btn(r1, "ℹ", self._open_about, fg_override=pal.metar_amber, font_tuple=(UI_FONT, 10, "bold"), padx=6, pady=1))

        # ── ROW 2: Slim Quick Bar (ICAO Search + Favs + Table/Decoder/Codes/Dual/NOTAM/Alerts) ─
        r2_wrap = tk.Frame(content, bg=pal.surface, highlightbackground=pal.border, highlightthickness=1, padx=6, pady=3)
        r2_wrap.pack(fill="x", pady=(0, 3))
        r2 = FlowFrame(r2_wrap, bg=pal.surface, hgap=4, vgap=2)
        r2.pack(fill="x")
        self._flow_bars.append(r2)

        r2.add_item(tk.Label(r2, text="ICAO:", bg=pal.surface, fg=pal.text_secondary, font=(UI_FONT, 9, "bold")))
        self.search_var = tk.StringVar()
        self.search_entry = tk.Entry(
            r2,
            textvariable=self.search_var,
            width=6,
            bg=pal.field_bg,
            fg=pal.text_primary,
            font=(MONO_FONT, 11, "bold"),
            insertbackground=pal.text_primary,
            highlightbackground=pal.border_strong,
            highlightthickness=1,
            relief="flat",
        )
        self.search_entry.bind("<Return>", lambda _e: self._submit_search())
        r2.add_item(self.search_entry)

        r2.add_item(self._toolbar_btn(r2, pick(self.lang, "Откр.", "Load", "Aç"), self._submit_search, active=True, font_tuple=(UI_FONT, 9, "bold"), padx=7, pady=2))

        quick_pool = list(dict.fromkeys([self.current_icao] + self.favorites[:4] + [c for c in self.recent_searches if c not in self.favorites][:1]))[:4]
        for code in quick_pool:
            is_cur = code == self.current_icao
            r2.add_item(
                self._toolbar_btn(
                    r2,
                    code,
                    lambda c=code: self.switch_station(c),
                    active=is_cur,
                    fg_override=pal.accent_cyan if is_cur else pal.text_primary,
                    font_tuple=(MONO_FONT, 9, "bold"),
                    padx=6,
                    pady=2,
                )
            )

        # Direct quick-dispatch buttons matching Android (Table, Decoder, Codes, Dual RWY, NOTAM, Alerts)
        r2.add_item(
            self._toolbar_btn(
                r2,
                "☰ " + pick(self.lang, "Таблица", "Table", "Tablisa"),
                self._open_table,
                active=True,
                fg_override=pal.accent_cyan,
                font_tuple=(UI_FONT, 9, "bold"),
                padx=7,
                pady=2,
            )
        )
        r2.add_item(
            self._toolbar_btn(
                r2,
                "◈ " + pick(self.lang, "Декодер", "Decoder", "Dekoder"),
                self._open_decoder,
                fg_override=pal.metar_amber,
                font_tuple=(UI_FONT, 9, "bold"),
                padx=7,
                pady=2,
            )
        )
        r2.add_item(
            self._toolbar_btn(
                r2,
                "▤ " + pick(self.lang, "Коды", "Codes", "Kodlar"),
                self._open_abbreviations,
                font_tuple=(UI_FONT, 9, "bold"),
                padx=7,
                pady=2,
            )
        )
        r2.add_item(
            self._toolbar_btn(
                r2,
                "⊕ " + pick(self.lang, "Бок. ветер", "Crosswind", "Gapdal şemal"),
                lambda: self._open_crosswind_breakdown(self._left_rwy_idx),
                active=True,
                fg_override=pal.metar_amber,
                font_tuple=(UI_FONT, 9, "bold"),
                padx=7,
                pady=2,
            )
        )
        self.notam_nav_btn = self._toolbar_btn(r2, "⚑ NOTAM", self._open_notams, font_tuple=(UI_FONT, 9, "bold"), padx=7, pady=2)
        r2.add_item(self.notam_nav_btn)
        self.notif_nav_btn = self._toolbar_btn(
            r2,
            "⚠ (0)",
            lambda: self._open_notifications(0),
            font_tuple=(UI_FONT, 9, "bold"),
            padx=7,
            pady=2,
        )
        r2.add_item(self.notif_nav_btn)

        # ── ROW 3: Compact Always-Visible Notification Ticker Strip ───────────
        self.notif_bar = tk.Frame(content, bg=pal.field_bg, highlightbackground=pal.border, highlightthickness=1, cursor="hand2")
        self.notif_bar.pack(fill="x", pady=(0, 3))
        self.notif_stripe = tk.Frame(self.notif_bar, bg=pal.accent_cyan, width=5)
        self.notif_stripe.pack(side="left", fill="y")
        self.notif_bar_lbl = tk.Label(
            self.notif_bar,
            text="",
            bg=pal.field_bg,
            fg=pal.text_secondary,
            font=(UI_FONT, 9, "bold"),
            anchor="w",
            padx=8,
            pady=2,
            cursor="hand2",
        )
        self.notif_bar_lbl.pack(side="left", fill="x", expand=True)
        self.notif_cfg_btn = tk.Button(
            self.notif_bar,
            text="⚙",
            command=lambda: self._open_notifications(1),
            bg=pal.button_bg,
            fg=pal.text_secondary,
            relief="flat",
            padx=6,
            pady=0,
            cursor="hand2",
            font=(UI_FONT, 9, "bold"),
        )
        self.notif_cfg_btn.pack(side="right", padx=(2, 4), pady=1)
        self.notif_ack_btn = tk.Button(
            self.notif_bar,
            text="✓",
            command=self._mark_notifications_read,
            bg=pal.button_bg,
            fg=pal.positive_green,
            relief="flat",
            padx=6,
            pady=0,
            cursor="hand2",
            font=(UI_FONT, 9, "bold"),
        )
        self.notif_ack_btn.pack(side="right", padx=2, pady=1)
        for nw in (self.notif_bar, self.notif_stripe, self.notif_bar_lbl):
            nw.bind("<Button-1>", lambda _e: self._open_notifications(0))

        # ── ROW 4: Board Station Header Strip (matching BoardStationHeaderStrip) ─
        hdr_strip = tk.Frame(content, bg=pal.field_bg, highlightbackground=pal.border_strong, highlightthickness=1)
        hdr_strip.pack(fill="x", pady=(0, 4))
        tk.Frame(hdr_strip, bg=pal.accent_cyan, width=5).pack(side="left", fill="y")
        hdr_inner = tk.Frame(hdr_strip, bg=pal.field_bg, padx=10, pady=3)
        hdr_inner.pack(side="left", fill="both", expand=True)
        self.station_strip_left = tk.Label(hdr_inner, text="", bg=pal.field_bg, fg=pal.text_primary, font=(UI_FONT, 13, "bold"), anchor="w")
        self.station_strip_left.pack(side="left")
        self.coords_btn = tk.Button(
            hdr_inner,
            text="",
            command=self._toggle_coords,
            bg=pal.secondary_field_bg,
            fg=pal.text_secondary,
            highlightbackground=pal.border,
            highlightthickness=1,
            relief="flat",
            padx=7,
            pady=1,
            cursor="hand2",
            font=(MONO_FONT, 9, "bold"),
        )
        self.coords_btn.pack(side="left", padx=(10, 0))
        self.cat_badge = tk.Label(hdr_inner, text="VFR", bg=pal.positive_green, fg="#FFFFFF", font=(UI_FONT, 10, "bold"), padx=10, pady=2)
        self.cat_badge.pack(side="right", padx=(8, 0))
        self.station_strip_right = tk.Label(hdr_inner, text="", bg=pal.field_bg, fg=pal.metar_amber, font=(MONO_FONT, 11, "bold"), anchor="e")
        self.station_strip_right.pack(side="right")

        # ── ROW 5: MAIN 3-COLUMN COCKPIT BOARD (tuned to fit on 1 desktop screen!) ─
        board = tk.Frame(content, bg=pal.bg)
        board.pack(fill="x", pady=(0, 5))
        board.columnconfigure(0, weight=12, uniform="col")
        board.columnconfigure(1, weight=10, uniform="col")
        board.columnconfigure(2, weight=12, uniform="col")

        # LEFT RUNWAY PANEL
        left_card = tk.Frame(board, bg=pal.surface, highlightbackground=pal.border_strong, highlightthickness=1, padx=8, pady=5)
        left_card.grid(row=0, column=0, sticky="nsew", padx=(0, 5))

        left_hdr_wrap = tk.Frame(left_card, bg=pal.surface)
        left_hdr_wrap.pack(fill="x", pady=(0, 4))
        self.left_rwy_title = tk.Menubutton(
            left_hdr_wrap,
            text="UTAM 35L/17R ▾",
            bg=pal.button_active_bg,
            fg=pal.text_primary,
            activebackground=pal.button_bg,
            activeforeground=pal.text_primary,
            highlightbackground=pal.accent_cyan,
            highlightthickness=1,
            relief="flat",
            font=(UI_FONT, 12, "bold"),
            padx=12,
            pady=2,
            cursor="hand2",
        )
        self.left_rwy_title.pack()
        self.left_xw_warn = tk.Label(
            left_hdr_wrap,
            text="",
            bg=pal.secondary_field_bg,
            fg=pal.negative_red,
            font=(UI_FONT, 9, "bold"),
            highlightbackground=pal.negative_red,
            highlightthickness=1,
            padx=6,
            pady=2,
        )
        self._rebuild_runway_menu(self.left_rwy_title, 0)

        self.left_dial_box = tk.Frame(left_card, bg=pal.surface, highlightbackground=pal.border, highlightthickness=1)
        self.left_dial_box.pack(fill="both", expand=True)
        self.left_canvas = tk.Canvas(self.left_dial_box, bg=pal.surface, height=265, highlightthickness=0, cursor="hand2")
        self.left_canvas.pack(fill="both", expand=True)
        self.left_canvas.bind("<Configure>", lambda _e: self._draw_wind_rose(self.left_canvas, 0))
        self.left_canvas.bind("<Button-1>", lambda e: self._on_rose_click(self.left_canvas, 0, e))

        left_bot = tk.Frame(left_card, bg=pal.surface)
        left_bot.pack(fill="x", pady=(5, 0))
        left_rvr_row, self.left_rvr_val, self.left_rvr_unit = self._make_instrument_row(
            left_bot, "RVR", pick(self.lang, "м", "m", "m"), highlighted=True, clickable_cmd=self._cycle_vis_unit, val_font_size=14
        )
        left_rvr_row.pack(fill="x", pady=(0, 3))
        left_qfe_row, self.left_qfe_val, self.left_qfe_unit = self._make_instrument_row(
            left_bot, "QFE", self.pressure_unit.label(self.lang), highlighted=True, clickable_cmd=self._cycle_pressure, val_font_size=14
        )
        left_qfe_row.pack(fill="x", pady=(0, 2))
        self.left_qfe_sec = tk.Label(left_bot, text="--", bg=pal.secondary_field_bg, fg=pal.text_secondary, font=(MONO_FONT, 10, "bold"), pady=2)
        self.left_qfe_sec.pack(fill="x", pady=(0, 3))
        self.left_stats = tk.Label(left_bot, text="", bg=pal.secondary_field_bg, fg=pal.text_primary, font=(MONO_FONT, 10, "bold"), pady=3, justify="center", cursor="hand2")
        self.left_stats.pack(fill="x")
        self.left_stats.bind("<Button-1>", lambda _e: self._open_crosswind_breakdown(self._left_rwy_idx))

        # CENTER WEATHER PANEL
        center_card = tk.Frame(board, bg=pal.surface, highlightbackground=pal.border_strong, highlightthickness=1, padx=8, pady=5)
        center_card.grid(row=0, column=1, sticky="nsew", padx=2)

        clock_box = tk.Frame(center_card, bg=pal.field_bg, highlightbackground=pal.border_strong, highlightthickness=1)
        clock_box.pack(fill="x", pady=(0, 4))
        tk.Frame(clock_box, bg=pal.accent_cyan, height=2).pack(fill="x")
        clock_inner = tk.Frame(clock_box, bg=pal.field_bg, pady=2, padx=6)
        clock_inner.pack(fill="x")
        tk.Label(clock_inner, text="UTC · " + pick(self.lang, "Время", "Time", "Wagt"), bg=pal.field_bg, fg=pal.metar_amber, font=(UI_FONT, 9, "bold")).pack()
        self.clock_lbl = tk.Label(clock_inner, text="00:00:00", bg=pal.field_bg, fg=pal.accent_cyan, font=(MONO_FONT, 22, "bold"))
        self.clock_lbl.pack(fill="x")
        self.date_lbl = tk.Label(clock_inner, text="", bg=pal.field_bg, fg=pal.text_muted, font=(UI_FONT, 9, "bold"))
        self.date_lbl.pack()

        qnh_row, self.qnh_primary_lbl, self.qnh_unit_lbl = self._make_instrument_row(
            center_card, "QNH", self.pressure_unit.label(self.lang), highlighted=True, clickable_cmd=self._cycle_pressure, label_w=5, unit_w=4, val_font_size=15
        )
        qnh_row.pack(fill="x")
        self.qnh_sec_lbl = tk.Label(center_card, text="--", bg=pal.secondary_field_bg, fg=pal.text_secondary, font=(MONO_FONT, 10, "bold"), pady=1)
        self.qnh_sec_lbl.pack(fill="x", pady=(2, 4))

        td_row = tk.Frame(center_card, bg=pal.surface)
        td_row.pack(fill="x", pady=(0, 4))
        td_row.columnconfigure(0, weight=1)
        td_row.columnconfigure(1, weight=1)

        t_box = tk.Frame(td_row, bg=pal.field_bg, highlightbackground=pal.border_strong, highlightthickness=1)
        t_box.grid(row=0, column=0, sticky="nsew", padx=(0, 3))
        tk.Frame(t_box, bg=pal.metar_amber, height=2).pack(fill="x")
        tk.Label(t_box, text="T (°C)", bg=pal.field_bg, fg=pal.metar_amber, font=(UI_FONT, 9, "bold")).pack(pady=(1, 0))
        self.temp_lbl = tk.Label(t_box, text="--", bg=pal.field_bg, fg=pal.text_primary, font=(MONO_FONT, 14, "bold"))
        self.temp_lbl.pack(pady=(0, 2))

        dp_box = tk.Frame(td_row, bg=pal.field_bg, highlightbackground=pal.border_strong, highlightthickness=1)
        dp_box.grid(row=0, column=1, sticky="nsew", padx=(3, 0))
        tk.Frame(dp_box, bg=pal.accent_cyan, height=2).pack(fill="x")
        tk.Label(dp_box, text="DP (°C)", bg=pal.field_bg, fg=pal.accent_cyan, font=(UI_FONT, 9, "bold")).pack(pady=(1, 0))
        self.dew_lbl = tk.Label(dp_box, text="--", bg=pal.field_bg, fg=pal.text_primary, font=(MONO_FONT, 14, "bold"))
        self.dew_lbl.pack(pady=(0, 2))

        tk.Label(center_card, text=pick(self.lang, "Явления погоды", "Weather", "Hadysalar"), bg=pal.surface, fg=pal.text_secondary, font=(UI_FONT, 10, "bold"), anchor="w").pack(fill="x")
        self.wx_lbl = tk.Label(center_card, text="--", bg=pal.field_bg, fg=pal.text_primary, font=(UI_FONT, 11, "bold"), highlightbackground=pal.border_strong, highlightthickness=1, anchor="w", justify="left", padx=7, pady=3, cursor="hand2")
        self.wx_lbl.pack(fill="x", pady=(1, 4))
        self.wx_lbl.bind("<Button-1>", lambda _e: self._open_decoder())

        mor_row, self.mor_val_lbl, self.mor_unit_lbl = self._make_instrument_row(
            center_card, "MOR", pick(self.lang, "м", "m", "m"), highlighted=True, clickable_cmd=self._cycle_vis_unit, label_w=5, unit_w=4, val_font_size=14
        )
        mor_row.pack(fill="x", pady=(0, 3))
        ceil_row, self.ceil_val_lbl, self.ceil_unit_lbl = self._make_instrument_row(
            center_card, pick(self.lang, "ВНГО", "Ceil", "Araç"), self.cloud_unit.value, highlighted=True, clickable_cmd=self._cycle_cloud_unit, label_w=5, unit_w=4, val_font_size=14
        )
        ceil_row.pack(fill="x", pady=(0, 4))

        tk.Label(center_card, text=pick(self.lang, "Слои облачности", "Cloud Layers", "Bulut gatlaklary"), bg=pal.surface, fg=pal.text_secondary, font=(UI_FONT, 10, "bold"), anchor="w").pack(fill="x")
        self.clouds_box_lbl = tk.Label(
            center_card,
            text="--",
            bg=pal.field_bg,
            fg=pal.text_primary,
            font=(MONO_FONT, 12, "bold"),
            highlightbackground=pal.border_strong,
            highlightthickness=1,
            pady=4,
            padx=6,
            cursor="hand2",
        )
        self.clouds_box_lbl.pack(fill="x", pady=(1, 4))
        self.clouds_box_lbl.bind("<Button-1>", lambda _e: self._cycle_cloud_unit())

        self.da_snow_lbl = tk.Label(
            center_card,
            text="DA -- | RWY --",
            bg=pal.secondary_field_bg,
            fg=pal.text_secondary,
            font=(MONO_FONT, 10, "bold"),
            highlightbackground=pal.border,
            highlightthickness=1,
            pady=3,
            padx=5,
        )
        self.da_snow_lbl.pack(fill="x", pady=(0, 4))

        sun_row = tk.Frame(center_card, bg=pal.surface)
        sun_row.pack(fill="x")
        sun_row.columnconfigure(0, weight=1)
        sun_row.columnconfigure(1, weight=1)

        sr_col = tk.Frame(sun_row, bg=pal.surface)
        sr_col.grid(row=0, column=0, sticky="nsew", padx=(0, 3))
        tk.Label(sr_col, text="☀ " + pick(self.lang, "Восход", "Sunrise", "Doguş"), bg=pal.surface, fg=pal.metar_amber, font=(UI_FONT, 9, "bold")).pack()
        self.sunrise_lbl = tk.Label(sr_col, text="--:--", bg=pal.field_bg, fg=pal.text_primary, font=(MONO_FONT, 12, "bold"), highlightbackground=pal.border_strong, highlightthickness=1, pady=3)
        self.sunrise_lbl.pack(fill="x", pady=(1, 0))

        ss_col = tk.Frame(sun_row, bg=pal.surface)
        ss_col.grid(row=0, column=1, sticky="nsew", padx=(3, 0))
        tk.Label(ss_col, text="☾ " + pick(self.lang, "Заход", "Sunset", "Ýaşyş"), bg=pal.surface, fg=pal.accent_cyan, font=(UI_FONT, 9, "bold")).pack()
        self.sunset_lbl = tk.Label(ss_col, text="--:--", bg=pal.field_bg, fg=pal.text_primary, font=(MONO_FONT, 12, "bold"), highlightbackground=pal.border_strong, highlightthickness=1, pady=3)
        self.sunset_lbl.pack(fill="x", pady=(1, 0))

        self.daylight_lbl = tk.Label(center_card, text="", bg=pal.surface, fg=pal.text_secondary, font=(UI_FONT, 9, "bold"), pady=2)
        self.daylight_lbl.pack(fill="x")

        # RIGHT RUNWAY PANEL
        right_card = tk.Frame(board, bg=pal.surface, highlightbackground=pal.border_strong, highlightthickness=1, padx=8, pady=5)
        right_card.grid(row=0, column=2, sticky="nsew", padx=(5, 0))

        right_hdr_wrap = tk.Frame(right_card, bg=pal.surface)
        right_hdr_wrap.pack(fill="x", pady=(0, 4))
        self.right_rwy_title = tk.Menubutton(
            right_hdr_wrap,
            text="UTAM 35R/17L ▾",
            bg=pal.button_active_bg,
            fg=pal.text_primary,
            activebackground=pal.button_bg,
            activeforeground=pal.text_primary,
            highlightbackground=pal.accent_cyan,
            highlightthickness=1,
            relief="flat",
            font=(UI_FONT, 12, "bold"),
            padx=12,
            pady=2,
            cursor="hand2",
        )
        self.right_rwy_title.pack()
        self.right_xw_warn = tk.Label(
            right_hdr_wrap,
            text="",
            bg=pal.secondary_field_bg,
            fg=pal.negative_red,
            font=(UI_FONT, 9, "bold"),
            highlightbackground=pal.negative_red,
            highlightthickness=1,
            padx=6,
            pady=2,
        )
        self._rebuild_runway_menu(self.right_rwy_title, 1)

        self.right_dial_box = tk.Frame(right_card, bg=pal.surface, highlightbackground=pal.border, highlightthickness=1)
        self.right_dial_box.pack(fill="both", expand=True)
        self.right_canvas = tk.Canvas(self.right_dial_box, bg=pal.surface, height=265, highlightthickness=0, cursor="hand2")
        self.right_canvas.pack(fill="both", expand=True)
        self.right_canvas.bind("<Configure>", lambda _e: self._draw_wind_rose(self.right_canvas, 1))
        self.right_canvas.bind("<Button-1>", lambda e: self._on_rose_click(self.right_canvas, 1, e))

        right_bot = tk.Frame(right_card, bg=pal.surface)
        right_bot.pack(fill="x", pady=(5, 0))
        right_rvr_row, self.right_rvr_val, self.right_rvr_unit = self._make_instrument_row(
            right_bot, "RVR", pick(self.lang, "м", "m", "m"), highlighted=True, clickable_cmd=self._cycle_vis_unit, val_font_size=14
        )
        right_rvr_row.pack(fill="x", pady=(0, 3))
        right_qfe_row, self.right_qfe_val, self.right_qfe_unit = self._make_instrument_row(
            right_bot, "QFE", self.pressure_unit.label(self.lang), highlighted=True, clickable_cmd=self._cycle_pressure, val_font_size=14
        )
        right_qfe_row.pack(fill="x", pady=(0, 2))
        self.right_qfe_sec = tk.Label(right_bot, text="--", bg=pal.secondary_field_bg, fg=pal.text_secondary, font=(MONO_FONT, 10, "bold"), pady=2)
        self.right_qfe_sec.pack(fill="x", pady=(0, 3))
        self.right_stats = tk.Label(right_bot, text="", bg=pal.secondary_field_bg, fg=pal.text_primary, font=(MONO_FONT, 10, "bold"), pady=3, justify="center", cursor="hand2")
        self.right_stats.pack(fill="x")
        self.right_stats.bind("<Button-1>", lambda _e: self._open_crosswind_breakdown(self._right_rwy_idx))

        # ── ROW 6: FULL-WIDTH TAF & METAR FOOTER CARDS (always visible on screen!) ─
        taf_card = tk.Frame(content, bg=pal.field_bg, highlightbackground=pal.border_strong, highlightthickness=1)
        taf_card.pack(fill="x", pady=(0, 4))
        tk.Frame(taf_card, bg=pal.accent_cyan, width=5).pack(side="left", fill="y")
        taf_body = tk.Frame(taf_card, bg=pal.field_bg, padx=10, pady=4)
        taf_body.pack(side="left", fill="both", expand=True)
        taf_top = tk.Frame(taf_body, bg=pal.field_bg)
        taf_top.pack(fill="x", pady=(0, 2))
        tk.Label(taf_top, text="TAF", bg=pal.secondary_field_bg, fg=pal.accent_cyan, font=(UI_FONT, 10, "bold"), highlightbackground=pal.accent_cyan, highlightthickness=1, padx=8, pady=1).pack(side="left")
        self.taf_meta_lbl = tk.Label(taf_top, text="", bg=pal.field_bg, fg=pal.text_secondary, font=(MONO_FONT, 9, "bold"))
        self.taf_meta_lbl.pack(side="right")
        self.taf_lbl = tk.Label(taf_body, text="TAF --", bg=pal.field_bg, fg=pal.text_primary, font=(MONO_FONT, 11, "bold"), justify="left", anchor="w", wraplength=740)
        self.taf_lbl.pack(fill="x")

        metar_card = tk.Frame(content, bg=pal.field_bg, highlightbackground=pal.border_strong, highlightthickness=1, cursor="hand2")
        metar_card.pack(fill="x")
        tk.Frame(metar_card, bg=pal.metar_amber, width=5).pack(side="left", fill="y")
        metar_body = tk.Frame(metar_card, bg=pal.field_bg, padx=10, pady=4)
        metar_body.pack(side="left", fill="both", expand=True)
        metar_top = tk.Frame(metar_body, bg=pal.field_bg)
        metar_top.pack(fill="x", pady=(0, 2))
        tk.Label(metar_top, text="METAR", bg=pal.secondary_field_bg, fg=pal.metar_amber, font=(UI_FONT, 10, "bold"), highlightbackground=pal.metar_amber, highlightthickness=1, padx=8, pady=1).pack(side="left")
        self.metar_meta_lbl = tk.Label(metar_top, text="", bg=pal.field_bg, fg=pal.text_secondary, font=(MONO_FONT, 9, "bold"))
        self.metar_meta_lbl.pack(side="right")
        self.metar_lbl = tk.Label(metar_body, text="METAR --", bg=pal.field_bg, fg=pal.text_primary, font=(MONO_FONT, 11, "bold"), justify="left", anchor="w", wraplength=740, cursor="hand2")
        self.metar_lbl.pack(fill="x")
        for w in (metar_card, metar_body, metar_top, self.metar_lbl, self.metar_meta_lbl):
            w.bind("<Button-1>", lambda _e: self._open_table())

    def _on_mousewheel(self, event) -> None:
        cv = self._outer_canvas
        if cv is None or not cv.winfo_exists():
            return
        try:
            top = event.widget.winfo_toplevel()
            if top is not self:
                return
        except Exception:
            return
        delta = getattr(event, "delta", 0)
        if delta == 0:
            return
        step = (-1 if delta > 0 else 1) if abs(delta) < 120 else int(-delta / 120)
        cv.yview_scroll(step, "units")

    def _apply_responsive_sizes(self, viewport_w: int, viewport_h: int = 760) -> None:
        wrap_raw = max(260, viewport_w - 50)
        self.taf_lbl.config(wraplength=wrap_raw)
        self.metar_lbl.config(wraplength=wrap_raw)

        col_w = max(175, (viewport_w - 56) // 3)
        self.left_rwy_title.config(wraplength=col_w)
        self.right_rwy_title.config(wraplength=col_w)
        self.left_stats.config(wraplength=col_w - 8)
        self.right_stats.config(wraplength=col_w - 8)
        self.wx_lbl.config(wraplength=max(140, col_w - 24))
        self.clouds_box_lbl.config(wraplength=max(140, col_w - 20))
        self.da_snow_lbl.config(wraplength=max(140, col_w - 20))
        self.daylight_lbl.config(wraplength=max(140, col_w - 14))

        vh = max(viewport_h, self.winfo_height(), 560)
        clk_pt = 19 if vh < 700 else (22 if vh < 840 else 26)
        self.clock_lbl.config(font=(MONO_FONT, clk_pt, "bold"))
        # Scale wind rose dial height from available vertical height so TAF/METAR fit on one screen!
        rose_h_by_h = max(195, min(355, vh - 425))
        rose_h_by_w = 240 if viewport_w < 820 else (300 if viewport_w < 1120 else 355)
        rose_h = min(rose_h_by_h, rose_h_by_w)
        self.left_canvas.config(height=rose_h)
        self.right_canvas.config(height=rose_h)

    def _auto_label(self, sec: int) -> str:
        if sec <= 0:
            return pick(self.lang, "Вручную", "Manual", "El bilen")
        if sec < 60:
            return f"{sec} сек" if self.lang == AppLanguage.RU else f"{sec}s"
        return f"{sec // 60} мин" if self.lang == AppLanguage.RU else f"{sec // 60}m"

    def _select_auto(self, sec: int) -> None:
        self.auto_refresh_sec = sec
        self.seconds_until_refresh = sec
        self.auto_btn.config(text=self._auto_label(sec) + " ▾")
        self._save_state()

    def _tick_clock(self) -> None:
        now = datetime.now(timezone.utc)
        self.clock_lbl.config(text=now.strftime("%H:%M:%S"))
        self.date_lbl.config(text=now.strftime("%d %b %Y UTC"))

        if self.auto_refresh_sec > 0:
            if not self._is_loading:
                self.seconds_until_refresh -= 1
                if self.seconds_until_refresh <= 0:
                    self.seconds_until_refresh = self.auto_refresh_sec
                    self.trigger_refresh(force=False)
            self.countdown_lbl.config(text=f"{max(0, self.seconds_until_refresh)}s")
        else:
            self.countdown_lbl.config(text="MAN")

        self.after(1000, self._tick_clock)

    def _cycle_wind(self) -> None:
        self.wind_unit = self.wind_unit.next()
        self._save_state()
        self._build_ui()
        self._refresh_display()

    def _cycle_pressure(self) -> None:
        self.pressure_unit = self.pressure_unit.next()
        self._save_state()
        self._build_ui()
        self._refresh_display()

    def _cycle_cloud_unit(self) -> None:
        self.cloud_unit = self.cloud_unit.next()
        self._save_state()
        self._build_ui()
        self._refresh_display()

    def _cycle_vis_unit(self) -> None:
        self.visibility_unit = self.visibility_unit.next()
        self._save_state()
        self._build_ui()
        self._refresh_display()

    def _cycle_theme(self) -> None:
        self.theme_mode = self.theme_mode.next()
        self._save_state()
        self._build_ui()
        self._refresh_display()

    def _cycle_lang(self) -> None:
        self.lang = self.lang.next()
        self._save_state()
        self._build_ui()
        self._refresh_display()

    def _toggle_coords(self) -> None:
        self.show_coordinates = not self.show_coordinates
        self._save_state()
        self._refresh_display()

    def _get_runway_pool(self) -> List[tuple]:
        st = self.station
        pool = []
        seen = set()
        for pair in st.runways:
            t1 = (pair.primary_designator, pair.primary_heading_deg, pair.reciprocal_designator, pair.reciprocal_heading_deg)
            t2 = (pair.reciprocal_designator, pair.reciprocal_heading_deg, pair.primary_designator, pair.primary_heading_deg)
            for t in (t1, t2):
                k = (t[0], t[1])
                if k not in seen:
                    seen.add(k)
                    pool.append(t)
        for fav in self.fav_runways:
            if fav.icao == st.icao:
                rec = ((fav.heading_deg + 179) % 360) + 1
                rec_d = f"{round(rec / 10.0) or 36:02d}"
                for t in (
                    (fav.designator, fav.heading_deg, rec_d, rec),
                    (rec_d, rec, fav.designator, fav.heading_deg),
                ):
                    k = (t[0], t[1])
                    if k not in seen:
                        seen.add(k)
                        pool.append(t)
        if not pool:
            pool = [("36", 360, "18", 180), ("18", 180, "36", 360)]
        return pool

    def _rebuild_runway_menu(self, btn: tk.Menubutton, slot: int) -> None:
        pal = self.pal
        menu = tk.Menu(
            btn,
            tearoff=0,
            bg=pal.field_bg,
            fg=pal.text_primary,
            activebackground=pal.button_active_bg,
            activeforeground=pal.text_primary,
            font=(MONO_FONT, 10, "bold"),
        )
        pool = self._get_runway_pool()
        st = self.station
        cur_idx = (self._left_rwy_idx if slot == 0 else self._right_rwy_idx) % len(pool)
        for idx, (d1, h1, d2, h2) in enumerate(pool):
            mark = "✓ " if idx == cur_idx else "   "
            menu.add_command(
                label=f"{mark}{st.icao} · {d1} ({h1:03d}°)   [⇄ {d2}]",
                command=lambda s=slot, i=idx: self._select_runway_slot(s, i),
            )
        menu.add_separator()
        menu.add_command(
            label="⊕ " + pick(self.lang, "Разбор ветра всех ВПП…", "Crosswind breakdown…", "Ähli UGZ seljermesi…"),
            command=lambda s=slot: self._open_crosswind_breakdown(self._left_rwy_idx if s == 0 else self._right_rwy_idx),
        )
        btn.configure(menu=menu)

    def _rebuild_seen_airports_menus(self) -> None:
        pal = self.pal
        seen_list = list(dict.fromkeys([self.current_icao] + self.seen_airports + list(self.weather_cache.keys())))
        self.seen_airports = [c for c in seen_list if len(c) == 4][:24]

        if hasattr(self, "station_menu_btn"):
            self.station_menu_btn.config(text=f"{self.current_icao} ▾")
            st_menu = tk.Menu(
                self.station_menu_btn,
                tearoff=0,
                bg=pal.field_bg,
                fg=pal.text_primary,
                activebackground=pal.button_active_bg,
                activeforeground=pal.text_primary,
                font=(MONO_FONT, 10, "bold"),
            )
            for code in CORE_TURKMEN_ICAOS:
                st_info = AirportCatalog.find_or_default(code)
                st_menu.add_command(
                    label=f"{code} — {st_info.localized_city(self.lang)}",
                    command=lambda c=code: self.switch_station(c),
                )
            extra_seen = [c for c in self.seen_airports if c not in CORE_TURKMEN_ICAOS]
            if extra_seen:
                st_menu.add_separator()
                for code in extra_seen:
                    st_info = AirportCatalog.find_or_default(code)
                    st_menu.add_command(
                        label=f"{code} — {st_info.localized_city(self.lang)}",
                        command=lambda c=code: self.switch_station(c),
                    )
            self.station_menu_btn.configure(menu=st_menu)

        if hasattr(self, "seen_airports_btn"):
            self.seen_airports_btn.config(
                text=pick(
                    self.lang,
                    f"◷ Просм. ({len(self.seen_airports)}) ▾",
                    f"◷ Seen ({len(self.seen_airports)}) ▾",
                    f"◷ Görlen ({len(self.seen_airports)}) ▾",
                )
            )
            seen_menu = tk.Menu(
                self.seen_airports_btn,
                tearoff=0,
                bg=pal.field_bg,
                fg=pal.text_primary,
                activebackground=pal.button_active_bg,
                activeforeground=pal.text_primary,
                font=(UI_FONT, 10, "bold"),
            )
            for code in self.seen_airports:
                st_info = AirportCatalog.find_or_default(code)
                wx = self.weather_cache.get(code)
                mark = "✓ " if code == self.current_icao else "   "
                if wx is not None:
                    wdir = "VRB" if wx.wind.is_variable else f"{wx.wind.direction_deg or 0:03d}°"
                    wspd = UnitConverter.format_wind_speed(wx.wind.speed_kt, self.wind_unit)
                    wu = self.wind_unit.label(self.lang)
                    tail = f" · {wx.flight_category.value} {wdir} {wspd}{wu}"
                else:
                    tail = ""
                seen_menu.add_command(
                    label=f"{mark}{code} — {st_info.localized_city(self.lang)}{tail}",
                    command=lambda c=code: self.switch_station(c),
                )
            self.seen_airports_btn.configure(menu=seen_menu)

    def _select_runway_slot(self, slot: int, idx: int) -> None:
        pool = self._get_runway_pool()
        safe = idx % len(pool)
        if slot == 0:
            self._left_rwy_idx = safe
            if hasattr(self, "left_rwy_title"):
                self._rebuild_runway_menu(self.left_rwy_title, 0)
        else:
            self._right_rwy_idx = safe
            if hasattr(self, "right_rwy_title"):
                self._rebuild_runway_menu(self.right_rwy_title, 1)
        self._save_state()
        self._refresh_display()

    def _cycle_runway(self, slot: int) -> None:
        pool = self._get_runway_pool()
        cur = self._left_rwy_idx if slot == 0 else self._right_rwy_idx
        self._select_runway_slot(slot, (cur + 1) % len(pool))

    def _on_rose_click(self, canvas: tk.Canvas, slot: int, event) -> None:
        # Clicking the center Wind Readout Box cycles Wind Speed units; clicking outer dial cycles Runway
        cw = max(canvas.winfo_width(), 240)
        ch = max(canvas.winfo_height(), 240)
        if abs(event.x - cw / 2.0) <= 68 and abs(event.y - ch / 2.0) <= 38:
            self._cycle_wind()
        else:
            self._cycle_runway(slot)

    def switch_station(self, icao: str) -> None:
        clean = icao.strip().upper()
        if len(clean) != 4 or not clean.isalnum():
            matches = AirportCatalog.search(icao, self.favorites)
            if matches:
                clean = matches[0].icao
            else:
                return
        self.current_icao = clean
        if clean not in self.recent_searches:
            self.recent_searches.insert(0, clean)
            self.recent_searches = self.recent_searches[:8]
        if clean not in self.seen_airports:
            self.seen_airports.insert(0, clean)
            self.seen_airports = self.seen_airports[:24]
        self._left_rwy_idx = 0
        self._right_rwy_idx = 1
        self._save_state()
        self._build_ui()
        self._refresh_display()
        self.trigger_refresh(force=True)

    def _submit_search(self) -> None:
        q = self.search_var.get().strip()
        if not q:
            return
        self.search_var.set("")
        self.switch_station(q)

    def _tick_anim(self) -> None:
        self._anim_phase = (self._anim_phase + 0.065) % 1.0
        w = self.current_weather
        if w is not None and (w.wind.speed_kt > 0 or w.wind.is_variable):
            self._draw_wind_rose_anim(self.left_canvas, 0)
            self._draw_wind_rose_anim(self.right_canvas, 1)
        self.after(75, self._tick_anim)

    def _collect_auto_refresh_stations(self, target_station: AirportStation) -> List[AirportStation]:
        codes: List[str] = [target_station.icao.strip().upper()]
        for c in CORE_TURKMEN_ICAOS:
            if c not in codes:
                codes.append(c)
        if self.alert_cfg.monitor_all_favorites:
            for fav in self.favorites:
                clean = fav.strip().upper()
                if len(clean) == 4 and clean not in codes:
                    codes.append(clean)
        stations: List[AirportStation] = []
        for c in codes:
            stations.append(target_station if c == target_station.icao.strip().upper() else AirportCatalog.find_or_default(c))
        return stations

    def trigger_refresh(self, force: bool = True) -> None:
        self._request_seq += 1
        seq = self._request_seq
        target_icao = self.current_icao
        target_station = self.station
        batch_stations = self._collect_auto_refresh_stations(target_station)
        self._is_loading = True
        if force:
            self.seconds_until_refresh = self.auto_refresh_sec
        self._status_msg = ""
        self.refresh_btn.config(fg=self.pal.accent_cyan)
        for fb in self._flow_bars:
            fb.relayout()

        def worker() -> None:
            notams: List[NotamNotice] = []
            outcomes: Dict[str, WeatherFetchOutcome] = {}
            batch_err: Optional[str] = None
            try:
                outcomes, _batch_logs = self.repo.fetch_stations_batch(batch_stations, self.server_cfg, self.lang)
            except Exception as exc:
                GLOBAL_LOGS.add(f"Batch fetch crash ({target_icao}): {exc}")
                batch_err = str(exc)
            try:
                notams, _nsrc, _nlogs = self.repo.fetch_active_notams(target_station, self.server_cfg, self.lang, only_relevant=True)
            except Exception as exc:
                GLOBAL_LOGS.add(f"NOTAM fetch crash ({target_icao}): {exc}")

            def apply_ui() -> None:
                if not self.winfo_exists():
                    return
                now_epoch = datetime.now(timezone.utc).timestamp()
                for st in batch_stations:
                    code = st.icao.strip().upper()
                    oc = outcomes.get(code)
                    if oc:
                        resolved_st = st
                        if oc.resolved_station is not None:
                            resolved_st = AirportCatalog.register_dynamic(oc.resolved_station)
                        if oc.weather:
                            prev_w = self._prev_weather_snap.get(code)
                            self.weather_cache[code] = oc.weather
                            self._prev_weather_snap[code] = oc.weather
                            self._evaluate_notifications(resolved_st, oc.weather, prev_w)
                            pts = self.history_cache.get(code, [])
                            pts.append(
                                WindHistoryPoint(
                                    timestamp_utc=oc.weather.observation_time_utc,
                                    epoch_sec=now_epoch,
                                    direction_deg=oc.weather.wind.direction_deg,
                                    speed_kt=oc.weather.wind.speed_kt,
                                    gust_kt=oc.weather.wind.gust_kt,
                                    qnh_hpa=oc.weather.qnh_hpa,
                                    visibility_m=oc.weather.visibility_meters,
                                    raw_metar=oc.weather.raw_metar,
                                )
                            )
                            dedup = {p.timestamp_utc: p for p in pts}
                            self.history_cache[code] = sorted(dedup.values(), key=lambda p: p.epoch_sec)[-48:]

                if notams:
                    self.notam_cache[target_icao] = notams

                if seq != self._request_seq:
                    self._save_state()
                    return

                self._is_loading = False
                core_ok = sum(1 for c in CORE_TURKMEN_ICAOS if c in outcomes and outcomes[c].weather)
                target_oc = outcomes.get(target_icao)

                if target_oc and target_oc.weather:
                    self._status_msg = ""
                    self.refresh_btn.config(fg=self.pal.metar_amber)
                elif core_ok > 0:
                    self._status_msg = ""
                    self.refresh_btn.config(fg=self.pal.metar_amber)
                else:
                    self._status_msg = ""
                    self.refresh_btn.config(fg=self.pal.negative_red)

                self._save_state()
                self._rebuild_seen_airports_menus()
                if hasattr(self, "left_rwy_title"):
                    self._rebuild_runway_menu(self.left_rwy_title, 0)
                if hasattr(self, "right_rwy_title"):
                    self._rebuild_runway_menu(self.right_rwy_title, 1)
                self._refresh_display()

            if self.winfo_exists():
                self.after(0, apply_ui)

        threading.Thread(target=worker, daemon=True).start()

    def _format_vis(self, w: DecodedWeather) -> tuple:
        if w.is_cavok:
            return ("CAVOK", "")
        if w.visibility_meters is None:
            return ("--", pick(self.lang, "м", "m", "m"))
        if self.visibility_unit == VisibilityUnit.SM:
            sm = w.visibility_meters / 1609.34
            return (f"{sm:.1f}" if sm < 10 else f"{round(sm)}", "SM")
        return (f"{w.visibility_meters}", pick(self.lang, "м", "m", "m"))

    def _format_clouds(self, w: DecodedWeather) -> str:
        if not w.clouds:
            return "CAVOK" if w.is_cavok else "NSC"
        parts = []
        for c in w.clouds[:3]:
            if self.cloud_unit == CloudAltitudeUnit.METERS:
                m = round(c.base_feet * 0.3048 / 10.0) * 10
                parts.append(f"{c.cover} {m}m")
            else:
                parts.append(f"{c.cover} {c.base_feet}ft")
        return " · ".join(parts)

    def _refresh_display(self) -> None:
        st = self.station
        w = self.current_weather
        pal = self.pal
        self._rebuild_seen_airports_menus()

        self.station_strip_left.config(text=f"{st.icao} · {st.localized_city(self.lang)}")
        self.coords_btn.config(text=st.coordinates_dms() if self.show_coordinates else f"ELEV {st.elevation_meters}m")

        # Update dedicated NOTAM toolbar badge count & highlight
        ntm_list = self.notam_cache.get(st.icao, [])
        crit_cnt = sum(1 for n in ntm_list if n.severity == NotamSeverity.CRITICAL)
        if ntm_list:
            self.notam_nav_btn.config(
                text=f"⚑ NOTAM ({len(ntm_list)}{'!' if crit_cnt else ''})",
                fg=pal.negative_red if crit_cnt else pal.metar_amber,
                highlightbackground=pal.negative_red if crit_cnt else pal.metar_amber,
            )
        else:
            self.notam_nav_btn.config(text="⚑ NOTAM", fg=pal.text_primary, highlightbackground=pal.border)

        sun = SolarCalculator.calculate(st.latitude, st.longitude)
        if w is None:
            self.station_strip_right.config(text=f"METAR --:--Z · {pick(self.lang, 'Превыш.', 'Elev.', 'Beýik.')} {st.elevation_meters}m")
            self.cat_badge.config(text="N/A", bg=pal.text_muted)
            self.qnh_primary_lbl.config(text="--")
            self.qnh_unit_lbl.config(text=self.pressure_unit.label(self.lang))
            self.qnh_sec_lbl.config(text="-- мм  ·  -- дм")
            self.temp_lbl.config(text="--")
            self.dew_lbl.config(text="--")
            self.wx_lbl.config(text="--")
            self.mor_val_lbl.config(text="--")
            self.mor_unit_lbl.config(text=pick(self.lang, "м", "m", "m"))
            self.ceil_val_lbl.config(text="--")
            self.ceil_unit_lbl.config(text=self.cloud_unit.value)
            self.clouds_box_lbl.config(text="--")
            self.da_snow_lbl.config(text="DA --  |  RWY --", fg=pal.text_secondary)
            self.sunrise_lbl.config(text=sun["sunrise"])
            self.sunset_lbl.config(text=sun["sunset"])
            self.daylight_lbl.config(text=pick(self.lang, f"День: {sun['daylight']} · Сумерки {sun['dawn']}–{sun['dusk']}", f"Day: {sun['daylight']} · Civil {sun['dawn']}–{sun['dusk']}", f"Gündiz: {sun['daylight']} · Şapak {sun['dawn']}–{sun['dusk']}"))
            self.taf_meta_lbl.config(text=f"{st.icao} · " + pick(self.lang, "Полный прогноз", "Full forecast", "Doly çaklama"))
            self.metar_meta_lbl.config(text=f"{st.icao} · " + pick(self.lang, "Таблица METAR ▾", "METAR Table ▾", "METAR Tablisasy ▾"))
            self.taf_lbl.config(text=f"TAF {st.icao} --")
            self.metar_lbl.config(text=f"METAR {st.icao} --")
            breaches: List[str] = []
        else:
            self.station_strip_right.config(text=f"METAR {w.observation_time_utc} · {pick(self.lang, 'Превыш.', 'Elev.', 'Beýik.')} {st.elevation_meters}m")
            cat_colors = {
                FlightCategory.VFR: pal.positive_green,
                FlightCategory.MVFR: pal.accent_cyan,
                FlightCategory.IFR: pal.metar_amber,
                FlightCategory.LIFR: pal.negative_red,
            }
            self.cat_badge.config(text=w.flight_category.value, bg=cat_colors.get(w.flight_category, pal.text_muted))

            if self.pressure_unit == PressureUnit.HPA:
                self.qnh_primary_lbl.config(text=f"{w.qnh_hpa if w.qnh_hpa is not None else '--'}")
            else:
                self.qnh_primary_lbl.config(text=f"{w.qnh_inhg:.2f}" if w.qnh_inhg is not None else "--")
            self.qnh_unit_lbl.config(text=self.pressure_unit.label(self.lang))
            qnh_mm = round(UnitConverter.hpa_to_mmhg(w.qnh_hpa)) if w.qnh_hpa is not None else "--"
            qnh_alt = (f"{w.qnh_inhg:.2f} дм" if w.qnh_inhg is not None else "-- дм") if self.pressure_unit == PressureUnit.HPA else f"{w.qnh_hpa or '--'} гПа"
            self.qnh_sec_lbl.config(text=f"{qnh_mm} мм  ·  {qnh_alt}")

            self.temp_lbl.config(text=f"{w.temperature_c if w.temperature_c is not None else '--'}°")
            self.dew_lbl.config(text=f"{w.dew_point_c if w.dew_point_c is not None else '--'}°")
            self.wx_lbl.config(text=w.weather_phenomena)

            mor_v, mor_u = self._format_vis(w)
            self.mor_val_lbl.config(text=mor_v)
            self.mor_unit_lbl.config(text=mor_u)

            if w.is_cavok and w.ceiling_meters is None:
                self.ceil_val_lbl.config(text="CAVOK")
                self.ceil_unit_lbl.config(text="")
            elif self.cloud_unit == CloudAltitudeUnit.METERS:
                self.ceil_val_lbl.config(text=f"{w.ceiling_meters}" if w.ceiling_meters is not None else "--")
                self.ceil_unit_lbl.config(text="м" if w.ceiling_meters is not None else "")
            else:
                self.ceil_val_lbl.config(text=f"{w.ceiling_feet}" if w.ceiling_feet is not None else "--")
                self.ceil_unit_lbl.config(text="ft" if w.ceiling_feet is not None else "")

            self.clouds_box_lbl.config(text=self._format_clouds(w))

            perf = compute_cloud_base_and_density_altitude(st, w)
            snow_part = (
                f"{w.snowtam_token} (μ={w.friction_coeff:.2f})"
                if w.snowtam_token and w.friction_coeff is not None
                else (w.snowtam_token or "--")
            )
            self.da_snow_lbl.config(
                text=f"DA {perf['density_alt_ft'] or '--'}ft  |  {snow_part}",
                fg=pal.positive_green if (w.friction_coeff and w.friction_coeff >= 0.40) else (pal.metar_amber if w.snowtam_token else pal.text_secondary),
            )

            self.sunrise_lbl.config(text=w.sunrise_utc)
            self.sunset_lbl.config(text=w.sunset_utc)
            self.daylight_lbl.config(text=pick(self.lang, f"День: {sun['daylight']} · Сумерки {sun['dawn']}–{sun['dusk']}", f"Day: {sun['daylight']} · Civil {sun['dawn']}–{sun['dusk']}", f"Gündiz: {sun['daylight']} · Şapak {sun['dawn']}–{sun['dusk']}"))

            self.taf_meta_lbl.config(text=f"{st.icao} · " + pick(self.lang, "Полный прогноз", "Full forecast", "Doly çaklama"))
            self.metar_meta_lbl.config(text=f"{st.icao} · {w.source_label} · " + pick(self.lang, "Таблица METAR ▾", "METAR Table ▾", "METAR Tablisasy ▾"))
            self.taf_lbl.config(text=w.raw_taf)
            self.metar_lbl.config(text=w.raw_metar)

            breaches = self._check_alerts(st, w)

        self._update_notification_bar(st, breaches)
        self._draw_wind_rose(self.left_canvas, 0)
        self._draw_wind_rose(self.right_canvas, 1)
        for fb in self._flow_bars:
            fb.relayout()

    def _update_notification_bar(self, st: AirportStation, breaches: List[str]) -> None:
        pal = self.pal
        unread = [n for n in self.notifications if not n.is_read]
        u_cnt = len(unread)
        crit_unread = any(n.severity == AlertSeverity.CRITICAL for n in unread)

        self.notif_nav_btn.config(
            text=f"⚠ ({u_cnt})",
            fg=pal.negative_red if (breaches or crit_unread) else (pal.metar_amber if u_cnt else pal.text_primary),
            highlightbackground=pal.negative_red if (breaches or crit_unread) else (pal.metar_amber if u_cnt else pal.border),
        )

        if breaches:
            bar_bg = pal.negative_red
            fg_col = "#FFFFFF"
            stripe_col = "#FFFFFF"
            msg = "⚠ " + pick(self.lang, "ПРЕВЫШЕНИЕ ЛИМИТОВ: ", "LIMIT EXCEEDED: ", "ÇÄK GEÇILDI: ") + " | ".join(breaches)
        elif unread:
            latest = unread[0]
            has_crit = latest.severity == AlertSeverity.CRITICAL
            bar_bg = pal.secondary_field_bg
            stripe_col = pal.negative_red if has_crit else (pal.metar_amber if latest.severity == AlertSeverity.WARNING else pal.accent_cyan)
            fg_col = stripe_col
            msg = f"⚠ [{u_cnt}] {latest.icao} {latest.obs_time_utc} · {latest.title}: {latest.summary}"
        else:
            bar_bg = pal.field_bg
            stripe_col = pal.positive_green if self.alert_cfg.enabled else pal.text_muted
            fg_col = pal.text_secondary
            if self.alert_cfg.enabled:
                msg = pick(
                    self.lang,
                    f"✓ Уведомления ({len(self.notifications)}): {st.icao} в пределах нормы (ветер ≤{self.alert_cfg.max_wind_kt}kt, бок ≤{self.alert_cfg.max_crosswind_kt}kt, вид ≥{self.alert_cfg.min_visibility_m}м)",
                    f"✓ Alerts ({len(self.notifications)}): {st.icao} within limits (wind ≤{self.alert_cfg.max_wind_kt}kt, XW ≤{self.alert_cfg.max_crosswind_kt}kt, vis ≥{self.alert_cfg.min_visibility_m}m)",
                    f"✓ Duýduryşlar ({len(self.notifications)}): {st.icao} çäkleri kada görä (şemal ≤{self.alert_cfg.max_wind_kt}kt)",
                )
            else:
                msg = pick(self.lang, "Уведомления отключены (нажмите ⚙ для включения)", "Notifications paused (click ⚙ to enable)", "Duýduryşlar öçürilen (⚙ basyň)")

        self.notif_bar.config(bg=bar_bg, highlightbackground=stripe_col if (breaches or unread) else pal.border)
        self.notif_stripe.config(bg=stripe_col)
        self.notif_bar_lbl.config(text=msg, bg=bar_bg, fg=fg_col)
        self.notif_ack_btn.config(bg=bar_bg if breaches else pal.button_bg, fg="#FFFFFF" if breaches else pal.positive_green)
        self.notif_cfg_btn.config(bg=bar_bg if breaches else pal.button_bg, fg="#FFFFFF" if breaches else pal.text_secondary)

    def _evaluate_notifications(self, st: AirportStation, w: DecodedWeather, prev: Optional[DecodedWeather]) -> None:
        if not self.alert_cfg.enabled:
            return
        now_str = datetime.now(timezone.utc).strftime("%H:%MZ")
        new_items: List[WeatherNotification] = []
        existing_ids = {n.id for n in self.notifications}

        breaches = self._check_alerts(st, w)
        if breaches:
            nid = f"{st.icao}_{w.observation_time_utc}_LIMIT_{'_'.join(breaches)}"
            if nid not in existing_ids:
                new_items.append(
                    WeatherNotification(
                        id=nid,
                        icao=st.icao,
                        severity=AlertSeverity.CRITICAL,
                        title=pick(self.lang, "Превышение лимитов", "Limit Exceeded", "Çäk geçildi"),
                        summary=" · ".join(breaches),
                        obs_time_utc=w.observation_time_utc,
                        created_utc=now_str,
                        is_read=False,
                    )
                )

        if prev is not None and prev.observation_time_utc != w.observation_time_utc:
            changes: List[str] = []
            sev = AlertSeverity.INFO
            if prev.flight_category != w.flight_category:
                changes.append(f"{prev.flight_category.value} → {w.flight_category.value}")
                if w.flight_category in (FlightCategory.IFR, FlightCategory.LIFR):
                    sev = AlertSeverity.WARNING
            dw = abs(w.wind.speed_kt - prev.wind.speed_kt)
            if dw >= self.alert_cfg.notify_wind_change_kt:
                changes.append(pick(self.lang, f"Ветер {prev.wind.speed_kt}→{w.wind.speed_kt}kt", f"Wind {prev.wind.speed_kt}→{w.wind.speed_kt}kt", f"Şemal {prev.wind.speed_kt}→{w.wind.speed_kt}kt"))
                sev = AlertSeverity.WARNING if sev == AlertSeverity.INFO else sev
            if prev.visibility_meters and w.visibility_meters and abs(prev.visibility_meters - w.visibility_meters) >= 1000:
                changes.append(pick(self.lang, f"Вид {prev.visibility_meters}→{w.visibility_meters}м", f"Vis {prev.visibility_meters}→{w.visibility_meters}m", f"Görüş {prev.visibility_meters}→{w.visibility_meters}m"))
            if changes:
                nid2 = f"{st.icao}_{w.observation_time_utc}_CHG"
                if nid2 not in existing_ids:
                    new_items.append(
                        WeatherNotification(
                            id=nid2,
                            icao=st.icao,
                            severity=sev,
                            title=pick(self.lang, "Изменение погоды", "Weather Change", "Howa üýtgemegi"),
                            summary=" · ".join(changes),
                            obs_time_utc=w.observation_time_utc,
                            created_utc=now_str,
                            is_read=False,
                        )
                    )

        if new_items:
            self.notifications = (new_items + self.notifications)[:40]
            if self.alert_cfg.notify_sound and any(n.severity != AlertSeverity.INFO for n in new_items):
                try:
                    self.bell()
                except Exception:
                    pass

    def _check_alerts(self, st: AirportStation, w: DecodedWeather) -> List[str]:
        if not self.alert_cfg.enabled:
            return []
        breaches = []
        peak_wind = max(w.wind.speed_kt, w.wind.gust_kt or 0)
        if peak_wind > self.alert_cfg.max_wind_kt:
            breaches.append(f"WIND {peak_wind}kt > {self.alert_cfg.max_wind_kt}kt")
        max_xw = 0.0
        for p in st.runways:
            c = calculate_runway_components(p.primary_designator, p.primary_heading_deg, w.wind)
            max_xw = max(max_xw, c.crosswind_kt)
            if w.wind.gust_kt:
                if w.wind.is_variable or w.wind.direction_deg is None:
                    max_xw = max(max_xw, float(w.wind.gust_kt))
                else:
                    gust_xw = abs(math.sin(math.radians(w.wind.direction_deg - p.primary_heading_deg))) * float(w.wind.gust_kt)
                    max_xw = max(max_xw, gust_xw)
        if max_xw > self.alert_cfg.max_crosswind_kt:
            breaches.append(f"CROSSWIND {max_xw:.1f}kt > {self.alert_cfg.max_crosswind_kt}kt")
        if w.visibility_meters is not None and w.visibility_meters < self.alert_cfg.min_visibility_m:
            breaches.append(f"VIS {w.visibility_meters}m < {self.alert_cfg.min_visibility_m}m")
        if w.ceiling_feet is not None and w.ceiling_feet < self.alert_cfg.min_ceiling_ft:
            breaches.append(f"CEIL {w.ceiling_feet}ft < {self.alert_cfg.min_ceiling_ft}ft")
        if w.rvr_primary_meters is not None and w.rvr_primary_meters < self.alert_cfg.min_rvr_m:
            breaches.append(f"RVR {w.rvr_primary_meters}m < {self.alert_cfg.min_rvr_m}m")
        if w.friction_coeff is not None and w.friction_coeff < self.alert_cfg.min_friction_coeff:
            breaches.append(f"FRICTION {w.friction_coeff:.2f} < {self.alert_cfg.min_friction_coeff:.2f}")
        return breaches

    def _draw_wind_rose(self, canvas: tk.Canvas, slot: int) -> None:
        pal = self.pal
        st = self.station
        pool = self._get_runway_pool()
        idx = (self._left_rwy_idx if slot == 0 else self._right_rwy_idx) % len(pool)
        r_des1, r_hdg1, r_des2, r_hdg2 = pool[idx]

        title_lbl = self.left_rwy_title if slot == 0 else self.right_rwy_title
        dial_box = self.left_dial_box if slot == 0 else self.right_dial_box
        warn_lbl = getattr(self, "left_xw_warn" if slot == 0 else "right_xw_warn", None)
        rvr_val_lbl = self.left_rvr_val if slot == 0 else self.right_rvr_val
        rvr_unit_lbl = self.left_rvr_unit if slot == 0 else self.right_rvr_unit
        qfe_val_lbl = self.left_qfe_val if slot == 0 else self.right_qfe_val
        qfe_unit_lbl = self.left_qfe_unit if slot == 0 else self.right_qfe_unit
        qfe_sec_lbl = self.left_qfe_sec if slot == 0 else self.right_qfe_sec
        stats_lbl = self.left_stats if slot == 0 else self.right_stats

        title_lbl.config(text=f"{st.icao} · {r_des1} ({r_hdg1:03d}°)  ▾")

        w = self.current_weather
        rvr_val = (w.rvr_primary_meters if slot == 0 else w.rvr_secondary_meters) if w else None
        calc = draw_wind_rose_dial(
            canvas,
            pal,
            self.lang,
            self.wind_unit,
            self.alert_cfg,
            w,
            r_des1,
            r_hdg1,
            r_des2,
            r_hdg2,
            rvr_val,
            self._anim_phase,
        )

        if w is None or calc is None:
            dial_box.config(highlightbackground=pal.border, highlightthickness=1)
            title_lbl.config(highlightbackground=pal.accent_cyan, highlightthickness=1)
            if warn_lbl is not None:
                warn_lbl.pack_forget()
            rvr_val_lbl.config(text="----")
            rvr_unit_lbl.config(text=pick(self.lang, "м", "m", "m") if self.visibility_unit == VisibilityUnit.METERS else "ft")
            qfe_val_lbl.config(text="--")
            qfe_unit_lbl.config(text=self.pressure_unit.label(self.lang))
            qfe_sec_lbl.config(text="-- мм  ·  -- дм")
            stats_lbl.config(text=pick(self.lang, "Ожидание METAR…", "Awaiting METAR…", "METAR garaşylýar…"), fg=pal.text_secondary)
            return

        if rvr_val is not None:
            if self.visibility_unit == VisibilityUnit.SM:
                rvr_val_lbl.config(text=f"{round(rvr_val * 3.28084)}")
                rvr_unit_lbl.config(text="ft")
            else:
                rvr_val_lbl.config(text=f"{rvr_val}")
                rvr_unit_lbl.config(text=pick(self.lang, "м", "m", "m"))
        else:
            rvr_val_lbl.config(text="----")
            rvr_unit_lbl.config(text=pick(self.lang, "м", "m", "m") if self.visibility_unit == VisibilityUnit.METERS else "ft")

        qfe_inhg = UnitConverter.hpa_to_inhg(w.qfe_hpa) if w.qfe_hpa is not None else None
        if self.pressure_unit == PressureUnit.HPA:
            qfe_val_lbl.config(text=f"{w.qfe_hpa if w.qfe_hpa is not None else '--'}")
        else:
            qfe_val_lbl.config(text=f"{qfe_inhg:.2f}" if qfe_inhg is not None else "--")
        qfe_unit_lbl.config(text=self.pressure_unit.label(self.lang))

        qfe_alt = (f"{qfe_inhg:.2f} дм" if qfe_inhg is not None else "-- дм") if self.pressure_unit == PressureUnit.HPA else f"{w.qfe_hpa or '--'} гПа"
        qfe_sec_lbl.config(text=f"{w.qfe_mmhg or '--'} мм  ·  {qfe_alt}")

        lim_xw = max(5.0, float(self.alert_cfg.max_crosswind_kt))
        gust_xw = 0.0
        if w.wind.gust_kt:
            if w.wind.is_variable or w.wind.direction_deg is None:
                gust_xw = float(w.wind.gust_kt)
            else:
                gust_xw = abs(math.sin(math.radians(w.wind.direction_deg - r_hdg1))) * float(w.wind.gust_kt)
        peak_xw = max(calc.crosswind_kt, gust_xw)
        lim_disp = UnitConverter.wind_from_knots(lim_xw, self.wind_unit)
        hw_val = UnitConverter.wind_from_knots(calc.headwind_kt, self.wind_unit)
        xw_val = UnitConverter.wind_from_knots(calc.crosswind_kt, self.wind_unit)
        peak_xw_disp = UnitConverter.wind_from_knots(peak_xw, self.wind_unit)
        xw_breach = bool(self.alert_cfg.enabled and peak_xw > lim_xw + 0.05)
        xw_caution = bool(self.alert_cfg.enabled and not xw_breach and peak_xw >= lim_xw * 0.75)
        lim_color = pal.negative_red if xw_breach else (pal.metar_amber if xw_caution else pal.positive_green)

        if xw_breach:
            dial_box.config(highlightbackground=pal.negative_red, highlightthickness=2)
            title_lbl.config(highlightbackground=pal.negative_red, highlightthickness=2)
        elif xw_caution:
            dial_box.config(highlightbackground=pal.metar_amber, highlightthickness=2)
            title_lbl.config(highlightbackground=pal.metar_amber, highlightthickness=2)
        else:
            dial_box.config(highlightbackground=pal.border, highlightthickness=1)
            title_lbl.config(highlightbackground=pal.accent_cyan, highlightthickness=1)

        wu = self.wind_unit.label(self.lang)
        hw_word = pick(self.lang, "Попутн", "TW", "Arka") if calc.is_tailwind else pick(self.lang, "Встреч", "HW", "Garşy")
        xw_word = pick(self.lang, "Бок", "XW", "Gapdal")
        stats_lbl.config(
            text=f"{hw_word}: {abs(hw_val):.1f} {wu}  |  {xw_word}: {xw_val:.1f}/{lim_disp:.0f} {wu}",
            fg=lim_color if (xw_breach or xw_caution) else pal.text_primary,
        )

        if warn_lbl is not None:
            if xw_breach:
                gust_tag = pick(self.lang, " (порыв)", " (gust)", " (güýçl.)") if (calc.crosswind_kt <= lim_xw and gust_xw > lim_xw) else ""
                warn_lbl.config(
                    text=pick(
                        self.lang,
                        f"⚠ ПРЕВЫШЕН БОК. ВЕТЕР: {peak_xw_disp:.1f} > {lim_disp:.0f} {wu}{gust_tag}",
                        f"⚠ CROSSWIND EXCEEDED: {peak_xw_disp:.1f} > {lim_disp:.0f} {wu}{gust_tag}",
                        f"⚠ GAPDAL ŞEMAL ÇÄKDEN GEÇDI: {peak_xw_disp:.1f} > {lim_disp:.0f} {wu}{gust_tag}",
                    ),
                    fg="#FFFFFF",
                    bg=pal.negative_red,
                    highlightbackground=pal.negative_red,
                )
                warn_lbl.pack(fill="x", pady=(3, 0))
            elif xw_caution:
                warn_lbl.config(
                    text=pick(
                        self.lang,
                        f"⚠ Внимание (≥75%): {peak_xw_disp:.1f}/{lim_disp:.0f} {wu}",
                        f"⚠ Caution (≥75%): {peak_xw_disp:.1f}/{lim_disp:.0f} {wu}",
                        f"⚠ Üns beriň (≥75%): {peak_xw_disp:.1f}/{lim_disp:.0f} {wu}",
                    ),
                    fg=pal.metar_amber,
                    bg=pal.secondary_field_bg,
                    highlightbackground=pal.metar_amber,
                )
                warn_lbl.pack(fill="x", pady=(3, 0))
            else:
                warn_lbl.pack_forget()

    def _draw_wind_rose_anim(self, canvas: tk.Canvas, slot: int) -> None:
        pool = self._get_runway_pool()
        idx = (self._left_rwy_idx if slot == 0 else self._right_rwy_idx) % len(pool)
        r_des1, r_hdg1, _r_des2, _r_hdg2 = pool[idx]
        draw_wind_rose_anim(canvas, self.pal, self.alert_cfg, self.current_weather, r_des1, r_hdg1, self._anim_phase)

    # ── Feature Dialog Openers ────────────────────────────────────────────────
    def _open_notams(self) -> None:
        st = self.station

        def refresh_cb(cb) -> None:
            def worker() -> None:
                notices, _src, _logs = self.repo.fetch_active_notams(st, self.server_cfg, self.lang, only_relevant=True)

                def done() -> None:
                    self.notam_cache[st.icao] = notices
                    self._refresh_display()
                    cb(notices)

                if self.winfo_exists():
                    self.after(0, done)

            threading.Thread(target=worker, daemon=True).start()

        def paste_cb(raw: str) -> List[NotamNotice]:
            notices = NotamFeedParser.parse_feed(raw, st, "MANUAL", self.lang, only_relevant=False)
            self.notam_cache[st.icao] = notices
            self._refresh_display()
            return notices

        NotamSectionDialog(self, self.pal, self.lang, st, self.notam_cache.get(st.icao, []), refresh_cb, paste_cb)

    def _open_sigmet(self) -> None:
        SigmetDialog(self, self.pal, self.lang, self.repo, self.server_cfg)

    def _open_abbreviations(self) -> None:
        AbbreviationsDialog(self, self.pal, self.lang)

    def _open_logbook(self) -> None:
        def save_cb(entries: List[str]) -> None:
            self.shift_logbook = entries
            self._save_state()

        ShiftLogbookDialog(self, self.pal, self.lang, self.shift_logbook, self.station, save_cb)

    def _open_converter(self) -> None:
        ConverterDialog(self, self.pal, self.lang)

    def _open_comparison(self) -> None:
        ComparisonDialog(self, self.pal, self.lang, self.repo, self.server_cfg, self.alert_cfg, self.wind_unit, self.favorites, self.weather_cache, self.switch_station)

    def _open_trends(self) -> None:
        pts = self.history_cache.get(self.current_icao, [])

        def reload_cb(cb) -> None:
            st = self.station

            def worker() -> None:
                fetched = self.repo.fetch_history_24h(st, self.server_cfg, self.history_cache.get(st.icao, []))
                self.history_cache[st.icao] = fetched
                self._save_state()
                self.after(0, lambda: cb(fetched))

            threading.Thread(target=worker, daemon=True).start()

        TrendsDialog(self, self.pal, self.lang, self.station, self.wind_unit, self.alert_cfg.max_wind_kt, pts, reload_cb)

    def _open_table(self) -> None:
        w = self.current_weather or parse_metar_and_taf("", "", self.station, "--", self.lang)
        MetarTableDialog(
            self,
            self.pal,
            self.lang,
            self.station,
            w,
            self.wind_unit,
            self.pressure_unit,
            self.cloud_unit,
            self.visibility_unit,
            alert_cfg=self.alert_cfg,
            on_open_decoder=self._open_decoder,
            on_open_abbreviations=self._open_abbreviations,
        )

    def _open_decoder(self) -> None:
        w = self.current_weather or parse_metar_and_taf("", "", self.station, "--", self.lang)
        MetarTafDecoderDialog(
            self,
            self.pal,
            self.lang,
            self.station,
            w,
            self.wind_unit,
            self.pressure_unit,
            on_open_abbreviations=self._open_abbreviations,
        )

    def _open_flight_ops(self) -> None:
        def on_save_alerts(new_alerts: AlertConfig) -> None:
            self.alert_cfg = new_alerts
            self._save_state()
            self._refresh_display()

        FlightOpsDialog(self, self.pal, self.lang, self.station, self.current_weather, self.alert_cfg, self.wind_unit, self.repo, self.server_cfg, self.weather_cache, on_save_alerts)

    def _open_settings(self, initial_tab: int = 0) -> None:
        def on_save(new_cfg: ServerConfig) -> None:
            self.server_cfg = new_cfg
            self._save_state()
            self.trigger_refresh(force=True)

        SettingsProxyDialog(self, self.pal, self.lang, self.server_cfg, self.current_icao, self.repo, on_save, initial_tab=initial_tab)

    def _open_crosswind_breakdown(self, initial_idx: Optional[int] = None) -> None:
        def toggle_u() -> WindSpeedUnit:
            self._cycle_wind()
            return self.wind_unit

        CrosswindBreakdownDialog(
            self,
            self.pal,
            self.lang,
            self.station,
            self.current_weather,
            self.alert_cfg,
            self.wind_unit,
            fav_runways=self.fav_runways,
            initial_runway_idx=self._left_rwy_idx if initial_idx is None else initial_idx,
            on_toggle_unit=toggle_u,
        )

    def _open_dual_rose(self) -> None:
        def toggle_u() -> WindSpeedUnit:
            self._cycle_wind()
            return self.wind_unit

        DualRunwayRoseDialog(
            self,
            self.pal,
            self.lang,
            self.station,
            self.current_weather,
            self.alert_cfg,
            self.wind_unit,
            self._get_runway_pool(),
            initial_pair_idx=self._left_rwy_idx,
            on_toggle_unit=toggle_u,
        )

    def _open_tools_hub(self) -> None:
        pal = self.pal
        L = self.lang
        items = [
            (
                "☰ " + pick(L, "Таблица METAR / TAF", "METAR / TAF Table", "METAR / TAF Tablisasy"),
                pick(L, "Структурированная таблица METAR, токены и шкала TAF", "Structured METAR rows, tokens & TAF timeline", "Düzgün METAR tablisa, kodlar we TAF zolagy"),
                pal.accent_cyan,
                self._open_table,
            ),
            (
                "◈ " + pick(L, "Декодер METAR / TAF", "Plain-Language Decoder", "METAR / TAF Dekoder"),
                pick(L, "Пословная расшифровка сводки простым языком + ввод", "Plain-language token-by-token decoder & editor", "Sözme-söz düşündiriş we redaktor"),
                pal.metar_amber,
                self._open_decoder,
            ),
            (
                "▤ " + pick(L, "Сокращения METAR / TAF", "Weather Abbreviations", "METAR / TAF Gysgaltmalar"),
                pick(L, "Поиск сокращений погоды, облаков, осадков и трендов", "Searchable glossary of METAR, TAF & SNOWTAM codes", "METAR / TAF / SNOWTAM kodlar sözlügi"),
                pal.accent_cyan,
                self._open_abbreviations,
            ),
            (
                "⊕ " + pick(L, "Разбор ветра по всем ВПП", "Crosswind Breakdown & Vector", "Ähli UGZ gapdal şemaly"),
                pick(L, "Встречный и боковой ветер по всем ВПП + графический вектор", "Configured runways HW/XW breakdown & graphical wind vector", "Ähli UGZ-lar boýunça garşy/gapdal şemal we grafiki wektor"),
                pal.metar_amber,
                self._open_crosswind_breakdown,
            ),
            (
                "⊕ " + pick(L, "Двойная Роза Ветров ВПП", "Dual Runway Wind Rose", "Goşa şemal rozasy UGZ"),
                pick(L, "Оба противоположных торца ВПП рядом с векторами ветра", "Compare reciprocal runway ends side-by-side", "Zolagyň iki tarapyny ýanaşyk deňeşdirmek"),
                pal.metar_amber,
                self._open_dual_rose,
            ),
            (
                "⚠ " + pick(L, "Уведомления и лимиты", "Notifications & Limits", "Duýduryşlar we çäkler"),
                pick(L, "Лента погодных предупреждений и пороги диспетчера", "Weather change alerts feed & custom limits", "Howa duýduryşlary we ses sazlamalary"),
                pal.negative_red,
                lambda: self._open_notifications(0),
            ),
            (
                "⚑ NOTAM",
                pick(L, "Активные NOTAM по аэродрому и ручной разбор", "Active aerodrome NOTAMs & AFTN/JSON parser", "Aerodrom NOTAM-lary we el bilen derňew"),
                pal.negative_red,
                self._open_notams,
            ),
            (
                "◈ " + pick(L, "24ч График трендов", "24h Wind & Pressure Trends", "24 sagat grafik"),
                pick(L, "Динамика ветра, порывов, видимости и QNH за сутки", "24-hour wind, gust, visibility & pressure chart", "Şemal, görüş we basyş dinamikasy"),
                pal.accent_cyan,
                self._open_trends,
            ),
            (
                "⚖ " + pick(L, "Сравнение аэродромов", "Alternate Comparison", "Aerodrom deňeşdirmesi"),
                pick(L, "Основной и запасные аэродромы в одной таблице", "Side-by-side weather for primary & alternate airports", "Esasy we ätiýaçlyk portlar tablosy"),
                pal.positive_green,
                self._open_comparison,
            ),
            (
                "▲ SIGMET / AIRMET",
                pick(L, "Опасные метеоявления по маршруту и региону", "Regional hazardous weather advisories", "Howply howa duýduryşlary"),
                pal.negative_red,
                self._open_sigmet,
            ),
            (
                "✈ " + pick(L, "Полёты, Лимиты и Брифинг", "Flight Ops, Limits & Briefing", "Uçuş, çäkler we brifing"),
                pick(L, "Плотность/ВНГО, расчёт эшелона, экспорт брифинга и лимиты", "Density Alt, distance calc, pilot briefing & dispatcher limits", "Dykyzlyk belentligi, çäkler we brifing"),
                pal.metar_amber,
                self._open_flight_ops,
            ),
            (
                "± " + pick(L, "Авиационный конвертер", "Aviation Unit Converter", "Birlik konwerteri"),
                pick(L, "Ветер (kt/м/с), давление (гПа/мм/дм), дистанция, °C/°F", "Wind, pressure, visibility/length & temperature", "Şemal, basyş, aralyk we temperatura"),
                pal.accent_cyan,
                self._open_converter,
            ),
            (
                "⌖ " + pick(L, "Аэропорты и ВПП", "Airports & Runways", "Aerodromlar we UGZ"),
                pick(L, "Избранные станции, поиск и пользовательские ВПП", "Manage favorite airports & custom runway headings", "Halanýan portlar we özbaşdak zolaklar"),
                pal.positive_green,
                self._open_airports,
            ),
            (
                "✎ " + pick(L, "Журнал смены", "Dispatcher Shift Log", "Smena žurnaly"),
                pick(L, "Оперативные записи диспетчера и экспорт TXT", "Log operational remarks & export shift notes", "Dispetçer bellikleri we TXT eksport"),
                pal.text_secondary,
                self._open_logbook,
            ),
            (
                "⚙ " + pick(L, "Настройки сети и Прокси", "Network & Proxy Settings", "Tor we Proksi sazlamalary"),
                pick(L, "Метеосервер WDR, корпоративный прокси и журнал сети", "WDR server, corporate proxy & live connection logs", "WDR serwer, proksi we tor ýazgylary"),
                pal.metar_amber,
                self._open_settings,
            ),
            (
                "ℹ " + pick(L, f"Автор и версия ({APP_VERSION})", f"Author & About ({APP_VERSION})", f"Awtor we wersiýa ({APP_VERSION})"),
                pick(L, f"{APP_TITLE} v{APP_VERSION} · {AUTHOR_NAME} ({AUTHOR_HANDLE})", f"{APP_TITLE} v{APP_VERSION} · {AUTHOR_NAME} ({AUTHOR_HANDLE})", f"{APP_TITLE} v{APP_VERSION} · {AUTHOR_NAME} ({AUTHOR_HANDLE})"),
                pal.accent_cyan,
                self._open_about,
            ),
        ]
        ToolsHubDialog(self, pal, L, items)

    def _open_notifications(self, initial_tab: int = 0) -> None:
        def mark_read() -> None:
            for n in self.notifications:
                n.is_read = True
            self._save_state()
            self._refresh_display()

        def clear_all() -> None:
            self.notifications.clear()
            self._save_state()
            self._refresh_display()

        def save_cfg(new_cfg: AlertConfig) -> None:
            self.alert_cfg = new_cfg
            self._save_state()
            self._refresh_display()

        NotificationsDialog(
            self,
            self.pal,
            self.lang,
            self.notifications,
            self.alert_cfg,
            on_mark_all_read=mark_read,
            on_clear_all=clear_all,
            on_save_config=save_cfg,
            on_open_station=self.switch_station,
            initial_tab=initial_tab,
        )

    def _mark_notifications_read(self) -> None:
        for n in self.notifications:
            n.is_read = True
        self._save_state()
        self._refresh_display()

    def _open_about(self) -> None:
        self._open_settings(initial_tab=2)

    def _open_airports(self) -> None:
        def on_update(favs: List[str], rwys: List[FavoriteRunway], open_icao: Optional[str]) -> None:
            self.favorites = favs
            self.fav_runways = rwys
            self._save_state()
            if open_icao:
                self.switch_station(open_icao)
            else:
                self._build_ui()
                self._refresh_display()

        AirportsRunwaysDialog(self, self.pal, self.lang, self.favorites, self.fav_runways, self.current_icao, on_update)


def _enable_windows_dpi_awareness() -> None:
    if sys.platform != "win32":
        return
    try:
        import ctypes
        ctypes.windll.shcore.SetProcessDpiAwareness(1)
    except Exception:
        try:
            import ctypes
            ctypes.windll.user32.SetProcessDPIAware()
        except Exception:
            pass


def _report_fatal_error(exc: BaseException) -> None:
    tb = traceback.format_exc()
    sys.stderr.write(tb + "\n")
    log_path = None
    for d in (Path.home() / ".meteotablo_py", Path(tempfile.gettempdir()) / "meteotablo_py"):
        try:
            d.mkdir(parents=True, exist_ok=True)
            lp = d / "crash.log"
            lp.write_text(tb, encoding="utf-8")
            log_path = str(lp)
            break
        except Exception:
            continue
    msg = f"Meteotablo startup error:\n{exc}"
    if log_path:
        msg += f"\n\nLog saved to:\n{log_path}"
    if sys.platform == "win32":
        try:
            import ctypes
            ctypes.windll.user32.MessageBoxW(0, msg, f"{APP_TITLE} Error", 0x10)
            return
        except Exception:
            pass
    try:
        root = tk.Tk()
        root.withdraw()
        messagebox.showerror(f"{APP_TITLE} Error", msg)
        root.destroy()
    except Exception:
        pass


def main() -> None:
    _enable_windows_dpi_awareness()
    try:
        app = MeteoTabloApp()
        app.mainloop()
    except Exception as exc:
        _report_fatal_error(exc)
        raise SystemExit(1)


if __name__ == "__main__":
    main()
