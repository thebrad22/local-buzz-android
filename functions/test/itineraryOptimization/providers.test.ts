/**
 * Pure unit tests — no emulator needed, mirrors
 * `moderationProviders.test.ts`'s `global.fetch` mocking style for the
 * Gemini provider.
 */
import { BasicOptimizationAdapter, buildBasicOptimizationResponse } from "../../src/services/itineraryOptimization/basicOptimizationAdapter";
import { DisabledItineraryOptimizationProvider } from "../../src/services/itineraryOptimization/disabledItineraryOptimizationProvider";
import { FakeItineraryOptimizationProvider } from "../../src/services/itineraryOptimization/fakeItineraryOptimizationProvider";
import { GeminiItineraryOptimizationProvider } from "../../src/services/itineraryOptimization/geminiItineraryOptimizationProvider";
import { dailyOptimizationLimitFor } from "../../src/services/itineraryOptimization/quotaService";
import type { ItineraryOptimizationProviderInput, OptimizeTripRequest, TripItemModelInput, TripRecord } from "../../src/contracts/itineraryOptimization/itineraryOptimizationContracts";

function makeRequest(overrides: Partial<OptimizeTripRequest> = {}): OptimizeTripRequest {
  return { tripId: "trip-1", pace: "balanced", transportMode: "mixed", minimizeTravel: true, ...overrides };
}

function makeTrip(): TripRecord {
  return { id: "trip-1", ownerUid: "u1", startDate: "2026-08-01", endDate: "2026-08-02", timezone: null, pace: "balanced", transportMode: "mixed", status: "active" };
}

