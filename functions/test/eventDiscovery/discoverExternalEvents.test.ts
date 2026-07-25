/**
 * `discoverExternalEventsHandler` touches Firestore directly (trip lookup,
 * quota, cache) the same way `recordEngagementHandler`/
 * `provisionUserProfileHandler` do, so — like those — this only needs the
 * Firestore emulator running, not a `RulesTestEnvironment`. Run via
 * `npm run test:rules` (see `jest.rules.config.js`'s `roots` addition).
 */
import { GeoPoint, Timestamp } from "firebase-admin/firestore";
import { logger } from "firebase-functions/v2";
import { firestore } from "../../src/config/firebaseAdmin";
import {
  discoverExternalEventsHandler,
  DiscoverExternalEventsForbiddenError,
  DiscoverExternalEventsMismatchError,
  DiscoverExternalEventsNotFoundError,
  DiscoverExternalEventsQuotaExceededError,
  DiscoverExternalEventsValidationError,
  type DiscoverExternalEventsProviders,
} from "../../src/functions/gemini/discoverExternalEvents";
import { computeQueryHash } from "../../src/services/eventDiscovery/eventDiscoveryCache";
import { FREE_DAILY_SEARCH_LIMIT, PRO_DAILY_SEARCH_LIMIT } from "../../src/services/eventDiscovery/eventDiscoveryQuota";
import { FakeEventExtractionProvider, FakeGroundedEventSearchProvider } from "../../src/services/eventDiscovery/fakeEventDiscoveryProviders";
import type {
  DiscoverExternalEventsRequest,
  EventExtractionProvider,
  GroundedEventSearchProvider,
  GroundedSearchResult,
  RawExtractedEvent,
} from "../../src/contracts/eventDiscovery/eventDiscoveryContracts";

const OWNER_UID = "trip-owner-uid";
const OTHER_UID = "some-other-uid";

function baseRequest(overrides: Partial<DiscoverExternalEventsRequest> = {}): Record<string, unknown> {
  return {
    tripId: "disc-trip-1",
    destinationLabel: "Denver, CO",
    destinationLatitude: 39.7392,
    destinationLongitude: -104.9903,
    destinationTimezone: "America/Denver",
    startDate: "2026-08-01",
    endDate: "2026-08-05",
    categories: [],
    freeOnly: false,
    familyFriendly: false,
    radiusMiles: 25,
    ...overrides,
  };
}

async function seedTrip(
  tripId: string,
  overrides: { ownerUid?: string; startDate?: string; endDate?: string; destinationGeo?: GeoPoint | null } = {},
) {
  await firestore
    .collection("trips")
    .doc(tripId)
    .set({
      ownerUid: overrides.ownerUid ?? OWNER_UID,
      startDate: overrides.startDate ?? "2026-08-01",
      endDate: overrides.endDate ?? "2026-08-05",
      destinationGeo: overrides.destinationGeo === undefined ? new GeoPoint(39.7392, -104.9903) : overrides.destinationGeo,
    });
}

async function deleteTripTree(tripId: string) {
  await firestore.collection("trips").doc(tripId).delete();
}

async function clearQuota(uid: string, dateKey: string) {
  await firestore.collection("aiUsage").doc(uid).collection("days").doc(dateKey).delete();
}

async function clearEntitlement(uid: string) {
  await firestore.collection("entitlements").doc(uid).delete();
}

/** Every test in this file shares a handful of destination/date/filter combos (several reuse the exact default `baseRequest()`), so the query-hash cache must be wiped between tests -- otherwise an earlier test's cached result (or an earlier test's cache.set() overwrite with an empty result) leaks into a later, unrelated test. */
async function clearAllCache() {
  const snap = await firestore.collection("externalSearchCache").get();
  await Promise.all(snap.docs.map((doc) => doc.ref.delete()));
}

function fakeProviders(overrides: Partial<DiscoverExternalEventsProviders> = {}): DiscoverExternalEventsProviders {
  return {
    searchProvider: new FakeGroundedEventSearchProvider(),
    extractionProvider: new FakeEventExtractionProvider(),
    serviceConfigured: true,
    providerName: "fake",
    modelName: null,
    ...overrides,
  };
}

const todayKey = new Date().toISOString().slice(0, 10).replace(/-/g, "");

