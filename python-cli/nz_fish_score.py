#!/usr/bin/env python3
"""
NZ Saltwater Fishing Forecast Engine v2 (Research-Backed, Open-Source, Universal NZ)
====================================================================================
Evidence-based hourly saltwater catchability model for ANY coastal location in
Aotearoa New Zealand, grounded in peer-reviewed fisheries ecology:

  • Stoner (2004, J. Fish Biol. 65:1445-1471): Baited-gear CPUE is driven primarily
    by (1) water temperature/metabolism, (2) current velocity (bait-plume "active
    space"), (3) light level (crepuscular contrast), and (4) turbidity/wave energy.
  • Parsons et al. (2014) & NIWA NZ SST studies: Species-specific thermal curves
    (e.g. NZ Snapper 18-21°C peak / 18°C spawning trigger / <14°C offshore retreat /
    >22°C midday stratification).
  • Deep-water wave power physics (P = 0.49 * H^2 * T kW/m) & surf-zone ecology
    (Olds et al. 2018): Wave period matters as much as height.
  • Kuparinen et al. (2010) & lunar CPUE literature: Lunar phase acts mainly via
    spring/neap tidal current amplitude & nocturnal/diurnal feeding shifts, while
    standalone solunar/Maramataka serves as a secondary modulator (7-8% weight).

100% Free Open-Source Data Sources (Zero Third-Party Python Dependencies):
  1. Open-Meteo Geocoding API   — Resolve any NZ spot to (lat, lon)
  2. Open-Meteo Forecast API    — 14d + 48h history: wind, pressure, rain, UV, cloud
  3. Open-Meteo Marine API      — 8d + 48h history: wave height/period/dir, SST,
                                  ocean currents, & sea_level_height_msl tides
  4. Optional NIWA Tide API     — Set NIWA_API_KEY for official ±5m NZ EEZ tides
  5. OSM Overpass API           — Auto ocean-facing bearing from natural=coastline
  6. Pure-Python Astronomy      — Meeus lunar/solunar & 30-night Maramataka

Usage:
  python3 nz_fish_score.py "Foxton Beach" --species snapper --type open_surf_beach
  python3 nz_fish_score.py "Kaikoura" --species blue_cod --type rocky_headland
  python3 nz_fish_score.py "Raglan" --species kahawai --type river_mouth --days 10
  python3 nz_fish_score.py "Wellington" --species kingfish --type rocky_headland
"""

from __future__ import annotations

import argparse
import json
import math
import os
import sys
import urllib.parse
import urllib.request
from dataclasses import dataclass, field
from datetime import datetime, timedelta, timezone
from typing import Any, Dict, List, Optional, Tuple
from zoneinfo import ZoneInfo

NZ_TZ = ZoneInfo("Pacific/Auckland")

SPOT_TYPES = ("open_surf_beach", "estuary_wharf", "river_mouth", "rocky_headland")

# ---------------------------------------------------------------------------
# 1. NZ Species Thermal & Ecological Profiles (SST in °C)
#    (min_active, opt_low, opt_high, max_shallow, nocturnal_bonus, note)
# ---------------------------------------------------------------------------
SPECIES_PROFILES: Dict[str, Dict[str, Any]] = {
    "all": {
        "label": "All Coastal Species",
        "sst_min": 11.0,
        "sst_opt_lo": 15.0,
        "sst_opt_hi": 21.0,
        "sst_max": 24.5,
        "night_weight": 0.72,
    },
    "snapper": {
        "label": "Snapper (Tāmure)",
        "sst_min": 13.5,   # <14°C retreats offshore (Parsons et al. 2014)
        "sst_opt_lo": 18.0, # 18°C spawning & aggressive inshore trigger
        "sst_opt_hi": 21.0,
        "sst_max": 22.5,   # >22°C thermal stratification -> midday slump
        "night_weight": 0.85,
    },
    "kahawai": {
        "label": "Kahawai",
        "sst_min": 11.0,
        "sst_opt_lo": 14.0,
        "sst_opt_hi": 21.0,
        "sst_max": 24.5,
        "night_weight": 0.45,  # Visual daytime/crepuscular predator
    },
    "gurnard": {
        "label": "Red Gurnard",
        "sst_min": 10.0,
        "sst_opt_lo": 12.5,
        "sst_opt_hi": 18.5,
        "sst_max": 22.0,
        "night_weight": 0.65,
    },
    "rig": {
        "label": "Rig (Spotted Smoothhound)",
        "sst_min": 13.0,
        "sst_opt_lo": 15.5,
        "sst_opt_hi": 21.0,
        "sst_max": 24.0,
        "night_weight": 0.92,  # Prime dusk/night shallow feeder
    },
    "kingfish": {
        "label": "Kingfish (Haku)",
        "sst_min": 16.0,
        "sst_opt_lo": 18.5,
        "sst_opt_hi": 23.0,
        "sst_max": 25.5,
        "night_weight": 0.35,  # Strongly diurnal/crepuscular visual hunter
    },
    "blue_cod": {
        "label": "Blue Cod (Rāwaru)",
        "sst_min": 8.0,
        "sst_opt_lo": 10.0,
        "sst_opt_hi": 15.5,
        "sst_max": 18.5,
        "night_weight": 0.40,
    },
}

