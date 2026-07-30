import SwiftUI
import UIKit

/// LocalBuzz brand and semantic color tokens — ported 1:1 from Android's
/// `core/designsystem/color/Color.kt` and `core/designsystem/theme/Theme.kt`
/// (`LocalBuzzLightColorScheme`/`LocalBuzzDarkColorScheme`). Never reference
/// `Color(hex:)` directly from feature screens; go through `LocalBuzzColors`
/// so light/dark stays centralized, same rule as Android's
/// `MaterialTheme.colorScheme`.
///
/// Each token is a dynamic `Color` that resolves per `UITraitCollection`'s
/// `userInterfaceStyle`, the SwiftUI/UIKit equivalent of Compose picking
/// between `LocalBuzzLightColorScheme` and `LocalBuzzDarkColorScheme`.
enum LocalBuzzColors {
    // MARK: Raw brand tokens (Color.kt)

    static let buzzBlue = Color(hex: 0x2563EB)
    static let buzzBlueDark = Color(hex: 0x5B8DEF)
    static let buzzAmber = Color(hex: 0xF59E0B)
    static let buzzAmberDark = Color(hex: 0xFBBF24)

    static let lightBackground = Color(hex: 0xFAFAFA)
    static let lightSurface = Color(hex: 0xFFFFFF)
    static let darkBackground = Color(hex: 0x121212)
    static let darkSurface = Color(hex: 0x1C1C1E)

    static let onBuzzBlue = Color(hex: 0xFFFFFF)
    static let onBuzzAmberLight = Color(hex: 0x1A1400)
    static let onBuzzAmberDark = Color(hex: 0x1A1400)

    static let neutralTextLight = Color(hex: 0x1C1B1F)
    static let neutralTextDark = Color(hex: 0xE6E1E5)
    static let neutralBorderLight = Color(hex: 0xD9D9E0)
    static let neutralBorderDark = Color(hex: 0x48464C)

    static let errorLight = Color(hex: 0xBA1A1A)
    static let onErrorLight = Color(hex: 0xFFFFFF)
    static let errorContainerLight = Color(hex: 0xFFDAD6)
    static let onErrorContainerLight = Color(hex: 0x410002)

    static let errorDark = Color(hex: 0xFFB4AB)
    static let onErrorDark = Color(hex: 0x690005)
    static let errorContainerDark = Color(hex: 0x93000A)
    static let onErrorContainerDark = Color(hex: 0xFFDAD6)

    static let sponsoredTintLight = Color(hex: 0xFFF3D6)
    static let sponsoredTintDark = Color(hex: 0x3A2F14)

    // MARK: Semantic tokens (Theme.kt's LocalBuzzLightColorScheme / LocalBuzzDarkColorScheme)

    static let primary = Color(light: buzzBlue, dark: buzzBlueDark)
    static let onPrimary = Color(light: onBuzzBlue, dark: neutralTextLight)
    static let secondary = Color(light: buzzAmber, dark: buzzAmberDark)
    static let onSecondary = Color(light: onBuzzAmberLight, dark: onBuzzAmberDark)
    static let background = Color(light: lightBackground, dark: darkBackground)
    static let onBackground = Color(light: neutralTextLight, dark: neutralTextDark)
    static let surface = Color(light: lightSurface, dark: darkSurface)
    static let onSurface = Color(light: neutralTextLight, dark: neutralTextDark)
    static let surfaceVariant = Color(light: lightBackground, dark: darkSurface)
    static let onSurfaceVariant = Color(light: neutralTextLight, dark: neutralTextDark)
    static let outline = Color(light: neutralBorderLight, dark: neutralBorderDark)
    static let error = Color(light: errorLight, dark: errorDark)
    static let onError = Color(light: onErrorLight, dark: onErrorDark)
    static let errorContainer = Color(light: errorContainerLight, dark: errorContainerDark)
    static let onErrorContainer = Color(light: onErrorContainerLight, dark: onErrorContainerDark)
    static let sponsoredTint = Color(light: sponsoredTintLight, dark: sponsoredTintDark)

    /// Approximated. Android never hand-specifies these three container roles
    /// in `Color.kt`/`Theme.kt` — Compose Material 3 fills them in from its
    /// own algorithmically-derived (HCT) baseline tonal palette for the given
    /// seed colors, which isn't reproduced here. These values are a
    /// reasonable stand-in used only by `AsyncImageCard`'s placeholder
    /// backdrop tinting (`PlaceholderAccent`) — not pixel-critical brand
    /// color. Verify against a running Android build per this chunk's
    /// "compare the preview catalog against Android" step and adjust if they
    /// read as visibly off.
    static let primaryContainer = Color(light: Color(hex: 0xDCE6FF), dark: Color(hex: 0x253966))
    static let onPrimaryContainer = Color(light: Color(hex: 0x001A41), dark: Color(hex: 0xDCE6FF))
    static let secondaryContainer = Color(light: Color(hex: 0xFFE5B8), dark: Color(hex: 0x573D00))
    static let onSecondaryContainer = Color(light: Color(hex: 0x2A1800), dark: Color(hex: 0xFFE5B8))
    static let tertiaryContainer = Color(light: Color(hex: 0xB3F1E6), dark: Color(hex: 0x0B3D36))
    static let onTertiaryContainer = Color(light: Color(hex: 0x00201B), dark: Color(hex: 0xB3F1E6))
}

extension Color {
    /// A single fixed RGB color from a `0xRRGGBB` literal (alpha always 1),
    /// matching Android's `Color(0xFF......)` construction (Android's leading
    /// `FF` is opaque alpha, dropped here since it's always opaque).
    init(hex: UInt32) {
        self.init(
            red: Double((hex >> 16) & 0xFF) / 255,
            green: Double((hex >> 8) & 0xFF) / 255,
            blue: Double(hex & 0xFF) / 255
        )
    }

    /// A color that resolves to `light` or `dark` depending on the current
    /// `UITraitCollection.userInterfaceStyle` — the dynamic-color equivalent
    /// of Compose picking between a light and dark `ColorScheme`.
    init(light: Color, dark: Color) {
        self.init(UIColor { traits in
            traits.userInterfaceStyle == .dark ? UIColor(dark) : UIColor(light)
        })
    }
}
