import SwiftUI

/// Mirrors Android's `AccountDeletionScreen` (five steps, verbatim copy).
struct AccountDeletionScreen: View {
    @ObservedObject var viewModel: AccountDeletionViewModel
    let onNavigateBack: () -> Void
    let onDeletionRequested: () -> Void

    var body: some View {
        let state = viewModel.uiState
        Group {
            if state.isLoadingBusinesses {
                LoadingScreen()
            } else {
                ScrollView {
                    VStack(alignment: .leading, spacing: 0) {
                        switch state.currentStep {
                        case .explanation: explanation
                        case .subscription: subscription(state)
                        case .businessDisposition: businessDisposition(state)
                        case .reauthentication: reauthentication(state)
                        case .finalConfirmation: finalConfirmation(state)
                        }
                        if let error = state.submitError {
                            Text(error).foregroundStyle(LocalBuzzColors.error).padding(.top, LocalBuzzDimens.space8)
                        }
                    }
                    .padding(LocalBuzzDimens.space16)
                }
            }
        }
        .navigationTitle("Delete account")
        .navigationBarTitleDisplayMode(.inline)
        .navigationBarBackButtonHidden(true)
        .toolbar {
            ToolbarItem(placement: .navigationBarLeading) {
                Button {
                    if state.currentStep == .explanation { onNavigateBack() } else { viewModel.backStep() }
                } label: {
                    Image(systemName: "chevron.left")
                }
            }
        }
        .onAppear { viewModel.start() }
        .onChange(of: state.submitSucceeded) { done in
            if done { onDeletionRequested() }
        }
    }

    private func heading(_ text: String) -> some View {
        Text(text).font(BusinessTextStyles.headlineSmall).padding(.bottom, LocalBuzzDimens.space16)
    }

    private func bodyText(_ text: String) -> some View {
        Text(text).font(LocalBuzzTextStyles.bodyMedium)
    }

    private var explanation: some View {
        VStack(alignment: .leading, spacing: 0) {
            heading("This is permanent")
            bodyText("Deleting your account permanently removes your profile, saved items, trips, and Buzz activity. An active subscription may need to be cancelled separately. Businesses you own may need to be transferred or deactivated. Public content you posted may be anonymized rather than fully deleted. Some minimized records may be retained where required for legal or security purposes.")
            PrimaryButton(text: "Continue", onClick: viewModel.continueFromExplanation)
                .padding(.top, LocalBuzzDimens.space24)
        }
    }

