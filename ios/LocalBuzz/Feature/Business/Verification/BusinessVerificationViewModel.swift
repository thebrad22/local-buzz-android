import Foundation

/// Mirrors Android's `BusinessVerificationViewModel`.
@MainActor
final class BusinessVerificationViewModel: ObservableObject {
    @Published private(set) var uiState = BusinessVerificationUiState()

    private let businessId: String
    private let businessManagementRepository: BusinessManagementRepository
    private let businessRepository: BusinessRepository
    private let authRepository: AuthRepository

    init(businessId: String, dependencies: AppDependencies) {
        self.businessId = businessId
        self.businessManagementRepository = dependencies.businessManagementRepository
        self.businessRepository = dependencies.businessRepository
        self.authRepository = dependencies.authRepository
        load()
    }

    func onAction(_ action: BusinessVerificationAction) {
        switch action {
        case .retry: load()
        case .methodSelected(let method): uiState.selectedMethod = method
        case .businessEmailChanged(let v): uiState.businessEmail = v
        case .businessPhoneChanged(let v): uiState.businessPhone = v
        case .notesChanged(let v): uiState.notes = v
        case .documentSelected(let url, let mime):
            uiState.documentLocalURL = url
            uiState.documentMimeType = mime
        case .removeDocument:
            uiState.documentLocalURL = nil
            uiState.documentMimeType = nil
        case .submit: submit()
        case .transientMessageShown: uiState.transientMessage = nil
        }
    }

    private func load() {
        uiState.isLoading = true
        uiState.error = nil
        Task { [weak self] in
            guard let self else { return }
            switch await businessRepository.getBusiness(businessId: businessId) {
            case .success(let business):
                uiState.isLoading = false
                uiState.currentStatus = business.verificationStatus
            case .failure(let error):
                uiState.isLoading = false
                uiState.error = error
            }
        }
    }

    /// Per-method form checks, in Android's order. Pure.
    static func validationErrors(_ state: BusinessVerificationUiState) -> [String] {
        var errors: [String] = []
        if state.selectedMethod == .domainEmail && state.businessEmail.blankToNil == nil { errors.append("Enter your business email.") }
        if state.selectedMethod == .phone && state.businessPhone.blankToNil == nil { errors.append("Enter your business phone number.") }
        if state.selectedMethod == .document && state.documentLocalURL == nil { errors.append("Attach a proof document.") }
        if state.notes.count > BusinessVerificationRequest.maxNotesLength {
            errors.append("Notes must be \(BusinessVerificationRequest.maxNotesLength) characters or fewer.")
        }
        return errors
    }

    private func submit() {
        let state = uiState
        guard let currentUid = authRepository.currentUser()?.uid else {
            uiState.transientMessage = "Sign in to submit verification."
            return
        }
        let errors = Self.validationErrors(state)
        if !errors.isEmpty {
            uiState.fieldErrors = errors
            return
        }
        uiState.isSubmitting = true
        uiState.fieldErrors = []
        Task { [weak self] in
            guard let self else { return }
            var evidenceStoragePath: String?
            if state.selectedMethod == .document, let documentURL = state.documentLocalURL, let mimeType = state.documentMimeType {
                // Opaque staging folder name matching storage.rules' `{requestId}` wildcard — it does
                // not need to equal the eventual Firestore request id (as on Android).
                let stagingId = UUID().uuidString
                let upload = await businessManagementRepository.uploadVerificationDocument(
                    businessId: businessId, requestId: stagingId, localURL: documentURL, mimeType: mimeType
                ) { [weak self] progress in
                    Task { @MainActor in self?.uiState.documentUploadProgress = progress }
                }
                switch upload {
                case .success(let path): evidenceStoragePath = path
                case .failure:
                    uiState.isSubmitting = false
                    uiState.documentUploadProgress = nil
                    uiState.transientMessage = "Document upload failed — try again."
                    return
                }
            }
            let result = await businessManagementRepository.submitVerificationRequest(
                businessId: businessId, requesterUid: currentUid, method: state.selectedMethod,
                businessEmail: state.businessEmail.trimmedOrNil, businessPhone: state.businessPhone.trimmedOrNil,
                evidenceStoragePath: evidenceStoragePath, notes: state.notes.trimmedOrNil
            )
            switch result {
            case .success:
                uiState.isSubmitting = false
                uiState.documentUploadProgress = nil
                uiState.didSubmit = true
            case .failure:
                uiState.isSubmitting = false
                uiState.documentUploadProgress = nil
                uiState.transientMessage = "Couldn't submit — try again."
            }
        }
    }
}
