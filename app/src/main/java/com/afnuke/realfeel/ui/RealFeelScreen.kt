package com.afnuke.realfeel.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.afnuke.realfeel.data.AfterDarkDropData
import com.afnuke.realfeel.data.MosquitoKillOffData
import com.afnuke.realfeel.data.SnowCelebrationData
import com.afnuke.realfeel.data.WeatherData
import com.afnuke.realfeel.ui.theme.DarkBackground
import com.afnuke.realfeel.ui.theme.DarkSurface
import com.afnuke.realfeel.ui.theme.DarkSurfaceVariant
import com.afnuke.realfeel.ui.theme.TextMuted
import com.afnuke.realfeel.ui.theme.TextPrimary
import com.afnuke.realfeel.ui.theme.TextSecondary
import com.afnuke.realfeel.ui.theme.WarmAmber

@Composable
fun RealFeelScreen(
    uiState: RealFeelUiState,
    isMusicMuted: Boolean,
    onToggleMusic: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    isChristmasTrack: Boolean = true,
    onToggleTrack: () -> Unit = {},
    isFirstSnowToday: Boolean = false
) {
    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("real_feel_scaffold"),
        containerColor = DarkBackground
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            when (uiState) {
                is RealFeelUiState.Loading -> {
                    LoadingView(
                        isMusicMuted = isMusicMuted,
                        onToggleMusic = onToggleMusic
                    )
                }
                is RealFeelUiState.Error -> {
                    ErrorView(
                        message = uiState.message,
                        isMusicMuted = isMusicMuted,
                        onToggleMusic = onToggleMusic,
                        onRetry = onRefresh
                    )
                }
                is RealFeelUiState.Success -> {
                    WeatherContentView(
                        weather = uiState.weather,
                        isRefreshing = uiState.isRefreshing,
                        isStale = uiState.isStale,
                        staleNotice = uiState.staleNotice,
                        isMusicMuted = isMusicMuted,
                        onToggleMusic = onToggleMusic,
                        onRefresh = onRefresh,
                        isChristmasTrack = isChristmasTrack,
                        onToggleTrack = onToggleTrack,
                        isFirstSnowToday = isFirstSnowToday
                    )
                }
            }

            // Animated falling snow overlay across the whole home screen when snowToday is true
            if (uiState is RealFeelUiState.Success && uiState.weather.snowCelebration.isSnowToday) {
                FallingSnowOverlay()
            }
        }
    }
}

@Composable
private fun TopLocationBar(
    isRefreshing: Boolean,
    isMusicMuted: Boolean,
    onToggleMusic: () -> Unit,
    onRefresh: () -> Unit,
    isChristmasTrack: Boolean = true,
    onToggleTrack: () -> Unit = {}
) {
    val infiniteTransition = rememberInfiniteTransition(label = "spin_refresh")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = "864 Real Feel",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp,
                    color = TextPrimary
                ),
                modifier = Modifier.testTag("app_title_text")
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocationOn,
                    contentDescription = null,
                    tint = WarmAmber,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Greenville County, SC",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        color = TextSecondary
                    )
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onToggleTrack,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("track_toggle_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = if (isChristmasTrack) "Music: Jingle Bells — tap for original track" else "Music: Original — tap for Jingle Bells",
                    tint = if (isChristmasTrack) WarmAmber else TextMuted,
                    modifier = Modifier.size(22.dp)
                )
            }

            IconButton(
                onClick = onToggleMusic,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("mute_toggle_button")
            ) {
                Icon(
                    imageVector = if (isMusicMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = if (isMusicMuted) "Unmute background music" else "Mute background music",
                    tint = if (isMusicMuted) TextMuted else WarmAmber,
                    modifier = Modifier.size(22.dp)
                )
            }

            IconButton(
                onClick = onRefresh,
                enabled = !isRefreshing,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("refresh_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Refresh weather",
                    tint = if (isRefreshing) TextMuted else TextSecondary,
                    modifier = Modifier
                        .size(22.dp)
                        .then(if (isRefreshing) Modifier.rotate(rotation) else Modifier)
                )
            }
        }
    }
}

