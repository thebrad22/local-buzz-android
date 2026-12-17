import Foundation

/// Mirrors Android's `EditBusinessUiState`.
struct EditBusinessUiState {
    var isLoading: Bool = true
    var error: DomainError?
    var name: String = ""
    var category: BusinessCategory?
    var description: String = ""
    var email: String = ""
    var phone: String = ""
    var websiteUrl: String = ""
    var socialLinks = SocialLinks()
    var addressLine1: String = ""
    var addressLine2: String = ""
    var city: String = ""
    var state: String = ""
    var postalCode: String = ""
    var country: String = ""
    var geo: GeoLocation?
    var timezone: String?
    var weeklyHours: [String: DayHours] = BusinessHoursValidation.emptyWeek()
    var logoUrl: String?
    var coverImageUrl: String?
    var logoUploadProgress: Float?
    var coverUploadProgress: Float?
    var isSaving: Bool = false
    var fieldErrors: [String] = []
    var transientMessage: String?
    var didSave: Bool = false
}

/// Mirrors Android's `EditBusinessAction`.
enum EditBusinessAction {
    case retry
    case nameChanged(String)
    case categorySelected(BusinessCategory)
    case descriptionChanged(String)
    case emailChanged(String)
    case phoneChanged(String)
    case websiteChanged(String)
    case socialLinkChanged(SocialPlatform, String)
    case addressLine1Changed(String)
    case addressLine2Changed(String)
    case cityChanged(String)
    case stateChanged(String)
    case postalCodeChanged(String)
    case countryChanged(String)
    case toggleDayClosed(String)
    case addInterval(String)
    case updateInterval(day: String, index: Int, opensAt: String, closesAt: String)
    case removeInterval(day: String, index: Int)
    case copyToOtherDays(sourceDay: String, targetDays: [String])
    case logoSelected(URL)
    case removeLogo
    case coverSelected(URL)
    case removeCover
    case save
    case transientMessageShown
}
