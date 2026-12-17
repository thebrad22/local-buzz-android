import FirebaseAuth
import Foundation

/// Reads the signed-in user's ID-token custom claims to answer "is this a
/// moderator?" — purely to decide whether to *show* moderator affordances;
/// the action itself is authorized server-side (`firestore.rules`
/// `isModerator()`). Mirrors Android's `BuzzModeratorStatusDataSource`.
protocol BuzzModeratorStatusDataSource {
    func isModerator(forceRefresh: Bool) async -> Bool
}

final class FirebaseBuzzModeratorStatusDataSource: BuzzModeratorStatusDataSource {
    private let firebaseAvailability: FirebaseAvailability

    init(firebaseAvailability: FirebaseAvailability) { self.firebaseAvailability = firebaseAvailability }

    func isModerator(forceRefresh: Bool = false) async -> Bool {
        guard firebaseAvailability.isConfigured, let user = Auth.auth().currentUser else { return false }
        do {
            let result = try await user.getIDTokenResult(forcingRefresh: forceRefresh)
            return result.claims["moderator"] as? Bool ?? false
        } catch {
            return false
        }
    }
}