@Composable
private fun WeatherContentView(
    weather: WeatherData,
    isRefreshing: Boolean,
    isStale: Boolean,
    staleNotice: String,
    isMusicMuted: Boolean,
    onToggleMusic: () -> Unit,
    onRefresh: () -> Unit,
    isChristmasTrack: Boolean = true,
    onToggleTrack: () -> Unit = {},
    isFirstSnowToday: Boolean = false
) {
    val scrollState = rememberScrollState()
    var expandedHeroTerm by rememberSaveable { mutableStateOf<WeatherTerm?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .widthIn(max = 600.dp)
            .padding(bottom = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TopLocationBar(
            isRefreshing = isRefreshing,
            isMusicMuted = isMusicMuted,
            onToggleMusic = onToggleMusic,
            onRefresh = onRefresh,
            isChristmasTrack = isChristmasTrack,
            onToggleTrack = onToggleTrack
        )

        if (isStale && staleNotice.isNotBlank()) {
            StaleNoticeBanner(
                notice = staleNotice,
                onRefresh = onRefresh
            )
        }

        // Snow celebration card at the TOP of the home screen, above all other cards.
        // On the season's first snow day (v1.6) the card marks the occasion instead.
        if (weather.snowCelebration.isSnowToday) {
            Spacer(modifier = Modifier.height(4.dp))
            if (isFirstSnowToday) {
                SnowCelebrationCard(
                    snow = weather.snowCelebration,
                    labelOverride = "FIRST SNOW OF THE SEASON",
                    headlineOverride = "First snow of the season in the 864!"
                )
            } else {
                SnowCelebrationCard(snow = weather.snowCelebration)
            }
            Spacer(modifier = Modifier.height(14.dp))
        }

        // 1) Heat Line: Prominently shown if real feel >= 95°F, hidden otherwise
        if (weather.heatLine != null) {
            HeatLineCard(message = weather.heatLine)
            Spacer(modifier = Modifier.height(12.dp))
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 1. Actual temperature, huge: "64°"
        Text(
            text = "${weather.actualTemp}°",
            style = MaterialTheme.typography.displayLarge.copy(
                fontSize = 86.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TextPrimary
            ),
            modifier = Modifier.testTag("actual_temp_text")
        )

        // 2. Real feel, huge: "Feels like 57°" — with the Real Feel explainer
        // marker beside it (v1.5 TV-weatherman layer).
        Row(
            modifier = Modifier.padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Feels like ${weather.realFeel}°",
                style = MaterialTheme.typography.displayMedium.copy(
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                ),
                modifier = Modifier.testTag("real_feel_text")
            )
            ExplainerMarker(
                term = WeatherTerm.REAL_FEEL,
                expanded = expandedHeroTerm == WeatherTerm.REAL_FEEL,
                onToggle = {
                    expandedHeroTerm =
                        if (expandedHeroTerm == WeatherTerm.REAL_FEEL) null else WeatherTerm.REAL_FEEL
                }
            )
        }

        AnimatedVisibility(
            visible = expandedHeroTerm == WeatherTerm.REAL_FEEL,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            ExplainerText(
                term = WeatherTerm.REAL_FEEL,
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .padding(horizontal = 32.dp, vertical = 8.dp)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 3. Verdict line: real feel below temp = "Feels cooler than the thermometer says."
        // Above = "Feels warmer than the thermometer says." Within 1° = "Feels just like it reads."
        VerdictLine(verdict = weather.verdict)

        Spacer(modifier = Modifier.height(20.dp))

        // 4. COAT LINE (prominent — the heart of the app)
        // Consistent card style, no cyan/amber/green tints
        CoatLineCard(weather = weather)

        Spacer(modifier = Modifier.height(14.dp))

        // 4b. DEW POINT STORY (v1.5): shown only on dew point story days,
        // right under the coat advice it explains. Quiet on normal days.
        if (weather.dewPointStory.isStoryDay) {
            DewPointStoryCard(weather = weather)

            Spacer(modifier = Modifier.height(14.dp))
        }

        // 5. Tonight line: "Tonight after dark: [X]°"
        TonightLineCard(tonightLine = weather.tonightLine)

        Spacer(modifier = Modifier.height(14.dp))

        // 5b. AFTER-DARK DROP (v1.6): how far the temperature falls between
        // sundown and the overnight low — falls like a rock, or holds steady.
        if (weather.afterDarkDrop.isAvailable) {
            AfterDarkCard(data = weather.afterDarkDrop)

            Spacer(modifier = Modifier.height(14.dp))
        }

        // 6. Rain line: "Rain likely after [time] — umbrella weather." or "Dry all day."
        RainLineCard(rainLine = weather.rainLine)

        Spacer(modifier = Modifier.height(14.dp))

        // 7. Mosquito Kill-Off card
        MosquitoKillOffCard(data = weather.mosquitoKillOff)

        Spacer(modifier = Modifier.height(14.dp))

        // 8. Atmospheric strip (wind speed, humidity, condition)
        AtmosphericStrip(weather = weather)

        Spacer(modifier = Modifier.height(24.dp))

        // 8. Bottom line: "Updated [time] · Data: Open-Meteo"
        Text(
            text = "Updated ${weather.updatedTimeFormatted} · Data: Open-Meteo",
            style = MaterialTheme.typography.labelMedium.copy(
                color = TextMuted,
                fontSize = 12.sp
            ),
            modifier = Modifier.testTag("bottom_updated_line")
        )
    }
}

/**
 * 1) Dangerously hot warning: shown only when real feel >= 95°F
 */
@Composable
private fun HeatLineCard(message: String) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = DarkSurface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .testTag("heat_line_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Warning,
                contentDescription = null,
                tint = WarmAmber,
                modifier = Modifier.size(24.dp)
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column {
                Text(
                    text = "HEAT ADVISORY",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = WarmAmber,
                        letterSpacing = 1.2.sp
                    )
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = TextPrimary
                    )
                )
            }
        }
    }
}

