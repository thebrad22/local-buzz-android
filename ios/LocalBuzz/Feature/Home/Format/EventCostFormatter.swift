import Foundation

/// Event card cost-label text. Never fabricates a price — an event with no
/// `Cost` at all (or an incomplete range) shows "Cost unknown" rather than
/// assuming free or guessing a number. Mirrors Android's
/// `feature.home.format.EventCostFormatter`.
enum EventCostFormatter {
    static func format(_ cost: Cost?) -> String {
        guard let cost else { return "Cost unknown" }
        if let label = cost.displayLabel, !label.isEmpty { return label }
        switch cost.type {
        case .free: return "Free"
        case .fixed:
            guard let min = cost.minAmount else { return "Cost unknown" }
            return PriceFormatter.formatPrice(min, currencyCode: cost.currency)
        case .range:
            guard let min = cost.minAmount, let max = cost.maxAmount else { return "Cost unknown" }
            return "\(PriceFormatter.formatPrice(min, currencyCode: cost.currency))–\(PriceFormatter.formatPrice(max, currencyCode: cost.currency))"
        case .unknown:
            return "Cost unknown"
        }
    }
}
