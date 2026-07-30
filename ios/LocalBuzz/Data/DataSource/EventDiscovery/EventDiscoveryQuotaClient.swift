import FirebaseFirestore
import Foundation

struct EventDiscoveryQuotaConsumeResult {
    let allowed: Bool
    let state: EventDiscoveryQuotaState
}

/// `aiUsage/{uid}/days/{yyyyMMdd}` -- direct port of Android's
/// `EventDiscoveryQuotaClient`, tracking its own `eventDiscoverySearchCount`
/// field on the same shared per-user daily doc so a future business-discovery
/// port's own quota never interferes with this one. Also a soft,
/// client-enforced quota (this project has no deployed Cloud Function to
/// enforce it server-side, same Spark-plan constraint as everywhere else in
/// this feature) -- `firestore.rules` constrains writes to a same-day +1
/// increment capped at the Pro daily limit.
final class EventDiscoveryQuotaClient {
    private let firestore: () -> Firestore
    private let entitlementRepository: EntitlementRepository

    init(firestore: @escaping () -> Firestore = { Firestore.firestore() }, entitlementRepository: EntitlementRepository) {
        self.firestore = firestore
        self.entitlementRepository = entitlementRepository
    }

    func peek(uid: String) async -> EventDiscoveryQuotaState {
        let today = Self.today()
        let limit = await currentLimit()
        let used = (try? await dayRef(uid: uid, day: today).getDocument())
            .flatMap { ($0.get(Self.fieldCount) as? NSNumber)?.intValue } ?? 0
        return EventDiscoveryQuotaState(used: used, limit: limit, remaining: max(0, limit - used), resetDate: today.adding(days: 1))
    }

    func tryConsume(uid: String) async -> EventDiscoveryQuotaConsumeResult {
        let today = Self.today()
        let limit = await currentLimit()
        let ref = dayRef(uid: uid, day: today)

        let outcome: (used: Int, allowed: Bool)? = try? await Self.runTransaction(firestore()) { transaction in
            let snapshot = try transaction.getDocument(ref)
            let used = (snapshot.get(Self.fieldCount) as? NSNumber)?.intValue ?? 0
            if used >= limit {
                return (used, false)
            }
            transaction.setData(
                [Self.fieldCount: FieldValue.increment(Int64(1)), Self.fieldUpdatedAt: FieldValue.serverTimestamp()],
                forDocument: ref,
                merge: true
            )
            return (used + 1, true)
        }

        // A transaction failure (offline, etc.) fails closed -- never
        // silently grants quota just because the read/write itself errored.
        let (used, allowed) = outcome ?? (limit, false)
        return EventDiscoveryQuotaConsumeResult(
            allowed: allowed,
            state: EventDiscoveryQuotaState(used: used, limit: limit, remaining: max(0, limit - used), resetDate: today.adding(days: 1))
        )
    }

    private func currentLimit() async -> Int {
        (await entitlementRepository.currentStatus().isProActive) ? Self.proDailyLimit : Self.freeDailyLimit
    }

    private func dayRef(uid: String, day: CalendarDate) -> DocumentReference {
        firestore()
            .collection(FirestorePaths.aiUsage)
            .document(uid)
            .collection(FirestorePaths.aiUsageDaysSubcollection)
            .document(Self.dayKey(day))
    }

    private static func today() -> CalendarDate {
        CalendarDate.from(date: Date(), zone: TimeZone(identifier: "UTC")!)
    }

    private static func dayKey(_ day: CalendarDate) -> String {
        String(format: "%04d%02d%02d", day.year, day.month, day.day)
    }

    private static func runTransaction<T>(_ db: Firestore, _ updateBlock: @escaping (Transaction) throws -> T) async throws -> T {
        try await withCheckedThrowingContinuation { (continuation: CheckedContinuation<T, Error>) in
            db.runTransaction({ transaction, errorPointer -> Any? in
                do {
                    return try updateBlock(transaction)
                } catch {
                    errorPointer?.pointee = error as NSError
                    return nil
                }
            }, completion: { result, error in
                if let error {
                    continuation.resume(throwing: error)
                } else {
                    // Safe: `updateBlock` above always returns exactly `T` on
                    // the success path; a thrown `updateBlock` sets
                    // `errorPointer` instead, which routes into the `error`
                    // branch above, never here.
                    continuation.resume(returning: result as! T) // swiftlint:disable:this force_cast
                }
            })
        }
    }

    private static let freeDailyLimit = 5
    private static let proDailyLimit = 25
    private static let fieldCount = "eventDiscoverySearchCount"
    private static let fieldUpdatedAt = "updatedAt"
}