# 30-Night Traditional Maramataka (Te Ara / Whanganui Ngāti Tūera guide)
MARAMATAKA_NIGHTS: List[Tuple[str, float, str]] = [
    ("Whiro", 0.25, "New Moon — dark night"),
    ("Tirea", 0.35, "Thin crescent — building"),
    ("Hoata", 0.70, "Good fishing"),
    ("Ōuenuku", 0.65, "Productive"),
    ("Okoro", 0.65, "Favourable PM"),
    ("Tamatea-ā-hotu", 0.40, "Changeable currents"),
    ("Tamatea-ngana", 0.35, "Often rough seas"),
    ("Tamatea-kai-ariki", 0.55, "Improving"),
    ("Tamatea-tūhāhā", 0.50, "Variable"),
    ("Huna", 0.30, "Slower bite"),
    ("Ari-roa", 0.60, "Fairly good"),
    ("Maure", 0.70, "Good fishing"),
    ("Māwharu", 0.80, "Strong reef/cray phase"),
    ("Ohua", 0.75, "Productive"),
    ("Atua", 0.35, "Unsettled"),
    ("Hotu", 0.65, "Building to full moon"),
    ("Turu", 0.80, "Strong sea harvest"),
    ("Rākaunui", 0.75, "Full Moon — strong tides"),
    ("Rākaumatohi", 0.75, "Very good fishing"),
    ("Takirau", 0.60, "Good morning"),
    ("Oike", 0.60, "Favourable PM"),
    ("Korekore-te-whiwhia", 0.25, "Korekore lull"),
    ("Korekore-te-rawea", 0.25, "Korekore lull"),
    ("Korekore-piri-ki-Tangaroa", 0.45, "Transitioning"),
    ("Tangaroa-ā-mua", 0.95, "PRIME Tangaroa"),
    ("Tangaroa-ā-roto", 1.00, "PEAK Tangaroa"),
    ("Tangaroa-kiokio", 0.95, "PRIME Tangaroa"),
    ("Ōtāne", 0.85, "Very good fishing"),
    ("Ōrongonui", 0.80, "Strong movement"),
    ("Mauri", 0.60, "Good morning"),
    ("Mutuwhenua", 0.20, "Moon expired"),
]


# ---------------------------------------------------------------------------
# 2. Pure-Python Astronomical Engine (Meeus Equations)
# ---------------------------------------------------------------------------
def _julian_day(dt_utc: datetime) -> float:
    y, m = dt_utc.year, dt_utc.month
    d = dt_utc.day + (dt_utc.hour + (dt_utc.minute + dt_utc.second / 60.0) / 60.0) / 24.0
    if m <= 2:
        y -= 1
        m += 12
    a = int(y / 100)
    b = 2 - a + int(a / 4)
    return int(365.25 * (y + 4716)) + int(30.6001 * (m + 1)) + d + b - 1524.5


def _moon_position(jd: float) -> Tuple[float, float, float, float]:
    d = jd - 2451545.0
    g_sun = math.radians((357.529 + 0.98560028 * d) % 360)
    q_sun = (280.459 + 0.98564736 * d) % 360
    l_sun = (q_sun + 1.915 * math.sin(g_sun) + 0.020 * math.sin(2 * g_sun)) % 360

    L = (218.316 + 13.176396 * d) % 360
    M = math.radians((134.963 + 13.064993 * d) % 360)
    F = math.radians((93.272 + 13.229350 * d) % 360)
    D = math.radians((L - q_sun) % 360)

    lon = (
        L
        + 6.289 * math.sin(M)
        + 1.274 * math.sin(2 * D - M)
        + 0.658 * math.sin(2 * D)
        - 0.186 * math.sin(g_sun)
    ) % 360
    lat = 5.128 * math.sin(F) + 0.280 * math.sin(M + F)
    dist_km = 385001.0 - 20905.0 * math.cos(M) - 3699.0 * math.cos(2 * D - M)

    eps = math.radians(23.4393 - 0.0000004 * d)
    lon_r, lat_r = math.radians(lon), math.radians(lat)

    ra = math.degrees(
        math.atan2(
            math.sin(lon_r) * math.cos(eps) - math.tan(lat_r) * math.sin(eps),
            math.cos(lon_r),
        )
    ) % 360
    dec = math.degrees(
        math.asin(
            math.sin(lat_r) * math.cos(eps) + math.cos(lat_r) * math.sin(eps) * math.sin(lon_r)
        )
    )
    phase_angle = (lon - l_sun) % 360.0
    return ra, dec, dist_km, phase_angle


def _moon_altitude_and_ha(dt_utc: datetime, lat: float, lon: float) -> Tuple[float, float]:
    jd = _julian_day(dt_utc)
    ra, dec, _, _ = _moon_position(jd)
    d = jd - 2451545.0
    gmst = (280.46061837 + 360.98564736629 * d) % 360.0
    lst = (gmst + lon) % 360.0
    ha = ((lst - ra + 180.0) % 360.0) - 180.0

    lat_r, dec_r, ha_r = math.radians(lat), math.radians(dec), math.radians(ha)
    sin_alt = math.sin(lat_r) * math.sin(dec_r) + math.cos(lat_r) * math.cos(dec_r) * math.cos(ha_r)
    alt = math.degrees(math.asin(max(-1.0, min(1.0, sin_alt))))
    return alt, ha


@dataclass
class SolunarDay:
    date_str: str
    moon_age_days: float
    illumination_pct: float
    phase_name: str
    waxing: bool
    proximity_score: float
    maramataka_name: str
    maramataka_score: float
    maramataka_note: str
    majors: List[Tuple[datetime, str]] = field(default_factory=list)
    minors: List[Tuple[datetime, str]] = field(default_factory=list)


