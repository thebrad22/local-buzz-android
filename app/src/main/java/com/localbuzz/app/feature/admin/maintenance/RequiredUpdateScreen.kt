package com.localbuzz.app.feature.admin.maintenance

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.localbuzz.app.BuildConfig
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

/**
 * Blocking required-update screen (`ANALYTICS_AND_CONFIG.md`'s "Minimum
 * supported version" section). [onOpenPlayStore] guards against "no Play
 * Store installed" (emulators without Google Play, sideloaded installs)
 * by catching [ActivityNotFoundException] and showing a toast rather than
 * crashing or looping — this is the one thing that would otherwise create
 * the "infinite loop when Play Store is unavailable" the brief explicitly
 * warns against, since a crash here would just reopen this same blocking
 * screen on relaunch.
 */
@Composable
fun RequiredUpdateScreen(
    onRetryConfiguration: () -> Unit,
    onGetHelp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Column(
        modifier = modifier.fillMaxSize().padding(LocalBuzzDimens.space24),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = LocalBuzzIcons.Error,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(LocalBuzzDimens.iconSizeLarge),
        )
        Text(
            text = "Update required",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "This version of LocalBuzz is no longer supported. Please update to continue.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        PrimaryButton(text = "Open Play Store", onClick = { openPlayStore(context) }, fullWidth = false)
        SecondaryButton(text = "Check again", onClick = onRetryConfiguration, fullWidth = false)
        SecondaryButton(text = "Get help", onClick = onGetHelp, fullWidth = false)
    }
}

private fun openPlayStore(context: Context) {
    val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${BuildConfig.APPLICATION_ID}"))
    val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${BuildConfig.APPLICATION_ID}"))
    try {
        context.startActivity(marketIntent)
    } catch (error: ActivityNotFoundException) {
        try {
            context.startActivity(webIntent)
        } catch (error: ActivityNotFoundException) {
            Toast.makeText(context, "No app found to open the Play Store.", Toast.LENGTH_SHORT).show()
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun RequiredUpdateScreenPreview() {
    LocalBuzzTheme {
        RequiredUpdateScreen(onRetryConfiguration = {}, onGetHelp = {})
    }
}
