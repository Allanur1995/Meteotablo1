"""
Unit & Local Integration Tests for Meteotablo Python Desktop Edition.
Run: python3 -m unittest discover -s python_desktop -p "test_*.py" -v
"""
from __future__ import annotations

from http.server import BaseHTTPRequestHandler, HTTPServer
import json
import os
import sys
import tempfile
import threading
import unittest
from pathlib import Path

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from meteo_domain import (
    NotamFeedParser,
    SolarCalculator,
    UnitConverter,
    VoiceAerodromeAction,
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
    DecodedTokenSeverity,
    GlossaryCategory,
    MetarTafPlainDecoder,
    filter_glossary,
)
from meteo_models import (
    AUTHOR_EMAIL,
    AUTHOR_HANDLE,
    AUTHOR_NAME,
    AirportCatalog,
    AlertConfig,
    AlertSeverity,
    AppLanguage,
    CORE_TURKMEN_ICAOS,
    COPYRIGHT_LINE,
    FlightCategory,
    NotamSeverity,
    ProxyMode,
    ServerConfig,
    WeatherNotification,
    WindData,
    WindSpeedUnit,
    author_ownership_notice,
)
from meteo_network import (
    HttpRouteExecutor,
    MeteoRepository,
    StateStorage,
    UmasWdrClient,
    WindowsProxyDetector,
    decode_smart_bytes,
)


