/**
 * `discoverExternalBusinessesHandler` touches Firestore directly (quota,
 * cache, and the `businesses` upsert itself), so — like
 * `discoverExternalEventsHandler` — this only needs the Firestore emulator
 * running, not a `RulesTestEnvironment`. Run via `npm run test:rules`.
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
  GroundedSearchResult,
  RawExtractedBusiness,
} from "../../src/contracts/businessDiscovery/businessDiscoveryContracts";

const UID = "business-search-uid";
const OTHER_UID = "other-business-search-uid";

function baseRequest(overrides: Partial<DiscoverExternalBusinessesRequest> = {}): Record<string, unknown> {
  return {
    centerLat: 39.7392,
    centerLng: -104.9903,
    radiusMiles: 25,
    category: null,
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

async function clearDiscoveredBusinesses() {
  const snap = await firestore.collection("businesses").where("sourceType", "==", "external_discovered").get();
  await Promise.all(snap.docs.map((doc) => doc.ref.delete()));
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
    await clearDiscoveredBusinesses();
  });

  it("rejects a malformed request before touching Firestore", async () => {
    await expect(
      discoverExternalBusinessesHandler(UID, { centerLat: "not-a-number" }, fakeProviders()),
    ).rejects.toBeInstanceOf(DiscoverExternalBusinessesValidationError);
  });

  it("upserts validated candidates as unclaimed businesses and consumes one quota unit on a fresh search", async () => {
    const result = await discoverExternalBusinessesHandler(UID, baseRequest(), fakeProviders());
    expect(result.status).toBe("ok");
    expect(result.newCount).toBeGreaterThan(0);
    expect(result.fromCache).toBe(false);
    expect(result.quota.used).toBe(1);
    expect(result.quota.limit).toBe(FREE_DAILY_SEARCH_LIMIT);

    const snap = await firestore.collection("businesses").where("sourceType", "==", "external_discovered").get();
    expect(snap.size).toBe(result.newCount);
    snap.docs.forEach((doc) => {
      const data = doc.data();
      expect(data.status).toBe("unclaimed");
      expect(data.ownerUid).toBe("");
      expect(data.managerUids).toEqual([]);
      expect(data.verificationStatus).toBe("unverified");
      expect(typeof data.geohash === "string" || data.geohash === null).toBe(true);
    });
  });

  it("re-running the same search does not create duplicate businesses (dedup on write)", async () => {
    const first = await discoverExternalBusinessesHandler(UID, baseRequest({ radiusMiles: 30 }), fakeProviders());
    // Different radius so it's a fresh, distinct search (uncached), but same center -- exercises the businessUpsert dedup, not the query cache.
    const second = await discoverExternalBusinessesHandler(UID, baseRequest({ radiusMiles: 31 }), fakeProviders());
    expect(first.newCount).toBeGreaterThan(0);
    expect(second.newCount).toBe(0); // same businesses, already on file -- upserted (matched), not created again.
    expect(second.upsertedCount).toBe(first.newCount);

    const snap = await firestore.collection("businesses").where("sourceType", "==", "external_discovered").get();
    expect(snap.size).toBe(first.newCount);
  });

  it("never resets an already-claimed business back to unclaimed on re-search", async () => {
    await discoverExternalBusinessesHandler(UID, baseRequest({ radiusMiles: 32 }), fakeProviders());
    const snap = await firestore.collection("businesses").where("sourceType", "==", "external_discovered").get();
    const firstDoc = snap.docs[0];
    expect(firstDoc).toBeDefined();
    await firstDoc!.ref.update({ ownerUid: "claimer-1", status: "draft" });

    await discoverExternalBusinessesHandler(UID, baseRequest({ radiusMiles: 33 }), fakeProviders());

    const reloaded = await firestore.collection("businesses").doc(firstDoc!.id).get();
    expect(reloaded.data()?.status).toBe("draft");
    expect(reloaded.data()?.ownerUid).toBe("claimer-1");
  });

  it("serves a second identical search from cache without extra quota or a second upsert pass creating dupes", async () => {
    const first = await discoverExternalBusinessesHandler(UID, baseRequest({ radiusMiles: 34 }), fakeProviders());
    const second = await discoverExternalBusinessesHandler(UID, baseRequest({ radiusMiles: 34 }), fakeProviders());
    expect(first.fromCache).toBe(false);
    expect(second.fromCache).toBe(true);
    expect(second.quota.used).toBe(1); // unchanged from the first call -- cache hits are free.
    expect(second.newCount).toBe(0); // already on file from the first (uncached) call.
  });

  it("treats an expired cache entry as a miss and searches again", async () => {
    const request = { ...baseRequest({ radiusMiles: 35 }) } as unknown as DiscoverExternalBusinessesRequest;
    const queryHash = computeQueryHash(request);
    await firestore
      .collection("externalBusinessSearchCache")
      .doc(queryHash)
      .set({
        queryHash,
        center: { latitude: request.centerLat, longitude: request.centerLng },
        radiusMiles: request.radiusMiles,
        category: null,
        results: [],
        provider: "stale-fake",
        model: null,
        createdAt: Timestamp.fromMillis(Date.now() - 100_000),
        expiresAt: Timestamp.fromMillis(Date.now() - 1_000), // already expired
        schemaVersion: 1,
      });

    const result = await discoverExternalBusinessesHandler(UID, baseRequest({ radiusMiles: 35 }), fakeProviders());
    expect(result.fromCache).toBe(false);
    expect(result.newCount).toBeGreaterThan(0); // a fresh search ran, not the stale empty cache entry.
  });

  it("returns service_not_configured without consuming quota when no provider is configured", async () => {
    const result = await discoverExternalBusinessesHandler(UID, baseRequest({ radiusMiles: 36 }), fakeProviders({ serviceConfigured: false }));
    expect(result.status).toBe("service_not_configured");
    expect(result.newCount).toBe(0);
    expect(result.quota.used).toBe(0);
  });

  it("returns an honest empty result when the search provider finds nothing (still consumes quota)", async () => {
    // (0, 0) is the fake providers' empty-result sentinel.
    const result = await discoverExternalBusinessesHandler(UID, baseRequest({ centerLat: 0, centerLng: 0 }), fakeProviders());
    expect(result.status).toBe("empty");
    expect(result.newCount).toBe(0);
    expect(result.quota.used).toBe(1);
  });

  it("returns partial when some extracted candidates are rejected by validation", async () => {
    const mixedExtraction: BusinessExtractionProvider = {
      extract: (): Promise<RawExtractedBusiness[]> =>
        Promise.resolve([
          {
            name: "Valid Business",
            category: "food",
            description: null,
            address: "123 Main St",
            latitude: 39.7392,
            longitude: -104.9903,
            phone: null,
            websiteUrl: null,
            sourceUrl: "https://example.com/valid",
            sourceName: "Example Source",
            confidence: 0.8,
            permanentlyClosed: false,
          },
          {
            name: "Invalid Business (no source)",
            category: null,
            description: null,
            address: null,
            latitude: null,
            longitude: null,
            phone: null,
            websiteUrl: null,
            sourceUrl: "",
            sourceName: "",
            confidence: 0.5,
            permanentlyClosed: false,
          },
        ]),
    };
    const searchProvider: GroundedBusinessSearchProvider = {
      search: (): Promise<GroundedSearchResult | null> =>
        Promise.resolve({ groundedText: "some text", sources: [{ url: "https://example.com/valid", title: "Example" }] }),
    };
    const result = await discoverExternalBusinessesHandler(
      UID,
      baseRequest({ radiusMiles: 37 }),
      fakeProviders({ searchProvider, extractionProvider: mixedExtraction }),
    );
    expect(result.status).toBe("partial");
    expect(result.newCount).toBe(1);
  });

  it("enforces the free daily quota and stops at the limit", async () => {
    for (let i = 0; i < FREE_DAILY_SEARCH_LIMIT; i += 1) {
      const result = await discoverExternalBusinessesHandler(UID, baseRequest({ radiusMiles: 40 + i }), fakeProviders());
      expect(result.quota.used).toBe(i + 1);
    }
    await expect(
      discoverExternalBusinessesHandler(UID, baseRequest({ radiusMiles: 99 }), fakeProviders()),
    ).rejects.toBeInstanceOf(DiscoverExternalBusinessesQuotaExceededError);
  }, 30000);

  it("grants the higher Pro daily quota when the caller has an active entitlement", async () => {
    await firestore.collection("entitlements").doc(UID).set({ activeEntitlements: ["pro"] });
    const result = await discoverExternalBusinessesHandler(UID, baseRequest({ radiusMiles: 41 }), fakeProviders());
    expect(result.quota.limit).toBe(PRO_DAILY_SEARCH_LIMIT);
  });

  it("never logs the raw uid -- only a hashed identifier", async () => {
    const infoSpy = jest.spyOn(logger, "info").mockImplementation(() => undefined);
    await discoverExternalBusinessesHandler(UID, baseRequest({ radiusMiles: 42 }), fakeProviders());
    const loggedPayloads = infoSpy.mock.calls.map((call) => JSON.stringify(call));
    loggedPayloads.forEach((payload) => {
      expect(payload).not.toContain(UID);
    });
    expect(infoSpy).toHaveBeenCalled();
    infoSpy.mockRestore();
  });
});
