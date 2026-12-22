package com.moanaglass.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

object MarineDataRepository {

    private val DAY_LABEL_FMT = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
    private val HOUR_LABEL_FMT = DateTimeFormatter.ofPattern("ha", Locale.ENGLISH)

    private fun httpGet(urlStr: String, headers: Map<String, String> = emptyMap(), timeoutMs: Int = 12_000): String {
        var lastErr: Exception? = null
        repeat(2) {
            try {
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = timeoutMs
                    readTimeout = timeoutMs
                    setRequestProperty("User-Agent", "MoanaGlass/1.0 (NZ Open-Source Fishing App)")
                    headers.forEach { (k, v) -> setRequestProperty(k, v) }
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException("HTTP $code from ${conn.url.host}")
                }
                return conn.inputStream.bufferedReader().use { it.readText() }
            } catch (e: Exception) {
                lastErr = e
            }
        }
        throw lastErr ?: IllegalStateException("Network request failed")
    }

    suspend fun searchNzLocations(query: String): List<FishingSpot> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) return@withContext emptyList()
        val enc = URLEncoder.encode(clean, "UTF-8")
        val raw = httpGet("https://geocoding-api.open-meteo.com/v1/search?name=$enc&count=8&language=en&format=json")
        val arr = JSONObject(raw).optJSONArray("results") ?: return@withContext emptyList()
        val out = mutableListOf<FishingSpot>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optString("country_code") != "NZ") continue
            val name = o.optString("name")
            val admin = o.optString("admin1")
            val label = if (admin.isNotBlank() && !name.equals(admin, true)) "$name, $admin" else name
            out.add(FishingSpot(label, o.getDouble("latitude"), o.getDouble("longitude")))
        }
        out
    }

    private fun detectCoastalFacing(lat: Double, lon: Double, marineHourly: JSONObject?): Pair<Double, String> {
        // 1. OSM Overpass coastline normal (fast 5s timeout)
        try {
            val q = "[out:json][timeout:4];way[\"natural\"=\"coastline\"](around:4500,$lat,$lon);out geom;"
            val enc = URLEncoder.encode(q, "UTF-8")
            val raw = httpGet("https://overpass-api.de/api/interpreter?data=$enc", timeoutMs = 5_000)
            val elements = JSONObject(raw).optJSONArray("elements") ?: JSONArray()
            var vx = 0.0
            var vy = 0.0
            val cosLat = cos(Math.toRadians(lat))
            for (i in 0 until elements.length()) {
                val geom = elements.getJSONObject(i).optJSONArray("geometry") ?: continue
                for (j in 0 until geom.length() - 1) {
                    val p1 = geom.getJSONObject(j)
                    val p2 = geom.getJSONObject(j + 1)
                    val dx = (p2.getDouble("lon") - p1.getDouble("lon")) * cosLat
                    val dy = p2.getDouble("lat") - p1.getDouble("lat")
                    vx += dy
                    vy += -dx
                }
            }
            if (hypot(vx, vy) > 1e-6) {
                val bearing = (Math.toDegrees(atan2(vx, vy)) + 360.0) % 360.0
                return Pair((bearing * 10.0).roundToInt() / 10.0, "OSM coastline")
            }
        } catch (_: Exception) {
            // Fall through cleanly
        }

        // 2. Dominant open-ocean swell direction from Open-Meteo Marine
        val swellDirs = marineHourly?.optJSONArray("swell_wave_direction")
        if (swellDirs != null && swellDirs.length() > 0) {
            var sx = 0.0
            var sy = 0.0
            for (i in 0 until swellDirs.length()) {
                if (!swellDirs.isNull(i)) {
                    val rad = Math.toRadians(swellDirs.getDouble(i))
                    sx += sin(rad)
                    sy += cos(rad)
                }
            }
            if (hypot(sx, sy) > 1e-4) {
                val bearing = (Math.toDegrees(atan2(sx, sy)) + 360.0) % 360.0
                return Pair((bearing * 10.0).roundToInt() / 10.0, "Marine swell")
            }
        }

        // 3. Piecewise NZ Main Divide spine
        if (lat < -46.2) return Pair(190.0, "NZ South Coast")
        val spine = listOf(
            -34.4 to 172.9, -36.8 to 174.7, -38.0 to 175.6, -39.5 to 176.0,
            -40.4 to 175.8, -41.3 to 175.1, -41.8 to 172.8, -43.5 to 170.5, -46.2 to 168.0
        )
        var spineLon = spine.last().second
        for (i in 0 until spine.lastIndex) {
            val (lat1, lon1) = spine[i]
            val (lat2, lon2) = spine[i + 1]
            if (lat1 >= lat && lat >= lat2) {
                spineLon = lon1 + ((lat1 - lat) / (lat1 - lat2)) * (lon2 - lon1)
                break
            }
        }
        return if (lat > -41.3) {
            Pair(if (lon < spineLon) 275.0 else 80.0, "NZ North Island")
        } else {
            Pair(if (lon < spineLon) 300.0 else 120.0, "NZ South Island")
        }
    }

    private fun fetchNiwaTides(lat: Double, lon: Double, days: Int, apiKey: String): List<TideEvent> {
        val startDate = LocalDate.now(AstronomyEngine.NZ_ZONE).minusDays(1).toString()
        val url = "https://api.niwa.co.nz/tides/data?lat=${"%.4f".format(Locale.US, lat)}&long=${"%.4f".format(Locale.US, lon)}&numberOfDays=${days + 2}&startDate=$startDate"
        val raw = httpGet(url, headers = mapOf("x-apikey" to apiKey))
        val values = JSONObject(raw).optJSONArray("values") ?: return emptyList()
        val out = mutableListOf<TideEvent>()
        for (i in 1 until values.length() - 1) {
            val v0 = values.getJSONObject(i - 1).getDouble("value")
            val cur = values.getJSONObject(i)
            val v1 = cur.getDouble("value")
            val v2 = values.getJSONObject(i + 1).getDouble("value")
            val t1 = Instant.parse(cur.getString("time")).atZone(AstronomyEngine.NZ_ZONE)
            if (v1 >= v0 && v1 > v2) out.add(TideEvent(t1, v1, true))
            else if (v1 <= v0 && v1 < v2) out.add(TideEvent(t1, v1, false))
        }
        return out
    }

    private fun extractTidesFromMarine(marineHourly: JSONObject?, extendTo: ZonedDateTime): List<TideEvent> {
        if (marineHourly == null) return emptyList()
        val times = marineHourly.optJSONArray("time") ?: return emptyList()
        val levels = marineHourly.optJSONArray("sea_level_height_msl") ?: return emptyList()
        val out = mutableListOf<TideEvent>()

        for (i in 1 until levels.length() - 1) {
            if (levels.isNull(i - 1) || levels.isNull(i) || levels.isNull(i + 1)) continue
            val y0 = levels.getDouble(i - 1)
            val y1 = levels.getDouble(i)
            val y2 = levels.getDouble(i + 1)
            val isMax = y1 > y0 && y1 >= y2
            val isMin = y1 < y0 && y1 <= y2
            if (!isMax && !isMin) continue
            val denom = y0 - 2.0 * y1 + y2
            val offsetH = if (abs(denom) > 1e-6) (0.5 * (y0 - y2) / denom).coerceIn(-0.5, 0.5) else 0.0
            val baseT = LocalDateTime.parse(times.getString(i)).atZone(AstronomyEngine.NZ_ZONE)
            val peakT = baseT.plusMinutes((offsetH * 60.0).roundToInt().toLong())
            val peakH = ((y1 - 0.25 * (y0 - y2) * offsetH) * 100.0).roundToInt() / 100.0
            if (out.isNotEmpty() && java.time.Duration.between(out.last().time, peakT).toHours() < 4) continue
            out.add(TideEvent(peakT, peakH, isMax))
        }

        if (out.size >= 2) {
            while (out.last().time.isBefore(extendTo)) {
                val last = out.last()
                val prev = out[out.size - 2]
                out.add(TideEvent(last.time.plusMinutes(373L), prev.heightM, !last.isHigh))
            }
        }
        return out
    }

    suspend fun fetchForecast(
        spot: FishingSpot,
        spotType: SpotType,
        species: TargetSpecies,
        days: Int = 14,
        niwaApiKey: String = "",
    ): ForecastReport = withContext(Dispatchers.IO) {
        val latStr = "%.4f".format(Locale.US, spot.lat)
        val lonStr = "%.4f".format(Locale.US, spot.lon)

        val wxUrl = "https://api.open-meteo.com/v1/forecast?latitude=$latStr&longitude=$lonStr" +
            "&hourly=temperature_2m,precipitation,weather_code,pressure_msl,cloud_cover,wind_speed_10m,wind_direction_10m,uv_index" +
            "&daily=sunrise,sunset,temperature_2m_max,temperature_2m_min,precipitation_sum" +
            "&timezone=Pacific%2FAuckland&past_days=2&forecast_days=${days.coerceIn(1, 14)}"
        val marineUrl = "https://marine-api.open-meteo.com/v1/marine?latitude=$latStr&longitude=$lonStr" +
            "&hourly=wave_height,wave_period,swell_wave_direction,sea_surface_temperature,sea_level_height_msl" +
            "&timezone=Pacific%2FAuckland&past_days=2&forecast_days=8&cell_selection=sea"

        val wxJson = JSONObject(httpGet(wxUrl))
        val marineJson = try {
            JSONObject(httpGet(marineUrl))
        } catch (_: Exception) {
            null
        }
        val marineHourly = marineJson?.optJSONObject("hourly")

        val (facingDeg, facingSrc) = detectCoastalFacing(spot.lat, spot.lon, marineHourly)

        // Map marine hourly by timestamp
        data class MarineSlice(val waveH: Double?, val waveT: Double?, val sst: Double?)
        val marineByTs = HashMap<String, MarineSlice>()
        if (marineHourly != null) {
            val mTimes = marineHourly.optJSONArray("time")
            val wh = marineHourly.optJSONArray("wave_height")
            val wt = marineHourly.optJSONArray("wave_period")
            val sst = marineHourly.optJSONArray("sea_surface_temperature")
            if (mTimes != null) {
                for (i in 0 until mTimes.length()) {
                    marineByTs[mTimes.getString(i)] = MarineSlice(
                        waveH = if (wh != null && !wh.isNull(i)) wh.getDouble(i) else null,
                        waveT = if (wt != null && !wt.isNull(i)) wt.getDouble(i) else null,
                        sst = if (sst != null && !sst.isNull(i)) sst.getDouble(i) else null,
                    )
                }
            }
        }

        val todayLocal = LocalDate.now(AstronomyEngine.NZ_ZONE)
        val horizonEnd = todayLocal.plusDays(days.toLong() + 1L).atStartOfDay(AstronomyEngine.NZ_ZONE)

        var tideSource = "Open-Meteo Marine"
        val tides = if (niwaApiKey.isNotBlank()) {
            try {
                tideSource = "NIWA Tide API"
                fetchNiwaTides(spot.lat, spot.lon, days, niwaApiKey.trim())
            } catch (_: Exception) {
                tideSource = "Open-Meteo Marine"
                extractTidesFromMarine(marineHourly, horizonEnd)
            }
        } else {
            extractTidesFromMarine(marineHourly, horizonEnd)
        }

        val ranges = (0 until tides.lastIndex).map { abs(tides[it + 1].heightM - tides[it].heightM) }
        val meanTideRange = if (ranges.isNotEmpty()) ranges.average() else 1.5

        // Index daily sun/temp/rain
        data class DayMeta(val sr: ZonedDateTime, val ss: ZonedDateTime, val tMax: Double, val tMin: Double, val rain: Double)
        val dailyObj = wxJson.getJSONObject("daily")
        val dTimes = dailyObj.getJSONArray("time")
        val dSr = dailyObj.getJSONArray("sunrise")
        val dSs = dailyObj.getJSONArray("sunset")
        val dMax = dailyObj.getJSONArray("temperature_2m_max")
        val dMin = dailyObj.getJSONArray("temperature_2m_min")
        val dRain = dailyObj.getJSONArray("precipitation_sum")
        val metaByDay = LinkedHashMap<String, DayMeta>()
        for (i in 0 until dTimes.length()) {
            val dStr = dTimes.getString(i)
            metaByDay[dStr] = DayMeta(
                sr = LocalDateTime.parse(dSr.getString(i)).atZone(AstronomyEngine.NZ_ZONE),
                ss = LocalDateTime.parse(dSs.getString(i)).atZone(AstronomyEngine.NZ_ZONE),
                tMax = dMax.optDouble(i, 20.0),
                tMin = dMin.optDouble(i, 12.0),
                rain = dRain.optDouble(i, 0.0),
            )
        }

        // Score every hour from today onward
        val hObj = wxJson.getJSONObject("hourly")
        val hTimes = hObj.getJSONArray("time")
        val hPrecip = hObj.getJSONArray("precipitation")
        val hCode = hObj.getJSONArray("weather_code")
        val hPress = hObj.getJSONArray("pressure_msl")
        val hCloud = hObj.getJSONArray("cloud_cover")
        val hWind = hObj.getJSONArray("wind_speed_10m")
        val hWDir = hObj.getJSONArray("wind_direction_10m")
        val hUv = hObj.getJSONArray("uv_index")

        val hoursByDay = LinkedHashMap<String, MutableList<HourForecast>>()
        val solunarByDay = HashMap<String, SolunarDay>()
        val todayStart = todayLocal.atStartOfDay(AstronomyEngine.NZ_ZONE)

        for (i in 0 until hTimes.length()) {
            val ts = hTimes.getString(i)
            val tLoc = LocalDateTime.parse(ts).atZone(AstronomyEngine.NZ_ZONE)
            if (tLoc.isBefore(todayStart)) continue
            val dStr = tLoc.toLocalDate().toString()
            val meta = metaByDay[dStr] ?: continue
            if (hoursByDay.size >= days && !hoursByDay.containsKey(dStr)) continue

            val sol = solunarByDay.getOrPut(dStr) {
                AstronomyEngine.computeSolunarDay(tLoc.toLocalDate(), spot.lat, spot.lon)
            }

            var rain36 = 0.0
            for (j in max(0, i - 36)..i) {
                if (!hPrecip.isNull(j)) rain36 += hPrecip.getDouble(j)
            }
            val pNow = if (!hPress.isNull(i)) hPress.getDouble(i) else 1013.0
            val pPrevIdx = max(0, i - 6)
            val pPrev = if (!hPress.isNull(pPrevIdx)) hPress.getDouble(pPrevIdx) else pNow

            var maxPastPower: Double? = null
            for (j in max(0, i - 48) until i) {
                val ms = marineByTs[hTimes.getString(j)]
                val pw = FishingScoringEngine.wavePowerKwM(ms?.waveH, ms?.waveT)
                if (pw != null) maxPastPower = if (maxPastPower == null) pw else max(maxPastPower, pw)
            }

            val mCur = marineByTs[ts]
            val hf = FishingScoringEngine.scoreHour(
                FishingScoringEngine.HourInputs(
                    time = tLoc,
                    spotType = spotType,
                    species = species,
                    facingDeg = facingDeg,
                    windKmh = if (!hWind.isNull(i)) hWind.getDouble(i) else 0.0,
                    windDirDeg = if (!hWDir.isNull(i)) hWDir.getDouble(i) else 0.0,
                    weatherCode = if (!hCode.isNull(i)) hCode.getInt(i) else 0,
                    cloudCover = if (!hCloud.isNull(i)) hCloud.getDouble(i) else 0.0,
                    uvIndex = if (!hUv.isNull(i)) hUv.getDouble(i) else 0.0,
                    pressureHpa = pNow,
                    pressureDelta6h = pNow - pPrev,
                    past36RainMm = rain36,
                    waveH = mCur?.waveH,
                    waveT = mCur?.waveT,
                    sstC = mCur?.sst,
                    past48MaxPower = maxPastPower,
                    sunrise = meta.sr,
                    sunset = meta.ss,
                    tides = tides,
                    localMeanTideRangeM = meanTideRange,
                    solunar = sol,
                )
            )
            hoursByDay.getOrPut(dStr) { mutableListOf() }.add(hf)
        }

        val dayForecasts = hoursByDay.entries.map { (dStr, hrs) ->
            val fishHrs = hrs.filter { it.time.hour in 4..22 }.ifEmpty { hrs }
            var bestAvg = -1.0
            var bestWin = fishHrs.take(min(3, fishHrs.size))
            for (j in 0..(fishHrs.size - 3)) {
                val w = fishHrs.subList(j, j + 3)
                val avg = w.map { it.score }.average()
                if (avg > bestAvg) {
                    bestAvg = avg
                    bestWin = w
                }
            }
            if (bestAvg < 0.0) bestAvg = bestWin.map { it.score }.average()

            val startT = bestWin.first().time
            val endT = bestWin.last().time.plusHours(1)
            val winLabel = "${startT.format(HOUR_LABEL_FMT).lowercase()} – ${endT.format(HOUR_LABEL_FMT).lowercase()}"
            val avgWind = bestWin.map { it.windKmh }.average().roundToInt()
            val domDir = bestWin[bestWin.size / 2].windCompass
            val waves = bestWin.mapNotNull { it.waveM }
            val periods = bestWin.mapNotNull { it.wavePeriodS }
            val waveStr = if (waves.isNotEmpty() && periods.isNotEmpty()) {
                "${"%.1f".format(waves.average())}m / ${periods.average().roundToInt()}s"
            } else {
                "Model est."
            }
            val ssts = hrs.mapNotNull { it.sstC }
            val sstDay = if (ssts.isNotEmpty()) (ssts.average() * 10.0).roundToInt() / 10.0 else null
            val meta = metaByDay[dStr]!!
            val dayTides = tides.filter { it.time.toLocalDate().toString() == dStr }
            val hl = bestWin.flatMap { it.tags }.distinct().take(3)

            DayForecast(
                dateStr = dStr,
                dayLabel = LocalDate.parse(dStr).format(DAY_LABEL_FMT),
                rating10 = ((bestAvg / 10.0) * 10.0).roundToInt() / 10.0,
                bestWindowLabel = winLabel,
                bestStartHour = startT.hour,
                bestEndHour = endT.hour,
                windSummary = "${avgWind} km/h $domDir",
                waveSummary = waveStr,
                tempRangeC = "${meta.tMin.roundToInt()}–${meta.tMax.roundToInt()}°C",
                rainMm = (meta.rain * 10.0).roundToInt() / 10.0,
                sstC = sstDay,
                tides = dayTides,
                solunar = solunarByDay[dStr]!!,
                highlights = hl,
                hours = fishHrs,
            )
        }

        val currentSst = dayForecasts.firstNotNullOfOrNull { it.sstC }
        ForecastReport(
            spot = spot,
            spotType = spotType,
            species = species,
            facingDeg = facingDeg,
            facingCompass = FishingScoringEngine.compass(facingDeg),
            facingSource = facingSrc,
            localMeanTideRangeM = (meanTideRange * 100.0).roundToInt() / 100.0,
            tideSource = tideSource,
            currentSstC = currentSst,
            days = dayForecasts,
            topPick = dayForecasts.maxByOrNull { it.rating10 },
        )
    }
}