class TestMeteoDomainAndModels(unittest.TestCase):
    def test_utam_exact_coordinates_and_runways(self) -> None:
        utam = AirportCatalog.find_known("UTAM")
        self.assertIsNotNone(utam)
        assert utam is not None
        self.assertEqual(utam.coordinates_dms(), "N37.37.18 E061.53.48")
        self.assertEqual(utam.elevation_meters, 222)
        self.assertEqual(utam.runways[0].primary_designator, "35L")
        self.assertEqual(utam.runways[0].primary_heading_deg, 354)
        self.assertEqual(utam.runways[1].primary_designator, "35R")

        utaa = AirportCatalog.find_known("UTAA")
        self.assertIsNotNone(utaa)
        assert utaa is not None
        self.assertEqual(utaa.runways[0].primary_designator, "11R")
        self.assertEqual(utaa.runways[0].primary_heading_deg, 118)
        self.assertEqual(utaa.runways[0].reciprocal_designator, "29L")
        self.assertEqual(utaa.runways[0].reciprocal_heading_deg, 298)
        self.assertEqual(utaa.runways[1].primary_designator, "11L")
        self.assertEqual(utaa.runways[1].primary_heading_deg, 118)
        self.assertEqual(utaa.runways[1].reciprocal_designator, "29R")
        self.assertEqual(utaa.runways[1].reciprocal_heading_deg, 298)
        self.assertEqual(set(CORE_TURKMEN_ICAOS), {"UTAA", "UTAK", "UTAT", "UTAN", "UTAV", "UTAE", "UTAM"})

    def test_metar_taf_snowtam_and_runway_math(self) -> None:
        utam = AirportCatalog.find_or_default("UTAM")
        raw_metar = "METAR UTAM 041800Z 12014G24KT 2500 -RASN R35L/0900N BKN008 OVC015 04/02 Q1015 QFE988 R35L/290145="
        raw_taf = "TAF UTAM 041635Z 0418/0518 12012KT 6000 BKN012 TEMPO 0420/0502 1500 -RASN BKN005 PROB30 TEMPO 0502/0506 TSRA CB="
        dec = parse_metar_and_taf(raw_metar, raw_taf, utam, "TEST", AppLanguage.RU)

        self.assertEqual(dec.station_icao, "UTAM")
        self.assertEqual(dec.wind.direction_deg, 120)
        self.assertEqual(dec.wind.speed_kt, 14)
        self.assertEqual(dec.wind.gust_kt, 24)
        self.assertEqual(dec.visibility_meters, 2500)
        self.assertEqual(dec.ceiling_feet, 800)
        self.assertEqual(dec.qnh_hpa, 1015)
        self.assertEqual(dec.qfe_hpa, 988)
        self.assertEqual(dec.rvr_primary_meters, 900)
        self.assertEqual(dec.flight_category, FlightCategory.IFR)
        self.assertEqual(dec.snowtam_token, "R35L/290145")
        self.assertAlmostEqual(dec.friction_coeff or 0.0, 0.45, places=2)
        self.assertEqual(dec.rwycc, 5)

        calc = calculate_runway_components("35L", 354, dec.wind, dec.rvr_primary_meters)
        self.assertTrue(calc.is_tailwind)
        self.assertGreater(calc.crosswind_kt, 10.0)

        perf = compute_cloud_base_and_density_altitude(utam, dec)
        self.assertEqual(perf["cloud_base_m"], 250)
        self.assertIsNotNone(perf["density_alt_ft"])

        briefing = build_pilot_briefing(utam, dec, calc, AppLanguage.EN, WindSpeedUnit.KT)
        self.assertIn("UTAM", briefing)
        self.assertIn("Density Alt", briefing)

        timeline = parse_taf_timeline(raw_taf)
        self.assertGreaterEqual(len(timeline), 3)
        self.assertEqual(timeline[0]["kind"], "BASE")
        self.assertEqual(timeline[-1]["hazard"], "YES")

        dec_clrd = parse_metar_and_taf("METAR UTAM 090800Z 18008KT 6000 BR FEW100 SCT230 15/10 Q1009 R88/CLRD70 NOSIG=", "", utam, "WDR", AppLanguage.RU)
        self.assertEqual(dec_clrd.snowtam_token, "R88/CLRD70")
        self.assertAlmostEqual(dec_clrd.friction_coeff or 0.0, 0.70, places=2)
        self.assertEqual(dec_clrd.rwycc, 6)
        self.assertIn("BR", dec_clrd.weather_phenomena)
        self.assertIn("Дымка", dec_clrd.weather_phenomena)

        dec_br_en = parse_metar_and_taf("METAR UTAM 090800Z 18008KT 6000 BR Q1009=", "", utam, "WDR", AppLanguage.EN)
        self.assertEqual(dec_br_en.weather_phenomena, "BR · Mist")
        dec_br_tk = parse_metar_and_taf("METAR UTAM 090800Z 18008KT 6000 BR Q1009=", "", utam, "WDR", AppLanguage.TK)
        self.assertEqual(dec_br_tk.weather_phenomena, "BR · Ýeňil duman")
        self.assertIn("дождь со снегом", dec.weather_phenomena.lower())

        for lang_case, expected_phen in (
            (AppLanguage.RU, "Без явлений"),
            (AppLanguage.EN, "NSW"),
            (AppLanguage.TK, "Hadysa ýok"),
        ):
            dec_cavok = parse_metar_and_taf(
                "METAR UTAM 100600Z 24004KT 9999 FEW060CB BKN060 OVC100 07/03 Q1018 R88/CLRD70 NOSIG=",
                "",
                utam,
                "",
                lang_case,
            )
            self.assertEqual(dec_cavok.weather_phenomena, expected_phen)
            self.assertEqual(dec_cavok.qnh_hpa, 1018)
            self.assertEqual(dec_cavok.rwycc, 6)

    def test_unit_converter_and_solar(self) -> None:
        self.assertAlmostEqual(UnitConverter.convert_wind(10.0, "m/s", "kt"), 19.43844, places=3)
        self.assertAlmostEqual(UnitConverter.convert_pressure(1013.25, "hPa", "mmHg"), 760.0, places=0)
        self.assertAlmostEqual(UnitConverter.convert_length(1.0, "NM", "m"), 1852.0, places=2)
        self.assertAlmostEqual(UnitConverter.convert_temp(25.0, "°C", "°F"), 77.0, places=2)

        sun = SolarCalculator.calculate(37.621667, 61.896667)
        self.assertTrue(sun["sunrise"].endswith("Z"))
        self.assertTrue(sun["sunset"].endswith("Z"))
        self.assertIn("daylight", sun)
        self.assertIn("day_length", sun)
        self.assertEqual(sun["daylight"], sun["day_length"])

        km, brg = great_circle_km(37.6217, 61.8967, 37.9868, 58.3610)
        self.assertGreater(km, 300.0)
        self.assertTrue(260 <= brg <= 290)

    def test_author_brand_and_notices(self) -> None:
        self.assertEqual(AUTHOR_NAME, "Allanur Saparow")
        self.assertEqual(AUTHOR_HANDLE, "@Allanur1995")
        self.assertEqual(AUTHOR_EMAIL, "allanur.saparow9509@gmail.com")
        self.assertIn(AUTHOR_NAME, COPYRIGHT_LINE)
        self.assertIn(AUTHOR_HANDLE, COPYRIGHT_LINE)
        for lang in (AppLanguage.RU, AppLanguage.EN, AppLanguage.TK):
            notice = author_ownership_notice(lang)
            self.assertIn(AUTHOR_NAME, notice)
            self.assertIn(AUTHOR_HANDLE, notice)

    def test_notifications_and_alert_config_roundtrip(self) -> None:
        cfg = AlertConfig(
            enabled=True,
            max_wind_kt=30,
            max_crosswind_kt=18,
            min_visibility_m=2000,
            min_ceiling_ft=600,
            min_rvr_m=600,
            min_friction_coeff=0.40,
            notify_sound=False,
            notify_wind_change_kt=10,
            monitor_all_favorites=True,
        )
        cfg2 = AlertConfig.from_dict(cfg.to_dict())
        self.assertEqual(cfg2, cfg)

        notif = WeatherNotification(
            id="UTAM_1800Z_LIMIT",
            icao="UTAM",
            severity=AlertSeverity.CRITICAL,
            title="Limit Exceeded",
            summary="CROSSWIND 22.0kt > 18kt",
            obs_time_utc="18:00Z",
            created_utc="18:02Z",
            is_read=False,
        )
        notif2 = WeatherNotification.from_dict(notif.to_dict())
        self.assertEqual(notif2, notif)
        self.assertEqual(AlertSeverity.CRITICAL.label(AppLanguage.TK), "Howply")

        from meteo_models import APP_VERSION
        self.assertEqual(APP_VERSION, "2.5.0")

        main_src = (Path(__file__).resolve().parent / "meteotablo.py").read_text(encoding="utf-8")
        dialogs_src = (Path(__file__).resolve().parent / "meteo_dialogs.py").read_text(encoding="utf-8")
        self.assertNotIn("VoiceInputDialog", main_src)
        self.assertNotIn("_open_voice", main_src)
        self.assertNotIn("src_footer_lbl", main_src)
        self.assertNotIn("status_lbl", main_src)
        self.assertNotIn("+ 7 АП", main_src)
        self.assertIn("MetarTableDialog", main_src)
        self.assertIn("CrosswindBreakdownDialog", main_src)
        self.assertIn("seen_airports_btn", main_src)
        self.assertIn("_select_runway_slot", main_src)
        self.assertIn("class CrosswindBreakdownDialog", dialogs_src)
        self.assertIn("draw_wind_rose_dial", dialogs_src.split("def _build_crosswind_tab")[1].split("def _build_sun_tab")[0])
        tools_hub_src = dialogs_src.split("class ToolsHubDialog")[1].split("class NotificationsDialog")[0]
        self.assertNotIn("AUTHOR_HANDLE", tools_hub_src)
        self.assertNotIn("COPYRIGHT_LINE", tools_hub_src)

        calm = WindData(direction_deg=0, speed_kt=0)
        breeze = WindData(direction_deg=120, speed_kt=10)
        self.assertTrue(calm.is_calm)
        self.assertFalse(breeze.is_calm)

    def test_aviation_glossary_and_filters(self) -> None:
        self.assertGreaterEqual(len(AVIATION_GLOSSARY), 44)
        for entry in AVIATION_GLOSSARY:
            for lang in (AppLanguage.RU, AppLanguage.EN, AppLanguage.TK):
                self.assertTrue(entry.localized_title(lang))
                self.assertTrue(entry.localized_description(lang))

        ts_res = filter_glossary("TS", GlossaryCategory.DESCRIPTORS)
        self.assertTrue(any(e.code == "TS" and e.is_hazardous for e in ts_res))

        tk_res = filter_glossary("tupan", GlossaryCategory.ALL)
        self.assertGreaterEqual(len(tk_res), 1)

        cld_res = filter_glossary("CB", GlossaryCategory.CLOUDS)
        self.assertTrue(any("CB" in e.code and e.is_hazardous for e in cld_res))

    def test_metar_taf_plain_decoder_and_icons(self) -> None:
        utam = AirportCatalog.find_or_default("UTAM")
        raw_metar = "METAR UTAM 041800Z 25018G28KT 2500 +TSRA BKN005CB 04/02 Q1015 R35L/290145 WS ALL RWY="
        raw_taf = "TAF UTAM 041635Z 0418/0518 24014KT 6000 BKN012 TEMPO 0420/0502 0800 TSRA BKN004CB PROB30 TEMPO 0502/0506 FC="

        res_m = MetarTafPlainDecoder.decode_metar(raw_metar, utam, AppLanguage.RU)
        self.assertEqual(res_m.message_type, "METAR")
        self.assertGreaterEqual(len(res_m.items), 7)
        self.assertTrue(res_m.plain_summary_paragraph)
        by_code = {it.raw_code: it.severity for it in res_m.items}
        self.assertEqual(by_code["25018G28KT"], DecodedTokenSeverity.HAZARD)
        self.assertEqual(by_code["2500"], DecodedTokenSeverity.CAUTION)
        self.assertEqual(by_code["+TSRA"], DecodedTokenSeverity.HAZARD)
        self.assertEqual(by_code["BKN005CB"], DecodedTokenSeverity.HAZARD)
        self.assertEqual(by_code["WS ALL RWY"], DecodedTokenSeverity.HAZARD)

        res_t = MetarTafPlainDecoder.decode_taf(raw_taf, utam, AppLanguage.TK)
        self.assertEqual(res_t.message_type, "TAF")
        self.assertGreaterEqual(len(res_t.items), 7)
        self.assertTrue(any(it.severity == DecodedTokenSeverity.HAZARD for it in res_t.items))

        rep = MetarTafPlainDecoder.format_plain_text_report(raw_metar, raw_taf, utam, AppLanguage.EN)
        self.assertIn("METAR UTAM", rep)
        self.assertIn("TAF UTAM", rep)

        pkg_dir = Path(__file__).resolve().parent
        for asset in ("meteotablo_icon.png", "meteotablo_badge.png", "meteotablo_icon.ico"):
            p = pkg_dir / asset
            self.assertTrue(p.is_file(), f"Missing icon asset: {asset}")
            self.assertGreater(p.stat().st_size, 100)


