import Foundation

/// Persists Explore's search query/filters/sort/display-mode into
/// `UserDefaults` — the iOS equivalent of Android's `SavedStateHandle`
/// (a plain `Bundle` under the hood there too). This is a **stronger**
/// restoration guarantee than Android's per-process-instance `SavedStateHandle`:
/// it survives a full app relaunch, not just process recreation while the
/// task is still known to the OS. Only primitive values are stored, matching
/// this codebase's "domain models never touch a serialization framework"
/// convention. Mirrors Android's `feature.explore.ExploreStateHandleStore`.
enum ExploreStateHandleStore {
    private static let keySearchQuery = "explore_search_query"
    private static let keyResultTypes = "explore_result_types"
    private static let keyCategory = "explore_category"
    private static let keyDateFilter = "explore_date_filter"
    private static let keyDateStart = "explore_date_start"
    private static let keyDateEnd = "explore_date_end"
    private static let keyRadius = "explore_radius"
    private static let keyPriceFilter = "explore_price_filter"
    private static let keyPriceMin = "explore_price_min"
    private static let keyPriceMax = "explore_price_max"
    private static let keyFamily = "explore_family"
    private static let keyVerified = "explore_verified"
    private static let keySourceBacked = "explore_source_backed"
    private static let keyOpenNow = "explore_open_now"
    private static let keySort = "explore_sort"
    private static let keyDisplayMode = "explore_display_mode"

    struct Restored {
        let searchQuery: String
        let filters: ExploreFilters
        let sort: ExploreSortOption
        let displayMode: ExploreDisplayMode
    }

    static func save(searchQuery: String, filters: ExploreFilters, sort: ExploreSortOption, displayMode: ExploreDisplayMode, defaults: UserDefaults = .standard) {
        defaults.set(searchQuery, forKey: keySearchQuery)
        defaults.set(filters.resultTypes.map { $0.rawValue }, forKey: keyResultTypes)
        defaults.set(filters.category, forKey: keyCategory)
        let (dateType, start, end) = encode(filters.dateFilter)
        defaults.set(dateType, forKey: keyDateFilter)
        defaults.set(start, forKey: keyDateStart)
        defaults.set(end, forKey: keyDateEnd)
        defaults.set(filters.radiusMiles, forKey: keyRadius)
        let (priceType, min, max) = encode(filters.priceFilter)
        defaults.set(priceType, forKey: keyPriceFilter)
        if let min { defaults.set(min, forKey: keyPriceMin) } else { defaults.removeObject(forKey: keyPriceMin) }
        if let max { defaults.set(max, forKey: keyPriceMax) } else { defaults.removeObject(forKey: keyPriceMax) }
        defaults.set(filters.familyFriendlyOnly, forKey: keyFamily)
        defaults.set(filters.verifiedOnly, forKey: keyVerified)
        defaults.set(filters.includeSourceBacked, forKey: keySourceBacked)
        defaults.set(filters.openNowOnly, forKey: keyOpenNow)
        defaults.set(sort.rawValue, forKey: keySort)
        defaults.set(displayMode == .list ? "LIST" : "MAP", forKey: keyDisplayMode)
    }

    static func restore(defaults: UserDefaults = .standard) -> Restored? {
        guard let resultTypeNames = defaults.array(forKey: keyResultTypes) as? [String] else { return nil }
        let resultTypes = Set(resultTypeNames.compactMap { ExploreResultType(rawValue: $0) })
        guard !resultTypes.isEmpty else { return nil }

        let dateFilter = decodeDateFilter(
            type: defaults.string(forKey: keyDateFilter),
            start: defaults.string(forKey: keyDateStart),
            end: defaults.string(forKey: keyDateEnd)
        )
        let priceFilter = decodePriceFilter(
            type: defaults.string(forKey: keyPriceFilter),
            min: defaults.object(forKey: keyPriceMin) as? Double,
            max: defaults.object(forKey: keyPriceMax) as? Double
        )
        let filters = ExploreFilters(
            resultTypes: resultTypes,
            category: defaults.string(forKey: keyCategory),
            dateFilter: dateFilter,
            radiusMiles: (defaults.object(forKey: keyRadius) as? Int) ?? ExploreFilters.defaultRadiusMiles,
            priceFilter: priceFilter,
            familyFriendlyOnly: defaults.bool(forKey: keyFamily),
            verifiedOnly: defaults.bool(forKey: keyVerified),
            includeSourceBacked: defaults.object(forKey: keySourceBacked) as? Bool ?? true,
            openNowOnly: defaults.bool(forKey: keyOpenNow)
        )
        let sort = defaults.string(forKey: keySort).flatMap { ExploreSortOption(rawValue: $0) } ?? .recommended
        let displayMode: ExploreDisplayMode = defaults.string(forKey: keyDisplayMode) == "MAP" ? .map : .list
        let searchQuery = defaults.string(forKey: keySearchQuery) ?? ""
        return Restored(searchQuery: searchQuery, filters: filters, sort: sort, displayMode: displayMode)
    }

    private static func encode(_ dateFilter: ExploreDateFilter) -> (String, String?, String?) {
        switch dateFilter {
        case .any: return ("ANY", nil, nil)
        case .today: return ("TODAY", nil, nil)
        case .tomorrow: return ("TOMORROW", nil, nil)
        case .weekend: return ("WEEKEND", nil, nil)
        case .customRange(let start, let end): return ("CUSTOM", isoString(start), isoString(end))
        }
    }

    private static func decodeDateFilter(type: String?, start: String?, end: String?) -> ExploreDateFilter {
        switch type {
        case "TODAY": return .today
        case "TOMORROW": return .tomorrow
        case "WEEKEND": return .weekend
        case "CUSTOM":
            guard let start = start.flatMap(dateComponents), let end = end.flatMap(dateComponents) else { return .any }
            return .customRange(startDate: start, endDate: end)
        default: return .any
        }
    }

    private static func encode(_ priceFilter: ExplorePriceFilter) -> (String, Double?, Double?) {
        switch priceFilter {
        case .any: return ("ANY", nil, nil)
        case .free: return ("FREE", nil, nil)
        case .under25: return ("UNDER25", nil, nil)
        case .under50: return ("UNDER50", nil, nil)
        case .customRange(let min, let max): return ("CUSTOM", min, max)
        }
    }

    private static func decodePriceFilter(type: String?, min: Double?, max: Double?) -> ExplorePriceFilter {
        switch type {
        case "FREE": return .free
        case "UNDER25": return .under25
        case "UNDER50": return .under50
        case "CUSTOM": return .customRange(minPrice: min, maxPrice: max)
        default: return .any
        }
    }

    private static func isoString(_ components: DateComponents) -> String? {
        guard let year = components.year, let month = components.month, let day = components.day else { return nil }
        return String(format: "%04d-%02d-%02d", year, month, day)
    }

    private static func dateComponents(_ iso: String) -> DateComponents? {
        let parts = iso.split(separator: "-")
        guard parts.count == 3, let year = Int(parts[0]), let month = Int(parts[1]), let day = Int(parts[2]) else { return nil }
        return DateComponents(year: year, month: month, day: day)
    }
}