function makeItem(overrides: Partial<TripItemModelInput> = {}): TripItemModelInput {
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

function makeInput(items: TripItemModelInput[]): ItineraryOptimizationProviderInput {
  return { request: makeRequest(), trip: makeTrip(), items };
}

describe("BasicOptimizationAdapter / buildBasicOptimizationResponse", () => {
  it("never proposes a change for a fixed item", () => {
    const items = [makeItem({ itemId: "fixed", isFixed: true, sortOrder: 0 }), makeItem({ itemId: "flex", sortOrder: 1, latitude: 41.0, longitude: -106.0 })];
    const response = buildBasicOptimizationResponse(makeInput(items));
    expect(response.changes.every((c) => c.itemId !== "fixed")).toBe(true);
  });

  it("only ever proposes changeType reorder, never a day move", () => {
    const items = [makeItem({ itemId: "a", sortOrder: 1 }), makeItem({ itemId: "b", sortOrder: 0, startTime: "09:00", endTime: "09:30" })];
    const response = buildBasicOptimizationResponse(makeInput(items));
    for (const change of response.changes) {
      expect(change.changeType).toBe("reorder");
      expect(change.oldDay).toBe(change.newDay);
    }
  });

  it("flags low_confidence when a flexible item is missing coordinates instead of guessing", () => {
    const items = [
      makeItem({ itemId: "a", sortOrder: 0, hasLocation: true }),
      makeItem({ itemId: "b", sortOrder: 1, hasLocation: false, latitude: null, longitude: null }),
    ];
    const response = buildBasicOptimizationResponse(makeInput(items));
    expect(response.warnings.some((w) => w.type === "low_confidence")).toBe(true);
  });

  it("flags unscheduled items (no date) without including them in a day plan", () => {
    const items = [makeItem({ itemId: "scheduled" }), makeItem({ itemId: "unscheduled", date: null })];
    const response = buildBasicOptimizationResponse(makeInput(items));
    expect(response.warnings.some((w) => w.type === "time" && w.itemIds.includes("unscheduled"))).toBe(true);
    expect(response.dayPlans.flatMap((d) => d.itemIds)).not.toContain("unscheduled");
  });

  it("produces a result via the provider interface with model name 'basic'", async () => {
    const result = await new BasicOptimizationAdapter().optimize(makeInput([makeItem()]));
    expect(result.status).toBe("ok");
    expect(result.modelName).toBe("basic");
  });
});

describe("FakeItineraryOptimizationProvider", () => {
  it("always succeeds and includes an illustrative alternative", async () => {
    const result = await new FakeItineraryOptimizationProvider().optimize(makeInput([makeItem()]));
    expect(result.status).toBe("ok");
    expect(result.modelName).toBe("fake-gemini");
    expect(result.response?.alternatives.length).toBeGreaterThan(0);
  });
});

describe("DisabledItineraryOptimizationProvider", () => {
  it("always reports unavailable, never throws", async () => {
    const result = await new DisabledItineraryOptimizationProvider().optimize(makeInput([makeItem()]));
    expect(result).toEqual({ status: "unavailable", modelName: "disabled", response: null });
  });
});

describe("GeminiItineraryOptimizationProvider — safe fallback", () => {
  it("reports unavailable when no API key is configured", async () => {
    const provider = new GeminiItineraryOptimizationProvider(undefined);
    const result = await provider.optimize(makeInput([makeItem()]));
    expect(result.status).toBe("unavailable");
  });

  it("reports timeout when the request is aborted", async () => {
    const provider = new GeminiItineraryOptimizationProvider("fake-key");
    const originalFetch = global.fetch;
    global.fetch = jest.fn().mockImplementation(() => {
      const error = new Error("aborted");
      error.name = "AbortError";
      return Promise.reject(error);
    });
    try {
      const result = await provider.optimize(makeInput([makeItem()]));
      expect(result.status).toBe("timeout");
    } finally {
      global.fetch = originalFetch;
    }
  });

  it("reports unavailable on a network error that isn't a timeout", async () => {
    const provider = new GeminiItineraryOptimizationProvider("fake-key");
    const originalFetch = global.fetch;
    global.fetch = jest.fn().mockRejectedValue(new Error("network down"));
    try {
      const result = await provider.optimize(makeInput([makeItem()]));
      expect(result.status).toBe("unavailable");
    } finally {
      global.fetch = originalFetch;
    }
  });

  it("reports unavailable on a non-2xx response", async () => {
    const provider = new GeminiItineraryOptimizationProvider("fake-key");
    const originalFetch = global.fetch;
    global.fetch = jest.fn().mockResolvedValue({ ok: false, status: 500 });
    try {
      const result = await provider.optimize(makeInput([makeItem()]));
      expect(result.status).toBe("unavailable");
    } finally {
      global.fetch = originalFetch;
    }
  });

  it("reports invalid_response when the body fails schema validation", async () => {
    const provider = new GeminiItineraryOptimizationProvider("fake-key");
    const originalFetch = global.fetch;
    global.fetch = jest.fn().mockResolvedValue({
      ok: true,
      json: () => ({
        candidates: [{ content: { parts: [{ text: JSON.stringify({ notTheRightShape: true }) }] } }],
      }),
    });
    try {
      const result = await provider.optimize(makeInput([makeItem()]));
      expect(result.status).toBe("invalid_response");
    } finally {
      global.fetch = originalFetch;
    }
  });

  it("reports invalid_response when the body is not valid JSON", async () => {
    const provider = new GeminiItineraryOptimizationProvider("fake-key");
    const originalFetch = global.fetch;
    global.fetch = jest.fn().mockResolvedValue({
      ok: true,
      json: () => ({ candidates: [{ content: { parts: [{ text: "not json" }] } }] }),
    });
    try {
      const result = await provider.optimize(makeInput([makeItem()]));
      expect(result.status).toBe("invalid_response");
    } finally {
      global.fetch = originalFetch;
    }
  });

  it("returns a parsed, valid response on success", async () => {
    const provider = new GeminiItineraryOptimizationProvider("fake-key");
    const wellFormed = {
      dayPlans: [{ date: "2026-08-01", itemIds: ["item-1"] }],
      changes: [],
      warnings: [],
      alternatives: [],
      summary: "No changes needed.",
      limitations: [],
    };
    const originalFetch = global.fetch;
    global.fetch = jest.fn().mockResolvedValue({
      ok: true,
      json: () => ({ candidates: [{ content: { parts: [{ text: JSON.stringify(wellFormed) }] } }] }),
    });
    try {
      const result = await provider.optimize(makeInput([makeItem()]));
      expect(result.status).toBe("ok");
      expect(result.response).toEqual(wellFormed);
    } finally {
      global.fetch = originalFetch;
    }
  });
});

describe("dailyOptimizationLimitFor", () => {
  it("gives free users 1 optimization/day", () => {
    expect(dailyOptimizationLimitFor(false)).toBe(1);
  });
  it("gives Pro users 10 optimizations/day", () => {
    expect(dailyOptimizationLimitFor(true)).toBe(10);
  });
});
