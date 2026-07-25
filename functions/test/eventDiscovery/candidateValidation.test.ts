/**
 * Pure unit tests for `candidateValidation.ts` — no emulator needed (`npm
 * test`, matching `moderationProviders.test.ts`'s precedent for
 * non-Firestore-dependent logic). Each test maps directly to one bullet in
 * this chunk's brief's "Factuality requirements" list.
 */
import { validateExtractedCandidates } from "../../src/services/eventDiscovery/candidateValidation";
import type { DiscoverExternalEventsRequest, RawExtractedEvent } from "../../src/contracts/eventDiscovery/eventDiscoveryContracts";

const BASE_REQUEST: DiscoverExternalEventsRequest = {
  tripId: "trip-1",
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
  cacheCursor: null,
};

function baseEvent(overrides: Partial<RawExtractedEvent> = {}): RawExtractedEvent {
  return {
    title: "Denver Summer Festival",
    description: "A summer festival downtown.",
    category: "festival",
    organizerName: "Denver Tourism",
    venueName: "Civic Center Park",
    address: "101 W 14th Ave, Denver, CO",
    latitude: 39.7391,
    longitude: -104.9901,
    startAt: "2026-08-02T18:00:00.000Z",
    endAt: "2026-08-02T21:00:00.000Z",
    timezone: "America/Denver",
    costType: "free",
    minimumCost: null,
    maximumCost: null,
    currency: null,
    displayCost: "Free",
    ticketUrl: null,
    sourceUrl: "https://denver.gov/events/summer-festival",
    sourceName: "City of Denver",
    confidence: 0.9,
    familyFriendly: true,
    ageRestriction: null,
    cancelled: false,
    ...overrides,
  };
}

