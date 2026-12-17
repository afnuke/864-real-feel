package com.afnuke.realfeel

import com.afnuke.realfeel.data.AfterDarkMode
import com.afnuke.realfeel.data.CoatAdviceType
import com.afnuke.realfeel.data.DewPointDirection
import com.afnuke.realfeel.data.VerdictType
import com.afnuke.realfeel.data.WeatherRepository
import com.afnuke.realfeel.notify.FirstSnowStore
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDateTime
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
class WeatherRepositoryTest {

    private val repository = WeatherRepository()

    private fun createMockJson(
        actualTemp: Double,
        realFeel: Double,
        now: ZonedDateTime = ZonedDateTime.of(2026, 11, 2, 14, 0, 0, 0, WeatherRepository.GREENVILLE_ZONE),
        sunsetIso: String? = null,
        hourlyTemps: List<Double>? = null,
        hourlyAirTemps: List<Double>? = null,
        hourlyProbs: List<Int>? = null,
        dailyDates: List<String>? = null,
        dailyMinTemps: List<Double>? = null,
        currentWeatherCode: Int = 0,
        hourlyWeatherCodes: List<Int>? = null,
        dailySnowfallSums: List<Double>? = null,
        windSpeedMph: Double = 5.0,
        windGustsMph: Double? = null
    ): JSONObject {
        val root = JSONObject()

        val current = JSONObject().apply {
            put("temperature_2m", actualTemp)
            put("apparent_temperature", realFeel)
            put("relative_humidity_2m", 65.0)
            put("wind_speed_10m", windSpeedMph)
            if (windGustsMph != null) {
                put("wind_gusts_10m", windGustsMph)
            }
            put("weather_code", currentWeatherCode)
            put("is_day", 1)
        }
        root.put("current", current)

        val hourly = JSONObject()
        val times = JSONArray()
        val apparentTemps = JSONArray()
        val airTemps = JSONArray()
        val probs = JSONArray()
        val weatherCodes = JSONArray()

        for (h in 0..24) {
            val hourTime = now.plusHours(h.toLong())
            times.put(hourTime.toLocalDateTime().toString())
            val temp = hourlyTemps?.getOrNull(h) ?: realFeel
            apparentTemps.put(temp)
            val airTemp = hourlyAirTemps?.getOrNull(h) ?: hourlyTemps?.getOrNull(h) ?: realFeel
            airTemps.put(airTemp)
            val prob = hourlyProbs?.getOrNull(h) ?: 0
            probs.put(prob)
            val code = hourlyWeatherCodes?.getOrNull(h) ?: 0
            weatherCodes.put(code)
        }
        hourly.put("time", times)
        hourly.put("apparent_temperature", apparentTemps)
        hourly.put("temperature_2m", airTemps)
        hourly.put("precipitation_probability", probs)
        hourly.put("weather_code", weatherCodes)
        root.put("hourly", hourly)

        val daily = JSONObject()
        val sunsets = JSONArray().apply {
            put(sunsetIso ?: (now.toLocalDate().toString() + "T18:30"))
        }
        daily.put("sunset", sunsets)

        if (dailyDates != null) {
            val dailyTimes = JSONArray()
            dailyDates.forEach { dailyTimes.put(it) }
            daily.put("time", dailyTimes)

            if (dailyMinTemps != null) {
                val dailyMins = JSONArray()
                dailyMinTemps.forEach { dailyMins.put(it) }
                daily.put("temperature_2m_min", dailyMins)
            }

            if (dailySnowfallSums != null) {
                val dailySnows = JSONArray()
                dailySnowfallSums.forEach { dailySnows.put(it) }
                daily.put("snowfall_sum", dailySnows)
            }
        }

        root.put("daily", daily)

        return root
    }

    @Test
    fun testHeatLineWhen95OrAbove() {
        val fixedTime = ZonedDateTime.of(2026, 11, 2, 14, 0, 0, 0, WeatherRepository.GREENVILLE_ZONE)
        val epochMs = fixedTime.toInstant().toEpochMilli()

        // Real feel 95°F -> Dangerously hot
        val hotJson = createMockJson(actualTemp = 90.0, realFeel = 96.0, now = fixedTime)
        val hotData = repository.parseWeatherJson(hotJson, epochMs)
        assertNotNull(hotData.heatLine)
        assertEquals("Dangerously hot — shade, water, and breaks.", hotData.heatLine)

        // Real feel 94°F -> null (hidden)
        val normalJson = createMockJson(actualTemp = 90.0, realFeel = 94.0, now = fixedTime)
        val normalData = repository.parseWeatherJson(normalJson, epochMs)
        assertNull(normalData.heatLine)
    }

