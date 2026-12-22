# MoanaGlass — Liquid Glass NZ Saltwater Fishing Forecast

An Apple **Liquid Glass** (iOS 26 / visionOS) inspired saltwater fishing forecast app engineered for high-refresh-rate **120Hz AMOLED Samsung Galaxy S24+ and Galaxy Z Flip 7** displays — powered by a 100% open-source, peer-reviewed New Zealand marine catchability algorithm.

## Design Highlights
- **See-Through Translucent Depth:** Floats directly over your live phone wallpaper using Android 12+ real-time hardware `FLAG_BLUR_BEHIND` + `setBackgroundBlurRadius` and a whisper-light dark scrim (`#52050912`).
- **Refractive Glass Surfaces:** Multi-stop diagonal translucent gradients (`6%–23%` white) with bright specular top-left rim borders (`46%` fading to `12%` bottom-right).
- **Fluid 120Hz Spring Motion:** Sweeping diagonal specular light sheen across the Hero card, staggered damped-spring card entrances, soft pulsing status dot, spring-bouncing glass toggles, smooth zoom/float map-to-forecast transitions, and expandable day cards with interactive hourly bite bars.
- **Liquid Glass NZ Map:** Interactive CARTO Dark Matter `@2x` OpenStreetMap canvas with tap-anywhere NZ coastal pin drop, live Open-Meteo NZ search, and quick-pick coastal pills.
- **Zero-Residue Uninstall:** `android:allowBackup="false"`, `android:fullBackupContent="false"`, `data_extraction_rules.xml` excluding all backup/transfer domains, zero external storage permissions, and OSMDroid tile cache strictly inside app-private `cacheDir`. Uninstalling leaves nothing behind.

## Research-Backed Open-Source Algorithm (v2)
- **Open-Meteo Forecast & Marine APIs** (zero API key, 14-day weather + 8-day marine waves/SST/tides + 48h history)
- **Optional NIWA Tide API** (enter your free key from `developer.niwa.co.nz` in the frosted Settings sheet)
- **Auto Coastal Facing:** OSM Overpass `natural=coastline` normal → Marine dominant swell direction → NZ Main Divide spine
- **7-Factor Fisheries Model:** Stoner (2004) baited-gear CPUE drivers, Parsons et al. (2014) NZ species SST thermal curves (`Snapper`, `Kahawai`, `Gurnard`, `Rig`, `Kingfish`, `Blue Cod`), deep-water wave power physics ($P = 0.49 H^2 T$), local tidal-range normalization, post-storm clearing detection, and pure-Kotlin Jean Meeus Solunar + 30-night Maramataka.

## Build & Install (Samsung S24+ / Z Flip 7)
```bash
gradle assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
