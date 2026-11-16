package com.nova.iptv.ui.mobile.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.StarHalf
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nova.iptv.R

/**
 * Provider rating badge (`★ 7.4`) as it appears on poster tiles.
 *
 * The rating string comes from the playlist entry (Xtream `rating`) or from the artwork
 * enrichment fallback, so it is free-form — anything that is not a plain score is still shown
 * verbatim rather than being parsed and possibly mangled.
 */
@Composable
fun MobileRatingBadge(
    rating: String,
    modifier: Modifier = Modifier,
    compact: Boolean = true,
) {
    val value = com.nova.iptv.core.util.RatingFormat.label(rating)
    if (value.isEmpty()) return
    Row(
        modifier = modifier
            .background(
                color = Color.Black.copy(alpha = 0.62f),
                shape = RoundedCornerShape(50),
            )
            .padding(
                horizontal = if (compact) 6.dp else 10.dp,
                vertical = if (compact) 2.dp else 5.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Default.Star,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(if (compact) 12.dp else 16.dp),
        )
        Text(
            text = value,
            color = MaterialTheme.colorScheme.onBackground,
            style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 3.dp),
        )
    }
}

/**
 * Five tappable stars for the viewer's own score (`PlaylistRepository.setRating`).
 *
 * Half stars are honoured when rendering the stored value, and each star maps to a whole number so
 * a tap is always predictable.
 */
@Composable
fun MobileRatingStars(
    rating: Float,
    onRate: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (star in 1..5) {
            val filled = rating >= star
            val half = !filled && rating >= star - 0.5f
            IconButton(
                onClick = { onRate(star.toFloat()) },
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = when {
                        filled -> Icons.Default.Star
                        half -> Icons.Default.StarHalf
                        else -> Icons.Default.StarBorder
                    },
                    contentDescription = stringResource(R.string.mobile_rate_stars, star),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
