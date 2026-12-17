import Foundation

enum DeletionStep { case explanation, subscription, businessDisposition, reauthentication, finalConfirmation }

struct AccountDeletionUiState {
    static let confirmationPhrase = "DELETE"

    var currentStep: DeletionStep = .explanation
    var isLoadingBusinesses = true
    var ownedBusinesses: [Business] = []
    var dispositionChoices: [String: BusinessDispositionChoice] = [:]
    var transferTargets: [String: String] = [:]
    var acknowledgedSubscriptionWarning = false
    var signInMethod: SignInMethod = .unknown
    var reauthPassword = ""
    var isReauthenticating = false
    var reauthCompleted = false
    var reauthError: String?
    var finalConfirmationText = ""
    var isSubmitting = false
    var submitError: String?
    var submitSucceeded = false

    var canContinueFromBusinessDisposition: Bool {
        ownedBusinesses.allSatisfy { dispositionChoices[$0.id] != nil }
            && dispositionChoices.filter { $0.value == .transfer }.keys.allSatisfy {
                !(transferTargets[$0] ?? "").trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            }
    }

    /// Case-sensitive exact match, as on Android.
    var canConfirmFinalDeletion: Bool {
        !isSubmitting && finalConfirmationText.trimmingCharacters(in: .whitespacesAndNewlines) == Self.confirmationPhrase
    }

    var stepBefore: DeletionStep {
        switch currentStep {
        case .explanation, .subscription: return .explanation
        case .businessDisposition: return .subscription
        case .reauthentication: return ownedBusinesses.isEmpty ? .subscription : .businessDisposition
        case .finalConfirmation: return .reauthentication
        }
    }

    var stepAfterSubscription: DeletionStep { ownedBusinesses.isEmpty ? .reauthentication : .businessDisposition }
}

extension SignInMethod {
    /// Android takes `signInMethods.firstOrNull()`; a Swift `Set` is
    /// unordered, so pick deterministically (federated before email).
    static func primary(of methods: Set<SignInMethod>) -> SignInMethod {
        for candidate in [SignInMethod.google, .apple, .email] where methods.contains(candidate) { return candidate }
        return .unknown
    }
}

/// Mirrors Android's `AccountDeletionViewModel`. Adds Apple re-auth (iOS-only).
@MainActor
final class AccountDeletionViewModel: ObservableObject {
    @Published private(set) var uiState = AccountDeletionUiState()

    private let authRepository: AuthRepository
    private let deletionRepository: AccountDeletionRepository
    private let uid: String?

    init(dependencies: AppDependencies) {
        authRepository = dependencies.authRepository
        deletionRepository = dependencies.accountDeletionRepository
        let user = dependencies.authRepository.currentUser()
        uid = user?.uid
        uiState.signInMethod = SignInMethod.primary(of: user?.signInMethods ?? [])
    }

    func start() {
        guard uiState.isLoadingBusinesses, let uid else {
            uiState.isLoadingBusinesses = false
            return
        }
        Task { [weak self] in
            guard let self else { return }
            switch await self.deletionRepository.getOwnedBusinesses(uid: uid) {
            case let .success(businesses):
                self.uiState.isLoadingBusinesses = false
                self.uiState.ownedBusinesses = businesses
            case .failure:
                self.uiState.isLoadingBusinesses = false
                self.uiState.submitError = "Couldn't check your businesses."
            }
        }
    }

    func continueFromExplanation() { uiState.currentStep = .subscription }
    func setSubscriptionAcknowledged(_ v: Bool) { uiState.acknowledgedSubscriptionWarning = v }

    func continueFromSubscription() {
        guard uiState.acknowledgedSubscriptionWarning else { return }
        uiState.currentStep = uiState.stepAfterSubscription
    }

    func setDisposition(_ businessId: String, _ choice: BusinessDispositionChoice) {
        uiState.dispositionChoices[businessId] = choice
    }
    func setTransferTarget(_ businessId: String, _ uid: String) { uiState.transferTargets[businessId] = uid }

    func continueFromBusinessDisposition() {
        guard uiState.canContinueFromBusinessDisposition else { return }
        uiState.currentStep = .reauthentication
    }

    func setReauthPassword(_ v: String) { uiState.reauthPassword = v }

    func reauthenticateWithEmail() {
        guard let email = authRepository.currentUser()?.email, !uiState.reauthPassword.isEmpty else { return }
        let password = uiState.reauthPassword
        beginReauth()
        Task { [weak self] in
            guard let self else { return }
            let result = await self.authRepository.reauthenticateWithEmail(email: email, password: password)
            self.finishReauth(result, error: "That password wasn't correct.")
        }
    }

    func reauthenticateWithGoogle(idToken: String) {
        beginReauth()
        Task { [weak self] in
            guard let self else { return }
            let result = await self.authRepository.reauthenticateWithGoogle(idToken: idToken)
            self.finishReauth(result, error: "Couldn't verify your Google account.")
        }
    }

    func reauthenticateWithApple(identityToken: String, nonce: String) {
        beginReauth()
        Task { [weak self] in
            guard let self else { return }
            let result = await self.authRepository.reauthenticateWithApple(identityToken: identityToken, nonce: nonce)
            self.finishReauth(result, error: "Couldn't verify your Apple account.")
        }
    }

    func reauthCancelled() { uiState.isReauthenticating = false }

    func reauthFailed() {
        uiState.isReauthenticating = false
        uiState.reauthError = "Couldn't verify your account. Try again."
    }

    private func beginReauth() {
        uiState.isReauthenticating = true
        uiState.reauthError = nil
    }

    private func finishReauth(_ result: DomainResult<Void>, error: String) {
        uiState.isReauthenticating = false
        switch result {
        case .success: uiState.reauthCompleted = true
        case .failure: uiState.reauthError = error
        }
    }

    func continueFromReauthentication() {
        guard uiState.reauthCompleted else { return }
        uiState.currentStep = .finalConfirmation
    }

    func setFinalConfirmationText(_ v: String) { uiState.finalConfirmationText = v }
    func backStep() { uiState.currentStep = uiState.stepBefore }

    func confirmDeletion() {
        guard let uid, uiState.canConfirmFinalDeletion, uiState.reauthCompleted else { return }
        let s = uiState
        let dispositions: [BusinessDisposition] = s.ownedBusinesses.compactMap { business in
            guard let choice = s.dispositionChoices[business.id] else { return nil }
            return BusinessDisposition(businessId: business.id, choice: choice, transferToUid: s.transferTargets[business.id])
        }
        uiState.isSubmitting = true
        Task { [weak self] in
            guard let self else { return }
            let result = await InitiateAccountDeletion(repository: self.deletionRepository)(
                uid: uid,
                ownedBusinesses: s.ownedBusinesses,
                businessDispositions: dispositions,
                acknowledgedSubscriptionWarning: s.acknowledgedSubscriptionWarning
            )
            switch result {
            case .success:
                self.uiState.isSubmitting = false
                self.uiState.submitSucceeded = true
            case .failure:
                self.uiState.isSubmitting = false
                self.uiState.submitError = "Couldn't submit your deletion request — try again."
            }
        }
    }
}
