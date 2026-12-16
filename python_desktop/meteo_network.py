"""
Network, Windows Corporate Proxy Auto-Detection + Proxy/Direct Fallback,
UMAS /cgi-bin/wdr Client, Internet Aviation Weather & NOTAM Feeds,
Windows Speech Recognition Helper, and Persistent JSON Storage
for Meteotablo Python Desktop Edition.
"""
from __future__ import annotations

import base64
from collections import deque
from concurrent.futures import ThreadPoolExecutor, as_completed
from dataclasses import dataclass, field
from datetime import datetime, timedelta, timezone
import html as html_lib
import http.cookiejar
import json
import os
from pathlib import Path
import re
import ssl
import subprocess
import sys
import threading
import time
from typing import Callable, Deque, Dict, List, Optional, Tuple
import urllib.error
import urllib.parse
import urllib.request

from meteo_domain import (
    NotamFeedParser,
    compute_cloud_base_and_density_altitude,
    great_circle_km,
    parse_metar_and_taf,
)
from meteo_models import (
    AirportCatalog,
    AirportStation,
    AlertConfig,
    AppLanguage,
    CloudAltitudeUnit,
    CockpitThemeMode,
    DataSourceMode,
    DecodedWeather,
    FavoriteRunway,
    NotamNotice,
    PressureUnit,
    ProxyMode,
    ServerConfig,
    VisibilityUnit,
    WindSpeedUnit,
    pick,
)


USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Meteotablo-Desktop/2.5"
DEFAULT_CONNECT_TIMEOUT = 10.0


@dataclass
class WindHistoryPoint:
    timestamp_utc: str
    epoch_sec: float
    direction_deg: Optional[int]
    speed_kt: int
    gust_kt: Optional[int]
    qnh_hpa: Optional[int]
    visibility_m: Optional[int]
    raw_metar: str = ""

    def to_dict(self) -> dict:
        return {
            "timestamp_utc": self.timestamp_utc,
            "epoch_sec": self.epoch_sec,
            "direction_deg": self.direction_deg,
            "speed_kt": self.speed_kt,
            "gust_kt": self.gust_kt,
            "qnh_hpa": self.qnh_hpa,
            "visibility_m": self.visibility_m,
            "raw_metar": self.raw_metar,
        }

    @classmethod
    def from_dict(cls, d: dict) -> "WindHistoryPoint":
        return cls(
            timestamp_utc=str(d.get("timestamp_utc", "")),
            epoch_sec=float(d.get("epoch_sec", 0.0)),
            direction_deg=d.get("direction_deg"),
            speed_kt=int(d.get("speed_kt", 0)),
            gust_kt=d.get("gust_kt"),
            qnh_hpa=d.get("qnh_hpa"),
            visibility_m=d.get("visibility_m"),
            raw_metar=str(d.get("raw_metar", "")),
        )


class NetworkLogStore:
    def __init__(self, max_entries: int = 300) -> None:
        self._lock = threading.Lock()
        self._entries: Deque[str] = deque(maxlen=max_entries)

    def add(self, message: str) -> None:
        stamp = datetime.now(timezone.utc).strftime("%H:%M:%S")
        line = f"[{stamp}] {message}"
        with self._lock:
            self._entries.append(line)

    def extend(self, messages: List[str]) -> None:
        for m in messages:
            self.add(m)

    def snapshot(self) -> List[str]:
        with self._lock:
            return list(self._entries)

    def clear(self) -> None:
        with self._lock:
            self._entries.clear()


GLOBAL_LOGS = NetworkLogStore()


def _is_private_or_local_host(host: str) -> bool:
    h = host.strip().lower().strip("[]")
    if not h:
        return False
    if h in ("localhost", "127.0.0.1", "::1") or h.endswith(".local"):
        return True
    if h.startswith("127.") or h.startswith("10.") or h.startswith("192.168."):
        return True
    m = re.match(r"^172\.(\d+)\.", h)
    if m and 16 <= int(m.group(1)) <= 31:
        return True
    return False


class WindowsProxyDetector:
    """Detects system corporate HTTP/HTTPS proxies on Windows (Registry + WinHTTP + env) and Unix env."""

    @staticmethod
    def _parse_proxy_string(raw: str) -> Optional[Tuple[str, int]]:
        if not raw:
            return None
        s = raw.strip()
        # Handle "http=197.40.0.1:8080;https=197.40.0.1:8080"
        if "=" in s or ";" in s:
            parts = [p.strip() for p in re.split(r"[;\s]+", s) if p.strip()]
            chosen = None
            for prefix in ("http=", "https=", ""):
                for p in parts:
                    if prefix and p.lower().startswith(prefix):
                        chosen = p.split("=", 1)[1].strip()
                        break
                    if not prefix and "=" not in p:
                        chosen = p
                        break
                if chosen:
                    break
            if not chosen and parts:
                chosen = parts[0].split("=", 1)[-1].strip()
            s = chosen or ""
        if not s:
            return None
        if "://" not in s:
            s = "http://" + s
        parsed = urllib.parse.urlparse(s)
        host = parsed.hostname
        if not host:
            return None
        port = parsed.port or 8080
        return (host, int(port))

    @classmethod
    def _read_winreg_proxy(cls) -> Tuple[Optional[Tuple[str, int]], str, str]:
        if sys.platform != "win32":
            return (None, "", "")
        try:
            import winreg  # type: ignore
        except Exception:
            return (None, "", "")

        key_path = r"Software\Microsoft\Windows\CurrentVersion\Internet Settings"
        for hive in (winreg.HKEY_CURRENT_USER, winreg.HKEY_LOCAL_MACHINE):
            try:
                with winreg.OpenKey(hive, key_path) as key:
                    try:
                        enabled, _ = winreg.QueryValueEx(key, "ProxyEnable")
                    except FileNotFoundError:
                        enabled = 0
                    try:
                        server, _ = winreg.QueryValueEx(key, "ProxyServer")
                    except FileNotFoundError:
                        server = ""
                    try:
                        override, _ = winreg.QueryValueEx(key, "ProxyOverride")
                    except FileNotFoundError:
                        override = ""
                    try:
                        pac_url, _ = winreg.QueryValueEx(key, "AutoConfigURL")
                    except FileNotFoundError:
                        pac_url = ""

                    if int(enabled or 0) == 1 and server:
                        parsed = cls._parse_proxy_string(str(server))
                        if parsed:
                            return (parsed, str(override or ""), str(pac_url or ""))
                    if pac_url:
                        pac_proxy = cls._try_fetch_pac_proxy(str(pac_url))
                        if pac_proxy:
                            return (pac_proxy, str(override or ""), str(pac_url))
            except Exception:
                continue
        return (None, "", "")

    @classmethod
    def _try_fetch_pac_proxy(cls, pac_url: str) -> Optional[Tuple[str, int]]:
        if not pac_url or not pac_url.lower().startswith(("http://", "https://")):
            return None
        try:
            opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
            req = urllib.request.Request(pac_url, headers={"User-Agent": USER_AGENT})
            with opener.open(req, timeout=3.0) as resp:
                txt = resp.read(32768).decode("utf-8", errors="replace")
            m = re.search(r"\bPROXY\s+([A-Za-z0-9._-]+:\d{2,5})", txt, re.IGNORECASE)
            if m:
                return cls._parse_proxy_string(m.group(1))
        except Exception:
            pass
        return None

    @classmethod
    def _read_winhttp_proxy(cls) -> Tuple[Optional[Tuple[str, int]], str]:
        if sys.platform != "win32":
            return (None, "")
        try:
            proc = subprocess.run(
                ["netsh", "winhttp", "show", "proxy"],
                capture_output=True,
                timeout=3.0,
                creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
            )
            raw = proc.stdout or b""
            txt = ""
            for enc in ("utf-8", "cp866", "cp1251", "latin-1"):
                try:
                    txt = raw.decode(enc)
                    break
                except Exception:
                    continue
            for line in txt.splitlines():
                if ":" in line and ("proxy" in line.lower() or "прокси" in line.lower()):
                    val = line.split(":", 1)[1].strip()
                    if val and "direct" not in val.lower() and "прямой" not in val.lower():
                        parsed = cls._parse_proxy_string(val)
                        if parsed:
                            return (parsed, "")
        except Exception:
            pass
        return (None, "")

    @classmethod
    def detect_system_proxy(cls) -> Tuple[Optional[Tuple[str, int]], str]:
        # 1. Environment variables first
        for env_key in ("HTTPS_PROXY", "https_proxy", "HTTP_PROXY", "http_proxy", "ALL_PROXY", "all_proxy"):
            val = os.environ.get(env_key, "").strip()
            if val:
                parsed = cls._parse_proxy_string(val)
                if parsed:
                    no_proxy = os.environ.get("NO_PROXY") or os.environ.get("no_proxy") or ""
                    return (parsed, no_proxy)

        # 2. Windows Registry Internet Settings
        reg_proxy, override, _ = cls._read_winreg_proxy()
        if reg_proxy:
            return (reg_proxy, override)

        # 3. WinHTTP
        wh_proxy, wh_override = cls._read_winhttp_proxy()
        if wh_proxy:
            return (wh_proxy, wh_override)

        return (None, "")

    @classmethod
    def matches_bypass(cls, target_url: str, override: str, cfg: ServerConfig) -> bool:
        parsed = urllib.parse.urlparse(target_url)
        host = (parsed.hostname or "").strip().lower()
        if not host:
            return False

        if cfg.proxy_bypass_custom_server:
            srv_host = (urllib.parse.urlparse(ServerConfig_normalize_url(cfg.url)).hostname or "").strip().lower()
            if srv_host and host == srv_host:
                return True

        if cfg.proxy_bypass_local and _is_private_or_local_host(host):
            return True

        if override:
            for item in re.split(r"[;,\s]+", override.strip()):
                pat = item.strip().lower()
                if not pat:
                    continue
                if pat == "<local>" and ("." not in host or _is_private_or_local_host(host)):
                    return True
                regex = "^" + re.escape(pat).replace(r"\*", ".*").replace(r"\?", ".") + "$"
                if re.match(regex, host):
                    return True
        return False


