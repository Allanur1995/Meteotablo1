"""
Reusable Aviation HSI Runway Wind Rose Canvas Renderer for Meteotablo Python Desktop.
Used by both the main 3-column cockpit board and the Dual Runway Wind Rose dialog.
"""
from __future__ import annotations

import math
import tkinter as tk
from typing import Optional

from meteo_domain import UnitConverter, calculate_runway_components
from meteo_models import (
    AlertConfig,
    AppLanguage,
    DecodedWeather,
    MONO_FONT,
    ThemePalette,
    UI_FONT,
    WindSpeedUnit,
    pick,
)


def compute_rose_geometry(canvas: tk.Canvas, r_hdg1: int) -> tuple:
    cw = max(canvas.winfo_width(), 240)
    ch = max(canvas.winfo_height(), 220)
    cx, cy = cw / 2.0, ch / 2.0
    radius = max(84.0, min(cw - 24, ch - 20) * 0.455)
    return cw, ch, cx, cy, radius


def draw_corner_badge(
    canvas: tk.Canvas,
    x0: float,
    y0: float,
    x1: float,
    y1: float,
    value_text: str,
    caption_text: str,
    caption_above: bool,
    value_color: str,
    caption_color: str,
    bg_color: str,
    border_color: str,
    accent_color: Optional[str] = None,
) -> None:
    bx_mid = (x0 + x1) / 2.0
    acc = accent_color or border_color
    val_pt = 13 if (x1 - x0) < 76 else 14
    if caption_above:
        canvas.create_text(bx_mid, y0 + 7, text=caption_text, fill=caption_color, font=(UI_FONT, 9, "bold"))
        box_t = y0 + 15
        canvas.create_rectangle(x0, box_t, x1, y1, fill=bg_color, outline=border_color, width=1.4)
        canvas.create_rectangle(x0 + 1, box_t + 1, x1 - 1, box_t + 4, fill=acc, outline="")
        canvas.create_text(bx_mid, (box_t + 3 + y1) / 2.0, text=value_text, fill=value_color, font=(MONO_FONT, val_pt, "bold"))
    else:
        box_b = y1 - 15
        canvas.create_rectangle(x0, y0, x1, box_b, fill=bg_color, outline=border_color, width=1.4)
        canvas.create_rectangle(x0 + 1, y0 + 1, x1 - 1, y0 + 4, fill=acc, outline="")
        canvas.create_text(bx_mid, (y0 + 3 + box_b) / 2.0, text=value_text, fill=value_color, font=(MONO_FONT, val_pt, "bold"))
        canvas.create_text(bx_mid, y1 - 6, text=caption_text, fill=caption_color, font=(UI_FONT, 9, "bold"))


def draw_center_wind_box(
    canvas: tk.Canvas,
    pal: ThemePalette,
    cx: float,
    cy: float,
    radius: float,
    dir_txt: str,
    bot_txt: str,
    dir_color: str,
    bot_color: str,
    outline_color: str,
    accent_color: Optional[str] = None,
) -> None:
    dir_pt = 16 if radius >= 100 else 14
    spd_pt = 14 if radius >= 100 else 12
    bw = max(54, min(88, int(max(len(dir_txt), len(bot_txt)) * 5.8 + 16)))
    bh = 33 if radius >= 100 else 28

    # Quiet halo so runway markings never distract behind center wind telemetry card
    canvas.create_rectangle(
        cx - bw - 4, cy - bh - 4, cx + bw + 4, cy + bh + 4,
        fill=pal.secondary_field_bg, outline="", tags="wind_center_box",
    )
    canvas.create_rectangle(
        cx - bw, cy - bh, cx + bw, cy + bh,
        fill=pal.field_bg, outline=outline_color, width=2.0, tags="wind_center_box",
    )
    canvas.create_rectangle(
        cx - bw + 1, cy - bh + 1, cx + bw - 1, cy - bh + 4,
        fill=accent_color or dir_color, outline="", tags="wind_center_box",
    )
    canvas.create_line(
        cx - bw + 4, cy + 1, cx + bw - 4, cy + 1,
        fill=pal.border, width=1.2, tags="wind_center_box",
    )
    canvas.create_text(
        cx, cy - bh * 0.45,
        text=dir_txt, fill=dir_color, font=(MONO_FONT, dir_pt, "bold"), tags="wind_center_box",
    )
    canvas.create_text(
        cx, cy + bh * 0.52,
        text=bot_txt, fill=bot_color, font=(MONO_FONT, spd_pt, "bold"), tags="wind_center_box",
    )


