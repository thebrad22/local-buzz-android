package com.localbuzz.app.core.designsystem.component

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzShapes
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

/**
 * A simple placeholder card using a plain alpha pulse — deliberately not a
 * third-party shimmer library (none of those are dependencies of this
 * project) — for first-load/loading states where real content isn't in yet.
 */
@Composable
fun SkeletonCard(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "skeleton-pulse")
    val alpha by transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 800),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeleton-alpha",
    )
    val placeholderColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha)

    Surface(
        modifier = modifier.width(200.dp),
        shape = LocalBuzzShapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Column(modifier = Modifier.padding(LocalBuzzDimens.space12)) {
            Box(placeholderColor, height = LocalBuzzDimens.cardImageHeight, cornerShape = true)
            androidx.compose.foundation.layout.Spacer(Modifier.height(LocalBuzzDimens.space8))
            Box(placeholderColor, height = 16.dp)
            androidx.compose.foundation.layout.Spacer(Modifier.height(LocalBuzzDimens.space4))
            Box(placeholderColor, height = 14.dp, widthFraction = 0.6f)
        }
    }
}

@Composable
private fun Box(
    color: Color,
    height: androidx.compose.ui.unit.Dp,
    widthFraction: Float = 1f,
    cornerShape: Boolean = false,
) {
    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .fillMaxWidth(widthFraction)
            .height(height)
            .clip(if (cornerShape) LocalBuzzShapes.small else LocalBuzzShapes.small)
            .background(color),
    )
}

@Preview(showBackground = true)
@Composable
private fun SkeletonCardPreview() {
    LocalBuzzTheme {
        SkeletonCard()
    }
}
