/**
 * Pure unit tests — no emulator needed. Covers the provider layer directly:
 * the Gemini providers' safe-fallback behavior with no API key, the fake
 * providers' deterministic behavior, and the disabled providers' honest
 * "nothing available" behavior. Mirrors `eventDiscovery/providers.test.ts`.
 */
import { GeminiGroundedBusinessSearchProvider } from "../../src/services/businessDiscovery/geminiGroundedSearchProvider";
import { GeminiBusinessExtractionProvider } from "../../src/services/businessDiscovery/geminiExtractionProvider";
import { FakeGroundedBusinessSearchProvider, FakeBusinessExtractionProvider } from "../../src/services/businessDiscovery/fakeBusinessDiscoveryProviders";
import {
  DisabledGroundedBusinessSearchProvider,
  DisabledBusinessExtractionProvider,
} from "../../src/services/businessDiscovery/disabledBusinessDiscoveryProviders";
import type { DiscoverExternalBusinessesRequest, GroundedSearchResult } from "../../src/contracts/businessDiscovery/businessDiscoveryContracts";

const REQUEST: DiscoverExternalBusinessesRequest = {
  centerLat: 30.2672,
  centerLng: -97.7431,
  radiusMiles: 25,
  category: null,
  cacheCursor: null,
};

describe("GeminiGroundedBusinessSearchProvider — safe fallback", () => {
  it("returns null when no API key is configured (never fabricates a result)", async () => {
    const provider = new GeminiGroundedBusinessSearchProvider(undefined);
    const result = await provider.search(REQUEST);
    expect(result).toBeNull();
  });
});

describe("GeminiBusinessExtractionProvider — safe fallback", () => {
  it("returns an empty array when no API key is configured", async () => {
    const provider = new GeminiBusinessExtractionProvider(undefined);
    const grounded: GroundedSearchResult = { groundedText: "some text", sources: [] };
    const result = await provider.extract(grounded, REQUEST);
    expect(result).toEqual([]);
  });
});

describe("DisabledGroundedBusinessSearchProvider / DisabledBusinessExtractionProvider", () => {
  it("always report nothing available, never a fabricated result", async () => {
    const search = await new DisabledGroundedBusinessSearchProvider().search(REQUEST);
    expect(search).toBeNull();
    const grounded: GroundedSearchResult = { groundedText: "x", sources: [{ url: "https://example.com", title: "x" }] };
    const extracted = await new DisabledBusinessExtractionProvider().extract(grounded, REQUEST);
    expect(extracted).toEqual([]);
  });
});

describe("FakeGroundedBusinessSearchProvider / FakeBusinessExtractionProvider", () => {
  it("deterministically returns grounded results with real http(s) sources", async () => {
    const searchProvider = new FakeGroundedBusinessSearchProvider();
    const grounded = await searchProvider.search(REQUEST);
    expect(grounded).not.toBeNull();
    expect(grounded?.sources.length).toBeGreaterThan(0);
    grounded?.sources.forEach((s) => expect(s.url.startsWith("https://")).toBe(true));
  });

  it("returns null grounded results for the (0,0) empty-result sentinel center", async () => {
    const searchProvider = new FakeGroundedBusinessSearchProvider();
    const grounded = await searchProvider.search({ ...REQUEST, centerLat: 0, centerLng: 0 });
    expect(grounded).toBeNull();
  });

  it("extracts a deterministic, non-empty candidate list with real sources", async () => {
    const searchProvider = new FakeGroundedBusinessSearchProvider();
    const extractionProvider = new FakeBusinessExtractionProvider();
    const grounded = await searchProvider.search(REQUEST);
    const businesses = await extractionProvider.extract(grounded!, REQUEST);
    expect(businesses.length).toBeGreaterThan(0);
    businesses.forEach((b) => {
      expect(b.sourceUrl.startsWith("https://")).toBe(true);
      expect(b.name.length).toBeGreaterThan(0);
    });
  });

  it("respects a requested category in its own deterministic output where applicable", async () => {
    const extractionProvider = new FakeBusinessExtractionProvider();
    const grounded: GroundedSearchResult = { groundedText: "x", sources: [{ url: "https://example.com", title: "x" }] };
    const businesses = await extractionProvider.extract(grounded, { ...REQUEST, category: "sports" });
    expect(businesses.some((b) => b.category === "sports")).toBe(true);
  });

  it("returns an empty array when given no grounded sources", async () => {
    const extractionProvider = new FakeBusinessExtractionProvider();
    const grounded: GroundedSearchResult = { groundedText: "", sources: [] };
    const businesses = await extractionProvider.extract(grounded, REQUEST);
    expect(businesses).toEqual([]);
  });
});