    @Test
    fun testTonightLineAndSunsetAnchoredWindow() {
        val now = ZonedDateTime.of(2026, 11, 2, 14, 0, 0, 0, WeatherRepository.GREENVILLE_ZONE)
        val epochMs = now.toInstant().toEpochMilli()
        val sunsetIso = now.toLocalDate().toString() + "T19:00"

        // Hourly: before sunset (h=0..4, 2 PM..6 PM) is 65°, after sunset (h=5..14, 7 PM..4 AM) drops to 48°
        val json = createMockJson(
            actualTemp = 68.0,
            realFeel = 65.0,
            now = now,
            sunsetIso = sunsetIso,
            hourlyTemps = List(25) { h -> if (h in 5..14) 48.0 else 65.0 }
        )
        val data = repository.parseWeatherJson(json, epochMs)
        assertEquals("Tonight after dark: 48°", data.tonightLine)
        assertEquals(48, data.tonightLow)
    }

    @Test
    fun testCoatTonightHeadlineExactWording() {
        val now = ZonedDateTime.of(2026, 11, 2, 14, 0, 0, 0, WeatherRepository.GREENVILLE_ZONE)
        val epochMs = now.toInstant().toEpochMilli()
        val sunsetIso = now.toLocalDate().toString() + "T18:00"

        // Warm now (68°), but drops below 55° tonight (49°) after sunset
        val json = createMockJson(
            actualTemp = 70.0,
            realFeel = 68.0,
            now = now,
            sunsetIso = sunsetIso,
            hourlyTemps = List(25) { h -> if (h in 5..14) 49.0 else 68.0 }
        )
        val data = repository.parseWeatherJson(json, epochMs)
        assertEquals(CoatAdviceType.COAT_TONIGHT, data.coatAdvice.type)
        assertEquals("Coat weather after dark.", data.coatAdvice.headline)
    }

    @Test
    fun testCoatAdviceCalmWind58NoCoat() {
        val now = ZonedDateTime.of(2026, 11, 2, 14, 0, 0, 0, WeatherRepository.GREENVILLE_ZONE)
        val epochMs = now.toInstant().toEpochMilli()

        // Calm wind (<8 mph) at 58°: wind changes nothing
        val json = createMockJson(actualTemp = 60.0, realFeel = 58.0, now = now, windSpeedMph = 5.0)
        val data = repository.parseWeatherJson(json, epochMs)
        assertEquals(CoatAdviceType.NO_COAT, data.coatAdvice.type)
        assertEquals("No coat needed.", data.coatAdvice.headline)
    }

    @Test
    fun testCoatAdviceBreezy58JacketWeather() {
        val now = ZonedDateTime.of(2026, 11, 2, 14, 0, 0, 0, WeatherRepository.GREENVILLE_ZONE)
        val epochMs = now.toInstant().toEpochMilli()

        // Breezy (8-14 mph) at 58° -> "Jacket weather."
        val json = createMockJson(actualTemp = 60.0, realFeel = 58.0, now = now, windSpeedMph = 11.0)
        val data = repository.parseWeatherJson(json, epochMs)
        assertEquals("Jacket weather.", data.coatAdvice.headline)
        assertEquals("Feels 58° with a breeze at 11 mph.", data.coatAdvice.detail)
    }

    @Test
    fun testCoatAdviceWindy58BlameTheWind() {
        val now = ZonedDateTime.of(2026, 11, 2, 14, 0, 0, 0, WeatherRepository.GREENVILLE_ZONE)
        val epochMs = now.toInstant().toEpochMilli()

        // Windy (15-24 mph) at 58° -> "Coat weather — blame the wind."
        val json = createMockJson(actualTemp = 60.0, realFeel = 58.0, now = now, windSpeedMph = 17.0)
        val data = repository.parseWeatherJson(json, epochMs)
        assertEquals("Coat weather — blame the wind.", data.coatAdvice.headline)
        assertEquals("Feels 58°, but wind at 17 mph cuts through a light layer.", data.coatAdvice.detail)
    }

    @Test
    fun testCoatAdviceWindy49DressForTheWind() {
        val now = ZonedDateTime.of(2026, 11, 2, 14, 0, 0, 0, WeatherRepository.GREENVILLE_ZONE)
        val epochMs = now.toInstant().toEpochMilli()

        // Coat weather (feel under 55°) with wind 15+ keeps the headline, wind-aware detail
        val json = createMockJson(actualTemp = 52.0, realFeel = 49.0, now = now, windSpeedMph = 15.0)
        val data = repository.parseWeatherJson(json, epochMs)
        assertEquals(CoatAdviceType.COAT_NOW, data.coatAdvice.type)
        assertEquals("Coat weather.", data.coatAdvice.headline)
        assertEquals("Feels 49°, wind 15 mph — dress for the wind, not the number.", data.coatAdvice.detail)
    }

