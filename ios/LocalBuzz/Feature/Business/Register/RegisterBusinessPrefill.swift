import Foundation

/// Fields carried into the registration wizard when a user "claims" a
/// `DiscoveredBusinessCandidate` from business discovery — never present for
/// a normal, un-prefilled registration. Port of Android's
/// `RegisterBusinessPrefill`. `addressLine1` carries the candidate's single
/// free-text address line unsplit (city/state/postal code are left blank for
/// the user), the same lossy-address trade-off Android documents.
struct RegisterBusinessPrefill: Hashable {
    let name: String
    let categoryValue: String?
    let description: String?
    let email: String?
    let phone: String?
    let websiteUrl: String?
    let addressLine1: String?
    let latitude: Double?
    let longitude: Double?

    var category: BusinessCategory? { BusinessCategory.fromValue(categoryValue) }

    var geo: GeoLocation? {
        guard let latitude, let longitude else { return nil }
        return GeoLocation(latitude: latitude, longitude: longitude)
    }

    /// Claiming is purely a navigation action. [BusinessCategory] doesn't cover every discovery category 1:1
    /// (e.g. "cafe"/"restaurant" both map to "food") -- an honest best-effort mapping, same as Android.
    init?(claiming candidate: DiscoveredBusinessCandidate) {
        guard !candidate.name.trimmingCharacters(in: .whitespaces).isEmpty else { return nil }
        name = candidate.name
        categoryValue = Self.businessCategoryValue(forDiscoveryCategory: candidate.category)
        description = candidate.description
        email = candidate.email
        phone = candidate.phone
        websiteUrl = candidate.websiteUrl
        addressLine1 = candidate.address
        latitude = candidate.latitude
        longitude = candidate.longitude
    }

    static func businessCategoryValue(forDiscoveryCategory category: String?) -> String? {
        switch category {
        case "restaurant", "cafe": return "food"
        case "retail": return "shopping"
        case "nightlife": return "nightlife"
        case "fitness": return "wellness"
        case "arts_culture": return "arts_culture"
        case "outdoors": return "outdoors"
        case "lodging": return "travel"
        case "service", "other": return "other"
        default: return nil
        }
    }
}
