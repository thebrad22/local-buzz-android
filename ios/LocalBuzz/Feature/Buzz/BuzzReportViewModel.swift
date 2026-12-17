import Foundation

/// Buzz's own report screen (BUZZ.md §6) — reuses `ReportContentSheet` and
/// `ReportRepository` with Buzz's own reason list; 1-minute in-memory
/// duplicate-submission cooldown. Mirrors Android's `BuzzReportViewModel`.
@MainActor
final class BuzzReportViewModel: ObservableObject {
    static let reportCooldown: TimeInterval = 60

    @Published private(set) var uiState: ReportSheetState

    private let messageId: String
    private let reportRepository: ReportRepository
    private let authRepository: AuthRepository
    private let now: () -> Date
    private var lastReportSubmittedAt: Date?

    init(messageId: String, dependencies: AppDependencies, now: @escaping () -> Date = { Date() }) {
        self.messageId = messageId
        reportRepository = dependencies.reportRepository
        authRepository = dependencies.authRepository
        self.now = now
        uiState = ReportSheetState(entityType: .buzzMessage, entityId: messageId)
    }

    func onReasonSelected(_ reason: String) {
        uiState.selectedReason = reason
        uiState.errorMessage = nil
    }

    func onDetailsChanged(_ value: String) { uiState.details = value }

    func onSubmit() {
        if isOnCooldown() {
            uiState.cooldownActive = true
            return
        }
        let current = uiState
        guard current.canSubmit, let reason = current.selectedReason else { return }
        guard let uid = authRepository.currentUser()?.uid else {
            uiState.errorMessage = "Sign in to submit a report."
            return
        }
        uiState.isSubmitting = true
        uiState.errorMessage = nil
        let trimmed = current.details.trimmingCharacters(in: .whitespacesAndNewlines)
        Task { [weak self] in
            guard let self else { return }
            let result = await self.reportRepository.createReport(
                reporterUid: uid, entityType: .buzzMessage, entityId: self.messageId,
                reason: reason, details: trimmed.isEmpty ? nil : trimmed
            )
            switch result {
            case .success:
                self.lastReportSubmittedAt = self.now()
                self.uiState.isSubmitting = false
                self.uiState.didSubmit = true
            case .failure:
                self.uiState.isSubmitting = false
                self.uiState.errorMessage = "Couldn't submit your report. Try again."
            }
        }
    }

    private func isOnCooldown() -> Bool {
        guard let last = lastReportSubmittedAt else { return false }
        return now().timeIntervalSince(last) < Self.reportCooldown
    }
}