def draw_wind_rose_dial(
    canvas: tk.Canvas,
    pal: ThemePalette,
    lang: AppLanguage,
    wind_unit: WindSpeedUnit,
    alert_cfg: AlertConfig,
    weather: Optional[DecodedWeather],
    r_des1: str,
    r_hdg1: int,
    r_des2: str,
    r_hdg2: int,
    rvr_val: Optional[int],
    anim_phase: float = 0.0,
) -> Optional[object]:
    """Draws the complete Aviation HSI Runway Wind Rose onto `canvas`. Returns RunwayCalculation if weather exists."""
    canvas.delete("all")
    cw, ch, cx, cy, radius = compute_rose_geometry(canvas, r_hdg1)

    lim_xw = max(5.0, float(alert_cfg.max_crosswind_kt))
    lim_w = max(10.0, float(alert_cfg.max_wind_kt))
    peak_kt = float(max(weather.wind.speed_kt, weather.wind.gust_kt or 0)) if weather else 0.0
    scale_max = max(lim_w * 1.1, lim_xw * 1.35, peak_kt * 1.15, 25.0)
    r_inner = max(54.0, radius - 25.0)
    r_plot = max(46.0, r_inner * 0.84)
    r_lim_xw = r_plot * min(0.92, lim_xw / scale_max)
    r_lim_w = r_plot * min(0.98, lim_w / scale_max)

    calc = calculate_runway_components(r_des1, r_hdg1, weather.wind, rvr_val) if weather else None
    gust_xw = 0.0
    if weather and weather.wind.gust_kt:
        if weather.wind.is_variable or weather.wind.direction_deg is None:
            gust_xw = float(weather.wind.gust_kt)
        else:
            gust_xw = abs(float(weather.wind.gust_kt) * math.sin(math.radians(weather.wind.direction_deg - r_hdg1)))
    peak_xw = max(calc.crosswind_kt, gust_xw) if calc else 0.0
    xw_breach = bool(alert_cfg.enabled and calc and peak_xw > lim_xw + 0.05)
    w_breach = bool(alert_cfg.enabled and weather and peak_kt > lim_w)
    xw_caution = bool(alert_cfg.enabled and calc and not xw_breach and peak_xw >= lim_xw * 0.75)

    lim_color = pal.negative_red if (xw_breach or w_breach) else (pal.metar_amber if xw_caution else pal.positive_green)
    if xw_breach or w_breach:
        canvas.create_rectangle(2, 2, max(10, cw - 2), max(10, ch - 2), outline=pal.negative_red, width=2.4)

    # ── 1. Outer Aviation HSI Bezel & Recessed Compass Dial ───────────────────
    canvas.create_oval(
        cx - radius - 3, cy - radius - 3, cx + radius + 3, cy + radius + 3,
        fill="", outline=pal.border, width=1.2,
    )
    canvas.create_oval(
        cx - radius, cy - radius, cx + radius, cy + radius,
        fill=pal.secondary_field_bg, outline=pal.compass_stroke, width=2.2,
    )
    canvas.create_oval(
        cx - r_inner, cy - r_inner, cx + r_inner, cy + r_inner,
        outline=pal.border, width=1.0,
    )
    # Crosshair axes
    canvas.create_line(cx, cy - r_inner, cx, cy + r_inner, fill=pal.border, dash=(2, 6), width=1.0)
    canvas.create_line(cx - r_inner, cy, cx + r_inner, cy, fill=pal.border, dash=(2, 6), width=1.0)

    # Safety limit rings
    canvas.create_oval(cx - r_lim_w, cy - r_lim_w, cx + r_lim_w, cy + r_lim_w, outline=pal.border, dash=(3, 5), width=1.0)
    canvas.create_oval(cx - r_lim_xw, cy - r_lim_xw, cx + r_lim_xw, cy + r_lim_xw, outline=lim_color, dash=(5, 3), width=1.5)

    # Compass degree ticks (5° / 10° / 30°) + interior cardinal & azimuth labels cleanly outside runway
    lbl_pt = 9 if radius < 102 else 10
    cardinals = {0: "N", 90: "E", 180: "S", 270: "W"}
    for deg in range(0, 360, 5):
        rad = math.radians(deg)
        is_major = deg % 30 == 0
        is_med = deg % 10 == 0
        tick_len = 7.5 if is_major else (4.5 if is_med else 2.2)
        r_out = radius
        r_in = radius - tick_len
        x1, y1 = cx + math.sin(rad) * r_in, cy - math.cos(rad) * r_in
        x2, y2 = cx + math.sin(rad) * r_out, cy - math.cos(rad) * r_out
        tick_col = pal.accent_cyan if deg in cardinals else (pal.compass_stroke if is_med else pal.border)
        canvas.create_line(x1, y1, x2, y2, fill=tick_col, width=2.0 if is_major else (1.2 if is_med else 0.8))

        if is_major:
            txt = cardinals.get(deg, f"{deg // 10:02d}")
            tx, ty = cx + math.sin(rad) * (radius - 15.0), cy - math.cos(rad) * (radius - 15.0)
            txt_col = pal.metar_amber if deg == 0 else (pal.accent_cyan if deg in cardinals else pal.text_primary)
            canvas.create_text(tx, ty, text=txt, fill=txt_col, font=(UI_FONT, lbl_pt + (1 if deg in cardinals else 0), "bold"))

    # Variable wind sector wedge
    if weather and weather.wind.var_from_deg is not None and weather.wind.var_to_deg is not None:
        start_deg = 90 - weather.wind.var_to_deg
        extent = (weather.wind.var_to_deg - weather.wind.var_from_deg) % 360
        canvas.create_arc(
            cx - r_inner, cy - r_inner, cx + r_inner, cy + r_inner,
            start=start_deg, extent=extent, style=tk.PIESLICE,
            fill=pal.button_active_bg, outline=pal.wind_arrow, width=1.6, dash=(4, 3),
        )

    # ── 2. Realistic Aviation Runway Graphic (cleanly clear of N/S numerals) ─
    r_rad = math.radians(r_hdg1)
    dx, dy = math.sin(r_rad), -math.cos(r_rad)
    px, py = -dy, dx

    c_len = math.sqrt(max(80.0, r_plot * r_plot - min(r_lim_xw * 0.9, r_plot * 0.85) ** 2))
    for side in (-1.0, 1.0):
        ox, oy = px * r_lim_xw * side, py * r_lim_xw * side
        canvas.create_line(
            cx + ox - dx * c_len, cy + oy - dy * c_len,
            cx + ox + dx * c_len, cy + oy + dy * c_len,
            fill=lim_color, dash=(3, 4), width=1.1,
        )

    r_len = r_inner * 0.81
    r_half_w = max(10.0, radius * 0.12)
    sh_hw = r_half_w + 2.5
    sh_len = r_len + 2.0
    sh_poly = [
        cx + dx * sh_len + px * sh_hw, cy + dy * sh_len + py * sh_hw,
        cx - dx * sh_len + px * sh_hw, cy - dy * sh_len + py * sh_hw,
        cx - dx * sh_len - px * sh_hw, cy - dy * sh_len - py * sh_hw,
        cx + dx * sh_len - px * sh_hw, cy + dy * sh_len - py * sh_hw,
    ]
    canvas.create_polygon(*sh_poly, fill=pal.surface, outline=pal.border, width=1.0)

    poly = [
        cx + dx * r_len + px * r_half_w, cy + dy * r_len + py * r_half_w,
        cx - dx * r_len + px * r_half_w, cy - dy * r_len + py * r_half_w,
        cx - dx * r_len - px * r_half_w, cy - dy * r_len - py * r_half_w,
        cx + dx * r_len - px * r_half_w, cy + dy * r_len - py * r_half_w,
    ]
    canvas.create_polygon(*poly, fill=pal.runway_fill, outline=pal.runway_stroke, width=2.0)

    # Zebra threshold piano keys
    for end_sign in (-1.0, 1.0):
        t_outer = end_sign * r_len * 0.95
        t_inner = end_sign * r_len * 0.84
        for stripe_off in (-0.64, -0.32, 0.0, 0.32, 0.64):
            soff = stripe_off * r_half_w
            canvas.create_line(
                cx + dx * t_outer + px * soff, cy + dy * t_outer + py * soff,
                cx + dx * t_inner + px * soff, cy + dy * t_inner + py * soff,
                fill=pal.runway_stroke, width=1.6,
            )

    # Dashed runway centerline
    canvas.create_line(
        cx - dx * (r_len * 0.56), cy - dy * (r_len * 0.56),
        cx + dx * (r_len * 0.56), cy + dy * (r_len * 0.56),
        fill=pal.border_strong, dash=(6, 5), width=1.5,
    )

    # Cyan approach landing arrow cleanly outside approach threshold
    arr_sx, arr_sy = cx - dx * (r_len * 1.15), cy - dy * (r_len * 1.15)
    arr_ex, arr_ey = cx - dx * (r_len * 0.97), cy - dy * (r_len * 0.97)
    canvas.create_line(arr_sx, arr_sy, arr_ex, arr_ey, fill=pal.accent_cyan, width=2.6, arrow=tk.LAST, arrowshape=(7, 9, 3.5))

    # Real-world aviation threshold markings:
    # r_des1 (selected landing/takeoff course r_hdg1) is painted at the approach threshold (cx - dx, cy - dy),
    # while reciprocal r_des2 is painted at the opposite end (cx + dx, cy + dy).
    rwy_lbl_pt = max(9, lbl_pt)
    ax_lbl, ay_lbl = cx - dx * (r_len * 0.67), cy - dy * (r_len * 0.67)
    ox_lbl, oy_lbl = cx + dx * (r_len * 0.67), cy + dy * (r_len * 0.67)
    pill_hw = max(14.0, len(r_des1) * 4.5 + 4.0)
    pill_hh = max(9.0, rwy_lbl_pt * 0.85)
    canvas.create_rectangle(
        ax_lbl - pill_hw, ay_lbl - pill_hh, ax_lbl + pill_hw, ay_lbl + pill_hh,
        fill=pal.field_bg, outline=pal.accent_cyan, width=1.4,
    )
    canvas.create_text(ax_lbl, ay_lbl, text=r_des1, fill=pal.accent_cyan, font=(UI_FONT, rwy_lbl_pt, "bold"))
    canvas.create_text(ox_lbl, oy_lbl, text=r_des2, fill=pal.text_secondary, font=(UI_FONT, max(8, rwy_lbl_pt - 1), "bold"))

    # ── 3. Symmetrical 4-Corner Telemetry Cards ───────────────────────────────
    badge_w = 72 if cw < 290 else 78
    badge_h = 46 if ch < 250 else 50
    if weather is None or calc is None:
        draw_corner_badge(canvas, 6, 5, 6 + badge_w, 5 + badge_h, "--", pick(lang, "Бок.", "XW", "Gapd."), False, pal.text_muted, pal.text_secondary, pal.field_bg, pal.border, pal.border)
        draw_corner_badge(canvas, cw - 6 - badge_w, 5, cw - 6, 5 + badge_h, "--", pick(lang, "Вст.", "HW", "Garş."), False, pal.text_muted, pal.text_secondary, pal.field_bg, pal.border, pal.border)
        draw_corner_badge(canvas, 6, ch - 5 - badge_h, 6 + badge_w, ch - 5, "WAIT", f"LIM {int(lim_xw)}", True, pal.text_muted, pal.text_secondary, pal.field_bg, pal.border, pal.border)
        draw_corner_badge(canvas, cw - 6 - badge_w, ch - 5 - badge_h, cw - 6, ch - 5, "--", pick(lang, "КСц", "BA/MU", "KSs"), True, pal.text_muted, pal.text_secondary, pal.field_bg, pal.border, pal.border)
        draw_center_wind_box(canvas, pal, cx, cy, radius, "---°", f"-- {wind_unit.label(lang)}", pal.metar_amber, pal.text_muted, pal.border_strong, pal.border_strong)
        return None

    hw_val = UnitConverter.wind_from_knots(calc.headwind_kt, wind_unit)
    xw_val = UnitConverter.wind_from_knots(calc.crosswind_kt, wind_unit)
    xw_str = f"{xw_val:.1f}"
    hw_str = f"-{abs(hw_val):.1f}" if calc.is_tailwind else f"{abs(hw_val):.1f}"
    hw_col = pal.negative_red if calc.is_tailwind else pal.positive_green

    draw_corner_badge(
        canvas, 6, 5, 6 + badge_w, 5 + badge_h,
        xw_str,
        pick(lang, "Бок.!", "XW!", "Gapd.!") if xw_breach else pick(lang, "Бок.", "XW", "Gapd."),
        False,
        pal.negative_red if xw_breach else pal.text_primary,
        pal.negative_red if xw_breach else pal.text_secondary,
        pal.field_bg,
        pal.negative_red if xw_breach else pal.border_strong,
        lim_color,
    )
    draw_corner_badge(
        canvas, cw - 6 - badge_w, 5, cw - 6, 5 + badge_h,
        hw_str,
        pick(lang, "Поп.", "TW", "Arka") if calc.is_tailwind else pick(lang, "Вст.", "HW", "Garş."),
        False,
        pal.negative_red if calc.is_tailwind else pal.text_primary,
        pal.text_secondary,
        pal.field_bg,
        pal.negative_red if calc.is_tailwind else pal.border_strong,
        hw_col,
    )

    badge_txt = "LIMIT!" if (xw_breach or w_breach) else ("WARN" if xw_caution else "SAFE")
    lim_disp = UnitConverter.wind_from_knots(lim_xw, wind_unit)
    draw_corner_badge(
        canvas, 6, ch - 5 - badge_h, 6 + badge_w, ch - 5,
        badge_txt,
        f"LIM {lim_disp:.0f}{wind_unit.label(lang)}",
        True,
        lim_color,
        pal.text_secondary,
        pal.field_bg,
        lim_color if (xw_breach or w_breach) else pal.border_strong,
        lim_color,
    )

    ksc_txt = f"{weather.friction_coeff:.2f}" if weather.friction_coeff is not None else (f"R{weather.rwycc}" if weather.rwycc is not None else "--")
    ksc_col = pal.positive_green if (weather.friction_coeff is not None and weather.friction_coeff >= 0.40) else (pal.negative_red if weather.friction_coeff is not None else pal.text_primary)
    draw_corner_badge(
        canvas, cw - 6 - badge_w, ch - 5 - badge_h, cw - 6, ch - 5,
        ksc_txt,
        pick(lang, "КСц", "BA/MU", "KSs"),
        True,
        ksc_col,
        pal.text_secondary,
        pal.field_bg,
        pal.border_strong,
        ksc_col if weather.friction_coeff is not None else pal.border_strong,
    )

    # ── 4. Wind Vector Decomposition + Rim Azimuth Pip + Wind Arrow ──────────
    px_per_kt = r_plot / scale_max
    if weather.wind.direction_deg is not None and weather.wind.speed_kt > 0:
        angle_diff = math.radians(weather.wind.direction_deg - r_hdg1)
        v_tot = min(r_plot * 0.96, weather.wind.speed_kt * px_per_kt)
        v_hw_px = v_tot * math.cos(angle_diff)
        v_xw_px = v_tot * math.sin(angle_diff)
        hx = cx + dx * v_hw_px
        hy = cy + dy * v_hw_px

        w_rad = math.radians(weather.wind.direction_deg)
        wx, wy = math.sin(w_rad), -math.cos(w_rad)
        px_w, py_w = -wy, wx
        tx_w, ty_w = cx + wx * v_tot, cy + wy * v_tot

        canvas.create_line(tx_w, ty_w, hx, hy, fill=lim_color, dash=(4, 3), width=1.7)
        hw_col_vec = pal.negative_red if calc.is_tailwind else pal.positive_green
        if abs(v_hw_px) >= 4.0:
            canvas.create_line(hx, hy, cx, cy, arrow=tk.LAST, arrowshape=(7, 9, 3), fill=hw_col_vec, width=2.5)

        lx_end = cx - px * v_xw_px
        ly_end = cy - py * v_xw_px
        if abs(v_xw_px) >= 4.0:
            canvas.create_line(cx, cy, lx_end, ly_end, arrow=tk.LAST, arrowshape=(9, 12, 4), fill=lim_color, width=3.0)

        if weather.wind.gust_kt and weather.wind.gust_kt > weather.wind.speed_kt:
            v_gst = min(r_plot * 1.0, weather.wind.gust_kt * px_per_kt)
            gx, gy = cx + wx * v_gst, cy + wy * v_gst
            canvas.create_line(gx, gy, tx_w, ty_w, fill=pal.negative_red if w_breach else pal.metar_amber, dash=(4, 2), width=3.0)

        arrow_color = pal.negative_red if w_breach else pal.wind_arrow
        tip_r = radius - 3.0
        base_r = radius + 6.0
        rim_poly = [
            cx + wx * tip_r, cy + wy * tip_r,
            cx + wx * base_r + px_w * 5.0, cy + wy * base_r + py_w * 5.0,
            cx + wx * base_r - px_w * 5.0, cy + wy * base_r - py_w * 5.0,
        ]
        canvas.create_polygon(*rim_poly, fill=arrow_color, outline=pal.field_bg, width=1.1)

        outer_tip = r_inner - 2.0
        inner_tip = max(r_inner * 0.54, 48.0)
        ax_s, ay_s = cx + wx * outer_tip, cy + wy * outer_tip
        ax_e, ay_e = cx + wx * inner_tip, cy + wy * inner_tip
        canvas.create_line(ax_s, ay_s, ax_e, ay_e, arrow=tk.LAST, arrowshape=(13, 16, 5.5), fill=pal.field_bg, width=6.2)
        canvas.create_line(ax_s, ay_s, ax_e, ay_e, arrow=tk.LAST, arrowshape=(12, 15, 5.0), fill=arrow_color, width=4.4)
    elif weather.wind.is_variable:
        canvas.create_oval(cx - r_inner * 0.76, cy - r_inner * 0.76, cx + r_inner * 0.76, cy + r_inner * 0.76, outline=pal.wind_arrow, width=2.2, dash=(6, 5))

    # ── 5. Crystal-Clear Center Wind Readout Card ─────────────────────────────
    spd_txt = UnitConverter.format_wind_speed(weather.wind.speed_kt, wind_unit)
    dir_txt = "VRB" if weather.wind.is_variable else (
        pick(lang, "Штиль", "Calm", "Ýuwaş")
        if (weather.wind.speed_kt == 0 and weather.wind.direction_deg is None)
        else (f"{weather.wind.direction_deg:03d}°" if weather.wind.direction_deg is not None else "---°")
    )
    gst_txt = f" G{UnitConverter.format_wind_speed(weather.wind.gust_kt, wind_unit)}" if weather.wind.gust_kt else ""
    bot_txt = f"{spd_txt}{gst_txt} {wind_unit.label(lang)}"
    draw_center_wind_box(
        canvas,
        pal,
        cx,
        cy,
        radius,
        dir_txt,
        bot_txt,
        pal.negative_red if (w_breach or xw_breach) else pal.metar_amber,
        pal.negative_red if w_breach else (pal.metar_amber if weather.wind.gust_kt else pal.text_primary),
        pal.negative_red if (w_breach or xw_breach) else pal.border_strong,
        pal.negative_red if (w_breach or xw_breach) else pal.metar_amber,
    )

    draw_wind_rose_anim(canvas, pal, alert_cfg, weather, r_des1, r_hdg1, anim_phase)
    return calc


