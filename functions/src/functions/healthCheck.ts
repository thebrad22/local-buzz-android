/**
 * Callable health-check endpoint. Returns only non-sensitive service
 * metadata (no secrets, no file paths, no stack traces) so it's safe to
 * call from the Android debug screen without authentication.
 *
 * `buildHealthCheckResponse` is exported separately from the callable
 * wrapper so it can be unit tested without deploying or running the
 * emulator (see test/healthCheck.test.ts).
 */
import { onCall, HttpsError, type CallableRequest } from "firebase-functions/v2/https";
import { logger } from "firebase-functions/v2";
import { environment } from "../config/environment";

export interface HealthCheckResponse {
  readonly ok: true;
  readonly service: "localbuzz-backend";
  readonly environment: string;
  readonly version: string;
  readonly serverTime: string;
}

export function buildHealthCheckResponse(): HealthCheckResponse {
  return {
    ok: true,
    service: "localbuzz-backend",
    environment: environment.name,
    version: environment.backendVersion,
    serverTime: new Date().toISOString(),
  };
}

export const healthCheck = onCall(
  {
    // App Check enforcement is configurable per environment (see
    // src/config/environment.ts) — never enforced under the emulator, and
    // off by default until a Firebase project has App Check configured
    // (see FIREBASE_SETUP.md "App Check preparation").
    enforceAppCheck: environment.enforceAppCheck,
    // This endpoint returns only non-sensitive service metadata, so it does
    // not require authentication and does not need bespoke rate limiting
    // beyond Cloud Functions' own default concurrency/scaling limits.
  },
  (_request: CallableRequest<unknown>): HealthCheckResponse => {
    try {
      const response = buildHealthCheckResponse();
      logger.info("healthCheck invoked", { environment: environment.name });
      return response;
    } catch (error) {
      // Never surface the raw error (message, stack) to the caller —
      // log it server-side and return a safe, generic failure instead.
      logger.error("healthCheck failed", {
        message: error instanceof Error ? error.message : "unknown error",
      });
      throw new HttpsError("internal", "Health check failed.");
    }
  },
);