@Composable
private fun VerdictLine(verdict: String) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = DarkSurfaceVariant.copy(alpha = 0.65f),
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .testTag("verdict_line_text")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Thermostat,
                contentDescription = null,
                tint = WarmAmber,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = verdict,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary
                )
            )
        }
    }
}

/**
 * 4) Coat Line: One consistent card style; amber is for accent text only.
 * No status color tints anywhere.
 */
@Composable
private fun CoatLineCard(weather: WeatherData) {
    val advice = weather.coatAdvice

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = DarkSurface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .testTag("coat_line_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Text(
                text = "COAT CHECK",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = WarmAmber,
                    letterSpacing = 1.2.sp
                )
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = advice.headline,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp,
                    color = TextPrimary
                )
            )

            if (advice.detail.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = advice.detail,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = TextSecondary,
                        fontSize = 15.sp
                    )
                )
            }
        }
    }
}

/**
 * 4b) Dew Point Story (v1.5): shown only on dew point story days. Carries the
 * story headline and direction line from the repository, the current dew
 * point when known, and the three teaching explainers that belong with it:
 * Dew point, Air mass, and The Wedge.
 */
@Composable
private fun DewPointStoryCard(weather: WeatherData) {
    val story = weather.dewPointStory
    var expandedTerm by rememberSaveable { mutableStateOf<WeatherTerm?>(null) }

    fun toggle(term: WeatherTerm) {
        expandedTerm = if (expandedTerm == term) null else term
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = DarkSurface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .testTag("dew_point_story_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Text(
                text = "DEW POINT STORY",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = WarmAmber,
                    letterSpacing = 1.2.sp
                )
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = story.headline,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    color = TextPrimary
                ),
                modifier = Modifier.testTag("dew_point_story_headline")
            )

            if (story.detail.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = story.detail,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = TextSecondary,
                        fontSize = 15.sp
                    ),
                    modifier = Modifier.testTag("dew_point_story_detail")
                )
            }

            if (weather.dewPoint != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Dew point right now: ${weather.dewPoint}°",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = WarmAmber
                    ),
                    modifier = Modifier.testTag("dew_point_now_line")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            ExplainerRow(
                term = WeatherTerm.DEW_POINT,
                expanded = expandedTerm == WeatherTerm.DEW_POINT,
                onToggle = { toggle(WeatherTerm.DEW_POINT) }
            )
            ExplainerRow(
                term = WeatherTerm.AIR_MASS,
                expanded = expandedTerm == WeatherTerm.AIR_MASS,
                onToggle = { toggle(WeatherTerm.AIR_MASS) }
            )
            ExplainerRow(
                term = WeatherTerm.THE_WEDGE,
                expanded = expandedTerm == WeatherTerm.THE_WEDGE,
                onToggle = { toggle(WeatherTerm.THE_WEDGE) }
            )
        }
    }
}

