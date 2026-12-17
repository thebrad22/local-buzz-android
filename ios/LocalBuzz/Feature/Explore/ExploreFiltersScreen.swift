import SwiftUI

/// Dedicated filter screen (not a bottom sheet). Mirrors Android's
/// `feature.explore.ExploreFiltersScreen`.
struct ExploreFiltersScreen: View {
    let appliedFilters: ExploreFilters
    let onApply: (ExploreFilters) -> Void
    let onNavigateBack: () -> Void

    @State private var draft: ExploreFilters
    @State private var customStartText: String
    @State private var customEndText: String
    @State private var customRadiusText: String
    @State private var customMinPriceText: String
    @State private var customMaxPriceText: String

    init(appliedFilters: ExploreFilters, onApply: @escaping (ExploreFilters) -> Void, onNavigateBack: @escaping () -> Void) {
        self.appliedFilters = appliedFilters
        self.onApply = onApply
        self.onNavigateBack = onNavigateBack
        _draft = State(initialValue: appliedFilters)
        if case .customRange(let start, let end) = appliedFilters.dateFilter {
            _customStartText = State(initialValue: Self.isoString(start))
            _customEndText = State(initialValue: Self.isoString(end))
        } else {
            _customStartText = State(initialValue: "")
            _customEndText = State(initialValue: "")
        }
        _customRadiusText = State(initialValue: String(appliedFilters.radiusMiles))
        if case .customRange(let min, let max) = appliedFilters.priceFilter {
            _customMinPriceText = State(initialValue: min.map { String($0) } ?? "")
            _customMaxPriceText = State(initialValue: max.map { String($0) } ?? "")
        } else {
            _customMinPriceText = State(initialValue: "")
            _customMaxPriceText = State(initialValue: "")
        }
    }