def ServerConfig_normalize_url(raw_url: str) -> str:
    raw = (raw_url or "").strip()
    if not raw:
        return "http://217.174.229.206:8181/cgi-bin/wdr"
    if "://" not in raw:
        raw = "http://" + raw
    return raw


@dataclass
class HttpResponseData:
    final_url: str
    status_code: int
    raw_bytes: bytes
    text: str
    route_label: str
    headers: Dict[str, str] = field(default_factory=dict)


def decode_smart_bytes(raw: bytes, content_type: str = "") -> str:
    if not raw:
        return ""
    ct = (content_type or "").lower()
    if "koi8-r" in ct or "koi8_r" in ct:
        return raw.decode("koi8-r", errors="replace")
    if "windows-1251" in ct or "cp1251" in ct:
        return raw.decode("cp1251", errors="replace")
    if "utf-8" in ct or "utf8" in ct:
        return raw.decode("utf-8", errors="replace")

    head = raw[:512].decode("ascii", errors="ignore").lower()
    if "charset=koi8-r" in head or "koi8-r" in head:
        return raw.decode("koi8-r", errors="replace")
    if "charset=windows-1251" in head or "cp1251" in head:
        return raw.decode("cp1251", errors="replace")

    utf_txt = raw.decode("utf-8", errors="replace")
    repl = utf_txt.count("\ufffd")
    if repl == 0:
        return utf_txt

    koi_txt = raw.decode("koi8-r", errors="replace")
    cp_txt = raw.decode("cp1251", errors="replace")
    # Pick whichever yields more recognizable Russian Cyrillic or valid ASCII/HTML
    def cyr_score(s: str) -> int:
        return sum(1 for ch in s if "А" <= ch <= "я" or ch in "Ёё") - s.count("\ufffd") * 5

    return koi_txt if cyr_score(koi_txt) >= cyr_score(cp_txt) and cyr_score(koi_txt) > cyr_score(utf_txt) else utf_txt


class HttpRouteExecutor:
    """
    Executes HTTP/HTTPS requests with cookie persistence and resilient
    Proxy <-> Direct auto-fallback (handling corporate proxies that block
    non-80/443 ports like :8181 with 403/502/503/504 or ProxyAuth 407).
    """

    def __init__(self) -> None:
        self._lock = threading.Lock()
        self.cookie_jar = http.cookiejar.CookieJar()
        self.last_route: str = "Direct"
        self._route_cache: Dict[str, Optional[Tuple[str, int]]] = {}
        self._route_label_cache: Dict[str, str] = {}
        self._unverified_netlocs: set[str] = set()

    @staticmethod
    def _make_ssl_context(verified: bool) -> ssl.SSLContext:
        if not verified:
            ctx = ssl._create_unverified_context()
            return ctx
        try:
            import certifi  # type: ignore
            return ssl.create_default_context(cafile=certifi.where())
        except Exception:
            return ssl.create_default_context()

    def resolve_proxy_for_url(self, target_url: str, cfg: ServerConfig, force_mode: Optional[str] = None) -> Tuple[Optional[Tuple[str, int]], str]:
        if force_mode == "direct" or cfg.proxy_mode == ProxyMode.DIRECT and force_mode is None:
            return (None, "Direct")

        if force_mode == "http" or cfg.proxy_mode == ProxyMode.HTTP:
            host = cfg.proxy_host.strip()
            if host:
                if not force_mode and WindowsProxyDetector.matches_bypass(target_url, "", cfg):
                    return (None, "Direct (bypass)")
                return ((host, int(cfg.proxy_port or 8080)), f"HTTP Proxy {host}:{cfg.proxy_port}")

        if force_mode == "system" or cfg.proxy_mode == ProxyMode.SYSTEM:
            detected, override = WindowsProxyDetector.detect_system_proxy()
            if detected:
                if not force_mode and WindowsProxyDetector.matches_bypass(target_url, override, cfg):
                    return (None, "Direct (system bypass)")
                return (detected, f"System Proxy {detected[0]}:{detected[1]}")
            if cfg.proxy_host.strip():
                return ((cfg.proxy_host.strip(), int(cfg.proxy_port or 8080)), f"HTTP Proxy {cfg.proxy_host.strip()}:{cfg.proxy_port}")

        return (None, "Direct")

    def _build_opener(
        self,
        proxy: Optional[Tuple[str, int]],
        cfg: ServerConfig,
        verified_ssl: bool = True,
    ) -> urllib.request.OpenerDirector:
        ssl_ctx = self._make_ssl_context(verified_ssl)
        handlers: List[urllib.request.BaseHandler] = [
            urllib.request.HTTPCookieProcessor(self.cookie_jar),
            urllib.request.HTTPSHandler(context=ssl_ctx),
        ]
        if proxy is not None:
            host, port = proxy
            if cfg.proxy_username:
                u = urllib.parse.quote(cfg.proxy_username, safe="")
                p = urllib.parse.quote(cfg.proxy_password, safe="")
                proxy_url = f"http://{u}:{p}@{host}:{port}"
            else:
                proxy_url = f"http://{host}:{port}"
            handlers.append(urllib.request.ProxyHandler({"http": proxy_url, "https": proxy_url}))
        else:
            handlers.append(urllib.request.ProxyHandler({}))
        return urllib.request.build_opener(*handlers)

    def _single_request(
        self,
        url: str,
        method: str,
        data: Optional[bytes],
        headers: Dict[str, str],
        proxy: Optional[Tuple[str, int]],
        route_label: str,
        cfg: ServerConfig,
        timeout: float,
        logs: Optional[List[str]] = None,
    ) -> HttpResponseData:
        netloc = urllib.parse.urlparse(url).netloc.lower()
        with self._lock:
            use_verified = netloc not in self._unverified_netlocs
        attempts = [use_verified] + ([False] if use_verified and url.lower().startswith("https://") else [])

        req_headers = {"User-Agent": USER_AGENT, **headers}
        if proxy is not None and cfg.proxy_username:
            token = base64.b64encode(f"{cfg.proxy_username}:{cfg.proxy_password}".encode("utf-8")).decode("ascii")
            req_headers.setdefault("Proxy-Authorization", f"Basic {token}")

        last_err: Optional[Exception] = None
        for idx, ver in enumerate(attempts):
            opener = self._build_opener(proxy, cfg, verified_ssl=ver)
            req = urllib.request.Request(url, data=data, headers=req_headers, method=method)
            try:
                with opener.open(req, timeout=timeout) as resp:
                    raw = resp.read()
                    hdrs = {k.lower(): v for k, v in resp.headers.items()}
                    txt = decode_smart_bytes(raw, hdrs.get("content-type", ""))
                    eff_route = route_label + ("" if ver else " SSL")
                    with self._lock:
                        self.last_route = eff_route
                        if not ver:
                            self._unverified_netlocs.add(netloc)
                    return HttpResponseData(
                        final_url=resp.geturl() or url,
                        status_code=int(getattr(resp, "status", 200) or 200),
                        raw_bytes=raw,
                        text=txt,
                        route_label=eff_route,
                        headers=hdrs,
                    )
            except urllib.error.HTTPError as e:
                raw = e.read() if hasattr(e, "read") else b""
                hdrs = {k.lower(): v for k, v in (e.headers.items() if e.headers else [])}
                txt = decode_smart_bytes(raw, hdrs.get("content-type", ""))
                return HttpResponseData(
                    final_url=url,
                    status_code=int(e.code),
                    raw_bytes=raw,
                    text=txt,
                    route_label=route_label,
                    headers=hdrs,
                )
            except (ssl.SSLError, urllib.error.URLError) as e:
                last_err = e
                reason = getattr(e, "reason", e)
                is_ssl = isinstance(e, ssl.SSLError) or isinstance(reason, ssl.SSLError) or "CERTIFICATE_VERIFY_FAILED" in str(e).upper() or "SSL" in str(e).upper()
                if is_ssl and idx + 1 < len(attempts):
                    if logs is not None:
                        logs.append(f"SSL fallback ({netloc}) через {route_label}")
                    continue
                raise
        raise RuntimeError(str(last_err or "Request failed"))

    def execute_with_fallback(
        self,
        url: str,
        cfg: ServerConfig,
        method: str = "GET",
        data: Optional[bytes] = None,
        headers: Optional[Dict[str, str]] = None,
        timeout: float = DEFAULT_CONNECT_TIMEOUT,
        logs: Optional[List[str]] = None,
    ) -> HttpResponseData:
        req_headers = dict(headers or {})
        parsed_u = urllib.parse.urlparse(url)
        host_key = f"{parsed_u.scheme.lower()}://{parsed_u.netloc.lower()}|{cfg.proxy_mode.value}|{cfg.proxy_host}:{cfg.proxy_port}"

        primary_proxy, primary_label = self.resolve_proxy_for_url(url, cfg)
        routes: List[Tuple[Optional[Tuple[str, int]], str]] = []
        with self._lock:
            cached_pair = (self._route_cache[host_key], self._route_label_cache[host_key]) if host_key in self._route_cache else None
        if cached_pair is not None:
            routes.append(cached_pair)
        routes.append((primary_proxy, primary_label))

        if primary_proxy is not None:
            routes.append((None, "Direct (fallback)"))
        else:
            if cfg.proxy_host.strip():
                routes.append(((cfg.proxy_host.strip(), int(cfg.proxy_port or 8080)), f"HTTP Proxy {cfg.proxy_host.strip()}:{cfg.proxy_port} (fallback)"))
            sys_proxy, _ = WindowsProxyDetector.detect_system_proxy()
            if sys_proxy and (not cfg.proxy_host.strip() or sys_proxy != (cfg.proxy_host.strip(), int(cfg.proxy_port or 8080))):
                routes.append((sys_proxy, f"System Proxy {sys_proxy[0]}:{sys_proxy[1]} (fallback)"))

        # Deduplicate preserving order
        seen_proxies = set()
        unique_routes: List[Tuple[Optional[Tuple[str, int]], str]] = []
        for p, lbl in routes:
            if p not in seen_proxies:
                seen_proxies.add(p)
                unique_routes.append((p, lbl))

        best_error_resp: Optional[HttpResponseData] = None
        last_exc: Optional[Exception] = None

        for idx, (proxy, label) in enumerate(unique_routes):
            try:
                resp = self._single_request(url, method, data, req_headers, proxy, label, cfg, timeout, logs=logs)
                if 200 <= resp.status_code < 300:
                    with self._lock:
                        self._route_cache[host_key] = proxy
                        self._route_label_cache[host_key] = label
                    if idx > 0 and logs is not None:
                        logs.append(f"Маршрут сработал / Route OK: {label} (HTTP {resp.status_code})")
                    return resp

                proxy_block_codes = (403, 407, 502, 503, 504)
                is_proxy_blocked = proxy is not None and resp.status_code in proxy_block_codes
                if logs is not None:
                    logs.append(f"HTTP {resp.status_code} через {label}")
                if best_error_resp is None:
                    best_error_resp = resp
                if is_proxy_blocked or resp.status_code >= 500:
                    continue
                return resp
            except Exception as exc:
                last_exc = exc
                if logs is not None:
                    logs.append(f"{label} ошибка: {exc}")
                continue

        if best_error_resp is not None:
            return best_error_resp
        raise RuntimeError(str(last_exc or "Connection failed"))


