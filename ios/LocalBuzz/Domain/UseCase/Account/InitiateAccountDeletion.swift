import Foundation

/// Mirrors Android's `InitiateAccountDeletionUseCase`: never writes a
/// half-complete request.
struct InitiateAccountDeletion {
    let repository: AccountDeletionRepository

    func callAsFunction(
        uid: String,
        ownedBusinesses: [Business],
        businessDispositions: [BusinessDisposition],
        acknowledgedSubscriptionWarning: Bool
    ) async -> DomainResult<String> {
        if let error = Self.validate(
            ownedBusinesses: ownedBusinesses,
            businessDispositions: businessDispositions,
            acknowledgedSubscriptionWarning: acknowledgedSubscriptionWarning
        ) {
            return .failure(.validation(message: error))
        }
        return await repository.requestDeletion(
            uid: uid,
            businessDispositions: businessDispositions,
            acknowledgedSubscriptionWarning: acknowledgedSubscriptionWarning
        )
    }

    static func validate(
        ownedBusinesses: [Business],
        businessDispositions: [BusinessDisposition],
        acknowledgedSubscriptionWarning: Bool
    ) -> String? {
        if !acknowledgedSubscriptionWarning {
            return "Acknowledge subscription handling before continuing."
        }
        let dispositioned = Set(businessDispositions.map(\.businessId))
        if ownedBusinesses.contains(where: { !dispositioned.contains($0.id) }) {
            return "Choose what happens to every business you own before continuing."
        }
        return nil
    }
}
