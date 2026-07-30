import Foundation

/// Pure onboarding-field validation, kept out of any view model for the same
/// reason as `AuthValidation`. Mirrors Android's `OnboardingValidation`
/// (`domain/validation/OnboardingValidation.kt`). Kept chunk-local under
/// `Feature/Onboarding/` for the same file-ownership reason `AuthValidation`
/// documents.
enum OnboardingValidation {
    static let maxAgeYears = 120

    static func isValidSearchRadius(_ miles: Int) -> Bool {
        (PrivateProfile.minSearchRadiusMiles...PrivateProfile.maxSearchRadiusMiles).contains(miles)
    }

    static func isValidInterestCount(_ interestIds: Set<String>) -> Bool {
        interestIds.count <= PrivateProfile.maxInterests
    }

    /// `iso` is a `yyyy-MM-dd` local date string. Rejects malformed input,
    /// future dates, and unrealistic ages — never validated against a
    /// minimum age requirement beyond a sanity floor (no age-gated feature
    /// exists yet, per `APP_SPEC.md`'s "do not infer age-sensitive
    /// permissions without clear requirements").
    static func isValidDateOfBirth(_ iso: String, today: Date = Date()) -> Bool {
        let formatter = DateFormatter()
        formatter.dateFormat = "yyyy-MM-dd"
        formatter.calendar = Calendar(identifier: .gregorian)
        formatter.timeZone = TimeZone(identifier: "UTC")
        guard let dateOfBirth = formatter.date(from: iso) else { return false }
        if dateOfBirth > today { return false }
        let age = Calendar(identifier: .gregorian).dateComponents([.year], from: dateOfBirth, to: today).year ?? -1
        return (0...maxAgeYears).contains(age)
    }

    static func isValidCustomGenderText(_ text: String) -> Bool {
        text.trimmingCharacters(in: .whitespaces).count <= OnboardingProgress.maxCustomGenderLength
    }
}
