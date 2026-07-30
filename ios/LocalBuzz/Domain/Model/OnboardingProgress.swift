import Foundation

/// Optional-details gender selection (`APP_SPEC.md`) — `.custom` pairs with a
/// free-text value stored separately (`OnboardingProgress.customGenderText`),
/// length-capped at `OnboardingProgress.maxCustomGenderLength`. Mirrors
/// Android's `GenderOption`.
enum GenderOption: String {
    case woman
    case man
    case nonBinary = "non_binary"
    case preferNotToSay = "prefer_not_to_say"
    case custom

    var displayName: String {
        switch self {
        case .woman: return "Woman"
        case .man: return "Man"
        case .nonBinary: return "Non-binary"
        case .preferNotToSay: return "Prefer not to say"
        case .custom: return "Custom"
        }
    }

    static func fromId(_ id: String?) -> GenderOption? {
        guard let id else { return nil }
        return GenderOption(rawValue: id)
    }
}

/// The persisted shape of an in-progress onboarding draft — survives process
/// death/app-restart via an `OnboardingDraftStore`-equivalent (a later
/// chunk), and is exactly what the completion step writes to Firestore.
/// Deliberately separate from the feature layer's `OnboardingUiState` (which
/// additionally carries iOS-only fields like an in-flight local file URL and
/// transient `isSaving`/`error` UI flags) so this type stays plain-Swift and
/// easy to serialize/test. Mirrors Android's `OnboardingProgress`.
struct OnboardingProgress {
    static let defaultSearchRadiusMiles = 25
    static let maxCustomGenderLength = 40

    var currentStepIndex: Int = 0
    var displayName: String = ""
    var photoLocalPath: String?
    var photoRemoteUrl: String?
    var locationSelection: LocationSelection?
    var searchRadiusMiles: Int = OnboardingProgress.defaultSearchRadiusMiles
    var interestIds: Set<String> = []
    var dateOfBirth: String?
    var gender: GenderOption?
    var customGenderText: String?
    var notificationPreferences: NotificationPreferences = NotificationPreferences()
    var notificationPermissionRequested: Bool = false
}
