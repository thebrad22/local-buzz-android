import Foundation

/// Pure status-transition rules for owner-managed content. Mirrors Android's
/// `ContentLifecycle` (`domain/usecase/business/ContentLifecycle.kt`).
enum ContentLifecycle {
    static func canPublishEvent(_ status: EventStatus) -> Bool { status == .draft || status == .unpublished }
    static func canUnpublishEvent(_ status: EventStatus) -> Bool { status == .published }
    static func canDuplicateEvent(_ status: EventStatus) -> Bool { status != .removed }
    static func canDeleteEvent(_ status: EventStatus) -> Bool { status != .removed }
    static func canEditEvent(_ status: EventStatus) -> Bool { status != .removed }

    static func canPublishSpecial(_ status: SpecialStatus) -> Bool { status == .draft || status == .unpublished }
    static func canUnpublishSpecial(_ status: SpecialStatus) -> Bool { status == .published }
    static func canDuplicateSpecial(_ status: SpecialStatus) -> Bool { status != .removed }
    static func canDeleteSpecial(_ status: SpecialStatus) -> Bool { status != .removed }
    static func canEditSpecial(_ status: SpecialStatus) -> Bool { status != .removed }

    static func canPublishBusiness(_ status: BusinessStatus) -> Bool { status == .draft || status == .inactive }
    static func canDeactivateBusiness(_ status: BusinessStatus) -> Bool { status == .active }
}