def draw_wind_rose_anim(
    canvas: tk.Canvas,
    pal: ThemePalette,
    alert_cfg: AlertConfig,
    weather: Optional[DecodedWeather],
    r_des1: str,
    r_hdg1: int,
    anim_phase: float,
) -> None:
    canvas.delete("anim")
    if not weather:
        return
    _cw, _ch, cx, cy, radius = compute_rose_geometry(canvas, r_hdg1)
    lim_xw = max(5.0, float(alert_cfg.max_crosswind_kt))
    lim_w = max(10.0, float(alert_cfg.max_wind_kt))
    peak_kt = float(max(weather.wind.speed_kt, weather.wind.gust_kt or 0))
    scale_max = max(lim_w * 1.1, lim_xw * 1.35, peak_kt * 1.15, 25.0)
    r_inner = max(54.0, radius - 25.0)
    r_plot = max(46.0, r_inner * 0.84)
    px_per_kt = r_plot / scale_max
    calc = calculate_runway_components(r_des1, r_hdg1, weather.wind)
    gust_xw = 0.0
    if weather.wind.gust_kt:
        if weather.wind.is_variable or weather.wind.direction_deg is None:
            gust_xw = float(weather.wind.gust_kt)
        else:
            gust_xw = abs(float(weather.wind.gust_kt) * math.sin(math.radians(weather.wind.direction_deg - r_hdg1)))
    peak_xw = max(calc.crosswind_kt, gust_xw)
    xw_breach = bool(alert_cfg.enabled and peak_xw > lim_xw + 0.05)
    w_breach = bool(alert_cfg.enabled and peak_kt > lim_w)
    xw_caution = bool(alert_cfg.enabled and not xw_breach and peak_xw >= lim_xw * 0.75)
    lim_color = pal.negative_red if (xw_breach or w_breach) else (pal.metar_amber if xw_caution else pal.positive_green)

    if xw_breach or w_breach:
        pulse = 0.5 + 0.5 * math.sin(anim_phase * 2.0 * math.pi)
        halo_r = radius + 2.0 + 3.0 * pulse
        canvas.create_oval(
            cx - halo_r, cy - halo_r, cx + halo_r, cy + halo_r,
            outline=pal.negative_red, width=2.4, tags="anim",
        )

    if weather.wind.direction_deg is not None and weather.wind.speed_kt > 0:
        w_rad = math.radians(weather.wind.direction_deg)
        wx, wy = math.sin(w_rad), -math.cos(w_rad)
        outer_tip = r_inner - 4.0
        inner_tip = max(r_inner * 0.54, 48.0)
        for k in range(3):
            t = (anim_phase + k / 3.0) % 1.0
            rr = outer_tip - (outer_tip - inner_tip) * t
            px_m = cx + wx * rr
            py_m = cy + wy * rr
            dot_r = 3.2 - 0.9 * t
            canvas.create_oval(px_m - dot_r, py_m - dot_r, px_m + dot_r, py_m + dot_r, fill="#FFFFFF", outline=pal.wind_arrow, width=1.5, tags="anim")

        r_rad = math.radians(r_hdg1)
        dx, dy = math.sin(r_rad), -math.cos(r_rad)
        px_r, py_r = -dy, dx
        v_xw_px = min(r_plot * 0.96, weather.wind.speed_kt * px_per_kt) * math.sin(math.radians(weather.wind.direction_deg - r_hdg1))
        if abs(v_xw_px) >= 4.0:
            ax = cx - px_r * (v_xw_px * anim_phase)
            ay = cy - py_r * (v_xw_px * anim_phase)
            canvas.create_oval(ax - 3.2, ay - 3.2, ax + 3.2, ay + 3.2, fill=lim_color, outline="#FFFFFF", width=1.1, tags="anim")
    elif weather.wind.is_variable:
        pr = r_inner * (0.48 + 0.28 * anim_phase)
        canvas.create_oval(cx - pr, cy - pr, cx + pr, cy + pr, outline=pal.wind_arrow, width=1.8, tags="anim")

    canvas.tag_raise("wind_center_box")
