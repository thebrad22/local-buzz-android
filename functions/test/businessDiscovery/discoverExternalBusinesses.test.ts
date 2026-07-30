/**
 * `discoverExternalBusinessesHandler` touches Firestore directly (quota,
 * cache, existing-business lookup) the same way `discoverExternalEventsHandler`
 * does, so this only needs the Firestore emulator running, not a
 * `RulesTestEnvironment`. Run via `npm run test:rules`.
 */
import { Timestamp } from "firebase-admin/firestore";
import { logger } from "firebase-functions/v2";
import { firestore } from "../../src/config/firebaseAdmin";
import {
  discoverExternalBusinessesHandler,
  DiscoverExternalBusinessesQuotaExceededError,
  DiscoverExternalBusinessesValidationError,
  type DiscoverExternalBusinessesProviders,
} from "../../src/functions/gemini/discoverExternalBusinesses";
import { computeQueryHash } from "../../src/services/businessDiscovery/businessDiscoveryCache";
import { FREE_DAILY_SEARCH_LIMIT, PRO_DAILY_SEARCH_LIMIT } from "../../src/services/businessDiscovery/businessDiscoveryQuota";
import { FakeBusinessExtractionProvider, FakeGroundedBusinessSearchProvider } from "../../src/services/businessDiscovery/fakeBusinessDiscoveryProviders";
import type {
  BusinessExtractionProvider,
  DiscoverExternalBusinessesRequest,
  GroundedBusinessSearchProvider,
  GroundedBusinessSearchResult,
  RawExtractedBusiness,
} from "../../src/contracts/businessDiscovery/businessDiscoveryContracts";

const UID = "business-discovery-uid";
const OTHER_UID = "business-discovery-other-uid";

function baseRequest(overrides: Partial<DiscoverExternalBusinessesRequest> = {}): Record<string, unknown> {
  return {
    destinationLabel: "Denver, CO",
    destinationLatitude: 39.7392,
    destinationLongitude: -104.9903,
    categories: [],
    radiusMiles: 25,
    ...overrides,
  };
}

async function clearQuota(uid: string, dateKey: string) {
  await firestore.collection("aiUsage").doc(uid).collection("days").doc(dateKey).delete();
}

async function clearEntitlement(uid: string) {
  await firestore.collection("entitlements").doc(uid).delete();
}

async function clearAllCache() {
  const snap = await firestore.collection("externalBusinessSearchCache").get();
  await Promise.all(snap.docs.map((doc) => doc.ref.delete()));
}

async function clearRegisteredBusiness(businessId: string) {
  await firestore.collection("businesses").doc(businessId).delete();
}

function fakeProviders(overrides: Partial<DiscoverExternalBusinessesProviders> = {}): DiscoverExternalBusinessesProviders {
  return {
    searchProvider: new FakeGroundedBusinessSearchProvider(),
    extractionProvider: new FakeBusinessExtractionProvider(),
    serviceConfigured: true,
    providerName: "fake",
    modelName: null,
    ...overrides,
  };
}

const todayKey = new Date().toISOString().slice(0, 10).replace(/-/g, "");