class UmasWdrClient:
    """
    UMAS /cgi-bin/wdr client matching the full Python WDRData bulletin flow:
    POST -> extract SATR/SPTR & FTTR/FCTR links -> rank /DATA/METEO/ and newest _DDHHMM first ->
    GET bulletins -> extract METAR/SPECI/TAF/NIL/CNL.
    """

    def __init__(self, executor: Optional[HttpRouteExecutor] = None) -> None:
        self.executor = executor or HttpRouteExecutor()

    @staticmethod
    def is_wdr_url(url: str) -> bool:
        clean = ServerConfig_normalize_url(url).lower().rstrip("/")
        return "/cgi-bin/wdr" in clean or clean.endswith("/wdr")

    @staticmethod
    def resolve_wdr_url(url: str) -> str:
        norm = ServerConfig_normalize_url(url)
        if "/cgi-bin/wdr" in norm.lower():
            return norm
        return norm.rstrip("/") + "/cgi-bin/wdr"

    @staticmethod
    def _parse_stamp_epoch(name: str, now_utc: Optional[datetime] = None) -> float:
        m = re.search(r"_(\d{2})(\d{2})(\d{2})(?:\D|$)", name)
        if not m:
            return float("-inf")
        day, hour, minute = int(m.group(1)), int(m.group(2)), int(m.group(3))
        if not (1 <= day <= 31 and 0 <= hour <= 23 and 0 <= minute <= 59):
            return float("-inf")
        now = now_utc or datetime.now(timezone.utc)
        candidates: List[float] = []
        for delta_month in (-1, 0, 1):
            y = now.year
            mo = now.month + delta_month
            if mo < 1:
                mo += 12
                y -= 1
            elif mo > 12:
                mo -= 12
                y += 1
            try:
                dt = datetime(y, mo, day, hour, minute, tzinfo=timezone.utc)
                ts = dt.timestamp()
                if ts <= now.timestamp() + 3600.0:
                    candidates.append(ts)
            except ValueError:
                continue
        if not candidates:
            return float("-inf")
        return max(candidates)

    @classmethod
    def extract_satr_and_fttr_links(cls, html_text: str, base_url: str) -> Tuple[List[dict], List[dict]]:
        satr: List[dict] = []
        fttr: List[dict] = []
        now = datetime.now(timezone.utc)
        pattern = re.compile(r"""<a\b[^>]*href\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))[^>]*>""", re.IGNORECASE)
        for idx, m in enumerate(pattern.finditer(html_text)):
            href = (m.group(1) or m.group(2) or m.group(3) or "").strip()
            if not href or href.startswith("#") or href.lower().startswith("javascript:"):
                continue
            resolved = urllib.parse.urljoin(base_url, html_lib.unescape(href))
            name = resolved.split("?")[0].rstrip("/").split("/")[-1]
            upper = name.upper()
            upper_url = resolved.upper()
            is_data_meteo = "/DATA/METEO/" in upper_url
            stamp = cls._parse_stamp_epoch(name, now)
            item = {
                "name": name,
                "url": resolved,
                "order": idx,
                "stamp": stamp,
                "is_data_meteo": is_data_meteo,
            }
            if upper.startswith(("SATR", "SPTR", "SA")):
                satr.append(item)
            elif upper.startswith(("FTTR", "FCTR", "FT")):
                fttr.append(item)

        def sort_key(x: dict) -> Tuple[int, int, float, int]:
            has_stamp = 1 if x["stamp"] > float("-inf") else 0
            return (
                -int(x["is_data_meteo"]),
                -has_stamp,
                -x["stamp"] if has_stamp else 0.0,
                x["order"],
            )

        satr.sort(key=sort_key)
        fttr.sort(key=sort_key)
        return (satr, fttr)

    @staticmethod
    def prioritize_links_for_station(links: List[dict], icao: str) -> List[dict]:
        clean = icao.strip().upper()
        region = clean[:2] if len(clean) >= 2 else ""
        region_prefixes = {
            "UT": ("SATR", "SPTR", "FTTR", "FCTR", "Saut".upper()),
            "UU": ("SARU", "SPRU", "FTRU", "FCRU", "SAUU", "FTUU"),
            "UA": ("SAAK", "SAKZ", "FTKZ", "SATR", "FTTR"),
            "UB": ("SAAZ", "FTAZ"),
            "LT": ("SALT", "FTLT"),
            "OM": ("SAOM", "FTOM"),
        }.get(region, ())

        def key(x: dict) -> Tuple[int, int, float, int]:
            upper = x["name"].upper()
            has_region = 0 if (not region_prefixes or any(upper.startswith(p) for p in region_prefixes)) else 1
            has_stamp = 1 if x["stamp"] > float("-inf") else 0
            return (
                has_region,
                -int(x["is_data_meteo"]),
                -x["stamp"] if has_stamp else 0.0,
                x["order"],
            )

        return sorted(links, key=key)

    @staticmethod
    def _strip_html(raw: str) -> str:
        s = re.sub(r"<(br|p|/p|div|/div|tr|/tr|li|/li|pre|/pre)[^>]*>", "\n", raw, flags=re.IGNORECASE)
        s = re.sub(r"<[^>]+>", " ", s)
        s = html_lib.unescape(s)
        s = s.replace("\r\n", "\n").replace("\r", "\n")
        return re.sub(r"[ \t]+", " ", s)

    @classmethod
    def extract_weather_message(cls, raw_text: str, icao: str, kind: str) -> Optional[str]:
        plain = cls._strip_html(raw_text)
        clean_icao = icao.strip().upper()
        lines = [ln.strip() for ln in plain.splitlines()]

        if kind == "METAR":
            header_re = re.compile(rf"\b(METAR|SPECI)\s+(?:COR\s+)?{re.escape(clean_icao)}\b")
            compact_re = re.compile(rf"^{re.escape(clean_icao)}\s+\d{{6}}Z\b")
        else:
            header_re = re.compile(rf"\bTAF(?:\s+(?:AMD|COR))?\s+{re.escape(clean_icao)}\b")
            compact_re = re.compile(rf"^{re.escape(clean_icao)}\s+\d{{6}}Z\s+\d{{4}}/\d{{4}}\b")

        stop_re = re.compile(r"^(METAR|SPECI|TAF|SIGMET|AIRMET|ZCZC|NNNN|=+$)\b")
        candidates: List[str] = []

        # 1. Explicit headers & continuation until '=' or blank/new header
        n = len(lines)
        i = 0
        while i < n:
            ln = lines[i]
            m = header_re.search(ln)
            if not m and compact_re.match(ln):
                prefix = "TAF " if kind == "TAF" else "METAR "
                chunk = prefix + ln
            elif m:
                chunk = ln[m.start():].strip()
            else:
                i += 1
                continue

            parts = [chunk]
            j = i
            while "=" not in parts[-1] and j + 1 < n and len(parts) < 16:
                j += 1
                nxt = lines[j].strip()
                if not nxt:
                    break
                if stop_re.match(nxt) and not nxt.startswith("="):
                    break
                parts.append(nxt)
            joined = " ".join(parts)
            if "=" in joined:
                joined = joined.split("=", 1)[0].strip() + "="
            joined = re.sub(r"\s+", " ", joined).strip()
            if len(joined) >= 15:
                candidates.append(joined)
            i = j + 1

        if not candidates:
            return None
        # Prefer messages with full payload (avoid bare NIL if non-NIL exists)
        non_nil = [c for c in candidates if " NIL" not in c.upper()]
        pool = non_nil or candidates
        # Return latest timestamped / longest candidate
        return max(pool, key=lambda s: (len(s) >= 24, (re.search(r"\b(\d{6})Z\b", s) or [None, "000000"])[1], len(s)))

    def _post_login(self, wdr_url: str, cfg: ServerConfig, logs: List[str]) -> HttpResponseData:
        body = urllib.parse.urlencode({"user": cfg.username, "pass": cfg.password}).encode("utf-8")
        headers = {
            "Content-Type": "application/x-www-form-urlencoded",
            "Cache-Control": "no-cache, no-store, must-revalidate",
            "Pragma": "no-cache",
            "Referer": wdr_url,
        }
        return self.executor.execute_with_fallback(
            url=wdr_url,
            cfg=cfg,
            method="POST",
            data=body,
            headers=headers,
            timeout=DEFAULT_CONNECT_TIMEOUT,
            logs=logs,
        )

    def fetch_station(self, icao: str, cfg: ServerConfig) -> Tuple[Optional[str], Optional[str], List[str], Optional[str]]:
        logs: List[str] = []
        wdr_url = self.resolve_wdr_url(cfg.url)
        clean_icao = icao.strip().upper()
        try:
            post_resp = self._post_login(wdr_url, cfg, logs)
            logs.append(f"WDR POST -> HTTP {post_resp.status_code} ({post_resp.route_label}, {len(post_resp.text)} chars)")
            if not (200 <= post_resp.status_code < 300) or not post_resp.text.strip():
                return (None, None, logs, f"WDR HTTP {post_resp.status_code} ({post_resp.route_label})")

            satr, fttr = self.extract_satr_and_fttr_links(post_resp.text, post_resp.final_url)
            logs.append(f"WDR ссылки: SATR={len(satr)}, FTTR={len(fttr)}")

            found_metar = self.extract_weather_message(post_resp.text, clean_icao, "METAR")
            found_taf = self.extract_weather_message(post_resp.text, clean_icao, "TAF")

            visited = set()
            for link in self.prioritize_links_for_station(satr, clean_icao)[:18]:
                if link["url"] in visited:
                    continue
                visited.add(link["url"])
                resp = self.executor.execute_with_fallback(link["url"], cfg, headers={"Cache-Control": "no-cache"}, logs=logs)
                if 200 <= resp.status_code < 300 and resp.text.strip():
                    if not found_metar:
                        found_metar = self.extract_weather_message(resp.text, clean_icao, "METAR")
                    if not found_taf:
                        found_taf = self.extract_weather_message(resp.text, clean_icao, "TAF")
                    if found_metar:
                        logs.append(f"WDR METAR <- {link['name']}")
                        break

            if not found_taf:
                for link in self.prioritize_links_for_station(fttr, clean_icao)[:22]:
                    if link["url"] in visited:
                        continue
                    visited.add(link["url"])
                    resp = self.executor.execute_with_fallback(link["url"], cfg, headers={"Cache-Control": "no-cache"}, logs=logs)
                    if 200 <= resp.status_code < 300 and resp.text.strip():
                        found_taf = self.extract_weather_message(resp.text, clean_icao, "TAF")
                        if found_taf:
                            logs.append(f"WDR TAF <- {link['name']}")
                            break

            err = None
            if not found_metar and not found_taf:
                err = f"Сводка {clean_icao} не найдена на WDR ({len(satr)} SATR / {len(fttr)} FTTR)"
            return (found_metar, found_taf, logs, err)
        except Exception as exc:
            logs.append(f"WDR error: {exc}")
            return (None, None, logs, str(exc))

    def _merge_prioritized_links(self, links: List[dict], icaos: List[str], limit: int) -> List[dict]:
        merged: List[dict] = []
        seen_urls = set()
        # Interleave prioritized lists across requested regions so regional bulletins (e.g. SATR/FTTR) come first
        per_icao = [self.prioritize_links_for_station(links, code)[:limit] for code in icaos]
        max_len = max((len(lst) for lst in per_icao), default=0)
        for idx in range(max_len):
            for lst in per_icao:
                if idx < len(lst):
                    item = lst[idx]
                    u = item["url"]
                    if u not in seen_urls:
                        seen_urls.add(u)
                        merged.append(item)
                        if len(merged) >= limit:
                            return merged
        return merged

    def fetch_stations_batch(
        self,
        icaos: List[str],
        cfg: ServerConfig,
    ) -> Tuple[Dict[str, Tuple[Optional[str], Optional[str]]], List[str], Optional[str], str]:
        logs: List[str] = []
        targets = list(dict.fromkeys([c.strip().upper() for c in icaos if len(c.strip()) == 4]))
        results: Dict[str, Tuple[Optional[str], Optional[str]]] = {c: (None, None) for c in targets}
        if not targets:
            return (results, logs, None, self.executor.last_route)

        wdr_url = self.resolve_wdr_url(cfg.url)
        try:
            post_resp = self._post_login(wdr_url, cfg, logs)
            logs.append(f"WDR batch POST ({len(targets)} АП) -> HTTP {post_resp.status_code} ({post_resp.route_label}, {len(post_resp.text)} chars)")
            if not (200 <= post_resp.status_code < 300) or not post_resp.text.strip():
                return (results, logs, f"WDR HTTP {post_resp.status_code} ({post_resp.route_label})", post_resp.route_label)

            satr, fttr = self.extract_satr_and_fttr_links(post_resp.text, post_resp.final_url)
            logs.append(f"WDR batch ссылки: SATR={len(satr)}, FTTR={len(fttr)}")

            def _scan_text(txt: str) -> None:
                for code in targets:
                    cur_m, cur_t = results[code]
                    new_m = cur_m or self.extract_weather_message(txt, code, "METAR")
                    new_t = cur_t or self.extract_weather_message(txt, code, "TAF")
                    if new_m != cur_m or new_t != cur_t:
                        results[code] = (new_m, new_t)

            _scan_text(post_resp.text)

            visited = set()
            satr_pool = self._merge_prioritized_links(satr, targets, limit=24)
            for link in satr_pool:
                if all(results[c][0] is not None for c in targets):
                    break
                if link["url"] in visited:
                    continue
                visited.add(link["url"])
                resp = self.executor.execute_with_fallback(link["url"], cfg, headers={"Cache-Control": "no-cache"}, logs=logs)
                if 200 <= resp.status_code < 300 and resp.text.strip():
                    before = sum(1 for c in targets if results[c][0] is not None)
                    _scan_text(resp.text)
                    after = sum(1 for c in targets if results[c][0] is not None)
                    if after > before:
                        logs.append(f"WDR batch METAR <- {link['name']} (+{after - before}, всего {after}/{len(targets)})")

            if any(results[c][1] is None for c in targets):
                fttr_pool = self._merge_prioritized_links(fttr, targets, limit=24)
                for link in fttr_pool:
                    if all(results[c][1] is not None for c in targets):
                        break
                    if link["url"] in visited:
                        continue
                    visited.add(link["url"])
                    resp = self.executor.execute_with_fallback(link["url"], cfg, headers={"Cache-Control": "no-cache"}, logs=logs)
                    if 200 <= resp.status_code < 300 and resp.text.strip():
                        before_t = sum(1 for c in targets if results[c][1] is not None)
                        _scan_text(resp.text)
                        after_t = sum(1 for c in targets if results[c][1] is not None)
                        if after_t > before_t:
                            logs.append(f"WDR batch TAF <- {link['name']} (+{after_t - before_t}, всего {after_t}/{len(targets)})")

            found_cnt = sum(1 for c in targets if results[c][0] or results[c][1])
            err = None if found_cnt > 0 else f"Сводки не найдены на WDR ({len(satr)} SATR / {len(fttr)} FTTR)"
            return (results, logs, err, post_resp.route_label)
        except Exception as exc:
            logs.append(f"WDR batch error: {exc}")
            return (results, logs, str(exc), self.executor.last_route)

    def fetch_history_metars(self, icao: str, cfg: ServerConfig, limit_files: int = 12) -> Tuple[List[str], List[str]]:
        logs: List[str] = []
        results: List[str] = []
        wdr_url = self.resolve_wdr_url(cfg.url)
        clean_icao = icao.strip().upper()
        try:
            post_resp = self._post_login(wdr_url, cfg, logs)
            if not (200 <= post_resp.status_code < 300):
                return ([], logs)
            satr, _ = self.extract_satr_and_fttr_links(post_resp.text, post_resp.final_url)
            seen = set()
            for link in self.prioritize_links_for_station(satr, clean_icao)[:limit_files]:
                resp = self.executor.execute_with_fallback(link["url"], cfg, headers={"Cache-Control": "no-cache"}, logs=logs)
                if 200 <= resp.status_code < 300 and resp.text.strip():
                    msg = self.extract_weather_message(resp.text, clean_icao, "METAR")
                    if msg and msg not in seen:
                        seen.add(msg)
                        results.append(msg)
        except Exception as exc:
            logs.append(f"WDR history error: {exc}")
        return (results, logs)


