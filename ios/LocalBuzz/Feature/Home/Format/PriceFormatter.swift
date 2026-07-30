import Foundation

/// Currency-aware price text plus a strict, opt-in-only discount
/// calculation. Mirrors Android's `feature.home.format.PriceFormatter`.
enum PriceFormatter {
    static func formatPrice(_ amount: Double, currencyCode: String?) -> String {
        let formatter = NumberFormatter()
        formatter.numberStyle = .currency
        formatter.locale = Locale(identifier: "en_US")
        formatter.currencyCode = currencyCode ?? "USD"
        return formatter.string(from: NSNumber(value: amount)) ?? "$\(amount)"
    }

    /// A discount percentage only when both prices are present, non-negative,
    /// and the offer is strictly cheaper than the original — never a
    /// fabricated/misleading percentage.
    static func discountPercent(originalPrice: Double?, offerPrice: Double?) -> Int? {
        guard let originalPrice, let offerPrice else { return nil }
        guard originalPrice > 0.0, offerPrice >= 0.0, offerPrice < originalPrice else { return nil }
        return Int((((originalPrice - offerPrice) / originalPrice) * 100.0).rounded())
    }
}