    @Test
    fun testCoatAdviceGusts28HoldYourHat() {
        val now = ZonedDateTime.of(2026, 11, 2, 14, 0, 0, 0, WeatherRepository.GREENVILLE_ZONE)
        val epochMs = now.toInstant().toEpochMilli()

        // Gusts 25+ append the gust note to the detail
        val json = createMockJson(
            actualTemp = 60.0,
            realFeel = 58.0,
            now = now,
            windSpeedMph = 17.0,
            windGustsMph = 28.0
        )
        val data = repository.parseWeatherJson(json, epochMs)
        assertEquals(28, data.windGustsMph)
        assertEquals("Coat weather — blame the wind.", data.coatAdvice.headline)
        assertEquals(
            "Feels 58°, but wind at 17 mph cuts through a light layer. Gusts to 28 mph — hold your hat.",
            data.coatAdvice.detail
        )
    }

    @Test
    fun testRainLineFiftyPercentThreshold() {
        val now = ZonedDateTime.of(2026, 11, 2, 14, 0, 0, 0, WeatherRepository.GREENVILLE_ZONE)
        val epochMs = now.toInstant().toEpochMilli()

        // Probability 40% -> Dry all day
        val dryJson = createMockJson(
            actualTemp = 65.0,
            realFeel = 65.0,
            now = now,
            hourlyProbs = List(25) { 40 }
        )
        val dryData = repository.parseWeatherJson(dryJson, epochMs)
        assertEquals("Dry all day.", dryData.rainLine)

        // Probability 50% or above -> Rain likely after [time] — umbrella weather.
        val rainJson = createMockJson(
            actualTemp = 65.0,
            realFeel = 65.0,
            now = now,
            hourlyProbs = List(25) { h -> if (h == 3) 55 else 10 }
        )
        val rainData = repository.parseWeatherJson(rainJson, epochMs)
        assertTrue(rainData.rainLine.startsWith("Rain likely after "))
        assertTrue(rainData.rainLine.endsWith(" — umbrella weather."))
    }

    @Test
    fun testVerdictLineCalculations() {
        val now = ZonedDateTime.of(2026, 11, 2, 14, 0, 0, 0, WeatherRepository.GREENVILLE_ZONE)
        val epochMs = now.toInstant().toEpochMilli()

        val coolerJson = createMockJson(actualTemp = 64.0, realFeel = 57.0, now = now)
        val coolerData = repository.parseWeatherJson(coolerJson, epochMs)
        assertEquals(VerdictType.COOLER, coolerData.verdictType)
        assertEquals("Feels cooler than the thermometer says.", coolerData.verdict)

        val warmerJson = createMockJson(actualTemp = 60.0, realFeel = 66.0, now = now)
        val warmerData = repository.parseWeatherJson(warmerJson, epochMs)
        assertEquals(VerdictType.WARMER, warmerData.verdictType)
        assertEquals("Feels warmer than the thermometer says.", warmerData.verdict)

        val sameJson = createMockJson(actualTemp = 62.0, realFeel = 62.4, now = now)
        val sameData = repository.parseWeatherJson(sameJson, epochMs)
        assertEquals(VerdictType.SAME, sameData.verdictType)
        assertEquals("Feels just like it reads.", sameData.verdict)
    }

    @Test
    fun testMosquitoKillOffFoundFirstDate() {
        // Daily forecast where first date <= 28° is Tuesday, November 17 (26°)
        val dates = listOf(
            "2026-11-15",
            "2026-11-16",
            "2026-11-17",
            "2026-11-18"
        )
        val temps = listOf(42.0, 31.0, 26.2, 24.0)

        val json = createMockJson(
            actualTemp = 60.0,
            realFeel = 60.0,
            dailyDates = dates,
            dailyMinTemps = temps
        )
        val data = repository.parseWeatherJson(json, System.currentTimeMillis())

        assertEquals("Kill-off: Tuesday, November 17", data.mosquitoKillOff.bigLine)
        assertEquals("Low 26° that night — a hard freeze ends mosquito season.", data.mosquitoKillOff.subLine)
    }

    @Test
    fun testMosquitoKillOffExactly28Degrees() {
        // Daily forecast where low hits exactly 28°
        val dates = listOf(
            "2026-11-18"
        )
        val temps = listOf(28.0)

        val json = createMockJson(
            actualTemp = 60.0,
            realFeel = 60.0,
            dailyDates = dates,
            dailyMinTemps = temps
        )
        val data = repository.parseWeatherJson(json, System.currentTimeMillis())

        assertEquals("Kill-off: Wednesday, November 18", data.mosquitoKillOff.bigLine)
        assertEquals("Low 28° that night — a hard freeze ends mosquito season.", data.mosquitoKillOff.subLine)
    }

