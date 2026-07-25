/**
 * Trip-scoped, source-backed external event discovery
 * (`GEMINI_EVENT_DISCOVERY.md`). Follows the exact backend-flow this
 * chunk's brief specifies: authenticate -> App Check -> validate -> load
 * and own-check the trip -> compare against canonical trip data -> resolve
 * quota -> hash the query -> check cache -> call the grounded-search
 * provider -> extract structured events -> validate every one -> dedupe ->
 * reject stale/out-of-range -> cache -> return.
 *
 * **Not exported from `functions/src/index.ts`** and **not deployed in this
 * environment** — same Spark-plan constraint as every other Cloud Function
 * in this repo (`recordEngagement.ts`/`moderateBuzzMessage.ts`'s doc
 * comments). Built and tested against the Firestore emulator so it's ready
 * the moment a future integration pass adds the export and the project
 * upgrades to Blaze — see `feature/trips/discovery/INTEGRATION_REQUIREMENTS.md`.
 */
import { createHash, randomUUID } from "crypto";
import { onCall, HttpsError, type CallableRequest } from "firebase-functions/v2/https";
import { defineSecret } from "firebase-functions/params";
import { logger } from "firebase-functions/v2";
import { environment } from "../../config/environment";
import { firestore } from "../../config/firebaseAdmin";
import {
  DiscoverExternalEventsRequestSchema,
  type DiscoverExternalEventsRequest,
  type DiscoverExternalEventsResponse,
  type EventExtractionProvider,
  type GroundedEventSearchProvider,
  type QuotaState,
} from "../../contracts/eventDiscovery/eventDiscoveryContracts";
import { validateExtractedCandidates } from "../../services/eventDiscovery/candidateValidation";
import { computeQueryHash, FirestoreEventDiscoveryCache } from "../../services/eventDiscovery/eventDiscoveryCache";
import {
  FirestoreEventDiscoveryQuotaService,
  resolveIsProForQuota,
} from "../../services/eventDiscovery/eventDiscoveryQuota";
import { GeminiGroundedEventSearchProvider } from "../../services/eventDiscovery/geminiGroundedSearchProvider";
import { GeminiEventExtractionProvider } from "../../services/eventDiscovery/geminiExtractionProvider";
import {
  DisabledEventExtractionProvider,
  DisabledGroundedEventSearchProvider,
} from "../../services/eventDiscovery/disabledEventDiscoveryProviders";
import {
  FakeEventExtractionProvider,
  FakeGroundedEventSearchProvider,
} from "../../services/eventDiscovery/fakeEventDiscoveryProviders";

/** Firebase Secret Manager-backed, matching `moderateBuzzMessage.ts`'s `geminiApiKeySecret` precedent — each callable declares its own dependency on the same secret name (standard Firebase pattern, not a duplicate registration). */
export const geminiApiKeySecret = defineSecret("GEMINI_API_KEY");

const PAGE_SIZE = 10;
/** How far (miles) a request's destination may sit from the trip's own canonical destination before it's treated as a mismatch rather than "searching a specific spot within the trip area" — `APP_SPEC.md` §8: never trust client-provided destination. */
const DESTINATION_MISMATCH_TOLERANCE_MILES = 100;
const EARTH_RADIUS_MILES = 3958.8;

export class DiscoverExternalEventsValidationError extends Error {}
export class DiscoverExternalEventsNotFoundError extends Error {}
export class DiscoverExternalEventsForbiddenError extends Error {}
export class DiscoverExternalEventsMismatchError extends Error {}
export class DiscoverExternalEventsQuotaExceededError extends Error {
  constructor(public readonly quota: QuotaState) {
    super("Daily event-search quota exceeded.");
  }
}

export interface DiscoverExternalEventsProviders {
  readonly searchProvider: GroundedEventSearchProvider;
  readonly extractionProvider: EventExtractionProvider;
  readonly serviceConfigured: boolean;
  readonly providerName: string;
  readonly modelName: string | null;
}

function haversineMiles(lat1: number, lon1: number, lat2: number, lon2: number): number {
  const toRad = (deg: number) => (deg * Math.PI) / 180;
  const dLat = toRad(lat2 - lat1);
  const dLon = toRad(lon2 - lon1);
  const a = Math.sin(dLat / 2) ** 2 + Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLon / 2) ** 2;
  return 2 * EARTH_RADIUS_MILES * Math.asin(Math.sqrt(a));
}

function safeUidForLogging(uid: string): string {
  return createHash("sha256").update(uid).digest("hex").slice(0, 16);
}

