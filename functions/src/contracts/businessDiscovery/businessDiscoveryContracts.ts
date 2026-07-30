/**
 * Shared types/schemas for Gemini-powered external business discovery —
 * the business-side counterpart to `contracts/eventDiscovery/eventDiscoveryContracts.ts`,
 * mirroring its layering deliberately so provider implementations and tests
 * never need to import the callable itself.
 *
 * Two request/response shapes exist deliberately, same reasoning as events:
 * - [RawExtractedBusinessSchema] — the permissive shape asked of Gemini's
 *   structured-extraction step. Nothing here is trusted; every field may be
 *   wrong, missing, or (rarely) hallucinated, which is exactly why a
 *   completely separate, stricter validation pass
 *   (`services/businessDiscovery/candidateValidation.ts`) exists between
 *   this and the final [BusinessDiscoveryCandidate] the client ever sees.
 * - [BusinessDiscoveryCandidateSchema] — the validated, client-facing shape.
 *   Only candidates that survive every factuality check in
 *   `candidateValidation.ts` are ever constructed as this type.
 *
 * Unlike event discovery, this search is **not** scoped to a trip (a
 * business isn't attached to any trip) — the request just carries a
 * destination/radius and the caller's own `uid` provides quota/ownership
 * context, so there's no trip-mismatch check equivalent here.
 */
import { z } from "zod";

/** A small, discovery-specific taxonomy — deliberately not the Android `Category` enum (`core/model/Category.kt`), since `Business.category` is a free-text string in Firestore, not tied to any fixed enum. */
export const BUSINESS_DISCOVERY_CATEGORIES = [
  "restaurant", "cafe", "retail", "nightlife", "service",
  "fitness", "arts_culture", "outdoors", "lodging", "other",
] as const;
export type BusinessDiscoveryCategory = (typeof BUSINESS_DISCOVERY_CATEGORIES)[number];

/** Never "verified"/"pending"/"rejected"/"suspended" — an externally-discovered candidate can only ever describe how well-attested the source material itself is, never a LocalBuzz verification claim (mirrors `GEMINI_EVENT_DISCOVERY.md` §3's "never business verified" rule; here the equivalent forbidden values are `BusinessVerificationStatus`'s real states). */
export const BUSINESS_DISCOVERY_VERIFICATION_STATUSES = ["source_confirmed", "partial_information", "low_confidence"] as const;
export type BusinessDiscoveryVerificationStatus = (typeof BUSINESS_DISCOVERY_VERIFICATION_STATUSES)[number];

export const DiscoverExternalBusinessesRequestSchema = z
  .object({
    destinationLabel: z.string().min(1).max(200),
    destinationLatitude: z.number().min(-90).max(90),
    destinationLongitude: z.number().min(-180).max(180),
    categories: z.array(z.enum(BUSINESS_DISCOVERY_CATEGORIES)).max(BUSINESS_DISCOVERY_CATEGORIES.length).default([]),
    radiusMiles: z.number().min(1).max(200).default(25),
    /** Opaque pagination cursor into a previously-cached result set — never a client-constructed query itself. */
    cacheCursor: z.string().max(500).nullable().optional(),
  });

export type DiscoverExternalBusinessesRequest = z.infer<typeof DiscoverExternalBusinessesRequestSchema>;

