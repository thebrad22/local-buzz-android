import FirebaseFirestore
import Foundation

/// One entity's (event/special/business) summed engagement counters over a
/// date window — never a per-user log, matching `analyticsDaily`'s
/// aggregate-only shape. Mirrors Android's `BusinessContentAnalyticsSummary`.
struct BusinessContentAnalyticsSummary {
    let entityType: String
    let entityId: String
    var detailViews: Int = 0
    var saves: Int = 0
    var unsaves: Int = 0
    var shares: Int = 0
    var directions: Int = 0
    var calendarOpens: Int = 0
    var ticketOpens: Int = 0
    var sourceOpens: Int = 0
    var offerOpens: Int = 0
    var couponCopies: Int = 0
    var phoneOpens: Int = 0
    var websiteOpens: Int = 0
    var socialOpens: Int = 0
    var reports: Int = 0
    var daysWithData: Int = 0
}

/// Reads the protected `analyticsDaily` aggregate collection for the
/// dashboard's "basic analytics" cards (views, saves, directions, offer/
/// ticket opens — never a raw per-user log). Each document ID is
/// `{entityType}_{entityId}_{yyyyMMdd}` (UTC calendar day) — this queries a
/// *document-ID range* for one entity across the last `days` days rather
/// than fetching the whole collection, the same prefix-range trick
/// `Geohash.swift`'s query bounds use. Mirrors Android's `BusinessAnalyticsDataSource`.
///
/// **Known limitation** (see `BUSINESS_MANAGEMENT.md` §6): `firestore.rules`
/// currently gates every `analyticsDaily` read to `isAdmin()` only — a
/// business owner/manager reading their own entity's analytics needs a rules
/// addition this chunk cannot make itself. This method is correct and ready
/// for the moment that rule is added; today it returns `.permissionDenied`
/// for a real (non-admin) owner.
protocol BusinessAnalyticsDataSource {
    func getSummary(entityType: String, entityId: String, now: Date, days: Int) async -> DomainResult<BusinessContentAnalyticsSummary>
}

extension BusinessAnalyticsDataSource {
    func getSummary(entityType: String, entityId: String, now: Date) async -> DomainResult<BusinessContentAnalyticsSummary> {
        await getSummary(entityType: entityType, entityId: entityId, now: now, days: DefaultBusinessAnalyticsDataSource.defaultWindowDays)
    }
}

final class DefaultBusinessAnalyticsDataSource: BusinessAnalyticsDataSource {
    fileprivate static let defaultWindowDays = 30

    private let firebaseAvailability: FirebaseAvailability
    private let firestore: () -> Firestore

    init(firebaseAvailability: FirebaseAvailability, firestore: @escaping () -> Firestore = { Firestore.firestore() }) {
        self.firebaseAvailability = firebaseAvailability
        self.firestore = firestore
    }

    func getSummary(entityType: String, entityId: String, now: Date, days: Int) async -> DomainResult<BusinessContentAnalyticsSummary> {
        await firestoreCall(firebaseAvailability) {
            let formatter = DateFormatter()
            formatter.locale = Locale(identifier: "en_US_POSIX")
            formatter.dateFormat = "yyyyMMdd"
            formatter.timeZone = TimeZone(identifier: "UTC")

            let secondsPerDay: TimeInterval = 86_400
            let endDateExclusive = formatter.string(from: now.addingTimeInterval(secondsPerDay))
            let startDate = formatter.string(from: now.addingTimeInterval(-Double(days - 1) * secondsPerDay))
            let prefix = "\(entityType)_\(entityId)"

            let snapshot = try await self.firestore().collection(FirestorePaths.analyticsDaily)
                .order(by: FieldPath.documentID())
                .start(at: ["\(prefix)_\(startDate)"])
                .end(before: ["\(prefix)_\(endDateExclusive)"])
                .getDocuments()

            var summary = BusinessContentAnalyticsSummary(entityType: entityType, entityId: entityId)
            for document in snapshot.documents {
                let data = document.data()
                summary.detailViews += (data["detailViews"] as? Int) ?? 0
                summary.saves += (data["saves"] as? Int) ?? 0
                summary.unsaves += (data["unsaves"] as? Int) ?? 0
                summary.shares += (data["shares"] as? Int) ?? 0
                summary.directions += (data["directions"] as? Int) ?? 0
                summary.calendarOpens += (data["calendarOpens"] as? Int) ?? 0
                summary.ticketOpens += (data["ticketOpens"] as? Int) ?? 0
                summary.sourceOpens += (data["sourceOpens"] as? Int) ?? 0
                summary.offerOpens += (data["offerOpens"] as? Int) ?? 0
                summary.couponCopies += (data["couponCopies"] as? Int) ?? 0
                summary.phoneOpens += (data["phoneOpens"] as? Int) ?? 0
                summary.websiteOpens += (data["websiteOpens"] as? Int) ?? 0
                summary.socialOpens += (data["socialOpens"] as? Int) ?? 0
                summary.reports += (data["reports"] as? Int) ?? 0
                summary.daysWithData += 1
            }
            return summary
        }
    }
}