/**
 * 2) Tonight Line: standalone line/card reading "Tonight after dark: [X]°"
 */
@Composable
private fun TonightLineCard(tonightLine: String) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = DarkSurface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .testTag("tonight_line_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.NightlightRound,
                contentDescription = null,
                tint = WarmAmber,
                modifier = Modifier.size(24.dp)
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column {
                Text(
                    text = "TONIGHT",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = WarmAmber,
                        letterSpacing = 1.1.sp
                    )
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = tonightLine,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 17.sp,
                        color = TextPrimary
                    )
                )
            }
        }
    }
}

/**
 * 5b) After-Dark Drop (v1.6): sundown temperature minus the overnight low,
 * in Bryan's two named modes — falls like a rock, or holds steady.
 */
@Composable
private fun AfterDarkCard(data: AfterDarkDropData) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = DarkSurface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .testTag("after_dark_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.NightlightRound,
                contentDescription = null,
                tint = WarmAmber,
                modifier = Modifier.size(24.dp)
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column {
                Text(
                    text = "AFTER-DARK DROP",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = WarmAmber,
                        letterSpacing = 1.1.sp
                    )
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = data.headline,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 17.sp,
                        color = TextPrimary
                    ),
                    modifier = Modifier.testTag("after_dark_headline")
                )
                if (data.detail.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = data.detail,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = TextSecondary,
                            fontSize = 14.sp
                        ),
                        modifier = Modifier.testTag("after_dark_detail")
                    )
                }
            }
        }
    }
}

/**
 * 5) Rain Line: "Rain likely after [time] — umbrella weather." or "Dry all day."
 */
@Composable
private fun RainLineCard(rainLine: String) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = DarkSurface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .testTag("rain_line_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.WaterDrop,
                contentDescription = null,
                tint = WarmAmber,
                modifier = Modifier.size(24.dp)
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column {
                Text(
                    text = "RAIN OUTLOOK",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = WarmAmber,
                        letterSpacing = 1.1.sp
                    )
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = rainLine,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 17.sp,
                        color = TextPrimary
                    )
                )
            }
        }
    }
}

/**
 * Mosquito Kill-Off Card
 */