    private var validationError: String? {
        if case .customRange = draft.dateFilter {
            guard let start = Self.parseDate(customStartText), let end = Self.parseDate(customEndText) else {
                return "Enter valid start and end dates (yyyy-mm-dd)."
            }
            if Self.isBefore(end, start) { return "End date must be on or after the start date." }
        }
        if case .customRange = draft.priceFilter {
            guard let min = Self.parseOptionalDouble(customMinPriceText), let max = Self.parseOptionalDouble(customMaxPriceText) else {
                return "Enter a valid price."
            }
            if let min, min < 0 { return "Minimum price can't be negative." }
            if let min, let max, max < min { return "Maximum price must be at least the minimum." }
        }
        return nil
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: LocalBuzzDimens.space20) {
                section("Show me") {
                    FilterChipRow(
                        options: ExploreResultType.allCases.map { FilterChipOption(id: $0.rawValue, label: $0.label) },
                        selectedIds: Set(draft.resultTypes.map { $0.rawValue }),
                        onToggle: { option in
                            guard let type = ExploreResultType(rawValue: option.id) else { return }
                            var updated = draft.resultTypes
                            if updated.contains(type) { updated.remove(type) } else { updated.insert(type) }
                            if !updated.isEmpty { draft.resultTypes = updated }
                        }
                    )
                }

                section("Date") { dateFilterOptions }
                section("Distance") { distanceFilterOptions }

                if draft.pricingApplies {
                    section("Price") { priceFilterOptions }
                }

                section("More") {
                    VStack(alignment: .leading, spacing: LocalBuzzDimens.space12) {
                        if draft.eventsIncluded {
                            switchRow("Family-friendly only", isOn: $draft.familyFriendlyOnly)
                        }
                        if draft.eventsIncluded || draft.businessesIncluded {
                            switchRow("Verified only", isOn: $draft.verifiedOnly)
                        }
                        if draft.eventsIncluded {
                            switchRow("Include source-backed events", isOn: $draft.includeSourceBacked)
                        }
                        if draft.businessesIncluded {
                            switchRow("Open now", isOn: $draft.openNowOnly)
                        }
                    }
                }

                if let validationError {
                    Text(validationError).font(LocalBuzzTextStyles.bodySmall).foregroundStyle(LocalBuzzColors.error)
                }

                HStack(spacing: LocalBuzzDimens.space12) {
                    SecondaryButton(text: "Clear all", onClick: {
                        draft = ExploreFilters()
                        customStartText = ""
                        customEndText = ""
                        customRadiusText = String(ExploreFilters.defaultRadiusMiles)
                        customMinPriceText = ""
                        customMaxPriceText = ""
                    })
                    PrimaryButton(text: "Apply", onClick: {
                        onApply(resolvedFilters())
                        onNavigateBack()
                    }, enabled: validationError == nil)
                }
            }
            .padding(LocalBuzzDimens.space16)
        }
        .navigationTitle("Filters")
    }

    private func section<Content: View>(_ title: String, @ViewBuilder content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
            Text(title).font(LocalBuzzTextStyles.titleMedium)
            content()
            Divider()
        }
    }

    private func switchRow(_ label: String, isOn: Binding<Bool>) -> some View {
        Toggle(label, isOn: isOn).font(LocalBuzzTextStyles.bodyLarge)
    }

    private var dateFilterOptions: some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
            dateOptionRow("Any", isSelected: isAny(draft.dateFilter)) { draft.dateFilter = .any }
            dateOptionRow("Today", isSelected: isCase(draft.dateFilter, .today)) { draft.dateFilter = .today }
            dateOptionRow("Tomorrow", isSelected: isCase(draft.dateFilter, .tomorrow)) { draft.dateFilter = .tomorrow }
            dateOptionRow("This weekend", isSelected: isCase(draft.dateFilter, .weekend)) { draft.dateFilter = .weekend }
            dateOptionRow("Custom range", isSelected: isCustomDate) {
                let today = Calendar.current.dateComponents([.year, .month, .day], from: Date())
                let weekLater = Calendar.current.dateComponents([.year, .month, .day], from: Date().addingTimeInterval(7 * 86400))
                draft.dateFilter = .customRange(startDate: today, endDate: weekLater)
            }
            if isCustomDate {
                HStack(spacing: LocalBuzzDimens.space8) {
                    LocalBuzzTextField(value: $customStartText, label: "Start (yyyy-mm-dd)")
                    LocalBuzzTextField(value: $customEndText, label: "End (yyyy-mm-dd)")
                }
            }
        }
    }

    private var distanceFilterOptions: some View {
        let isPreset = ExploreFilters.presetRadiiMiles.contains(draft.radiusMiles)
        return VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
            FilterChipRow(
                options: ExploreFilters.presetRadiiMiles.map { FilterChipOption(id: String($0), label: "\($0) miles") },
                selectedIds: isPreset ? [String(draft.radiusMiles)] : [],
                onToggle: { option in if let value = Int(option.id) { draft.radiusMiles = value; customRadiusText = option.id } }
            )
            dateOptionRow("Custom", isSelected: !isPreset) { customRadiusText = String(draft.radiusMiles) }
            if !isPreset {
                LocalBuzzTextField(value: $customRadiusText, label: "Radius (miles)", keyboardType: .numberPad)
                    .onChange(of: customRadiusText) { newValue in
                        if let value = Int(newValue) {
                            draft.radiusMiles = min(max(value, ExploreFilters.minRadiusMiles), ExploreFilters.maxRadiusMiles)
                        }
                    }
            }
        }
    }

    private var priceFilterOptions: some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
            dateOptionRow("Any", isSelected: isPriceCase(.any)) { draft.priceFilter = .any }
            dateOptionRow("Free", isSelected: isPriceCase(.free)) { draft.priceFilter = .free }
            dateOptionRow("Under $25", isSelected: isPriceCase(.under25)) { draft.priceFilter = .under25 }
            dateOptionRow("Under $50", isSelected: isPriceCase(.under50)) { draft.priceFilter = .under50 }
            dateOptionRow("Custom range", isSelected: isCustomPrice) { draft.priceFilter = .customRange(minPrice: nil, maxPrice: nil) }
            if isCustomPrice {
                HStack(spacing: LocalBuzzDimens.space8) {
                    LocalBuzzTextField(value: $customMinPriceText, label: "Min $", keyboardType: .decimalPad)
                    LocalBuzzTextField(value: $customMaxPriceText, label: "Max $", keyboardType: .decimalPad)
                }
            }
        }
    }

    private func dateOptionRow(_ label: String, isSelected: Bool, onSelect: @escaping () -> Void) -> some View {
        HStack {
            Image(systemName: isSelected ? "largecircle.fill.circle" : "circle")
            Text(label).font(LocalBuzzTextStyles.bodyLarge)
        }
        .frame(minHeight: LocalBuzzDimens.minTouchTarget)
        .contentShape(Rectangle())
        .onTapGesture(perform: onSelect)
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(isSelected ? [.isButton, .isSelected] : .isButton)
    }

    private func isAny(_ filter: ExploreDateFilter) -> Bool { if case .any = filter { return true }; return false }
    private func isCase(_ filter: ExploreDateFilter, _ target: ExploreDateFilter) -> Bool {
        switch (filter, target) {
        case (.today, .today), (.tomorrow, .tomorrow), (.weekend, .weekend): return true
        default: return false
        }
    }
    private var isCustomDate: Bool { if case .customRange = draft.dateFilter { return true }; return false }
    private var isCustomPrice: Bool { if case .customRange = draft.priceFilter { return true }; return false }
    private func isPriceCase(_ target: ExplorePriceFilter) -> Bool { draft.priceFilter == target }

    private func resolvedFilters() -> ExploreFilters {
        var resolved = draft
        if case .customRange = draft.dateFilter, let start = Self.parseDate(customStartText), let end = Self.parseDate(customEndText) {
            resolved.dateFilter = .customRange(startDate: start, endDate: end)
        }
        if case .customRange = draft.priceFilter {
            resolved.priceFilter = .customRange(minPrice: Double(customMinPriceText), maxPrice: Double(customMaxPriceText))
        }
        return resolved
    }

    private static func isoString(_ components: DateComponents) -> String {
        guard let year = components.year, let month = components.month, let day = components.day else { return "" }
        return String(format: "%04d-%02d-%02d", year, month, day)
    }

    private static func parseDate(_ text: String) -> DateComponents? {
        let parts = text.trimmingCharacters(in: .whitespaces).split(separator: "-")
        guard parts.count == 3, let year = Int(parts[0]), let month = Int(parts[1]), let day = Int(parts[2]) else { return nil }
        return DateComponents(year: year, month: month, day: day)
    }

    private static func isBefore(_ a: DateComponents, _ b: DateComponents) -> Bool {
        let calendar = Calendar.current
        guard let dateA = calendar.date(from: a), let dateB = calendar.date(from: b) else { return false }
        return dateA < dateB
    }

    /// nil means blank (a valid "no bound") is represented as `.some(nil)`;
    /// a non-blank unparsable value returns `nil` (a real validation error).
    private static func parseOptionalDouble(_ text: String) -> Double?? {
        let trimmed = text.trimmingCharacters(in: .whitespaces)
        if trimmed.isEmpty { return .some(nil) }
        guard let value = Double(trimmed) else { return nil }
        return .some(value)
    }
}
