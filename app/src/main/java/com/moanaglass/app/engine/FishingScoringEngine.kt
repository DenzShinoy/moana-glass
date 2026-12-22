package com.moanaglass.app.engine

import java.time.Duration
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Research-Backed NZ Saltwater Catchability Engine v2:
 *  - Stoner (2004, J. Fish Biol. 65:1445-1471): SST metabolism, bait-plume current, light, wave energy
 *  - Parsons et al. (2014) / NIWA: Species-specific thermal curves
 *  - Deep-water wave power physics: P = 0.49 * H^2 * T (kW/m) & Olds et al. (2018)
 *  - Local tidal-range normalization (works equally in Wellington 1.2m & Nelson 4.0m)
 *  - Kuparinen et al. (2010): Honest 7-8% lunar/solunar weighting + nocturnal/diurnal shift
 */
object FishingScoringEngine {

    private val COMPASS_DIRS = arrayOf(
        "N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE",
        "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW"
    )

    fun compass(deg: Double): String {
        val idx = (((deg % 360.0) + 360.0) % 360.0 + 11.25).toInt() / 22.5
        return COMPASS_DIRS[idx.toInt() % 16]
    }

    fun angleDiff(a: Double, b: Double): Double {
        val d = abs(a - b) % 360.0
        return if (d > 180.0) 360.0 - d else d
    }

    fun wavePowerKwM(waveH: Double?, waveT: Double?): Double? {
        if (waveH == null) return null
        return 0.49 * waveH * waveH * (waveT ?: 8.0)
    }

    private fun scoreSst(sst: Double?, species: TargetSpecies, isMidday: Boolean): Pair<Double, String?> {
        if (sst == null) return Pair(70.0, null)
        if (sst in species.sstOptLo..species.sstOptHi) {
            return Pair(96.0, "Prime SST ${"%.1f".format(sst)}°C")
        }
        if (sst < species.sstOptLo) {
            if (sst <= species.sstMin) {
                return Pair(max(20.0, 45.0 - (species.sstMin - sst) * 10.0), "Cold SST ${"%.1f".format(sst)}°C")
            }
            val frac = (sst - species.sstMin) / (species.sstOptLo - species.sstMin)
            return Pair(48.0 + 48.0 * frac, null)
        }
        val over = sst - species.sstOptHi
        val penalty = over * if (isMidday) 18.0 else 8.0
        val tag = if (isMidday && sst >= species.sstMax) "Warm midday ${"%.1f".format(sst)}°C" else null
        return Pair(max(30.0, 96.0 - penalty), tag)
    }

    data class HourInputs(
        val time: ZonedDateTime,
        val spotType: SpotType,
        val species: TargetSpecies,
        val facingDeg: Double,
        val windKmh: Double,
        val windDirDeg: Double,
        val weatherCode: Int,
        val cloudCover: Double,
        val uvIndex: Double,
        val pressureHpa: Double,
        val pressureDelta6h: Double,
        val past36RainMm: Double,
        val waveH: Double?,
        val waveT: Double?,
        val sstC: Double?,
        val past48MaxPower: Double?,
        val sunrise: ZonedDateTime,
        val sunset: ZonedDateTime,
        val tides: List<TideEvent>,
        val localMeanTideRangeM: Double,
        val solunar: SolunarDay,
    )

