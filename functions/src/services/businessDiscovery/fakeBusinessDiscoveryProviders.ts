/**
 * Deterministic providers used in the emulator/test environment (mirrors
 * `eventDiscovery/fakeEventDiscoveryProviders.ts`'s precedent) — never call
 * any network, so this feature builds and every non-Gemini-specific test
 * runs with **zero Gemini key configured**.
 *
 * A search center within ~0.0005 degrees of the sentinel coordinate
 * `(0, 0)` simulates a real, honest empty search result — used by tests
 * exercising the "no results" state without needing a second fake class.
 */
import type {
  BusinessExtractionProvider,
  DiscoverExternalBusinessesRequest,
  GroundedBusinessSearchProvider,
  GroundedSearchResult,
  RawExtractedBusiness,
} from "../../contracts/businessDiscovery/businessDiscoveryContracts";

const EMPTY_RESULT_SENTINEL_TOLERANCE = 0.0005;

function isEmptyResultSentinel(request: DiscoverExternalBusinessesRequest): boolean {
  return Math.abs(request.centerLat) < EMPTY_RESULT_SENTINEL_TOLERANCE && Math.abs(request.centerLng) < EMPTY_RESULT_SENTINEL_TOLERANCE;
}

export class FakeGroundedBusinessSearchProvider implements GroundedBusinessSearchProvider {
  search(request: DiscoverExternalBusinessesRequest): Promise<GroundedSearchResult | null> {
    if (isEmptyResultSentinel(request)) {
      return Promise.resolve(null);
    }
    return Promise.resolve({
      groundedText: `Two local businesses were found near latitude ${request.centerLat}, longitude ${request.centerLng}: a corner cafe and a hardware store.`,
      sources: [
        { url: "https://example-directory.com/corner-cafe", title: "Corner Cafe — Official Site" },
        { url: "https://example-directory.com/hardware-store", title: "Example Hardware Store Listing" },
      ],
    });
  }
}

export class FakeBusinessExtractionProvider implements BusinessExtractionProvider {
  extract(grounded: GroundedSearchResult, request: DiscoverExternalBusinessesRequest): Promise<RawExtractedBusiness[]> {
    if (grounded.sources.length === 0) return Promise.resolve([]);

    const category = request.category ?? "food";

    const businesses: RawExtractedBusiness[] = [
      {
        name: "Corner Cafe",
        category: "food",
        description: "A locally owned neighborhood coffee shop.",
        address: `123 Main St, near ${request.centerLat.toFixed(3)},${request.centerLng.toFixed(3)}`,
        latitude: request.centerLat,
        longitude: request.centerLng,
        phone: "+15551230000",
        websiteUrl: "https://example-corner-cafe.com",
        sourceUrl: "https://example-directory.com/corner-cafe",
        sourceName: "Corner Cafe — Official Site",
        confidence: 0.85,
        permanentlyClosed: false,
      },
      {
        name: "Example Hardware Store",
        category,
        description: "A family-run hardware store serving the area for decades.",
        address: `456 Second Ave, near ${request.centerLat.toFixed(3)},${request.centerLng.toFixed(3)}`,
        latitude: request.centerLat + 0.01,
        longitude: request.centerLng + 0.01,
        phone: null,
        websiteUrl: null,
        sourceUrl: "https://example-directory.com/hardware-store",
        sourceName: "Example Hardware Store Listing",
        confidence: 0.6,
        permanentlyClosed: false,
      },
    ];

    return Promise.resolve(businesses);
  }
}
