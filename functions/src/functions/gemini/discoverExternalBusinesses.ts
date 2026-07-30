/**
 * Source-backed external business discovery — the business counterpart to
 * `discoverExternalEvents.ts`. Follows the same backend flow: authenticate
 * -> App Check -> validate -> resolve quota -> hash the query -> check cache
 * -> call the grounded-search provider -> extract structured businesses ->
 * validate every one -> dedupe -> exclude anything matching an
 * already-registered business -> cache -> return.
 *
 * Unlike event discovery, there's no trip to load/own-check: this search
 * isn't scoped to a trip, so the only ownership context is the caller's own
 * `uid` (used for quota).
 *
 * Exported from `functions/src/index.ts` alongside `discoverExternalEvents`
 * — not actually deployed while the project stays on the Firebase Spark
 * plan (no callable Functions are deployed today), but built and tested
 * against the Firestore emulator so it's ready the moment that changes.
 */
import { createHash, randomUUID } from "crypto";
import { onCall, HttpsError, type CallableRequest } from "firebase-functions/v2/https";
import { defineSecret } from "firebase-functions/params";
import { logger } from "firebase-functions/v2";
import { environment } from "../../config/environment";
import {
  DiscoverExternalBusinessesRequestSchema,
  type BusinessDiscoveryQuotaState,
  type BusinessExtractionProvider,
  type DiscoverExternalBusinessesRequest,
  type DiscoverExternalBusinessesResponse,
  type GroundedBusinessSearchProvider,
} from "../../contracts/businessDiscovery/businessDiscoveryContracts";
import { validateExtractedCandidates } from "../../services/businessDiscovery/candidateValidation";
import { excludeRegisteredBusinesses } from "../../services/businessDiscovery/excludeRegisteredBusinesses";
import { computeQueryHash, FirestoreBusinessDiscoveryCache } from "../../services/businessDiscovery/businessDiscoveryCache";
import {
  FirestoreBusinessDiscoveryQuotaService,
  resolveIsProForQuota,
} from "../../services/businessDiscovery/businessDiscoveryQuota";
import { GeminiGroundedBusinessSearchProvider } from "../../services/businessDiscovery/geminiGroundedBusinessSearchProvider";
import { GeminiBusinessExtractionProvider } from "../../services/businessDiscovery/geminiBusinessExtractionProvider";
import {
  DisabledBusinessExtractionProvider,
  DisabledGroundedBusinessSearchProvider,
} from "../../services/businessDiscovery/disabledBusinessDiscoveryProviders";
import {
  FakeBusinessExtractionProvider,
  FakeGroundedBusinessSearchProvider,
} from "../../services/businessDiscovery/fakeBusinessDiscoveryProviders";

/** Firebase Secret Manager-backed. Redeclaring `defineSecret("GEMINI_API_KEY")` here (rather than importing `discoverExternalEvents.ts`'s own `geminiApiKeySecret`) matches that file's own precedent of each callable declaring its own dependency on the same secret name — a standard Firebase pattern, not a duplicate registration. */
export const geminiApiKeySecret = defineSecret("GEMINI_API_KEY");

const PAGE_SIZE = 10;

export class DiscoverExternalBusinessesValidationError extends Error {}
export class DiscoverExternalBusinessesQuotaExceededError extends Error {
  constructor(public readonly quota: BusinessDiscoveryQuotaState) {
    super("Daily business-search quota exceeded.");
  }
}

export interface DiscoverExternalBusinessesProviders {
  readonly searchProvider: GroundedBusinessSearchProvider;
  readonly extractionProvider: BusinessExtractionProvider;
  readonly serviceConfigured: boolean;
  readonly providerName: string;
  readonly modelName: string | null;
}

function safeUidForLogging(uid: string): string {
  return createHash("sha256").update(uid).digest("hex").slice(0, 16);
}

function paginate(candidates: DiscoverExternalBusinessesResponse["candidates"], cursor: string | null | undefined) {
  const offset = (() => {
    const parsed = Number.parseInt(cursor ?? "0", 10);
    return Number.isFinite(parsed) && parsed >= 0 ? parsed : 0;
  })();
  const page = candidates.slice(offset, offset + PAGE_SIZE);
  const nextCacheCursor = offset + PAGE_SIZE < candidates.length ? String(offset + PAGE_SIZE) : null;
  return { page, nextCacheCursor };
}

/**
 * Exported separately from the callable wrapper (matching every other
 * handler in this codebase) so it's directly unit-testable against the
 * Firestore emulator, with every provider/service injectable — tests use
 * the fake providers and never need a Gemini key.
 */