class TestStaticUiConsistency(unittest.TestCase):
    def test_no_missing_solar_keys_float_highlight_or_non_bmp(self) -> None:
        import ast
        from meteo_models import ThemePalette

        pal_fields = set(ThemePalette.__dataclass_fields__.keys())
        sun_keys = set(SolarCalculator.calculate(37.621667, 61.896667).keys())
        pkg_dir = Path(__file__).resolve().parent

        for py_file in sorted(pkg_dir.glob("*.py")):
            src = py_file.read_text(encoding="utf-8")
            self.assertFalse(any(ord(ch) > 0xFFFF for ch in src), f"Non-BMP char in {py_file.name}")
            tree = ast.parse(src, filename=str(py_file))
            for node in ast.walk(tree):
                if isinstance(node, ast.Attribute):
                    if isinstance(node.value, ast.Name) and node.value.id == "pal":
                        self.assertIn(node.attr, pal_fields, f"{py_file.name}:{node.lineno}")
                    elif isinstance(node.value, ast.Attribute) and node.value.attr == "pal":
                        self.assertIn(node.attr, pal_fields, f"{py_file.name}:{node.lineno}")
                if isinstance(node, ast.Subscript) and isinstance(node.slice, ast.Constant) and isinstance(node.slice.value, str):
                    if isinstance(node.value, ast.Name) and node.value.id == "sun":
                        self.assertIn(node.slice.value, sun_keys, f"{py_file.name}:{node.lineno}")
                if isinstance(node, ast.keyword) and node.arg == "highlightthickness":
                    if isinstance(node.value, ast.Constant):
                        self.assertIsInstance(node.value.value, int, f"{py_file.name}:{node.lineno}")


