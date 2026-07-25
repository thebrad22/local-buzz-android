/**
 * Backend-side "adapter to existing Basic Optimization" (this chunk's own
 * provider-architecture brief). A TypeScript port of the same deterministic
 * algorithm `BasicItineraryOptimizer.kt` (Trips Core) ships on Android —
 * fixed items never move, flexible items are grouped by a greedy
 * nearest-neighbor walk when every flexible item that day has coordinates,
 * otherwise sorted by existing start time. Used as `optimizeTrip`'s
 * automatic backend fallback whenever the Gemini provider reports anything
 * other than `"ok"` (see `optimizeTrip.ts`), so the callable never hard-fails
 * just because Gemini is unavailable — distinct from (and complementary to)
 * the Android "Use Basic Optimization" button, which instead sends the user
 * to Trips Core's own already-shipped `OptimizeScreen` entirely.
 *
 * Only ever proposes `changeType: "reorder"` with `oldDay === newDay` — this
 * adapter never moves an item to a different day (matching
 * `BasicItineraryOptimizer.kt`'s own "only `sortOrder` is ever proposed as
 * changed" invariant).
 */
import type {
  GeminiChange,
  GeminiDayPlan,
  GeminiOptimizationResponse,
  GeminiWarning,
  ItineraryOptimizationProvider,
  ItineraryOptimizationProviderInput,
  ItineraryOptimizationProviderResult,
  TripItemModelInput,
} from "../../contracts/itineraryOptimization/itineraryOptimizationContracts";

const MISSING_TIME_SORT_KEY = "24:00";

function haversineMiles(lat1: number, lon1: number, lat2: number, lon2: number): number {
  const toRad = (deg: number) => (deg * Math.PI) / 180;
  const earthRadiusMiles = 3958.8;
  const dLat = toRad(lat2 - lat1);
  const dLon = toRad(lon2 - lon1);
  const a =
    Math.sin(dLat / 2) ** 2 + Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLon / 2) ** 2;
  return earthRadiusMiles * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
}

function withinDayOrder(a: TripItemModelInput, b: TripItemModelInput): number {
  const timeA = a.startTime ?? MISSING_TIME_SORT_KEY;
  const timeB = b.startTime ?? MISSING_TIME_SORT_KEY;
  if (timeA !== timeB) return timeA < timeB ? -1 : 1;
  return a.sortOrder - b.sortOrder;
}

function nearestNeighborOrder(anchor: { latitude: number; longitude: number }, items: TripItemModelInput[]): TripItemModelInput[] {
  const remaining = [...items].sort((a, b) => a.sortOrder - b.sortOrder);
  const ordered: TripItemModelInput[] = [];
  let current = anchor;
  while (remaining.length > 0) {
    let bestIndex = 0;
    let bestDistance = Infinity;
    remaining.forEach((candidate, index) => {
      const distance = haversineMiles(current.latitude, current.longitude, candidate.latitude as number, candidate.longitude as number);
      if (distance < bestDistance) {
        bestDistance = distance;
        bestIndex = index;
      }
    });
    const [next] = remaining.splice(bestIndex, 1);
    if (!next) break;
    ordered.push(next);
    current = { latitude: next.latitude as number, longitude: next.longitude as number };
  }
  return ordered;
}

function reorderFlexibleItems(
  dayDate: string,
  originalOrder: TripItemModelInput[],
  flexibleItems: TripItemModelInput[],
  warnings: GeminiWarning[],
): TripItemModelInput[] {
  const allHaveGeo = flexibleItems.every((item) => item.hasLocation);
  if (!allHaveGeo) {
    const missing = flexibleItems.filter((item) => !item.hasLocation);
    warnings.push({
      type: "low_confidence",
      itemIds: missing.map((item) => item.itemId),
      message: `Some items on ${dayDate} are missing a location, so that day wasn't grouped by distance.`,
    });
    return [...flexibleItems].sort(withinDayOrder);
  }
  const anchorItem = originalOrder.find((item) => item.isFixed) ?? flexibleItems[0];
  if (!anchorItem) return [...flexibleItems].sort(withinDayOrder);
  const anchor = { latitude: anchorItem.latitude as number, longitude: anchorItem.longitude as number };
  return nearestNeighborOrder(anchor, flexibleItems);
}

/** Pure function so `FakeItineraryOptimizationProvider` can reuse the exact same deterministic base and only layer illustrative alternatives on top. */
export function buildBasicOptimizationResponse(input: ItineraryOptimizationProviderInput): GeminiOptimizationResponse {
  const scheduled = input.items.filter((item) => item.date !== null);
  const unscheduled = input.items.filter((item) => item.date === null);
  const dates = Array.from(new Set(scheduled.map((item) => item.date as string))).sort();

  const changes: GeminiChange[] = [];
  const warnings: GeminiWarning[] = [];
  const dayPlans: GeminiDayPlan[] = [];
  let sortCursor = 0;

  for (const date of dates) {
    const originalOrder = scheduled.filter((item) => item.date === date).sort(withinDayOrder);
    const flexibleIndices = originalOrder.map((item, index) => (item.isFixed ? -1 : index)).filter((index) => index >= 0);
    const flexibleItems = flexibleIndices.map((index) => originalOrder[index] as TripItemModelInput);

    const newFlexibleSequence =
      flexibleItems.length > 1 ? reorderFlexibleItems(date, originalOrder, flexibleItems, warnings) : flexibleItems;

    const resultOrder = [...originalOrder];
    flexibleIndices.forEach((itemIndex, slotPosition) => {
      const replacement = newFlexibleSequence[slotPosition];
      if (replacement) resultOrder[itemIndex] = replacement;
    });

    for (const item of resultOrder) {
      const proposedOrder = sortCursor++;
      if (!item.isFixed && proposedOrder !== item.sortOrder) {
        changes.push({
          itemId: item.itemId,
          changeType: "reorder",
          oldDay: date,
          newDay: date,
          oldOrder: item.sortOrder,
          newOrder: proposedOrder,
          reason: `Reordered for a smoother route on ${date}.`,
        });
      }
    }

    dayPlans.push({ date, itemIds: resultOrder.map((item) => item.itemId) });
  }

  if (unscheduled.length > 0) {
    warnings.push({
      type: "time",
      itemIds: unscheduled.map((item) => item.itemId),
      message: `${unscheduled.length} item(s) have no date yet, so they weren't included in optimization.`,
    });
  }

  const summary =
    changes.length === 0
      ? "No changes proposed — the itinerary is already in a good order."
      : `Reordered ${changes.length} item(s) across ${dates.length} day(s).`;

  return {
    dayPlans,
    changes,
    warnings,
    alternatives: [],
    summary,
    limitations: ["Straight-line distance only — exact travel time is unknown (no routing provider configured)."],
  };
}

export class BasicOptimizationAdapter implements ItineraryOptimizationProvider {
  optimize(input: ItineraryOptimizationProviderInput): Promise<ItineraryOptimizationProviderResult> {
    return Promise.resolve({ status: "ok", modelName: "basic", response: buildBasicOptimizationResponse(input) });
  }
}
