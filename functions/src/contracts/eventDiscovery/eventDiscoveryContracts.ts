/**
 * Shared types/schemas for Gemini-powered external event discovery
 * (`GEMINI_EVENT_DISCOVERY.md`). Mirrors the layering of
 * `contracts/moderation/moderationContracts.ts` — kept separate from
 * `functions/gemini/discoverExternalEvents.ts` so provider implementations
 * and tests never need to import the callable itself.
 *
 * Two request/response shapes exist deliberately:
 * - [RawExtractedEventSchema] — the permissive shape asked of Gemini's
 *   structured-extraction step. Nothing here is trusted; every field may be
 *   wrong, missing, or (rarely) hallucinated, which is exactly why a
 *   completely separate, stricter validation pass
 *   (`services/eventDiscovery/candidateValidation.ts`) exists between this
 *   and the final [ExternalEventCandidate] the client ever sees.
 * - [ExternalEventCandidateSchema] — the validated, client-facing shape
 *   (this chunk's brief's exact "structured result schema" field list).
 *   Only candidates that survive every factuality check in
 *   `candidateValidation.ts` are ever constructed as this type.
 */
import { z } from "zod";

/** Reuses the Android `EventCategory` taxonomy (`domain/model/Event.kt`) so a discovered event's category lines up with LocalBuzz's own event categories — deliberately not the separate onboarding `InterestCategory` taxonomy (`TripGeminiContracts.kt` already documents that distinction for `Trip.interests`). */
export const EVENT_DISCOVERY_CATEGORIES = [
  "food", "live_music", "nightlife", "sports", "family", "outdoors",
  "arts_culture", "shopping", "community", "festival", "wellness", "travel", "other",
] as const;
export type EventDiscoveryCategory = (typeof EVENT_DISCOVERY_CATEGORIES)[number];

export const EVENT_DISCOVERY_COST_TYPES = ["free", "fixed", "range", "unknown"] as const;
export type EventDiscoveryCostType = (typeof EVENT_DISCOVERY_COST_TYPES)[number];

/** Never "verified"/"business_verified"/"admin_verified" — an externally-discovered candidate can only ever describe how well-attested the source material itself is, never a LocalBuzz verification claim (`APP_SPEC.md` §6.5, this chunk's brief: "Do not display externally sourced events as business-verified"). */
export const EVENT_DISCOVERY_VERIFICATION_STATUSES = ["source_confirmed", "partial_information", "low_confidence"] as const;
export type EventDiscoveryVerificationStatus = (typeof EVENT_DISCOVERY_VERIFICATION_STATUSES)[number];

const ISO_DATE = z.string().regex(/^\d{4}-\d{2}-\d{2}$/, "must be an ISO date (yyyy-MM-dd)");

export const DiscoverExternalEventsRequestSchema = z
  .object({
    tripId: z.string().min(1).max(200),
    destinationLabel: z.string().min(1).max(200),
    destinationLatitude: z.number().min(-90).max(90),
    destinationLongitude: z.number().min(-180).max(180),
    destinationTimezone: z.string().min(1).max(100),
    startDate: ISO_DATE,
    endDate: ISO_DATE,
    categories: z.array(z.enum(EVENT_DISCOVERY_CATEGORIES)).max(EVENT_DISCOVERY_CATEGORIES.length).default([]),
    freeOnly: z.boolean().default(false),
    familyFriendly: z.boolean().default(false),
    radiusMiles: z.number().min(1).max(200).default(25),
    /** Opaque pagination cursor into a previously-cached result set — never a client-constructed query itself. */
    cacheCursor: z.string().max(500).nullable().optional(),
  })
  .refine((v) => v.startDate <= v.endDate, { message: "startDate must not be after endDate", path: ["startDate"] });

export type DiscoverExternalEventsRequest = z.infer<typeof DiscoverExternalEventsRequestSchema>;

/** The permissive shape Gemini's structured-extraction step is asked to emit — one entry per candidate event it found in the grounded search results. Every field but the two source-attribution fields may be `null`; "unknown remains unknown" is enforced by never defaulting a missing fact to a guessed value. */
export const RawExtractedEventSchema = z.object({
  title: z.string().min(1).max(200),
  description: z.string().max(2000).nullable(),
  category: z.enum(EVENT_DISCOVERY_CATEGORIES).nullable(),
  organizerName: z.string().max(200).nullable(),
  venueName: z.string().max(200).nullable(),
  address: z.string().max(300).nullable(),
  latitude: z.number().min(-90).max(90).nullable(),
  longitude: z.number().min(-180).max(180).nullable(),
  /** ISO-8601 instant (with offset or `Z`) — never a bare date, since a trip-item candidate needs a real time when one exists. */
  startAt: z.string().nullable(),
  endAt: z.string().nullable(),
  timezone: z.string().max(100).nullable(),
  costType: z.enum(EVENT_DISCOVERY_COST_TYPES).nullable(),
  minimumCost: z.number().min(0).nullable(),
  maximumCost: z.number().min(0).nullable(),
  currency: z.string().max(10).nullable(),
  displayCost: z.string().max(100).nullable(),
  ticketUrl: z.string().max(2000).nullable(),
  sourceUrl: z.string().min(1).max(2000),
  sourceName: z.string().min(1).max(200),
  /** 0..1 — the extraction model's own confidence that every emitted field is actually supported by the grounded source text. */
  confidence: z.number().min(0).max(1),
  familyFriendly: z.boolean().nullable(),
  ageRestriction: z.string().max(100).nullable(),
  /** The extraction model's own signal that the source text describes this event as cancelled, postponed indefinitely, or otherwise no longer happening as scheduled. */
  cancelled: z.boolean().nullable(),
});
export type RawExtractedEvent = z.infer<typeof RawExtractedEventSchema>;

