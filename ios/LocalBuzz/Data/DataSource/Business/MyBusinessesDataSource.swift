import FirebaseFirestore
import Foundation

/// "My Businesses" query — every business a `uid` owns or manages. There is
/// no single Firestore query for "ownerUid == uid OR managerUids contains
/// uid" (Firestore doesn't support cross-field `OR`), so this runs both
/// queries and merges by document ID. Mirrors Android's `MyBusinessesDataSource`.
protocol MyBusinessesDataSource {
    func getBusinessesFor(uid: String) async -> DomainResult<[Business]>
}

final class DefaultMyBusinessesDataSource: MyBusinessesDataSource {
    private let firebaseAvailability: FirebaseAvailability
    private let firestore: () -> Firestore

    init(firebaseAvailability: FirebaseAvailability, firestore: @escaping () -> Firestore = { Firestore.firestore() }) {
        self.firebaseAvailability = firebaseAvailability
        self.firestore = firestore
    }

    func getBusinessesFor(uid: String) async -> DomainResult<[Business]> {
        await firestoreCall(firebaseAvailability) {
            let firestore = self.firestore()
            async let ownedSnapshot = firestore.collection(FirestorePaths.businesses)
                .whereField("ownerUid", isEqualTo: uid)
                .getDocuments()
            async let managedSnapshot = firestore.collection(FirestorePaths.businesses)
                .whereField("managerUids", arrayContains: uid)
                .getDocuments()

            let ownedDocuments = try await ownedSnapshot.documents
            let managedDocuments = try await managedSnapshot.documents

            var merged: [String: Business] = [:]
            var order: [String] = []
            for document in ownedDocuments + managedDocuments {
                guard let business = try? document.data(as: BusinessDto.self).toDomain() else { continue }
                if merged[business.id] == nil { order.append(business.id) }
                merged[business.id] = business
            }
            return order.compactMap { merged[$0] }.sorted {
                ($0.updatedAt ?? .distantPast) > ($1.updatedAt ?? .distantPast)
            }
        }
    }
}
