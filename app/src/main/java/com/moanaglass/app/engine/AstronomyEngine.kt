package com.moanaglass.app.engine

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/**
 * Pure-Kotlin astronomical engine (Jean Meeus equations) for Solunar Major/Minor
 * bite windows, lunar distance (perigee/apogee), and 30-night traditional Maramataka.
 */
object AstronomyEngine {
    val NZ_ZONE: ZoneId = ZoneId.of("Pacific/Auckland")

    private data class MaramatakaEntry(val name: String, val score: Double, val note: String)

    private val MARAMATAKA = listOf(
        MaramatakaEntry("Whiro", 0.25, "New Moon — dark night"),
        MaramatakaEntry("Tirea", 0.35, "Thin crescent — building"),
        MaramatakaEntry("Hoata", 0.70, "Good fishing"),
        MaramatakaEntry("Ōuenuku", 0.65, "Productive"),
        MaramatakaEntry("Okoro", 0.65, "Favourable PM"),
        MaramatakaEntry("Tamatea-ā-hotu", 0.40, "Changeable currents"),
        MaramatakaEntry("Tamatea-ngana", 0.35, "Often rough seas"),
        MaramatakaEntry("Tamatea-kai-ariki", 0.55, "Improving"),
        MaramatakaEntry("Tamatea-tūhāhā", 0.50, "Variable"),
        MaramatakaEntry("Huna", 0.30, "Slower bite"),
        MaramatakaEntry("Ari-roa", 0.60, "Fairly good"),
        MaramatakaEntry("Maure", 0.70, "Good fishing"),
        MaramatakaEntry("Māwharu", 0.80, "Strong reef/cray phase"),
        MaramatakaEntry("Ohua", 0.75, "Productive"),
        MaramatakaEntry("Atua", 0.35, "Unsettled"),
        MaramatakaEntry("Hotu", 0.65, "Building to full moon"),
        MaramatakaEntry("Turu", 0.80, "Strong sea harvest"),
        MaramatakaEntry("Rākaunui", 0.75, "Full Moon — strong tides"),
        MaramatakaEntry("Rākaumatohi", 0.75, "Very good fishing"),
        MaramatakaEntry("Takirau", 0.60, "Good morning"),
        MaramatakaEntry("Oike", 0.60, "Favourable PM"),
        MaramatakaEntry("Korekore-te-whiwhia", 0.25, "Korekore lull"),
        MaramatakaEntry("Korekore-te-rawea", 0.25, "Korekore lull"),
        MaramatakaEntry("Korekore-piri-ki-Tangaroa", 0.45, "Transitioning"),
        MaramatakaEntry("Tangaroa-ā-mua", 0.95, "PRIME Tangaroa"),
        MaramatakaEntry("Tangaroa-ā-roto", 1.00, "PEAK Tangaroa"),
        MaramatakaEntry("Tangaroa-kiokio", 0.95, "PRIME Tangaroa"),
        MaramatakaEntry("Ōtāne", 0.85, "Very good fishing"),
        MaramatakaEntry("Ōrongonui", 0.80, "Strong movement"),
        MaramatakaEntry("Mauri", 0.60, "Good morning"),
        MaramatakaEntry("Mutuwhenua", 0.20, "Moon expired"),
    )

    private fun julianDay(dtUtc: ZonedDateTime): Double {
        var y = dtUtc.year
        var m = dtUtc.monthValue
        val d = dtUtc.dayOfMonth +
            (dtUtc.hour + (dtUtc.minute + dtUtc.second / 60.0) / 60.0) / 24.0
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = y / 100
        val b = 2 - a + (a / 4)
        return (365.25 * (y + 4716)).toInt() + (30.6001 * (m + 1)).toInt() + d + b - 1524.5
    }

    private data class MoonPos(val raDeg: Double, val decDeg: Double, val distKm: Double, val phaseAngle: Double)

    private fun posMod(x: Double, m: Double): Double = ((x % m) + m) % m

    private fun moonPosition(jd: Double): MoonPos {
        val d = jd - 2451545.0
        val gSun = Math.toRadians(posMod(357.529 + 0.98560028 * d, 360.0))
        val qSun = posMod(280.459 + 0.98564736 * d, 360.0)
        val lSun = posMod(qSun + 1.915 * sin(gSun) + 0.020 * sin(2 * gSun), 360.0)

        val lMean = posMod(218.316 + 13.176396 * d, 360.0)
        val mAnom = Math.toRadians(posMod(134.963 + 13.064993 * d, 360.0))
        val fArg = Math.toRadians(posMod(93.272 + 13.229350 * d, 360.0))
        val dElong = Math.toRadians(posMod(lMean - qSun, 360.0))

        val lon = posMod(
            lMean + 6.289 * sin(mAnom) + 1.274 * sin(2 * dElong - mAnom) +
                0.658 * sin(2 * dElong) - 0.186 * sin(gSun),
            360.0
        )
        val lat = 5.128 * sin(fArg) + 0.280 * sin(mAnom + fArg)
        val distKm = 385001.0 - 20905.0 * cos(mAnom) - 3699.0 * cos(2 * dElong - mAnom)

        val eps = Math.toRadians(23.4393 - 0.0000004 * d)
        val lonR = Math.toRadians(lon)
        val latR = Math.toRadians(lat)

        val ra = posMod(
            Math.toDegrees(atan2(sin(lonR) * cos(eps) - tan(latR) * sin(eps), cos(lonR))),
            360.0
        )
        val dec = Math.toDegrees(asin(sin(latR) * cos(eps) + cos(latR) * sin(eps) * sin(lonR)))
        val phaseAngle = posMod(lon - lSun, 360.0)
        return MoonPos(ra, dec, distKm, phaseAngle)
    }

