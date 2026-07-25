package com.localbuzz.app.feature.details.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzShapes
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

/**
 * A verification-state pill shared by Event/Special (via
 * [OrganizerBusinessCard]/[SourceInformationCard]) and Business detail's own
 * header. [isVerified] only controls tint/icon — the exact wording per
 * entity type lives with each screen's own status→label mapping
 * (`DETAIL_SCREENS.md`: "user-friendly states", never a raw confidence
 * score). Tappable when [onClick] is provided — Business detail uses this to
 * open [VerificationExplanationDialog].
 */
@Composable
fun VerificationBadge(
    label: String,
    modifier: Modifier = Modifier,
    isVerified: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val clickableModifier = if (onClick != null) {
        modifier.clickable(onClick = onClick).semantics { role = Role.Button }
    } else {
        modifier
    }
    Surface(
        modifier = clickableModifier,
        shape = LocalBuzzShapes.pill,
        color = if (isVerified) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = LocalBuzzDimens.space12, vertical = LocalBuzzDimens.space4),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space4),
        ) {
            Icon(
                imageVector = if (isVerified) LocalBuzzIcons.Verified else LocalBuzzIcons.Unavailable,
                contentDescription = null,
                modifier = Modifier.size(LocalBuzzDimens.iconSizeSmall),
                tint = if (isVerified) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (isVerified) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Business detail's "what does this badge mean" explainer (`APP_SPEC.md`:
 * "Tapping the verification badge opens an informational dialog"). Never
 * exposes verification evidence or internal review notes — just the 3
 * fixed, user-facing explanations.
 */
@Composable
fun VerificationExplanationDialog(title: String, explanation: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(explanation) },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Got it") } },
    )
}

@Preview(showBackground = true)
@Composable
private fun VerificationBadgePreview() {
    LocalBuzzTheme {
        Row(horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
            VerificationBadge(label = "Verified by business")
            VerificationBadge(label = "Not yet verified", isVerified = false)
        }
    }
}
