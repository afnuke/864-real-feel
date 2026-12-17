package com.afnuke.realfeel.data

enum class VerdictType {
    COOLER,
    WARMER,
    SAME
}

enum class CoatAdviceType {
    COAT_NOW,
    COAT_TONIGHT,
    NO_COAT
}

data class CoatAdvice(
    val type: CoatAdviceType,
    val headline: String,
    val detail: String = ""
)

enum class DewPointDirection {
    FALLING,
    RISING
}

data class DewPointStoryData(
    val isStoryDay: Boolean,
    val direction: DewPointDirection? = null,
    val headline: String = "",
    val detail: String = ""
)

enum class AfterDarkMode {
    ROCK,
    STEADY,
    MIDDLE
}

/**
 * After-Dark Drop (v1.6, Bryan's feature): how far the temperature falls
 * between sundown and the overnight low. Big drop = clear/calm radiational
 * cooling ("falls like a rock"); small drop = cloud/fog blanket holding the
 * heat in ("holds steady").
 */
data class AfterDarkDropData(
    val isAvailable: Boolean,
    val dropDegrees: Int = 0,
    val sundownTemp: Int? = null,
    val overnightLow: Int? = null,
    val mode: AfterDarkMode? = null,
    val headline: String = "",
    val detail: String = ""
)

data class MosquitoKillOffData(
    val bigLine: String,
    val subLine: String? = null
)

data class SnowCelebrationData(
    val isSnowToday: Boolean,
    val headline: String = "IT'S SNOWING IN THE 864!",
    val subLine: String = "",
    val snowfallSumToday: Double = 0.0
)

data class WeatherData(
    val actualTemp: Int,
    val realFeel: Int,
    val heatLine: String?,
    val verdict: String,
    val verdictType: VerdictType,
    val coatAdvice: CoatAdvice,
    val tonightLine: String,
    val tonightLow: Int?,
    val rainLine: String,
    val isRainLikely: Boolean,
    val mosquitoKillOff: MosquitoKillOffData,
    val snowCelebration: SnowCelebrationData,
    val dewPointStory: DewPointStoryData = DewPointStoryData(isStoryDay = false),
    val afterDarkDrop: AfterDarkDropData = AfterDarkDropData(isAvailable = false),
    val dewPoint: Int? = null,
    val humidity: Int,
    val windSpeedMph: Int,
    val windGustsMph: Int,
    val weatherCondition: String,
    val weatherCode: Int,
    val isDay: Boolean,
    val fetchedAtEpochMs: Long,
    val updatedTimeFormatted: String
)
