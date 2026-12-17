import Foundation

/// Formats a store intro offer ("7 days free"). Pure so it's unit-testable
/// without the SDK. Android's own formatter is still a `null` stub; iOS
/// only surfaces free trials (paid intro prices return nil).
enum IntroOfferText {
    enum Unit { case day, week, month, year }

    static func format(isFreeTrial: Bool, value: Int, unit: Unit) -> String? {
        guard isFreeTrial, value > 0 else { return nil }
        let name: String
        switch unit {
        case .day: name = "day"
        case .week: name = "week"
        case .month: name = "month"
        case .year: name = "year"
        }
        return "\(value) \(name)\(value == 1 ? "" : "s") free"
    }
}
