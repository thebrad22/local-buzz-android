package com.localbuzz.app.feature.trips.component

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.itinerary.TripConflict
import com.localbuzz.app.core.itinerary.TripConflictSeverity

/** Never color alone (`APP_SPEC.md` §10 accessibility) — an icon + explicit text always accompanies the severity color. */
@Composable
fun ConflictBadge(conflict: TripConflict, modifier: Modifier = Modifier) {
    val (icon, color) = when (conflict.severity) {
        TripConflictSeverity.BLOCKING -> Icons.Filled.ErrorOutline to MaterialTheme.colorScheme.error
        TripConflictSeverity.WARNING -> Icons.Filled.WarningAmber to MaterialTheme.colorScheme.tertiary
        TripConflictSeverity.INFO -> Icons.Filled.Info to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(modifier = modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.padding(end = LocalBuzzDimens.space4))
        Text(text = conflict.message, style = MaterialTheme.typography.bodySmall, color = color)
    }
}
