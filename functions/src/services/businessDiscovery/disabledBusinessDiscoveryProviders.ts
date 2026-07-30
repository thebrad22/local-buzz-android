/**
 * Selected when no `GEMINI_API_KEY` secret is configured (production
 * environment, missing config) — every call resolves immediately to "no
 * result available", never a fabricated one, and never attempts a network
 * call. This is what makes `discoverExternalBusinessesHandler`'s
 * `SERVICE_NOT_CONFIGURED` response honest rather than a disguised error.
 */
import type {
  BusinessExtractionProvider,
  DiscoverExternalBusinessesRequest,
  GroundedBusinessSearchProvider,
  GroundedBusinessSearchResult,
  RawExtractedBusiness,
} from "../../contracts/businessDiscovery/businessDiscoveryContracts";

export class DisabledGroundedBusinessSearchProvider implements GroundedBusinessSearchProvider {
  search(_request: DiscoverExternalBusinessesRequest): Promise<GroundedBusinessSearchResult | null> {
    return Promise.resolve(null);
  }
}

export class DisabledBusinessExtractionProvider implements BusinessExtractionProvider {
  extract(_grounded: GroundedBusinessSearchResult, _request: DiscoverExternalBusinessesRequest): Promise<RawExtractedBusiness[]> {
    return Promise.resolve([]);
  }
}
