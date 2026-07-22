package com.localbuzz.app.core.designsystem.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

/**
 * Primary app bar used across LocalBuzz screens. Supports an optional
 * location subtitle (Home's tappable "current location" per APP_SPEC.md
 * §4.1) and an optional navigation icon for non-top-level screens.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalBuzzTopBar(
    title: String,
    modifier: Modifier = Modifier,
    locationSubtitle: String? = null,
    onLocationClick: (() -> Unit)? = null,
    onNavigateBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {},
) {
    TopAppBar(
        modifier = modifier,
        title = {
            val titleModifier = if (onLocationClick != null && locationSubtitle != null) {
                Modifier
                    .clickable(onClick = onLocationClick)
                    .semantics { role = Role.Button }
            } else {
                Modifier
            }
            Column(modifier = titleModifier) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (locationSubtitle != null) {
                    Text(
                        text = locationSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        navigationIcon = {
            if (onNavigateBack != null) {
                IconButton(onClick = onNavigateBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Navigate back",
                    )
                }
            }
        },
        actions = { actions() },
        colors = TopAppBarDefaults.topAppBarColors(),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Preview(showBackground = true)
@Composable
private fun LocalBuzzTopBarPreview() {
    LocalBuzzTheme {
        LocalBuzzTopBar(
            title = "LocalBuzz",
            locationSubtitle = "Austin, TX",
            onLocationClick = {},
        )
    }
}