    @Test
    fun testMosquitoKillOffNoneInForecast() {
        // Daily forecast where no night reaches 28° or colder; coldest is Monday, November 16 at 34°
        val dates = listOf(
            "2026-11-15",
            "2026-11-16",
            "2026-11-17"
        )
        val temps = listOf(45.0, 33.8, 38.0)

        val json = createMockJson(
            actualTemp = 60.0,
            realFeel = 60.0,
            dailyDates = dates,
            dailyMinTemps = temps
        )
        val data = repository.parseWeatherJson(json, System.currentTimeMillis())

        assertEquals("No kill-off night in the forecast yet", data.mosquitoKillOff.bigLine)
        assertEquals("Coldest night ahead: Monday, November 16 — 34°. Not cold enough.", data.mosquitoKillOff.subLine)
    }

    @Test
    fun testMosquitoKillOffForecastUnavailable() {
        // Daily object without temperature_2m_min
        val json = createMockJson(
            actualTemp = 60.0,
            realFeel = 60.0
        )
        val data = repository.parseWeatherJson(json, System.currentTimeMillis())

        assertEquals("Forecast unavailable", data.mosquitoKillOff.bigLine)
        assertNull(data.mosquitoKillOff.subLine)
    }

    @Test
    fun testSnowTodayTrueFromCurrentWeatherCode() {
        val now = ZonedDateTime.of(2026, 11, 2, 14, 0, 0, 0, WeatherRepository.GREENVILLE_ZONE)
        val json = createMockJson(
            actualTemp = 32.0,
            realFeel = 28.0,
            now = now,
            currentWeatherCode = 71, // Slight snow fall
            dailyDates = listOf("2026-11-02", "2026-11-03"),
            dailySnowfallSums = listOf(1.5, 0.0)
        )
        val data = repository.parseWeatherJson(json, now.toInstant().toEpochMilli())

        assertTrue(data.snowCelebration.isSnowToday)
        assertEquals("IT'S SNOWING IN THE 864!", data.snowCelebration.headline)
        assertEquals("Snow expected today: 1.5 in.", data.snowCelebration.subLine)
    }

    @Test
    fun testSnowTodayTrueFromHourlyWeatherCode() {
        val now = ZonedDateTime.of(2026, 11, 2, 14, 0, 0, 0, WeatherRepository.GREENVILLE_ZONE)
        val json = createMockJson(
            actualTemp = 34.0,
            realFeel = 30.0,
            now = now,
            currentWeatherCode = 0,
            hourlyWeatherCodes = List(25) { h -> if (h == 2) 85 else 0 }, // Snow showers at h=2 today
            dailyDates = listOf("2026-11-02", "2026-11-03"),
            dailySnowfallSums = listOf(0.8, 0.0)
        )
        val data = repository.parseWeatherJson(json, now.toInstant().toEpochMilli())

        assertTrue(data.snowCelebration.isSnowToday)
        assertEquals("IT'S SNOWING IN THE 864!", data.snowCelebration.headline)
        assertEquals("Snow expected today: 0.8 in.", data.snowCelebration.subLine)
    }

    @Test
    fun testSnowTraceAmountDoesNotCelebrate() {
        // Replay of the Dec 17, 2026 false alarm: the feed modeled a trace
        // (snowfall_sum 0.03 in, a snow-code hour) on a rain-shower day and
        // v1.6 threw the full first-snow celebration. v1.7 must not.
        val now = ZonedDateTime.of(2026, 12, 17, 8, 19, 0, 0, WeatherRepository.GREENVILLE_ZONE)
        val json = createMockJson(
            actualTemp = 28.0,
            realFeel = 22.0,
            now = now,
            currentWeatherCode = 71,
            hourlyWeatherCodes = List(25) { h -> if (h == 7) 71 else 3 },
            hourlyAirTemps = List(25) { h -> if (h == 7) 36.6 else 40.0 },
            dailyDates = listOf("2026-12-17", "2026-12-18"),
            dailySnowfallSums = listOf(0.03, 0.0)
        )
        val data = repository.parseWeatherJson(json, now.toInstant().toEpochMilli())

        assertFalse(data.snowCelebration.isSnowToday)
        assertEquals("", data.snowCelebration.headline)
    }

