import FirebaseFirestore
import Foundation

/// Mirrors Android's `AppConfigRepositoryImpl`.
final class AppConfigRepositoryImpl: AppConfigRepository {
    private let firebaseAvailability: FirebaseAvailability
    private let firestore: () -> Firestore

    init(firebaseAvailability: FirebaseAvailability, firestore: @escaping () -> Firestore = { Firestore.firestore() }) {
        self.firebaseAvailability = firebaseAvailability
        self.firestore = firestore
    }

    func getAppConfig(documentId: String) async -> DomainResult<AppConfig> {
        await firestoreCall(firebaseAvailability) {
            let snapshot = try await self.firestore().document(FirestorePaths.appConfigDoc(documentId)).getDocument()
            return appConfigFromRawData(id: documentId, data: snapshot.data() ?? [:])
        }
    }
}
