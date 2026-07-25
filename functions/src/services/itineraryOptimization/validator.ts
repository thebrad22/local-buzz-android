/**
 * Semantic validation of an already schema-shape-valid Gemini response
 * against the *canonical* trip items — distinct from
 * `GeminiOptimizationResponseSchema`'s shape-only check
 * (`itineraryOptimizationContracts.ts`). Backend flow steps 12–13: reject
 * unknown item IDs and reject any attempt to move/reorder a fixed item.
 */
import type {
  GeminiOptimizationResponse,
  TripItemModelInput,
  TripOptimizationValidator,
  ValidationIssue,
  ValidationOutcome,
} from "../../contracts/itineraryOptimization/itineraryOptimizationContracts";

export class DefaultTripOptimizationValidator implements TripOptimizationValidator {
  validate(response: GeminiOptimizationResponse, canonicalItems: TripItemModelInput[]): ValidationOutcome {
    const issues: ValidationIssue[] = [];
    const byId = new Map(canonicalItems.map((item) => [item.itemId, item]));
    const seenChangeIds = new Set<string>();
    const seenOrderKeys = new Set<string>();

    for (const change of response.changes) {
      const canonical = byId.get(change.itemId);
      if (!canonical) {
        issues.push({ code: "unknown_item_id", itemId: change.itemId, message: `Change references unknown item ${change.itemId}.` });
        continue;
      }

      if (seenChangeIds.has(change.itemId)) {
        issues.push({ code: "duplicate_change", itemId: change.itemId, message: `Item ${change.itemId} appears more than once in changes.` });
      }
      seenChangeIds.add(change.itemId);

      if (canonical.isFixed) {
        const movedDay = change.newDay !== null && change.newDay !== change.oldDay;
        const movedOrder = change.newOrder !== null && change.newOrder !== change.oldOrder;
        if (movedDay || movedOrder || change.changeType === "move" || change.changeType === "reorder") {
          issues.push({ code: "fixed_item_moved", itemId: change.itemId, message: `Item ${change.itemId} is fixed and cannot be moved or reordered.` });
        }
      }

      if (change.newOrder !== null) {
        const key = `${change.newDay ?? canonical.date ?? "unscheduled"}:${change.newOrder}`;
        if (seenOrderKeys.has(key)) {
          issues.push({ code: "invalid_order", itemId: change.itemId, message: `Duplicate proposed order ${change.newOrder} on ${change.newDay ?? "the same day"}.` });
        }
        seenOrderKeys.add(key);
      }
    }

    for (const dayPlan of response.dayPlans) {
      for (const itemId of dayPlan.itemIds) {
        if (!byId.has(itemId)) {
          issues.push({ code: "unknown_day_plan_item_id", itemId, message: `Day plan for ${dayPlan.date} references unknown item ${itemId}.` });
        }
      }
    }

    return { ok: issues.length === 0, issues };
  }
}