    @Test
    fun testSnowAmountWithWarmSnowWindowDoesNotCelebrate() {
        // A real amount on paper, but the snow-window air is far too warm
        // for snow to hold — it would be rain / melt on contact.
        val now = ZonedDateTime.of(2026, 11, 2, 14, 0, 0, 0, WeatherRepository.GREENVILLE_ZONE)
        val json = createMockJson(
            actualTemp = 45.0,
            realFeel = 45.0,
            now = now,
            currentWeatherCode = 0,
            hourlyWeatherCodes = List(25) { h -> if (h == 2) 71 else 3 },
            hourlyAirTemps = List(25) { 45.0 },
            dailyDates = listOf("2026-11-02", "2026-11-03"),
            dailySnowfallSums = listOf(0.6, 0.0)
        )
        val data = repository.parseWeatherJson(json, now.toInstant().toEpochMilli())

        assertFalse(data.snowCelebration.isSnowToday)
        assertEquals("", data.snowCelebration.headline)
    }

    @Test
    fun testSnowTodayTrueFromDailySnowfallSum() {
        val now = ZonedDateTime.of(2026, 11, 2, 14, 0, 0, 0, WeatherRepository.GREENVILLE_ZONE)
        val json = createMockJson(
            actualTemp = 33.0,
            realFeel = 29.0,
            now = now,
            currentWeatherCode = 0,
            dailyDates = listOf("2026-11-02", "2026-11-03"),
            dailySnowfallSums = listOf(1.5, 0.0)
        )
        val data = repository.parseWeatherJson(json, now.toInstant().toEpochMilli())

        assertTrue(data.snowCelebration.isSnowToday)
        assertEquals("IT'S SNOWING IN THE 864!", data.snowCelebration.headline)
        assertEquals("Snow expected today: 1.5 in.", data.snowCelebration.subLine)
    }

    @Test
    fun testSnowTodayTrueFromWholeNumberDailySnowfallSum() {
        val now = ZonedDateTime.of(2026, 11, 2, 14, 0, 0, 0, WeatherRepository.GREENVILLE_ZONE)
        val json = createMockJson(
            actualTemp = 30.0,
            realFeel = 24.0,
            now = now,
            currentWeatherCode = 73,
            dailyDates = listOf("2026-11-02", "2026-11-03"),
            dailySnowfallSums = listOf(2.0, 0.0)
        )
        val data = repository.parseWeatherJson(json, now.toInstant().toEpochMilli())

        assertTrue(data.snowCelebration.isSnowToday)
        assertEquals("IT'S SNOWING IN THE 864!", data.snowCelebration.headline)
        assertEquals("Snow expected today: 2 in.", data.snowCelebration.subLine)
    }

    @Test
    fun testSnowTodayFalseWhenNoSnow() {
        val now = ZonedDateTime.of(2026, 11, 2, 14, 0, 0, 0, WeatherRepository.GREENVILLE_ZONE)
        val json = createMockJson(
            actualTemp = 55.0,
            realFeel = 55.0,
            now = now,
            currentWeatherCode = 1,
            hourlyWeatherCodes = List(25) { 1 },
            dailyDates = listOf("2026-11-02"),
            dailySnowfallSums = listOf(0.0)
        )
        val data = repository.parseWeatherJson(json, now.toInstant().toEpochMilli())

        assertFalse(data.snowCelebration.isSnowToday)
        assertEquals("", data.snowCelebration.headline)
        assertEquals("", data.snowCelebration.subLine)
    }

    /**
     * Builds a full 48-hour fixture (yesterday 00:00 through today 23:00) with
     * hourly dew points and air temperatures driven by the given functions, so
     * dew point story tests can place exact values at exact hours.
     */
    private fun createDewPointJson(
        now: ZonedDateTime,
        dewPointFor: (LocalDateTime) -> Double,
        tempFor: (LocalDateTime) -> Double
    ): JSONObject {
        val root = JSONObject()

        val current = JSONObject().apply {
            put("temperature_2m", 55.0)
            put("apparent_temperature", 55.0)
            put("relative_humidity_2m", 50.0)
            put("dew_point_2m", 45.0)
            put("wind_speed_10m", 5.0)
            put("wind_gusts_10m", 5.0)
            put("weather_code", 0)
            put("is_day", 1)
        }
        root.put("current", current)

        val hourly = JSONObject()
        val times = JSONArray()
        val apparentTemps = JSONArray()
        val probs = JSONArray()
        val weatherCodes = JSONArray()
        val dewPoints = JSONArray()
        val airTemps = JSONArray()

        val start = now.toLocalDate().minusDays(1).atStartOfDay()
        for (h in 0 until 48) {
            val t = start.plusHours(h.toLong())
            times.put(t.toString())
            apparentTemps.put(55.0)
            probs.put(0)
            weatherCodes.put(0)
            dewPoints.put(dewPointFor(t))
            airTemps.put(tempFor(t))
        }
        hourly.put("time", times)
        hourly.put("apparent_temperature", apparentTemps)
        hourly.put("precipitation_probability", probs)
        hourly.put("weather_code", weatherCodes)
        hourly.put("dew_point_2m", dewPoints)
        hourly.put("temperature_2m", airTemps)
        root.put("hourly", hourly)

        val daily = JSONObject()
        val sunsets = JSONArray().apply {
            put(now.toLocalDate().toString() + "T18:30")
        }
        daily.put("sunset", sunsets)
        root.put("daily", daily)

        return root
    }

