package com.localbuzz.app.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

@Composable
fun CompletionScreen(
    onGetStarted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(modifier = modifier) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(LocalBuzzDimens.space24),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondary) {
                Icon(
                    imageVector = LocalBuzzIcons.BrandMark,
                    contentDescription = null,
                    modifier = Modifier.padding(LocalBuzzDimens.space20).size(40.dp),
                    tint = MaterialTheme.colorScheme.onSecondary,
                )
            }
            Spacer(Modifier.height(LocalBuzzDimens.space24))
            Text(
                text = "You're all set!",
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(LocalBuzzDimens.space8))
            Text(
                text = "LocalBuzz is ready to show you what's happening nearby.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(LocalBuzzDimens.space32))
            PrimaryButton(text = "Get started", onClick = onGetStarted, fullWidth = false)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CompletionScreenPreview() {
    LocalBuzzTheme {
        CompletionScreen(onGetStarted = {})
    }
}
