/**
 * Pure unit tests for `optimizeTripHandler` — no Firestore emulator needed
 * (`npm test`, matching `healthCheck.test.ts`/`moderationProviders.test.ts`'s
 * precedent). All Firestore-shaped data access is injected via
 * `OptimizeTripDataAccess` (see that interface's doc comment in
 * `optimizeTrip.ts` for why this handler departs from
 * `moderateBuzzMessageHandler`'s "talk to the real Admin SDK" pattern).
 */
import {
  optimizeTripHandler,
  OptimizeTripForbiddenError,
  OptimizeTripNoItemsError,
  OptimizeTripNotFoundError,
  OptimizeTripQuotaExceededError,
  OptimizeTripStaleTripError,
  OptimizeTripValidationError,
  type OptimizeTripDataAccess,
  type OptimizeTripDeps,
} from "../../src/functions/gemini/optimizeTrip";
import { BasicOptimizationAdapter } from "../../src/services/itineraryOptimization/basicOptimizationAdapter";
import { DefaultTripOptimizationValidator } from "../../src/services/itineraryOptimization/validator";
import type {
  GeminiOptimizationResponse,
  ItineraryOptimizationProvider,
  ItineraryOptimizationProviderInput,
  ItineraryOptimizationProviderResult,
  TripItemRecord,
  TripOptimizationQuotaService,
  TripRecord,
} from "../../src/contracts/itineraryOptimization/itineraryOptimizationContracts";

const OWNER_UID = "owner-uid";

function makeTrip(overrides: Partial<TripRecord> = {}): TripRecord {
  return {
    id: "trip-1",
    ownerUid: OWNER_UID,
    startDate: "2026-08-01",
    endDate: "2026-08-02",
    timezone: null,
    pace: "balanced",
    transportMode: "mixed",
    status: "active",
    ...overrides,
  };
}

function makeItem(overrides: Partial<TripItemRecord> = {}): TripItemRecord {
  return {
    id: "item-1",
    type: "custom",
    title: "Museum",
    date: "2026-08-01",
    startTime: "10:00",
    endTime: "11:00",
    venueName: "Museum",
    latitude: 40.0,
    longitude: -105.0,
    sortOrder: 0,
    isFixed: false,
    updatedAtMillis: 1_000,
    ...overrides,
  };
}

class InMemoryDataAccess implements OptimizeTripDataAccess {
  constructor(
    private readonly trip: TripRecord | null,
    private readonly items: TripItemRecord[],
    private readonly isPro = false,
  ) {}
  getTrip(): Promise<TripRecord | null> {
    return Promise.resolve(this.trip);
  }
  getTripItems(): Promise<TripItemRecord[]> {
    return Promise.resolve(this.items);
  }
  isProEntitled(): Promise<boolean> {
    return Promise.resolve(this.isPro);
  }
}

class AllowAllQuotaService implements TripOptimizationQuotaService {
  used = 0;
  checkAndConsume(_uid: string, limit: number) {
    this.used += 1;
    return Promise.resolve({ allowed: this.used <= limit, used: this.used, limit });
  }
}

class StubProvider implements ItineraryOptimizationProvider {
  calls = 0;
  constructor(private readonly result: ItineraryOptimizationProviderResult) {}
  optimize(_input: ItineraryOptimizationProviderInput): Promise<ItineraryOptimizationProviderResult> {
    this.calls += 1;
    return Promise.resolve(this.result);
  }
}

function baseRequest(overrides: Record<string, unknown> = {}) {
  return {
    tripId: "trip-1",
    pace: "balanced",
    transportMode: "mixed",
    minimizeTravel: true,
    ...overrides,
  };
}

function makeDeps(overrides: Partial<OptimizeTripDeps> = {}): OptimizeTripDeps {
  return {
    dataAccess: new InMemoryDataAccess(makeTrip(), [makeItem()]),
    quotaService: new AllowAllQuotaService(),
    validator: new DefaultTripOptimizationValidator(),
    provider: new BasicOptimizationAdapter(),
    fallbackProvider: new BasicOptimizationAdapter(),
    now: () => new Date("2026-07-24T12:00:00.000Z"),
    ...overrides,
  };
}