function paginate(candidates: DiscoverExternalEventsResponse["candidates"], cursor: string | null | undefined) {
  const offset = (() => {
    const parsed = Number.parseInt(cursor ?? "0", 10);
    return Number.isFinite(parsed) && parsed >= 0 ? parsed : 0;
  })();
  const page = candidates.slice(offset, offset + PAGE_SIZE);
  const nextCacheCursor = offset + PAGE_SIZE < candidates.length ? String(offset + PAGE_SIZE) : null;
  return { page, nextCacheCursor };
}

interface TripDoc {
  ownerUid?: string;
  startDate?: string;
  endDate?: string;
  destinationGeo?: { latitude?: number; longitude?: number } | null;
}

/**
 * Exported separately from the callable wrapper (matching every other
 * handler in this codebase) so it's directly unit-testable against the
 * Firestore emulator, with every provider/service injectable — tests use
 * the fake providers and never need a Gemini key.
 */
export async function discoverExternalEventsHandler(
  uid: string,
  rawInput: unknown,
  providers: DiscoverExternalEventsProviders,
  requestId: string = randomUUID(),
): Promise<DiscoverExternalEventsResponse> {
  const startedAt = Date.now();
  const parsed = DiscoverExternalEventsRequestSchema.safeParse(rawInput);
  if (!parsed.success) {
    throw new DiscoverExternalEventsValidationError(parsed.error.issues.map((issue) => issue.message).join("; "));
  }
  const request: DiscoverExternalEventsRequest = parsed.data;

  const tripSnap = await firestore.collection("trips").doc(request.tripId).get();
  if (!tripSnap.exists) {
    throw new DiscoverExternalEventsNotFoundError(`Trip ${request.tripId} does not exist`);
  }
  const trip = tripSnap.data() as TripDoc;
  if (trip.ownerUid !== uid) {
    throw new DiscoverExternalEventsForbiddenError("Only the trip's owner may search for events on it.");
  }

  // Never trust client-provided dates/destination -- re-validate against the trip's own canonical fields.
  if (trip.startDate && request.startDate < trip.startDate) {
    throw new DiscoverExternalEventsMismatchError("Search start date is before the trip's start date.");
  }
  if (trip.endDate && request.endDate > trip.endDate) {
    throw new DiscoverExternalEventsMismatchError("Search end date is after the trip's end date.");
  }
  const tripGeo = trip.destinationGeo;
  if (tripGeo && typeof tripGeo.latitude === "number" && typeof tripGeo.longitude === "number") {
    const distance = haversineMiles(request.destinationLatitude, request.destinationLongitude, tripGeo.latitude, tripGeo.longitude);
    if (!Number.isFinite(distance) || distance > DESTINATION_MISMATCH_TOLERANCE_MILES) {
      throw new DiscoverExternalEventsMismatchError("Search destination doesn't match this trip's destination.");
    }
  }

  const isPro = await resolveIsProForQuota(uid);
  const quotaService = new FirestoreEventDiscoveryQuotaService(isPro);
  const cache = new FirestoreEventDiscoveryCache();
  const queryHash = computeQueryHash(request);

  const cached = await cache.get(queryHash);
  if (cached) {
    const quotaState = await quotaService.peek(uid);
    const { page, nextCacheCursor } = paginate(cached.candidates, request.cacheCursor);
    logger.info("discoverExternalEvents cache hit", {
      requestId,
      uid: safeUidForLogging(uid),
      tripId: request.tripId,
      cacheHit: true,
      resultCount: cached.candidates.length,
      outcome: "ok",
    });
    return {
      status: cached.candidates.length === 0 ? "empty" : "ok",
      candidates: page,
      message: cached.candidates.length === 0 ? "No events were found for this search." : null,
      quota: quotaState,
      fromCache: true,
      nextCacheCursor,
    };
  }

  if (!providers.serviceConfigured) {
    logger.info("discoverExternalEvents not configured", { requestId, uid: safeUidForLogging(uid), tripId: request.tripId, outcome: "service_not_configured" });
    return {
      status: "service_not_configured",
      candidates: [],
      message: "External event search isn't set up yet. For now, you can add LocalBuzz's own events, or add items manually.",
      quota: await quotaService.peek(uid),
      fromCache: false,
      nextCacheCursor: null,
    };
  }

  const quotaPeek = await quotaService.peek(uid);
  if (quotaPeek.remaining <= 0) {
    logger.info("discoverExternalEvents quota exceeded", { requestId, uid: safeUidForLogging(uid), tripId: request.tripId, outcome: "quota_exceeded" });
    throw new DiscoverExternalEventsQuotaExceededError(quotaPeek);
  }
  const consumed = await quotaService.tryConsume(uid);
  if (!consumed.allowed) {
    logger.info("discoverExternalEvents quota exceeded (race)", { requestId, uid: safeUidForLogging(uid), tripId: request.tripId, outcome: "quota_exceeded" });
    throw new DiscoverExternalEventsQuotaExceededError(consumed.state);
  }

  const grounded = await providers.searchProvider.search(request);
  if (!grounded) {
    logger.info("discoverExternalEvents no grounded results", {
      requestId,
      uid: safeUidForLogging(uid),
      tripId: request.tripId,
      provider: providers.providerName,
      cacheHit: false,
      resultCount: 0,
      latencyMs: Date.now() - startedAt,
      outcome: "empty",
    });
    return {
      status: "empty",
      candidates: [],
      message: "No events were found for this search.",
      quota: consumed.state,
      fromCache: false,
      nextCacheCursor: null,
    };
  }

  const rawEvents = await providers.extractionProvider.extract(grounded, request);
  const { candidates, rejectedCount } = validateExtractedCandidates(rawEvents, request);

  await cache.set(queryHash, request, {
    candidates,
    provider: providers.providerName,
    model: providers.modelName,
  });

  const tokenEstimate = Math.ceil((grounded.groundedText.length + JSON.stringify(rawEvents).length) / 4);
  const status = candidates.length === 0 ? "empty" : rejectedCount > 0 ? "partial" : "ok";
  const message =
    status === "empty"
      ? rawEvents.length > 0
        ? "Search found information, but nothing could be verified as a real, upcoming event."
        : "No events were found for this search."
      : status === "partial"
        ? "Some results couldn't be fully verified and were excluded."
        : null;

  logger.info("discoverExternalEvents completed", {
    requestId,
    uid: safeUidForLogging(uid),
    tripId: request.tripId,
    provider: providers.providerName,
    model: providers.modelName,
    cacheHit: false,
    latencyMs: Date.now() - startedAt,
    resultCount: candidates.length,
    rejectionCount: rejectedCount,
    tokenEstimate,
    outcome: status,
  });

  const { page, nextCacheCursor } = paginate(candidates, request.cacheCursor);
  return {
    status,
    candidates: page,
    message,
    quota: consumed.state,
    fromCache: false,
    nextCacheCursor,
  };
}

