package com.localbuzz.app.feature.trips.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.feature.trips.detail.ItineraryItemUiModel
import java.util.Locale

@Composable
fun ItineraryItemCard(
    model: ItineraryItemUiModel,
    onClick: () -> Unit,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?,
    onDelete: () -> Unit,
    onAddToCalendar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val item = model.item
    Column(modifier = modifier) {
        if (model.distanceFromPreviousMiles != null) {
            Text(
                text = String.format(Locale.US, "%.1f mi from previous stop", model.distanceFromPreviousMiles),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = LocalBuzzDimens.space16, bottom = LocalBuzzDimens.space4),
            )
        } else if (item.geo == null && !item.venueName.isNullOrBlank()) {
            Text(
                text = "Distance unknown — no coordinates",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = LocalBuzzDimens.space16, bottom = LocalBuzzDimens.space4),
            )
        }
        Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
            Row(modifier = Modifier.padding(LocalBuzzDimens.space16), verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space4)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
                        Text(text = item.startTime ?: "Time TBD", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        TypeChip(item.type.value)
                        if (item.isFixed) {
                            Icon(imageVector = Icons.Filled.Lock, contentDescription = "Fixed — won't move during optimization")
                        }
                    }
                    Text(text = item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (!item.venueName.isNullOrBlank()) {
                        Text(text = item.venueName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (!item.costLabel.isNullOrBlank()) {
                        Text(text = item.costLabel, style = MaterialTheme.typography.bodySmall)
                    }
                    model.conflicts.forEach { conflict -> ConflictBadge(conflict) }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(onClick = { onMoveUp?.invoke() }, enabled = onMoveUp != null) {
                        Icon(imageVector = Icons.Filled.KeyboardArrowUp, contentDescription = "Move earlier")
                    }
                    IconButton(onClick = { onMoveDown?.invoke() }, enabled = onMoveDown != null) {
                        Icon(imageVector = Icons.Filled.KeyboardArrowDown, contentDescription = "Move later")
                    }
                    IconButton(onClick = onAddToCalendar) {
                        Icon(imageVector = Icons.Filled.CalendarToday, contentDescription = "Add to calendar")
                    }
                    IconButton(onClick = onDelete) {
                        Icon(imageVector = Icons.Filled.Delete, contentDescription = "Remove from trip")
                    }
                }
            }
        }
    }
}

@Composable
private fun TypeChip(typeValue: String) {
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small) {
        Text(
            text = typeValue.replace('_', ' ').replaceFirstChar { it.uppercase() },
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = LocalBuzzDimens.space8, vertical = 2.dp),
        )
    }
}
