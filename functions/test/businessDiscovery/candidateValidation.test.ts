/**
 * Pure unit tests for `businessDiscovery/candidateValidation.ts` — no
 * emulator needed (`npm test`, mirroring `eventDiscovery/candidateValidation.test.ts`'s
 * precedent). Each test maps directly to one factuality rule enforced there.
 */
import { validateExtractedCandidates } from "../../src/services/businessDiscovery/candidateValidation";
import type { DiscoverExternalBusinessesRequest, RawExtractedBusiness } from "../../src/contracts/businessDiscovery/businessDiscoveryContracts";

const BASE_REQUEST: DiscoverExternalBusinessesRequest = {
  destinationLabel: "Denver, CO",
  destinationLatitude: 39.7392,
  destinationLongitude: -104.9903,
  categories: [],
  radiusMiles: 25,
  cacheCursor: null,
};

function baseBusiness(overrides: Partial<RawExtractedBusiness> = {}): RawExtractedBusiness {
  return {
    name: "Denver Corner Cafe",
    description: "A neighborhood cafe.",
    category: "cafe",
    address: "101 W 14th Ave, Denver, CO",
    latitude: 39.7391,
    longitude: -104.9901,
    phone: "555-0100",
    email: null,
    websiteUrl: "https://denvercornercafe.example.com",
    sourceUrl: "https://example-directory.com/denver-corner-cafe",
    sourceName: "Example Local Directory",
    confidence: 0.9,
    permanentlyClosed: false,
    ...overrides,
  };
}

describe("validateExtractedCandidates (businessDiscovery)", () => {
  it("accepts a fully well-formed candidate", () => {
    const result = validateExtractedCandidates([baseBusiness()], BASE_REQUEST);
    expect(result.candidates).toHaveLength(1);
    expect(result.rejectedCount).toBe(0);
    expect(result.candidates[0]?.verificationStatus).toBe("source_confirmed");
  });

  it("rejects a candidate with no source URL", () => {
    const result = validateExtractedCandidates([baseBusiness({ sourceUrl: "" })], BASE_REQUEST);
    expect(result.candidates).toHaveLength(0);
    expect(result.rejectedCount).toBe(1);
  });

  it("rejects a candidate with a non-http(s) source URL", () => {
    const result = validateExtractedCandidates([baseBusiness({ sourceUrl: "ftp://example.com/listing" })], BASE_REQUEST);
    expect(result.candidates).toHaveLength(0);
  });

  it("rejects a candidate with a javascript: scheme source URL", () => {
    const result = validateExtractedCandidates([baseBusiness({ sourceUrl: "javascript:alert(1)" })], BASE_REQUEST);
    expect(result.candidates).toHaveLength(0);
  });

  it("rejects a candidate with an empty source name", () => {
    const result = validateExtractedCandidates([baseBusiness({ sourceName: "   " })], BASE_REQUEST);
    expect(result.candidates).toHaveLength(0);
  });

  it("rejects a candidate with an empty name", () => {
    const result = validateExtractedCandidates([baseBusiness({ name: "" })], BASE_REQUEST);
    expect(result.candidates).toHaveLength(0);
  });

  it("rejects a permanently closed business", () => {
    const result = validateExtractedCandidates([baseBusiness({ permanentlyClosed: true })], BASE_REQUEST);
    expect(result.candidates).toHaveLength(0);
  });

  it("rejects a candidate with geographically implausible coordinates", () => {
    // Roughly Los Angeles coordinates for a Denver-destination search.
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
      [baseBusiness(), baseBusiness({ description: "A slightly different description of the same place." })],
      BASE_REQUEST,
    );
    expect(result.candidates).toHaveLength(1);
    expect(result.rejectedCount).toBe(1);
  });

  it("does not deduplicate two distinct businesses at different addresses", () => {
    const result = validateExtractedCandidates(
      [baseBusiness(), baseBusiness({ name: "A Different Shop", address: "999 Elsewhere Ave, Denver, CO" })],
      BASE_REQUEST,
    );
    expect(result.candidates).toHaveLength(2);
  });

  it("labels a low-confidence result rather than rejecting it outright", () => {
    const result = validateExtractedCandidates([baseBusiness({ confidence: 0.2 })], BASE_REQUEST);
    expect(result.candidates).toHaveLength(1);
    expect(result.candidates[0]?.verificationStatus).toBe("low_confidence");
  });

  it("labels a candidate missing core facts as partial_information even with high confidence", () => {
    const result = validateExtractedCandidates([baseBusiness({ address: null, latitude: null, longitude: null })], BASE_REQUEST);
    expect(result.candidates[0]?.verificationStatus).toBe("partial_information");
  });

  it("filters out non-matching category when categories are requested", () => {
    const result = validateExtractedCandidates(
      [baseBusiness({ category: "retail" })],
      { ...BASE_REQUEST, categories: ["cafe"] },
    );
    expect(result.candidates).toHaveLength(0);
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

  it("never claims a real LocalBuzz verification status", () => {
    const result = validateExtractedCandidates([baseBusiness()], BASE_REQUEST);
    const status = result.candidates[0]?.verificationStatus;
    expect(["source_confirmed", "partial_information", "low_confidence"]).toContain(status);
  });
});