function resolveProviders(): DiscoverExternalEventsProviders {
  const apiKey = geminiApiKeySecret.value();
  if (environment.isEmulator) {
    return {
      searchProvider: new FakeGroundedEventSearchProvider(),
      extractionProvider: new FakeEventExtractionProvider(),
      serviceConfigured: true,
      providerName: "fake",
      modelName: null,
    };
  }
  if (!apiKey) {
    return {
      searchProvider: new DisabledGroundedEventSearchProvider(),
      extractionProvider: new DisabledEventExtractionProvider(),
      serviceConfigured: false,
      providerName: "disabled",
      modelName: null,
    };
  }
  return {
    searchProvider: new GeminiGroundedEventSearchProvider(apiKey),
    extractionProvider: new GeminiEventExtractionProvider(apiKey),
    serviceConfigured: true,
    providerName: "gemini",
    modelName: "gemini-2.0-flash",
  };
}

export const discoverExternalEvents = onCall(
  {
    enforceAppCheck: environment.enforceAppCheck,
    secrets: [geminiApiKeySecret],
    timeoutSeconds: 60,
  },
  async (request: CallableRequest<unknown>): Promise<DiscoverExternalEventsResponse> => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Sign in required.");
    }

    try {
      return await discoverExternalEventsHandler(request.auth.uid, request.data, resolveProviders());
    } catch (error) {
      if (error instanceof DiscoverExternalEventsValidationError) {
        throw new HttpsError("invalid-argument", error.message);
      }
      if (error instanceof DiscoverExternalEventsNotFoundError) {
        throw new HttpsError("not-found", "That trip no longer exists.");
      }
      if (error instanceof DiscoverExternalEventsForbiddenError) {
        throw new HttpsError("permission-denied", error.message);
      }
      if (error instanceof DiscoverExternalEventsMismatchError) {
        throw new HttpsError("invalid-argument", error.message);
      }
      if (error instanceof DiscoverExternalEventsQuotaExceededError) {
        throw new HttpsError("resource-exhausted", "You've reached today's event-search limit.");
      }
      logger.error("discoverExternalEvents failed", {
        message: error instanceof Error ? error.message : "unknown error",
      });
      throw new HttpsError("internal", "Couldn't search for events right now.");
    }
  },
);
