import Foundation

struct FeedbackUiState {
    var category: FeedbackCategory = .other
    var subject = ""
    var details = ""
    var includeDiagnosticConsent = false
    var isSubmitting = false
    var errorMessage: String?
    var submitSucceeded = false

    var canSubmit: Bool {
        !isSubmitting
            && !subject.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            && !details.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }
}

/// Mirrors Android's `FeedbackViewModel`.
@MainActor
final class FeedbackViewModel: ObservableObject {
    static let maxSubject = 200
    static let maxDetails = 2000

    @Published private(set) var uiState = FeedbackUiState()
    private let authRepository: AuthRepository
    private let privacyRepository: PrivacyRepository

    init(dependencies: AppDependencies) {
        authRepository = dependencies.authRepository
        privacyRepository = dependencies.privacyRepository
    }

    func selectCategory(_ c: FeedbackCategory) { uiState.category = c }
    func setSubject(_ v: String) { uiState.subject = String(v.prefix(Self.maxSubject)) }
    func setDetails(_ v: String) { uiState.details = String(v.prefix(Self.maxDetails)) }
    func setConsent(_ v: Bool) { uiState.includeDiagnosticConsent = v }
    func errorShown() { uiState.errorMessage = nil }

    func submit() {
        guard let uid = authRepository.currentUser()?.uid, uiState.canSubmit else { return }
        uiState.isSubmitting = true
        let s = uiState
        Task { [weak self] in
            guard let self else { return }
            let result = await self.privacyRepository.submitFeedback(
                uid: uid,
                category: s.category,
                subject: s.subject.trimmingCharacters(in: .whitespacesAndNewlines),
                details: s.details.trimmingCharacters(in: .whitespacesAndNewlines),
                includeDiagnosticConsent: s.includeDiagnosticConsent,
                appVersion: AppVersionInfo.versionName,
                buildNumber: AppVersionInfo.buildNumber
            )
            switch result {
            case .success:
                self.uiState.isSubmitting = false
                self.uiState.submitSucceeded = true
            case .failure:
                self.uiState.isSubmitting = false
                self.uiState.errorMessage = "Couldn't send feedback — try again."
            }
        }
    }
}