def compute_solunar_day(date_local: datetime, lat: float, lon: float) -> SolunarDay:
    day_start = datetime(date_local.year, date_local.month, date_local.day, 0, 0, tzinfo=NZ_TZ)
    noon_utc = (day_start + timedelta(hours=12)).astimezone(timezone.utc)
    _, _, dist_km, phase_angle = _moon_position(_julian_day(noon_utc))

    moon_age = (phase_angle / 360.0) * 29.530588
    illum = (1.0 - math.cos(math.radians(phase_angle))) * 50.0
    waxing = phase_angle < 180.0
    proximity = max(0.0, min(1.0, (406700.0 - dist_km) / (406700.0 - 356500.0)))

    if phase_angle < 15 or phase_angle >= 345:
        phase_name = "New Moon"
    elif phase_angle < 75:
        phase_name = "Waxing Crescent"
    elif phase_angle < 105:
        phase_name = "First Quarter"
    elif phase_angle < 165:
        phase_name = "Waxing Gibbous"
    elif phase_angle < 195:
        phase_name = "Full Moon"
    elif phase_angle < 255:
        phase_name = "Waning Gibbous"
    elif phase_angle < 285:
        phase_name = "Last Quarter"
    else:
        phase_name = "Waning Crescent"

    idx = min(len(MARAMATAKA_NIGHTS) - 1, int(round(moon_age)))
    m_name, m_score, m_note = MARAMATAKA_NIGHTS[idx]

    majors: List[Tuple[datetime, str]] = []
    minors: List[Tuple[datetime, str]] = []
    step_min = 10
    prev_t = day_start
    prev_alt, prev_ha = _moon_altitude_and_ha(prev_t.astimezone(timezone.utc), lat, lon)

    for m in range(step_min, 24 * 60 + 1, step_min):
        cur_t = day_start + timedelta(minutes=m)
        cur_alt, cur_ha = _moon_altitude_and_ha(cur_t.astimezone(timezone.utc), lat, lon)
        h0 = -0.125
        if (prev_alt - h0) < 0 <= (cur_alt - h0):
            frac = (h0 - prev_alt) / (cur_alt - prev_alt)
            minors.append((prev_t + timedelta(minutes=step_min * frac), "Moonrise"))
        elif (prev_alt - h0) >= 0 > (cur_alt - h0):
            frac = (h0 - prev_alt) / (cur_alt - prev_alt)
            minors.append((prev_t + timedelta(minutes=step_min * frac), "Moonset"))

        if prev_ha < 0 <= cur_ha and abs(cur_ha - prev_ha) < 30:
            frac = (0.0 - prev_ha) / (cur_ha - prev_ha)
            majors.append((prev_t + timedelta(minutes=step_min * frac), "Overhead"))
        if prev_ha > 150 and cur_ha < -150:
            diff = (cur_ha + 360.0) - prev_ha
            frac = (180.0 - prev_ha) / diff
            majors.append((prev_t + timedelta(minutes=step_min * frac), "Underfoot"))

        prev_t, prev_alt, prev_ha = cur_t, cur_alt, cur_ha

    return SolunarDay(
        date_str=day_start.strftime("%Y-%m-%d"),
        moon_age_days=round(moon_age, 1),
        illumination_pct=round(illum, 1),
        phase_name=phase_name,
        waxing=waxing,
        proximity_score=round(proximity, 2),
        maramataka_name=m_name,
        maramataka_score=m_score,
        maramataka_note=m_note,
        majors=majors,
        minors=minors,
    )


# ---------------------------------------------------------------------------
# 3. Open-Source API Clients
# ---------------------------------------------------------------------------
def _http_get_json(url: str, headers: Optional[Dict[str, str]] = None, timeout: int = 12) -> Any:
    req_headers = {"User-Agent": "NZ-Saltwater-Fishing-Algorithm/2.0 (open-source)"}
    if headers:
        req_headers.update(headers)
    last_err: Optional[Exception] = None
    for _ in range(2):
        try:
            req = urllib.request.Request(url, headers=req_headers)
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                return json.loads(resp.read().decode("utf-8"))
        except Exception as exc:
            last_err = exc
    raise last_err  # type: ignore[misc]


def geocode_nz_location(query: str) -> Tuple[str, float, float]:
    params = urllib.parse.urlencode({"name": query, "count": 5, "language": "en", "format": "json"})
    data = _http_get_json(f"https://geocoding-api.open-meteo.com/v1/search?{params}")
    results = [r for r in data.get("results", []) if r.get("country_code") == "NZ"]
    if not results:
        raise ValueError(f"Could not find New Zealand location '{query}'. Try --lat and --lon.")
    best = results[0]
    return f"{best['name']}, {best.get('admin1', 'New Zealand')}", float(best["latitude"]), float(best["longitude"])


def detect_coastal_facing(
    lat: float, lon: float, marine_data: Optional[Dict[str, Any]] = None
) -> Tuple[float, str]:
    try:
        overpass_q = (
            f'[out:json][timeout:5];way["natural"="coastline"](around:4500,{lat},{lon});out geom;'
        )
        url = "https://overpass-api.de/api/interpreter?" + urllib.parse.urlencode({"data": overpass_q})
        data = _http_get_json(url, timeout=6)
        vx_sum, vy_sum = 0.0, 0.0
        cos_lat = math.cos(math.radians(lat))
        for el in data.get("elements", []):
            geom = el.get("geometry", [])
            for i in range(len(geom) - 1):
                p1, p2 = geom[i], geom[i + 1]
                dx = (p2["lon"] - p1["lon"]) * cos_lat
                dy = p2["lat"] - p1["lat"]
                vx_sum += dy
                vy_sum += -dx
        if math.hypot(vx_sum, vy_sum) > 1e-6:
            return round((math.degrees(math.atan2(vx_sum, vy_sum)) + 360.0) % 360.0, 1), "OSM coastline"
    except Exception:
        pass

    if marine_data:
        dirs = [d for d in marine_data.get("hourly", {}).get("swell_wave_direction", []) if d is not None]
        if dirs:
            sx = sum(math.sin(math.radians(d)) for d in dirs)
            sy = sum(math.cos(math.radians(d)) for d in dirs)
            if math.hypot(sx, sy) > 1e-4:
                return round((math.degrees(math.atan2(sx, sy)) + 360.0) % 360.0, 1), "Marine swell direction"

    if lat < -46.2:
        return 190.0, "NZ South Coast spine"
    spine = [
        (-34.4, 172.9), (-36.8, 174.7), (-38.0, 175.6), (-39.5, 176.0),
        (-40.4, 175.8), (-41.3, 175.1), (-41.8, 172.8), (-43.5, 170.5), (-46.2, 168.0),
    ]
    spine_lon = spine[-1][1]
    for i in range(len(spine) - 1):
        lat1, lon1 = spine[i]
        lat2, lon2 = spine[i + 1]
        if lat1 >= lat >= lat2:
            spine_lon = lon1 + ((lat1 - lat) / (lat1 - lat2)) * (lon2 - lon1)
            break
    if lat > -41.3:
        return (275.0 if lon < spine_lon else 80.0), "NZ North Island spine"
    return (300.0 if lon < spine_lon else 120.0), "NZ South Island spine"


