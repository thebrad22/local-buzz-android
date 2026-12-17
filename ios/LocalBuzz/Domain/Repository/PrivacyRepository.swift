import Foundation

enum FeedbackCategory: String, CaseIterable {
    case bugReport = "bug_report"
    case featureRequest = "feature_request"
    case accountIssue = "account_issue"
    case contentConcern = "content_concern"
    case other

    var displayLabel: String {
        switch self {
        case .bugReport: return "Bug report"
        case .featureRequest: return "Feature request"
        case .accountIssue: return "Account issue"
        case .contentConcern: return "Content concern"
        case .other: return "Other"
        }
    }
}

/// Owner-write-only `feedback/{id}`. Mirrors Android's `PrivacyRepository`.
/// Diagnostics (app version/build only) are attached only with consent.
protocol PrivacyRepository {
    func submitFeedback(
        uid: String,
        category: FeedbackCategory,
        subject: String,
        details: String,
        includeDiagnosticConsent: Bool,
        appVersion: String,
        buildNumber: String
    ) async -> DomainResult<Void>
}
