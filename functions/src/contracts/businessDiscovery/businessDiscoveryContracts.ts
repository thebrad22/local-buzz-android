/**
 * Shared types/schemas for Gemini-powered external business discovery
 * (`BUSINESS_DISCOVERY.md`). Deliberately mirrors the layering of
 * `contracts/eventDiscovery/eventDiscoveryContracts.ts` file-for-file — the
 * only structural difference is that this pipeline is **location-scoped**
 * (lat/lng/radius/category), never trip- or date-scoped, since "is this
 * business real and open" has no start/end date the way an event does.
 *
 * Two request/response shapes exist deliberately, for the same reason as
 * events discovery:
 * - [RawExtractedBusinessSchema] — the permissive shape asked of Gemini's
 *   structured-extraction step. Nothing here is trusted; every field may be
 *   wrong or missing, which is exactly why a completely separate, stricter
 *   validation pass (`services/businessDiscovery/candidateValidation.ts`)
 *   exists between this and the final [ExternalBusinessCandidate] ever
 *   written to Firestore.
 * - [ExternalBusinessCandidateSchema] — the validated shape that survives
 *   every factuality check and is the only shape ever upserted into the
 *   `businesses` collection as an `unclaimed` record.
 */
import { z } from "zod";

/** Reuses the Android `BusinessCategory` taxonomy (`domain/usecase/business/BusinessCategory.kt`), which itself already reuses the `EventCategory` string vocabulary — so a discovered business's category lines up with both Home's category chips and `EVENT_DISCOVERY_CATEGORIES`. */
export const BUSINESS_DISCOVERY_CATEGORIES = [
  "food", "live_music", "nightlife", "sports", "family", "outdoors",
  "arts_culture", "shopping", "community", "festival", "wellness", "travel", "other",
] as const;
export type BusinessDiscoveryCategory = (typeof BUSINESS_DISCOVERY_CATEGORIES)[number];

/** Never "verified"/"business_verified"/"admin_verified" — mirrors `EVENT_DISCOVERY_VERIFICATION_STATUSES`'s exact same reasoning: a discovered candidate can only ever describe how well-attested the *source material* is, never a LocalBuzz verification claim. A business written from this pipeline is always `BusinessVerificationStatus.UNVERIFIED` in Firestore regardless of this value (`BUSINESS_DISCOVERY.md`). */
export const BUSINESS_DISCOVERY_CONFIDENCE_TIERS = ["source_confirmed", "partial_information", "low_confidence"] as const;
export type BusinessDiscoveryConfidenceTier = (typeof BUSINESS_DISCOVERY_CONFIDENCE_TIERS)[number];

export const DiscoverExternalBusinessesRequestSchema = z.object({
  centerLat: z.number().min(-90).max(90),
  centerLng: z.number().min(-180).max(180),
  radiusMiles: z.number().min(1).max(200).default(25),
  category: z.enum(BUSINESS_DISCOVERY_CATEGORIES).nullable().optional(),
  /** Opaque pagination cursor into a previously-cached result set — never a client-constructed query itself. */
  cacheCursor: z.string().max(500).nullable().optional(),
});
export type DiscoverExternalBusinessesRequest = z.infer<typeof DiscoverExternalBusinessesRequestSchema>;

/** The permissive shape Gemini's structured-extraction step is asked to emit — one entry per candidate local business it found in the grounded search results. Every field but the two source-attribution fields may be `null`; "unknown remains unknown" is enforced by never defaulting a missing fact to a guessed value. */
export const RawExtractedBusinessSchema = z.object({
  name: z.string().min(1).max(200),
  category: z.enum(BUSINESS_DISCOVERY_CATEGORIES).nullable(),
  description: z.string().max(2000).nullable(),
  address: z.string().max(300).nullable(),
  latitude: z.number().min(-90).max(90).nullable(),
  longitude: z.number().min(-180).max(180).nullable(),
  phone: z.string().max(50).nullable(),
  websiteUrl: z.string().max(2000).nullable(),
  sourceUrl: z.string().min(1).max(2000),
  sourceName: z.string().min(1).max(200),
  /** 0..1 — the extraction model's own confidence that every emitted field is actually supported by the grounded source text. */
  confidence: z.number().min(0).max(1),
  /** The extraction model's own signal that the source text describes this business as permanently closed. */
  permanentlyClosed: z.boolean().nullable(),
});
export type RawExtractedBusiness = z.infer<typeof RawExtractedBusinessSchema>;

/** What we ask Gemini's structured-extraction call to return as a whole — a bare array, never wrapped, so a malformed/empty response is trivially distinguishable from a well-formed empty result. */
export const RawExtractedBusinessListSchema = z.array(RawExtractedBusinessSchema);

