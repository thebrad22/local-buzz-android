import CoreGraphics

/// Reusable spacing/size scale — ported 1:1 from Android's
/// `core/designsystem/theme/Dimens.kt` (`LocalBuzzDimens`). Prefer these over
/// ad-hoc point literals.
enum LocalBuzzDimens {
    static let space4: CGFloat = 4
    static let space8: CGFloat = 8
    static let space12: CGFloat = 12
    static let space16: CGFloat = 16
    static let space20: CGFloat = 20
    static let space24: CGFloat = 24
    static let space32: CGFloat = 32

    /// Minimum accessible touch target per APP_SPEC.md §1 — iOS's own HIG
    /// minimum is 44pt, but this app targets Android's 48dp figure for
    /// cross-platform parity per `IOS_CHUNK_STEPS.md` Chunk 2.
    static let minTouchTarget: CGFloat = 48

    static let cardImageHeight: CGFloat = 120
    /// Detail-screen hero image height (Chunk 7) — taller than a card's
    /// `cardImageHeight` since it's the primary visual on its own screen.
    static let heroImageHeight: CGFloat = 240
    static let iconSizeSmall: CGFloat = 20
    static let iconSizeMedium: CGFloat = 24
    static let iconSizeLarge: CGFloat = 48
}
