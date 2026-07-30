import SwiftUI

/// Ported from `core/designsystem/component/FilterChipRow.kt`.
struct FilterChipOption: Identifiable, Equatable {
    let id: String
    let label: String
    var enabled: Bool = true
}

/// Horizontally scrolling row of filter chips (category chips on Home, quick
/// filters on Explore) — ported from
/// `core/designsystem/component/FilterChipRow.kt`.
struct FilterChipRow: View {
    let options: [FilterChipOption]
    let selectedIds: Set<String>
    let onToggle: (FilterChipOption) -> Void

    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: LocalBuzzDimens.space8) {
                ForEach(options) { option in
                    let selected = selectedIds.contains(option.id)
                    Button {
                        onToggle(option)
                    } label: {
                        Text(option.label)
                            .font(LocalBuzzTextStyles.label)
                            .padding(.horizontal, LocalBuzzDimens.space16)
                            .padding(.vertical, LocalBuzzDimens.space8)
                            .background(selected ? LocalBuzzColors.secondaryContainer : LocalBuzzColors.surfaceVariant)
                            .foregroundStyle(selected ? LocalBuzzColors.onSecondaryContainer : LocalBuzzColors.onSurfaceVariant)
                            .clipShape(Capsule())
                    }
                    .disabled(!option.enabled)
                    .opacity(option.enabled ? 1 : 0.4)
                }
            }
            .padding(.horizontal, LocalBuzzDimens.space16)
        }
    }
}

#Preview {
    FilterChipRow(
        options: [
            FilterChipOption(id: "food", label: "Food & Drink"),
            FilterChipOption(id: "music", label: "Live Music"),
            FilterChipOption(id: "nightlife", label: "Nightlife", enabled: false),
        ],
        selectedIds: ["music"],
        onToggle: { _ in }
    )
}
