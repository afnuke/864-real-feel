package com.afnuke.realfeel.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

class WeatherRepository(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()
) {

    suspend fun fetchWeather(): Result<WeatherData> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(API_URL)
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        Exception("HTTP ${response.code}: ${response.message}")
                    )
                }
                val bodyString = response.body?.string()
                    ?: return@withContext Result.failure(Exception("Empty weather response"))

                val json = JSONObject(bodyString)
                val data = parseWeatherJson(json, System.currentTimeMillis())
                Result.success(data)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun parseWeatherJson(json: JSONObject, fetchTimeMs: Long): WeatherData {
        val currentObj = json.getJSONObject("current")
        val hourlyObj = json.optJSONObject("hourly")
        val rawDailyObj = json.optJSONObject("daily")

        val actualTemp = currentObj.getDouble("temperature_2m").roundToInt()
        val realFeel = currentObj.getDouble("apparent_temperature").roundToInt()
        val humidity = currentObj.optDouble("relative_humidity_2m", 0.0).roundToInt()
        val dewPointRaw = currentObj.optDouble("dew_point_2m", Double.NaN)
        val dewPoint: Int? = if (dewPointRaw.isNaN()) null else dewPointRaw.roundToInt()
        val windSpeedMph = currentObj.optDouble("wind_speed_10m", 0.0).roundToInt()
        val windGustsMph = currentObj.optDouble("wind_gusts_10m", 0.0).roundToInt()
        val weatherCode = currentObj.optInt("weather_code", 0)
        val isDay = currentObj.optInt("is_day", 1) == 1

        val now = ZonedDateTime.ofInstant(Instant.ofEpochMilli(fetchTimeMs), GREENVILLE_ZONE)

        // The request carries past_days=1, so the daily arrays lead with YESTERDAY.
        // Slice them to start at today so every daily consumer keeps its v1.4
        // "index 0 = today" behavior. Falls back to the raw object untouched when
        // today's date is not present (e.g. fixtures without a time array).
        val dailyObj = sliceDailyFromToday(rawDailyObj, now.toLocalDate())

        // 1. Heat Line: if real feel is 95°F or above, show prominently
        val heatLine = if (realFeel >= 95) {
            "Dangerously hot — shade, water, and breaks."
        } else {
            null
        }

        // 2. Verdict line: real feel below temp = "Feels cooler than the thermometer says."
        // Above = "Feels warmer than the thermometer says."
        // Within 1° = "Feels just like it reads."
        val verdictType: VerdictType
        val verdict: String
        val diff = realFeel - actualTemp
        when {
            diff < -1 -> {
                verdictType = VerdictType.COOLER
                verdict = "Feels cooler than the thermometer says."
            }
            diff > 1 -> {
                verdictType = VerdictType.WARMER
                verdict = "Feels warmer than the thermometer says."
            }
            else -> {
                verdictType = VerdictType.SAME
                verdict = "Feels just like it reads."
            }
        }

        // 4. Tonight's low window: from today's SUNSET to 7:00 AM tomorrow
        val tonightLow = extractTonightLowRealFeel(hourlyObj, dailyObj, now)
        val tonightLine = if (tonightLow != null) {
            "Tonight after dark: $tonightLow°"
        } else {
            "Tonight after dark: --°"
        }

        // 3. Coat Advice: judged by REAL FEEL, adjusted for wind (v1.4 "dress for the wind").
        // Wind tiers (sustained): calm <8 mph, breezy 8-14, windy 15-24.
        // Gusts 25+ add a gust note to the detail. A windy/breezy day in the
        // 55-64 band steps the advice up from "No coat needed."
        // Coat-tonight headline must read exactly: "Coat weather after dark."
        // Tonight logic is unchanged in this pass.
        val gustNote = if (windGustsMph >= 25) " Gusts to $windGustsMph mph — hold your hat." else ""
        val coatAdvice: CoatAdvice = when {
            realFeel < 55 -> {
                val baseDetail = if (windSpeedMph >= 15) {
                    "Feels $realFeel°, wind $windSpeedMph mph — dress for the wind, not the number."
                } else {
                    "Current real feel is $realFeel°"
                }
                CoatAdvice(
                    type = CoatAdviceType.COAT_NOW,
                    headline = "Coat weather.",
                    detail = baseDetail + gustNote
                )
            }
            realFeel in 55..64 && windSpeedMph >= 15 -> {
                CoatAdvice(
                    type = CoatAdviceType.NO_COAT,
                    headline = "Coat weather — blame the wind.",
                    detail = "Feels $realFeel°, but wind at $windSpeedMph mph cuts through a light layer." + gustNote
                )
            }
            realFeel in 55..64 && windSpeedMph >= 8 -> {
                CoatAdvice(
                    type = CoatAdviceType.NO_COAT,
                    headline = "Jacket weather.",
                    detail = "Feels $realFeel° with a breeze at $windSpeedMph mph." + gustNote
                )
            }
            tonightLow != null && tonightLow < 55 -> {
                CoatAdvice(
                    type = CoatAdviceType.COAT_TONIGHT,
                    headline = "Coat weather after dark.",
                    detail = "Drops to $tonightLow° tonight"
                )
            }
            else -> {
                var detailStr = if (tonightLow != null) "Low of $tonightLow° tonight" else "Mild conditions ahead"
                if (windSpeedMph >= 20 && realFeel < 75) {
                    detailStr += " Windy though — $windSpeedMph mph out there."
                }
                CoatAdvice(
                    type = CoatAdviceType.NO_COAT,
                    headline = "No coat needed.",
                    detail = detailStr + gustNote
                )
            }
        }

        // 5. Rain line: trigger only at 50% probability or higher
        // Exact wording — likely: "Rain likely after [time] — umbrella weather."
        // Not likely at all: "Dry all day."
        val (rainLine, isRainLikely) = evaluateRainLine(hourlyObj, weatherCode, now)

        // 6. Mosquito kill-off evaluation from 16-day daily minimum temperatures
        val mosquitoKillOff = evaluateMosquitoKillOff(dailyObj)

        // 7. Snow detection evaluation for Snow Party
        val snowCelebration = evaluateSnowToday(weatherCode, hourlyObj, dailyObj, now)

        // 8. Dew point story (v1.5): is today a day when the feel follows the
        // dew point instead of the thermometer? Quiet unless the divergence is real.
        val dewPointStory = evaluateDewPointStory(hourlyObj, now)

        // 9. After-Dark Drop (v1.6): sundown temperature minus the overnight
        // low, from the hourly air temperatures already in hand.
        val afterDarkDrop = evaluateAfterDarkDrop(hourlyObj, dailyObj, now)

        val timeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
        val updatedFormatted = now.format(timeFormatter)

        val condition = wmoCodeToCondition(weatherCode)

        return WeatherData(
            actualTemp = actualTemp,
            realFeel = realFeel,
            heatLine = heatLine,
            verdict = verdict,
            verdictType = verdictType,
            coatAdvice = coatAdvice,
            tonightLine = tonightLine,
            tonightLow = tonightLow,
            rainLine = rainLine,
            isRainLikely = isRainLikely,
            mosquitoKillOff = mosquitoKillOff,
            snowCelebration = snowCelebration,
            dewPointStory = dewPointStory,
            afterDarkDrop = afterDarkDrop,
            dewPoint = dewPoint,
            humidity = humidity,
            windSpeedMph = windSpeedMph,
            windGustsMph = windGustsMph,
            weatherCondition = condition,
            weatherCode = weatherCode,
            isDay = isDay,
            fetchedAtEpochMs = fetchTimeMs,
            updatedTimeFormatted = updatedFormatted
        )
    }

    /**
     * Computes the lowest real feel between today's SUNSET and 7:00 AM tomorrow.
     */
    fun extractTonightLowRealFeel(
        hourlyObj: JSONObject?,
        dailyObj: JSONObject?,
        now: ZonedDateTime
    ): Int? {
        if (hourlyObj == null) return null
        val times = hourlyObj.optJSONArray("time") ?: return null
        val apparentTemps = hourlyObj.optJSONArray("apparent_temperature") ?: return null

        // Determine sunset time
        val sunsetTime = resolveSunsetTime(dailyObj, now)

        // Window end is 7:00 AM tomorrow (or 7:00 AM today if currently before 7 AM)
        val (windowStart, windowEnd) = if (now.hour < 7) {
            val prevSunset = sunsetTime.minusDays(1)
            val endToday7Am = now.toLocalDate().atTime(7, 0).atZone(GREENVILLE_ZONE)
            Pair(prevSunset, endToday7Am)
        } else {
            val endTomorrow7Am = now.toLocalDate().plusDays(1).atTime(7, 0).atZone(GREENVILLE_ZONE)
            Pair(sunsetTime, endTomorrow7Am)
        }

        var lowest: Double? = null

        for (i in 0 until times.length()) {
            val timeStr = times.optString(i)
            if (timeStr.isBlank()) continue
            try {
                val parsed = LocalDateTime.parse(timeStr).atZone(GREENVILLE_ZONE)
                // Window from sunset to 7:00 AM tomorrow
                if (!parsed.isBefore(windowStart) && !parsed.isAfter(windowEnd)) {
                    val temp = apparentTemps.optDouble(i)
                    if (!temp.isNaN()) {
                        if (lowest == null || temp < lowest) {
                            lowest = temp
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        return lowest?.roundToInt()
    }

    /**
     * After-Dark Drop (v1.6). Bryan's observation: winter nights come in two
     * kinds — some drop and then hold steady and foggy, others drop like a
     * rock. The number is the temperature at sundown minus the overnight low,
     * both read from the hourly AIR temperature (temperature_2m) over the same
     * sunset-to-7 AM window the Tonight line already uses. The modes are real
     * meteorology: a clear, calm night lets the day's heat escape straight up
     * (radiational cooling — big drop, hard frost when the low reaches 28°);
     * a cloud or fog deck works like a blanket (small drop, holds steady).
     * Fog counts as present when any overnight hour carries a fog WMO code
     * (45/48). Missing hourly air temperatures: the card stays hidden.
     */
    fun evaluateAfterDarkDrop(
        hourlyObj: JSONObject?,
        dailyObj: JSONObject?,
        now: ZonedDateTime
    ): AfterDarkDropData {
        val unavailable = AfterDarkDropData(isAvailable = false)
        if (hourlyObj == null) return unavailable
        val times = hourlyObj.optJSONArray("time") ?: return unavailable
        val airTemps = hourlyObj.optJSONArray("temperature_2m") ?: return unavailable
        val codes = hourlyObj.optJSONArray("weather_code")

        val sunsetTime = resolveSunsetTime(dailyObj, now)
        val (windowStart, windowEnd) = if (now.hour < 7) {
            val prevSunset = sunsetTime.minusDays(1)
            val endToday7Am = now.toLocalDate().atTime(7, 0).atZone(GREENVILLE_ZONE)
            Pair(prevSunset, endToday7Am)
        } else {
            val endTomorrow7Am = now.toLocalDate().plusDays(1).atTime(7, 0).atZone(GREENVILLE_ZONE)
            Pair(sunsetTime, endTomorrow7Am)
        }

        var sundownTemp: Double? = null
        var sundownDiffMs = Long.MAX_VALUE
        var overnightLow: Double? = null
        var fogOvernight = false

        val len = minOf(times.length(), airTemps.length())
        for (i in 0 until len) {
            val timeStr = times.optString(i)
            if (timeStr.isBlank()) continue
            val parsed = try {
                LocalDateTime.parse(timeStr).atZone(GREENVILLE_ZONE)
            } catch (_: Exception) {
                continue
            }
            if (airTemps.isNull(i)) continue
            val temp = airTemps.optDouble(i)
            if (temp.isNaN()) continue

            // Sundown temperature: the hourly entry nearest to sunset itself.
            val diffMs = abs(parsed.toInstant().toEpochMilli() - windowStart.toInstant().toEpochMilli())
            if (diffMs < sundownDiffMs) {
                sundownDiffMs = diffMs
                sundownTemp = temp
            }

            if (!parsed.isBefore(windowStart) && !parsed.isAfter(windowEnd)) {
                if (overnightLow == null || temp < overnightLow) {
                    overnightLow = temp
                }
                val code = codes?.optInt(i, -1) ?: -1
                if (code == 45 || code == 48) {
                    fogOvernight = true
                }
            }
        }

        val sundown = sundownTemp ?: return unavailable
        val low = overnightLow ?: return unavailable

        val sundownRounded = sundown.roundToInt()
        val lowRounded = low.roundToInt()
        val drop = sundownRounded - lowRounded
        val frostNote = if (lowRounded <= HARD_FROST_THRESHOLD_F) " Hard frost by morning." else ""
        val fromTo = "From $sundownRounded° at sundown to $lowRounded° by morning."

        return when {
            drop <= 0 -> AfterDarkDropData(
                isAvailable = true,
                dropDegrees = drop,
                sundownTemp = sundownRounded,
                overnightLow = lowRounded,
                mode = AfterDarkMode.STEADY,
                headline = "After dark tonight: no drop — holds steady.",
                detail = "From $sundownRounded° at sundown, and it never falls below $lowRounded° — warmer air holds the night up."
            )
            drop >= AFTER_DARK_BIG_DROP_F -> AfterDarkDropData(
                isAvailable = true,
                dropDegrees = drop,
                sundownTemp = sundownRounded,
                overnightLow = lowRounded,
                mode = AfterDarkMode.ROCK,
                headline = "After dark tonight: drops $drop° — falls like a rock.",
                detail = "$fromTo Clear, calm air lets the day's heat escape straight up.$frostNote"
            )
            drop <= AFTER_DARK_SMALL_DROP_F -> AfterDarkDropData(
                isAvailable = true,
                dropDegrees = drop,
                sundownTemp = sundownRounded,
                overnightLow = lowRounded,
                mode = AfterDarkMode.STEADY,
                headline = "After dark tonight: only $drop° — holds steady.",
                detail = if (fogOvernight) {
                    "$fromTo Fog is in the overnight forecast — the low cloud deck works like a blanket."
                } else {
                    "$fromTo A cloud blanket holds the day's heat in close."
                }
            )
            else -> AfterDarkDropData(
                isAvailable = true,
                dropDegrees = drop,
                sundownTemp = sundownRounded,
                overnightLow = lowRounded,
                mode = AfterDarkMode.MIDDLE,
                headline = "After dark tonight: drops $drop° — a middle night.",
                detail = "$fromTo Part blanket, part escape.$frostNote"
            )
        }
    }

    private fun resolveSunsetTime(dailyObj: JSONObject?, now: ZonedDateTime): ZonedDateTime {
        val defaultSunset = now.toLocalDate().atTime(18, 30).atZone(GREENVILLE_ZONE)
        if (dailyObj == null) return defaultSunset
        val sunsets = dailyObj.optJSONArray("sunset") ?: return defaultSunset
        if (sunsets.length() == 0) return defaultSunset
        val sunsetIso = sunsets.optString(0)
        if (sunsetIso.isBlank()) return defaultSunset
        return try {
            LocalDateTime.parse(sunsetIso).atZone(GREENVILLE_ZONE)
        } catch (_: Exception) {
            defaultSunset
        }
    }

    /**
     * Rain line: trigger only at 50% probability or higher.
     * Likely: "Rain likely after [time] — umbrella weather."
     * Not likely at all: "Dry all day."
     */
    fun evaluateRainLine(
        hourlyObj: JSONObject?,
        currentWeatherCode: Int,
        now: ZonedDateTime
    ): Pair<String, Boolean> {
        if (hourlyObj != null) {
            val times = hourlyObj.optJSONArray("time")
            val probs = hourlyObj.optJSONArray("precipitation_probability")
            if (times != null && probs != null) {
                val hourFormatter = DateTimeFormatter.ofPattern("h a", Locale.US)
                val lookaheadEnd = now.plusHours(24)

                for (i in 0 until times.length()) {
                    val timeStr = times.optString(i)
                    if (timeStr.isBlank()) continue
                    try {
                        val parsed = LocalDateTime.parse(timeStr).atZone(GREENVILLE_ZONE)
                        // Look at future hours within the next 24 hours
                        if (!parsed.isBefore(now.minusMinutes(30)) && !parsed.isAfter(lookaheadEnd)) {
                            val prob = probs.optInt(i, 0)
                            if (prob >= 50) {
                                val timeLabel = parsed.format(hourFormatter)
                                return Pair("Rain likely after $timeLabel — umbrella weather.", true)
                            }
                        }
                    } catch (_: Exception) {}
                }
            }
        }

        // If rain currently falling, fallback to likely
        if (isRainingWmoCode(currentWeatherCode)) {
            val timeLabel = now.format(DateTimeFormatter.ofPattern("h a", Locale.US))
            return Pair("Rain likely after $timeLabel — umbrella weather.", true)
        }

        return Pair("Dry all day.", false)
    }

    private fun isRainingWmoCode(code: Int): Boolean {
        return code in 51..67 || code in 80..82 || code in 95..99
    }

    fun wmoCodeToCondition(code: Int): String {
        return when (code) {
            0 -> "Clear Sky"
            1 -> "Mainly Clear"
            2 -> "Partly Cloudy"
            3 -> "Overcast"
            45, 48 -> "Foggy"
            51, 53, 55 -> "Drizzle"
            56, 57 -> "Freezing Drizzle"
            61, 63 -> "Rain"
            65 -> "Heavy Rain"
            66, 67 -> "Freezing Rain"
            71, 73, 75, 77 -> "Snow"
            80, 81, 82 -> "Rain Showers"
            85, 86 -> "Snow Showers"
            95, 96, 99 -> "Thunderstorm"
            else -> "Fair"
        }
    }

    /**
     * Returns a copy of the daily object with every day-length array sliced to
     * start at [today]. The API request uses past_days=1, so index 0 of the raw
     * daily arrays is yesterday; slicing restores "index 0 = today" for all
     * downstream consumers. If [today] is not found in the daily time array,
     * the original object is returned unchanged.
     */
    fun sliceDailyFromToday(dailyObj: JSONObject?, today: LocalDate): JSONObject? {
        if (dailyObj == null) return null
        val times = dailyObj.optJSONArray("time") ?: return dailyObj
        var startIndex = -1
        for (i in 0 until times.length()) {
            val dateStr = times.optString(i)
            if (dateStr.isBlank()) continue
            val parsed = try {
                LocalDate.parse(dateStr)
            } catch (_: Exception) {
                continue
            }
            if (parsed == today) {
                startIndex = i
                break
            }
        }
        if (startIndex <= 0) return dailyObj

        val sliced = JSONObject()
        val keys = dailyObj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = dailyObj.opt(key)
            if (value is JSONArray && value.length() == times.length()) {
                val sub = JSONArray()
                for (i in startIndex until value.length()) {
                    sub.put(value.opt(i))
                }
                sliced.put(key, sub)
            } else {
                sliced.put(key, value)
            }
        }
        return sliced
    }

    /**
     * Dew point story detection (v1.5). A day is a DEW POINT STORY day when the
     * dew point moves a lot while the air temperature barely moves — the feel
     * follows the dew point, not the thermometer. Two triggers, either is enough:
     *  A) Across today: dew point at 3 PM minus dew point at 7 AM swings by
     *     8°F or more while the air temperature moves 3°F or less over the
     *     same two hours.
     *  B) Versus yesterday: at the current hour, today's dew point differs
     *     from yesterday's same-hour dew point by 8°F or more while the air
     *     temperature differs by 3°F or less.
     * Falling dew point = air drying out and turning raw; rising = moist
     * (tropical) air moving in. Anything else: not a story day, stays quiet.
     */
    fun evaluateDewPointStory(hourlyObj: JSONObject?, now: ZonedDateTime): DewPointStoryData {
        val quiet = DewPointStoryData(isStoryDay = false)
        if (hourlyObj == null) return quiet
        val times = hourlyObj.optJSONArray("time") ?: return quiet
        val dewPoints = hourlyObj.optJSONArray("dew_point_2m") ?: return quiet
        val temps = hourlyObj.optJSONArray("temperature_2m") ?: return quiet

        // Index hourly entries by their local date-time for exact-hour lookups.
        val byTime = HashMap<LocalDateTime, Pair<Double, Double>>()
        val len = minOf(times.length(), minOf(dewPoints.length(), temps.length()))
        for (i in 0 until len) {
            val timeStr = times.optString(i)
            if (timeStr.isBlank()) continue
            val parsed = try {
                LocalDateTime.parse(timeStr)
            } catch (_: Exception) {
                continue
            }
            if (dewPoints.isNull(i) || temps.isNull(i)) continue
            val dew = dewPoints.optDouble(i)
            val temp = temps.optDouble(i)
            if (dew.isNaN() || temp.isNaN()) continue
            byTime[parsed] = Pair(dew, temp)
        }
        if (byTime.isEmpty()) return quiet

        fun storyFor(dewDelta: Double): DewPointStoryData {
            val direction = if (dewDelta < 0) DewPointDirection.FALLING else DewPointDirection.RISING
            val detail = if (direction == DewPointDirection.FALLING) {
                "The air is drying out and turning raw — it will feel colder than the number says."
            } else {
                "Moist air is moving in — it will feel heavier than the number says."
            }
            return DewPointStoryData(
                isStoryDay = true,
                direction = direction,
                headline = "Today's feel is a dew point story — the air itself is changing.",
                detail = detail
            )
        }

        val today = now.toLocalDate()

        // Trigger A: morning (7 AM) to afternoon (3 PM) swing across today.
        val morning = byTime[today.atTime(7, 0)]
        val afternoon = byTime[today.atTime(15, 0)]
        if (morning != null && afternoon != null) {
            val dewDelta = afternoon.first - morning.first
            val tempDelta = afternoon.second - morning.second
            if (abs(dewDelta) >= DEW_POINT_SWING_THRESHOLD_F &&
                abs(tempDelta) <= TEMP_FLAT_THRESHOLD_F
            ) {
                return storyFor(dewDelta)
            }
        }

        // Trigger B: same hour, today versus yesterday.
        val nowHour = now.toLocalDateTime().withMinute(0).withSecond(0).withNano(0)
        val todayNow = byTime[nowHour]
        val yesterdayNow = byTime[nowHour.minusDays(1)]
        if (todayNow != null && yesterdayNow != null) {
            val dewDelta = todayNow.first - yesterdayNow.first
            val tempDelta = todayNow.second - yesterdayNow.second
            if (abs(dewDelta) >= DEW_POINT_SWING_THRESHOLD_F &&
                abs(tempDelta) <= TEMP_FLAT_THRESHOLD_F
            ) {
                return storyFor(dewDelta)
            }
        }

        return quiet
    }

    fun evaluateMosquitoKillOff(dailyObj: JSONObject?): MosquitoKillOffData {
        if (dailyObj == null) {
            return MosquitoKillOffData(
                bigLine = "Forecast unavailable",
                subLine = null
            )
        }

        val times = dailyObj.optJSONArray("time")
        val minTemps = dailyObj.optJSONArray("temperature_2m_min")

        if (times == null || minTemps == null || times.length() == 0 || minTemps.length() == 0) {
            return MosquitoKillOffData(
                bigLine = "Forecast unavailable",
                subLine = null
            )
        }

        val dateFormatter = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US)
        val len = minOf(times.length(), minTemps.length())

        var killOffDate: LocalDate? = null
        var killOffTemp: Int? = null

        var coldestDate: LocalDate? = null
        var coldestTemp: Int? = null

        for (i in 0 until len) {
            val dateStr = times.optString(i)
            if (dateStr.isBlank()) continue
            val parsedDate = try {
                LocalDate.parse(dateStr)
            } catch (_: Exception) {
                continue
            }

            if (minTemps.isNull(i)) continue
            val tempDouble = minTemps.optDouble(i)
            if (tempDouble.isNaN()) continue
            val roundedTemp = tempDouble.roundToInt()

            // Track the coldest night across the forecast
            if (coldestTemp == null || roundedTemp < coldestTemp) {
                coldestTemp = roundedTemp
                coldestDate = parsedDate
            }

            // Find the FIRST date whose low is 28°F or colder
            if (roundedTemp <= 28 && killOffDate == null) {
                killOffDate = parsedDate
                killOffTemp = roundedTemp
            }
        }

        return when {
            killOffDate != null && killOffTemp != null -> {
                val formattedDate = killOffDate.format(dateFormatter)
                MosquitoKillOffData(
                    bigLine = "Kill-off: $formattedDate",
                    subLine = "Low $killOffTemp° that night — a hard freeze ends mosquito season."
                )
            }
            coldestDate != null && coldestTemp != null -> {
                val formattedColdestDate = coldestDate.format(dateFormatter)
                MosquitoKillOffData(
                    bigLine = "No kill-off night in the forecast yet",
                    subLine = "Coldest night ahead: $formattedColdestDate — $coldestTemp°. Not cold enough."
                )
            }
            else -> {
                MosquitoKillOffData(
                    bigLine = "Forecast unavailable",
                    subLine = null
                )
            }
        }
    }

    /**
     * Snow detection: honest evaluation of current code, hourly codes today, and daily snowfall_sum today.
     *
     * Celebration gate (v1.7, Bryan's rule after the Dec 17, 2026 false alarm):
     * a snow SIGNAL alone no longer fires the banner, the falling-snow
     * animation, or the first-snow notification. On Dec 17 the feed modeled a
     * trace — snowfall_sum 0.03 in, one snow-code hour at 36.6°F — on a day
     * that was rain showers, and the app threw a first-snow party over it.
     * Now the celebration fires only when BOTH hold:
     *  1. The day's forecast snow amount is real: snowfall_sum >=
     *     [SNOW_CELEBRATION_MIN_IN] inches.
     *  2. Temperatures support snow holding: every air temperature inside
     *     the snow window (today's hours carrying a snow code or snowfall)
     *     is at or below [SNOW_HOLD_MAX_TEMP_F]. If no snow window can be
     *     identified from the hourly rows, the day's coldest hourly air
     *     temperature must be at or below that same line.
     * Below the gate the day just shows cold, like any other cold day.
     */
    fun evaluateSnowToday(
        currentWeatherCode: Int,
        hourlyObj: JSONObject?,
        dailyObj: JSONObject?,
        now: ZonedDateTime
    ): SnowCelebrationData {
        val today = now.toLocalDate()

        // 1. Current weather code
        val isCurrentSnow = currentWeatherCode in SNOW_WEATHER_CODES

        // 2. Scan today's hourly rows once: any snow signal, the air
        // temperature at each snow hour (the snow window), and the day's
        // coldest hourly air temperature (fallback for the gate).
        var isHourlySnow = false
        val snowWindowTempsF = mutableListOf<Double>()
        var coldestHourTodayF: Double? = null
        var currentHourTempF: Double? = null
        if (hourlyObj != null) {
            val times = hourlyObj.optJSONArray("time")
            val codes = hourlyObj.optJSONArray("weather_code")
            val airTemps = hourlyObj.optJSONArray("temperature_2m")
            val snowfalls = hourlyObj.optJSONArray("snowfall")
            if (times != null) {
                val nowHour = now.toLocalDateTime().withMinute(0).withSecond(0).withNano(0)
                for (i in 0 until times.length()) {
                    val timeStr = times.optString(i)
                    if (timeStr.isBlank()) continue
                    val hourDateTime = try {
                        LocalDateTime.parse(timeStr)
                    } catch (_: Exception) {
                        continue
                    }
                    if (hourDateTime.toLocalDate() != today) continue
                    val temp = airTemps?.optDouble(i, Double.NaN) ?: Double.NaN
                    if (!temp.isNaN()) {
                        if (coldestHourTodayF == null || temp < coldestHourTodayF) {
                            coldestHourTodayF = temp
                        }
                        if (hourDateTime == nowHour) {
                            currentHourTempF = temp
                        }
                    }
                    val code = codes?.optInt(i, -1) ?: -1
                    val snowfall = snowfalls?.optDouble(i, 0.0) ?: 0.0
                    if (code in SNOW_WEATHER_CODES || (!snowfall.isNaN() && snowfall > 0.0)) {
                        isHourlySnow = true
                        if (!temp.isNaN()) {
                            snowWindowTempsF.add(temp)
                        }
                    }
                }
            }
        }
        // Snowing right now counts as a snow window of one: the current hour.
        if (isCurrentSnow && snowWindowTempsF.isEmpty() && currentHourTempF != null) {
            snowWindowTempsF.add(currentHourTempF)
        }

        // 3. Daily snowfall_sum today > 0
        var dailySnowfallSumToday = 0.0
        var isDailySnow = false
        if (dailyObj != null) {
            val dailyTimes = dailyObj.optJSONArray("time")
            val dailySnowSums = dailyObj.optJSONArray("snowfall_sum")
            if (dailyTimes != null && dailySnowSums != null) {
                val len = minOf(dailyTimes.length(), dailySnowSums.length())
                for (i in 0 until len) {
                    val dateStr = dailyTimes.optString(i)
                    if (dateStr.isBlank()) continue
                    val parsedDate = try {
                        LocalDate.parse(dateStr)
                    } catch (_: Exception) {
                        continue
                    }
                    if (parsedDate == today) {
                        val snowVal = dailySnowSums.optDouble(i, 0.0)
                        if (!snowVal.isNaN() && snowVal > 0.0) {
                            dailySnowfallSumToday = snowVal
                            isDailySnow = true
                        }
                        break
                    }
                }
            }
        }

        val anySnowSignal = isCurrentSnow || isHourlySnow || isDailySnow
        val enoughSnow = dailySnowfallSumToday >= SNOW_CELEBRATION_MIN_IN
        val tempsSupportSnow = if (snowWindowTempsF.isNotEmpty()) {
            snowWindowTempsF.all { it <= SNOW_HOLD_MAX_TEMP_F }
        } else {
            coldestHourTodayF != null && coldestHourTodayF <= SNOW_HOLD_MAX_TEMP_F
        }
        val isSnowToday = anySnowSignal && enoughSnow && tempsSupportSnow

        if (!isSnowToday) {
            return SnowCelebrationData(
                isSnowToday = false,
                headline = "",
                subLine = "",
                snowfallSumToday = 0.0
            )
        }

        val subLine = if (dailySnowfallSumToday > 0.0) {
            val formattedAmount = formatSnowAmount(dailySnowfallSumToday)
            "Snow expected today: $formattedAmount in."
        } else {
            "Snow is in the air over Greenville County today."
        }

        return SnowCelebrationData(
            isSnowToday = true,
            headline = "IT'S SNOWING IN THE 864!",
            subLine = subLine,
            snowfallSumToday = dailySnowfallSumToday
        )
    }

    private fun formatSnowAmount(amount: Double): String {
        return if (amount == amount.toLong().toDouble()) {
            amount.toLong().toString()
        } else {
            val s = String.format(Locale.US, "%.2f", amount)
            s.trimEnd('0').trimEnd('.')
        }
    }

    companion object {
        const val GREENVILLE_LATITUDE = 34.8526
        const val GREENVILLE_LONGITUDE = -82.3940
        const val TIMEZONE_ID = "America/New_York"
        val GREENVILLE_ZONE: ZoneId = ZoneId.of(TIMEZONE_ID)

        val SNOW_WEATHER_CODES = setOf(71, 73, 75, 77, 85, 86)

        // Snow celebration gate (v1.7): the first-snow banner, the falling-
        // snow animation, and the first-snow notification fire only when the
        // day's forecast snowfall_sum reaches a real amount AND the snow-
        // window air temperatures can hold snow. Set after the Dec 17, 2026
        // false alarm, when a 0.03 in trace triggered the full celebration
        // on a rain-shower day.
        const val SNOW_CELEBRATION_MIN_IN = 0.1
        const val SNOW_HOLD_MAX_TEMP_F = 36.0

        // Dew point story thresholds (v1.5 spec): dew point swing of 8°F or
        // more while the air temperature moves 3°F or less.
        const val DEW_POINT_SWING_THRESHOLD_F = 8.0
        const val TEMP_FLAT_THRESHOLD_F = 3.0

        // After-Dark Drop thresholds (v1.6): a fall of 10°F or more from
        // sundown to the overnight low is a "falls like a rock" night; 5°F
        // or less is a blanket night that "holds steady." An overnight low
        // at or below 28°F earns the hard-frost note (same 28° line the
        // mosquito kill-off card uses).
        const val AFTER_DARK_BIG_DROP_F = 10
        const val AFTER_DARK_SMALL_DROP_F = 5
        const val HARD_FROST_THRESHOLD_F = 28

        const val API_URL =
            "https://api.open-meteo.com/v1/forecast?latitude=34.8526&longitude=-82.394&current=temperature_2m,apparent_temperature,relative_humidity_2m,dew_point_2m,wind_speed_10m,wind_gusts_10m,weather_code,is_day&hourly=temperature_2m,apparent_temperature,dew_point_2m,precipitation_probability,snowfall,weather_code&daily=sunset,temperature_2m_min,snowfall_sum,weather_code&forecast_days=16&past_days=1&temperature_unit=fahrenheit&wind_speed_unit=mph&precipitation_unit=inch&timezone=America%2FNew_York"
    }
}
