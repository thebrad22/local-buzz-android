/**
 * Gemini-assisted itinerary optimization (`GEMINI_ITINERARY_OPTIMIZATION.md`).
 * **Not exported from `functions/src/index.ts`** (outside this chunk's
 * ownership — see `feature/trips/optimization/INTEGRATION_REQUIREMENTS.md`
 * for the exact export line) and **not deployed in this environment** — same
 * Spark-plan constraint as every other Function here
 * (`recordEngagement.ts`/`moderateBuzzMessage.ts`). Never writes the
 * itinerary itself — always returns a proposal only (backend flow step 15);
 * Android applies it only after explicit user Accept.
 */
import { onCall, HttpsError, type CallableRequest } from "firebase-functions/v2/https";
import { defineSecret } from "firebase-functions/params";
import { logger } from "firebase-functions/v2";
import { environment } from "../../config/environment";
import { firestore } from "../../config/firebaseAdmin";
import {
  OptimizeTripRequestSchema,
  type ItineraryOptimizationProvider,
  type TripItemModelInput,
  type TripItemRecord,
  type TripOptimizationProposal,
  type TripOptimizationQuotaService,
  type TripOptimizationValidator,
  type TripRecord,
} from "../../contracts/itineraryOptimization/itineraryOptimizationContracts";
import { BasicOptimizationAdapter } from "../../services/itineraryOptimization/basicOptimizationAdapter";
import { computeConflictWarnings, computeDistanceWarnings } from "../../services/itineraryOptimization/conflictCheck";
import { DisabledItineraryOptimizationProvider } from "../../services/itineraryOptimization/disabledItineraryOptimizationProvider";
import { FakeItineraryOptimizationProvider } from "../../services/itineraryOptimization/fakeItineraryOptimizationProvider";
import { GeminiItineraryOptimizationProvider } from "../../services/itineraryOptimization/geminiItineraryOptimizationProvider";
import { dailyOptimizationLimitFor, FirestoreTripOptimizationQuotaService } from "../../services/itineraryOptimization/quotaService";
import { DefaultTripOptimizationValidator } from "../../services/itineraryOptimization/validator";

/** Firebase Secret Manager-backed — never read from `config/environment.ts` (non-secret only). Same secret `moderateBuzzMessage.ts` already defines; Secret Manager allows the same secret to be declared in more than one Function. */
export const geminiApiKeySecret = defineSecret("GEMINI_API_KEY");

export class OptimizeTripValidationError extends Error {}
export class OptimizeTripNotFoundError extends Error {}
export class OptimizeTripForbiddenError extends Error {}
export class OptimizeTripNoItemsError extends Error {}
export class OptimizeTripStaleTripError extends Error {}
export class OptimizeTripQuotaExceededError extends Error {
  constructor(
    public readonly used: number,
    public readonly limit: number,
  ) {
    super("Daily itinerary-optimization quota exceeded.");
  }
}

/**
 * Injected data access so this handler is directly unit-testable with plain
 * in-memory fakes — no Firestore emulator needed. This deliberately departs
 * from `moderateBuzzMessageHandler`/`reviewVerificationRequestHandler`
 * (which import the Admin SDK `firestore` singleton directly and are tested
 * under `test:rules` against a real emulator): this chunk's test file must
 * live at `functions/test/itineraryOptimization/` (file-ownership
 * boundary), which runs under the default no-emulator `npm test`, not
 * `test:rules`. See `FEATURE_STATUS.md` for the full rationale.
 */
export interface OptimizeTripDataAccess {
  getTrip(tripId: string): Promise<TripRecord | null>;
  getTripItems(tripId: string): Promise<TripItemRecord[]>;
  isProEntitled(uid: string): Promise<boolean>;
}

export interface OptimizeTripDeps {
  dataAccess: OptimizeTripDataAccess;
  quotaService: TripOptimizationQuotaService;
  validator: TripOptimizationValidator;
  provider: ItineraryOptimizationProvider;
  fallbackProvider?: ItineraryOptimizationProvider;
  now?: () => Date;
}

function toModelInput(item: TripItemRecord): TripItemModelInput {
  return {
    itemId: item.id,
    title: item.title,
    date: item.date,
    startTime: item.startTime,
    endTime: item.endTime,
    isFixed: item.isFixed,
    hasLocation: item.latitude !== null && item.longitude !== null,
    latitude: item.latitude,
    longitude: item.longitude,
    sortOrder: item.sortOrder,
  };
}

/** `itemCount:maxUpdatedAtMillis` — cheap, order-independent fingerprint of "have these items changed since I last looked." */
function computeItemsVersion(items: TripItemRecord[]): string {
  const maxUpdatedAt = items.reduce((max, item) => Math.max(max, item.updatedAtMillis ?? 0), 0);
  return `${items.length}:${maxUpdatedAt}`;
}

