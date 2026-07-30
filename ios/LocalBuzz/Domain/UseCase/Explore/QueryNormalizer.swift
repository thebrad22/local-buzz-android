import Foundation

/// Normalizes free-text search input the exact same way `normalizedTitle`/
/// `normalizedName` fields are already normalized at write time (trim,
/// lowercase, collapse internal whitespace) — so a typed query can be
/// compared against those already-stored fields with simple prefix matching.
/// Deliberately **not** typo-tolerant, stemming, or fuzzy/semantic matching.
/// Mirrors Android's `domain.usecase.explore.QueryNormalizer`.
enum QueryNormalizer {
    static func normalize(_ text: String) -> String {
        let collapsed = text.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        return collapsed.replacingOccurrences(of: "\\s+", with: " ", options: .regularExpression)
    }

    static func isBlank(_ text: String) -> Bool { normalize(text).isEmpty }

    /// True if `normalizedQuery` is empty (matches everything), or
    /// `normalizedTitle` as a whole starts with it, or any individual word
    /// within `normalizedTitle` starts with it.
    static func matches(normalizedTitle: String, normalizedQuery: String) -> Bool {
        if normalizedQuery.isEmpty { return true }
        if normalizedTitle.hasPrefix(normalizedQuery) { return true }
        return normalizedTitle.split(separator: " ").contains { $0.hasPrefix(normalizedQuery) }
    }
}