class InternetWeatherClient:
    """Fetches public METAR, TAF, 24h history, and real-time NOTAM feeds."""

    def __init__(self, executor: Optional[HttpRouteExecutor] = None) -> None:
        self.executor = executor or HttpRouteExecutor()

    def fetch_awc_airports_batch(
        self,
        icaos: List[str],
        cfg: ServerConfig,
    ) -> Tuple[Dict[str, AirportStation], List[str]]:
        logs: List[str] = []
        targets = list(dict.fromkeys([c.strip().upper() for c in icaos if len(c.strip()) == 4]))
        out: Dict[str, AirportStation] = {}
        if not targets:
            return (out, logs)
        joined = ",".join(targets)
        try:
            url = f"https://aviationweather.gov/api/data/airport?ids={joined}&format=json"
            resp = self.executor.execute_with_fallback(url, cfg, logs=logs)
            if 200 <= resp.status_code < 300 and resp.text.strip().startswith("["):
                arr = json.loads(resp.text)
                if isinstance(arr, list):
                    for item in arr:
                        st = AirportCatalog.from_awc_dict(item)
                        if st is not None:
                            out[st.icao] = st
        except Exception as exc:
            logs.append(f"AWC airport meta err: {exc}")
        return (out, logs)

    def fetch_awc_metar_taf(
        self,
        station: AirportStation,
        cfg: ServerConfig,
        meta_out: Optional[Dict[str, dict]] = None,
    ) -> Tuple[Optional[str], Optional[str], str, List[str]]:
        logs: List[str] = []
        icao = station.icao.upper()
        raw_metar: Optional[str] = None
        raw_taf: Optional[str] = None
        source = "aviationweather.gov"

        # 1. AWC JSON METAR
        try:
            url = f"https://aviationweather.gov/api/data/metar?ids={icao}&format=json&hours=2"
            resp = self.executor.execute_with_fallback(url, cfg, logs=logs)
            if 200 <= resp.status_code < 300 and resp.text.strip().startswith("["):
                arr = json.loads(resp.text)
                if isinstance(arr, list) and arr and isinstance(arr[0], dict):
                    raw_metar = (arr[0].get("rawOb") or "").strip() or None
                    if meta_out is not None:
                        meta_out[icao] = arr[0]
        except Exception as exc:
            logs.append(f"AWC METAR err: {exc}")

        # 2. AWC JSON TAF
        try:
            url = f"https://aviationweather.gov/api/data/taf?ids={icao}&format=json"
            resp = self.executor.execute_with_fallback(url, cfg, logs=logs)
            if 200 <= resp.status_code < 300 and resp.text.strip().startswith("["):
                arr = json.loads(resp.text)
                if isinstance(arr, list) and arr and isinstance(arr[0], dict):
                    raw_taf = (arr[0].get("rawTAF") or "").strip() or None
                    if meta_out is not None and icao not in meta_out:
                        meta_out[icao] = arr[0]
        except Exception as exc:
            logs.append(f"AWC TAF err: {exc}")

        return (raw_metar, raw_taf, source, logs)

    def fetch_awc_batch(
        self,
        icaos: List[str],
        cfg: ServerConfig,
        meta_out: Optional[Dict[str, dict]] = None,
    ) -> Tuple[Dict[str, Tuple[Optional[str], Optional[str], str]], List[str]]:
        logs: List[str] = []
        targets = list(dict.fromkeys([c.strip().upper() for c in icaos if len(c.strip()) == 4]))
        metars: Dict[str, Optional[str]] = {}
        tafs: Dict[str, Optional[str]] = {}
        if not targets:
            return ({}, logs)
        joined = ",".join(targets)
        route_lbl = "aviationweather.gov"
        try:
            url = f"https://aviationweather.gov/api/data/metar?ids={joined}&format=json&hours=2"
            resp = self.executor.execute_with_fallback(url, cfg, logs=logs)
            if 200 <= resp.status_code < 300 and resp.text.strip().startswith("["):
                route_lbl = f"aviationweather.gov ({resp.route_label})"
                arr = json.loads(resp.text)
                if isinstance(arr, list):
                    for item in arr:
                        if not isinstance(item, dict):
                            continue
                        code = str(item.get("icaoId") or "").strip().upper()
                        raw_ob = (item.get("rawOb") or "").strip()
                        if code and raw_ob and code not in metars:
                            metars[code] = raw_ob
                        if meta_out is not None and code and code not in meta_out:
                            meta_out[code] = item
        except Exception as exc:
            logs.append(f"AWC batch METAR err: {exc}")

        try:
            url = f"https://aviationweather.gov/api/data/taf?ids={joined}&format=json"
            resp = self.executor.execute_with_fallback(url, cfg, logs=logs)
            if 200 <= resp.status_code < 300 and resp.text.strip().startswith("["):
                arr = json.loads(resp.text)
                if isinstance(arr, list):
                    for item in arr:
                        if not isinstance(item, dict):
                            continue
                        code = str(item.get("icaoId") or "").strip().upper()
                        raw_t = (item.get("rawTAF") or "").strip()
                        if code and raw_t and code not in tafs:
                            tafs[code] = raw_t
                        if meta_out is not None and code and code not in meta_out:
                            meta_out[code] = item
        except Exception as exc:
            logs.append(f"AWC batch TAF err: {exc}")

        out: Dict[str, Tuple[Optional[str], Optional[str], str]] = {}
        for code in targets:
            out[code] = (metars.get(code), tafs.get(code), route_lbl)
        return (out, logs)

    def fetch_noaa_metar_taf(self, icao: str, cfg: ServerConfig) -> Tuple[Optional[str], Optional[str], List[str]]:
        logs: List[str] = []
        clean = icao.strip().upper()
        raw_metar: Optional[str] = None
        raw_taf: Optional[str] = None
        try:
            resp = self.executor.execute_with_fallback(
                f"https://tgftp.nws.noaa.gov/data/observations/metar/stations/{clean}.TXT",
                cfg,
                logs=logs,
            )
            if 200 <= resp.status_code < 300 and clean in resp.text:
                lines = [ln.strip() for ln in resp.text.splitlines() if ln.strip()]
                raw_metar = next((ln for ln in lines if clean in ln), None)
        except Exception as exc:
            logs.append(f"NOAA METAR err: {exc}")

        try:
            resp = self.executor.execute_with_fallback(
                f"https://tgftp.nws.noaa.gov/data/forecasts/taf/stations/{clean}.TXT",
                cfg,
                logs=logs,
            )
            if 200 <= resp.status_code < 300 and clean in resp.text:
                lines = [ln.strip() for ln in resp.text.splitlines() if ln.strip() and not re.match(r"^\d{4}/\d{2}/\d{2}", ln)]
                raw_taf = " ".join(lines).strip() or None
        except Exception as exc:
            logs.append(f"NOAA TAF err: {exc}")
        return (raw_metar, raw_taf, logs)

    def fetch_vatsim_metar(self, icao: str, cfg: ServerConfig) -> Tuple[Optional[str], List[str]]:
        logs: List[str] = []
        clean = icao.strip().upper()
        try:
            resp = self.executor.execute_with_fallback(f"https://metar.vatsim.net/metar.php?id={clean}", cfg, logs=logs)
            if 200 <= resp.status_code < 300 and clean in resp.text:
                return (resp.text.strip(), logs)
        except Exception as exc:
            logs.append(f"VATSIM err: {exc}")
        return (None, logs)

    def fetch_awc_history_24h(self, icao: str, cfg: ServerConfig) -> Tuple[List[str], List[str]]:
        logs: List[str] = []
        clean = icao.strip().upper()
        out: List[str] = []
        try:
            resp = self.executor.execute_with_fallback(
                f"https://aviationweather.gov/api/data/metar?ids={clean}&format=json&hours=24",
                cfg,
                logs=logs,
            )
            if 200 <= resp.status_code < 300 and resp.text.strip().startswith("["):
                arr = json.loads(resp.text)
                for item in arr:
                    raw = (item.get("rawOb") or "").strip()
                    if raw:
                        out.append(raw)
        except Exception as exc:
            logs.append(f"AWC 24h err: {exc}")
        return (out, logs)

    def fetch_notams(
        self,
        station: AirportStation,
        cfg: ServerConfig,
        lang: AppLanguage,
        only_relevant: bool = True,
    ) -> Tuple[List[NotamNotice], str, List[str]]:
        logs: List[str] = []
        icao = station.icao.upper()
        urls = [
            (
                "FAA NOTAM",
                f"https://www.notams.faa.gov/dinsQueryWeb/queryRetrievalMapAction.do?reportType=Raw&retrieveLocId={icao}&actionType=notamRetrievalByICAOs",
            ),
            (
                "AWC NOTAM",
                f"https://aviationweather.gov/api/data/notam?ids={icao}&format=json",
            ),
        ]
        collected: List[NotamNotice] = []
        used_source = ""
        for label, url in urls:
            try:
                resp = self.executor.execute_with_fallback(url, cfg, logs=logs)
                logs.append(f"{label} HTTP {resp.status_code} ({len(resp.text)} chars)")
                if 200 <= resp.status_code < 300 and resp.text.strip():
                    parsed = NotamFeedParser.parse_feed(resp.text, station, source_label=label, language=lang, only_relevant=only_relevant)
                    if parsed:
                        collected.extend(parsed)
                        used_source = used_source or label
            except Exception as exc:
                logs.append(f"{label} error: {exc}")

        # Deduplicate by (location, id, headline)
        seen = set()
        unique: List[NotamNotice] = []
        for n in collected:
            key = (n.location_icao, n.id, n.headline[:40])
            if key not in seen:
                seen.add(key)
                unique.append(n)
        return (unique, used_source or "FAA/AWC", logs)

    def fetch_sigmets(self, cfg: ServerConfig) -> Tuple[List[dict], List[str]]:
        logs: List[str] = []
        items: List[dict] = []
        for kind, url in (
            ("ISIGMET", "https://aviationweather.gov/api/data/isigmet?format=json"),
            ("AIRSIGMET", "https://aviationweather.gov/api/data/airsigmet?format=json"),
        ):
            try:
                resp = self.executor.execute_with_fallback(url, cfg, logs=logs)
                if 200 <= resp.status_code < 300 and resp.text.strip().startswith("["):
                    arr = json.loads(resp.text)
                    if isinstance(arr, list):
                        for obj in arr:
                            if isinstance(obj, dict):
                                obj["_kind"] = kind
                                items.append(obj)
            except Exception as exc:
                logs.append(f"{kind} err: {exc}")
        return (items, logs)


