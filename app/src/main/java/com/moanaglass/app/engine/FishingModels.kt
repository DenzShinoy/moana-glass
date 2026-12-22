package com.moanaglass.app.engine

import java.time.ZonedDateTime

enum class SpotType(val id: String, val label: String, val shortLabel: String) {
    OPEN_SURF_BEACH("open_surf_beach", "Open Surf Beach", "Surf Beach"),
    ROCKY_HEADLAND("rocky_headland", "Rocky Headland", "Rocks"),
    RIVER_MOUTH("river_mouth", "River Mouth", "River Mouth"),
    ESTUARY_WHARF("estuary_wharf", "Estuary / Wharf", "Wharf");

    companion object {
        fun fromId(id: String?): SpotType = entries.firstOrNull { it.id == id } ?: OPEN_SURF_BEACH
    }
}

enum class TargetSpecies(
    val id: String,
    val label: String,
    val sstMin: Double,
    val sstOptLo: Double,
    val sstOptHi: Double,
    val sstMax: Double,
    val nightWeight: Double,
) {
    ALL("all", "All Species", 11.0, 15.0, 21.0, 24.5, 0.72),
    SNAPPER("snapper", "Snapper", 13.5, 18.0, 21.0, 22.5, 0.85),
    KAHAWAI("kahawai", "Kahawai", 11.0, 14.0, 21.0, 24.5, 0.45),
    GURNARD("gurnard", "Gurnard", 10.0, 12.5, 18.5, 22.0, 0.65),
    RIG("rig", "Rig", 13.0, 15.5, 21.0, 24.0, 0.92),
    KINGFISH("kingfish", "Kingfish", 16.0, 18.5, 23.0, 25.5, 0.35),
    BLUE_COD("blue_cod", "Blue Cod", 8.0, 10.0, 15.5, 18.5, 0.40);

    companion object {
        fun fromId(id: String?): TargetSpecies = entries.firstOrNull { it.id == id } ?: ALL
    }
}

data class FishingSpot(
    val name: String,
    val lat: Double,
    val lon: Double,
    val defaultSpotType: SpotType = SpotType.OPEN_SURF_BEACH,
)

data class TideEvent(
    val time: ZonedDateTime,
    val heightM: Double,
    val isHigh: Boolean,
)

data class SolunarWindow(
    val center: ZonedDateTime,
    val label: String,
    val isMajor: Boolean,
)

data class SolunarDay(
    val dateStr: String,
    val moonAgeDays: Double,
    val illuminationPct: Double,
    val phaseName: String,
    val waxing: Boolean,
    val proximityScore: Double,
    val maramatakaName: String,
    val maramatakaScore: Double,
    val maramatakaNote: String,
    val majors: List<SolunarWindow>,
    val minors: List<SolunarWindow>,
)

data class HourForecast(
    val time: ZonedDateTime,
    val score: Double, // 0..100
    val windKmh: Double,
    val windDirDeg: Double,
    val windCompass: String,
    val waveM: Double?,
    val wavePeriodS: Double?,
    val wavePowerKwM: Double?,
    val sstC: Double?,
    val pressureHpa: Double,
    val tideState: String,
    val tags: List<String>,
)

data class DayForecast(
    val dateStr: String,
    val dayLabel: String, // e.g. "Wed 23 Dec"
    val rating10: Double,
    val bestWindowLabel: String,
    val bestStartHour: Int,
    val bestEndHour: Int,
    val windSummary: String,
    val waveSummary: String,
    val tempRangeC: String,
    val rainMm: Double,
    val sstC: Double?,
    val tides: List<TideEvent>,
    val solunar: SolunarDay,
    val highlights: List<String>,
    val hours: List<HourForecast>,
)

data class ForecastReport(
    val spot: FishingSpot,
    val spotType: SpotType,
    val species: TargetSpecies,
    val facingDeg: Double,
    val facingCompass: String,
    val facingSource: String,
    val localMeanTideRangeM: Double,
    val tideSource: String,
    val currentSstC: Double?,
    val days: List<DayForecast>,
    val topPick: DayForecast?,
)

object NzPresetSpots {
    val featured = listOf(
        FishingSpot("Foxton Beach", -40.4638, 175.2272, SpotType.OPEN_SURF_BEACH),
        FishingSpot("Himatangi Beach", -40.3700, 175.2315, SpotType.OPEN_SURF_BEACH),
        FishingSpot("Waitārere Beach", -40.5480, 175.1970, SpotType.OPEN_SURF_BEACH),
        FishingSpot("Tangimoana", -40.2960, 175.2420, SpotType.RIVER_MOUTH),
        FishingSpot("Foxton Wharf", -40.4710, 175.2390, SpotType.ESTUARY_WHARF),
        FishingSpot("Raglan", -37.8000, 174.8700, SpotType.OPEN_SURF_BEACH),
        FishingSpot("Kaikōura", -42.4167, 173.6833, SpotType.ROCKY_HEADLAND),
        FishingSpot("Bay of Islands", -35.2280, 174.1220, SpotType.ROCKY_HEADLAND),
        FishingSpot("Wellington South", -41.3450, 174.7760, SpotType.ROCKY_HEADLAND),
    )
}
