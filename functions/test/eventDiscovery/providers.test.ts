/**
 * Pure unit tests — no emulator needed. Covers the provider layer directly:
 * the Gemini providers' safe-fallback behavior with no API key (so this
 * feature compiles and tests run with zero Gemini key configured, per this
 * chunk's brief), the fake providers' deterministic behavior, and the
 * disabled providers' honest "nothing available" behavior.
 */
import { GeminiGroundedEventSearchProvider } from "../../src/services/eventDiscovery/geminiGroundedSearchProvider";
import { GeminiEventExtractionProvider } from "../../src/services/eventDiscovery/geminiExtractionProvider";
import { FakeGroundedEventSearchProvider, FakeEventExtractionProvider } from "../../src/services/eventDiscovery/fakeEventDiscoveryProviders";
import {
  DisabledGroundedEventSearchProvider,
  DisabledEventExtractionProvider,
} from "../../src/services/eventDiscovery/disabledEventDiscoveryProviders";
import type { DiscoverExternalEventsRequest, GroundedSearchResult } from "../../src/contracts/eventDiscovery/eventDiscoveryContracts";

const REQUEST: DiscoverExternalEventsRequest = {
  tripId: "trip-1",
  destinationLabel: "Austin, TX",
  destinationLatitude: 30.2672,
  destinationLongitude: -97.7431,
  destinationTimezone: "America/Chicago",
  startDate: "2026-09-01",
  endDate: "2026-09-05",
  categories: [],
  freeOnly: false,
  familyFriendly: false,
  radiusMiles: 25,
  cacheCursor: null,
};

describe("GeminiGroundedEventSearchProvider — safe fallback", () => {
  it("returns null when no API key is configured (never fabricates a result)", async () => {
    const provider = new GeminiGroundedEventSearchProvider(undefined);
    const result = await provider.search(REQUEST);
    expect(result).toBeNull();
  });
});

describe("GeminiEventExtractionProvider — safe fallback", () => {
  it("returns an empty array when no API key is configured", async () => {
    const provider = new GeminiEventExtractionProvider(undefined);
    const grounded: GroundedSearchResult = { groundedText: "some text", sources: [] };
    const result = await provider.extract(grounded, REQUEST);
    expect(result).toEqual([]);
  });
});

describe("DisabledGroundedEventSearchProvider / DisabledEventExtractionProvider", () => {
  it("always report nothing available, never a fabricated result", async () => {
    const search = await new DisabledGroundedEventSearchProvider().search(REQUEST);
    expect(search).toBeNull();
    const grounded: GroundedSearchResult = { groundedText: "x", sources: [{ url: "https://example.com", title: "x" }] };
    const extracted = await new DisabledEventExtractionProvider().extract(grounded, REQUEST);
    expect(extracted).toEqual([]);
  });
});

describe("FakeGroundedEventSearchProvider / FakeEventExtractionProvider", () => {
  it("deterministically returns grounded results with real http(s) sources", async () => {
    const searchProvider = new FakeGroundedEventSearchProvider();
    const grounded = await searchProvider.search(REQUEST);
    expect(grounded).not.toBeNull();
    expect(grounded?.sources.length).toBeGreaterThan(0);
    grounded?.sources.forEach((s) => expect(s.url.startsWith("https://")).toBe(true));
  });

  it("returns null grounded results for the 'noeventsfound' sentinel destination", async () => {
    const searchProvider = new FakeGroundedEventSearchProvider();
    const grounded = await searchProvider.search({ ...REQUEST, destinationLabel: "NoEventsFoundVille" });
    expect(grounded).toBeNull();
  });

  it("extracts a deterministic, non-empty candidate list scoped to the request's own dates", async () => {
    const searchProvider = new FakeGroundedEventSearchProvider();
    const extractionProvider = new FakeEventExtractionProvider();
    const grounded = await searchProvider.search(REQUEST);
    const events = await extractionProvider.extract(grounded!, REQUEST);
    expect(events.length).toBeGreaterThan(0);
    events.forEach((e) => {
      expect(e.sourceUrl.startsWith("https://")).toBe(true);
      expect(e.startAt).not.toBeNull();
      expect(e.startAt?.startsWith(REQUEST.startDate)).toBe(true);
    });
  });

  it("respects the freeOnly filter in its own deterministic output", async () => {
    const extractionProvider = new FakeEventExtractionProvider();
    const grounded: GroundedSearchResult = { groundedText: "x", sources: [{ url: "https://example.com", title: "x" }] };
    const events = await extractionProvider.extract(grounded, { ...REQUEST, freeOnly: true });
    expect(events.every((e) => e.costType === "free")).toBe(true);
  });

  it("returns an empty array when given no grounded sources", async () => {
    const extractionProvider = new FakeEventExtractionProvider();
    const grounded: GroundedSearchResult = { groundedText: "", sources: [] };
    const events = await extractionProvider.extract(grounded, REQUEST);
    expect(events).toEqual([]);
  });
});