@dataclass
class WeatherFetchOutcome:
    weather: Optional[DecodedWeather]
    route_info: str
    logs: List[str]
    error: Optional[str] = None
    from_cache: bool = False
    resolved_station: Optional[AirportStation] = None


class MeteoRepository:
    """Coordinates WDR Server + Internet Weather + NOTAM + 24h Wind History."""

    def __init__(self) -> None:
        self.executor = HttpRouteExecutor()
        self.wdr = UmasWdrClient(self.executor)
        self.internet = InternetWeatherClient(self.executor)

    def _enrich_stations(
        self,
        stations: List[AirportStation],
        cfg: ServerConfig,
        awc_metar_meta: Dict[str, dict],
        logs: List[str],
    ) -> Dict[str, AirportStation]:
        resolved: Dict[str, AirportStation] = {}
        need_airport_api: List[str] = []
        for st in stations:
            c = st.icao.strip().upper()
            if AirportCatalog.is_preset(c):
                resolved[c] = AirportCatalog.find_or_default(c)
            else:
                resolved[c] = st
                # Fetch full AWC airport metadata (runways, name, lat, lon, elev) if unknown or incomplete
                if AirportCatalog.is_placeholder_station(st) or AirportCatalog.is_default_runway_tuple(st.runways) or len(st.runways) <= 1:
                    need_airport_api.append(c)

        if need_airport_api and cfg.use_awc and cfg.source_mode != DataSourceMode.IP_ONLY:
            apt_map, a_logs = self.internet.fetch_awc_airports_batch(need_airport_api, cfg)
            logs.extend(a_logs)
            for c, apt_st in apt_map.items():
                resolved[c] = AirportCatalog.register_dynamic(apt_st)

        # Apply METAR/TAF lat/lon/elev/name fallback if airport endpoint had nothing
        for c, meta in awc_metar_meta.items():
            cur = resolved.get(c)
            if cur is None or AirportCatalog.is_preset(c):
                continue
            if AirportCatalog.is_placeholder_station(cur) or cur.city.strip().upper() == c:
                resolved[c] = AirportCatalog.from_awc_dict(meta, fallback=cur) or cur
        return resolved

    def _try_server(self, station: AirportStation, cfg: ServerConfig, logs: List[str]) -> Tuple[Optional[str], Optional[str], str, Optional[str]]:
        if self.wdr.is_wdr_url(cfg.url):
            m, t, w_logs, err = self.wdr.fetch_station(station.icao, cfg)
            logs.extend(w_logs)
            return (m, t, f"Сервер ({self.executor.last_route})", err)
        # Generic HTTP endpoint returning raw METAR/TAF text/HTML
        base = ServerConfig_normalize_url(cfg.url)
        try:
            resp = self.executor.execute_with_fallback(f"{base}?icao={station.icao}", cfg, logs=logs)
            m = self.wdr.extract_weather_message(resp.text, station.icao, "METAR")
            t = self.wdr.extract_weather_message(resp.text, station.icao, "TAF")
            return (m, t, f"Сервер ({resp.route_label})", None if (m or t) else f"Нет данных {station.icao}")
        except Exception as exc:
            logs.append(f"Server err: {exc}")
            return (None, None, "Сервер", str(exc))

    def _try_internet(
        self,
        station: AirportStation,
        cfg: ServerConfig,
        logs: List[str],
        meta_out: Optional[Dict[str, dict]] = None,
    ) -> Tuple[Optional[str], Optional[str], str, Optional[str]]:
        m: Optional[str] = None
        t: Optional[str] = None
        src = "Интернет"
        if cfg.use_awc:
            am, at, asrc, alogs = self.internet.fetch_awc_metar_taf(station, cfg, meta_out=meta_out)
            logs.extend(alogs)
            m = m or am
            t = t or at
            if m or t:
                src = asrc
        if (not m or not t) and cfg.use_noaa:
            nm, nt, nlogs = self.internet.fetch_noaa_metar_taf(station.icao, cfg)
            logs.extend(nlogs)
            if not m and nm:
                m = nm
                src = "NOAA"
            if not t and nt:
                t = nt
        if not m and cfg.use_vatsim:
            vm, vlogs = self.internet.fetch_vatsim_metar(station.icao, cfg)
            logs.extend(vlogs)
            if vm:
                m = vm
                src = "VATSIM"
        err = None if (m or t) else f"Интернет-источники не вернули {station.icao}"
        return (m, t, f"{src} ({self.executor.last_route})", err)

    def fetch_station_weather(
        self,
        station: AirportStation,
        cfg: ServerConfig,
        lang: AppLanguage,
    ) -> WeatherFetchOutcome:
        logs: List[str] = []
        raw_metar: Optional[str] = None
        raw_taf: Optional[str] = None
        source_label = ""
        errors: List[str] = []
        awc_meta: Dict[str, dict] = {}

        if cfg.source_mode == DataSourceMode.AUTO_IP_FIRST:
            sm, st, ssrc, serr = self._try_server(station, cfg, logs)
            raw_metar, raw_taf = sm, st
            if sm or st:
                source_label = ssrc
            if serr:
                errors.append(serr)
            if not raw_metar or not raw_taf:
                im, it, isrc, ierr = self._try_internet(station, cfg, logs, meta_out=awc_meta)
                if not raw_metar and im:
                    raw_metar = im
                    source_label = f"{source_label} + {isrc}" if source_label else isrc
                if not raw_taf and it:
                    raw_taf = it
                if ierr and not raw_metar:
                    errors.append(ierr)

        elif cfg.source_mode == DataSourceMode.AUTO_INTERNET_FIRST:
            im, it, isrc, ierr = self._try_internet(station, cfg, logs, meta_out=awc_meta)
            raw_metar, raw_taf = im, it
            if im or it:
                source_label = isrc
            if ierr:
                errors.append(ierr)
            if not raw_metar or not raw_taf:
                sm, st, ssrc, serr = self._try_server(station, cfg, logs)
                if not raw_metar and sm:
                    raw_metar = sm
                    source_label = f"{source_label} + {ssrc}" if source_label else ssrc
                if not raw_taf and st:
                    raw_taf = st
                if serr and not raw_metar:
                    errors.append(serr)

        elif cfg.source_mode == DataSourceMode.IP_ONLY:
            sm, st, ssrc, serr = self._try_server(station, cfg, logs)
            raw_metar, raw_taf, source_label = sm, st, ssrc
            if serr:
                errors.append(serr)

        else:  # INTERNET_ONLY
            im, it, isrc, ierr = self._try_internet(station, cfg, logs, meta_out=awc_meta)
            raw_metar, raw_taf, source_label = im, it, isrc
            if ierr:
                errors.append(ierr)

        enriched = self._enrich_stations([station], cfg, awc_meta, logs)
        resolved_st = enriched.get(station.icao.strip().upper(), station)

        GLOBAL_LOGS.extend(logs)
        if not raw_metar and not raw_taf:
            return WeatherFetchOutcome(
                weather=None,
                route_info=self.executor.last_route,
                logs=logs,
                error=" | ".join(errors) if errors else "Нет данных",
                resolved_station=resolved_st,
            )

        decoded = parse_metar_and_taf(
            raw_metar=raw_metar or "",
            raw_taf=raw_taf or "",
            station=resolved_st,
            source_label=source_label or "METEO",
            language=lang,
        )
        return WeatherFetchOutcome(
            weather=decoded,
            route_info=self.executor.last_route,
            logs=logs,
            error=None,
            resolved_station=resolved_st,
        )

    def fetch_stations_batch(
        self,
        stations: List[AirportStation],
        cfg: ServerConfig,
        lang: AppLanguage,
    ) -> Tuple[Dict[str, WeatherFetchOutcome], List[str]]:
        logs: List[str] = []
        unique_stations: List[AirportStation] = []
        seen_icaos = set()
        for st in stations:
            code = st.icao.strip().upper()
            if len(code) == 4 and code not in seen_icaos:
                seen_icaos.add(code)
                unique_stations.append(st)

        targets = [st.icao.strip().upper() for st in unique_stations]
        if not targets:
            return ({}, logs)

        raw_metars: Dict[str, Optional[str]] = {c: None for c in targets}
        raw_tafs: Dict[str, Optional[str]] = {c: None for c in targets}
        src_labels: Dict[str, str] = {c: "" for c in targets}
        errors_by_icao: Dict[str, List[str]] = {c: [] for c in targets}
        awc_meta: Dict[str, dict] = {}

        def _fetch_server_batch(subset: List[str]) -> None:
            if not subset:
                return
            if self.wdr.is_wdr_url(cfg.url):
                res_map, w_logs, w_err, route_lbl = self.wdr.fetch_stations_batch(subset, cfg)
                logs.extend(w_logs)
                for c in subset:
                    sm, st_msg = res_map.get(c, (None, None))
                    if sm and not raw_metars[c]:
                        raw_metars[c] = sm
                        src_labels[c] = f"{src_labels[c]} + Сервер ({route_lbl})" if src_labels[c] else f"Сервер ({route_lbl})"
                    if st_msg and not raw_tafs[c]:
                        raw_tafs[c] = st_msg
                        if not src_labels[c]:
                            src_labels[c] = f"Сервер ({route_lbl})"
                    if w_err and not sm and not st_msg:
                        errors_by_icao[c].append(w_err)
            else:
                st_by_code = {s.icao.strip().upper(): s for s in unique_stations}
                with ThreadPoolExecutor(max_workers=min(4, len(subset))) as pool:
                    fut_map = {pool.submit(self._try_server, st_by_code[c], cfg, []): c for c in subset}
                    for fut in as_completed(fut_map):
                        c = fut_map[fut]
                        try:
                            sm, st_msg, ssrc, serr = fut.result()
                            if sm and not raw_metars[c]:
                                raw_metars[c] = sm
                                src_labels[c] = f"{src_labels[c]} + {ssrc}" if src_labels[c] else ssrc
                            if st_msg and not raw_tafs[c]:
                                raw_tafs[c] = st_msg
                                if not src_labels[c]:
                                    src_labels[c] = ssrc
                            if serr and not sm and not st_msg:
                                errors_by_icao[c].append(serr)
                        except Exception as exc:
                            errors_by_icao[c].append(str(exc))

        def _fetch_internet_batch(subset: List[str]) -> None:
            if not subset:
                return
            if cfg.use_awc:
                awc_map, alogs = self.internet.fetch_awc_batch(subset, cfg, meta_out=awc_meta)
                logs.extend(alogs)
                for c in subset:
                    am, at, asrc = awc_map.get(c, (None, None, "aviationweather.gov"))
                    if am and not raw_metars[c]:
                        raw_metars[c] = am
                        src_labels[c] = f"{src_labels[c]} + {asrc}" if src_labels[c] else asrc
                    if at and not raw_tafs[c]:
                        raw_tafs[c] = at
                        if not src_labels[c]:
                            src_labels[c] = asrc

            need_fallback = [c for c in subset if not raw_metars[c] or not raw_tafs[c]]
            if need_fallback and (cfg.use_noaa or cfg.use_vatsim):
                def _fb_one(code: str) -> Tuple[Optional[str], Optional[str], str, List[str]]:
                    loc_logs: List[str] = []
                    m_fb: Optional[str] = None
                    t_fb: Optional[str] = None
                    s_fb = ""
                    if cfg.use_noaa:
                        nm, nt, nlogs = self.internet.fetch_noaa_metar_taf(code, cfg)
                        loc_logs.extend(nlogs)
                        if nm:
                            m_fb = nm
                            s_fb = "NOAA"
                        if nt:
                            t_fb = nt
                            s_fb = s_fb or "NOAA"
                    if not raw_metars[code] and not m_fb and cfg.use_vatsim:
                        vm, vlogs = self.internet.fetch_vatsim_metar(code, cfg)
                        loc_logs.extend(vlogs)
                        if vm:
                            m_fb = vm
                            s_fb = "VATSIM"
                    return (m_fb, t_fb, s_fb, loc_logs)

                with ThreadPoolExecutor(max_workers=min(4, len(need_fallback))) as pool:
                    fut_map = {pool.submit(_fb_one, c): c for c in need_fallback}
                    for fut in as_completed(fut_map):
                        c = fut_map[fut]
                        try:
                            m_fb, t_fb, s_fb, f_logs = fut.result()
                            logs.extend(f_logs)
                            if m_fb and not raw_metars[c]:
                                raw_metars[c] = m_fb
                                src_labels[c] = f"{src_labels[c]} + {s_fb}" if src_labels[c] else s_fb
                            if t_fb and not raw_tafs[c]:
                                raw_tafs[c] = t_fb
                                if not src_labels[c] and s_fb:
                                    src_labels[c] = s_fb
                        except Exception as exc:
                            errors_by_icao[c].append(str(exc))

        if cfg.source_mode == DataSourceMode.AUTO_IP_FIRST:
            _fetch_server_batch(targets)
            missing_inet = [c for c in targets if not raw_metars[c] or not raw_tafs[c]]
            _fetch_internet_batch(missing_inet)
        elif cfg.source_mode == DataSourceMode.AUTO_INTERNET_FIRST:
            _fetch_internet_batch(targets)
            missing_srv = [c for c in targets if not raw_metars[c] or not raw_tafs[c]]
            _fetch_server_batch(missing_srv)
        elif cfg.source_mode == DataSourceMode.IP_ONLY:
            _fetch_server_batch(targets)
        else:
            _fetch_internet_batch(targets)

        enriched = self._enrich_stations(unique_stations, cfg, awc_meta, logs)

        GLOBAL_LOGS.extend(logs)
        outcomes: Dict[str, WeatherFetchOutcome] = {}
        route_now = self.executor.last_route
        for st in unique_stations:
            c = st.icao.strip().upper()
            resolved_st = enriched.get(c, st)
            rm = raw_metars[c]
            rt = raw_tafs[c]
            if not rm and not rt:
                err_txt = " | ".join(errors_by_icao[c]) if errors_by_icao[c] else f"Нет данных {c}"
                outcomes[c] = WeatherFetchOutcome(
                    weather=None,
                    route_info=route_now,
                    logs=[],
                    error=err_txt,
                    resolved_station=resolved_st,
                )
            else:
                dec = parse_metar_and_taf(
                    raw_metar=rm or "",
                    raw_taf=rt or "",
                    station=resolved_st,
                    source_label=src_labels[c] or "METEO",
                    language=lang,
                )
                outcomes[c] = WeatherFetchOutcome(
                    weather=dec,
                    route_info=route_now,
                    logs=[],
                    error=None,
                    resolved_station=resolved_st,
                )
        return (outcomes, logs)

    def fetch_history_24h(
        self,
        station: AirportStation,
        cfg: ServerConfig,
        existing: Optional[List[WindHistoryPoint]] = None,
    ) -> List[WindHistoryPoint]:
        raw_list: List[str] = []
        if cfg.source_mode != DataSourceMode.INTERNET_ONLY and self.wdr.is_wdr_url(cfg.url):
            wm, _ = self.wdr.fetch_history_metars(station.icao, cfg, limit_files=14)
            raw_list.extend(wm)
        if cfg.source_mode != DataSourceMode.IP_ONLY and cfg.use_awc:
            am, _ = self.internet.fetch_awc_history_24h(station.icao, cfg)
            raw_list.extend(am)

        by_key: Dict[str, WindHistoryPoint] = {}
        for pt in (existing or []):
            by_key[pt.timestamp_utc] = pt

        now = datetime.now(timezone.utc)
        for raw in raw_list:
            dec = parse_metar_and_taf(raw, "", station, "HIST", AppLanguage.EN)
            if not dec.observation_time_utc or dec.observation_time_utc == "--:-- UTC":
                continue
            m = re.search(r"\b(\d{2})(\d{2})(\d{2})Z\b", raw)
            epoch = now.timestamp()
            if m:
                d, h, mn = int(m.group(1)), int(m.group(2)), int(m.group(3))
                try:
                    dt = datetime(now.year, now.month, d, h, mn, tzinfo=timezone.utc)
                    if dt.timestamp() > now.timestamp() + 3600:
                        dt -= timedelta(days=28)
                    epoch = dt.timestamp()
                except ValueError:
                    pass
            by_key[dec.observation_time_utc] = WindHistoryPoint(
                timestamp_utc=dec.observation_time_utc,
                epoch_sec=epoch,
                direction_deg=dec.wind.direction_deg,
                speed_kt=dec.wind.speed_kt,
                gust_kt=dec.wind.gust_kt,
                qnh_hpa=dec.qnh_hpa,
                visibility_m=dec.visibility_meters,
                raw_metar=raw,
            )

        points = sorted(by_key.values(), key=lambda p: p.epoch_sec)
        cutoff = time.time() - 26 * 3600
        return [p for p in points if p.epoch_sec >= cutoff or len(points) <= 6][-48:]

    def fetch_active_notams(
        self,
        station: AirportStation,
        cfg: ServerConfig,
        lang: AppLanguage,
        only_relevant: bool = True,
    ) -> Tuple[List[NotamNotice], str, List[str]]:
        if cfg.source_mode == DataSourceMode.IP_ONLY:
            # Corporate intranet-only mode does not query public FAA/AWC unless explicitly fetched
            pass
        notices, src, logs = self.internet.fetch_notams(station, cfg, lang, only_relevant=only_relevant)
        GLOBAL_LOGS.extend(logs)
        return (notices, src, logs)

    def fetch_sigmets(self, cfg: ServerConfig) -> List[dict]:
        items, logs = self.internet.fetch_sigmets(cfg)
        GLOBAL_LOGS.extend(logs)
        return items

    def test_connectivity(self, icao: str, cfg: ServerConfig, lang: AppLanguage) -> str:
        logs: List[str] = []
        lines: List[str] = []
        clean = icao.strip().upper() or "UTAM"
        sys_proxy, override = WindowsProxyDetector.detect_system_proxy()
        lines.append(
            f"Proxy Mode: {cfg.proxy_mode.label(lang)}"
            + (f" | Detected Windows Proxy: {sys_proxy[0]}:{sys_proxy[1]}" if sys_proxy else " | No Windows System Proxy")
            + (f" | Manual HTTP: {cfg.proxy_host}:{cfg.proxy_port}" if cfg.proxy_host.strip() else "")
        )
        if override:
            lines.append(f"Bypass list: {override}")

        # Test 1: WDR Server
        sm, st, wlogs, serr = self.wdr.fetch_station(clean, cfg)
        logs.extend(wlogs)
        if sm or st:
            lines.append(f"[OK] UMAS WDR ({cfg.url}): METAR={'YES' if sm else 'NO'}, TAF={'YES' if st else 'NO'} via {self.executor.last_route}")
        else:
            lines.append(f"[FAIL] UMAS WDR ({cfg.url}): {serr}")

        # Test 2: Internet AWC
        station = AirportStation(clean, clean, clean, clean, clean, 37.6217, 61.8967, 222, 5.0, ())
        im, it, isrc, ilogs = self.internet.fetch_awc_metar_taf(station, cfg)
        logs.extend(ilogs)
        if im or it:
            lines.append(f"[OK] Internet ({isrc}): METAR={'YES' if im else 'NO'}, TAF={'YES' if it else 'NO'} via {self.executor.last_route}")
        else:
            lines.append(f"[FAIL] Internet ({isrc}): unreachable or no {clean}")

        GLOBAL_LOGS.extend(logs)
        return "\n".join(lines)