describe("discoverExternalEventsHandler", () => {
  afterEach(async () => {
    await deleteTripTree("disc-trip-1");
    await deleteTripTree("disc-trip-2");
    await clearQuota(OWNER_UID, todayKey);
    await clearQuota(OTHER_UID, todayKey);
    await clearEntitlement(OWNER_UID);
    await clearAllCache();
  });

  it("rejects a malformed request before touching Firestore", async () => {
    await expect(
      discoverExternalEventsHandler(OWNER_UID, { tripId: "disc-trip-1" }, fakeProviders()),
    ).rejects.toBeInstanceOf(DiscoverExternalEventsValidationError);
  });

  it("rejects a request for a trip that does not exist", async () => {
    await expect(
      discoverExternalEventsHandler(OWNER_UID, baseRequest({ tripId: "no-such-trip" }), fakeProviders()),
    ).rejects.toBeInstanceOf(DiscoverExternalEventsNotFoundError);
  });

  it("rejects a request from a uid that does not own the trip", async () => {
    await seedTrip("disc-trip-1", { ownerUid: OWNER_UID });
    await expect(
      discoverExternalEventsHandler(OTHER_UID, baseRequest(), fakeProviders()),
    ).rejects.toBeInstanceOf(DiscoverExternalEventsForbiddenError);
  });

  it("rejects a search date range that falls outside the trip's own dates", async () => {
    await seedTrip("disc-trip-1", { startDate: "2026-08-10", endDate: "2026-08-15" });
    await expect(
      discoverExternalEventsHandler(OWNER_UID, baseRequest(), fakeProviders()),
    ).rejects.toBeInstanceOf(DiscoverExternalEventsMismatchError);
  });

  it("rejects a destination far from the trip's own canonical destination", async () => {
    await seedTrip("disc-trip-1", { destinationGeo: new GeoPoint(40.7128, -74.006) }); // New York
    await expect(
      // request still points at Denver -- ~1,600 miles from the trip's own NYC destination.
      discoverExternalEventsHandler(OWNER_UID, baseRequest(), fakeProviders()),
    ).rejects.toBeInstanceOf(DiscoverExternalEventsMismatchError);
  });

  it("allows a trip with no resolved destination yet (skips the geo mismatch check)", async () => {
    await seedTrip("disc-trip-1", { destinationGeo: null });
    const result = await discoverExternalEventsHandler(OWNER_UID, baseRequest(), fakeProviders());
    expect(result.status).toBe("ok");
  });

  it("returns validated candidates and consumes one quota unit on a fresh (uncached) search", async () => {
    await seedTrip("disc-trip-1");
    const result = await discoverExternalEventsHandler(OWNER_UID, baseRequest(), fakeProviders());
    expect(result.status).toBe("ok");
    expect(result.candidates.length).toBeGreaterThan(0);
    expect(result.fromCache).toBe(false);
    expect(result.quota.used).toBe(1);
    expect(result.quota.limit).toBe(FREE_DAILY_SEARCH_LIMIT);
    result.candidates.forEach((c) => {
      expect(c.sourceUrl.startsWith("https://")).toBe(true);
      expect(c.verificationStatus).not.toBe("");
    });
  });

  it("serves a second identical search (different trip, same destination/dates/filters) from cache without extra quota", async () => {
    await seedTrip("disc-trip-1");
    await seedTrip("disc-trip-2");
    const first = await discoverExternalEventsHandler(OWNER_UID, baseRequest({ tripId: "disc-trip-1" }), fakeProviders());
    const second = await discoverExternalEventsHandler(OWNER_UID, baseRequest({ tripId: "disc-trip-2" }), fakeProviders());
    expect(first.fromCache).toBe(false);
    expect(second.fromCache).toBe(true);
    expect(second.candidates).toEqual(first.candidates);
    expect(second.quota.used).toBe(1); // unchanged from the first call -- cache hits are free.
  });

  it("treats an expired cache entry as a miss and searches again", async () => {
    await seedTrip("disc-trip-1");
    const request = { ...baseRequest(), tripId: "disc-trip-1" } as unknown as DiscoverExternalEventsRequest;
    const queryHash = computeQueryHash({
      ...request,
      cacheCursor: null,
    });
    await firestore
      .collection("externalSearchCache")
      .doc(queryHash)
      .set({
        queryHash,
        destination: request.destinationLabel,
        dateRange: { start: request.startDate, end: request.endDate },
        filters: { categories: [], freeOnly: false, familyFriendly: false, radiusMiles: 25 },
        results: [],
        provider: "stale-fake",
        model: null,
        createdAt: Timestamp.fromMillis(Date.now() - 100_000),
        expiresAt: Timestamp.fromMillis(Date.now() - 1_000), // already expired
        schemaVersion: 1,
      });

    const result = await discoverExternalEventsHandler(OWNER_UID, baseRequest(), fakeProviders());
    expect(result.fromCache).toBe(false);
    expect(result.candidates.length).toBeGreaterThan(0); // a fresh search ran, not the stale empty cache entry.

    await firestore.collection("externalSearchCache").doc(queryHash).delete();
  });

  it("returns service_not_configured without consuming quota when no provider is configured", async () => {
    await seedTrip("disc-trip-1");
    const result = await discoverExternalEventsHandler(OWNER_UID, baseRequest(), fakeProviders({ serviceConfigured: false }));
    expect(result.status).toBe("service_not_configured");
    expect(result.candidates).toEqual([]);
    expect(result.quota.used).toBe(0);
  });

  it("returns an honest empty result when the search provider finds nothing (still consumes quota)", async () => {
    await seedTrip("disc-trip-1");
    const result = await discoverExternalEventsHandler(
      OWNER_UID,
      baseRequest({ destinationLabel: "NoEventsFoundVille" }),
      fakeProviders(),
    );
    expect(result.status).toBe("empty");
    expect(result.candidates).toEqual([]);
    expect(result.quota.used).toBe(1);
  });

  it("returns an empty result when extraction produces malformed/no output", async () => {
    await seedTrip("disc-trip-1");
    const brokenExtraction: EventExtractionProvider = {
      extract: (_grounded: GroundedSearchResult, _request: DiscoverExternalEventsRequest): Promise<RawExtractedEvent[]> => Promise.resolve([]),
    };
    const result = await discoverExternalEventsHandler(
      OWNER_UID,
      baseRequest(),
      fakeProviders({ extractionProvider: brokenExtraction }),
    );
    expect(result.status).toBe("empty");
  });

  it("returns partial when some extracted candidates are rejected by validation", async () => {
    await seedTrip("disc-trip-1");
    const mixedExtraction: EventExtractionProvider = {
      extract: (): Promise<RawExtractedEvent[]> =>
        Promise.resolve([
          {
            title: "Valid Event",
            description: null,
            category: "community",
            organizerName: null,
            venueName: "Some Venue",
            address: "123 Main St",
            latitude: 39.7392,
            longitude: -104.9903,
            startAt: "2026-08-02T18:00:00.000Z",
            endAt: null,
            timezone: null,
            costType: "free",
            minimumCost: null,
            maximumCost: null,
            currency: null,
            displayCost: "Free",
            ticketUrl: null,
            sourceUrl: "https://example.com/valid",
            sourceName: "Example Source",
            confidence: 0.8,
            familyFriendly: null,
            ageRestriction: null,
            cancelled: false,
          },
          {
            title: "Invalid Event (no source)",
            description: null,
            category: null,
            organizerName: null,
            venueName: null,
            address: null,
            latitude: null,
            longitude: null,
            startAt: "2026-08-02T18:00:00.000Z",
            endAt: null,
            timezone: null,
            costType: null,
            minimumCost: null,
            maximumCost: null,
            currency: null,
            displayCost: null,
            ticketUrl: null,
            sourceUrl: "",
            sourceName: "",
            confidence: 0.5,
            familyFriendly: null,
            ageRestriction: null,
            cancelled: false,
          },
        ]),
    };
    const searchProvider: GroundedEventSearchProvider = {
      search: (): Promise<GroundedSearchResult | null> =>
        Promise.resolve({ groundedText: "some text", sources: [{ url: "https://example.com/valid", title: "Example" }] }),
    };
    const result = await discoverExternalEventsHandler(
      OWNER_UID,
      baseRequest(),
      fakeProviders({ searchProvider, extractionProvider: mixedExtraction }),
    );
    expect(result.status).toBe("partial");
    expect(result.candidates).toHaveLength(1);
  });

  it("enforces the free daily quota and stops at the limit", async () => {
    await seedTrip("disc-trip-1");
    for (let i = 0; i < FREE_DAILY_SEARCH_LIMIT; i += 1) {
      // Vary the destination slightly each call so each is a distinct cache key (a real fresh search each time).
      const result = await discoverExternalEventsHandler(
        OWNER_UID,
        baseRequest({ destinationLabel: `Denver, CO (${i})` }),
        fakeProviders(),
      );
      expect(result.quota.used).toBe(i + 1);
    }
    await expect(
      discoverExternalEventsHandler(OWNER_UID, baseRequest({ destinationLabel: "Denver, CO (overflow)" }), fakeProviders()),
    ).rejects.toBeInstanceOf(DiscoverExternalEventsQuotaExceededError);
  }, 30000);

  it("grants the higher Pro daily quota when the caller has an active entitlement", async () => {
    await seedTrip("disc-trip-1");
    await firestore.collection("entitlements").doc(OWNER_UID).set({ activeEntitlements: ["pro"] });
    const result = await discoverExternalEventsHandler(OWNER_UID, baseRequest(), fakeProviders());
    expect(result.quota.limit).toBe(PRO_DAILY_SEARCH_LIMIT);
  });

  it("never logs the raw uid -- only a hashed identifier", async () => {
    await seedTrip("disc-trip-1");
    const infoSpy = jest.spyOn(logger, "info").mockImplementation(() => undefined);
    await discoverExternalEventsHandler(OWNER_UID, baseRequest(), fakeProviders());
    const loggedPayloads = infoSpy.mock.calls.map((call) => JSON.stringify(call));
    loggedPayloads.forEach((payload) => {
      expect(payload).not.toContain(OWNER_UID);
    });
    expect(infoSpy).toHaveBeenCalled();
    infoSpy.mockRestore();
  });
});
