package com.localbuzz.app.feature.details.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.Preview
import coil3.compose.SubcomposeAsyncImage
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

/**
 * Event/Special detail's "who's behind this" card. When [businessId] exists
 * on the parent Event/Special, the caller resolves a real `Business` and
 * passes its fields here plus [onViewBusiness]; when it doesn't, only
 * [organizerNameFallback] is shown and [onViewBusiness] is omitted — never
 * fabricating a LocalBuzz business association that doesn't exist
 * (`APP_SPEC.md`).
 */
@Composable
fun OrganizerBusinessCard(
    modifier: Modifier = Modifier,
    businessName: String? = null,
    businessLogoUrl: String? = null,
    businessCategory: String? = null,
    isBusinessVerified: Boolean = false,
    organizerNameFallback: String? = null,
    onViewBusiness: (() -> Unit)? = null,
) {
    if (businessName.isNullOrBlank() && organizerNameFallback.isNullOrBlank()) return

    Card(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(LocalBuzzDimens.space16),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
        ) {
            if (!businessName.isNullOrBlank()) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
                    if (businessLogoUrl.isNullOrBlank()) {
                        Icon(
                            imageVector = LocalBuzzIcons.Business,
                            contentDescription = null,
                            modifier = Modifier.padding(LocalBuzzDimens.space8).size(LocalBuzzDimens.iconSizeMedium),
                        )
                    } else {
                        SubcomposeAsyncImage(
                            model = businessLogoUrl,
                            contentDescription = "$businessName logo",
                            modifier = Modifier.size(LocalBuzzDimens.iconSizeLarge).clip(CircleShape),
                        )
                    }
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space4)) {
                Text(text = businessName ?: organizerNameFallback.orEmpty(), style = MaterialTheme.typography.titleSmall)
                if (!businessName.isNullOrBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8), verticalAlignment = Alignment.CenterVertically) {
                        if (!businessCategory.isNullOrBlank()) {
                            Text(
                                text = businessCategory,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        VerificationBadge(
                            label = if (isBusinessVerified) "Verified" else "Unverified",
                            isVerified = isBusinessVerified,
                        )
                    }
                }
            }
            if (onViewBusiness != null && !businessName.isNullOrBlank()) {
                SecondaryButton(text = "View Business", onClick = onViewBusiness, fullWidth = false)
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun OrganizerBusinessCardPreview() {
    LocalBuzzTheme {
        OrganizerBusinessCard(
            businessName = "The Blue Note",
            businessCategory = "Live Music",
            isBusinessVerified = true,
            onViewBusiness = {},
        )
    }
}