    private fun moonAltAndHa(dtUtc: ZonedDateTime, lat: Double, lon: Double): Pair<Double, Double> {
        val jd = julianDay(dtUtc)
        val mp = moonPosition(jd)
        val d = jd - 2451545.0
        val gmst = posMod(280.46061837 + 360.98564736629 * d, 360.0)
        val lst = posMod(gmst + lon, 360.0)
        val ha = posMod(lst - mp.raDeg + 180.0, 360.0) - 180.0

        val latR = Math.toRadians(lat)
        val decR = Math.toRadians(mp.decDeg)
        val haR = Math.toRadians(ha)
        val sinAlt = (sin(latR) * sin(decR) + cos(latR) * cos(decR) * cos(haR)).coerceIn(-1.0, 1.0)
        return Pair(Math.toDegrees(asin(sinAlt)), ha)
    }

    fun computeSolunarDay(date: LocalDate, lat: Double, lon: Double): SolunarDay {
        val dayStart = date.atStartOfDay(NZ_ZONE)
        val noonUtc = dayStart.plusHours(12).withZoneSameInstant(ZoneOffset.UTC)
        val mp = moonPosition(julianDay(noonUtc))

        val moonAge = (mp.phaseAngle / 360.0) * 29.530588
        val illum = (1.0 - cos(Math.toRadians(mp.phaseAngle))) * 50.0
        val waxing = mp.phaseAngle < 180.0
        val proximity = ((406700.0 - mp.distKm) / (406700.0 - 356500.0)).coerceIn(0.0, 1.0)

        val phaseName = when {
            mp.phaseAngle < 15 || mp.phaseAngle >= 345 -> "New Moon"
            mp.phaseAngle < 75 -> "Waxing Crescent"
            mp.phaseAngle < 105 -> "First Quarter"
            mp.phaseAngle < 165 -> "Waxing Gibbous"
            mp.phaseAngle < 195 -> "Full Moon"
            mp.phaseAngle < 255 -> "Waning Gibbous"
            mp.phaseAngle < 285 -> "Last Quarter"
            else -> "Waning Crescent"
        }

        val mEntry = MARAMATAKA[moonAge.roundToInt().coerceIn(0, MARAMATAKA.lastIndex)]

        val majors = mutableListOf<SolunarWindow>()
        val minors = mutableListOf<SolunarWindow>()
        val stepMin = 15L
        var prevT = dayStart
        var (prevAlt, prevHa) = moonAltAndHa(prevT.withZoneSameInstant(ZoneOffset.UTC), lat, lon)
        val h0 = -0.125

        var m = stepMin
        while (m <= 24L * 60L) {
            val curT = dayStart.plusMinutes(m)
            val (curAlt, curHa) = moonAltAndHa(curT.withZoneSameInstant(ZoneOffset.UTC), lat, lon)

            if ((prevAlt - h0) < 0.0 && (curAlt - h0) >= 0.0) {
                val frac = (h0 - prevAlt) / (curAlt - prevAlt)
                minors.add(SolunarWindow(prevT.plusSeconds((stepMin * 60 * frac).toLong()), "Moonrise", false))
            } else if ((prevAlt - h0) >= 0.0 && (curAlt - h0) < 0.0) {
                val frac = (h0 - prevAlt) / (curAlt - prevAlt)
                minors.add(SolunarWindow(prevT.plusSeconds((stepMin * 60 * frac).toLong()), "Moonset", false))
            }

            if (prevHa < 0.0 && curHa >= 0.0 && abs(curHa - prevHa) < 30.0) {
                val frac = (0.0 - prevHa) / (curHa - prevHa)
                majors.add(SolunarWindow(prevT.plusSeconds((stepMin * 60 * frac).toLong()), "Overhead", true))
            }
            if (prevHa > 150.0 && curHa < -150.0) {
                val diff = (curHa + 360.0) - prevHa
                val frac = (180.0 - prevHa) / diff
                majors.add(SolunarWindow(prevT.plusSeconds((stepMin * 60 * frac).toLong()), "Underfoot", true))
            }

            prevT = curT
            prevAlt = curAlt
            prevHa = curHa
            m += stepMin
        }

        return SolunarDay(
            dateStr = date.toString(),
            moonAgeDays = (moonAge * 10).roundToInt() / 10.0,
            illuminationPct = (illum * 10).roundToInt() / 10.0,
            phaseName = phaseName,
            waxing = waxing,
            proximityScore = (proximity * 100).roundToInt() / 100.0,
            maramatakaName = mEntry.name,
            maramatakaScore = mEntry.score,
            maramatakaNote = mEntry.note,
            majors = majors,
            minors = minors,
        )
    }
}
