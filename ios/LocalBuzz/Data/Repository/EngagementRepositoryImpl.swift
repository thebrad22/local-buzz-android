import FirebaseFunctions
import Foundation

/// Mirrors Android's `EngagementRepositoryImpl` — same callable name
/// (`recordEngagement`) and payload keys. Degrades to a `.backendUnavailable`
/// failure when Firebase isn't configured, never a crash.
final class EngagementRepositoryImpl: EngagementRepository {
    private let firebaseAvailability: FirebaseAvailability
    private let functions: () -> Functions

    init(firebaseAvailability: FirebaseAvailability, functions: @escaping () -> Functions = { Functions.functions() }) {
        self.firebaseAvailability = firebaseAvailability
        self.functions = functions
    }

    func recordEngagement(
        entityType: SavedItemEntityType,
        entityId: String,
        actionType: EngagementActionType,
        businessId: String?,
        idempotencyKey: String?
    ) async -> DomainResult<Void> {
        guard firebaseAvailability.isInitialized() else { return .failure(.backendUnavailable) }
        var payload: [String: Any] = [
            "entityType": entityType.rawValue,
            "entityId": entityId,
            "actionType": actionType.rawValue
        ]
        if let businessId { payload["businessId"] = businessId }
        if let idempotencyKey { payload["idempotencyKey"] = idempotencyKey }
        let callable = functions().httpsCallable("recordEngagement")
        let sendablePayload = payload
        return await runCatchingFunctions {
            _ = try await callable.call(sendablePayload)
            return ()
        }
    }
}
