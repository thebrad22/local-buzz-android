import Foundation

/// Backs the standalone `report/{entityType}/{entityId}` route
/// (`APP_SPEC.md`: reusable report flow) — used when reporting is reached
/// without an already-loaded detail screen. Mirrors Android's
/// `ReportViewModel`.
@MainActor
final class ReportViewModel: ObservableObject {
    @Published private(set) var uiState: ReportSheetState

    private let entityType: ReportEntityType
    private let entityId: String
    private let uid: String?
    private let reportRepository: ReportRepository
    private let engagementRepository: EngagementRepository

    init(entityTypeValue: String, entityId: String, dependencies: AppDependencies) {
        let type = ReportEntityType.fromValue(entityTypeValue)
        self.entityType = type
        self.entityId = entityId
        self.uid = dependencies.authRepository.currentUser()?.uid
        self.reportRepository = dependencies.reportRepository
        self.engagementRepository = dependencies.engagementRepository
        self.uiState = ReportSheetState(entityType: type, entityId: entityId)
    }

    func onReasonSelected(_ reason: String) {
        uiState.selectedReason = reason
        uiState.errorMessage = nil
    }

    func onDetailsChanged(_ value: String) {
        uiState.details = value
    }

    func onSubmit() {
        guard uiState.canSubmit else { return }
        uiState.isSubmitting = true
        uiState.errorMessage = nil
        let submitted = uiState
        Task { [weak self] in
            guard let self else { return }
            let outcome = await DetailSupport.submitReport(sheet: submitted, uid: self.uid, reportRepository: self.reportRepository)
            self.uiState = outcome.sheet
            if outcome.didSucceed, let savedType = Self.savedItemEntityType(self.entityType) {
                _ = await self.engagementRepository.recordEngagement(
                    entityType: savedType, entityId: self.entityId, actionType: .reportSubmitted
                )
            }
        }
    }

    /// Only event/special/business reports map to a protected engagement
    /// counter; buzz-message/user reports have none.
    static func savedItemEntityType(_ type: ReportEntityType) -> SavedItemEntityType? {
        switch type {
        case .event: return .event
        case .special: return .special
        case .business: return .business
        case .buzzMessage, .user, .unknown: return nil
        }
    }
}