@Composable
private fun MosquitoKillOffCard(
    data: MosquitoKillOffData,
    modifier: Modifier = Modifier
) {
    var isExpanded by rememberSaveable { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = DarkSurface,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .testTag("mosquito_kill_off_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Text(
                text = "MOSQUITO KILL-OFF",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = WarmAmber,
                    letterSpacing = 1.2.sp
                ),
                modifier = Modifier.testTag("mosquito_title")
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = data.bigLine,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    color = TextPrimary
                ),
                modifier = Modifier.testTag("mosquito_big_line")
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Required: 28°",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = WarmAmber
                ),
                modifier = Modifier.testTag("mosquito_required_line")
            )

            if (data.subLine != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = data.subLine,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = TextSecondary,
                        fontSize = 15.sp
                    ),
                    modifier = Modifier.testTag("mosquito_sub_line")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Under 50°, mosquitoes go sluggish. A frost at 32° kills some, but the rest hide and come back. A hard freeze — 28° for a few hours — finishes them for the season.",
                style = MaterialTheme.typography.bodySmall.copy(
                    color = TextMuted,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                ),
                modifier = Modifier.testTag("mosquito_small_explanation")
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { isExpanded = !isExpanded }
                    .defaultMinSize(minHeight = 48.dp)
                    .fillMaxWidth()
                    .testTag("mosquito_why_28_button"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Why 28°?",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = WarmAmber,
                        fontSize = 14.sp
                    )
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = if (isExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (isExpanded) "Collapse explanation" else "Expand explanation",
                    tint = WarmAmber,
                    modifier = Modifier.size(18.dp)
                )
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Mosquitoes stop hunting below about 50 degrees, but cool weather alone doesn't kill them all. A frost at 32 degrees kills the ones caught in the open, yet plenty survive in garages, sheds, and warm walls — and they come back out on the next warm afternoon. A hard freeze, 28 degrees or colder held for a few hours, kills the adults and ends the season. That's why this card waits for 28, not 32.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = TextSecondary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        ),
                        modifier = Modifier.testTag("mosquito_full_explanation")
                    )
                }
            }
        }
    }
}

/**
 * Celebration card displayed at the top of the home screen when it's snowing
 */
@Composable
private fun SnowCelebrationCard(
    snow: SnowCelebrationData,
    modifier: Modifier = Modifier,
    labelOverride: String? = null,
    headlineOverride: String? = null
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = DarkSurface,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .testTag("snow_celebration_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.AcUnit,
                contentDescription = "Snow party",
                tint = WarmAmber,
                modifier = Modifier
                    .size(36.dp)
                    .testTag("snow_celebration_icon")
            )

            Spacer(modifier = Modifier.width(16.dp))

            Column {
                Text(
                    text = labelOverride ?: "SNOW PARTY",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = WarmAmber,
                        letterSpacing = 1.2.sp
                    ),
                    modifier = Modifier.testTag("snow_party_label")
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = headlineOverride ?: snow.headline,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 20.sp,
                        color = TextPrimary
                    ),
                    modifier = Modifier.testTag("snow_party_headline")
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = snow.subLine,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = TextSecondary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    modifier = Modifier.testTag("snow_party_subline")
                )
            }
        }
    }
}

private data class Snowflake(
    val initialX: Float,
    val initialY: Float,
    val radiusDp: Float,
    val speed: Float,
    val swayAmplitude: Float,
    val swayFrequency: Float,
    val swayPhase: Float,
    val alpha: Float
)

/**
 * Animated falling-snow overlay across the whole home screen:
 * 75 flakes (within 60-90 range) of varying size drifting down with gentle sideways sway,
 * drawn over background without blocking any taps (no pointer input interception).
 */
@Composable
fun FallingSnowOverlay(
    modifier: Modifier = Modifier
) {
    val flakes = remember {
        val random = java.util.Random(864)
        List(75) {
            Snowflake(
                initialX = random.nextFloat(),
                initialY = random.nextFloat(),
                radiusDp = 1.5f + random.nextFloat() * 3.5f,
                speed = 0.04f + random.nextFloat() * 0.07f,
                swayAmplitude = 8f + random.nextFloat() * 18f,
                swayFrequency = 1.0f + random.nextFloat() * 2.0f,
                swayPhase = random.nextFloat() * (2 * Math.PI.toFloat()),
                alpha = 0.35f + random.nextFloat() * 0.5f
            )
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "snow_fall_transition")
    val timeSeconds by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 3600f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "snow_seconds"
    )

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .testTag("falling_snow_overlay")
    ) {
        val density = this.density
        val width = size.width
        val height = size.height

        for (flake in flakes) {
            val y = ((flake.initialY + flake.speed * timeSeconds) % 1f) * height
            val swayOffset = flake.swayAmplitude * kotlin.math.sin(flake.swayFrequency * timeSeconds + flake.swayPhase)
            var x = (flake.initialX * width + swayOffset) % width
            if (x < 0) x += width

            drawCircle(
                color = Color.White.copy(alpha = flake.alpha),
                radius = flake.radiusDp * density,
                center = Offset(x, y)
            )
        }
    }
}