describe("validateExtractedCandidates", () => {
  it("accepts a fully well-formed candidate", () => {
    const result = validateExtractedCandidates([baseEvent()], BASE_REQUEST);
    expect(result.candidates).toHaveLength(1);
    expect(result.rejectedCount).toBe(0);
    expect(result.candidates[0]?.verificationStatus).toBe("source_confirmed");
  });

  it("rejects a candidate with no source URL", () => {
    const result = validateExtractedCandidates([baseEvent({ sourceUrl: "" })], BASE_REQUEST);
    expect(result.candidates).toHaveLength(0);
    expect(result.rejectedCount).toBe(1);
  });

  it("rejects a candidate with a non-http(s) source URL", () => {
    const result = validateExtractedCandidates([baseEvent({ sourceUrl: "ftp://example.com/events" })], BASE_REQUEST);
    expect(result.candidates).toHaveLength(0);
  });

  it("rejects a candidate with a javascript: scheme URL", () => {
    const result = validateExtractedCandidates([baseEvent({ sourceUrl: "javascript:alert(1)" })], BASE_REQUEST);
    expect(result.candidates).toHaveLength(0);
  });

  it("rejects a candidate with no parseable start date", () => {
    const result = validateExtractedCandidates([baseEvent({ startAt: null })], BASE_REQUEST);
    expect(result.candidates).toHaveLength(0);
  });

  it("rejects a candidate with an unparseable start date string", () => {
    const result = validateExtractedCandidates([baseEvent({ startAt: "not-a-date" })], BASE_REQUEST);
    expect(result.candidates).toHaveLength(0);
  });

  it("rejects a candidate whose date falls before the trip range", () => {
    const result = validateExtractedCandidates([baseEvent({ startAt: "2026-07-01T18:00:00.000Z" })], BASE_REQUEST);
    expect(result.candidates).toHaveLength(0);
  });

  it("rejects a candidate whose date falls after the trip range", () => {
    const result = validateExtractedCandidates([baseEvent({ startAt: "2026-09-01T18:00:00.000Z" })], BASE_REQUEST);
    expect(result.candidates).toHaveLength(0);
  });

  it("rejects a cancelled event", () => {
    const result = validateExtractedCandidates([baseEvent({ cancelled: true })], BASE_REQUEST);
    expect(result.candidates).toHaveLength(0);
  });

  it("rejects a candidate with geographically implausible coordinates", () => {
    // Roughly Los Angeles coordinates for a Denver-destination search.
    const result = validateExtractedCandidates([baseEvent({ latitude: 34.05, longitude: -118.24 })], BASE_REQUEST);
    expect(result.candidates).toHaveLength(0);
  });

  it("accepts a candidate with no coordinates at all (never invents one)", () => {
    const result = validateExtractedCandidates([baseEvent({ latitude: null, longitude: null })], BASE_REQUEST);
    expect(result.candidates).toHaveLength(1);
    expect(result.candidates[0]?.latitude).toBeNull();
    expect(result.candidates[0]?.longitude).toBeNull();
  });

  it("deduplicates events with the same normalized title, date, and venue", () => {
    const result = validateExtractedCandidates(
      [baseEvent(), baseEvent({ description: "A slightly different description of the same event." })],
      BASE_REQUEST,
    );
    expect(result.candidates).toHaveLength(1);
    expect(result.rejectedCount).toBe(1);
  });

  it("does not deduplicate two distinct events on the same day at different venues", () => {
    const result = validateExtractedCandidates(
      [baseEvent(), baseEvent({ title: "A Different Event", venueName: "A Different Venue" })],
      BASE_REQUEST,
    );
    expect(result.candidates).toHaveLength(2);
  });

  it("labels a low-confidence result rather than rejecting it outright", () => {
    const result = validateExtractedCandidates([baseEvent({ confidence: 0.2 })], BASE_REQUEST);
    expect(result.candidates).toHaveLength(1);
    expect(result.candidates[0]?.verificationStatus).toBe("low_confidence");
  });

  it("labels a candidate missing core facts as partial_information even with high confidence", () => {
    const result = validateExtractedCandidates([baseEvent({ venueName: null, address: null, latitude: null, longitude: null })], BASE_REQUEST);
    expect(result.candidates[0]?.verificationStatus).toBe("partial_information");
  });

  it("filters out non-matching category when categories are requested", () => {
    const result = validateExtractedCandidates(
      [baseEvent({ category: "sports" })],
      { ...BASE_REQUEST, categories: ["food"] },
    );
    expect(result.candidates).toHaveLength(0);
  });

  it("applies the freeOnly filter server-side, not just trusting the model", () => {
    const result = validateExtractedCandidates(
      [baseEvent({ costType: "fixed", minimumCost: 20 })],
      { ...BASE_REQUEST, freeOnly: true },
    );
    expect(result.candidates).toHaveLength(0);
  });

  it("applies the familyFriendly filter server-side", () => {
    const result = validateExtractedCandidates(
      [baseEvent({ familyFriendly: false })],
      { ...BASE_REQUEST, familyFriendly: true },
    );
    expect(result.candidates).toHaveLength(0);
  });

  it("never invents a ticket URL and drops an unsafe one rather than passing it through", () => {
    const result = validateExtractedCandidates([baseEvent({ ticketUrl: "javascript:alert(1)" })], BASE_REQUEST);
    expect(result.candidates[0]?.ticketUrl).toBeNull();
  });

  it("returns an empty, honest result for an empty input list", () => {
    const result = validateExtractedCandidates([], BASE_REQUEST);
    expect(result.candidates).toEqual([]);
    expect(result.rejectedCount).toBe(0);
  });

  it("derives a display cost from cost type/amount when none is provided", () => {
    const result = validateExtractedCandidates(
      [baseEvent({ costType: "range", minimumCost: 10, maximumCost: 25, currency: "USD", displayCost: null })],
      BASE_REQUEST,
    );
    expect(result.candidates[0]?.displayCost).toBe("USD10–USD25");
  });
});
