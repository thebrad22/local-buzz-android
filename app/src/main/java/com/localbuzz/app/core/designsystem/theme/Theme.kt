package com.localbuzz.app.core.designsystem.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.localbuzz.app.core.designsystem.color.BuzzAmber
import com.localbuzz.app.core.designsystem.color.BuzzAmberDark
import com.localbuzz.app.core.designsystem.color.BuzzBlue
import com.localbuzz.app.core.designsystem.color.BuzzBlueDark
import com.localbuzz.app.core.designsystem.color.DarkBackground
import com.localbuzz.app.core.designsystem.color.DarkSurface
import com.localbuzz.app.core.designsystem.color.ErrorContainerDark
import com.localbuzz.app.core.designsystem.color.ErrorContainerLight
import com.localbuzz.app.core.designsystem.color.ErrorDark
import com.localbuzz.app.core.designsystem.color.ErrorLight
import com.localbuzz.app.core.designsystem.color.LightBackground
import com.localbuzz.app.core.designsystem.color.LightSurface
import com.localbuzz.app.core.designsystem.color.NeutralBorderDark
import com.localbuzz.app.core.designsystem.color.NeutralBorderLight
import com.localbuzz.app.core.designsystem.color.NeutralTextDark
import com.localbuzz.app.core.designsystem.color.NeutralTextLight
import com.localbuzz.app.core.designsystem.color.OnBuzzAmberDark
import com.localbuzz.app.core.designsystem.color.OnBuzzAmberLight
import com.localbuzz.app.core.designsystem.color.OnBuzzBlue
import com.localbuzz.app.core.designsystem.color.OnErrorContainerDark
import com.localbuzz.app.core.designsystem.color.OnErrorContainerLight
import com.localbuzz.app.core.designsystem.color.OnErrorDark
import com.localbuzz.app.core.designsystem.color.OnErrorLight
import com.localbuzz.app.core.designsystem.typography.localBuzzTypography

private val LocalBuzzLightColorScheme = lightColorScheme(
    primary = BuzzBlue,
    onPrimary = OnBuzzBlue,
    secondary = BuzzAmber,
    onSecondary = OnBuzzAmberLight,
    background = LightBackground,
    onBackground = NeutralTextLight,
    surface = LightSurface,
    onSurface = NeutralTextLight,
    surfaceVariant = LightBackground,
    onSurfaceVariant = NeutralTextLight,
    outline = NeutralBorderLight,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
)

private val LocalBuzzDarkColorScheme = darkColorScheme(
    primary = BuzzBlueDark,
    onPrimary = NeutralTextLight,
    secondary = BuzzAmberDark,
    onSecondary = OnBuzzAmberDark,
    background = DarkBackground,
    onBackground = NeutralTextDark,
    surface = DarkSurface,
    onSurface = NeutralTextDark,
    surfaceVariant = DarkSurface,
    onSurfaceVariant = NeutralTextDark,
    outline = NeutralBorderDark,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
)

/**
 * Root LocalBuzz theme. `useDynamicColor` defaults to false: Material You
 * dynamic color is an explicit opt-in per APP_SPEC.md §1 ("dynamic color
 * optional... behind a clearly defined setting"), not the default look, so
 * the brand palette above is what most users see. A later Account settings
 * screen can flip this once a persisted user preference exists.
 */
@Composable
fun LocalBuzzTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    useDynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dynamicColorSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colorScheme = when {
        useDynamicColor && dynamicColorSupported -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> LocalBuzzDarkColorScheme
        else -> LocalBuzzLightColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = localBuzzTypography,
        shapes = localBuzzShapes,
        content = content,
    )
}
