import Foundation

/// Any/Free/Under $25/Under $50/Custom range. Only relevant to Events and
/// Specials — `Business` has no price field. Mirrors Android's
/// `domain.usecase.explore.ExplorePriceFilter`.
enum ExplorePriceFilter: Equatable {
    case any
    case free
    case under25
    case under50
    case customRange(minPrice: Double?, maxPrice: Double?)
}
