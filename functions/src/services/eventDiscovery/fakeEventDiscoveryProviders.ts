/**
 * Deterministic providers used in the emulator/test environment (mirrors
 * `fakeModerationProvider.ts`'s precedent) — never call any network, so
 * this feature builds and every non-Gemini-specific test runs with **zero
 * Gemini key configured** (this chunk's explicit requirement).
 *
 * A destination label containing the sentinel substring "noeventsfound"
 * (case-insensitive) simulates a real, honest empty search result — used by
 * tests exercising the "no results" state without needing a second fake
 * class.
 */
import type {
  DiscoverExternalEventsRequest,
  EventExtractionProvider,
  GroundedEventSearchProvider,
  GroundedSearchResult,
  RawExtractedEvent,
} from "../../contracts/eventDiscovery/eventDiscoveryContracts";

const EMPTY_RESULT_SENTINEL = "noeventsfound";

export class FakeGroundedEventSearchProvider implements GroundedEventSearchProvider {
  search(request: DiscoverExternalEventsRequest): Promise<GroundedSearchResult | null> {
    if (request.destinationLabel.toLowerCase().includes(EMPTY_RESULT_SENTINEL)) {
      return Promise.resolve(null);
    }
    return Promise.resolve({
      groundedText: `Two events were found near ${request.destinationLabel} between ${request.startDate} and ${request.endDate}: a community festival at the town square, and a live music night at a local venue.`,
      sources: [
        { url: "https://example-tourism.gov/events", title: "Official Tourism Events Calendar" },
        { url: "https://example-venue.com/schedule", title: "Example Venue Schedule" },
      ],
    });
  }
}

function midTripInstant(request: DiscoverExternalEventsRequest, hour: string): string {
  return `${request.startDate}T${hour}:00.000Z`;
}

export class FakeEventExtractionProvider implements EventExtractionProvider {
  extract(grounded: GroundedSearchResult, request: DiscoverExternalEventsRequest): Promise<RawExtractedEvent[]> {
    if (grounded.sources.length === 0) return Promise.resolve([]);

    const category = request.categories[0] ?? "community";
    const costType = request.freeOnly ? "free" : "fixed";

    const events: RawExtractedEvent[] = [
      {
        title: "Town Square Community Festival",
        description: "An annual community festival with local vendors and live entertainment.",
        category: "festival",
        organizerName: "Example Tourism Board",
        venueName: "Town Square",
        address: `123 Main St, ${request.destinationLabel}`,
        latitude: request.destinationLatitude,
        longitude: request.destinationLongitude,
        startAt: midTripInstant(request, "18:00"),
        endAt: midTripInstant(request, "21:00"),
        timezone: request.destinationTimezone,
        costType: "free",
        minimumCost: null,
        maximumCost: null,
        currency: null,
        displayCost: "Free",
        ticketUrl: null,
        sourceUrl: "https://example-tourism.gov/events",
        sourceName: "Official Tourism Events Calendar",
        confidence: 0.85,
        familyFriendly: true,
        ageRestriction: null,
        cancelled: false,
      },
      {
        title: "Live Music Night",
        description: "A ticketed live music night at a local venue.",
        category,
        organizerName: "Example Venue",
        venueName: "Example Venue",
        address: `456 Music Ave, ${request.destinationLabel}`,
        latitude: request.destinationLatitude + 0.01,
        longitude: request.destinationLongitude + 0.01,
        startAt: midTripInstant(request, "20:00"),
        endAt: midTripInstant(request, "23:00"),
        timezone: request.destinationTimezone,
        costType,
        minimumCost: costType === "fixed" ? 15 : null,
        maximumCost: null,
        currency: "USD",
        displayCost: costType === "free" ? "Free" : "$15",
        ticketUrl: "https://example-venue.com/tickets",
        sourceUrl: "https://example-venue.com/schedule",
        sourceName: "Example Venue Schedule",
        confidence: 0.75,
        familyFriendly: false,
        ageRestriction: "21+",
        cancelled: false,
      },
    ];

    return Promise.resolve(events);
  }
}
