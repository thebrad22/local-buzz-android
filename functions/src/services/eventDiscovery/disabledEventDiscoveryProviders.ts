/**
 * Selected when no `GEMINI_API_KEY` secret is configured (production
 * environment, missing config) — every call resolves immediately to "no
 * result available", never a fabricated one, and never attempts a network
 * call. This is what makes `discoverExternalEventsHandler`'s
 * `SERVICE_NOT_CONFIGURED` response honest rather than a disguised error.
 */
import type {
  DiscoverExternalEventsRequest,
  EventExtractionProvider,
  GroundedEventSearchProvider,
  GroundedSearchResult,
  RawExtractedEvent,
} from "../../contracts/eventDiscovery/eventDiscoveryContracts";

export class DisabledGroundedEventSearchProvider implements GroundedEventSearchProvider {
  search(_request: DiscoverExternalEventsRequest): Promise<GroundedSearchResult | null> {
    return Promise.resolve(null);
  }
}

export class DisabledEventExtractionProvider implements EventExtractionProvider {
  extract(_grounded: GroundedSearchResult, _request: DiscoverExternalEventsRequest): Promise<RawExtractedEvent[]> {
    return Promise.resolve([]);
  }
}