    @Test
    fun testDewPointStoryFallingAcrossDay() {
        val now = ZonedDateTime.of(2026, 11, 24, 10, 0, 0, 0, WeatherRepository.GREENVILLE_ZONE)
        val today = now.toLocalDate()

        // Dew point falls 58 -> 46 from 7 AM to 3 PM (swing -12) while the air
        // temperature only moves 54 -> 56 (+2). Same-hour yesterday is flat,
        // so only the across-day trigger can fire.
        val json = createDewPointJson(
            now = now,
            dewPointFor = { t ->
                when {
                    t.toLocalDate() == today && t.hour == 7 -> 58.0
                    t.toLocalDate() == today && t.hour == 15 -> 46.0
                    else -> 50.0
                }
            },
            tempFor = { t ->
                when {
                    t.toLocalDate() == today && t.hour == 7 -> 54.0
                    t.toLocalDate() == today && t.hour == 15 -> 56.0
                    else -> 55.0
                }
            }
        )
        val data = repository.parseWeatherJson(json, now.toInstant().toEpochMilli())

        assertTrue(data.dewPointStory.isStoryDay)
        assertEquals(DewPointDirection.FALLING, data.dewPointStory.direction)
        assertEquals(
            "Today's feel is a dew point story — the air itself is changing.",
            data.dewPointStory.headline
        )
        assertEquals(
            "The air is drying out and turning raw — it will feel colder than the number says.",
            data.dewPointStory.detail
        )
        // Current dew point is parsed through from the current block.
        assertEquals(45, data.dewPoint)
    }

    @Test
    fun testDewPointStoryRisingAcrossDay() {
        val now = ZonedDateTime.of(2026, 7, 15, 10, 0, 0, 0, WeatherRepository.GREENVILLE_ZONE)
        val today = now.toLocalDate()

        // Dew point rises 40 -> 53 from 7 AM to 3 PM (swing +13) while the air
        // temperature only moves 60 -> 62 (+2): tropical air moving in.
        val json = createDewPointJson(
            now = now,
            dewPointFor = { t ->
                when {
                    t.toLocalDate() == today && t.hour == 7 -> 40.0
                    t.toLocalDate() == today && t.hour == 15 -> 53.0
                    else -> 45.0
                }
            },
            tempFor = { t ->
                when {
                    t.toLocalDate() == today && t.hour == 7 -> 60.0
                    t.toLocalDate() == today && t.hour == 15 -> 62.0
                    else -> 61.0
                }
            }
        )
        val data = repository.parseWeatherJson(json, now.toInstant().toEpochMilli())

        assertTrue(data.dewPointStory.isStoryDay)
        assertEquals(DewPointDirection.RISING, data.dewPointStory.direction)
        assertEquals(
            "Today's feel is a dew point story — the air itself is changing.",
            data.dewPointStory.headline
        )
        assertEquals(
            "Moist air is moving in — it will feel heavier than the number says.",
            data.dewPointStory.detail
        )
    }

    @Test
    fun testDewPointStoryNormalDayNotFlagged() {
        val now = ZonedDateTime.of(2026, 11, 24, 10, 0, 0, 0, WeatherRepository.GREENVILLE_ZONE)
        val today = now.toLocalDate()

        // Ordinary day: dew point barely moves (50 -> 53) while the temperature
        // swings normally (45 -> 57). Yesterday same-hour is nearly identical.
        val json = createDewPointJson(
            now = now,
            dewPointFor = { t ->
                when {
                    t.toLocalDate() == today && t.hour == 7 -> 50.0
                    t.toLocalDate() == today && t.hour == 15 -> 53.0
                    t.toLocalDate() == today -> 51.0
                    else -> 50.0
                }
            },
            tempFor = { t ->
                when {
                    t.toLocalDate() == today && t.hour == 7 -> 45.0
                    t.toLocalDate() == today && t.hour == 15 -> 57.0
                    else -> 52.0
                }
            }
        )
        val data = repository.parseWeatherJson(json, now.toInstant().toEpochMilli())

        assertFalse(data.dewPointStory.isStoryDay)
        assertNull(data.dewPointStory.direction)
        assertEquals("", data.dewPointStory.headline)
        assertEquals("", data.dewPointStory.detail)
    }

