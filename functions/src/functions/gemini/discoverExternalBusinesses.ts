/**
 * Location-scoped, source-backed external business discovery
 * (`BUSINESS_DISCOVERY.md`). Mirrors `discoverExternalEvents.ts`'s overall
 * shape — authenticate -> App Check -> validate -> resolve quota -> hash
 * the query -> check cache -> call the grounded-search provider -> extract
 * structured businesses -> validate every one -> dedupe -> return — but
 * diverges in one deliberate way: this pipeline **writes its accepted
 * results directly into Firestore** as `unclaimed` `businesses` docs
 * (`services/businessDiscovery/businessUpsert.ts`), rather than only
 * returning candidates for the client to save one-by-one. There's no
 * per-user "save to my list" concept here — an unclaimed business is a
 * shared, public discovery, the same as any other business in the
 * directory, just not yet owned by anyone.
 *
 * Unlike events (trip-owned, date-bounded), this is **location-scoped
 * only** — auth just requires a signed-in user, no ownership/mismatch
 * check against a parent resource.
 *
 * **Not exported from `functions/src/index.ts`** and **not deployed in
 * this environment** — same Spark-plan constraint noted on every other
 * Cloud Function in this repo. Built and tested against the Firestore
 * emulator so it's ready the moment a future integration pass adds the
 * export and the project upgrades to Blaze.
 */
import { randomUUID, createHash } from "crypto";
import { onCall, HttpsError, type CallableRequest } from "firebase-functions/v2/https";
import { defineSecret } from "firebase-functions/params";
import { logger } from "firebase-functions/v2";
import { environment } from "../../config/environment";
import {
  DiscoverExternalBusinessesRequestSchema,
  type BusinessExtractionProvider,
  type DiscoverExternalBusinessesRequest,
  type DiscoverExternalBusinessesResponse,
  type GroundedBusinessSearchProvider,
  type QuotaState,
} from "../../contracts/businessDiscovery/businessDiscoveryContracts";
import { validateExtractedCandidates } from "../../services/businessDiscovery/candidateValidation";
import { computeQueryHash, FirestoreBusinessDiscoveryCache } from "../../services/businessDiscovery/businessDiscoveryCache";
import {
  FirestoreBusinessDiscoveryQuotaService,
  resolveIsProForQuota,
} from "../../services/businessDiscovery/businessDiscoveryQuota";
import { GeminiGroundedBusinessSearchProvider } from "../../services/businessDiscovery/geminiGroundedSearchProvider";
import { GeminiBusinessExtractionProvider } from "../../services/businessDiscovery/geminiExtractionProvider";
import {
  DisabledBusinessExtractionProvider,
  DisabledGroundedBusinessSearchProvider,
} from "../../services/businessDiscovery/disabledBusinessDiscoveryProviders";
import {
  FakeBusinessExtractionProvider,
  FakeGroundedBusinessSearchProvider,
} from "../../services/businessDiscovery/fakeBusinessDiscoveryProviders";
import { upsertDiscoveredBusinesses } from "../../services/businessDiscovery/businessUpsert";

/** Firebase Secret Manager-backed — same secret name `discoverExternalEvents.ts` already declares; each callable declaring its own dependency on the same secret is the standard Firebase pattern, not a duplicate registration. */
export const geminiApiKeySecret = defineSecret("GEMINI_API_KEY");

export class DiscoverExternalBusinessesValidationError extends Error {}
export class DiscoverExternalBusinessesQuotaExceededError extends Error {
  constructor(public readonly quota: QuotaState) {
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
    // A cache hit still needs to (re-)upsert into Firestore -- the cache
    // only saves the expensive Gemini calls, never the "did this actually
    // land in the businesses collection" step, since a previous run's
    // upsert could have raced with a since-claimed business.
    const outcome = await upsertDiscoveredBusinesses(cached.candidates);
    const quotaState = await quotaService.peek(uid);
    logger.info("discoverExternalBusinesses cache hit", {
      requestId,
      uid: safeUidForLogging(uid),
      cacheHit: true,
      resultCount: cached.candidates.length,
      outcome: "ok",
    });
    return {
      status: cached.candidates.length === 0 ? "empty" : "ok",
      upsertedCount: outcome.upsertedCount,
      newCount: outcome.newCount,
      message: cached.candidates.length === 0 ? "No local businesses were found for this search." : null,
      quota: quotaState,
      fromCache: true,
    };
  }

  if (!providers.serviceConfigured) {
    logger.info("discoverExternalBusinesses not configured", { requestId, uid: safeUidForLogging(uid), outcome: "service_not_configured" });
    return {
      status: "service_not_configured",
      upsertedCount: 0,
      newCount: 0,
      message: "External business search isn't set up yet.",
      quota: await quotaService.peek(uid),
      fromCache: false,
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
      upsertedCount: 0,
      newCount: 0,
      message: "No local businesses were found for this search.",
      quota: consumed.state,
      fromCache: false,
    };
  }

  const rawBusinesses = await providers.extractionProvider.extract(grounded, request);
  const { candidates, rejectedCount } = validateExtractedCandidates(rawBusinesses, request);

  await cache.set(queryHash, request, {
    candidates,
    provider: providers.providerName,
    model: providers.modelName,
  });

  const outcome = await upsertDiscoveredBusinesses(candidates);

  const tokenEstimate = Math.ceil((grounded.groundedText.length + JSON.stringify(rawBusinesses).length) / 4);
  const status = candidates.length === 0 ? "empty" : rejectedCount > 0 ? "partial" : "ok";
  const message =
    status === "empty"
      ? rawBusinesses.length > 0
        ? "Search found information, but nothing could be verified as a real, currently operating business."
        : "No local businesses were found for this search."
      : status === "partial"
        ? "Some results couldn't be fully verified and were excluded."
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
    upsertedCount: outcome.upsertedCount,
    newCount: outcome.newCount,
    tokenEstimate,
    outcome: status,
  });

  return {
    status,
    upsertedCount: outcome.upsertedCount,
    newCount: outcome.newCount,
    message,
    quota: consumed.state,
    fromCache: false,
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

/**
 * Not exported from `index.ts` (see this file's top doc comment) — defined
 * as a real `onCall` regardless, matching `discoverExternalEvents`'s
 * precedent, so it's fully wireable with a one-line export change once the
 * project upgrades to Blaze.
 */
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
      throw new HttpsError("internal", "Couldn't search for local businesses right now.");
    }
  },
);
