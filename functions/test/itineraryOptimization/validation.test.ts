import { DefaultTripOptimizationValidator } from "../../src/services/itineraryOptimization/validator";
import {
  GeminiOptimizationResponseSchema,
  OptimizeTripRequestSchema,
  type GeminiOptimizationResponse,
  type TripItemModelInput,
} from "../../src/contracts/itineraryOptimization/itineraryOptimizationContracts";

function item(overrides: Partial<TripItemModelInput> = {}): TripItemModelInput {
  return {
    itemId: "item-1",
    title: "Museum",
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

function response(overrides: Partial<GeminiOptimizationResponse> = {}): GeminiOptimizationResponse {
  return {
    dayPlans: [],
    changes: [],
    warnings: [],
    alternatives: [],
    summary: "test",
    limitations: [],
    ...overrides,
  };
}

describe("DefaultTripOptimizationValidator", () => {
  const validator = new DefaultTripOptimizationValidator();

  it("accepts a response with no issues", () => {
    const outcome = validator.validate(response(), [item()]);
    expect(outcome.ok).toBe(true);
    expect(outcome.issues).toHaveLength(0);
  });

  it("rejects an unknown item ID in changes", () => {
    const outcome = validator.validate(
      response({
        changes: [{ itemId: "ghost", changeType: "reorder", oldDay: null, newDay: null, oldOrder: 0, newOrder: 1, reason: "x" }],
      }),
      [item()],
    );
    expect(outcome.ok).toBe(false);
    expect(outcome.issues.map((i) => i.code)).toContain("unknown_item_id");
  });

  it("rejects an unknown item ID in a day plan", () => {
    const outcome = validator.validate(response({ dayPlans: [{ date: "2026-08-01", itemIds: ["ghost"] }] }), [item()]);
    expect(outcome.ok).toBe(false);
    expect(outcome.issues.map((i) => i.code)).toContain("unknown_day_plan_item_id");
  });

  it("rejects a duplicate change for the same item", () => {
    const change = { itemId: "item-1", changeType: "reorder" as const, oldDay: "2026-08-01", newDay: "2026-08-01", oldOrder: 0, newOrder: 1, reason: "x" };
    const outcome = validator.validate(response({ changes: [change, { ...change, newOrder: 2 }] }), [item()]);
    expect(outcome.ok).toBe(false);
    expect(outcome.issues.map((i) => i.code)).toContain("duplicate_change");
  });

  it("rejects moving a fixed item", () => {
    const outcome = validator.validate(
      response({
        changes: [{ itemId: "item-1", changeType: "reorder", oldDay: "2026-08-01", newDay: "2026-08-01", oldOrder: 0, newOrder: 5, reason: "x" }],
      }),
      [item({ isFixed: true })],
    );
    expect(outcome.ok).toBe(false);
    expect(outcome.issues.map((i) => i.code)).toContain("fixed_item_moved");
  });

  it("rejects a day-move for a fixed item even without changeType move", () => {
    const outcome = validator.validate(
      response({
        changes: [{ itemId: "item-1", changeType: "keep", oldDay: "2026-08-01", newDay: "2026-08-02", oldOrder: 0, newOrder: 0, reason: "x" }],
      }),
      [item({ isFixed: true })],
    );
    expect(outcome.ok).toBe(false);
    expect(outcome.issues.map((i) => i.code)).toContain("fixed_item_moved");
  });

  it("allows keep/suggest_removal/suggest_alternative on a flexible item without flagging fixed_item_moved", () => {
    const outcome = validator.validate(
      response({
        changes: [{ itemId: "item-1", changeType: "suggest_removal", oldDay: "2026-08-01", newDay: "2026-08-01", oldOrder: 0, newOrder: 0, reason: "x" }],
      }),
      [item({ isFixed: false })],
    );
    expect(outcome.ok).toBe(true);
  });

  it("rejects two changes proposing the same order on the same day", () => {
    const outcome = validator.validate(
      response({
        changes: [
          { itemId: "item-1", changeType: "reorder", oldDay: "2026-08-01", newDay: "2026-08-01", oldOrder: 0, newOrder: 3, reason: "x" },
          { itemId: "item-2", changeType: "reorder", oldDay: "2026-08-01", newDay: "2026-08-01", oldOrder: 1, newOrder: 3, reason: "y" },
        ],
      }),
      [item({ itemId: "item-1" }), item({ itemId: "item-2" })],
    );
    expect(outcome.ok).toBe(false);
    expect(outcome.issues.map((i) => i.code)).toContain("invalid_order");
  });
});

describe("GeminiOptimizationResponseSchema — strict, so factual fields can never sneak in", () => {
  const validChange = { itemId: "item-1", changeType: "reorder", oldDay: "2026-08-01", newDay: "2026-08-01", oldOrder: 0, newOrder: 1, reason: "x" };
  const validResponse = { dayPlans: [], changes: [validChange], warnings: [], alternatives: [], summary: "x", limitations: [] };

  it("accepts a well-formed response", () => {
    expect(GeminiOptimizationResponseSchema.safeParse(validResponse).success).toBe(true);
  });

  it("rejects a change that attempts to add a date field (altered date)", () => {
    const tampered = { ...validResponse, changes: [{ ...validChange, date: "2099-01-01" }] };
    expect(GeminiOptimizationResponseSchema.safeParse(tampered).success).toBe(false);
  });

  it("rejects a change that attempts to add a startTime field (altered time)", () => {
    const tampered = { ...validResponse, changes: [{ ...validChange, startTime: "23:59" }] };
    expect(GeminiOptimizationResponseSchema.safeParse(tampered).success).toBe(false);
  });

  it("rejects a change that attempts to add an address field (altered address)", () => {
    const tampered = { ...validResponse, changes: [{ ...validChange, address: "123 Fake St" }] };
    expect(GeminiOptimizationResponseSchema.safeParse(tampered).success).toBe(false);
  });

  it("rejects a change that attempts to add a price field (altered price)", () => {
    const tampered = { ...validResponse, changes: [{ ...validChange, price: 0 }] };
    expect(GeminiOptimizationResponseSchema.safeParse(tampered).success).toBe(false);
  });

  it("rejects an invalid changeType", () => {
    const tampered = { ...validResponse, changes: [{ ...validChange, changeType: "delete_permanently" }] };
    expect(GeminiOptimizationResponseSchema.safeParse(tampered).success).toBe(false);
  });

  it("rejects a malformed date shape in a day plan", () => {
    const tampered = { ...validResponse, dayPlans: [{ date: "not-a-date", itemIds: [] }] };
    expect(GeminiOptimizationResponseSchema.safeParse(tampered).success).toBe(false);
  });
});

describe("OptimizeTripRequestSchema", () => {
  it("accepts a minimal well-formed request", () => {
    expect(
      OptimizeTripRequestSchema.safeParse({ tripId: "trip-1", pace: "balanced", transportMode: "mixed", minimizeTravel: true }).success,
    ).toBe(true);
  });

  it("rejects an unknown pace value", () => {
    expect(
      OptimizeTripRequestSchema.safeParse({ tripId: "trip-1", pace: "warp-speed", transportMode: "mixed", minimizeTravel: true }).success,
    ).toBe(false);
  });

  it("rejects an empty tripId", () => {
    expect(
      OptimizeTripRequestSchema.safeParse({ tripId: "", pace: "balanced", transportMode: "mixed", minimizeTravel: true }).success,
    ).toBe(false);
  });

  it("rejects additionalSafeConstraints beyond the length cap", () => {
    expect(
      OptimizeTripRequestSchema.safeParse({
        tripId: "trip-1",
        pace: "balanced",
        transportMode: "mixed",
        minimizeTravel: true,
        additionalSafeConstraints: "x".repeat(501),
      }).success,
    ).toBe(false);
  });
});