describe("discoverExternalBusinessesHandler", () => {
  afterEach(async () => {
    await clearQuota(UID, todayKey);
    await clearQuota(OTHER_UID, todayKey);
    await clearEntitlement(UID);
    await clearAllCache();
    await clearRegisteredBusiness("already-registered-cafe");
  });

  it("rejects a malformed request before touching Firestore", async () => {
    await expect(
      discoverExternalBusinessesHandler(UID, { destinationLabel: "" }, fakeProviders()),
    ).rejects.toBeInstanceOf(DiscoverExternalBusinessesValidationError);
  });

  it("returns validated candidates and consumes one quota unit on a fresh (uncached) search", async () => {
    const result = await discoverExternalBusinessesHandler(UID, baseRequest(), fakeProviders());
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

  it("serves a second identical search (different uid, same destination/radius/filters) from cache without extra quota", async () => {
    const first = await discoverExternalBusinessesHandler(UID, baseRequest(), fakeProviders());
    const second = await discoverExternalBusinessesHandler(OTHER_UID, baseRequest(), fakeProviders());
    expect(first.fromCache).toBe(false);
    expect(second.fromCache).toBe(true);
    expect(second.candidates).toEqual(first.candidates);
    expect(second.quota.used).toBe(0); // OTHER_UID's own quota is untouched by a cache hit.
    await clearQuota(OTHER_UID, todayKey);
  });

  it("treats an expired cache entry as a miss and searches again", async () => {
    const request = baseRequest() as unknown as DiscoverExternalBusinessesRequest;
    const queryHash = computeQueryHash({ ...request, cacheCursor: null });
    await firestore
      .collection("externalBusinessSearchCache")
      .doc(queryHash)
      .set({
        queryHash,
        destination: request.destinationLabel,
        filters: { categories: [], radiusMiles: 25 },
        results: [],
        provider: "stale-fake",
        model: null,
        createdAt: Timestamp.fromMillis(Date.now() - 100_000),
        expiresAt: Timestamp.fromMillis(Date.now() - 1_000), // already expired
        schemaVersion: 1,
      });

    const result = await discoverExternalBusinessesHandler(UID, baseRequest(), fakeProviders());
    expect(result.fromCache).toBe(false);
    expect(result.candidates.length).toBeGreaterThan(0); // a fresh search ran, not the stale empty cache entry.

    await firestore.collection("externalBusinessSearchCache").doc(queryHash).delete();
  });

  it("returns service_not_configured without consuming quota when no provider is configured", async () => {
    const result = await discoverExternalBusinessesHandler(UID, baseRequest(), fakeProviders({ serviceConfigured: false }));
    expect(result.status).toBe("service_not_configured");
    expect(result.candidates).toEqual([]);
    expect(result.quota.used).toBe(0);
  });

  it("returns an honest empty result when the search provider finds nothing (still consumes quota)", async () => {
    const result = await discoverExternalBusinessesHandler(
      UID,
      baseRequest({ destinationLabel: "NoBusinessesFoundVille" }),
      fakeProviders(),
    );
    expect(result.status).toBe("empty");
    expect(result.candidates).toEqual([]);
    expect(result.quota.used).toBe(1);
  });

  it("returns partial when some extracted candidates are rejected by validation", async () => {
    const mixedExtraction: BusinessExtractionProvider = {
      extract: (): Promise<RawExtractedBusiness[]> =>
        Promise.resolve([
          {
            name: "Valid Business",
            description: null,
            category: "cafe",
            address: "123 Main St",
            latitude: 39.7392,
            longitude: -104.9903,
            phone: null,
            email: null,
            websiteUrl: null,
            sourceUrl: "https://example.com/valid",
            sourceName: "Example Source",
            confidence: 0.8,
            permanentlyClosed: false,
          },
          {
            name: "Invalid Business (no source)",
            description: null,
            category: null,
            address: null,
            latitude: null,
            longitude: null,
            phone: null,
            email: null,
            websiteUrl: null,
            sourceUrl: "",
            sourceName: "",
            confidence: 0.5,
            permanentlyClosed: false,
          },
        ]),
    };
    const searchProvider: GroundedBusinessSearchProvider = {
      search: (): Promise<GroundedBusinessSearchResult | null> =>
        Promise.resolve({ groundedText: "some text", sources: [{ url: "https://example.com/valid", title: "Example" }] }),
    };
    const result = await discoverExternalBusinessesHandler(
      UID,
      baseRequest(),
      fakeProviders({ searchProvider, extractionProvider: mixedExtraction }),
    );
    expect(result.status).toBe("partial");
    expect(result.candidates).toHaveLength(1);
  });

  it("excludes a candidate that matches an already-registered active business", async () => {
    await firestore.collection("businesses").doc("already-registered-cafe").set({
      name: "Main Street Cafe",
      normalizedName: "main street cafe",
      status: "active",
      geo: { latitude: 39.7392, longitude: -104.9903 },
    });
    // The fake extraction provider's own deterministic output includes a "Main Street Cafe" at the destination coordinates.
    const result = await discoverExternalBusinessesHandler(UID, baseRequest(), fakeProviders());
    expect(result.candidates.some((c) => c.name === "Main Street Cafe")).toBe(false);
    expect(result.status).toBe("partial");
  });

  it("enforces the free daily quota and stops at the limit", async () => {
    for (let i = 0; i < FREE_DAILY_SEARCH_LIMIT; i += 1) {
      // Vary the destination slightly each call so each is a distinct cache key (a real fresh search each time).
      const result = await discoverExternalBusinessesHandler(
        UID,
        baseRequest({ destinationLabel: `Denver, CO (${i})` }),
        fakeProviders(),
      );
      expect(result.quota.used).toBe(i + 1);
    }
    await expect(
      discoverExternalBusinessesHandler(UID, baseRequest({ destinationLabel: "Denver, CO (overflow)" }), fakeProviders()),
    ).rejects.toBeInstanceOf(DiscoverExternalBusinessesQuotaExceededError);
  }, 30000);

  it("grants the higher Pro daily quota when the caller has an active entitlement", async () => {
    await firestore.collection("entitlements").doc(UID).set({ activeEntitlements: ["pro"] });
    const result = await discoverExternalBusinessesHandler(UID, baseRequest(), fakeProviders());
    expect(result.quota.limit).toBe(PRO_DAILY_SEARCH_LIMIT);
  });

  it("tracks its own quota independently of event discovery's searchCount field", async () => {
    await firestore.collection("aiUsage").doc(UID).collection("days").doc(todayKey).set({ searchCount: 3 });
    const result = await discoverExternalBusinessesHandler(UID, baseRequest(), fakeProviders());
    expect(result.quota.used).toBe(1);
  });

  it("never logs the raw uid -- only a hashed identifier", async () => {
    const infoSpy = jest.spyOn(logger, "info").mockImplementation(() => undefined);
    await discoverExternalBusinessesHandler(UID, baseRequest(), fakeProviders());
    const loggedPayloads = infoSpy.mock.calls.map((call) => JSON.stringify(call));
    loggedPayloads.forEach((payload) => {
      expect(payload).not.toContain(UID);
    });
    expect(infoSpy).toHaveBeenCalled();
    infoSpy.mockRestore();
  });
});
