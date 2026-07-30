import FirebaseFirestore
import Foundation

/// Mirrors Android's `EntitlementMirrorRepositoryImpl`.
final class EntitlementMirrorRepositoryImpl: EntitlementMirrorRepository {
    private let firebaseAvailability: FirebaseAvailability
    private let firestore: () -> Firestore

    init(firebaseAvailability: FirebaseAvailability, firestore: @escaping () -> Firestore = { Firestore.firestore() }) {
        self.firebaseAvailability = firebaseAvailability
        self.firestore = firestore
    }

    func getEntitlement(uid: String) async -> DomainResult<Entitlement> {
        await firestoreCall(firebaseAvailability) {
            let snapshot = try await self.firestore().document(FirestorePaths.entitlementDoc(uid)).getDocument()
            return try snapshot.data(as: EntitlementDto.self).toDomain()
        }
    }
}
