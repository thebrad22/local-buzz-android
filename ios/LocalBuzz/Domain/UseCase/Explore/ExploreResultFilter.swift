import Foundation

/// Pure in-memory predicates applied over an already geohash-bounded,
/// status-filtered Firestore batch. Every function here is a total,
/// crash-free predicate — missing data always resolves to "doesn't match"
/// for a positive filter rather than throwing. Mirrors Android's
/// `domain.usecase.explore.ExploreResultFilter`.
enum ExploreResultFilter {
    private static let trulyVerifiedEventStatuses: Set<EventVerificationStatus> = [.businessVerified, .adminVerified]

    static func matchesEventDate(_ event: Event, filter: ExploreDateFilter, fallbackZone: TimeZone, now: Date) -> Bool {
        if case .any = filter { return true }
        let zone = event.timezone.flatMap(TimeZone.init(identifier:)) ?? fallbackZone
        guard let range = range(for: filter, zone: zone, now: now) else { return true }
        return ExploreDateRanges.overlaps(startAt: event.startAt, endAt: event.endAt, rangeStart: range.lowerBound, rangeEnd: range.upperBound)
    }

    static func matchesSpecialDate(_ special: Special, filter: ExploreDateFilter, fallbackZone: TimeZone, now: Date) -> Bool {
        if case .any = filter { return true }
        let zone = special.timezone.flatMap(TimeZone.init(identifier:)) ?? fallbackZone
        guard let range = range(for: filter, zone: zone, now: now) else { return true }
        return ExploreDateRanges.overlaps(startAt: special.startsAt, endAt: special.expiresAt, rangeStart: range.lowerBound, rangeEnd: range.upperBound)
    }

    private static func range(for filter: ExploreDateFilter, zone: TimeZone, now: Date) -> ClosedRange<Date>? {
        switch filter {
        case .any: return nil
        case .today: return ExploreDateRanges.todayRange(now: now, zone: zone)
        case .tomorrow: return ExploreDateRanges.tomorrowRange(now: now, zone: zone)
        case .weekend: return ExploreDateRanges.weekendRange(now: now, zone: zone)
        case .customRange(let start, let end): return ExploreDateRanges.customRange(startDate: start, endDate: end, zone: zone)
        }
    }

    /// Effective price for filtering: the cheapest advertised amount, or nil
    /// when unknown/free (free is handled separately by `.free`).
    static func matchesEventPrice(_ cost: Cost?, filter: ExplorePriceFilter) -> Bool {
        switch filter {
        case .any: return true
        case .free: return cost?.type == .free
        case .under25: return priceUnder(cost?.minAmount, type: cost?.type, ceiling: 25.0)
        case .under50: return priceUnder(cost?.minAmount, type: cost?.type, ceiling: 50.0)
        case .customRange(let min, let max): return priceInRange(cost?.minAmount, type: cost?.type, min: min, max: max)
        }
    }

    static func matchesSpecialPrice(originalPrice: Double?, offerPrice: Double?, filter: ExplorePriceFilter) -> Bool {
        let effective = offerPrice ?? originalPrice
        switch filter {
        case .any: return true
        case .free: return (effective ?? -1) <= 0.0 && effective != nil
        case .under25: return (effective ?? .infinity) < 25.0
        case .under50: return (effective ?? .infinity) < 50.0
        case .customRange(let min, let max):
            guard let effective else { return false }
            return (min == nil || effective >= min!) && (max == nil || effective <= max!)
        }
    }

    private static func priceUnder(_ minAmount: Double?, type: CostType?, ceiling: Double) -> Bool {
        if type == .free { return true }
        guard let minAmount else { return false }
        return minAmount < ceiling
    }

    private static func priceInRange(_ minAmount: Double?, type: CostType?, min: Double?, max: Double?) -> Bool {
        if type == .free { return min == nil || min! <= 0.0 }
        guard let minAmount else { return false }
        return (min == nil || minAmount >= min!) && (max == nil || minAmount <= max!)
    }

    static func matchesFamilyFriendly(_ event: Event, familyFriendlyOnly: Bool) -> Bool {
        !familyFriendlyOnly || event.familyFriendly == true
    }

    static func matchesEventVerified(_ event: Event, verifiedOnly: Bool) -> Bool {
        !verifiedOnly || trulyVerifiedEventStatuses.contains(event.verificationStatus)
    }

    static func matchesBusinessVerified(_ business: Business, verifiedOnly: Bool) -> Bool {
        !verifiedOnly || business.verificationStatus == .verified
    }

    /// When `includeSourceBacked` is false, externally-sourced/source-backed
    /// events are excluded entirely — a distinct toggle from
    /// `matchesEventVerified`, since "source-backed" is a provenance label,
    /// not a subset of "verified".
    static func matchesSourceBacked(_ event: Event, includeSourceBacked: Bool) -> Bool {
        includeSourceBacked || event.verificationStatus != .sourceBacked
    }

    static func matchesOpenNow(_ business: Business, openNowOnly: Bool, now: Date) -> Bool {
        !openNowOnly || BusinessHoursCalculator.currentState(business.hours, now: now) == .open
    }
}