/** The validated, server-internal candidate shape — constructed only by `candidateValidation.ts`, never directly from a raw Gemini response. This is what actually gets upserted into `businesses` (as an `unclaimed` doc), not returned to the client as its own response payload — see `discoverExternalBusinesses.ts`'s doc comment for why the callable's response is a summary, not the candidate list itself. */
export const ExternalBusinessCandidateSchema = z.object({
  candidateId: z.string().min(1),
  name: z.string().min(1).max(200),
  normalizedName: z.string().min(1),
  category: z.enum(BUSINESS_DISCOVERY_CATEGORIES).nullable(),
  description: z.string().max(2000).nullable(),
  address: z.string().max(300).nullable(),
  latitude: z.number().min(-90).max(90).nullable(),
  longitude: z.number().min(-180).max(180).nullable(),
  phone: z.string().max(50).nullable(),
  websiteUrl: z.string().max(2000).nullable(),
  sourceUrl: z.string().min(1).max(2000),
  sourceName: z.string().min(1).max(200),
  sourceRetrievedAt: z.string(),
  confidence: z.number().min(0).max(1),
  confidenceTier: z.enum(BUSINESS_DISCOVERY_CONFIDENCE_TIERS),
});
export type ExternalBusinessCandidate = z.infer<typeof ExternalBusinessCandidateSchema>;

export const DISCOVER_EXTERNAL_BUSINESSES_STATUSES = [
  "ok",
  "partial",
  "empty",
  "service_not_configured",
] as const;
export type DiscoverExternalBusinessesStatus = (typeof DISCOVER_EXTERNAL_BUSINESSES_STATUSES)[number];

export interface QuotaState {
  readonly used: number;
  readonly limit: number;
  readonly remaining: number;
  /** ISO date (yyyy-MM-dd, UTC) the quota next resets. */
  readonly resetDate: string;
}

export interface DiscoverExternalBusinessesResponse {
  readonly status: DiscoverExternalBusinessesStatus;
  /** How many candidates were validated and upserted into `businesses` as `unclaimed` docs (after dedup against existing documents) — the callable never echoes full candidate payloads back to the client; the client discovers new unclaimed businesses the same way it discovers anything else, via `BusinessRepository.queryActiveBusinessesNear`. */
  readonly upsertedCount: number;
  /** Of [upsertedCount], how many were brand-new documents vs. already-existing unclaimed docs that were left untouched (a re-run over the same area is a safe no-op, never a duplicate or a clobber of a since-claimed business). */
  readonly newCount: number;
  readonly message: string | null;
  readonly quota: QuotaState;
  readonly fromCache: boolean;
}

// ---------------------------------------------------------------------------
// Provider architecture
// ---------------------------------------------------------------------------

export interface GroundedSearchResult {
  /** Raw grounded text, already merged from every grounding chunk the search step returned — the *only* input the extraction step is allowed to read facts from. */
  readonly groundedText: string;
  readonly sources: ReadonlyArray<{ readonly url: string; readonly title: string }>;
}

/**
 * Performs a real-world web search grounded to the request's
 * center/radius/category. Implementations must never fabricate a result: a
 * failure, timeout, or "nothing found" all resolve to `null` — the caller
 * (`discoverExternalBusinessesHandler`) is responsible for turning that
 * into an honest empty/error response, never a fabricated one.
 */
export interface GroundedBusinessSearchProvider {
  search(request: DiscoverExternalBusinessesRequest): Promise<GroundedSearchResult | null>;
}

/**
 * Extracts structured candidate businesses from an already-grounded search
 * result. Must never invent a fact not present in [GroundedSearchResult.groundedText]
 * — returns as many (or as few, including zero) [RawExtractedBusiness]es as
 * the grounded text actually supports. Never throws; a parse/schema failure
 * resolves to an empty array.
 */
export interface BusinessExtractionProvider {
  extract(grounded: GroundedSearchResult, request: DiscoverExternalBusinessesRequest): Promise<RawExtractedBusiness[]>;
}

export interface BusinessDiscoveryCacheEntry {
  readonly candidates: ExternalBusinessCandidate[];
  readonly provider: string;
  readonly model: string | null;
}

/** `externalBusinessSearchCache/{queryHash}` (`DATA_MODEL.md`) — server-only, limited TTL. */
export interface BusinessDiscoveryCache {
  get(queryHash: string): Promise<BusinessDiscoveryCacheEntry | null>;
  set(queryHash: string, request: DiscoverExternalBusinessesRequest, entry: BusinessDiscoveryCacheEntry): Promise<void>;
}

/** `aiUsage/{uid}/days/{yyyyMMdd}` (`DATA_MODEL.md`) — trusted per-user daily search quota, free vs. Pro; shares the doc with event discovery's own `searchCount` but keys off the separate `businessSearchCount` field. */
export interface BusinessDiscoveryQuotaService {
  /** Reads the caller's current quota state without consuming a search. */
  peek(uid: string): Promise<QuotaState>;
  /**
   * Atomically checks-and-consumes one search against the caller's daily
   * quota. Returns the resulting [QuotaState]; [QuotaState.remaining] is `0`
   * (never negative) and no consumption happens once already exhausted —
   * the caller must check `used < limit` on the *previous* peek before
   * calling this, or inspect whether this call actually incremented via a
   * follow-up `peek`.
   */
  tryConsume(uid: string): Promise<{ readonly allowed: boolean; readonly state: QuotaState }>;
}
