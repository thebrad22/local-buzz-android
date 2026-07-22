package com.localbuzz.app.core.designsystem.color

import androidx.compose.ui.graphics.Color

// LocalBuzz brand tokens — see APP_SPEC.md §1. Never reference these directly
// from feature screens; go through MaterialTheme.colorScheme so light/dark/
// dynamic theming stays centralized.

val BuzzBlue = Color(0xFF2563EB)
val BuzzBlueDark = Color(0xFF5B8DEF) // lighter primary for legibility on dark surfaces
val BuzzAmber = Color(0xFFF59E0B)
val BuzzAmberDark = Color(0xFFFBBF24)

val LightBackground = Color(0xFFFAFAFA)
val LightSurface = Color(0xFFFFFFFF)
val DarkBackground = Color(0xFF121212)
val DarkSurface = Color(0xFF1C1C1E)

val OnBuzzBlue = Color(0xFFFFFFFF)
val OnBuzzAmberLight = Color(0xFF1A1400)
val OnBuzzAmberDark = Color(0xFF1A1400)

val NeutralTextLight = Color(0xFF1C1B1F)
val NeutralTextDark = Color(0xFFE6E1E5)
val NeutralBorderLight = Color(0xFFD9D9E0)
val NeutralBorderDark = Color(0xFF48464C)

val ErrorLight = Color(0xFFBA1A1A)
val OnErrorLight = Color(0xFFFFFFFF)
val ErrorContainerLight = Color(0xFFFFDAD6)
val OnErrorContainerLight = Color(0xFF410002)

val ErrorDark = Color(0xFFFFB4AB)
val OnErrorDark = Color(0xFF690005)
val ErrorContainerDark = Color(0xFF93000A)
val OnErrorContainerDark = Color(0xFFFFDAD6)

val SponsoredTint = Color(0xFFFFF3D6)
val SponsoredTintDark = Color(0xFF3A2F14)
