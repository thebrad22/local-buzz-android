import Foundation

/// Mirrors Android's `SpecialEditorUiState`.
struct SpecialEditorUiState {
    var isLoading: Bool = true
    var error: DomainError?
    var isEditMode: Bool = false
    var specialId: String?
    var status: SpecialStatus = .draft

    var title: String = ""
    var description: String = ""
    var imageLocalURL: URL?
    var imageRemoteUrl: String?
    var imageUploadProgress: Float?

    var originalPrice: String = ""
    var offerPrice: String = ""
    var currency: String = ""
    var couponCode: String = ""
    var terms: String = ""

    var startsAtEpochSeconds: Int64?
    var expiresAtEpochSeconds: Int64?

    var redemptionUrl: String = ""
    var redemptionInstructions: String = ""
    var inStore: Bool = true
    var online: Bool = false
    var quantityCap: String = ""

    var isSaving: Bool = false
    var fieldErrors: [String] = []
    var transientMessage: String?
    var didDelete: Bool = false
    var duplicatedSpecialId: String?
    var showPreview: Bool = false
}

/// Mirrors Android's `SpecialEditorAction`.
enum SpecialEditorAction {
    case retry
    case titleChanged(String)
    case descriptionChanged(String)
    case imageSelected(URL)
    case removeImage
    case originalPriceChanged(String)
    case offerPriceChanged(String)
    case currencyChanged(String)
    case couponCodeChanged(String)
    case termsChanged(String)
    case startsAtChanged(Int64)
    case expiresAtChanged(Int64)
    case redemptionUrlChanged(String)
    case redemptionInstructionsChanged(String)
    case inStoreChanged(Bool)
    case onlineChanged(Bool)
    case quantityCapChanged(String)
    case togglePreview
    case saveDraft
    case publish
    case unpublish
    case duplicate
    case softDelete
    case transientMessageShown
}
