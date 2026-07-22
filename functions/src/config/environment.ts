/**
 * Non-secret runtime configuration for LocalBuzz Cloud Functions.
 *
 * Every value read here is safe to return to a client (e.g. via
 * `healthCheck`) or log — this module must never hold API keys or other
 * secrets. Real secrets (Gemini, Stripe, RevenueCat) use Firebase / Google
 * Secret Manager and are read only inside the specific function that needs
 * them (see SECRETS.md), never through this shared module.
 */

export type LocalBuzzEnvironmentName = "development" | "test" | "production";

export type LogLevel = "debug" | "info" | "warn" | "error";

export interface LocalBuzzEnvironment {
  /** Logical environment name — not necessarily 1:1 with a Firebase project alias. */
  readonly name: LocalBuzzEnvironmentName;
  /** Informational backend version string, surfaced by healthCheck. */
  readonly backendVersion: string;
  /** Whether callable/HTTPS functions should enforce Firebase App Check. */
  readonly enforceAppCheck: boolean;
  /** True when running under the Firebase Emulator Suite. */
  readonly isEmulator: boolean;
  /** Structured logging verbosity. */
  readonly logLevel: LogLevel;
}

function parseEnvironmentName(value: string | undefined): LocalBuzzEnvironmentName {
  if (value === "production" || value === "test") {
    return value;
  }
  return "development";
}

function parseBoolean(value: string | undefined, fallback: boolean): boolean {
  if (value === undefined) return fallback;
  return value.toLowerCase() === "true";
}

function parseLogLevel(value: string | undefined): LogLevel {
  if (value === "debug" || value === "warn" || value === "error") {
    return value;
  }
  return "info";
}

function detectEmulator(): boolean {
  // Firebase's own emulator suite sets these for every emulated function.
  return Boolean(process.env.FUNCTIONS_EMULATOR ?? process.env.FIREBASE_EMULATOR_HUB);
}

function loadEnvironment(): LocalBuzzEnvironment {
  const isEmulator = detectEmulator();
  const name = parseEnvironmentName(process.env.LOCALBUZZ_ENV);

  return {
    name,
    backendVersion: process.env.LOCALBUZZ_BACKEND_VERSION ?? "0.1.0",
    // Never enforce App Check under the emulator, regardless of the
    // configured flag — there is no real App Check token source locally.
    enforceAppCheck: isEmulator
      ? false
      : parseBoolean(process.env.ENFORCE_APP_CHECK, false),
    isEmulator,
    logLevel: parseLogLevel(process.env.LOCALBUZZ_LOG_LEVEL),
  };
}

/** Loaded once per function instance; environment variables don't change at runtime. */
export const environment: LocalBuzzEnvironment = loadEnvironment();
