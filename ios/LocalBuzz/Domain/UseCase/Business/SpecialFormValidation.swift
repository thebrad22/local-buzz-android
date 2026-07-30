import Foundation

/// Pure field validators for the business-owner Special editor. Mirrors the
/// server-enforced checks in `Data/Mapper/SpecialMapper.swift`'s
/// `specialCreateMap` (title length, `expiresAt > startsAt`, non-negative
/// prices, coupon length, redemption URL scheme) plus the offer-price logic
/// and quantity-cap check the create-map doesn't cover. Mirrors Android's
/// `SpecialFormValidation`.
enum SpecialFormValidation {
    private static let urlSchemeRegex = try! NSRegularExpression(pattern: "^https?://.+", options: .caseInsensitive)

    static func validateTitle(_ title: String) -> String? {
        if title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            return "Special title is required."
        }
        if title.count > Special.maxTitleLength {
            return "Title must be \(Special.maxTitleLength) characters or fewer."
        }
        return nil
    }

    static func validateDescription(_ description: String?) -> String? {
        guard let description else { return nil }
        return description.count > Special.maxDescriptionLength
            ? "Description must be \(Special.maxDescriptionLength) characters or fewer."
            : nil
    }

    static func validateDates(startsAt: Date, expiresAt: Date) -> String? {
        expiresAt > startsAt ? nil : "Expiration must be after the start time."
    }

    /// Non-negativity plus "offer price should represent a real discount" —
    /// the latter isn't enforced by `firestore.rules`, so it's surfaced as a
    /// warning-style message the caller may choose to block on or just display.
    static func validatePrices(originalPrice: Double?, offerPrice: Double?) -> [String] {
        var errors: [String] = []
        if let originalPrice, originalPrice < 0 { errors.append("Original price must not be negative.") }
        if let offerPrice, offerPrice < 0 { errors.append("Offer price must not be negative.") }
        if let originalPrice, let offerPrice, offerPrice >= originalPrice {
            errors.append("Offer price should be lower than the original price.")
        }
        return errors
    }

    static func validateCouponCode(_ code: String?) -> String? {
        guard let code, !code.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return nil }
        return code.count > Special.maxCouponCodeLength
            ? "Coupon code must be \(Special.maxCouponCodeLength) characters or fewer."
            : nil
    }

    static func validateRedemptionUrl(_ url: String?) -> String? {
        guard let url, !url.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return nil }
        let trimmed = url.trimmingCharacters(in: .whitespacesAndNewlines)
        let range = NSRange(trimmed.startIndex..<trimmed.endIndex, in: trimmed)
        return urlSchemeRegex.firstMatch(in: trimmed, range: range) == nil
            ? "Redemption link must start with http:// or https://."
            : nil
    }

    static func validateQuantityCap(_ quantityCap: Int?) -> String? {
        guard let quantityCap else { return nil }
        return quantityCap <= 0 ? "Quantity cap must be a positive number." : nil
    }

    static func validateRedemptionChannel(inStore: Bool, online: Bool) -> String? {
        (!inStore && !online) ? "Choose at least one redemption channel (in-store or online)." : nil
    }

    /// All errors for the full form, in field order; empty when the form can be submitted.
    static func validate(
        title: String, description: String?, startsAt: Date, expiresAt: Date,
        originalPrice: Double?, offerPrice: Double?, couponCode: String?, redemptionUrl: String?,
        quantityCap: Int?, inStore: Bool, online: Bool
    ) -> [String] {
        [
            validateTitle(title), validateDescription(description), validateDates(startsAt: startsAt, expiresAt: expiresAt),
            validateCouponCode(couponCode), validateRedemptionUrl(redemptionUrl), validateQuantityCap(quantityCap),
            validateRedemptionChannel(inStore: inStore, online: online),
        ].compactMap { $0 } + validatePrices(originalPrice: originalPrice, offerPrice: offerPrice)
    }
}
