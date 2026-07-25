import { computeConflictWarnings, computeDistanceWarnings } from "../../src/services/itineraryOptimization/conflictCheck";
import type { GeminiDayPlan, TripItemModelInput } from "../../src/contracts/itineraryOptimization/itineraryOptimizationContracts";

function item(overrides: Partial<TripItemModelInput> = {}): TripItemModelInput {
  return {
    itemId: "item-1",
    title: "Item",
    date: "2026-08-01",
    startTime: "10:00",
    endTime: "11:00",
    isFixed: false,
    hasLocation: true,
    latitude: 40.0,
    longitude: -105.0,
    sortOrder: 0,
    ...overrides,
  };
}

describe("computeConflictWarnings", () => {
  it("returns no warnings when nothing overlaps", () => {
    const items = [item({ itemId: "a", startTime: "09:00", endTime: "10:00" }), item({ itemId: "b", startTime: "10:00", endTime: "11:00" })];
    const dayPlans: GeminiDayPlan[] = [{ date: "2026-08-01", itemIds: ["a", "b"] }];
    expect(computeConflictWarnings(items, dayPlans)).toHaveLength(0);
  });

  it("flags an overlap that remains on the same proposed day as conflict_remaining", () => {
    const items = [item({ itemId: "a", startTime: "09:00", endTime: "11:00" }), item({ itemId: "b", startTime: "10:00", endTime: "12:00" })];
    const dayPlans: GeminiDayPlan[] = [{ date: "2026-08-01", itemIds: ["a", "b"] }];
    const warnings = computeConflictWarnings(items, dayPlans);
    expect(warnings).toHaveLength(1);
    expect(warnings[0]!.type).toBe("conflict_remaining");
    expect(warnings[0]!.itemIds.sort()).toEqual(["a", "b"]);
  });

  it("marks a conflict resolved when the proposal moves one item to a different day", () => {
    const items = [item({ itemId: "a", startTime: "09:00", endTime: "11:00" }), item({ itemId: "b", startTime: "10:00", endTime: "12:00" })];
    const dayPlans: GeminiDayPlan[] = [
      { date: "2026-08-01", itemIds: ["a"] },
      { date: "2026-08-02", itemIds: ["b"] },
    ];
    const warnings = computeConflictWarnings(items, dayPlans);
    expect(warnings).toHaveLength(1);
    expect(warnings[0]!.type).toBe("conflict_resolved");
  });

  it("labels an overlap between two fixed items distinctly", () => {
    const items = [
      item({ itemId: "a", startTime: "09:00", endTime: "11:00", isFixed: true }),
      item({ itemId: "b", startTime: "10:00", endTime: "12:00", isFixed: true }),
    ];
    const dayPlans: GeminiDayPlan[] = [{ date: "2026-08-01", itemIds: ["a", "b"] }];
    const warnings = computeConflictWarnings(items, dayPlans);
    expect(warnings[0]!.message).toMatch(/fixed/i);
  });
});

describe("computeDistanceWarnings", () => {
  it("does not warn for nearby consecutive items", () => {
    const items = [item({ itemId: "a", latitude: 40.0, longitude: -105.0 }), item({ itemId: "b", latitude: 40.001, longitude: -105.001 })];
    const dayPlans: GeminiDayPlan[] = [{ date: "2026-08-01", itemIds: ["a", "b"] }];
    expect(computeDistanceWarnings(items, dayPlans)).toHaveLength(0);
  });

  it("warns when consecutive items are far apart, and never invents a travel duration", () => {
    // Denver (~40.0, -105.0) vs Boulder (~40.0, -105.3) is a real ~20mi gap.
    const items = [item({ itemId: "a", latitude: 39.7392, longitude: -104.9903 }), item({ itemId: "b", latitude: 40.015, longitude: -105.2705 })];
    const dayPlans: GeminiDayPlan[] = [{ date: "2026-08-01", itemIds: ["a", "b"] }];
    const warnings = computeDistanceWarnings(items, dayPlans);
    expect(warnings).toHaveLength(1);
    expect(warnings[0]!.type).toBe("distance");
    expect(warnings[0]!.message.toLowerCase()).toContain("unknown");
    expect(warnings[0]!.message).not.toMatch(/\d+\s*(min|hour|hr)/i);
  });

  it("skips a pair where either item is missing coordinates rather than guessing", () => {
    const items = [item({ itemId: "a", hasLocation: false, latitude: null, longitude: null }), item({ itemId: "b" })];
    const dayPlans: GeminiDayPlan[] = [{ date: "2026-08-01", itemIds: ["a", "b"] }];
    expect(computeDistanceWarnings(items, dayPlans)).toHaveLength(0);
  });
});
