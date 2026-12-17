package com.afnuke.realfeel.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.afnuke.realfeel.ui.theme.TextMuted
import com.afnuke.realfeel.ui.theme.TextSecondary
import com.afnuke.realfeel.ui.theme.WarmAmber

/**
 * The TV-weatherman layer (v1.5): plain-language explanations for the weather
 * words this app uses, stored in the app and fully offline. Each term gets a
 * small tappable info marker beside it; tapping expands the explanation.
 * Texts for Dew Point, Air Mass, and The Wedge are the v1.5 spec's own words.
 */
enum class WeatherTerm(
    val title: String,
    val explanation: String,
    val tagSuffix: String
) {
    DEW_POINT(
        title = "Dew point",
        explanation = "The temperature where the air can't hold its water anymore. High dew point = moist, heavy air. Low = dry, raw air. Your skin reads this number better than the thermometer.",
        tagSuffix = "dew_point"
    ),
    AIR_MASS(
        title = "Air mass",
        explanation = "A huge body of air that's all the same kind. Maritime tropical is warm and wet, off the ocean. Continental polar is cold and dry, down from the north. The wind is just the truck — the air mass is the cargo.",
        tagSuffix = "air_mass"
    ),
    THE_WEDGE(
        title = "The Wedge",
        explanation = "Cold dry air sliding in from the northeast gets trapped against the mountains and sits on Greenville. Forecasters here call it the wedge. It's why our cold days feel rawer than the number.",
        tagSuffix = "the_wedge"
    ),
    REAL_FEEL(
        title = "Real Feel",
        explanation = "The feel is what your skin actually gets. Wind strips the warm layer off you, sun adds heat, and moist air slows your sweat down — so the feel can fall while the thermometer rises, or climb while it sits still. This app leads with the feel because that's the one you dress for.",
        tagSuffix = "real_feel"
    ),
    GUSTS(
        title = "Gusts",
        explanation = "A gust is a short burst of faster wind inside the steady wind. The steady number is the average push; the gust is the hardest shove — and the shove is what cuts through a light layer and snatches at hats and doors.",
        tagSuffix = "gusts"
    )
}

/**
 * Small tappable ⓘ marker. [expanded] state is owned by the caller so a card
 * can hold several markers and expand one explanation at a time.
 */
@Composable
fun ExplainerMarker(
    term: WeatherTerm,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    IconButton(
        onClick = onToggle,
        modifier = modifier
            .size(32.dp)
            .testTag("explainer_marker_${term.tagSuffix}")
    ) {
        Icon(
            imageVector = Icons.Rounded.Info,
            contentDescription = if (expanded) "Hide what ${term.title} means" else "What ${term.title} means",
            tint = if (expanded) WarmAmber else TextMuted,
            modifier = Modifier.size(17.dp)
        )
    }
}

/** The expanded explanation text for a term, with its title. */
@Composable
fun ExplainerText(
    term: WeatherTerm,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.testTag("explainer_text_${term.tagSuffix}")) {
        Text(
            text = term.title,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = WarmAmber
            )
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = term.explanation,
            style = MaterialTheme.typography.bodySmall.copy(
                color = TextSecondary,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
        )
    }
}

/**
 * One tappable explainer row: term title + marker on one line, explanation
 * expanding underneath. Used inside cards that teach (e.g. Dew Point Story).
 */
@Composable
fun ExplainerRow(
    term: WeatherTerm,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = term.title,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = TextSecondary
                )
            )
            Spacer(modifier = Modifier.width(2.dp))
            ExplainerMarker(term = term, expanded = expanded, onToggle = onToggle)
        }
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            ExplainerText(term = term)
        }
    }
}