class TestNotamAndVoiceParsers(unittest.TestCase):
    def test_aftn_and_json_notam_parser(self) -> None:
        utam = AirportCatalog.find_or_default("UTAM")
        raw_aftn = """
        <pre>
        (A0142/26 NOTAMR A0110/26
        Q) UTAA/QMRLC/IV/NBO/A/000/999/3737N06154E005
        A) UTAM B) 2612040600 C) 2612101800
        D) DAILY 0600-1200
        E) RWY 35R/17L CLSD DUE TO MAINT.)

        (A0999/26 NOTAMN
        Q) UTAA/QOBCE/IV/M/AE/000/010/3759N05822E005
        A) UTAA B) 2612040000 C) PERM
        E) CRANE ERECTED NEAR APRON)
        </pre>
        """
        only_utam = NotamFeedParser.parse_feed(raw_aftn, utam, "FAA", AppLanguage.EN, only_relevant=True)
        self.assertEqual(len(only_utam), 1)
        self.assertEqual(only_utam[0].id, "A0142/26")
        self.assertEqual(only_utam[0].severity, NotamSeverity.CRITICAL)
        self.assertIn("35R/17L", only_utam[0].affected_runways)

        raw_json = json.dumps([
            {
                "coreNOTAMData": {
                    "notam": {
                        "number": "A0200/26",
                        "location": "UTAM",
                        "text": "RWY 35L/17R PAPI U/S",
                        "effectiveStart": "2612050000",
                        "effectiveEnd": "2612060000",
                    }
                }
            }
        ])
        from_json = NotamFeedParser.parse_feed(raw_json, utam, "AWC", AppLanguage.RU, only_relevant=True)
        self.assertEqual(len(from_json), 1)
        self.assertEqual(from_json[0].id, "A0200/26")
        self.assertIn("35L/17R", from_json[0].affected_runways)

    def test_voice_command_parser(self) -> None:
        r1 = VoiceAerodromeCommandParser.parse("Alfa Mike Bravo open NOTAMs")
        self.assertIsNone(r1.resolved_icao)
        self.assertEqual(r1.action, VoiceAerodromeAction.OPEN_NOTAMS)

        r_utaa = VoiceAerodromeCommandParser.parse("Uniform Tango Alfa Alpha open NOTAMs")
        self.assertEqual(r_utaa.resolved_icao, "UTAA")
        self.assertEqual(r_utaa.action, VoiceAerodromeAction.OPEN_NOTAMS)

        r_utam = VoiceAerodromeCommandParser.parse("Uniform Tango Alfa Mike")
        self.assertEqual(r_utam.resolved_icao, "UTAM")
        self.assertEqual(r_utam.action, VoiceAerodromeAction.SWITCH_AIRPORT)

        r_city = VoiceAerodromeCommandParser.parse("Покажи погоду Ашхабад")
        self.assertEqual(r_city.resolved_icao, "UTAA")

        r_cmd = VoiceAerodromeCommandParser.parse("Mary open notam")
        self.assertEqual(r_cmd.resolved_icao, "UTAM")
        self.assertEqual(r_cmd.action, VoiceAerodromeAction.OPEN_NOTAMS)


