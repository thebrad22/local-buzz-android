import Foundation

/// Local-only search history — never stores exact residential coordinates,
/// only search text, an approximate destination label, the selected result
/// type, and a timestamp. Mirrors Android's
/// `data.datasource.explore.RecentSearchesStore`, backed by `UserDefaults`
/// (see `ExploreDestinationStore`'s doc comment for why).
protocol RecentSearchesStore {
    func loadRecentSearches() async -> [RecentSearchEntry]
    func addRecentSearch(searchText: String, destinationLabel: String?, resultType: ExploreResultType?) async
    func removeRecentSearch(id: String) async
    func clearRecentSearches() async
}

private struct RecentSearchEntryDto: Codable {
    var id: String
    var searchText: String
    var destinationLabel: String?
    var resultType: String?
    var timestampEpochSeconds: Double
}

private struct RecentSearchesDraftDto: Codable {
    var entries: [RecentSearchEntryDto] = []
}

final class UserDefaultsRecentSearchesStore: RecentSearchesStore {
    private static let draftKey = "explore_recent_searches_draft"

    private let defaults: UserDefaults

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
    }

    func loadRecentSearches() async -> [RecentSearchEntry] {
        readDraft().entries.map { $0.toDomain() }
    }

    func addRecentSearch(searchText: String, destinationLabel: String?, resultType: ExploreResultType?) async {
        let trimmed = searchText.trimmingCharacters(in: .whitespaces)
        guard !trimmed.isEmpty else { return }
        writeDraft { draft in
            let deduped = draft.entries.filter { !($0.searchText.caseInsensitiveCompare(trimmed) == .orderedSame && $0.resultType == resultType?.rawValue) }
            let entry = RecentSearchEntryDto(
                id: UUID().uuidString, searchText: trimmed, destinationLabel: destinationLabel,
                resultType: resultType?.rawValue, timestampEpochSeconds: Date().timeIntervalSince1970
            )
            draft.entries = Array(([entry] + deduped).prefix(RecentSearchEntry.maxEntries))
        }
    }

    func removeRecentSearch(id: String) async {
        writeDraft { draft in draft.entries.removeAll { $0.id == id } }
    }

    func clearRecentSearches() async {
        writeDraft { draft in draft = RecentSearchesDraftDto() }
    }

    private func readDraft() -> RecentSearchesDraftDto {
        guard let data = defaults.data(forKey: Self.draftKey),
              let draft = try? JSONDecoder().decode(RecentSearchesDraftDto.self, from: data) else {
            return RecentSearchesDraftDto()
        }
        return draft
    }

    private func writeDraft(_ transform: (inout RecentSearchesDraftDto) -> Void) {
        var draft = readDraft()
        transform(&draft)
        if let data = try? JSONEncoder().encode(draft) {
            defaults.set(data, forKey: Self.draftKey)
        }
    }
}

private extension RecentSearchEntryDto {
    func toDomain() -> RecentSearchEntry {
        RecentSearchEntry(
            id: id, searchText: searchText, destinationLabel: destinationLabel,
            resultType: resultType.flatMap { ExploreResultType(rawValue: $0) },
            timestamp: Date(timeIntervalSince1970: timestampEpochSeconds)
        )
    }
}