def fetch_open_meteo_weather(lat: float, lon: float, forecast_days: int = 14) -> Dict[str, Any]:
    params = urllib.parse.urlencode(
        {
            "latitude": lat,
            "longitude": lon,
            "hourly": ",".join(
                [
                    "temperature_2m", "precipitation", "weather_code", "pressure_msl",
                    "cloud_cover", "wind_speed_10m", "wind_direction_10m", "wind_gusts_10m", "uv_index",
                ]
            ),
            "daily": "sunrise,sunset,temperature_2m_max,temperature_2m_min,precipitation_sum",
            "timezone": "Pacific/Auckland",
            "past_days": 2,
            "forecast_days": min(16, max(1, forecast_days)),
        }
    )
    return _http_get_json(f"https://api.open-meteo.com/v1/forecast?{params}")


def fetch_open_meteo_marine(lat: float, lon: float) -> Dict[str, Any]:
    params = urllib.parse.urlencode(
        {
            "latitude": lat,
            "longitude": lon,
            "hourly": ",".join(
                [
                    "wave_height", "wave_direction", "wave_period",
                    "swell_wave_height", "swell_wave_direction", "swell_wave_period",
                    "sea_surface_temperature", "sea_level_height_msl",
                ]
            ),
            "timezone": "Pacific/Auckland",
            "past_days": 2,
            "forecast_days": 8,
            "cell_selection": "sea",
        }
    )
    return _http_get_json(f"https://marine-api.open-meteo.com/v1/marine?{params}")


def fetch_niwa_tides(lat: float, lon: float, days: int, api_key: str) -> List[Tuple[datetime, float, str]]:
    start_date = (datetime.now(NZ_TZ) - timedelta(days=1)).strftime("%Y-%m-%d")
    params = urllib.parse.urlencode(
        {"lat": f"{lat:.4f}", "long": f"{lon:.4f}", "numberOfDays": days + 2, "startDate": start_date}
    )
    data = _http_get_json(f"https://api.niwa.co.nz/tides/data?{params}", headers={"x-apikey": api_key})
    extrema: List[Tuple[datetime, float, str]] = []
    values = data.get("values", [])
    for i in range(1, len(values) - 1):
        v0, v1, v2 = values[i - 1]["value"], values[i]["value"], values[i + 1]["value"]
        t1 = datetime.fromisoformat(values[i]["time"].replace("Z", "+00:00")).astimezone(NZ_TZ)
        if v1 >= v0 and v1 > v2:
            extrema.append((t1, float(v1), "HIGH"))
        elif v1 <= v0 and v1 < v2:
            extrema.append((t1, float(v1), "LOW"))
    return extrema


def extract_tides_from_marine(marine: Dict[str, Any], extend_to: datetime) -> List[Tuple[datetime, float, str]]:
    times = marine.get("hourly", {}).get("time", [])
    levels = marine.get("hourly", {}).get("sea_level_height_msl", [])
    extrema: List[Tuple[datetime, float, str]] = []
    for i in range(1, len(levels) - 1):
        y0, y1, y2 = levels[i - 1], levels[i], levels[i + 1]
        if y0 is None or y1 is None or y2 is None:
            continue
        is_max = y1 > y0 and y1 >= y2
        is_min = y1 < y0 and y1 <= y2
        if not (is_max or is_min):
            continue
        denom = y0 - 2.0 * y1 + y2
        offset_h = max(-0.5, min(0.5, 0.5 * (y0 - y2) / denom if abs(denom) > 1e-6 else 0.0))
        t_peak = datetime.fromisoformat(times[i]).replace(tzinfo=NZ_TZ) + timedelta(hours=offset_h)
        h_peak = y1 - 0.25 * (y0 - y2) * offset_h
        if extrema and (t_peak - extrema[-1][0]).total_seconds() < 4 * 3600:
            continue
        extrema.append((t_peak, round(h_peak, 2), "HIGH" if is_max else "LOW"))

    if len(extrema) >= 2:
        half_cycle = timedelta(minutes=372.6)
        while extrema[-1][0] < extend_to:
            last_t, _, last_kind = extrema[-1]
            extrema.append((last_t + half_cycle, extrema[-2][1], "LOW" if last_kind == "HIGH" else "HIGH"))
    return extrema


# ---------------------------------------------------------------------------
# 4. Research-Backed v2 Scoring Engine (7 Factors + Safety Caps)
# ---------------------------------------------------------------------------
def _angle_diff(a: float, b: float) -> float:
    d = abs(a - b) % 360.0
    return 360.0 - d if d > 180.0 else d