@Composable
private fun AtmosphericStrip(weather: WeatherData) {
    var gustsExpanded by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AtmosphericItem(
                icon = Icons.Rounded.Air,
                label = "Wind",
                value = if (weather.windGustsMph > weather.windSpeedMph) {
                    "${weather.windSpeedMph}/${weather.windGustsMph} mph"
                } else {
                    "${weather.windSpeedMph} mph"
                },
                explainerTerm = WeatherTerm.GUSTS,
                explainerExpanded = gustsExpanded,
                onExplainerToggle = { gustsExpanded = !gustsExpanded },
                modifier = Modifier.weight(1f)
            )
            AtmosphericItem(
                icon = Icons.Rounded.WaterDrop,
                label = "Humidity",
                value = "${weather.humidity}%",
                modifier = Modifier.weight(1f)
            )
            AtmosphericItem(
                icon = Icons.Rounded.Cloud,
                label = "Sky",
                value = weather.weatherCondition,
                modifier = Modifier.weight(1f)
            )
        }

        AnimatedVisibility(
            visible = gustsExpanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            ExplainerText(
                term = WeatherTerm.GUSTS,
                modifier = Modifier.padding(top = 10.dp)
            )
        }
    }
}

@Composable
private fun AtmosphericItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    explainerTerm: WeatherTerm? = null,
    explainerExpanded: Boolean = false,
    onExplainerToggle: () -> Unit = {}
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = DarkSurface,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = WarmAmber,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary
                ),
                maxLines = 1
            )
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 11.sp,
                        color = TextMuted
                    )
                )
                if (explainerTerm != null) {
                    ExplainerMarker(
                        term = explainerTerm,
                        expanded = explainerExpanded,
                        onToggle = onExplainerToggle
                    )
                }
            }
        }
    }
}

@Composable
private fun StaleNoticeBanner(
    notice: String,
    onRefresh: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = DarkSurface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp)
            .clickable(onClick = onRefresh)
            .testTag("stale_notice_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = WarmAmber,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = notice,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = TextPrimary,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp
                )
            )
        }
    }
}

@Composable
private fun LoadingView(
    isMusicMuted: Boolean,
    onToggleMusic: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "864 Real Feel",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp,
                        color = TextPrimary
                    )
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Greenville County, SC",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        color = TextSecondary
                    )
                )
            }
            IconButton(
                onClick = onToggleMusic,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("mute_toggle_button")
            ) {
                Icon(
                    imageVector = if (isMusicMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = if (isMusicMuted) "Unmute background music" else "Mute background music",
                    tint = if (isMusicMuted) TextMuted else WarmAmber
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CircularProgressIndicator(
                color = WarmAmber,
                strokeWidth = 3.dp,
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = "Checking conditions...",
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = TextSecondary,
                    fontWeight = FontWeight.Medium
                )
            )
        }

        Spacer(modifier = Modifier.height(48.dp))
    }
}

@Composable
private fun ErrorView(
    message: String,
    isMusicMuted: Boolean,
    onToggleMusic: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = WarmAmber,
            modifier = Modifier.size(38.dp)
        )

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = "Couldn't reach the weather — tap to retry",
            style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = TextPrimary
            ),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = TextSecondary,
                fontSize = 14.sp
            ),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(
                containerColor = WarmAmber,
                contentColor = DarkBackground
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .height(48.dp)
                .testTag("retry_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Retry",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            )
        }
    }
}
