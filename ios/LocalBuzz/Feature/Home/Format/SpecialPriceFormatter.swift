import Foundation

/// Everything the Special card needs to render its price row — computed
/// once, outside SwiftUI, so it's directly unit-testable. Mirrors Android's
/// `feature.home.format.SpecialPriceDisplay`/`SpecialPriceFormatter`.
struct SpecialPriceDisplay {
    /// Shown struck-through; nil when `originalPrice` is missing or zero.
    let originalPriceText: String?
    /// The primary price shown; "Free" for a zero offer price, nil when no
    /// offer price exists at all (a non-price promotion).
    let offerPriceText: String?
    /// Only present when `PriceFormatter.discountPercent` can compute one.
    let discountLabel: String?

    var hasPriceInfo: Bool { offerPriceText != nil || originalPriceText != nil }
}

enum SpecialPriceFormatter {
    static func format(originalPrice: Double?, offerPrice: Double?, currencyCode: String?) -> SpecialPriceDisplay {
        let offerText: String?
        if let offerPrice {
            offerText = offerPrice <= 0.0 ? "Free" : PriceFormatter.formatPrice(offerPrice, currencyCode: currencyCode)
        } else {
            offerText = nil
        }
        let originalText: String?
        if let originalPrice, originalPrice > 0.0 {
            originalText = PriceFormatter.formatPrice(originalPrice, currencyCode: currencyCode)
        } else {
            originalText = nil
        }
        let discountPercent = PriceFormatter.discountPercent(originalPrice: originalPrice, offerPrice: offerPrice)
        return SpecialPriceDisplay(
            originalPriceText: originalText,
            offerPriceText: offerText,
            discountLabel: discountPercent.map { "\($0)% off" }
        )
    }
}
