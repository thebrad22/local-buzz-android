import SwiftUI

struct ItineraryItemCard: View {
    let model: ItineraryItemUiModel
    let onClick: () -> Void
    let onMoveUp: (() -> Void)?
    let onMoveDown: (() -> Void)?
    let onDelete: () -> Void
    let onAddToCalendar: () -> Void

    var body: some View {
        let item = model.item
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
            if let distance = model.distanceFromPreviousMiles {
                Text(String(format: "%.1f mi from previous stop", distance))
                    .font(LocalBuzzTextStyles.bodySmall)
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                    .padding(.leading, LocalBuzzDimens.space16)
            } else if item.geo == nil, let venue = item.venueName, !venue.isEmpty {
                Text("Distance unknown — no coordinates")
                    .font(LocalBuzzTextStyles.bodySmall)
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                    .padding(.leading, LocalBuzzDimens.space16)
            }

            Button(action: onClick) {
                HStack(alignment: .top) {
                    VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
                        HStack(spacing: LocalBuzzDimens.space8) {
                            Text(item.startTime ?? "Time TBD")
                                .font(LocalBuzzTextStyles.labelLarge)
                                .foregroundStyle(LocalBuzzColors.primary)
                            typeChip(item.type)
                            if item.isFixed {
                                Image(systemName: "lock.fill")
                                    .accessibilityLabel("Fixed — won't move during optimization")
                            }
                        }
                        Text(item.title)
                            .font(LocalBuzzTextStyles.titleMedium)
                            .fontWeight(.bold)
                            .foregroundStyle(LocalBuzzColors.onSurface)
                        if let venue = item.venueName, !venue.isEmpty {
                            Text(venue)
                                .font(LocalBuzzTextStyles.bodyMedium)
                                .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                        }
                        if let cost = item.costLabel, !cost.isEmpty {
                            Text(cost).font(LocalBuzzTextStyles.bodySmall)
                        }
                        ForEach(Array(model.conflicts.enumerated()), id: \.offset) { _, conflict in
                            ConflictBadge(conflict: conflict)
                        }
                    }
                    Spacer()
                    VStack(spacing: LocalBuzzDimens.space8) {
                        Button(action: { onMoveUp?() }) { Image(systemName: "chevron.up") }
                            .disabled(onMoveUp == nil)
                            .accessibilityLabel("Move earlier")
                        Button(action: { onMoveDown?() }) { Image(systemName: "chevron.down") }
                            .disabled(onMoveDown == nil)
                            .accessibilityLabel("Move later")
                        Button(action: onAddToCalendar) { Image(systemName: LocalBuzzIcons.calendar) }
                            .accessibilityLabel("Add to calendar")
                        Button(action: onDelete) { Image(systemName: "trash") }
                            .accessibilityLabel("Remove from trip")
                    }
                    .buttonStyle(.plain)
                }
                .padding(LocalBuzzDimens.space16)
            }
            .buttonStyle(.plain)
            .background(LocalBuzzColors.surface)
            .clipShape(.localBuzzMedium)
        }
    }

    private func typeChip(_ type: TripItemType) -> some View {
        Text(type.rawValue.replacingOccurrences(of: "_", with: " ").capitalized)
            .font(LocalBuzzTextStyles.labelSmall)
            .padding(.horizontal, LocalBuzzDimens.space8)
            .padding(.vertical, 2)
            .background(LocalBuzzColors.surfaceVariant)
            .clipShape(.localBuzzSmall)
    }
}