describe("optimizeTripHandler", () => {
  it("rejects a malformed request", async () => {
    await expect(optimizeTripHandler(OWNER_UID, { tripId: "" }, makeDeps())).rejects.toBeInstanceOf(
      OptimizeTripValidationError,
    );
  });

  it("rejects a trip that doesn't exist", async () => {
    const deps = makeDeps({ dataAccess: new InMemoryDataAccess(null, []) });
    await expect(optimizeTripHandler(OWNER_UID, baseRequest(), deps)).rejects.toBeInstanceOf(OptimizeTripNotFoundError);
  });

  it("rejects a non-owner (ownership check)", async () => {
    const deps = makeDeps({ dataAccess: new InMemoryDataAccess(makeTrip({ ownerUid: "someone-else" }), [makeItem()]) });
    await expect(optimizeTripHandler(OWNER_UID, baseRequest(), deps)).rejects.toBeInstanceOf(OptimizeTripForbiddenError);
  });

  it("rejects a trip with no items", async () => {
    const deps = makeDeps({ dataAccess: new InMemoryDataAccess(makeTrip(), []) });
    await expect(optimizeTripHandler(OWNER_UID, baseRequest(), deps)).rejects.toBeInstanceOf(OptimizeTripNoItemsError);
  });

  it("rejects a stale client items version", async () => {
    const deps = makeDeps();
    await expect(
      optimizeTripHandler(OWNER_UID, baseRequest({ clientItemsVersion: "not-the-real-version" }), deps),
    ).rejects.toBeInstanceOf(OptimizeTripStaleTripError);
  });

  it("accepts a matching client items version", async () => {
    const deps = makeDeps();
    // itemsVersion is `${itemCount}:${maxUpdatedAtMillis}` — see computeItemsVersion.
    const proposal = await optimizeTripHandler(OWNER_UID, baseRequest({ clientItemsVersion: "1:1000" }), deps);
    expect(proposal.itemsVersion).toBe("1:1000");
  });

  it("enforces the free daily quota (1/day) — a second call in the same window is rejected", async () => {
    const quotaService = new AllowAllQuotaService();
    const deps = makeDeps({ quotaService });
    await optimizeTripHandler(OWNER_UID, baseRequest(), { ...deps, quotaService });
    await expect(optimizeTripHandler(OWNER_UID, baseRequest(), { ...deps, quotaService })).rejects.toBeInstanceOf(
      OptimizeTripQuotaExceededError,
    );
  });

  it("falls back to Basic Optimization when the primary provider is unavailable", async () => {
    const primary = new StubProvider({ status: "unavailable", modelName: "gemini-2.0-flash", response: null });
    const fallback = new BasicOptimizationAdapter();
    const deps = makeDeps({ provider: primary, fallbackProvider: fallback });
    const proposal = await optimizeTripHandler(OWNER_UID, baseRequest(), deps);
    expect(proposal.usedFallback).toBe(true);
    expect(proposal.model).toBe("basic");
    expect(primary.calls).toBe(1);
  });

  it("falls back to Basic Optimization on a malformed/invalid provider response", async () => {
    const primary = new StubProvider({ status: "invalid_response", modelName: "gemini-2.0-flash", response: null });
    const deps = makeDeps({ provider: primary, fallbackProvider: new BasicOptimizationAdapter() });
    const proposal = await optimizeTripHandler(OWNER_UID, baseRequest(), deps);
    expect(proposal.usedFallback).toBe(true);
    expect(proposal.model).toBe("basic");
  });

  it("falls back to Basic Optimization when the provider references an unknown item ID", async () => {
    const badResponse: GeminiOptimizationResponse = {
      dayPlans: [{ date: "2026-08-01", itemIds: ["item-1"] }],
      changes: [
        {
          itemId: "does-not-exist",
          changeType: "reorder",
          oldDay: "2026-08-01",
          newDay: "2026-08-01",
          oldOrder: 0,
          newOrder: 1,
          reason: "test",
        },
      ],
      warnings: [],
      alternatives: [],
      summary: "test",
      limitations: [],
    };
    const primary = new StubProvider({ status: "ok", modelName: "gemini-2.0-flash", response: badResponse });
    const deps = makeDeps({ provider: primary, fallbackProvider: new BasicOptimizationAdapter() });
    const proposal = await optimizeTripHandler(OWNER_UID, baseRequest(), deps);
    expect(proposal.usedFallback).toBe(true);
    expect(proposal.model).toBe("basic");
  });

  it("falls back to Basic Optimization when the provider tries to move a fixed item", async () => {
    const fixedItem = makeItem({ id: "fixed-item", isFixed: true, sortOrder: 0 });
    const deps = makeDeps({
      dataAccess: new InMemoryDataAccess(makeTrip(), [fixedItem]),
      provider: new StubProvider({
        status: "ok",
        modelName: "gemini-2.0-flash",
        response: {
          dayPlans: [{ date: "2026-08-01", itemIds: ["fixed-item"] }],
          changes: [
            {
              itemId: "fixed-item",
              changeType: "reorder",
              oldDay: "2026-08-01",
              newDay: "2026-08-01",
              oldOrder: 0,
              newOrder: 5,
              reason: "test",
            },
          ],
          warnings: [],
          alternatives: [],
          summary: "test",
          limitations: [],
        },
      }),
      fallbackProvider: new BasicOptimizationAdapter(),
    });
    const proposal = await optimizeTripHandler(OWNER_UID, baseRequest(), deps);
    expect(proposal.usedFallback).toBe(true);
  });

  it("marks alternatives as unverified suggestions, never trusting the model's own claim", async () => {
    const deps = makeDeps({
      provider: new StubProvider({
        status: "ok",
        modelName: "gemini-2.0-flash",
        response: {
          dayPlans: [{ date: "2026-08-01", itemIds: ["item-1"] }],
          changes: [],
          warnings: [],
          alternatives: [{ forItemId: "item-1", title: "Nearby cafe", description: "An optional alternative." }],
          summary: "No changes.",
          limitations: [],
        },
      }),
    });
    const proposal = await optimizeTripHandler(OWNER_UID, baseRequest(), deps);
    expect(proposal.alternatives).toHaveLength(1);
    expect(proposal.alternatives[0]!.isUnverifiedSuggestion).toBe(true);
  });

  it("never includes secret- or credential-shaped fields on the returned proposal (safe logging/output)", async () => {
    const proposal = await optimizeTripHandler(OWNER_UID, baseRequest(), makeDeps());
    const keys = Object.keys(proposal);
    const forbidden = ["apikey", "secret", "token", "credential", "password"];
    for (const key of keys) {
      for (const bad of forbidden) {
        expect(key.toLowerCase()).not.toContain(bad);
      }
    }
  });

  it("returns quota usage metadata on the proposal", async () => {
    const proposal = await optimizeTripHandler(OWNER_UID, baseRequest(), makeDeps());
    expect(proposal.quota).toEqual({ used: 1, limit: 1 });
  });
});