class WindowsVoiceHelper:
    """Hands-free voice dictation using native Windows System.Speech (zero external packages)."""

    @staticmethod
    def is_supported() -> bool:
        return sys.platform == "win32"

    @staticmethod
    def listen_once_async(on_result: Callable[[Optional[str], Optional[str]], None]) -> None:
        if sys.platform != "win32":
            on_result(None, "Windows System.Speech доступен только на Windows / Windows only.")
            return

        ps_script = r"""
$OutputEncoding = [System.Text.Encoding]::UTF8
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
Add-Type -AssemblyName System.Speech
$rec = New-Object System.Speech.Recognition.SpeechRecognitionEngine
$rec.SetInputToDefaultAudioDevice()
$rec.LoadGrammar((New-Object System.Speech.Recognition.DictationGrammar))
$rec.BabbleTimeout = [TimeSpan]::FromSeconds(2)
$rec.InitialSilenceTimeout = [TimeSpan]::FromSeconds(6)
$res = $rec.Recognize([TimeSpan]::FromSeconds(9))
if ($res -ne $null -and $res.Text) { Write-Output $res.Text }
"""

        def worker() -> None:
            try:
                proc = subprocess.run(
                    ["powershell", "-NoProfile", "-Command", ps_script],
                    capture_output=True,
                    timeout=14.0,
                    creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
                )
                out = (proc.stdout or b"").decode("utf-8", errors="replace").strip()
                err = (proc.stderr or b"").decode("utf-8", errors="replace").strip()
                if out:
                    on_result(out, None)
                else:
                    on_result(None, err or "Речь не распознана / No speech detected.")
            except Exception as exc:
                on_result(None, str(exc))

        threading.Thread(target=worker, daemon=True).start()


