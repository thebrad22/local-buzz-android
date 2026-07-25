/**
 * Shared types/schemas for Gemini-assisted itinerary optimization
 * (`GEMINI_ITINERARY_OPTIMIZATION.md`). Kept separate from
 * `functions/src/functions/gemini/optimizeTrip.ts` so provider
 * implementations (`functions/src/services/itineraryOptimization/`) never
 * import the callable itself, matching this repo's existing
 * `contracts/moderation/moderationContracts.ts` split.
 *
 * **Why factual fields can never be altered "by construction"**: every
 * schema below that carries model output (`GeminiChangeSchema`,
 * `GeminiOptimizationResponseSchema`, all `.strict()`) has no field for
 * title, address, coordinates, price, venue, source URL, or verification
 * status — a model response attempting to introduce one fails schema
 * validation outright (`optimizeTrip.ts` step 11) before any semantic check
 * even runs. This mirrors `BasicItineraryOptimizer.kt`'s own doc comment:
 * "never alter factual event times... true by construction rather than by a
 * separate guard."
 */
import { z } from "zod";

const ISO_DATE_RE = /^\d{4}-\d{2}-\d{2}$/;

// ---- Request (client input) ----

export const TRIP_PACE_VALUES = ["relaxed", "balanced", "packed"] as const;
export const TRANSPORT_MODE_VALUES = ["walking", "driving", "transit", "mixed"] as const;
export const BUDGET_SENSITIVITY_VALUES = ["not_sensitive", "budget_conscious", "splurge_ok"] as const;
/** "Start-day preference"/"End-day preference" from the brief's Preferences UI — deliberately coarse, not a specific time. */
export const DAY_EDGE_PREFERENCE_VALUES = ["early_start", "standard", "late_start"] as const;
export const MEAL_SPACING_PREFERENCE_VALUES = ["frequent_breaks", "standard", "minimal_breaks"] as const;

export const OptimizeTripRequestSchema = z
  .object({
    tripId: z.string().min(1).max(200),
    pace: z.enum(TRIP_PACE_VALUES),
    transportMode: z.enum(TRANSPORT_MODE_VALUES),
    maximumActivitiesPerDay: z.number().int().min(1).max(20).nullable().optional(),
    minimizeTravel: z.boolean(),
    /** Stable interest category IDs only — never free text (matches `TripGeminiContracts.kt`'s existing convention). */
    prioritizeInterests: z.array(z.string().min(1).max(50)).max(20).optional(),
    budgetSensitivity: z.enum(BUDGET_SENSITIVITY_VALUES).nullable().optional(),
    startDayPreference: z.enum(DAY_EDGE_PREFERENCE_VALUES).nullable().optional(),
    endDayPreference: z.enum(DAY_EDGE_PREFERENCE_VALUES).nullable().optional(),
    mealSpacingPreference: z.enum(MEAL_SPACING_PREFERENCE_VALUES).nullable().optional(),
    /** Free text, but capped and never treated as anything but a hint appended to the prompt — never used to bypass validation. */
    additionalSafeConstraints: z.string().max(500).nullable().optional(),
    /** Echoed back so the caller can detect the trip changed underneath the request — see `optimizeTrip.ts` step re: stale detection input. */
    clientItemsVersion: z.string().max(200).nullable().optional(),
  })
  .strict();

export type OptimizeTripRequest = z.infer<typeof OptimizeTripRequestSchema>;

// ---- Canonical trip data (read from Firestore, trusted) ----

export interface TripRecord {
  id: string;
  ownerUid: string;
  startDate: string;
  endDate: string;
  timezone: string | null;
  pace: string;
  transportMode: string;
  status: string;
}

export interface TripItemRecord {
  id: string;
  type: string;
  title: string;
  date: string | null;
  startTime: string | null;
  endTime: string | null;
  venueName: string | null;
  latitude: number | null;
  longitude: number | null;
  sortOrder: number;
  isFixed: boolean;
  updatedAtMillis: number | null;
}

/** The "minimal model input" step 9 of the backend flow produces — deliberately excludes address, cost, notes, source URL, and verification status (not needed to reorder/group, and minimizes what's sent off-device). */
export interface TripItemModelInput {
  itemId: string;
  title: string;
  date: string | null;
  startTime: string | null;
  endTime: string | null;
  isFixed: boolean;
  hasLocation: boolean;
  latitude: number | null;
  longitude: number | null;
  sortOrder: number;
}

// ---- Model output (raw, before server trust is extended to it) ----

export const CHANGE_TYPE_VALUES = [
  "move",
  "reorder",
  "keep",
  "suggest_removal",
  "suggest_alternative",
  "add_optional_break",
] as const;
export type ChangeType = (typeof CHANGE_TYPE_VALUES)[number];

export const WARNING_TYPE_VALUES = [
  "conflict_remaining",
  "conflict_resolved",
  "distance",
  "time",
  "low_confidence",
] as const;
export type WarningType = (typeof WARNING_TYPE_VALUES)[number];

