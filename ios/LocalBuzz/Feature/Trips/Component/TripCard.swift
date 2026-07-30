import SwiftUI

/// No real cover-image upload exists in this chunk (no Storage-upload flow
/// was in scope) — a deterministic color tile keyed off the destination text
/// stands in for "cover image" (`APP_SPEC.md` §4.4). Mirrors Android's
/// `TripCard`.
struct TripCard: View {
    let model: TripCardUiModel
    let onClick: () -> Void

    private static let dateFormatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.dateFormat = "MMM d"
        formatter.timeZone = TimeZone(identifier: "UTC")
        return formatter
    }()

    var body: some View {
        let trip = model.trip
        Button(action: onClick) {
            VStack(alignment: .leading, spacing: 0) {
                coverTile(trip)
                VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
                    HStack(alignment: .top) {
                        Text(trip.name)
                            .font(LocalBuzzTextStyles.titleMedium)
                            .fontWeight(.bold)
                            .foregroundStyle(LocalBuzzColors.onSurface)
                        if model.hasConflict {
                            Spacer()
                            Image(systemName: "exclamationmark.triangle")
                                .foregroundStyle(LocalBuzzColors.error)
                                .accessibilityLabel("This trip has a scheduling conflict")
                        }
                    }
                    if let destination = trip.destinationLabel, !destination.isEmpty {
                        Text(destination)
                            .font(LocalBuzzTextStyles.bodyMedium)
                            .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                    }
                    Text("\(Self.dateFormatter.string(from: trip.startDate.asUTCDate)) – \(Self.dateFormatter.string(from: trip.endDate.asUTCDate)), \(trip.endDate.year)")
                        .font(LocalBuzzTextStyles.bodyMedium)
                        .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                    if let next = model.nextActivityLabel {
                        Text("Next: \(next)")
                            .font(LocalBuzzTextStyles.bodySmall)
                            .foregroundStyle(LocalBuzzColors.primary)
                    }
                    if model.totalDayCount > 0 {
                        let progress = min(max(Double(model.plannedDayCount) / Double(model.totalDayCount), 0), 1)
                        Text("\(model.plannedDayCount) of \(model.totalDayCount) day(s) planned • \(model.itemCount) item(s)")
                            .font(LocalBuzzTextStyles.bodySmall)
                            .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                        ProgressView(value: progress)
                    }
                    if model.isFromCache {
                        Text("Showing saved information")
                            .font(LocalBuzzTextStyles.bodySmall)
                            .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                    }
                }
                .padding(LocalBuzzDimens.space16)
            }
            .background(LocalBuzzColors.surface)
            .clipShape(.localBuzzMedium)
        }
        .buttonStyle(.plain)
    }

    private func coverTile(_ trip: Trip) -> some View {
        let key = trip.destinationLabel?.isEmpty == false ? trip.destinationLabel! : trip.name
        let hue = Double(stableHash(key) % 360) / 360.0
        let color = Color(hue: hue, saturation: 0.35, brightness: 0.85)
        return HStack(spacing: LocalBuzzDimens.space8) {
            Circle()
                .fill(Color.white.opacity(0.35))
                .frame(width: LocalBuzzDimens.iconSizeMedium, height: LocalBuzzDimens.iconSizeMedium)
            Text(key.prefix(2).uppercased())
                .font(LocalBuzzTextStyles.labelSmall)
        }
        .padding(LocalBuzzDimens.space16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(color)
    }

    private func stableHash(_ text: String) -> Int {
        abs(text.unicodeScalars.reduce(0) { ($0 &* 31) &+ Int($1.value) })
    }
}

#Preview {
    TripCard(
        model: TripCardUiModel(
            trip: Trip(
                id: "1", schemaVersion: 1, ownerUid: "u1", name: "Weekend in Denver",
                destinationLabel: "Denver, CO", destinationGeo: nil, destinationGeohash: nil,
                destinationCity: "Denver", destinationState: "CO", destinationCountry: "US",
                timezone: "America/Denver", startDate: CalendarDate(year: 2026, month: 10, day: 3),
                endDate: CalendarDate(year: 2026, month: 10, day: 5),
                interests: [], travelerType: nil, budget: nil, pace: .balanced, transportMode: .mixed,
                status: .active, createdAt: nil, updatedAt: nil
            ),
            itemCount: 5, plannedDayCount: 2, totalDayCount: 3, nextActivityLabel: "Rooftop dinner", hasConflict: true, isFromCache: false
        ),
        onClick: {}
    )
    .padding()
}