class StateStorage:
    """Atomic JSON persistence in ~/.meteotablo_py/state.json (with LOCALAPPDATA/temp fallback)."""

    def __init__(self, base_dir: Optional[Path] = None) -> None:
        self.base_dir = base_dir or self._pick_writable_dir()
        self.state_file = self.base_dir / "state.json"

    @staticmethod
    def _pick_writable_dir() -> Path:
        candidates: List[Path] = [Path.home() / ".meteotablo_py"]
        local_app = os.environ.get("LOCALAPPDATA") or os.environ.get("APPDATA")
        if local_app:
            candidates.append(Path(local_app) / "Meteotablo")
        import tempfile
        candidates.append(Path(tempfile.gettempdir()) / "meteotablo_py")
        for d in candidates:
            try:
                d.mkdir(parents=True, exist_ok=True)
                probe = d / ".write_test"
                probe.write_text("ok", encoding="utf-8")
                probe.unlink(missing_ok=True)
                return d
            except Exception:
                continue
        return candidates[-1]

    def load(self) -> dict:
        if not self.state_file.exists():
            return {}
        try:
            with self.state_file.open("r", encoding="utf-8") as f:
                data = json.load(f)
                return data if isinstance(data, dict) else {}
        except Exception:
            return {}

    def save(self, data: dict) -> None:
        self.base_dir.mkdir(parents=True, exist_ok=True)
        tmp = self.state_file.with_suffix(".tmp")
        with tmp.open("w", encoding="utf-8") as f:
            json.dump(data, f, ensure_ascii=False, indent=2)
        os.replace(tmp, self.state_file)
