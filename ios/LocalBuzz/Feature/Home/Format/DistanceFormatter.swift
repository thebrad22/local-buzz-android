import Foundation

/// Card-facing distance text — never the raw coordinate pair. Mirrors
/// Android's `feature.home.format.DistanceFormatter`.
enum DistanceFormatter {
    static func format(_ distanceMiles: Double) -> String {
        precondition(distanceMiles >= 0.0, "distanceMiles must be non-negative, was \(distanceMiles)")
        switch distanceMiles {
        case ..<0.1: return "Nearby"
        case ..<10.0: return String(format: "%.1f mi", distanceMiles)
        default: return "\(Int(distanceMiles.rounded())) mi"
        }
    }
}
