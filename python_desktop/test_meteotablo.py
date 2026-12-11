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
from meteo_models import (
    AUTHOR_EMAIL,
    AUTHOR_HANDLE,
    AUTHOR_NAME,
    AirportCatalog,
    AlertConfig,
    AlertSeverity,
    AppLanguage,
    COPYRIGHT_LINE,
    FlightCategory,
    NotamSeverity,
    ProxyMode,
    ServerConfig,
    WeatherNotification,
    WindSpeedUnit,
    author_ownership_notice,
)
from meteo_network import (
    HttpRouteExecutor,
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

        main_src = (Path(__file__).resolve().parent / "meteotablo.py").read_text(encoding="utf-8")
        self.assertNotIn("VoiceInputDialog", main_src)
        self.assertNotIn("_open_voice", main_src)
        self.assertNotIn("src_footer_lbl", main_src)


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

    def test_state_storage_roundtrip(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            st = StateStorage(Path(tmp))
            payload = {"current_icao": "UTAM", "auto_refresh_sec": 20, "favorites": ["UTAM", "UTAA"]}
            st.save(payload)
            loaded = st.load()
            self.assertEqual(loaded["current_icao"], "UTAM")
            self.assertEqual(loaded["auto_refresh_sec"], 20)
            self.assertEqual(loaded["favorites"], ["UTAM", "UTAA"])


if __name__ == "__main__":
    unittest.main()
