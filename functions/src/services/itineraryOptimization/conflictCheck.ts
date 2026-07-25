/**
 * Deterministic conflict/travel checks (backend flow step 14) — run
 * uniformly over *any* provider's response (Gemini, fake, or the Basic
 * adapter), so conflict/distance warnings never depend on which provider
 * produced the reorder. Never invents a drive/transit/walking duration
 * (`GEMINI_ITINERARY_OPTIMIZATION.md` — "label travel time as unknown"):
 * only straight-line distance is computed.
 */
import type { GeminiDayPlan, GeminiWarning, TripItemModelInput } from "../../contracts/itineraryOptimization/itineraryOptimizationContracts";

const DISTANCE_WARNING_THRESHOLD_MILES = 2;

function haversineMiles(lat1: number, lon1: number, lat2: number, lon2: number): number {
  const toRad = (deg: number) => (deg * Math.PI) / 180;
  const earthRadiusMiles = 3958.8;
  const dLat = toRad(lat2 - lat1);
  const dLon = toRad(lon2 - lon1);
  const a =
    Math.sin(dLat / 2) ** 2 + Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLon / 2) ** 2;
  return earthRadiusMiles * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
}

function timeRangesOverlap(aStart: string, aEnd: string, bStart: string, bEnd: string): boolean {
  return aStart < bEnd && bStart < aEnd;
}

interface ConflictPair {
  itemIds: [string, string];
  bothFixed: boolean;
}

function detectTimeConflicts(items: TripItemModelInput[]): ConflictPair[] {
  const byDate = new Map<string, TripItemModelInput[]>();
  for (const item of items) {
    if (item.date === null || item.startTime === null || item.endTime === null) continue;
    const bucket = byDate.get(item.date) ?? [];
    bucket.push(item);
    byDate.set(item.date, bucket);
  }
  const conflicts: ConflictPair[] = [];
  for (const dayItems of byDate.values()) {
    for (let i = 0; i < dayItems.length; i++) {
      for (let j = i + 1; j < dayItems.length; j++) {
        const a = dayItems[i] as TripItemModelInput;
        const b = dayItems[j] as TripItemModelInput;
        if (timeRangesOverlap(a.startTime as string, a.endTime as string, b.startTime as string, b.endTime as string)) {
          conflicts.push({ itemIds: [a.itemId, b.itemId], bothFixed: a.isFixed && b.isFixed });
        }
      }
    }
  }
  return conflicts;
}

/** Conflicts resolved when the proposal's day plans move one side to a different day than canonical had them on; otherwise still remaining. */
export function computeConflictWarnings(canonicalItems: TripItemModelInput[], dayPlans: GeminiDayPlan[]): GeminiWarning[] {
  const conflicts = detectTimeConflicts(canonicalItems);
  if (conflicts.length === 0) return [];

  const proposedDayByItem = new Map<string, string>();
  for (const day of dayPlans) {
    for (const itemId of day.itemIds) {
      proposedDayByItem.set(itemId, day.date);
    }
  }
  const canonicalDateById = new Map(canonicalItems.map((item) => [item.itemId, item.date]));

  return conflicts.map((conflict) => {
    const a = conflict.itemIds[0];
    const b = conflict.itemIds[1];
    const proposedA = proposedDayByItem.get(a) ?? canonicalDateById.get(a) ?? null;
    const proposedB = proposedDayByItem.get(b) ?? canonicalDateById.get(b) ?? null;
    if (proposedA !== null && proposedB !== null && proposedA !== proposedB) {
      return {
        type: "conflict_resolved" as const,
        itemIds: conflict.itemIds,
        message: "Moving these to different days resolves a scheduling conflict.",
      };
    }
    return {
      type: "conflict_remaining" as const,
      itemIds: conflict.itemIds,
      message: conflict.bothFixed
        ? "These fixed items overlap in time and can't be resolved automatically."
        : "These items still overlap in time.",
    };
  });
}

export function computeDistanceWarnings(items: TripItemModelInput[], dayPlans: GeminiDayPlan[]): GeminiWarning[] {
  const byId = new Map(items.map((item) => [item.itemId, item]));
  const warnings: GeminiWarning[] = [];
  for (const day of dayPlans) {
    const dayItems = day.itemIds.map((id) => byId.get(id)).filter((item): item is TripItemModelInput => Boolean(item));
    for (let i = 0; i < dayItems.length - 1; i++) {
      const a = dayItems[i] as TripItemModelInput;
      const b = dayItems[i + 1] as TripItemModelInput;
      if (a.latitude === null || a.longitude === null || b.latitude === null || b.longitude === null) continue;
      const miles = haversineMiles(a.latitude, a.longitude, b.latitude, b.longitude);
      if (miles > DISTANCE_WARNING_THRESHOLD_MILES) {
        warnings.push({
          type: "distance",
          itemIds: [a.itemId, b.itemId],
          message: `These activities may be ${miles.toFixed(1)} mi apart — check travel time before confirming (exact travel time is unknown).`,
        });
      }
    }
  }
  return warnings;
}
