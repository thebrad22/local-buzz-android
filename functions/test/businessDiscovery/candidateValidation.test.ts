/**
 * Pure unit tests for `businessDiscovery/candidateValidation.ts` — no
 * emulator needed, mirroring `eventDiscovery/candidateValidation.test.ts`'s
 * structure. Each test maps directly to one bullet in
 * `BUSINESS_DISCOVERY.md`'s factuality rules table.
 */
import { validateExtractedCandidates } from "../../src/services/businessDiscovery/candidateValidation";
import type { DiscoverExternalBusinessesRequest, RawExtractedBusiness } from "../../src/contracts/businessDiscovery/businessDiscoveryContracts";

const BASE_REQUEST: DiscoverExternalBusinessesRequest = {
  centerLat: 39.7392,
  centerLng: -104.9903,
  radiusMiles: 25,
  category: null,
  cacheCursor: null,
};

function baseBusiness(overrides: Partial<RawExtractedBusiness> = {}): RawExtractedBusiness {
  return {
    name: "Corner Cafe",
    category: "food",
    description: "A neighborhood coffee shop.",
    address: "101 W 14th Ave, Denver, CO",
    latitude: 39.7391,
    longitude: -104.9901,
    phone: "+13035551234",
    websiteUrl: "https://corner-cafe.example.com",
    sourceUrl: "https://example-directory.com/corner-cafe",
    sourceName: "Example Directory",
    confidence: 0.9,
    permanentlyClosed: false,
    ...overrides,
  };
}

describe("validateExtractedCandidates (business discovery)", () => {
  it("accepts a fully well-formed candidate", () => {
    const result = validateExtractedCandidates([baseBusiness()], BASE_REQUEST);
    expect(result.candidates).toHaveLength(1);
    expect(result.rejectedCount).toBe(0);
    expect(result.candidates[0]?.confidenceTier).toBe("source_confirmed");
  });

  it("rejects a candidate with no source URL", () => {
    const result = validateExtractedCandidates([baseBusiness({ sourceUrl: "" })], BASE_REQUEST);
    expect(result.candidates).toHaveLength(0);
    expect(result.rejectedCount).toBe(1);
  });

  it("rejects a candidate with a non-http(s) source URL", () => {
    const result = validateExtractedCandidates([baseBusiness({ sourceUrl: "ftp://example.com/biz" })], BASE_REQUEST);
    expect(result.candidates).toHaveLength(0);
  });

  it("rejects a candidate with a javascript: scheme source URL", () => {
    const result = validateExtractedCandidates([baseBusiness({ sourceUrl: "javascript:alert(1)" })], BASE_REQUEST);
    expect(result.candidates).toHaveLength(0);
  });

  it("rejects a candidate with no source name", () => {
    const result = validateExtractedCandidates([baseBusiness({ sourceName: "" })], BASE_REQUEST);
    expect(result.candidates).toHaveLength(0);
  });

  it("rejects a permanently closed business", () => {
    const result = validateExtractedCandidates([baseBusiness({ permanentlyClosed: true })], BASE_REQUEST);
    expect(result.candidates).toHaveLength(0);
  });

  it("rejects a candidate with geographically implausible coordinates", () => {
    // Roughly Los Angeles coordinates for a Denver-centered search.
    const result = validateExtractedCandidates([baseBusiness({ latitude: 34.05, longitude: -118.24 })], BASE_REQUEST);
    expect(result.candidates).toHaveLength(0);
  });

  it("accepts a candidate with no coordinates at all (never invents one)", () => {
    const result = validateExtractedCandidates([baseBusiness({ latitude: null, longitude: null })], BASE_REQUEST);
    expect(result.candidates).toHaveLength(1);
    expect(result.candidates[0]?.latitude).toBeNull();
    expect(result.candidates[0]?.longitude).toBeNull();
  });

  it("deduplicates businesses with the same normalized name and address", () => {
    const result = validateExtractedCandidates(
      [baseBusiness(), baseBusiness({ description: "A slightly different description of the same business." })],
      BASE_REQUEST,
    );
    expect(result.candidates).toHaveLength(1);
    expect(result.rejectedCount).toBe(1);
  });

  it("does not deduplicate two distinct businesses with different names/addresses", () => {
    const result = validateExtractedCandidates(
      [baseBusiness(), baseBusiness({ name: "A Different Business", address: "999 Other St" })],
      BASE_REQUEST,
    );
    expect(result.candidates).toHaveLength(2);
  });

  it("labels a low-confidence result rather than rejecting it outright", () => {
    const result = validateExtractedCandidates([baseBusiness({ confidence: 0.2 })], BASE_REQUEST);
    expect(result.candidates).toHaveLength(1);
    expect(result.candidates[0]?.confidenceTier).toBe("low_confidence");
  });

  it("labels a candidate missing core facts as partial_information even with high confidence", () => {
    const result = validateExtractedCandidates(
      [baseBusiness({ address: null, latitude: null, longitude: null })],
      BASE_REQUEST,
    );
    expect(result.candidates[0]?.confidenceTier).toBe("partial_information");
  });

  it("filters out non-matching category when a category is requested", () => {
    const result = validateExtractedCandidates(
      [baseBusiness({ category: "sports" })],
      { ...BASE_REQUEST, category: "food" },
    );
    expect(result.candidates).toHaveLength(0);
  });

  it("keeps a candidate with no category when a category filter is requested (never guesses)", () => {
    const result = validateExtractedCandidates(
      [baseBusiness({ category: null })],
      { ...BASE_REQUEST, category: "food" },
    );
    expect(result.candidates).toHaveLength(1);
  });

  it("never invents a website URL and drops an unsafe one rather than passing it through", () => {
    const result = validateExtractedCandidates([baseBusiness({ websiteUrl: "javascript:alert(1)" })], BASE_REQUEST);
    expect(result.candidates[0]?.websiteUrl).toBeNull();
  });

  it("returns an empty, honest result for an empty input list", () => {
    const result = validateExtractedCandidates([], BASE_REQUEST);
    expect(result.candidates).toEqual([]);
    expect(result.rejectedCount).toBe(0);
  });

  it("caps candidates at 50", () => {
    const many = Array.from({ length: 60 }, (_, i) => baseBusiness({ name: `Business ${i}`, address: `${i} Main St` }));
    const result = validateExtractedCandidates(many, BASE_REQUEST);
    expect(result.candidates).toHaveLength(50);
  });
});
