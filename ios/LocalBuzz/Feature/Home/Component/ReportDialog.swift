import SwiftUI

/// The minimal report flow (`APP_SPEC.md` §"Reporting behavior"): reason
/// selection, optional details, submit, confirmation — a plain sheet rather
/// than a full moderation UI, which arrives later. Mirrors Android's
/// `feature.home.component.ReportDialog`.
struct ReportDialog: View {
    let state: ReportSheetUiState
    let onAction: (HomeUiAction) -> Void
    let onDismiss: () -> Void

    var body: some View {
        if state.didSubmit {
            VStack(spacing: LocalBuzzDimens.space16) {
                Text("Report submitted").font(LocalBuzzTextStyles.titleMedium)
                Text("Thanks for letting us know — our team will review this.")
                    .font(LocalBuzzTextStyles.bodyMedium)
                    .multilineTextAlignment(.center)
                PrimaryButton(text: "Done", onClick: onDismiss, fullWidth: false)
            }
            .padding(LocalBuzzDimens.space24)
        } else {
            VStack(alignment: .leading, spacing: LocalBuzzDimens.space12) {
                Text("Report this content").font(LocalBuzzTextStyles.titleMedium)

                ScrollView {
                    VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
                        ForEach(ReportReasons.all, id: \.self) { reason in
                            Button {
                                onAction(.reportReasonSelected(reason))
                            } label: {
                                HStack {
                                    Image(systemName: state.selectedReason == reason ? "largecircle.fill.circle" : "circle")
                                    Text(reason)
                                }
                            }
                            .buttonStyle(.plain)
                            .foregroundStyle(LocalBuzzColors.onSurface)
                        }

                        LocalBuzzTextField(
                            value: Binding(get: { state.details }, set: { onAction(.reportDetailsChanged($0)) }),
                            label: "Additional details (optional)"
                        )

                        if let errorMessage = state.errorMessage {
                            Text(errorMessage).font(LocalBuzzTextStyles.bodySmall).foregroundStyle(LocalBuzzColors.error)
                        }
                    }
                }

                HStack {
                    SecondaryButton(text: "Cancel", onClick: onDismiss)
                    PrimaryButton(
                        text: state.isSubmitting ? "Submitting…" : "Submit",
                        onClick: { onAction(.submitReport) },
                        enabled: !state.isSubmitting,
                        isLoading: state.isSubmitting
                    )
                }
            }
            .padding(LocalBuzzDimens.space16)
        }
    }
}
