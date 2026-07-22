package com.localbuzz.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import dagger.hilt.android.AndroidEntryPoint

/**
 * Single-activity host. The Android 12+ system splash screen (configured via
 * [Theme.LocalBuzz.Splash] + the `core-splashscreen` compat library) covers
 * only the unavoidable cold-start gap before Compose can draw its first
 * frame, and dismisses automatically once that happens. The polished,
 * branded LocalBuzz splash experience (name, bolt mark, loading indicator)
 * is the Compose `SplashRoute` destination itself, which stays on screen for
 * as long as [com.localbuzz.app.data.repository.AppStartStateRepository]
 * takes to resolve a real start destination — a real state wait, not a
 * fixed decorative animation.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            LocalBuzzTheme {
                LocalBuzzApp()
            }
        }
    }
}
