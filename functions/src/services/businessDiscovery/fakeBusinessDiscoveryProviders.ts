/**
 * Deterministic providers used in the emulator/test environment (mirrors
 * `eventDiscovery/fakeEventDiscoveryProviders.ts`'s precedent) — never call
 * any network, so this feature builds and every non-Gemini-specific test
 * runs with **zero Gemini key configured**.
 *
 * A destination label containing the sentinel substring "nobusinessesfound"
 * (case-insensitive) simulates a real, honest empty search result — used by
 * tests exercising the "no results" state without needing a second fake
 * class.
 */
import type {
  BusinessExtractionProvider,
  DiscoverExternalBusinessesRequest,
  GroundedBusinessSearchProvider,
  GroundedBusinessSearchResult,
  RawExtractedBusiness,
} from "../../contracts/businessDiscovery/businessDiscoveryContracts";

const EMPTY_RESULT_SENTINEL = "nobusinessesfound";

export class FakeGroundedBusinessSearchProvider implements GroundedBusinessSearchProvider {
  search(request: DiscoverExternalBusinessesRequest): Promise<GroundedBusinessSearchResult | null> {
    if (request.destinationLabel.toLowerCase().includes(EMPTY_RESULT_SENTINEL)) {
      return Promise.resolve(null);
    }
    return Promise.resolve({
      groundedText: `Two local businesses were found near ${request.destinationLabel}: a family-owned cafe on Main Street, and a retail shop a few blocks over.`,
      sources: [
        { url: "https://example-directory.com/listings", title: "Example Local Directory" },
        { url: "https://example-chamber.org/businesses", title: "Example Chamber of Commerce" },
      ],
    });
  }
}

export class FakeBusinessExtractionProvider implements BusinessExtractionProvider {
  extract(grounded: GroundedBusinessSearchResult, request: DiscoverExternalBusinessesRequest): Promise<RawExtractedBusiness[]> {
    if (grounded.sources.length === 0) return Promise.resolve([]);

    const category = request.categories[0] ?? "other";

    const businesses: RawExtractedBusiness[] = [
      {
        name: "Main Street Cafe",
        description: "A family-owned cafe serving coffee and pastries.",
        category: "cafe",
        address: `123 Main St, ${request.destinationLabel}`,
        latitude: request.destinationLatitude,
        longitude: request.destinationLongitude,
        phone: "555-0100",
        email: null,
        websiteUrl: "https://example-directory.com/main-street-cafe",
        sourceUrl: "https://example-directory.com/listings",
        sourceName: "Example Local Directory",
        confidence: 0.85,
        permanentlyClosed: false,
      },
      {
        name: "Example Retail Shop",
        description: "A local retail shop.",
        category,
        address: `456 Commerce Ave, ${request.destinationLabel}`,
        latitude: request.destinationLatitude + 0.01,
        longitude: request.destinationLongitude + 0.01,
        phone: null,
        email: "hello@example-retail.com",
        websiteUrl: null,
        sourceUrl: "https://example-chamber.org/businesses",
        sourceName: "Example Chamber of Commerce",
        confidence: 0.65,
        permanentlyClosed: false,
      },
    ];

    return Promise.resolve(businesses);
  }
}