/** The permissive shape Gemini's structured-extraction step is asked to emit — one entry per candidate business it found in the grounded search results. Every field but the two source-attribution fields may be `null`; "unknown remains unknown" is enforced by never defaulting a missing fact to a guessed value. */
export const RawExtractedBusinessSchema = z.object({
  name: z.string().min(1).max(200),
  description: z.string().max(2000).nullable(),
  category: z.enum(BUSINESS_DISCOVERY_CATEGORIES).nullable(),
  address: z.string().max(300).nullable(),
  latitude: z.number().min(-90).max(90).nullable(),
  longitude: z.number().min(-180).max(180).nullable(),
  phone: z.string().max(50).nullable(),
  email: z.string().max(200).nullable(),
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

/** The validated, client-facing candidate shape. Constructed only by `candidateValidation.ts`, never directly from a raw Gemini response. */
export const BusinessDiscoveryCandidateSchema = z.object({
  candidateId: z.string().min(1),
  name: z.string().min(1).max(200),
  description: z.string().max(2000).nullable(),
  category: z.enum(BUSINESS_DISCOVERY_CATEGORIES).nullable(),
  address: z.string().max(300).nullable(),
  latitude: z.number().min(-90).max(90).nullable(),
  longitude: z.number().min(-180).max(180).nullable(),
  phone: z.string().max(50).nullable(),
  email: z.string().max(200).nullable(),
  websiteUrl: z.string().max(2000).nullable(),
  sourceUrl: z.string().min(1).max(2000),
  sourceName: z.string().min(1).max(200),
  sourceRetrievedAt: z.string(),
  confidence: z.number().min(0).max(1),
  verificationStatus: z.enum(BUSINESS_DISCOVERY_VERIFICATION_STATUSES),
});
export type BusinessDiscoveryCandidate = z.infer<typeof BusinessDiscoveryCandidateSchema>;

export const DISCOVER_EXTERNAL_BUSINESSES_STATUSES = [
  "ok",
  "partial",
  "empty",
  "service_not_configured",
] as const;
export type DiscoverExternalBusinessesStatus = (typeof DISCOVER_EXTERNAL_BUSINESSES_STATUSES)[number];

export interface BusinessDiscoveryQuotaState {
  readonly used: number;
  readonly limit: number;
  readonly remaining: number;
  /** ISO date (yyyy-MM-dd, UTC) the quota next resets. */
  readonly resetDate: string;
}

export interface DiscoverExternalBusinessesResponse {
  readonly status: DiscoverExternalBusinessesStatus;
  readonly candidates: BusinessDiscoveryCandidate[];
  /** User-facing explanation when [status] isn't `"ok"` — never fabricated data standing in for a real result. */
  readonly message: string | null;
  readonly quota: BusinessDiscoveryQuotaState;
  readonly fromCache: boolean;
  /** Opaque cursor for a follow-up request to page further into a cached result set; `null` when there's nothing more. */
  readonly nextCacheCursor: string | null;
}

// ---------------------------------------------------------------------------
// Provider architecture
// ---------------------------------------------------------------------------

export interface GroundedBusinessSearchResult {
  /** Raw grounded text, already merged from every grounding chunk the search step returned — the *only* input the extraction step is allowed to read facts from. */
  readonly groundedText: string;
  readonly sources: ReadonlyArray<{ readonly url: string; readonly title: string }>;
}

/**
 * Performs a real-world web search grounded to the request's
 * destination/radius/categories. Implementations must never fabricate a
 * result: a failure, timeout, or "nothing found" all resolve to `null` — the
 * caller (`discoverExternalBusinessesHandler`) is responsible for turning
 * that into an honest empty/error response, never a fabricated one.
 */
export interface GroundedBusinessSearchProvider {
  search(request: DiscoverExternalBusinessesRequest): Promise<GroundedBusinessSearchResult | null>;
}

/**
 * Extracts structured candidate businesses from an already-grounded search
 * result. Must never invent a fact not present in [GroundedBusinessSearchResult.groundedText]
 * — returns as many (or as few, including zero) [RawExtractedBusiness]es as
 * the grounded text actually supports. Never throws; a parse/schema failure
 * resolves to an empty array.
 */
export interface BusinessExtractionProvider {
  extract(grounded: GroundedBusinessSearchResult, request: DiscoverExternalBusinessesRequest): Promise<RawExtractedBusiness[]>;
}

export interface BusinessDiscoveryCacheEntry {
  readonly candidates: BusinessDiscoveryCandidate[];
  readonly provider: string;
  readonly model: string | null;
}

/** `externalBusinessSearchCache/{queryHash}` — server-only, limited TTL. */
export interface BusinessDiscoveryCache {
  get(queryHash: string): Promise<BusinessDiscoveryCacheEntry | null>;
  set(queryHash: string, request: DiscoverExternalBusinessesRequest, entry: BusinessDiscoveryCacheEntry): Promise<void>;
}

/** `aiUsage/{uid}/days/{yyyyMMdd}` — trusted per-user daily search quota, free vs. Pro, tracked independently of event discovery's own `searchCount` field via a separate `businessDiscoverySearchCount` field on the same document. */
export interface BusinessDiscoveryQuotaService {
  /** Reads the caller's current quota state without consuming a search. */
  peek(uid: string): Promise<BusinessDiscoveryQuotaState>;
  /**
   * Atomically checks-and-consumes one search against the caller's daily
   * quota. Returns the resulting [BusinessDiscoveryQuotaState];
   * [BusinessDiscoveryQuotaState.remaining] is `0` (never negative) and no
   * consumption happens once already exhausted — the caller must check
   * `used < limit` on the *previous* peek before calling this, or inspect
   * whether this call actually incremented via a follow-up `peek`.
   */
  tryConsume(uid: string): Promise<{ readonly allowed: boolean; readonly state: BusinessDiscoveryQuotaState }>;
}
