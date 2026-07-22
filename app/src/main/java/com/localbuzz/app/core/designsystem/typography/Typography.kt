package com.localbuzz.app.core.designsystem.typography

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * LocalBuzz type scale, expressed as named roles (display heading, screen
 * title, section heading, card title, body, secondary body, label, button,
 * caption) mapped onto Material 3's [Typography] slots. Sizes use `.sp` so
 * they scale with the system font setting (APP_SPEC.md §10); avoid `.dp` for
 * any text size.
 */
private val baseFontFamily = FontFamily.Default

object LocalBuzzTextStyles {
    val displayHeading = TextStyle(
        fontFamily = baseFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = 0.sp,
    )
    val screenTitle = TextStyle(
        fontFamily = baseFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
    )
    val sectionHeading = TextStyle(
        fontFamily = baseFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
    )
    val cardTitle = TextStyle(
        fontFamily = baseFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    )
    val body = TextStyle(
        fontFamily = baseFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    )
    val bodySecondary = TextStyle(
        fontFamily = baseFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    )
    val label = TextStyle(
        fontFamily = baseFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp,
    )
    val button = TextStyle(
        fontFamily = baseFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
    )
    val caption = TextStyle(
        fontFamily = baseFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    )
}

val localBuzzTypography = Typography(
    displayLarge = LocalBuzzTextStyles.displayHeading,
    headlineMedium = LocalBuzzTextStyles.screenTitle,
    titleMedium = LocalBuzzTextStyles.sectionHeading,
    titleSmall = LocalBuzzTextStyles.cardTitle,
    bodyLarge = LocalBuzzTextStyles.body,
    bodyMedium = LocalBuzzTextStyles.bodySecondary,
    labelSmall = LocalBuzzTextStyles.label,
    labelLarge = LocalBuzzTextStyles.button,
    bodySmall = LocalBuzzTextStyles.caption,
)