export const GeminiChangeSchema = z
  .object({
    itemId: z.string().min(1).max(200),
    changeType: z.enum(CHANGE_TYPE_VALUES),
    oldDay: z.string().regex(ISO_DATE_RE).nullable(),
    newDay: z.string().regex(ISO_DATE_RE).nullable(),
    oldOrder: z.number().int().min(0).max(100_000).nullable(),
    newOrder: z.number().int().min(0).max(100_000).nullable(),
    reason: z.string().min(1).max(500),
  })
  .strict();
export type GeminiChange = z.infer<typeof GeminiChangeSchema>;

export const GeminiDayPlanSchema = z
  .object({
    date: z.string().regex(ISO_DATE_RE),
    itemIds: z.array(z.string().min(1).max(200)).max(50),
  })
  .strict();
export type GeminiDayPlan = z.infer<typeof GeminiDayPlanSchema>;

export const GeminiWarningSchema = z
  .object({
    type: z.enum(WARNING_TYPE_VALUES),
    itemIds: z.array(z.string().min(1).max(200)).max(50),
    message: z.string().min(1).max(500),
  })
  .strict();
export type GeminiWarning = z.infer<typeof GeminiWarningSchema>;

/** `isUnverifiedSuggestion` is always `true` and never settable by the model — added server-side, not part of what the model returns (see `GeminiOptimizationResponseSchema`). */
export const GeminiAlternativeSchema = z
  .object({
    forItemId: z.string().min(1).max(200).nullable(),
    title: z.string().min(1).max(150),
    description: z.string().min(1).max(500),
  })
  .strict();
export type GeminiAlternative = z.infer<typeof GeminiAlternativeSchema>;

/** The raw shape expected back from a real Gemini structured-output call — validated before any of it is trusted (backend flow step 11). */
export const GeminiOptimizationResponseSchema = z
  .object({
    dayPlans: z.array(GeminiDayPlanSchema).max(60),
    changes: z.array(GeminiChangeSchema).max(200),
    warnings: z.array(GeminiWarningSchema).max(100),
    alternatives: z.array(GeminiAlternativeSchema).max(20),
    summary: z.string().min(1).max(1000),
    limitations: z.array(z.string().min(1).max(300)).max(20),
  })
  .strict();
export type GeminiOptimizationResponse = z.infer<typeof GeminiOptimizationResponseSchema>;

export interface TripOptimizationAlternative extends GeminiAlternative {
  readonly isUnverifiedSuggestion: true;
}

/** The full response `optimizeTrip` returns — never applied server-side (backend flow step 15: "return proposal without applying it"). */
export interface TripOptimizationProposal {
  proposalId: string;
  tripId: string;
  generatedAt: string;
  model: string;
  usedFallback: boolean;
  /** Echoes a fingerprint of the canonical items this proposal was generated against (`itemCount:maxUpdatedAtMillis`) — the client stores this alongside the proposal and both re-sends it as `clientItemsVersion` on a later request and compares it to a fresh read before applying, so a trip edited after generation is never silently applied against. */
  itemsVersion: string;
  dayPlans: GeminiDayPlan[];
  changes: GeminiChange[];
  warnings: GeminiWarning[];
  alternatives: TripOptimizationAlternative[];
  summary: string;
  limitations: string[];
  quota: { used: number; limit: number };
}

// ---- Provider architecture ----

export interface ItineraryOptimizationProviderInput {
  request: OptimizeTripRequest;
  trip: TripRecord;
  items: TripItemModelInput[];
}

export type ItineraryOptimizationProviderStatus = "ok" | "unavailable" | "invalid_response" | "timeout";

export interface ItineraryOptimizationProviderResult {
  status: ItineraryOptimizationProviderStatus;
  modelName: string;
  response: GeminiOptimizationResponse | null;
}

/**
 * A provider that never throws — every failure mode (missing config,
 * network error, timeout, malformed/unparseable JSON, schema mismatch)
 * degrades to a non-"ok" [ItineraryOptimizationProviderResult], matching
 * `ModerationProvider`'s existing "callers never need a try/catch" contract.
 */
export interface ItineraryOptimizationProvider {
  optimize(input: ItineraryOptimizationProviderInput): Promise<ItineraryOptimizationProviderResult>;
}

// ---- Quota ----

export const FREE_DAILY_OPTIMIZATION_QUOTA = 1;
export const PRO_DAILY_OPTIMIZATION_QUOTA = 10;

export interface QuotaCheckResult {
  allowed: boolean;
  used: number;
  limit: number;
}

/** Trusted backend entitlement check only — a client can never grant itself extra quota (brief: "Clients cannot grant extra quota"). */
export interface TripOptimizationQuotaService {
  checkAndConsume(uid: string, dailyLimit: number): Promise<QuotaCheckResult>;
}

// ---- Validation ----

export interface ValidationIssue {
  code:
    | "unknown_item_id"
    | "duplicate_change"
    | "fixed_item_moved"
    | "invalid_order"
    | "unknown_day_plan_item_id";
  itemId: string | null;
  message: string;
}

export interface ValidationOutcome {
  ok: boolean;
  issues: ValidationIssue[];
}

/** Semantic validation against the *canonical* trip items — distinct from `GeminiOptimizationResponseSchema`'s shape-only check (backend flow steps 12–13). */
export interface TripOptimizationValidator {
  validate(response: GeminiOptimizationResponse, canonicalItems: TripItemModelInput[]): ValidationOutcome;
}
