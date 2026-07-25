package com.localbuzz.app.feature.buzz.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import com.localbuzz.app.core.designsystem.component.LocalBuzzTextField
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzShapes
import com.localbuzz.app.domain.model.BuzzMessage

/**
 * Text field, character counter, image attachment, send, loading, slow-mode
 * countdown, draft preservation (the composer's `text`/`pendingImageUri` are
 * plain `BuzzUiState.Content` fields, so they survive recomposition/rotation
 * for free without a separate draft store — APP_SPEC.md's composer spec).
 */
@Composable
fun BuzzComposer(
    text: String,
    onTextChanged: (String) -> Unit,
    pendingImageUri: String?,
    isUploadingImage: Boolean,
    onAttachImage: () -> Unit,
    onClearImage: () -> Unit,
    isSending: Boolean,
    canSend: Boolean,
    slowModeRemainingSeconds: Int,
    isEditing: Boolean,
    onCancelEdit: () -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().padding(LocalBuzzDimens.space8)) {
        if (isEditing) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("Editing message", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                IconButton(onClick = onCancelEdit) { Icon(Icons.Filled.Close, contentDescription = "Cancel edit") }
            }
        }
        if (pendingImageUri != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = LocalBuzzShapes.medium) {
                    SubcomposeAsyncImage(
                        model = pendingImageUri,
                        contentDescription = "Attached image preview",
                        modifier = Modifier.size(64.dp).clip(LocalBuzzShapes.medium),
                        contentScale = ContentScale.Crop,
                    )
                }
                if (isUploadingImage) {
                    CircularProgressIndicator(modifier = Modifier.padding(start = LocalBuzzDimens.space8).size(LocalBuzzDimens.iconSizeSmall))
                } else {
                    IconButton(onClick = onClearImage) { Icon(Icons.Filled.Close, contentDescription = "Remove image") }
                }
            }
        }
        if (slowModeRemainingSeconds > 0) {
            Text(
                text = "Slow mode: wait ${slowModeRemainingSeconds}s before sending again",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.padding(bottom = LocalBuzzDimens.space4),
            )
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
            IconButton(onClick = onAttachImage, enabled = !isSending && pendingImageUri == null) {
                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = "Attach image")
            }
            LocalBuzzTextField(
                value = text,
                onValueChange = onTextChanged,
                label = "Message",
                modifier = Modifier.weight(1f),
                singleLine = false,
                enabled = !isSending,
                supportingText = if (text.length > BuzzMessage.MAX_TEXT_LENGTH - 100) "${text.length}/${BuzzMessage.MAX_TEXT_LENGTH}" else null,
            )
            if (isSending) {
                CircularProgressIndicator(modifier = Modifier.size(LocalBuzzDimens.iconSizeMedium).padding(LocalBuzzDimens.space12))
            } else {
                IconButton(onClick = onSend, enabled = canSend, modifier = Modifier.size(LocalBuzzDimens.minTouchTarget)) {
                    Icon(imageVector = Icons.AutoMirrored.Filled.Send, contentDescription = "Send message")
                }
            }
        }
    }
}
