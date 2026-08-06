/**
 * Selected when no `GEMINI_API_KEY` secret is configured (production
 * environment, missing config) — every call resolves immediately to "no
 * result available", never a fabricated one, and never attempts a network
 * call. Mirrors `eventDiscovery/disabledEventDiscoveryProviders.ts` exactly
 * — this is what makes `discoverExternalBusinessesHandler`'s
 * `service_not_configured` response honest rather than a disguised error.
 */
import type {
  BusinessExtractionProvider,
  DiscoverExternalBusinessesRequest,
  GroundedBusinessSearchProvider,
  GroundedSearchResult,
  RawExtractedBusiness,
} from "../../contracts/businessDiscovery/businessDiscoveryContracts";

export class DisabledGroundedBusinessSearchProvider implements GroundedBusinessSearchProvider {
  search(_request: DiscoverExternalBusinessesRequest): Promise<GroundedSearchResult | null> {
    return Promise.resolve(null);
  }
}

export class DisabledBusinessExtractionProvider implements BusinessExtractionProvider {
  extract(_grounded: GroundedSearchResult, _request: DiscoverExternalBusinessesRequest): Promise<RawExtractedBusiness[]> {
    return Promise.resolve([]);
  }
}
