package com.localbuzz.app.core.designsystem.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Reusable spacing/size scale. Prefer these over ad-hoc `.dp` literals. */
object LocalBuzzDimens {
    val space4: Dp = 4.dp
    val space8: Dp = 8.dp
    val space12: Dp = 12.dp
    val space16: Dp = 16.dp
    val space20: Dp = 20.dp
    val space24: Dp = 24.dp
    val space32: Dp = 32.dp

    /** Minimum accessible touch target per APP_SPEC.md §10. */
    val minTouchTarget: Dp = 48.dp

    val cardImageHeight: Dp = 120.dp
    /** Detail-screen hero image height (Chunk 6) — taller than a card's
     * [cardImageHeight] since it's the primary visual on its own screen. */
    val heroImageHeight: Dp = 240.dp
    val iconSizeSmall: Dp = 20.dp
    val iconSizeMedium: Dp = 24.dp
    val iconSizeLarge: Dp = 48.dp
}