/** What we ask Gemini's structured-extraction call to return as a whole — a bare array, never wrapped, so a malformed/empty response is trivially distinguishable from a well-formed empty result. */
export const RawExtractedEventListSchema = z.array(RawExtractedEventSchema);

/** The validated, client-facing candidate shape — this chunk's brief's exact field list. Constructed only by `candidateValidation.ts`, never directly from a raw Gemini response. */
export const ExternalEventCandidateSchema = z.object({
  candidateId: z.string().min(1),
  title: z.string().min(1).max(200),
  description: z.string().max(2000).nullable(),
  category: z.enum(EVENT_DISCOVERY_CATEGORIES).nullable(),
  organizerName: z.string().max(200).nullable(),
  venueName: z.string().max(200).nullable(),
  address: z.string().max(300).nullable(),
  latitude: z.number().min(-90).max(90).nullable(),
  longitude: z.number().min(-180).max(180).nullable(),
  startAt: z.string(),
  endAt: z.string().nullable(),
  timezone: z.string().max(100).nullable(),
  costType: z.enum(EVENT_DISCOVERY_COST_TYPES).nullable(),
  minimumCost: z.number().min(0).nullable(),
  maximumCost: z.number().min(0).nullable(),
  currency: z.string().max(10).nullable(),
  displayCost: z.string().max(100).nullable(),
  ticketUrl: z.string().max(2000).nullable(),
  sourceUrl: z.string().min(1).max(2000),
  sourceName: z.string().min(1).max(200),
  sourceRetrievedAt: z.string(),
  confidence: z.number().min(0).max(1),
  verificationStatus: z.enum(EVENT_DISCOVERY_VERIFICATION_STATUSES),
  familyFriendly: z.boolean().nullable(),
  ageRestriction: z.string().max(100).nullable(),
});
export type ExternalEventCandidate = z.infer<typeof ExternalEventCandidateSchema>;

export const DISCOVER_EXTERNAL_EVENTS_STATUSES = [
  "ok",
  "partial",
  "empty",
  "service_not_configured",
] as const;
export type DiscoverExternalEventsStatus = (typeof DISCOVER_EXTERNAL_EVENTS_STATUSES)[number];

export interface QuotaState {
  readonly used: number;
  readonly limit: number;
  readonly remaining: number;
  /** ISO date (yyyy-MM-dd, UTC) the quota next resets. */
  readonly resetDate: string;
}

export interface DiscoverExternalEventsResponse {
  readonly status: DiscoverExternalEventsStatus;
  readonly candidates: ExternalEventCandidate[];
  /** User-facing explanation when [status] isn't `"ok"` — never fabricated data standing in for a real result. */
  readonly message: string | null;
  readonly quota: QuotaState;
  readonly fromCache: boolean;
  /** Opaque cursor for a follow-up request to page further into a cached result set; `null` when there's nothing more. */
  readonly nextCacheCursor: string | null;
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
 * destination/dates/filters. Implementations must never fabricate a result:
 * a failure, timeout, or "nothing found" all resolve to `null` — the caller
 * (`discoverExternalEventsHandler`) is responsible for turning that into an
 * honest empty/error response, never a fabricated one.
 */
export interface GroundedEventSearchProvider {
  search(request: DiscoverExternalEventsRequest): Promise<GroundedSearchResult | null>;
}

/**
 * Extracts structured candidate events from an already-grounded search
 * result. Must never invent a fact not present in [GroundedSearchResult.groundedText]
 * — returns as many (or as few, including zero) [RawExtractedEvent]s as the
 * grounded text actually supports. Never throws; a parse/schema failure
 * resolves to an empty array.
 */
export interface EventExtractionProvider {
  extract(grounded: GroundedSearchResult, request: DiscoverExternalEventsRequest): Promise<RawExtractedEvent[]>;
}

export interface EventDiscoveryCacheEntry {
  readonly candidates: ExternalEventCandidate[];
  readonly provider: string;
  readonly model: string | null;
}

/** `externalSearchCache/{queryHash}` (`DATA_MODEL.md`) — server-only, limited TTL. */
export interface EventDiscoveryCache {
  get(queryHash: string): Promise<EventDiscoveryCacheEntry | null>;
  set(queryHash: string, request: DiscoverExternalEventsRequest, entry: EventDiscoveryCacheEntry): Promise<void>;
}

/** `aiUsage/{uid}/days/{yyyyMMdd}` (`DATA_MODEL.md`) — trusted per-user daily search quota, free vs. Pro. */
export interface EventDiscoveryQuotaService {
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
