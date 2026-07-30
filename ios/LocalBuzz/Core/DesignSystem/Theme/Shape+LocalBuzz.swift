import SwiftUI

/// LocalBuzz corner-radius scale — ported 1:1 from Android's
/// `core/designsystem/theme/Shape.kt` (`LocalBuzzShapes`). dp and pt are both
/// density-independent, so this is a direct numeric copy, not a unit
/// conversion (same note `IOS_CHUNK_STEPS.md` gives for this transcription).
enum LocalBuzzShapes {
    static let small: CGFloat = 8
    static let medium: CGFloat = 16
    static let large: CGFloat = 24
    /// Android's `RoundedCornerShape(percent = 50)` — a full pill/stadium
    /// shape, which SwiftUI expresses as `Capsule()` rather than a corner
    /// radius; see `pillShape` below.
    static let pill = Capsule()
}

extension Shape where Self == RoundedRectangle {
    static var localBuzzSmall: RoundedRectangle { RoundedRectangle(cornerRadius: LocalBuzzShapes.small, style: .continuous) }
    static var localBuzzMedium: RoundedRectangle { RoundedRectangle(cornerRadius: LocalBuzzShapes.medium, style: .continuous) }
    static var localBuzzLarge: RoundedRectangle { RoundedRectangle(cornerRadius: LocalBuzzShapes.large, style: .continuous) }
}