    private func subscription(_ state: AccountDeletionUiState) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            heading("Subscription")
            bodyText("Deleting your LocalBuzz account does not automatically cancel a subscription purchased through Google Play, the App Store, or a web billing provider. Manage or cancel it separately from Account > Subscription before or after deleting your account.")
            LabeledCheckbox(
                isOn: state.acknowledgedSubscriptionWarning,
                label: "I understand I may need to cancel my subscription separately.",
                onToggle: { viewModel.setSubscriptionAcknowledged(!state.acknowledgedSubscriptionWarning) }
            )
            .padding(.top, LocalBuzzDimens.space16)
            PrimaryButton(text: "Continue", onClick: viewModel.continueFromSubscription, enabled: state.acknowledgedSubscriptionWarning)
                .padding(.top, LocalBuzzDimens.space24)
        }
    }

    private func businessDisposition(_ state: AccountDeletionUiState) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            heading("Your businesses")
            bodyText("Choose what happens to each business you own. This also affects its events and specials.")
            ForEach(state.ownedBusinesses) { business in dispositionRow(business, state) }
            PrimaryButton(text: "Continue", onClick: viewModel.continueFromBusinessDisposition, enabled: state.canContinueFromBusinessDisposition)
                .padding(.top, LocalBuzzDimens.space24)
        }
    }

    private func dispositionRow(_ business: Business, _ state: AccountDeletionUiState) -> some View {
        let selected = state.dispositionChoices[business.id]
        let options: [(String, BusinessDispositionChoice)] = [
            ("Transfer", .transfer), ("Deactivate", .deactivate), ("Ask support", .requestSupportReview)
        ]
        return VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
            Text(business.name).font(LocalBuzzTextStyles.titleMedium).padding(.top, LocalBuzzDimens.space16)
            HStack {
                ForEach(options, id: \.1) { label, choice in
                    let isSelected = selected == choice
                    Button { viewModel.setDisposition(business.id, choice) } label: {
                        Text(label)
                            .font(LocalBuzzTextStyles.labelLarge)
                            .foregroundStyle(isSelected ? LocalBuzzColors.onPrimary : LocalBuzzColors.onSurface)
                            .padding(.horizontal, LocalBuzzDimens.space12)
                            .frame(minHeight: 32)
                            .background(Capsule().fill(isSelected ? LocalBuzzColors.primary : Color.clear))
                            .overlay(Capsule().stroke(LocalBuzzColors.outline))
                    }
                    .buttonStyle(.plain)
                }
            }
            if selected == .transfer {
                LocalBuzzTextField(
                    value: Binding(
                        get: { state.transferTargets[business.id] ?? "" },
                        set: { viewModel.setTransferTarget(business.id, $0) }
                    ),
                    label: "Recipient's account ID",
                    supportingText: "The recipient must already have a LocalBuzz account."
                )
            }
        }
    }

    private func reauthentication(_ state: AccountDeletionUiState) -> some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space16) {
            heading("Verify it's you")
            bodyText("For your security, sign in again before we process a permanent deletion request.")
            if state.reauthCompleted {
                Text("Verified.").font(LocalBuzzTextStyles.bodyMedium).foregroundStyle(LocalBuzzColors.primary)
            } else {
                switch state.signInMethod {
                case .email:
                    LocalBuzzTextField(
                        value: Binding(get: { state.reauthPassword }, set: viewModel.setReauthPassword),
                        label: "Password",
                        errorText: state.reauthError,
                        isPassword: true
                    )
                    PrimaryButton(
                        text: "Verify",
                        onClick: viewModel.reauthenticateWithEmail,
                        enabled: !state.reauthPassword.isEmpty,
                        isLoading: state.isReauthenticating
                    )
                case .google:
                    GoogleSignInButton(
                        onStarted: {},
                        onSucceeded: viewModel.reauthenticateWithGoogle,
                        onCancelled: viewModel.reauthCancelled,
                        onUnavailable: viewModel.reauthFailed,
                        onFailed: { _ in viewModel.reauthFailed() },
                        enabled: !state.isReauthenticating
                    )
                    reauthError(state)
                case .apple:
                    AppleSignInButton(
                        onStarted: {},
                        onSucceeded: { token, nonce, _ in viewModel.reauthenticateWithApple(identityToken: token, nonce: nonce) },
                        onCancelled: viewModel.reauthCancelled,
                        onFailed: { _ in viewModel.reauthFailed() },
                        enabled: !state.isReauthenticating
                    )
                    reauthError(state)
                case .unknown:
                    Text("We couldn't determine your sign-in method. Sign out and back in, then try again.")
                        .foregroundStyle(LocalBuzzColors.error)
                }
            }
            PrimaryButton(text: "Continue", onClick: viewModel.continueFromReauthentication, enabled: state.reauthCompleted)
                .padding(.top, LocalBuzzDimens.space8)
        }
    }

    @ViewBuilder
    private func reauthError(_ state: AccountDeletionUiState) -> some View {
        if let error = state.reauthError {
            Text(error).foregroundStyle(LocalBuzzColors.error)
        }
    }

    private func finalConfirmation(_ state: AccountDeletionUiState) -> some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space16) {
            heading("Final confirmation")
            bodyText("Type \(AccountDeletionUiState.confirmationPhrase) to permanently delete your account. This cannot be undone.")
            LocalBuzzTextField(
                value: Binding(get: { state.finalConfirmationText }, set: viewModel.setFinalConfirmationText),
                label: "Type \(AccountDeletionUiState.confirmationPhrase)"
            )
            SecondaryButton(
                text: state.isSubmitting ? "Deleting…" : "Delete my account",
                onClick: viewModel.confirmDeletion,
                enabled: state.canConfirmFinalDeletion && !state.isSubmitting
            )
            .padding(.top, LocalBuzzDimens.space8)
        }
    }
}