export async function discoverExternalBusinessesHandler(
  uid: string,
  rawInput: unknown,
  providers: DiscoverExternalBusinessesProviders,
  requestId: string = randomUUID(),
): Promise<DiscoverExternalBusinessesResponse> {
  const startedAt = Date.now();
  const parsed = DiscoverExternalBusinessesRequestSchema.safeParse(rawInput);
  if (!parsed.success) {
    throw new DiscoverExternalBusinessesValidationError(parsed.error.issues.map((issue) => issue.message).join("; "));
  }
  const request: DiscoverExternalBusinessesRequest = parsed.data;

  const isPro = await resolveIsProForQuota(uid);
  const quotaService = new FirestoreBusinessDiscoveryQuotaService(isPro);
  const cache = new FirestoreBusinessDiscoveryCache();
  const queryHash = computeQueryHash(request);

  const cached = await cache.get(queryHash);
  if (cached) {
    const quotaState = await quotaService.peek(uid);
    const { page, nextCacheCursor } = paginate(cached.candidates, request.cacheCursor);
    logger.info("discoverExternalBusinesses cache hit", {
      requestId,
      uid: safeUidForLogging(uid),
      cacheHit: true,
      resultCount: cached.candidates.length,
      outcome: "ok",
    });
    return {
      status: cached.candidates.length === 0 ? "empty" : "ok",
      candidates: page,
      message: cached.candidates.length === 0 ? "No businesses were found for this search." : null,
      quota: quotaState,
      fromCache: true,
      nextCacheCursor,
    };
  }

  if (!providers.serviceConfigured) {
    logger.info("discoverExternalBusinesses not configured", { requestId, uid: safeUidForLogging(uid), outcome: "service_not_configured" });
    return {
      status: "service_not_configured",
      candidates: [],
      message: "External business search isn't set up yet.",
      quota: await quotaService.peek(uid),
      fromCache: false,
      nextCacheCursor: null,
    };
  }

  const quotaPeek = await quotaService.peek(uid);
  if (quotaPeek.remaining <= 0) {
    logger.info("discoverExternalBusinesses quota exceeded", { requestId, uid: safeUidForLogging(uid), outcome: "quota_exceeded" });
    throw new DiscoverExternalBusinessesQuotaExceededError(quotaPeek);
  }
  const consumed = await quotaService.tryConsume(uid);
  if (!consumed.allowed) {
    logger.info("discoverExternalBusinesses quota exceeded (race)", { requestId, uid: safeUidForLogging(uid), outcome: "quota_exceeded" });
    throw new DiscoverExternalBusinessesQuotaExceededError(consumed.state);
  }

  const grounded = await providers.searchProvider.search(request);
  if (!grounded) {
    logger.info("discoverExternalBusinesses no grounded results", {
      requestId,
      uid: safeUidForLogging(uid),
      provider: providers.providerName,
      cacheHit: false,
      resultCount: 0,
      latencyMs: Date.now() - startedAt,
      outcome: "empty",
    });
    return {
      status: "empty",
      candidates: [],
      message: "No businesses were found for this search.",
      quota: consumed.state,
      fromCache: false,
      nextCacheCursor: null,
    };
  }

  const rawBusinesses = await providers.extractionProvider.extract(grounded, request);
  const { candidates: validated, rejectedCount: validationRejectedCount } = validateExtractedCandidates(rawBusinesses, request);
  const candidates = await excludeRegisteredBusinesses(validated, request.destinationLatitude, request.destinationLongitude, request.radiusMiles);
  const rejectedCount = validationRejectedCount + (validated.length - candidates.length);

  await cache.set(queryHash, request, {
    candidates,
    provider: providers.providerName,
    model: providers.modelName,
  });

  const tokenEstimate = Math.ceil((grounded.groundedText.length + JSON.stringify(rawBusinesses).length) / 4);
  const status = candidates.length === 0 ? "empty" : rejectedCount > 0 ? "partial" : "ok";
  const message =
    status === "empty"
      ? rawBusinesses.length > 0
        ? "Search found information, but nothing could be verified as a real, unregistered business."
        : "No businesses were found for this search."
      : status === "partial"
        ? "Some results couldn't be fully verified, or were already on LocalBuzz, and were excluded."
        : null;

  logger.info("discoverExternalBusinesses completed", {
    requestId,
    uid: safeUidForLogging(uid),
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

function resolveProviders(): DiscoverExternalBusinessesProviders {
  const apiKey = geminiApiKeySecret.value();
  if (environment.isEmulator) {
    return {
      searchProvider: new FakeGroundedBusinessSearchProvider(),
      extractionProvider: new FakeBusinessExtractionProvider(),
      serviceConfigured: true,
      providerName: "fake",
      modelName: null,
    };
  }
  if (!apiKey) {
    return {
      searchProvider: new DisabledGroundedBusinessSearchProvider(),
      extractionProvider: new DisabledBusinessExtractionProvider(),
      serviceConfigured: false,
      providerName: "disabled",
      modelName: null,
    };
  }
  return {
    searchProvider: new GeminiGroundedBusinessSearchProvider(apiKey),
    extractionProvider: new GeminiBusinessExtractionProvider(apiKey),
    serviceConfigured: true,
    providerName: "gemini",
    modelName: "gemini-2.0-flash",
  };
}

export const discoverExternalBusinesses = onCall(
  {
    enforceAppCheck: environment.enforceAppCheck,
    secrets: [geminiApiKeySecret],
    timeoutSeconds: 60,
  },
  async (request: CallableRequest<unknown>): Promise<DiscoverExternalBusinessesResponse> => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Sign in required.");
    }

    try {
      return await discoverExternalBusinessesHandler(request.auth.uid, request.data, resolveProviders());
    } catch (error) {
      if (error instanceof DiscoverExternalBusinessesValidationError) {
        throw new HttpsError("invalid-argument", error.message);
      }
      if (error instanceof DiscoverExternalBusinessesQuotaExceededError) {
        throw new HttpsError("resource-exhausted", "You've reached today's business-search limit.");
      }
      logger.error("discoverExternalBusinesses failed", {
        message: error instanceof Error ? error.message : "unknown error",
      });
      throw new HttpsError("internal", "Couldn't search for businesses right now.");
    }
  },
);
