package com.localbuzz.app.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * LocalBuzz corner-radius scale (APP_SPEC.md §1): small controls, medium
 * cards, large sheets/dialogs, plus a pill shape for chips that isn't part of
 * the M3 [Shapes] scale.
 */
object LocalBuzzShapes {
    val small = RoundedCornerShape(8.dp)
    val medium = RoundedCornerShape(16.dp)
    val large = RoundedCornerShape(24.dp)
    val pill = RoundedCornerShape(percent = 50)
}

val localBuzzShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = LocalBuzzShapes.small,
    medium = LocalBuzzShapes.medium,
    large = LocalBuzzShapes.large,
    extraLarge = RoundedCornerShape(32.dp),
)
