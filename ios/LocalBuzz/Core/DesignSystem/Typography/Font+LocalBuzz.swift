import SwiftUI
import UIKit

/// LocalBuzz type scale — ported 1:1 from Android's
/// `core/designsystem/typography/Typography.kt` (`LocalBuzzTextStyles`).
/// Base point sizes/weights are numerically identical to Android's `.sp`
/// values (sp and pt are both density-independent, so no unit conversion —
/// same rule `IOS_CHUNK_STEPS.md` gives for the corner-radius scale). Each
/// style is built from `UIFontMetrics` against the closest matching
/// `UIFont.TextStyle` so it scales with Dynamic Type (APP_SPEC.md §1's
/// "respects system font size up to at least 200%"), matching Android's
/// `.sp`-based scaling with the system font setting.
enum LocalBuzzTextStyles {
    static var displayHeading: Font { scaled(size: 34, weight: .bold, relativeTo: .largeTitle) }
    static var screenTitle: Font { scaled(size: 24, weight: .semibold, relativeTo: .title1) }
    static var sectionHeading: Font { scaled(size: 18, weight: .semibold, relativeTo: .title3) }
    static var cardTitle: Font { scaled(size: 16, weight: .medium, relativeTo: .headline) }
    static var body: Font { scaled(size: 16, weight: .regular, relativeTo: .body) }
    static var bodySecondary: Font { scaled(size: 14, weight: .regular, relativeTo: .subheadline) }
    static var label: Font { scaled(size: 12, weight: .medium, relativeTo: .caption1) }
    static var button: Font { scaled(size: 14, weight: .semibold, relativeTo: .subheadline) }
    static var caption: Font { scaled(size: 12, weight: .regular, relativeTo: .caption2) }

    private static func scaled(size: CGFloat, weight: UIFont.Weight, relativeTo textStyle: UIFont.TextStyle) -> Font {
        let baseFont = UIFont.systemFont(ofSize: size, weight: weight)
        let scaledFont = UIFontMetrics(forTextStyle: textStyle).scaledFont(for: baseFont)
        return Font(scaledFont)
    }
}

/// Material 3 role names Android's `Typography` maps `LocalBuzzTextStyles`
/// onto (`localBuzzTypography` in `Typography.kt`) — kept as aliases so
/// component ports that think in M3 role terms (e.g. "use titleMedium here")
/// can cross-reference directly against the Kotlin source.
extension LocalBuzzTextStyles {
    static var displayLarge: Font { displayHeading }
    static var headlineMedium: Font { screenTitle }
    static var titleMedium: Font { sectionHeading }
    static var titleSmall: Font { cardTitle }
    static var bodyLarge: Font { body }
    static var bodyMedium: Font { bodySecondary }
    static var labelSmall: Font { label }
    static var labelLarge: Font { button }
    static var bodySmall: Font { caption }
}
