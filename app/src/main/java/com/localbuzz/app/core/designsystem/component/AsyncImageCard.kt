package com.localbuzz.app.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import coil3.compose.SubcomposeAsyncImage
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzShapes
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

/**
 * Coil-backed image card with loading/failure placeholders and rounded
 * clipping. `imageUrl` is nullable and expected to stay null until real
 * event/business photo URLs exist (later chunks) — this chunk never fakes a
 * URL just to have something to render.
 */
@Composable
fun AsyncImageCard(
    contentDescription: String,
    modifier: Modifier = Modifier,
    imageUrl: String? = null,
    height: Dp = LocalBuzzDimens.cardImageHeight,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(LocalBuzzShapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (imageUrl.isNullOrBlank()) {
            Icon(
                imageVector = Icons.Filled.Image,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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

@Preview(showBackground = true)
@Composable
private fun AsyncImageCardPreview() {
    LocalBuzzTheme {
        AsyncImageCard(contentDescription = "Event image placeholder")
    }
}
