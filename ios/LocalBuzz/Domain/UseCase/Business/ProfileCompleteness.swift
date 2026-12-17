import Foundation

/// 0–100 profile-completeness score (weights sum to 100). Mirrors Android's
/// `ProfileCompleteness` (`domain/usecase/business/ProfileCompleteness.kt`).
enum ProfileCompleteness {
    private static let weightName = 10
    private static let weightCategory = 10
    private static let weightDescription = 15
    private static let weightContact = 15
    private static let weightAddress = 15
    private static let weightHours = 15
    private static let weightLogo = 10
    private static let weightCover = 10

    private static func isBlank(_ value: String?) -> Bool {
        (value ?? "").trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    static func calculate(_ business: Business) -> Int {
        var score = 0
        if !isBlank(business.name) { score += weightName }
        if !isBlank(business.category) { score += weightCategory }
        if !isBlank(business.description) { score += weightDescription }
        if !isBlank(business.email) || !isBlank(business.phone) || !isBlank(business.websiteUrl) { score += weightContact }
        if business.address != nil { score += weightAddress }
        if let hours = business.hours, hours.weekly.values.contains(where: { !$0.closed && !$0.intervals.isEmpty }) {
            score += weightHours
        }
        if !isBlank(business.logoUrl) { score += weightLogo }
        if !isBlank(business.coverImageUrl) { score += weightCover }
        return score
    }
}
