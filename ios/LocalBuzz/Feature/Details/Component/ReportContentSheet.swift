import SwiftUI

/// Reusable report vocabulary (`APP_SPEC.md`) — a superset of Home's own
/// `ReportReasons` that adds "Business closed", relevant once Business detail
/// can be reported too. Mirrors Android's `DetailReportReasons`.
enum DetailReportReasons {
    static let incorrectInformation = "Incorrect information"
    static let cancelledOrExpired = "Cancelled or expired"
    static let duplicate = "Duplicate"
    static let misleading = "Misleading"
    static let spam = "Spam"
    static let inappropriateContent = "Inappropriate content"
    static let businessClosed = "Business closed"
    static let other = "Other"

    static let all: [String] = [
        incorrectInformation, cancelledOrExpired, duplicate, misleading,
        spam, inappropriateContent, businessClosed, other
    ]
}

/// State for the shared `ReportContentSheet` — each detail ViewModel owns one
/// of these as an optional field, mirroring Android's `ReportSheetState`.
struct ReportSheetState {
    let entityType: ReportEntityType
    let entityId: String
    var selectedReason: String?
    var details: String = ""
    var isSubmitting: Bool = false
    var didSubmit: Bool = false
    var errorMessage: String?
    var cooldownActive: Bool = false

    var canSubmit: Bool { selectedReason != nil && !isSubmitting && !didSubmit && !cooldownActive }
}

/// Rendered inside a `.sheet` by each detail screen. Requires authentication
/// and never exposes other users' prior reports (`APP_SPEC.md`) — both
/// enforced by the caller/`ReportRepository`, not this purely-presentational
/// view. Mirrors Android's `ReportContentSheet`.
struct ReportContentSheet: View {
    let state: ReportSheetState
    let onReasonSelected: (String) -> Void
    let onDetailsChanged: (String) -> Void
    let onSubmit: () -> Void
    var reasons: [String] = DetailReportReasons.all

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: LocalBuzzDimens.space12) {
                if state.didSubmit {
                    Text("Report submitted").font(LocalBuzzTextStyles.titleMedium)
                    Text("Thanks — our team reviews every report.")
                        .font(LocalBuzzTextStyles.bodyMedium)
                        .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                } else {
                    formBody
                }
            }
            .padding(LocalBuzzDimens.space16)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    @ViewBuilder
    private var formBody: some View {
        Text("Report this \(Self.entityLabel(state.entityType))").font(LocalBuzzTextStyles.titleMedium)
        Text("Reports are reviewed by our team. This report isn't shared with anyone else.")
            .font(LocalBuzzTextStyles.bodySmall)
            .foregroundStyle(LocalBuzzColors.onSurfaceVariant)

        ForEach(reasons, id: \.self) { reason in
            Button {
                onReasonSelected(reason)
            } label: {
                HStack(spacing: LocalBuzzDimens.space8) {
                    Image(systemName: state.selectedReason == reason ? "largecircle.fill.circle" : "circle")
                        .foregroundStyle(LocalBuzzColors.primary)
                    Text(reason).font(LocalBuzzTextStyles.bodyMedium)
                    Spacer(minLength: 0)
                }
                .frame(minHeight: LocalBuzzDimens.minTouchTarget)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .foregroundStyle(LocalBuzzColors.onSurface)
            .accessibilityAddTraits(state.selectedReason == reason ? .isSelected : [])
        }

        LocalBuzzTextField(
            value: Binding(
                get: { state.details },
                set: { if $0.count <= Report.maxDetailsLength { onDetailsChanged($0) } }
            ),
            label: "Additional details (optional)",
            supportingText: "\(state.details.count)/\(Report.maxDetailsLength)"
        )

        if state.cooldownActive {
            Text("You've submitted a report recently — please wait a moment before submitting another.")
                .font(LocalBuzzTextStyles.bodySmall)
                .foregroundStyle(LocalBuzzColors.error)
        }
        if let errorMessage = state.errorMessage {
            Text(errorMessage)
                .font(LocalBuzzTextStyles.bodySmall)
                .foregroundStyle(LocalBuzzColors.error)
        }
        PrimaryButton(text: "Submit report", onClick: onSubmit, enabled: state.canSubmit, isLoading: state.isSubmitting)
    }

    /// Matches Android's `state.entityType.value` ("event"/"special"/"business"
    /// ...), with the wire `buzz_message` shown as plain words.
    static func entityLabel(_ type: ReportEntityType) -> String {
        type.rawValue.replacingOccurrences(of: "_", with: " ")
    }
}