    fun scoreHour(inp: HourInputs): HourForecast {
        val tags = mutableListOf<String>()

        // 1. Wind & Offshore/Onshore Aspect
        val ang = angleDiff(inp.windDirDeg, inp.facingDeg)
        var windScore = when {
            inp.windKmh <= 10.0 -> {
                tags.add("Glassy")
                96.0
            }
            ang >= 130.0 -> {
                if (inp.windKmh <= 25.0) tags.add("Offshore ${compass(inp.windDirDeg)}")
                max(42.0, 96.0 - max(0.0, inp.windKmh - 18.0) * 2.0)
            }
            ang >= 65.0 -> max(22.0, 80.0 - max(0.0, inp.windKmh - 12.0) * 2.3)
            else -> {
                if (inp.windKmh >= 24.0) tags.add("Onshore ${inp.windKmh.roundToInt()}km/h")
                max(5.0, 70.0 - max(0.0, inp.windKmh - 8.0) * 3.1)
            }
        }
        if (inp.spotType == SpotType.ESTUARY_WHARF) {
            windScore = if (inp.windKmh < 32.0) min(94.0, windScore + 20.0) else max(20.0, windScore)
        }

        // 2. Wave Power Physics & Post-Storm Clearing
        val power = wavePowerKwM(inp.waveH, inp.waveT)
        var swellScore = if (power == null) {
            when {
                inp.windKmh < 15.0 -> 70.0
                inp.windKmh < 25.0 -> 52.0
                else -> 32.0
            }
        } else {
            when (inp.spotType) {
                SpotType.OPEN_SURF_BEACH -> when {
                    power in 0.8..6.5 -> 95.0
                    power < 0.8 -> 86.0
                    power <= 14.0 -> 95.0 - (power - 6.5) * 4.5
                    power <= 28.0 -> 61.0 - (power - 14.0) * 3.2
                    else -> {
                        tags.add("Heavy surf")
                        10.0
                    }
                }
                SpotType.ROCKY_HEADLAND -> when {
                    power in 2.0..12.0 -> {
                        tags.add("Prime wash")
                        96.0
                    }
                    power < 2.0 -> 76.0
                    power <= 24.0 -> 96.0 - (power - 12.0) * 4.5
                    else -> {
                        tags.add("Danger swell")
                        8.0
                    }
                }
                SpotType.RIVER_MOUTH -> when {
                    power in 0.5..7.5 -> 92.0
                    power <= 18.0 -> 92.0 - (power - 7.5) * 5.2
                    else -> 15.0
                }
                SpotType.ESTUARY_WHARF -> if (power < 35.0) 88.0 else 65.0
            }
        }
        if (power != null && inp.past48MaxPower != null &&
            inp.past48MaxPower >= 18.0 && power <= 7.0 && inp.spotType != SpotType.ESTUARY_WHARF
        ) {
            swellScore = min(100.0, swellScore + 12.0)
            tags.add("Post-storm clearing")
        }

        // 3. Local-Normalized Tide Stage & Bait-Plume Current
        var tideScore = 62.0
        var tideState = "Steady"
        val prevEx = inp.tides.lastOrNull { !it.time.isAfter(inp.time) }
        val nextEx = inp.tides.firstOrNull { it.time.isAfter(inp.time) }
        if (prevEx != null && nextEx != null) {
            val spanH = max(1.0, Duration.between(prevEx.time, nextEx.time).toMinutes() / 60.0)
            val frac = (Duration.between(prevEx.time, inp.time).toMinutes() / 60.0 / spanH).coerceIn(0.0, 1.0)
            val incoming = !prevEx.isHigh && nextEx.isHigh
            val flow = sin(PI * frac)
            val relRange = abs(nextEx.heightM - prevEx.heightM) / max(0.3, inp.localMeanTideRangeM)

            tideState = when {
                frac < 0.12 -> if (prevEx.isHigh) "High slack" else "Low slack"
                frac > 0.88 -> if (nextEx.isHigh) "Near high" else "Near low"
                incoming -> "Incoming"
                else -> "Outgoing"
            }

            tideScore = when (inp.spotType) {
                SpotType.OPEN_SURF_BEACH -> when {
                    incoming && frac <= 0.65 -> 82.0 + 15.0 * flow
                    !incoming && frac >= 0.65 -> 76.0
                    else -> 52.0 + 22.0 * flow
                }
                SpotType.ESTUARY_WHARF -> when {
                    (incoming && frac >= 0.65) || (!incoming && frac <= 0.25) -> {
                        tags.add("Prime high tide")
                        94.0
                    }
                    else -> 45.0 + 28.0 * flow
                }
                SpotType.RIVER_MOUTH -> 46.0 + 50.0 * flow
                SpotType.ROCKY_HEADLAND -> if (incoming) 78.0 + 18.0 * flow else 55.0 + 24.0 * flow
            }
            if (relRange >= 1.12 && (power == null || power < 12.0)) {
                tideScore = min(100.0, tideScore + 5.0)
            }
            if ((incoming && !inp.solunar.waxing) || (!incoming && inp.solunar.waxing)) {
                tideScore = min(100.0, tideScore + 4.0)
            }
        }

        // 4. SST & Species Thermal Optimum
        val isMidday = inp.time.hour in 11..15
        val (sstScore, sstTag) = scoreSst(inp.sstC, inp.species, isMidday)
        if (sstTag != null) tags.add(sstTag)

        // 5. Light Level & Nocturnal Lunar Shift
        val minsSr = Duration.between(inp.sunrise, inp.time).toMinutes()
        val minsSs = Duration.between(inp.sunset, inp.time).toMinutes()
        val isChangeOfLight = (minsSr in -45..90) || (minsSs in -90..60)
        val lightScore = when {
            isChangeOfLight -> {
                tags.add("Change of light")
                96.0
            }
            inp.time.isBefore(inp.sunrise) || inp.time.isAfter(inp.sunset) -> {
                val moonBoost = if (inp.solunar.illuminationPct >= 65.0) 10.0 else 0.0
                min(92.0, 50.0 + inp.species.nightWeight * 35.0 + moonBoost)
            }
            else -> {
                val lunarMod = when {
                    inp.solunar.illuminationPct >= 80.0 -> -5.0
                    inp.solunar.illuminationPct <= 20.0 -> 4.0
                    else -> 0.0
                }
                max(32.0, 72.0 - inp.uvIndex * 3.5 + (inp.cloudCover / 100.0) * 16.0 + lunarMod)
            }
        }

        // 6. Barometer & Rain Runoff
        var baroScore = when {
            inp.pressureDelta6h in -6.0..-1.5 -> {
                tags.add("Barometer drop")
                90.0
            }
            inp.pressureDelta6h in 1.0..5.0 -> 82.0
            inp.pressureHpa in 1014.0..1026.0 -> 84.0
            inp.pressureHpa < 1000.0 -> 44.0
            else -> 68.0
        }
        if (inp.past36RainMm >= 20.0 && (inp.spotType == SpotType.RIVER_MOUTH || inp.spotType == SpotType.ESTUARY_WHARF)) {
            baroScore = max(12.0, baroScore - 48.0)
            tags.add("Dirty runoff")
        } else if (inp.past36RainMm >= 30.0) {
            baroScore = max(22.0, baroScore - 20.0)
        }

        // 7. Solunar & Maramataka (7-8% empirical weight)
        val inMajor = inp.solunar.majors.any { abs(Duration.between(it.center, inp.time).seconds) <= 3600 }
        val inMinor = inp.solunar.minors.any { abs(Duration.between(it.center, inp.time).seconds) <= 2700 }
        val solBase = 52.0 + inp.solunar.maramatakaScore * 24.0 + inp.solunar.proximityScore * 8.0
        val solScore = when {
            inMajor -> {
                tags.add("Solunar major")
                min(100.0, solBase + 20.0)
            }
            inMinor -> {
                tags.add("Solunar minor")
                min(100.0, solBase + 10.0)
            }
            else -> solBase
        }

        val w = when (inp.spotType) {
            SpotType.OPEN_SURF_BEACH -> doubleArrayOf(0.21, 0.22, 0.19, 0.13, 0.11, 0.07, 0.07)
            SpotType.ROCKY_HEADLAND -> doubleArrayOf(0.18, 0.23, 0.19, 0.14, 0.12, 0.07, 0.07)
            SpotType.RIVER_MOUTH -> doubleArrayOf(0.14, 0.14, 0.23, 0.12, 0.12, 0.18, 0.07)
            SpotType.ESTUARY_WHARF -> doubleArrayOf(0.12, 0.05, 0.27, 0.14, 0.13, 0.21, 0.08)
        }

        var score = w[0] * windScore + w[1] * swellScore + w[2] * tideScore +
            w[3] * sstScore + w[4] * lightScore + w[5] * baroScore + w[6] * solScore

        if ((inMajor || inMinor) && isChangeOfLight && tideScore >= 78.0) {
            score = min(100.0, score + 5.0)
        }

        score = (50.0 + (score - 62.0) * 1.35).coerceIn(0.0, 100.0)

        // Safety caps
        if (inp.weatherCode in setOf(95, 96, 99)) {
            score = min(score, 15.0)
            tags.add(0, "Lightning risk")
        }
        if (inp.spotType == SpotType.ROCKY_HEADLAND && power != null && power >= 26.0) {
            score = min(score, 18.0)
        }
        if (inp.spotType == SpotType.OPEN_SURF_BEACH && power != null && power >= 32.0) {
            score = min(score, 22.0)
        }

        return HourForecast(
            time = inp.time,
            score = (score * 10.0).roundToInt() / 10.0,
            windKmh = inp.windKmh,
            windDirDeg = inp.windDirDeg,
            windCompass = compass(inp.windDirDeg),
            waveM = inp.waveH,
            wavePeriodS = inp.waveT,
            wavePowerKwM = power?.let { (it * 10.0).roundToInt() / 10.0 },
            sstC = inp.sstC,
            pressureHpa = inp.pressureHpa,
            tideState = tideState,
            tags = tags.distinct().take(4),
        )
    }
}
