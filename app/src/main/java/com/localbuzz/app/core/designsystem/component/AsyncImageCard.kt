package com.localbuzz.app.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzShapes
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

/**
 * A themed color pairing for [AsyncImageCard]'s placeholder state — reads
 * from [MaterialTheme.colorScheme]'s existing tonal container roles so every
 * accent stays correct in both light and dark theme without hand-picked
 * colors. Callers pick one per category (see `businessDiscoveryCategoryAccent`/
 * `EventCategory.discoveryAccent`) purely for visual variety across a feed
 * of cards that otherwise all share Material's default surface tone.
 */
enum class PlaceholderAccent {
    PRIMARY, SECONDARY, TERTIARY, NEUTRAL;

    @Composable
    fun containerColor(): Color = when (this) {
        PRIMARY -> MaterialTheme.colorScheme.primaryContainer
        SECONDARY -> MaterialTheme.colorScheme.secondaryContainer
        TERTIARY -> MaterialTheme.colorScheme.tertiaryContainer
        NEUTRAL -> MaterialTheme.colorScheme.surfaceVariant
    }

    @Composable
    fun contentColor(): Color = when (this) {
        PRIMARY -> MaterialTheme.colorScheme.onPrimaryContainer
        SECONDARY -> MaterialTheme.colorScheme.onSecondaryContainer
        TERTIARY -> MaterialTheme.colorScheme.onTertiaryContainer
        NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}

/**
 * Coil-backed image card with loading/failure placeholders and rounded
 * clipping. `imageUrl` is nullable — no real photo source exists for
 * Gemini-discovered listings (grounded text search, not an image API), so
 * this never fakes a URL just to have something to render. When there's no
 * [imageUrl], [placeholderIcon]/[accent] let a caller show a category-
 * specific icon on a soft tonal backdrop (e.g. a coffee cup on a warm tint
 * for a cafe) instead of a flat gray box with a generic glyph — still
 * honestly "no real photo," just a more deliberate-looking placeholder.
 */
@Composable
fun AsyncImageCard(
    contentDescription: String,
    modifier: Modifier = Modifier,
    imageUrl: String? = null,
    placeholderIcon: ImageVector = Icons.Filled.Image,
    accent: PlaceholderAccent = PlaceholderAccent.NEUTRAL,
    height: Dp = LocalBuzzDimens.cardImageHeight,
) {
    val hasImage = !imageUrl.isNullOrBlank()
    val containerColor = accent.containerColor()
    val backgroundModifier = if (hasImage) {
        Modifier.background(MaterialTheme.colorScheme.surfaceVariant)
    } else {
        Modifier.background(Brush.linearGradient(listOf(containerColor, containerColor.copy(alpha = 0.55f))))
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(LocalBuzzShapes.medium)
            .then(backgroundModifier),
        contentAlignment = Alignment.Center,
    ) {
        if (!hasImage) {
            Box(
                modifier = Modifier
                    .size(PLACEHOLDER_BADGE_SIZE)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = placeholderIcon,
                    contentDescription = contentDescription,
                    tint = accent.contentColor(),
                    modifier = Modifier.size(PLACEHOLDER_ICON_SIZE),
                )
            }
        } else {
            SubcomposeAsyncImage(
                model = imageUrl,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                loading = { CircularProgressIndicator() },
                error = {
                    Icon(
                        imageVector = Icons.Filled.BrokenImage,
                        contentDescription = contentDescription,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            )
        }
    }
}

private val PLACEHOLDER_BADGE_SIZE = 56.dp
private val PLACEHOLDER_ICON_SIZE = 28.dp

@Preview(showBackground = true)
@Composable
private fun AsyncImageCardPreview() {
    LocalBuzzTheme {
        AsyncImageCard(contentDescription = "Event image placeholder", accent = PlaceholderAccent.PRIMARY)
    }
}
