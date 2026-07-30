/**
 * Turns Gemini's raw, untrusted extraction output into the validated
 * [BusinessDiscoveryCandidate] shape the client ever sees — the
 * business-discovery counterpart to `services/eventDiscovery/candidateValidation.ts`,
 * mirroring its rules and structure. Deliberately a pure, dependency-free
 * module (no Firestore, no network) so every rule is directly unit-testable
 * without an emulator. Filtering out candidates that duplicate an
 * already-registered LocalBuzz business happens in a separate step
 * (`excludeRegisteredBusinesses.ts`), since that requires a Firestore read.
 */
import type { BusinessDiscoveryCandidate, DiscoverExternalBusinessesRequest, RawExtractedBusiness } from "../../contracts/businessDiscovery/businessDiscoveryContracts";

const APPROVED_URL_SCHEMES = ["http:", "https:"];
const LOW_CONFIDENCE_THRESHOLD = 0.4;
const CONFIRMED_CONFIDENCE_THRESHOLD = 0.7;
/** A discovered business whose coordinates land further than this from the requested destination is treated as geographically implausible (likely a different city Gemini confused) rather than trusted at face value. */
const MAX_PLAUSIBLE_DISTANCE_MILES = 150;
const EARTH_RADIUS_MILES = 3958.8;

export interface CandidateValidationOutcome {
  readonly candidates: BusinessDiscoveryCandidate[];
  readonly rejectedCount: number;
}

function isValidUrl(raw: string): boolean {
  try {
    const parsed = new URL(raw);
    return APPROVED_URL_SCHEMES.includes(parsed.protocol);
  } catch {
    return false;
  }
}

function haversineMiles(lat1: number, lon1: number, lat2: number, lon2: number): number {
  const toRad = (deg: number) => (deg * Math.PI) / 180;
  const dLat = toRad(lat2 - lat1);
  const dLon = toRad(lon2 - lon1);
  const a =
    Math.sin(dLat / 2) ** 2 + Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLon / 2) ** 2;
  return 2 * EARTH_RADIUS_MILES * Math.asin(Math.sqrt(a));
}

function normalizeForDedup(value: string | null): string {
  return (value ?? "").toLowerCase().replace(/[^a-z0-9]+/g, " ").trim();
}

function dedupeKey(raw: RawExtractedBusiness): string {
  return [normalizeForDedup(raw.name), normalizeForDedup(raw.address)].join("|");
}

function deriveVerificationStatus(raw: RawExtractedBusiness): "source_confirmed" | "partial_information" | "low_confidence" {
  if (raw.confidence < LOW_CONFIDENCE_THRESHOLD) return "low_confidence";
  const hasCoreFacts = Boolean(raw.address || (raw.latitude !== null && raw.longitude !== null));
  if (raw.confidence >= CONFIRMED_CONFIDENCE_THRESHOLD && hasCoreFacts) return "source_confirmed";
  return "partial_information";
}

/** A short, stable-within-one-response id — never a database key, just enough for the client to reference "Detail"/"Claim" against this exact response. */
function buildCandidateId(index: number, raw: RawExtractedBusiness): string {
  const basis = `${normalizeForDedup(raw.name)}:${normalizeForDedup(raw.address)}`;
  let hash = 0;
  for (let i = 0; i < basis.length; i += 1) {
    hash = (hash * 31 + basis.charCodeAt(i)) >>> 0;
  }
  return `cand_${index}_${hash.toString(36)}`;
}

/**
 * Validates, filters, and deduplicates raw extracted businesses into the
 * client-facing candidate list. Every rejection reason here corresponds to
 * the same factuality requirements event discovery enforces, adapted for a
 * business (no date/cancellation concept, but the same "never invent,
 * always attribute" rules).
 */
export function validateExtractedCandidates(
  rawBusinesses: RawExtractedBusiness[],
  request: DiscoverExternalBusinessesRequest,
  now: Date = new Date(),
): CandidateValidationOutcome {
  const seen = new Set<string>();
  const candidates: BusinessDiscoveryCandidate[] = [];
  let rejectedCount = 0;
  const nowIso = now.toISOString();

  rawBusinesses.forEach((raw, index) => {
    // No source URL, or not http/https -> reject outright.
    if (!raw.sourceUrl || !isValidUrl(raw.sourceUrl)) {
      rejectedCount += 1;
      return;
    }
    if (!raw.sourceName.trim()) {
      rejectedCount += 1;
      return;
    }
    if (!raw.name.trim()) {
      rejectedCount += 1;
      return;
    }
    // Permanently closed businesses must be rejected -- discovery is for real, currently-operating places.
    if (raw.permanentlyClosed === true) {
      rejectedCount += 1;
      return;
    }
    // Coordinates must be geographically reasonable (best-effort -- only checked when both are present, never invented when absent).
    if (raw.latitude !== null && raw.longitude !== null) {
      const distance = haversineMiles(request.destinationLatitude, request.destinationLongitude, raw.latitude, raw.longitude);
      if (!Number.isFinite(distance) || distance > MAX_PLAUSIBLE_DISTANCE_MILES) {
        rejectedCount += 1;
        return;
      }
    }
    // websiteUrl, when present, must also be a safe scheme -- never invented, but never left unsafe either.
    const websiteUrl = raw.websiteUrl && isValidUrl(raw.websiteUrl) ? raw.websiteUrl : null;

    const key = dedupeKey(raw);
    if (seen.has(key)) {
      rejectedCount += 1;
      return;
    }
    seen.add(key);

    candidates.push({
      candidateId: buildCandidateId(index, raw),
      name: raw.name,
      description: raw.description,
      category: raw.category,
      address: raw.address,
      latitude: raw.latitude,
      longitude: raw.longitude,
      phone: raw.phone,
      email: raw.email,
      websiteUrl,
      sourceUrl: raw.sourceUrl,
      sourceName: raw.sourceName,
      sourceRetrievedAt: nowIso,
      confidence: raw.confidence,
      verificationStatus: deriveVerificationStatus(raw),
    });
  });

  // Optional category filter the model isn't trusted to have already applied perfectly -- re-checked server-side.
  const filtered = candidates.filter((c) => {
    if (request.categories.length > 0 && c.category !== null && !request.categories.includes(c.category)) return false;
    return true;
  });
  rejectedCount += candidates.length - filtered.length;

  return { candidates: filtered.slice(0, 50), rejectedCount };
}
