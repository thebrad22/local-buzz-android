import FirebaseFirestore
import Foundation

/// Mirrors Android's `ReportRepositoryImpl`.
final class ReportRepositoryImpl: ReportRepository {
    private let firebaseAvailability: FirebaseAvailability
    private let firestore: () -> Firestore

    init(firebaseAvailability: FirebaseAvailability, firestore: @escaping () -> Firestore = { Firestore.firestore() }) {
        self.firebaseAvailability = firebaseAvailability
        self.firestore = firestore
    }

    func createReport(
        reporterUid: String,
        entityType: ReportEntityType,
        entityId: String,
        reason: String,
        details: String?
    ) async -> DomainResult<String> {
        await firestoreCall(firebaseAvailability) {
            let ref = self.firestore().collection(FirestorePaths.reports).document()
            try await ref.setData(reportCreateMap(
                reporterUid: reporterUid, entityType: entityType, entityId: entityId, reason: reason, details: details
            ))
            return ref.documentID
        }
    }

    func getMyReport(reportId: String) async -> DomainResult<Report> {
        let result = await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.reportDoc(reportId)).getDocument().data(as: ReportDto.self)
        }
        switch result {
        case .success(let dto):
            guard let report = dto.toDomain() else { return .failure(.notFound) }
            return .success(report)
        case .failure(let error):
            return .failure(error)
        }
    }
}