/**
 * Exported separately from the callable wrapper (matching
 * `moderateBuzzMessageHandler`'s pattern) so it's directly unit-testable.
 * Implements the brief's 16-step backend flow (auth is checked by the
 * caller/`onCall` wrapper below — step 1/2 are Firebase-managed, not part of
 * this function's own logic).
 */
export async function optimizeTripHandler(
  uid: string,
  rawInput: unknown,
  deps: OptimizeTripDeps,
): Promise<TripOptimizationProposal> {
  // Step 3: validate input.
  const parsed = OptimizeTripRequestSchema.safeParse(rawInput);
  if (!parsed.success) {
    throw new OptimizeTripValidationError(parsed.error.issues.map((issue) => issue.message).join("; "));
  }
  const request = parsed.data;

  // Step 4: load trip.
  const trip = await deps.dataAccess.getTrip(request.tripId);
  if (!trip) {
    throw new OptimizeTripNotFoundError(`Trip ${request.tripId} does not exist`);
  }

  // Step 5: verify ownership.
  if (trip.ownerUid !== uid) {
    throw new OptimizeTripForbiddenError("Only the trip's owner can request optimization.");
  }

  // Step 6: load canonical trip items.
  const canonicalItems = await deps.dataAccess.getTripItems(request.tripId);
  if (canonicalItems.length === 0) {
    throw new OptimizeTripNoItemsError("This trip has no items to optimize yet.");
  }

  const itemsVersion = computeItemsVersion(canonicalItems);
  if (request.clientItemsVersion && request.clientItemsVersion !== itemsVersion) {
    throw new OptimizeTripStaleTripError("The trip changed since you last viewed it — refresh before requesting optimization.");
  }

  // Step 7: load trusted entitlement.
  const isPro = await deps.dataAccess.isProEntitled(uid);

  // Step 8 / 16: enforce quota and record usage in one transaction.
  const dailyLimit = dailyOptimizationLimitFor(isPro);
  const quota = await deps.quotaService.checkAndConsume(uid, dailyLimit);
  if (!quota.allowed) {
    throw new OptimizeTripQuotaExceededError(quota.used, quota.limit);
  }

  // Step 9: convert canonical data into minimal model input.
  const modelInputs = canonicalItems.map(toModelInput);
  const providerInput = { request, trip, items: modelInputs };

  // Step 10: call optimization provider.
  let result = await deps.provider.optimize(providerInput);
  let usedFallback = false;

  const fallback = deps.fallbackProvider ?? new BasicOptimizationAdapter();
  if (result.status !== "ok") {
    logger.warn("optimizeTrip: primary provider unavailable, falling back to Basic Optimization", { status: result.status });
    result = await fallback.optimize(providerInput);
    usedFallback = true;
  }

  // Step 11-13: validate structured response; reject unknown item IDs / fixed-item moves.
  // (Altered factual fields are rejected earlier, by construction — see
  // `GeminiOptimizationResponseSchema`'s doc comment: the schema has no
  // field for title/address/coordinates/price/venue/source/verification.)
  if (result.status === "ok" && result.response) {
    const validation = deps.validator.validate(result.response, modelInputs);
    if (!validation.ok) {
      logger.error("optimizeTrip: model response failed validation, falling back to Basic Optimization", {
        issues: validation.issues,
      });
      result = await fallback.optimize(providerInput);
      usedFallback = true;
    }
  }

  if (result.status !== "ok" || !result.response) {
    // The Basic adapter always succeeds against non-empty items; reaching
    // here means a caller supplied a broken fallbackProvider (only possible
    // in a test).
    throw new Error("optimizeTrip: no provider produced a usable proposal.");
  }

  // Step 14: deterministic conflict / distance checks, layered on top of any provider's output.
  const conflictWarnings = computeConflictWarnings(modelInputs, result.response.dayPlans);
  const distanceWarnings = computeDistanceWarnings(modelInputs, result.response.dayPlans);

  // Step 15: return the proposal — never applied here.
  const now = (deps.now ?? (() => new Date()))();
  return {
    proposalId: `${uid}_${now.getTime()}`,
    tripId: request.tripId,
    generatedAt: now.toISOString(),
    model: result.modelName,
    usedFallback,
    itemsVersion,
    dayPlans: result.response.dayPlans,
    changes: result.response.changes,
    warnings: [...result.response.warnings, ...conflictWarnings, ...distanceWarnings],
    alternatives: result.response.alternatives.map((alternative) => ({ ...alternative, isUnverifiedSuggestion: true as const })),
    summary: result.response.summary,
    limitations: result.response.limitations,
    quota: { used: quota.used, limit: quota.limit },
  };
}

