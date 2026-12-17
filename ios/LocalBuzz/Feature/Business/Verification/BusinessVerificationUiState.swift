import Foundation

/// Mirrors Android's `BusinessVerificationUiState`.
struct BusinessVerificationUiState {
    var isLoading: Bool = true
    var error: DomainError?
    var currentStatus: BusinessVerificationStatus = .unverified
    var selectedMethod: BusinessVerificationRequestMethod = .manual
    var businessEmail: String = ""
    var businessPhone: String = ""
    var notes: String = ""
    var documentLocalURL: URL?
    var documentUploadProgress: Float?
    var documentMimeType: String?
    var isSubmitting: Bool = false
    var fieldErrors: [String] = []
    var transientMessage: String?
    var didSubmit: Bool = false
}

/// Mirrors Android's `BusinessVerificationAction`.
enum BusinessVerificationAction {
    case retry
    case methodSelected(BusinessVerificationRequestMethod)
    case businessEmailChanged(String)
    case businessPhoneChanged(String)
    case notesChanged(String)
    case documentSelected(URL, mimeType: String)
    case removeDocument
    case submit
    case transientMessageShown
}