class TestWdrNetworkAndProxyFallback(unittest.TestCase):
    def test_wdr_link_prioritization_and_extraction(self) -> None:
        html = """
        <html><body>
        <a href="/DATA/METEO/SATR10_041700">SATR10_041700</a>
        <a href="/DATA/METEO/SATR10_041800">SATR10_041800</a>
        <a href="/DATA/METEO/FTTR10_041635">FTTR10_041635</a>
        <a href="/OTHER/SATR99_041900">SATR99_041900</a>
        </body></html>
        """
        satr, fttr = UmasWdrClient.extract_satr_and_fttr_links(html, "http://217.174.229.206:8181/cgi-bin/wdr")
        self.assertEqual(len(satr), 3)
        self.assertEqual(len(fttr), 1)
        # /DATA/METEO/ prioritized over /OTHER/, and newer _041800 before _041700
        self.assertEqual(satr[0]["name"], "SATR10_041800")
        self.assertEqual(satr[1]["name"], "SATR10_041700")

        bulletin = """
        ZCZC
        METAR UTAM 041800Z 12004KT 6000 -RASN
          BKN005 04/02 Q1018=
        METAR UTAA 041800Z 09006KT CAVOK 08/01 Q1019=
        NNNN
        """
        m = UmasWdrClient.extract_weather_message(bulletin, "UTAM", "METAR")
        self.assertIsNotNone(m)
        assert m is not None
        self.assertIn("UTAM 041800Z", m)
        self.assertIn("Q1018=", m)
        self.assertNotIn("UTAA", m)

    def test_koi8r_smart_decoding_and_proxy_parser(self) -> None:
        sample = "Метеосводка Мары UTAM"
        raw_koi = sample.encode("koi8-r")
        self.assertEqual(decode_smart_bytes(raw_koi, "text/html"), sample)

        parsed = WindowsProxyDetector._parse_proxy_string("http=197.40.0.1:8080;https=197.40.0.1:8080")
        self.assertEqual(parsed, ("197.40.0.1", 8080))

    def test_corporate_proxy_403_falls_back_to_direct(self) -> None:
        # 1. Start a local target server returning 200 OK
        class TargetHandler(BaseHTTPRequestHandler):
            def do_POST(self) -> None:
                length = int(self.headers.get("Content-Length", "0") or 0)
                _ = self.rfile.read(length)
                body = b"<a href='/DATA/METEO/SATR_041800'>SATR_041800</a><pre>METAR UTAM 041800Z 12004KT CAVOK 12/02 Q1018=</pre>"
                self.send_response(200)
                self.send_header("Content-Type", "text/html; charset=utf-8")
                self.send_header("Content-Length", str(len(body)))
                self.end_headers()
                self.wfile.write(body)

            def log_message(self, format, *args) -> None:
                pass

        # 2. Start a mock corporate proxy returning 403 Forbidden (blocking non-80/443 port)
        class BlockingProxyHandler(BaseHTTPRequestHandler):
            def do_POST(self) -> None:
                msg = b"403 Blocked port by corporate proxy"
                self.send_response(403)
                self.send_header("Content-Length", str(len(msg)))
                self.end_headers()
                self.wfile.write(msg)

            def log_message(self, format, *args) -> None:
                pass

        target_srv = HTTPServer(("127.0.0.1", 0), TargetHandler)
        proxy_srv = HTTPServer(("127.0.0.1", 0), BlockingProxyHandler)
        t1 = threading.Thread(target=target_srv.serve_forever, daemon=True)
        t2 = threading.Thread(target=proxy_srv.serve_forever, daemon=True)
        t1.start()
        t2.start()
        try:
            t_port = target_srv.server_address[1]
            p_port = proxy_srv.server_address[1]
            cfg = ServerConfig(
                url=f"http://127.0.0.1:{t_port}/cgi-bin/wdr",
                proxy_mode=ProxyMode.HTTP,
                proxy_host="127.0.0.1",
                proxy_port=p_port,
                proxy_bypass_local=False,
                proxy_bypass_custom_server=False,
            )
            client = UmasWdrClient(HttpRouteExecutor())
            metar, _taf, logs, err = client.fetch_station("UTAM", cfg)
            self.assertIsNone(err)
            self.assertIsNotNone(metar)
            assert metar is not None
            self.assertIn("UTAM 041800Z", metar)
            self.assertTrue(any("HTTP 403" in ln for ln in logs))
            self.assertTrue(any("Direct (fallback)" in ln for ln in logs))
        finally:
            target_srv.shutdown()
            proxy_srv.shutdown()
            target_srv.server_close()
            proxy_srv.server_close()

    def test_wdr_batch_fetches_all_seven_turkmen_airports_simultaneously(self) -> None:
        from meteo_models import DataSourceMode

        satr_body = "\n".join([
            f"METAR {code} 101200Z 11012KT CAVOK 24/06 Q1016="
            for code in CORE_TURKMEN_ICAOS
        ]).encode("utf-8")
        fttr_body = "\n".join([
            f"TAF {code} 101100Z 1012/1112 11010KT CAVOK="
            for code in CORE_TURKMEN_ICAOS
        ]).encode("utf-8")

        class BatchWdrHandler(BaseHTTPRequestHandler):
            def do_POST(self) -> None:
                length = int(self.headers.get("Content-Length", "0") or 0)
                _ = self.rfile.read(length)
                body = (
                    b"<a href='/DATA/METEO/SATR10_101200'>SATR10_101200</a>"
                    b"<a href='/DATA/METEO/FTTR10_101100'>FTTR10_1100</a>"
                )
                self.send_response(200)
                self.send_header("Content-Type", "text/html; charset=utf-8")
                self.send_header("Content-Length", str(len(body)))
                self.end_headers()
                self.wfile.write(body)

            def do_GET(self) -> None:
                body = satr_body if "SATR" in self.path else fttr_body
                self.send_response(200)
                self.send_header("Content-Type", "text/plain; charset=utf-8")
                self.send_header("Content-Length", str(len(body)))
                self.end_headers()
                self.wfile.write(body)

            def log_message(self, format, *args) -> None:
                pass

        srv = HTTPServer(("127.0.0.1", 0), BatchWdrHandler)
        t = threading.Thread(target=srv.serve_forever, daemon=True)
        t.start()
        try:
            port = srv.server_address[1]
            cfg = ServerConfig(
                url=f"http://127.0.0.1:{port}/cgi-bin/wdr",
                proxy_mode=ProxyMode.DIRECT,
                source_mode=DataSourceMode.IP_ONLY,
            )
            repo = MeteoRepository()
            stations = [AirportCatalog.find_or_default(c) for c in CORE_TURKMEN_ICAOS]
            outcomes, _logs = repo.fetch_stations_batch(stations, cfg, AppLanguage.TK)
            for code in CORE_TURKMEN_ICAOS:
                self.assertIn(code, outcomes)
                oc = outcomes[code]
                self.assertIsNone(oc.error)
                self.assertIsNotNone(oc.weather)
                assert oc.weather is not None
                self.assertIn(code, oc.weather.raw_metar)
                self.assertIn(code, oc.weather.raw_taf)
        finally:
            srv.shutdown()
            srv.server_close()

    def test_state_storage_roundtrip(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            st = StateStorage(Path(tmp))
            payload = {
                "current_icao": "UTAM",
                "auto_refresh_sec": 20,
                "favorites": ["UTAM", "UTAA"],
                "seen_airports": ["UTAM", "UTAA", "UTAK"],
                "left_rwy_idx": 1,
                "right_rwy_idx": 0,
            }
            st.save(payload)
            loaded = st.load()
            self.assertEqual(loaded["current_icao"], "UTAM")
            self.assertEqual(loaded["auto_refresh_sec"], 20)
            self.assertEqual(loaded["favorites"], ["UTAM", "UTAA"])
            self.assertEqual(loaded["seen_airports"], ["UTAM", "UTAA", "UTAK"])
            self.assertEqual(loaded["left_rwy_idx"], 1)
            self.assertEqual(loaded["right_rwy_idx"], 0)


class TestWorldwideAirportsAndCrosswindWarnings(unittest.TestCase):
    def tearDown(self) -> None:
        AirportCatalog.clear_dynamic_for_test()

    def test_worldwide_airport_awc_parsing_presets_and_dynamic_persistence(self) -> None:
        vtbd = AirportCatalog.find_known("VTBD")
        self.assertIsNotNone(vtbd)
        assert vtbd is not None
        self.assertIn("Бангкок", vtbd.localized_city(AppLanguage.RU))
        self.assertEqual(len(vtbd.runways), 2)
        self.assertEqual(vtbd.runways[0].primary_designator, "03L")
        self.assertEqual(vtbd.runways[0].reciprocal_designator, "21R")

        # Presets like UTAA keep curated runways and Russian/Turkmen names
        utaa_unchanged = AirportCatalog.from_awc_dict(
            {
                "icaoId": "UTAA",
                "name": "ASHGABAT INTL",
                "lat": 37.98,
                "lon": 58.36,
                "elev": 211,
                "runways": [{"id": "12/30", "alignment": 120}],
            }
        )
        self.assertIsNotNone(utaa_unchanged)
        assert utaa_unchanged is not None
        self.assertEqual(utaa_unchanged.runways[0].primary_designator, "11R")
        self.assertEqual(utaa_unchanged.runways[0].primary_heading_deg, 118)

        # Arbitrary worldwide airport WIII (Jakarta)
        AirportCatalog.clear_dynamic_for_test()
        wiii = AirportCatalog.from_awc_dict(
            {
                "icaoId": "WIII",
                "name": "JAKARTA/SOEKARNO-HATTA INTL",
                "lat": -6.1256,
                "lon": 106.6558,
                "elev": 10,
                "runways": [
                    {"id": "07L/25R", "alignment": 70},
                    {"id": "07R/25L", "alignment": 71},
                    {"id": "06/24", "alignment": 60},
                ],
            }
        )
        self.assertIsNotNone(wiii)
        assert wiii is not None
        self.assertEqual(wiii.localized_city(AppLanguage.EN), "Jakarta (Soekarno-Hatta)")
        self.assertEqual(len(wiii.runways), 3)
        self.assertEqual(wiii.runways[0].primary_designator, "07L")
        self.assertEqual(wiii.runways[0].reciprocal_designator, "25R")
        self.assertEqual(wiii.runways[0].primary_heading_deg, 70)
        self.assertEqual(wiii.elevation_meters, 10)
        self.assertAlmostEqual(wiii.latitude, -6.1256, places=3)

        # Dynamic round-trip persistence
        exported = AirportCatalog.export_dynamic_dicts()
        AirportCatalog.clear_dynamic_for_test()
        self.assertIsNone(AirportCatalog.find_known("WIII"))
        AirportCatalog.load_dynamic_dicts(exported)
        reloaded = AirportCatalog.find_known("WIII")
        self.assertIsNotNone(reloaded)
        assert reloaded is not None
        self.assertEqual(len(reloaded.runways), 3)
        self.assertEqual(reloaded.elevation_meters, 10)

    def test_repository_enriches_worldwide_station_before_solar_and_qfe(self) -> None:
        from unittest.mock import patch
        from meteo_models import DataSourceMode
        from meteo_network import HttpResponseData

        AirportCatalog.clear_dynamic_for_test()
        repo = MeteoRepository()
        cfg = ServerConfig(proxy_mode=ProxyMode.DIRECT, source_mode=DataSourceMode.INTERNET_ONLY)

        airport_json = json.dumps([
            {
                "icaoId": "WIII",
                "name": "JAKARTA/SOEKARNO-HATTA INTL",
                "lat": -6.1256,
                "lon": 106.6558,
                "elev": 10,
                "runways": [
                    {"id": "07L/25R", "alignment": 70},
                    {"id": "07R/25L", "alignment": 71},
                ],
            }
        ])
        metar_json = json.dumps([
            {
                "icaoId": "WIII",
                "rawOb": "METAR WIII 150600Z 16018G28KT 8000 SCT020 30/24 Q1010",
                "lat": -6.1256,
                "lon": 106.6558,
                "elev": 10,
                "name": "JAKARTA/SOEKARNO-HATTA INTL",
            }
        ])
        taf_json = json.dumps([
            {
                "icaoId": "WIII",
                "rawTAF": "TAF WIII 150500Z 1506/1612 16014KT 9999 SCT025",
            }
        ])

        def fake_exec(url: str, _cfg: ServerConfig, **_kwargs) -> HttpResponseData:
            if "/api/data/airport" in url:
                return HttpResponseData(url, 200, b"", airport_json, "Direct", {})
            if "/api/data/metar" in url:
                return HttpResponseData(url, 200, b"", metar_json, "Direct", {})
            if "/api/data/taf" in url:
                return HttpResponseData(url, 200, b"", taf_json, "Direct", {})
            return HttpResponseData(url, 404, b"", "", "Direct", {})

        with patch.object(repo.executor, "execute_with_fallback", side_effect=fake_exec):
            placeholder = AirportCatalog.find_or_default("WIII")
            outcomes, _logs = repo.fetch_stations_batch([placeholder], cfg, AppLanguage.RU)

        oc = outcomes["WIII"]
        self.assertIsNotNone(oc.weather)
        self.assertIsNotNone(oc.resolved_station)
        assert oc.weather is not None
        assert oc.resolved_station is not None
        self.assertEqual(oc.resolved_station.city, "Jakarta (Soekarno-Hatta)")
        self.assertEqual(len(oc.resolved_station.runways), 2)
        self.assertEqual(oc.resolved_station.runways[0].primary_designator, "07L")

        # Verify sunrise/sunset uses Jakarta coordinates (-6.1256, 106.6558), NOT Mary (37.62, 61.89)
        expected_sun = SolarCalculator.calculate(-6.1256, 106.6558)
        mary_sun = SolarCalculator.calculate(37.621667, 61.896667)
        self.assertEqual(oc.weather.sunrise_utc, expected_sun["sunrise"])
        self.assertEqual(oc.weather.sunset_utc, expected_sun["sunset"])
        self.assertNotEqual(oc.weather.sunrise_utc, mary_sun["sunrise"])
        # QFE near sea level (10m) is ~1009 hPa, not Mary's 222m (~984 hPa)
        self.assertGreater(oc.weather.qfe_hpa or 0, 1005)

    def test_crosswind_warning_ui_elements_present_and_gust_aware(self) -> None:
        main_src = (Path(__file__).resolve().parent / "meteotablo.py").read_text(encoding="utf-8")
        rose_src = (Path(__file__).resolve().parent / "meteo_wind_rose.py").read_text(encoding="utf-8")
        self.assertIn("left_xw_warn", main_src)
        self.assertIn("right_xw_warn", main_src)
        self.assertIn("gust_xw", main_src)
        self.assertIn("gust_xw", rose_src)
        self.assertIn("xw_breach", rose_src)


if __name__ == "__main__":
    unittest.main()
