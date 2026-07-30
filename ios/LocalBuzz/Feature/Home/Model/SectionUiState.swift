import Foundation

/// One Home feed section's state, independent of every other section — a
/// failed/empty/loading "Nearby Specials" query must never blank out
/// "Happening Today" (`APP_SPEC.md`: "avoid one section failure blanking the
/// entire Home screen"). Mirrors Android's `feature.home.model.SectionUiState`.
enum SectionUiState<T> {
    case loading
    case content(items: [T], hasMore: Bool = false)
    case empty
    case error(DomainError)

    static func fromItems(_ items: [T], hasMore: Bool = false) -> SectionUiState<T> {
        items.isEmpty ? .empty : .content(items: items, hasMore: hasMore)
    }
}
