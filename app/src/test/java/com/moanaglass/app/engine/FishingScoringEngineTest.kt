package com.moanaglass.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZonedDateTime

class FishingScoringEngineTest {

    @Test
    fun wavePowerPhysics_scalesWithHeightSquaredAndPeriod() {
        val shortChop = FishingScoringEngine.wavePowerKwM(1.2, 6.0)!!
        val longGroundswell = FishingScoringEngine.wavePowerKwM(1.2, 14.0)!!
        assertTrue("Long groundswell must carry >2x energy of short wind chop", longGroundswell > shortChop * 2.0)
    }

    @Test
    fun astronomyEngine_detectsFullMoonOnDec24_2026() {
        val sol = AstronomyEngine.computeSolunarDay(LocalDate.of(2026, 12, 24), -40.47, 175.22)
        assertEquals("Full Moon", sol.phaseName)
        assertTrue("Illumination should be >= 98%", sol.illuminationPct >= 98.0)
        assertTrue("Should produce at least one solunar major", sol.majors.isNotEmpty())
    }

    @Test
    fun scoringEngine_rewardsOffshorePostStormOverOnshoreThunderstorm() {
        val date = LocalDate.of(2026, 12, 27)
        val sol = AstronomyEngine.computeSolunarDay(date, -40.47, 175.22)
        val sr = ZonedDateTime.of(2026, 12, 27, 5, 48, 0, 0, AstronomyEngine.NZ_ZONE)
        val ss = ZonedDateTime.of(2026, 12, 27, 20, 51, 0, 0, AstronomyEngine.NZ_ZONE)
        val tides = listOf(
            TideEvent(ZonedDateTime.of(2026, 12, 27, 7, 54, 0, 0, AstronomyEngine.NZ_ZONE), 0.4, false),
            TideEvent(ZonedDateTime.of(2026, 12, 27, 13, 31, 0, 0, AstronomyEngine.NZ_ZONE), 2.4, true),
        )

        val prime = FishingScoringEngine.scoreHour(
            FishingScoringEngine.HourInputs(
                time = ZonedDateTime.of(2026, 12, 27, 8, 30, 0, 0, AstronomyEngine.NZ_ZONE),
                spotType = SpotType.OPEN_SURF_BEACH,
                species = TargetSpecies.SNAPPER,
                facingDeg = 275.0,
                windKmh = 10.0,
                windDirDeg = 95.0, // Offshore E
                weatherCode = 1,
                cloudCover = 20.0,
                uvIndex = 3.0,
                pressureHpa = 1020.0,
                pressureDelta6h = -2.0,
                past36RainMm = 0.0,
                waveH = 0.7,
                waveT = 8.0,
                sstC = 19.2,
                past48MaxPower = 24.0,
                sunrise = sr,
                sunset = ss,
                tides = tides,
                localMeanTideRangeM = 1.8,
                solunar = sol,
            )
        )

        val storm = FishingScoringEngine.scoreHour(
            FishingScoringEngine.HourInputs(
                time = ZonedDateTime.of(2026, 12, 27, 13, 0, 0, 0, AstronomyEngine.NZ_ZONE),
                spotType = SpotType.OPEN_SURF_BEACH,
                species = TargetSpecies.SNAPPER,
                facingDeg = 275.0,
                windKmh = 42.0,
                windDirDeg = 280.0, // Onshore W
                weatherCode = 95, // Thunderstorm
                cloudCover = 100.0,
                uvIndex = 1.0,
                pressureHpa = 996.0,
                pressureDelta6h = 0.0,
                past36RainMm = 35.0,
                waveH = 3.2,
                waveT = 11.0,
                sstC = 13.0,
                past48MaxPower = 30.0,
                sunrise = sr,
                sunset = ss,
                tides = tides,
                localMeanTideRangeM = 1.8,
                solunar = sol,
            )
        )

        assertTrue("Prime offshore post-storm snapper hour should score >= 80", prime.score >= 80.0)
        assertTrue("Thunderstorm should trigger hard safety cap <= 15", storm.score <= 15.0)
    }
}
