/**
 * Cloud Functions entry point. Kept intentionally thin — every function is
 * implemented in its own module under `src/functions/` and just re-exported
 * here. Do not add function logic directly to this file.
 */
export { healthCheck } from "./functions/healthCheck";
export { provisionUserProfile } from "./functions/provisionUserProfile";
export { recordEngagement } from "./functions/analytics/recordEngagement";
export { discoverExternalEvents } from "./functions/gemini/discoverExternalEvents";
export { discoverExternalBusinesses } from "./functions/gemini/discoverExternalBusinesses";