    @Test
    fun testDewPointStoryYesterdayRule() {
        val now = ZonedDateTime.of(2026, 11, 24, 14, 0, 0, 0, WeatherRepository.GREENVILLE_ZONE)
        val today = now.toLocalDate()
        val yesterday = today.minusDays(1)

        // Across today the dew point is nearly flat (50 -> 52, no trigger A),
        // but at the current hour (2 PM) today's dew point is 62 against
        // yesterday's 50 at the same hour (+12), with temperatures 70 vs 71.
        val json = createDewPointJson(
            now = now,
            dewPointFor = { t ->
                when {
                    t.toLocalDate() == today && t.hour == 7 -> 50.0
                    t.toLocalDate() == today && t.hour == 15 -> 52.0
                    t.toLocalDate() == today && t.hour == 14 -> 62.0
                    t.toLocalDate() == yesterday && t.hour == 14 -> 50.0
                    else -> 51.0
                }
            },
            tempFor = { t ->
                when {
                    t.toLocalDate() == today && t.hour == 14 -> 70.0
                    t.toLocalDate() == yesterday && t.hour == 14 -> 71.0
                    else -> 68.0
                }
            }
        )
        val data = repository.parseWeatherJson(json, now.toInstant().toEpochMilli())

        assertTrue(data.dewPointStory.isStoryDay)
        assertEquals(DewPointDirection.RISING, data.dewPointStory.direction)
        assertEquals(
            "Moist air is moving in — it will feel heavier than the number says.",
            data.dewPointStory.detail
        )
    }

    @Test
    fun testDewPointStorySuppressedWhenTempAlsoMoves() {
        val now = ZonedDateTime.of(2026, 11, 24, 10, 0, 0, 0, WeatherRepository.GREENVILLE_ZONE)
        val today = now.toLocalDate()

        // Dew point swings -12 across the day, BUT the air temperature also
        // drops 10 over the same span — a plain cold front, not a dew point
        // story. The WHILE clause (temp moves 3 or less) must suppress it.
        val json = createDewPointJson(
            now = now,
            dewPointFor = { t ->
                when {
                    t.toLocalDate() == today && t.hour == 7 -> 58.0
                    t.toLocalDate() == today && t.hour == 15 -> 46.0
                    else -> 50.0
                }
            },
            tempFor = { t ->
                when {
                    t.toLocalDate() == today && t.hour == 7 -> 60.0
                    t.toLocalDate() == today && t.hour == 15 -> 50.0
                    else -> 55.0
                }
            }
        )
        val data = repository.parseWeatherJson(json, now.toInstant().toEpochMilli())

        assertFalse(data.dewPointStory.isStoryDay)
        assertNull(data.dewPointStory.direction)
    }

    @Test
    fun testDewPointStoryMissingDataStaysQuiet() {
        // Fixture with no dew point data at all (the v1.4 mock shape):
        // detector stays quiet and the current dew point is null.
        val json = createMockJson(actualTemp = 60.0, realFeel = 60.0)
        val data = repository.parseWeatherJson(json, System.currentTimeMillis())

        assertFalse(data.dewPointStory.isStoryDay)
        assertNull(data.dewPointStory.direction)
        assertNull(data.dewPoint)
    }

    @Test
    fun testAfterDarkDropFallsLikeARock() {
        val now = ZonedDateTime.of(2026, 11, 2, 14, 0, 0, 0, WeatherRepository.GREENVILLE_ZONE)
        val sunsetIso = now.toLocalDate().toString() + "T17:30"

        // Air temperature at sundown (5 PM entry, nearest to the 5:30 PM
        // sunset) is 58°, and the night falls to 45° — a 13° drop.
        val airTemps = listOf(
            60.0, 60.0, 59.0, 58.0, 57.0, 55.0, 53.0, 51.0, 50.0, 48.0,
            47.0, 46.0, 45.0, 45.0, 46.0, 47.0, 48.0, 49.0, 52.0, 55.0,
            55.0, 55.0, 55.0, 55.0, 55.0
        )
        val json = createMockJson(
            actualTemp = 60.0,
            realFeel = 60.0,
            now = now,
            sunsetIso = sunsetIso,
            hourlyAirTemps = airTemps
        )
        val data = repository.parseWeatherJson(json, now.toInstant().toEpochMilli())

        assertTrue(data.afterDarkDrop.isAvailable)
        assertEquals(13, data.afterDarkDrop.dropDegrees)
        assertEquals(58, data.afterDarkDrop.sundownTemp)
        assertEquals(45, data.afterDarkDrop.overnightLow)
        assertEquals(AfterDarkMode.ROCK, data.afterDarkDrop.mode)
        assertEquals(
            "After dark tonight: drops 13° — falls like a rock.",
            data.afterDarkDrop.headline
        )
        assertEquals(
            "From 58° at sundown to 45° by morning. Clear, calm air lets the day's heat escape straight up.",
            data.afterDarkDrop.detail
        )
    }

