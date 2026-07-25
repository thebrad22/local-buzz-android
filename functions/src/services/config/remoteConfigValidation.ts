/**
 * Server-side validation/clamping for `appConfig` values an admin sets via
 * `updateAppConfig` — `ANALYTICS_AND_CONFIG.md`'s Remote Config
 * requirements: "Invalid remote values rejected", "Numeric values
 * clamped", "Unknown feature flags ignored". Mirrors the shape of the
 * Android-side local-defaults table (`core/config/RemoteConfigContract.kt`)
 * without depending on it — the two are validated against each other only
 * by both quoting the exact same key names, per `ADMIN_OPERATIONS.md`.
 */

export type ConfigValueType = "string" | "number" | "boolean";

export interface ConfigKeySpec {
  readonly type: ConfigValueType;
  /** Inclusive numeric bounds — only meaningful when `type === "number"`. */
  readonly min?: number;
  readonly max?: number;
}

/** The complete set of admin-configurable `appConfig` keys — anything not
 * listed here is an "unknown flag" and is silently ignored on write
 * (never stored, never rejected as an error — matches the brief's "Unknown
 * feature flags ignored" requirement, distinct from "invalid value
 * rejected" for a *known* key). */
export const CONFIG_KEY_SPECS: Record<string, ConfigKeySpec> = {
  geminiDiscoveryModel: { type: "string" },
  geminiOptimizationModel: { type: "string" },
  geminiModerationModel: { type: "string" },
  freeDiscoveryQuota: { type: "number", min: 0, max: 100 },
  proDiscoveryQuota: { type: "number", min: 0, max: 1000 },
  freeOptimizationQuota: { type: "number", min: 0, max: 100 },
  proOptimizationQuota: { type: "number", min: 0, max: 1000 },
  buzzSlowModeSeconds: { type: "number", min: 0, max: 300 },
  buzzMessageLength: { type: "number", min: 1, max: 2000 },
  profileImageMaxBytes: { type: "number", min: 1024, max: 20_000_000 },
  businessImageMaxBytes: { type: "number", min: 1024, max: 20_000_000 },
  buzzImageMaxBytes: { type: "number", min: 1024, max: 20_000_000 },
  verificationFileMaxBytes: { type: "number", min: 1024, max: 20_000_000 },
  maximumSearchRadius: { type: "number", min: 1, max: 200 },
  featureBuzzEnabled: { type: "boolean" },
  featureGeminiDiscoveryEnabled: { type: "boolean" },
  featureGeminiOptimizationEnabled: { type: "boolean" },
  featureBusinessRegistrationEnabled: { type: "boolean" },
  maintenanceEnabled: { type: "boolean" },
  maintenanceMessage: { type: "string" },
  minimumSupportedVersion: { type: "number", min: 1, max: 999_999 },
  recommendedVersion: { type: "number", min: 1, max: 999_999 },
  sponsoredFrequency: { type: "number", min: 1, max: 50 },
  weekendRecommendationFrequency: { type: "number", min: 1, max: 50 },
};

export interface ClampConfigResult {
  readonly accepted: Record<string, string | number | boolean>;
  readonly rejectedKeys: string[];
}

/** Pure — validates each incoming key against [CONFIG_KEY_SPECS]: unknown
 * keys are dropped silently (not an error), type-mismatched or
 * out-of-bounds *known* keys are dropped into `rejectedKeys`, numeric
 * values within a known key's spec are clamped to `[min, max]`. */
export function clampAndValidateConfigValues(
  values: Record<string, string | number | boolean>,
): ClampConfigResult {
  const accepted: Record<string, string | number | boolean> = {};
  const rejectedKeys: string[] = [];

  for (const [key, rawValue] of Object.entries(values)) {
    const spec = CONFIG_KEY_SPECS[key];
    if (!spec) {
      // Unknown flag — silently ignored, not rejected.
      continue;
    }
    if (spec.type === "number") {
      if (typeof rawValue !== "number" || Number.isNaN(rawValue)) {
        rejectedKeys.push(key);
        continue;
      }
      const min = spec.min ?? Number.NEGATIVE_INFINITY;
      const max = spec.max ?? Number.POSITIVE_INFINITY;
      accepted[key] = Math.min(Math.max(rawValue, min), max);
    } else if (spec.type === "boolean") {
      if (typeof rawValue !== "boolean") {
        rejectedKeys.push(key);
        continue;
      }
      accepted[key] = rawValue;
    } else {
      if (typeof rawValue !== "string" || rawValue.length === 0 || rawValue.length > 500) {
        rejectedKeys.push(key);
        continue;
      }
      accepted[key] = rawValue;
    }
  }

  return { accepted, rejectedKeys };
}