def _compass(deg: float) -> str:
    dirs = ["N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW"]
    return dirs[int((deg + 11.25) // 22.5) % 16]


def _score_sst(sst: Optional[float], species: str, is_midday: bool) -> Tuple[float, Optional[str]]:
    """
    Stoner (2004) & Parsons et al. (2014): ectotherm metabolic feeding curve.
    """
    if sst is None:
        return 70.0, None
    p = SPECIES_PROFILES[species]
    if p["sst_opt_lo"] <= sst <= p["sst_opt_hi"]:
        return 96.0, f"Prime SST ({sst:.1f}°C)"
    if sst < p["sst_opt_lo"]:
        if sst <= p["sst_min"]:
            return max(20.0, 45.0 - (p["sst_min"] - sst) * 10.0), f"Cold SST ({sst:.1f}°C)"
        frac = (sst - p["sst_min"]) / (p["sst_opt_lo"] - p["sst_min"])
        return 48.0 + 48.0 * frac, None
    # Above optimal high (mid-summer thermal stratification penalty at midday)
    over = sst - p["sst_opt_hi"]
    penalty = over * (18.0 if is_midday else 8.0)
    tag = f"Warm stratification ({sst:.1f}°C)" if (is_midday and sst >= p["sst_max"]) else None
    return max(30.0, 96.0 - penalty), tag


def score_hour(
    t_local: datetime,
    spot_type: str,
    species: str,
    facing_deg: float,
    wx: Dict[str, Any],
    marine_h: Optional[Dict[str, Any]],
    past48_max_power: Optional[float],
    past36_rain_mm: float,
    pressure_change_6h: float,
    sunrise: datetime,
    sunset: datetime,
    tides: List[Tuple[datetime, float, str]],
    local_mean_tide_range: float,
    solunar: SolunarDay,
) -> Tuple[float, List[str]]:
    tags: List[str] = []

    wind_spd = wx["wind_speed_10m"] or 0.0
    wind_dir = wx["wind_direction_10m"] or 0.0
    wcode = wx["weather_code"] or 0
    cloud = wx["cloud_cover"] or 0.0
    uv = wx["uv_index"] or 0.0
    pressure = wx["pressure_msl"] or 1013.0

    wave_h = marine_h.get("wave_height") if marine_h else None
    wave_t = marine_h.get("wave_period") if marine_h else None
    sst = marine_h.get("sea_surface_temperature") if marine_h else None

    # --- 1. Wind & Offshore/Onshore Aspect (0..100) ---
    ang = _angle_diff(wind_dir, facing_deg)
    if wind_spd <= 10.0:
        wind_score = 96.0
        tags.append("Glassy/calm")
    elif ang >= 130.0:
        wind_score = max(42.0, 96.0 - max(0.0, wind_spd - 18.0) * 2.0)
        if wind_spd <= 25.0:
            tags.append(f"Offshore {_compass(wind_dir)}")
    elif ang >= 65.0:
        wind_score = max(22.0, 80.0 - max(0.0, wind_spd - 12.0) * 2.3)
    else:
        wind_score = max(5.0, 70.0 - max(0.0, wind_spd - 8.0) * 3.1)
        if wind_spd >= 24.0:
            tags.append(f"Onshore ({int(wind_spd)}km/h)")

    if spot_type == "estuary_wharf":
        wind_score = min(94.0, wind_score + 20.0) if wind_spd < 32.0 else max(20.0, wind_score)

    # --- 2. Wave Power Physics P = 0.49 * H^2 * T (kW/m) & Post-Storm Clearing ---
    wave_power = (0.49 * (wave_h ** 2) * (wave_t or 8.0)) if wave_h is not None else None
    if wave_power is None:
        swell_score = 70.0 if wind_spd < 15.0 else (52.0 if wind_spd < 25.0 else 32.0)
    else:
        # Typical NZ wave power benchmarks:
        # 0.8m @ 8s = 2.5 kW/m | 1.2m @ 10s = 7.1 kW/m | 1.8m @ 12s = 19.0 kW/m | 2.5m @ 12s = 36.8 kW/m
        if spot_type == "open_surf_beach":
            if 0.8 <= wave_power <= 6.5:
                swell_score = 95.0
            elif wave_power < 0.8:
                swell_score = 86.0
            elif wave_power <= 14.0:
                swell_score = 95.0 - (wave_power - 6.5) * 4.5
            elif wave_power <= 28.0:
                swell_score = 61.0 - (wave_power - 14.0) * 3.2
            else:
                swell_score = 10.0
                tags.append(f"Heavy energy ({wave_power:.0f}kW/m)")
        elif spot_type == "rocky_headland":
            if 2.0 <= wave_power <= 12.0:
                swell_score = 96.0
                tags.append("Prime wash")
            elif wave_power < 2.0:
                swell_score = 76.0
            elif wave_power <= 24.0:
                swell_score = 96.0 - (wave_power - 12.0) * 4.5
            else:
                swell_score = 8.0
                tags.append(f"DANGER swell ({wave_h:.1f}m/{wave_t:.0f}s)")
        elif spot_type == "river_mouth":
            if 0.5 <= wave_power <= 7.5:
                swell_score = 92.0
            elif wave_power <= 18.0:
                swell_score = 92.0 - (wave_power - 7.5) * 5.2
            else:
                swell_score = 15.0
        else:  # estuary_wharf
            swell_score = 88.0 if wave_power < 35.0 else 65.0

        # Post-storm clearing: prior 48h wave power >= 18 kW/m (~2m+ swell) now <= 7 kW/m (~<=1.2m)
        if past48_max_power is not None and past48_max_power >= 18.0 and wave_power <= 7.0 and spot_type != "estuary_wharf":
            swell_score = min(100.0, swell_score + 12.0)
            tags.append("Post-storm clearing")

    # --- 3. Local-Normalized Tide Stage & Bait-Plume Current (Stoner 2004) ---
    tide_score = 62.0
    prev_ex = [e for e in tides if e[0] <= t_local]
    next_ex = [e for e in tides if e[0] > t_local]
    if prev_ex and next_ex:
        t0, h0, k0 = prev_ex[-1]
        t1, h1, k1 = next_ex[0]
        span_h = max(1.0, (t1 - t0).total_seconds() / 3600.0)
        frac = (t_local - t0).total_seconds() / 3600.0 / span_h
        incoming = k0 == "LOW" and k1 == "HIGH"
        flow = math.sin(math.pi * frac)  # 0 at slack, 1 at max mid-tide current
        # Normalized spring/neap ratio relative to THIS spot's mean range (works in Wellington 1.2m & Nelson 4.0m!)
        rel_range = abs(h1 - h0) / max(0.3, local_mean_tide_range)

        if spot_type == "open_surf_beach":
            if incoming and frac <= 0.65:
                tide_score = 82.0 + 15.0 * flow
            elif not incoming and frac >= 0.65:
                tide_score = 76.0
            else:
                tide_score = 52.0 + 22.0 * flow
        elif spot_type == "estuary_wharf":
            if (incoming and frac >= 0.65) or (not incoming and frac <= 0.25):
                tide_score = 94.0
                tags.append("Prime high tide")
            else:
                tide_score = 45.0 + 28.0 * flow
        elif spot_type == "river_mouth":
            tide_score = 46.0 + 50.0 * flow
        else:  # rocky_headland
            tide_score = (78.0 + 18.0 * flow) if incoming else (55.0 + 24.0 * flow)

        # Spring tide boosts bait-plume active space when surf is manageable
        if rel_range >= 1.12 and (wave_power is None or wave_power < 12.0):
            tide_score = min(100.0, tide_score + 5.0)
        # Bill Hohepa lunar-tide synergy
        if (incoming and not solunar.waxing) or ((not incoming) and solunar.waxing):
            tide_score = min(100.0, tide_score + 4.0)

    # --- 4. Water Temperature (SST) & Species Metabolic Optimum (Stoner 2004 / NIWA) ---
    is_midday = 11 <= t_local.hour <= 15
    sst_score, sst_tag = _score_sst(sst, species, is_midday)
    if sst_tag:
        tags.append(sst_tag)

    # --- 5. Light Level (Crepuscular Dawn/Dusk, Cloud/UV, Nocturnal Shift) ---
    mins_sr = (t_local - sunrise).total_seconds() / 60.0
    mins_ss = (t_local - sunset).total_seconds() / 60.0
    is_change_of_light = (-45 <= mins_sr <= 90) or (-90 <= mins_ss <= 60)
    night_w = SPECIES_PROFILES[species]["night_weight"]

    if is_change_of_light:
        light_score = 96.0
        tags.append("Change of light")
    elif t_local < sunrise or t_local > sunset:
        # Empirical lunar-light effect: bright full moon boosts nocturnal feeding
        moon_night_boost = 10.0 if solunar.illumination_pct >= 65 else 0.0
        light_score = min(92.0, 50.0 + night_w * 35.0 + moon_night_boost)
    else:
        # Bright full moon nights slightly reduce midday feeding; dark new moon boosts daytime
        lunar_day_mod = -5.0 if solunar.illumination_pct >= 80 else (4.0 if solunar.illumination_pct <= 20 else 0.0)
        light_score = max(32.0, 72.0 - uv * 3.5 + (cloud / 100.0) * 16.0 + lunar_day_mod)

    # --- 6. Barometer Trend & Catchment Rain Runoff ---
    if -6.0 <= pressure_change_6h <= -1.5:
        baro_score = 90.0
        tags.append("Pre-front barometer drop")
    elif 1.0 <= pressure_change_6h <= 5.0:
        baro_score = 82.0
    elif 1014.0 <= pressure <= 1026.0:
        baro_score = 84.0
    elif pressure < 1000.0:
        baro_score = 44.0
    else:
        baro_score = 68.0

    if past36_rain_mm >= 20.0 and spot_type in ("river_mouth", "estuary_wharf"):
        baro_score = max(12.0, baro_score - 48.0)
        tags.append(f"Dirty runoff ({past36_rain_mm:.0f}mm)")
    elif past36_rain_mm >= 30.0:
        baro_score = max(22.0, baro_score - 20.0)

    # --- 7. Solunar & Maramataka (Empirical Secondary Modulator: 7-8% weight) ---
    in_major = any(abs((t_local - m_t).total_seconds()) <= 3600 for m_t, _ in solunar.majors)
    in_minor = any(abs((t_local - m_t).total_seconds()) <= 2700 for m_t, _ in solunar.minors)
    sol_base = 52.0 + solunar.maramataka_score * 24.0 + solunar.proximity_score * 8.0
    if in_major:
        sol_score = min(100.0, sol_base + 20.0)
        tags.append("Solunar MAJOR")
    elif in_minor:
        sol_score = min(100.0, sol_base + 10.0)
        tags.append("Solunar minor")
    else:
        sol_score = sol_base

    # Empirical fisheries-backed weights: (wind, wave_power, tide, sst, light, baro/runoff, solunar)
    weights = {
        "open_surf_beach": (0.21, 0.22, 0.19, 0.13, 0.11, 0.07, 0.07),
        "rocky_headland":  (0.18, 0.23, 0.19, 0.14, 0.12, 0.07, 0.07),
        "river_mouth":     (0.14, 0.14, 0.23, 0.12, 0.12, 0.18, 0.07),
        "estuary_wharf":   (0.12, 0.05, 0.27, 0.14, 0.13, 0.21, 0.08),
    }[spot_type]

    score = (
        weights[0] * wind_score
        + weights[1] * swell_score
        + weights[2] * tide_score
        + weights[3] * sst_score
        + weights[4] * light_score
        + weights[5] * baro_score
        + weights[6] * sol_score
    )

    # Triple-Crown Synergy (Change of Light + Moving Tide + Solunar Major/Minor)
    if (in_major or in_minor) and is_change_of_light and tide_score >= 78.0:
        score = min(100.0, score + 5.0)

    # Contrast stretch around 62 for clean 0-10 differentiation
    score = max(0.0, min(100.0, 50.0 + (score - 62.0) * 1.35))

    # Hard Safety Caps
    if wcode in (95, 96, 99):
        score = min(score, 15.0)
        tags.insert(0, "⚠️ THUNDERSTORM")
    if spot_type == "rocky_headland" and wave_power is not None and wave_power >= 26.0:
        score = min(score, 18.0)
    if spot_type == "open_surf_beach" and wave_power is not None and wave_power >= 32.0:
        score = min(score, 22.0)

    return round(score, 1), tags


# ---------------------------------------------------------------------------
# 5. Forecast Orchestrator & CLI
# ---------------------------------------------------------------------------
def run_forecast(
    location_name: Optional[str],
    lat: Optional[float],
    lon: Optional[float],
    spot_type: str,
    species: str,
    facing_override: Optional[float],
    days: int,
    as_json: bool = False,
) -> Dict[str, Any]:
    if lat is None or lon is None:
        if not location_name:
            raise ValueError("Provide a location name (e.g. 'Foxton Beach') or --lat/--lon.")
        resolved_name, lat, lon = geocode_nz_location(location_name)
    else:
        resolved_name = location_name or f"Custom ({lat:.3f}, {lon:.3f})"

    wx_data = fetch_open_meteo_weather(lat, lon, forecast_days=days)
    marine_data = fetch_open_meteo_marine(lat, lon)

    if facing_override is not None:
        facing_deg, facing_src = facing_override % 360.0, "manual override"
    else:
        facing_deg, facing_src = detect_coastal_facing(lat, lon, marine_data)

    m_hourly = marine_data.get("hourly", {})
    m_times = m_hourly.get("time", [])
    marine_by_time: Dict[str, Dict[str, Any]] = {
        ts: {k: m_hourly[k][i] for k in m_hourly if k != "time"} for i, ts in enumerate(m_times)
    }

    niwa_key = os.environ.get("NIWA_API_KEY", "").strip()
    today_local = datetime.now(NZ_TZ).replace(hour=0, minute=0, second=0, microsecond=0)
    horizon_end = today_local + timedelta(days=days + 1)
    if niwa_key:
        try:
            tides = fetch_niwa_tides(lat, lon, days, niwa_key)
            tide_source = "NIWA Tide API (official NZ EEZ)"
        except Exception:
            tides = extract_tides_from_marine(marine_data, horizon_end)
            tide_source = "Open-Meteo Marine sea_level_height_msl (NIWA fallback)"
    else:
        tides = extract_tides_from_marine(marine_data, horizon_end)
        tide_source = "Open-Meteo Marine sea_level_height_msl (8d + lunar projection)"

    # Compute local mean tidal range for region-agnostic spring/neap normalization
    ranges = [abs(tides[k + 1][1] - tides[k][1]) for k in range(len(tides) - 1)]
    local_mean_range = sum(ranges) / len(ranges) if ranges else 1.5

    d_block = wx_data["daily"]
    sun_by_day: Dict[str, Tuple[datetime, datetime, float, float, float]] = {}
    for i, d_str in enumerate(d_block["time"]):
        sun_by_day[d_str] = (
            datetime.fromisoformat(d_block["sunrise"][i]).replace(tzinfo=NZ_TZ),
            datetime.fromisoformat(d_block["sunset"][i]).replace(tzinfo=NZ_TZ),
            d_block["temperature_2m_max"][i],
            d_block["temperature_2m_min"][i],
            d_block["precipitation_sum"][i],
        )

    h_block = wx_data["hourly"]
    h_times = h_block["time"]
    daily_hours: Dict[str, List[Dict[str, Any]]] = {}
    solunar_by_day: Dict[str, SolunarDay] = {}

    for i, ts in enumerate(h_times):
        t_loc = datetime.fromisoformat(ts).replace(tzinfo=NZ_TZ)
        d_str = t_loc.strftime("%Y-%m-%d")
        if t_loc < today_local or d_str not in sun_by_day:
            continue
        if len(daily_hours) >= days and d_str not in daily_hours:
            continue

        if d_str not in solunar_by_day:
            solunar_by_day[d_str] = compute_solunar_day(t_loc, lat, lon)

        rain_36 = sum((h_block["precipitation"][j] or 0.0) for j in range(max(0, i - 36), i + 1))
        p_now = h_block["pressure_msl"][i] or 1013.0
        p_prev = h_block["pressure_msl"][max(0, i - 6)] or p_now
        p_delta_6h = p_now - p_prev

        past_powers = []
        for j in range(max(0, i - 48), i):
            mh = marine_by_time.get(h_times[j])
            if mh and mh.get("wave_height") is not None:
                past_powers.append(0.49 * (mh["wave_height"] ** 2) * (mh.get("wave_period") or 8.0))
        past48_max_power = max(past_powers) if past_powers else None

        wx_h = {k: h_block[k][i] for k in h_block if k != "time"}
        sr, ss, _, _, _ = sun_by_day[d_str]
        sc, tags = score_hour(
            t_local=t_loc,
            spot_type=spot_type,
            species=species,
            facing_deg=facing_deg,
            wx=wx_h,
            marine_h=marine_by_time.get(ts),
            past48_max_power=past48_max_power,
            past36_rain_mm=rain_36,
            pressure_change_6h=p_delta_6h,
            sunrise=sr,
            sunset=ss,
            tides=tides,
            local_mean_tide_range=local_mean_range,
            solunar=solunar_by_day[d_str],
        )
        mh_cur = marine_by_time.get(ts, {})
        wh, wt = mh_cur.get("wave_height"), mh_cur.get("wave_period")
        daily_hours.setdefault(d_str, []).append(
            {
                "time": t_loc,
                "score": sc,
                "tags": tags,
                "wind_kmh": wx_h["wind_speed_10m"],
                "wind_dir": wx_h["wind_direction_10m"],
                "wave_m": wh,
                "wave_s": wt,
                "sst_c": mh_cur.get("sea_surface_temperature"),
            }
        )

    summaries: List[Dict[str, Any]] = []
    for d_str, hrs in sorted(daily_hours.items()):
        fish_hrs = [h for h in hrs if 4 <= h["time"].hour <= 22]
        if len(fish_hrs) < 3:
            fish_hrs = hrs
        best_win_avg, best_win = -1.0, fish_hrs[:3]
        for j in range(len(fish_hrs) - 2):
            win = fish_hrs[j : j + 3]
            avg = sum(x["score"] for x in win) / 3.0
            if avg > best_win_avg:
                best_win_avg, best_win = avg, win

        day_tides = [
            f"{k[0]} {t.strftime('%I:%M%p').lstrip('0').lower()}"
            for t, _, k in tides
            if t.strftime("%Y-%m-%d") == d_str
        ]
        sol = solunar_by_day[d_str]
        _, _, tmax, tmin, rsum = sun_by_day[d_str]
        win_tags = []
        for x in best_win:
            for tg in x["tags"]:
                if tg not in win_tags:
                    win_tags.append(tg)

        avg_wind = sum(x["wind_kmh"] or 0 for x in best_win) / len(best_win)
        dom_dir = _compass(best_win[1]["wind_dir"] or 0)
        waves = [x["wave_m"] for x in best_win if x["wave_m"] is not None]
        periods = [x["wave_s"] for x in best_win if x["wave_s"] is not None]
        wave_str = f"{sum(waves)/len(waves):.1f}m/{sum(periods)/len(periods):.0f}s" if (waves and periods) else "est."
        ssts = [x["sst_c"] for x in hrs if x["sst_c"] is not None]
        sst_val = round(sum(ssts) / len(ssts), 1) if ssts else None

        summaries.append(
            {
                "date": d_str,
                "weekday": best_win[0]["time"].strftime("%a %d %b"),
                "rating_10": round(best_win_avg / 10.0, 1),
                "best_window": f"{best_win[0]['time'].strftime('%I:%M%p').lstrip('0').lower()}-{(best_win[-1]['time']+timedelta(hours=1)).strftime('%I:%M%p').lstrip('0').lower()}",
                "wind": f"{avg_wind:.0f}km/h {dom_dir}",
                "wave": wave_str,
                "temp_c": f"{tmin:.0f}-{tmax:.0f}°C",
                "rain_mm": round(rsum or 0.0, 1),
                "sst_c": sst_val,
                "tides": ", ".join(day_tides),
                "maramataka": f"{sol.maramataka_name} ({sol.phase_name})",
                "highlights": win_tags[:4],
            }
        )

    result = {
        "location": resolved_name,
        "lat": round(lat, 4),
        "lon": round(lon, 4),
        "spot_type": spot_type,
        "species": SPECIES_PROFILES[species]["label"],
        "facing_deg": facing_deg,
        "facing_compass": _compass(facing_deg),
        "facing_source": facing_src,
        "local_mean_tide_range_m": round(local_mean_range, 2),
        "tide_source": tide_source,
        "days": summaries,
        "top_picks": sorted(summaries, key=lambda x: x["rating_10"], reverse=True)[:4],
    }

    if as_json:
        print(json.dumps(result, indent=2))
    else:
        _print_report(result)
    return result


def _print_report(res: Dict[str, Any]) -> None:
    sst0 = next((d["sst_c"] for d in res["days"] if d["sst_c"] is not None), None)
    sst_txt = f"{sst0:.1f}°C" if sst0 is not None else "n/a"
    print(f"\n{'='*94}")
    print(f" NZ SALTWATER FORECAST v2: {res['location']} ({res['lat']}, {res['lon']})")
    print(f" Target: {res['species']} | Spot: {res['spot_type']} | SST: {sst_txt} | Mean Tide Range: {res['local_mean_tide_range_m']}m")
    print(f" Ocean Facing: {res['facing_deg']}° ({res['facing_compass']}, via {res['facing_source']}) | Tides: {res['tide_source']}")
    print(f"{'='*94}")
    print("\nTOP PICK WINDOWS:")
    for rank, p in enumerate(res["top_picks"], 1):
        hl = " | ".join(p["highlights"])
        print(f"  #{rank} {p['weekday']:10s} | {p['rating_10']:4.1f}/10 | Best: {p['best_window']:15s} | Wind: {p['wind']:11s} | Wave: {p['wave']:8s} | {hl}")

    print("\nDAY-BY-DAY FORECAST:")
    print(f"{'Date':11s} {'Score':6s} {'Best Window':16s} {'Wind':12s} {'Wave/Per':9s} {'Rain':6s} {'Maramataka':24s} {'Tides'}")
    print("-" * 116)
    for d in res["days"]:
        print(
            f"{d['weekday']:11s} {d['rating_10']:4.1f}/10 {d['best_window']:16s} "
            f"{d['wind']:12s} {d['wave']:9s} {d['rain_mm']:4.1f}mm {d['maramataka'][:23]:24s} {d['tides']}"
        )
    print()


def main() -> None:
    ap = argparse.ArgumentParser(description="Research-Backed Open-Source NZ Saltwater Fishing Forecast Engine v2")
    ap.add_argument("location", nargs="?", help="NZ location name (e.g. 'Foxton Beach', 'Kaikoura', 'Raglan')")
    ap.add_argument("--lat", type=float, help="Latitude")
    ap.add_argument("--lon", type=float, help="Longitude")
    ap.add_argument("--name", type=str, help="Display name when using --lat/--lon")
    ap.add_argument("--type", dest="spot_type", choices=SPOT_TYPES, default="open_surf_beach")
    ap.add_argument("--species", choices=tuple(SPECIES_PROFILES.keys()), default="all")
    ap.add_argument("--facing", type=float, help="Override ocean-facing bearing (0=N, 90=E, 180=S, 270=W)")
    ap.add_argument("--days", type=int, default=14, help="Forecast days (1-14)")
    ap.add_argument("--json", action="store_true", help="Output JSON")
    args = ap.parse_args()

    try:
        run_forecast(
            location_name=args.name or args.location,
            lat=args.lat,
            lon=args.lon,
            spot_type=args.spot_type,
            species=args.species,
            facing_override=args.facing,
            days=args.days,
            as_json=args.json,
        )
    except Exception as exc:
        print(f"Error: {exc}", file=sys.stderr)
        sys.exit(1)


if __name__ == "__main__":
    main()
