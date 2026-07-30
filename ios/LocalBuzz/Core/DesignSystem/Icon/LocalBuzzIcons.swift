import SwiftUI

/// SF Symbol names used across LocalBuzz — ported from Android's
/// `core/designsystem/icon/LocalBuzzIcons.kt`. Android bundles Material
/// icons locally (no remote icon fonts/CDNs); SF Symbols is the built-in iOS
/// equivalent, so no bundled asset is needed here either. Each entry is the
/// closest SF Symbol match to its Material icon by meaning, not by visual
/// shape — expect minor stylistic drift between platforms, same as any
/// system-icon-set swap.
enum LocalBuzzIcons {
    /// The "buzz" lightning-bolt brand mark used on Splash and empty states.
    static let brandMark = "bolt.fill"

    static let homeFilled = "house.fill"
    static let homeOutlined = "house"
    static let exploreFilled = "safari.fill"
    static let exploreOutlined = "safari"
    static let buzzFilled = "bubble.left.and.bubble.right.fill"
    static let buzzOutlined = "bubble.left.and.bubble.right"
    static let tripsFilled = "suitcase.fill"
    static let tripsOutlined = "suitcase"
    static let accountFilled = "person.fill"
    static let accountOutlined = "person"

    static let notification = "bell.fill"
    static let error = "exclamationmark.circle"
    static let offline = "wifi.slash"
    static let emptyInbox = "tray.fill"

    // Discovery-card icons (Home feed cards, Chunk 5).
    static let saved = "bookmark.fill"
    static let unsaved = "bookmark"
    static let share = "square.and.arrow.up"
    static let directions = "arrow.triangle.turn.up.right.diamond.fill"
    static let verified = "checkmark.seal.fill"
    static let call = "phone.fill"
    static let website = "globe"
    static let cancelled = "calendar.badge.exclamationmark"
    static let report = "flag.fill"
    static let overflowMenu = "ellipsis"
    static let distance = "location.fill"

    // Detail-screen icons (Chunk 7).
    static let calendar = "calendar"
    static let ticket = "ticket.fill"
    static let copy = "doc.on.doc"
    static let source = "arrow.up.right.square"
    static let coupon = "tag.fill"
    static let business = "building.2.fill"
    static let hours = "clock.fill"
    static let unavailable = "questionmark.circle"
}
