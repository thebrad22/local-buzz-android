import Foundation

/// Deterministic "Basic Optimization" — see `TripGeminiContracts.swift` for
/// why this produces a `TripOptimizationProposal` in the exact shape a
/// future Gemini optimizer will also produce.
///
/// Algorithm, per day (see `TRIPS.md` for the full write-up):
/// 1. Fixed items (`TripItem.isFixed`) keep their exact slot — never moved,
///    never included in the proposal's `changes`.
/// 2. The remaining ("flexible") slots for that day are refilled with a
///    reordered flexible sequence:
///    - If every flexible item that day has coordinates, a greedy
///      nearest-neighbor walk starting from the day's first fixed item (or
///      the first flexible item if the day has no fixed item) groups
///      geographically close items together.
///    - Otherwise (any flexible item missing coordinates), falls back to
///      sorting flexible items by their existing start time — never
///      guesses a coordinate, and flags a `.lowConfidence` warning so the
///      preview explains why that day wasn't grouped.
/// 3. Only `TripItem.sortOrder` is ever proposed as changed — no item's
///    `date`/`startTime`/`endTime` is ever touched by this optimizer, which
///    is what makes "never alter factual event times" trivially true here.
/// 4. Existing conflicts (`ConflictDetector`) are attached as
///    `TripOptimizationWarning`s — this optimizer never tries to silently
///    resolve them by moving a time.
///
/// Mirrors Android's `BasicItineraryOptimizer`.
enum BasicItineraryOptimizer {
    static func generateProposal(trip: Trip, items: [TripItem]) -> TripOptimizationProposal {
        let days = DayGrouper.groupByDay(trip: trip, items: items)
        var changes: [TripOptimizationChange] = []
        var warnings: [TripOptimizationWarning] = []
        var sortCursor = 0

        for day in days {
            let originalOrder = day.items.sorted { $0.sortOrder < $1.sortOrder }
            let flexibleSlots = originalOrder.indices.filter { !originalOrder[$0].isFixed }
            let flexibleItems = flexibleSlots.map { originalOrder[$0] }

            let newFlexibleSequence: [TripItem]
            if flexibleItems.count > 1 {
                newFlexibleSequence = reorderFlexibleItems(day: day, originalOrder: originalOrder, flexibleItems: flexibleItems, warnings: &warnings)
            } else {
                newFlexibleSequence = flexibleItems
            }

            var resultOrder = originalOrder
            for (slotPosition, itemIndex) in flexibleSlots.enumerated() {
                resultOrder[itemIndex] = newFlexibleSequence[slotPosition]
            }

            for item in resultOrder {
                let proposedSortOrder = sortCursor
                sortCursor += 1
                if !item.isFixed && proposedSortOrder != item.sortOrder {
                    changes.append(
                        TripOptimizationChange(
                            itemId: item.id,
                            type: .reordered,
                            previousDate: item.date,
                            proposedDate: item.date,
                            previousStartTime: item.startTime,
                            proposedStartTime: item.startTime,
                            previousSortOrder: item.sortOrder,
                            proposedSortOrder: proposedSortOrder,
                            rationale: "Reordered for a smoother route on \(day.date.isoString)."
                        )
                    )
                }
            }
        }

        let unscheduled = DayGrouper.unscheduledItems(items)
        if !unscheduled.isEmpty {
            warnings.append(
                TripOptimizationWarning(
                    type: .itemUnscheduled,
                    itemIds: unscheduled.map { $0.id },
                    message: "\(unscheduled.count) item(s) have no date yet, so they weren't included in optimization."
                )
            )
        }

        for conflict in ConflictDetector.detectConflicts(trip: trip, items: items) where conflict.severity != .info {
            warnings.append(TripOptimizationWarning(type: .unresolvedConflict, itemIds: conflict.itemIds, message: conflict.message))
        }

        let summary: String
        if changes.isEmpty {
            summary = "No changes proposed — the itinerary is already in a good order."
        } else {
            var text = "Reordered \(changes.count) item(s) across \(days.count) day(s)."
            if !warnings.isEmpty { text += " \(warnings.count) item(s) need your attention." }
            summary = text
        }

        return TripOptimizationProposal(tripId: trip.id, generatedBy: .basic, changes: changes, warnings: warnings, summary: summary)
    }

    private static func reorderFlexibleItems(
        day: DayGrouper.Day,
        originalOrder: [TripItem],
        flexibleItems: [TripItem],
        warnings: inout [TripOptimizationWarning]
    ) -> [TripItem] {
        let allHaveGeo = flexibleItems.allSatisfy { $0.geo != nil }
        guard allHaveGeo else {
            let missing = flexibleItems.filter { $0.geo == nil }
            warnings.append(
                TripOptimizationWarning(
                    type: .lowConfidence,
                    itemIds: missing.map { $0.id },
                    message: "Some items on \(day.date.isoString) are missing a location, so that day wasn't grouped by distance."
                )
            )
            return flexibleItems.sorted(by: DayGrouper.withinDayOrder)
        }
        let anchor = originalOrder.first(where: { $0.isFixed })?.geo ?? flexibleItems.first!.geo!
        return nearestNeighborOrder(anchor: anchor, items: flexibleItems)
    }

    private static func nearestNeighborOrder(anchor: GeoLocation, items: [TripItem]) -> [TripItem] {
        var remaining = items.sorted { $0.sortOrder < $1.sortOrder }
        var ordered: [TripItem] = []
        var current = anchor
        while !remaining.isEmpty {
            let nextIndex = remaining.indices.min { lhs, rhs in
                let lhsGeo = remaining[lhs].geo!
                let rhsGeo = remaining[rhs].geo!
                let lhsDistance = GeoDistance.haversineDistanceMiles(
                    latitude1: current.latitude, longitude1: current.longitude, latitude2: lhsGeo.latitude, longitude2: lhsGeo.longitude
                )
                let rhsDistance = GeoDistance.haversineDistanceMiles(
                    latitude1: current.latitude, longitude1: current.longitude, latitude2: rhsGeo.latitude, longitude2: rhsGeo.longitude
                )
                return lhsDistance < rhsDistance
            }!
            let next = remaining.remove(at: nextIndex)
            ordered.append(next)
            current = next.geo!
        }
        return ordered
    }
}