/** Real Firestore-backed data access for the deployed callable — see `OptimizeTripDataAccess`'s doc comment for why tests use an in-memory fake instead. */
class FirestoreOptimizeTripDataAccess implements OptimizeTripDataAccess {
  async getTrip(tripId: string): Promise<TripRecord | null> {
    const snap = await firestore.collection("trips").doc(tripId).get();
    if (!snap.exists) return null;
    const data = snap.data() ?? {};
    return {
      id: snap.id,
      ownerUid: data.ownerUid as string,
      startDate: data.startDate as string,
      endDate: data.endDate as string,
      timezone: (data.timezone as string | undefined) ?? null,
      pace: (data.pace as string | undefined) ?? "balanced",
      transportMode: (data.transportMode as string | undefined) ?? "mixed",
      status: (data.status as string | undefined) ?? "active",
    };
  }

  async getTripItems(tripId: string): Promise<TripItemRecord[]> {
    const snap = await firestore.collection("trips").doc(tripId).collection("items").get();
    return snap.docs.map((doc) => {
      const data = doc.data();
      const geo = data.geo as FirebaseFirestore.GeoPoint | undefined;
      const updatedAt = data.updatedAt as FirebaseFirestore.Timestamp | undefined;
      return {
        id: doc.id,
        type: (data.type as string | undefined) ?? "custom",
        title: (data.title as string | undefined) ?? "",
        date: (data.date as string | undefined) ?? null,
        startTime: (data.startTime as string | undefined) ?? null,
        endTime: (data.endTime as string | undefined) ?? null,
        venueName: (data.venueName as string | undefined) ?? null,
        latitude: geo ? geo.latitude : null,
        longitude: geo ? geo.longitude : null,
        sortOrder: (data.sortOrder as number | undefined) ?? 0,
        isFixed: (data.isFixed as boolean | undefined) ?? false,
        updatedAtMillis: updatedAt ? updatedAt.toMillis() : null,
      };
    });
  }

  async isProEntitled(uid: string): Promise<boolean> {
    const snap = await firestore.collection("entitlements").doc(uid).get();
    if (!snap.exists) return false;
    const active = (snap.data()?.activeEntitlements as string[] | undefined) ?? [];
    return active.includes("pro");
  }
}

function resolveProvider(): ItineraryOptimizationProvider {
  if (environment.isEmulator) {
    return new FakeItineraryOptimizationProvider();
  }
  const apiKey = geminiApiKeySecret.value();
  return apiKey ? new GeminiItineraryOptimizationProvider(apiKey) : new DisabledItineraryOptimizationProvider();
}

export const optimizeTrip = onCall(
  {
    enforceAppCheck: environment.enforceAppCheck,
    secrets: [geminiApiKeySecret],
  },
  async (request: CallableRequest<unknown>): Promise<TripOptimizationProposal> => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Sign in required.");
    }

    const deps: OptimizeTripDeps = {
      dataAccess: new FirestoreOptimizeTripDataAccess(),
      quotaService: new FirestoreTripOptimizationQuotaService(firestore),
      validator: new DefaultTripOptimizationValidator(),
      provider: resolveProvider(),
      fallbackProvider: new BasicOptimizationAdapter(),
    };

    try {
      const proposal = await optimizeTripHandler(request.auth.uid, request.data, deps);
      logger.info("optimizeTrip invoked", { tripId: proposal.tripId, model: proposal.model, usedFallback: proposal.usedFallback });
      return proposal;
    } catch (error) {
      if (error instanceof OptimizeTripValidationError) {
        throw new HttpsError("invalid-argument", error.message);
      }
      if (error instanceof OptimizeTripNotFoundError) {
        throw new HttpsError("not-found", "That trip no longer exists.");
      }
      if (error instanceof OptimizeTripForbiddenError) {
        throw new HttpsError("permission-denied", error.message);
      }
      if (error instanceof OptimizeTripNoItemsError) {
        throw new HttpsError("failed-precondition", error.message);
      }
      if (error instanceof OptimizeTripStaleTripError) {
        throw new HttpsError("failed-precondition", error.message);
      }
      if (error instanceof OptimizeTripQuotaExceededError) {
        throw new HttpsError("resource-exhausted", "You've reached today's itinerary-optimization limit.");
      }
      logger.error("optimizeTrip failed", { message: error instanceof Error ? error.message : "unknown error" });
      throw new HttpsError("internal", "Couldn't generate an optimization proposal.");
    }
  },
);
