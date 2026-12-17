import Foundation

/// Mirrors Android's `RegisterBusinessUiState`.
struct RegisterBusinessUiState {
    var isLoadingDraft: Bool = true
    var step: Int = 0
    var businessId: String?

    // Step 1 — identity
    var name: String = ""
    var category: BusinessCategory?
    var description: String = ""

    // Step 2 — contact
    var email: String = ""
    var phone: String = ""
    var websiteUrl: String = ""
    var socialLinks = SocialLinks()

    // Step 3 — location
    var addressLine1: String = ""
    var addressLine2: String = ""
    var city: String = ""
    var state: String = ""
    var postalCode: String = ""
    var country: String = ""
    var geo: GeoLocation?
    var geohash: String?
    var timezone: String?

    // Step 4 — hours
    var weeklyHours: [String: DayHours] = BusinessHoursValidation.emptyWeek()

    // Step 5 — images
    var logoLocalURL: URL?
    var logoRemoteUrl: String?
    var logoUploadProgress: Float?
    var logoUploadError: Bool = false
    var coverLocalURL: URL?
    var coverRemoteUrl: String?
    var coverUploadProgress: Float?
    var coverUploadError: Bool = false

    // shared
    var isSavingStep: Bool = false
    var stepErrors: [String] = []
    var transientMessage: String?
    var didSubmit: Bool = false

    var stepCount: Int { Self.stepCount }

    static let stepIdentity = 0
    static let stepContact = 1
    static let stepLocation = 2
    static let stepHours = 3
    static let stepImages = 4
    static let stepReview = 5
    static let stepCount = 6
}

/// Mirrors Android's `RegisterBusinessAction`.
enum RegisterBusinessAction {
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
    case retryLogoUpload
    case coverSelected(URL)
    case removeCover
    case retryCoverUpload

    case nextStep
    case previousStep
    case editStep(Int)
    case saveDraftAndExit
    case submit
    case transientMessageShown
}