    @Test
    fun testAfterDarkDropHoldsSteadyWithFog() {
        val now = ZonedDateTime.of(2026, 11, 2, 14, 0, 0, 0, WeatherRepository.GREENVILLE_ZONE)
        val sunsetIso = now.toLocalDate().toString() + "T17:30"

        // Sundown 52°, overnight low 49° — only a 3° drop, with fog (code 45)
        // in the overnight hours: the blanket night.
        val airTemps = listOf(
            53.0, 53.0, 53.0, 52.0, 51.0, 51.0, 50.0, 50.0, 49.0, 49.0,
            49.0, 49.0, 49.0, 49.0, 50.0, 50.0, 50.0, 50.0, 52.0, 53.0,
            53.0, 53.0, 53.0, 53.0, 53.0
        )
        val json = createMockJson(
            actualTemp = 53.0,
            realFeel = 53.0,
            now = now,
            sunsetIso = sunsetIso,
            hourlyAirTemps = airTemps,
            hourlyWeatherCodes = List(25) { h -> if (h == 8) 45 else 3 }
        )
        val data = repository.parseWeatherJson(json, now.toInstant().toEpochMilli())

        assertTrue(data.afterDarkDrop.isAvailable)
        assertEquals(3, data.afterDarkDrop.dropDegrees)
        assertEquals(AfterDarkMode.STEADY, data.afterDarkDrop.mode)
        assertEquals(
            "After dark tonight: only 3° — holds steady.",
            data.afterDarkDrop.headline
        )
        assertEquals(
            "From 52° at sundown to 49° by morning. Fog is in the overnight forecast — the low cloud deck works like a blanket.",
            data.afterDarkDrop.detail
        )
    }

    @Test
    fun testAfterDarkDropHardFrostNote() {
        val now = ZonedDateTime.of(2026, 12, 20, 14, 0, 0, 0, WeatherRepository.GREENVILLE_ZONE)
        val sunsetIso = now.toLocalDate().toString() + "T17:30"

        // Sundown 40°, overnight low 25° — a 15° rock-drop ending in a hard frost.
        val airTemps = listOf(
            42.0, 42.0, 41.0, 40.0, 38.0, 36.0, 34.0, 32.0, 30.0, 28.0,
            27.0, 26.0, 25.0, 25.0, 26.0, 27.0, 28.0, 29.0, 32.0, 35.0,
            35.0, 35.0, 35.0, 35.0, 35.0
        )
        val json = createMockJson(
            actualTemp = 42.0,
            realFeel = 42.0,
            now = now,
            sunsetIso = sunsetIso,
            hourlyAirTemps = airTemps
        )
        val data = repository.parseWeatherJson(json, now.toInstant().toEpochMilli())

        assertTrue(data.afterDarkDrop.isAvailable)
        assertEquals(15, data.afterDarkDrop.dropDegrees)
        assertEquals(AfterDarkMode.ROCK, data.afterDarkDrop.mode)
        assertTrue(data.afterDarkDrop.detail.endsWith(" Hard frost by morning."))
    }

    @Test
    fun testAfterDarkDropUnavailableWithoutAirTemps() {
        val now = ZonedDateTime.of(2026, 11, 2, 14, 0, 0, 0, WeatherRepository.GREENVILLE_ZONE)
        val json = createMockJson(actualTemp = 60.0, realFeel = 60.0, now = now)
        json.getJSONObject("hourly").remove("temperature_2m")
        val data = repository.parseWeatherJson(json, now.toInstant().toEpochMilli())

        assertFalse(data.afterDarkDrop.isAvailable)
        assertEquals("", data.afterDarkDrop.headline)
    }

    @Test
    fun testFirstSnowSeasonKey() {
        // A season runs September through the following spring, keyed by
        // the year it starts.
        assertEquals("season-2026", FirstSnowStore.seasonKeyFor(LocalDate.of(2026, 12, 5)))
        assertEquals("season-2026", FirstSnowStore.seasonKeyFor(LocalDate.of(2027, 1, 15)))
        assertEquals("season-2026", FirstSnowStore.seasonKeyFor(LocalDate.of(2026, 9, 1)))
        assertEquals("season-2025", FirstSnowStore.seasonKeyFor(LocalDate.of(2026, 8, 31)))
    }

    @Test
    fun testSnowTodayFalseWhenFetchFailsOrMissing() {
        val now = ZonedDateTime.of(2026, 11, 2, 14, 0, 0, 0, WeatherRepository.GREENVILLE_ZONE)
        val result = repository.evaluateSnowToday(
            currentWeatherCode = 0,
            hourlyObj = null,
            dailyObj = null,
            now = now
        )

        assertFalse(result.isSnowToday)
        assertEquals("", result.headline)
        assertEquals("", result.subLine)
    }
}
