/**
 * Turns Gemini's raw, untrusted extraction output into the validated
 * [ExternalEventCandidate] shape the client ever sees. This is where every
 * factuality requirement from this chunk's brief is actually enforced —
 * deliberately a pure, dependency-free module (no Firestore, no network) so
 * every rule is directly unit-testable without an emulator.
 */
import type { DiscoverExternalEventsRequest, ExternalEventCandidate, RawExtractedEvent } from "../../contracts/eventDiscovery/eventDiscoveryContracts";

const APPROVED_URL_SCHEMES = ["http:", "https:"];
const LOW_CONFIDENCE_THRESHOLD = 0.4;
const CONFIRMED_CONFIDENCE_THRESHOLD = 0.7;
/** A discovered event whose coordinates land further than this from the requested destination is treated as geographically implausible (likely a different city/venue Gemini confused) rather than trusted at face value. */
const MAX_PLAUSIBLE_DISTANCE_MILES = 150;
const EARTH_RADIUS_MILES = 3958.8;

export interface CandidateValidationOutcome {
  readonly candidates: ExternalEventCandidate[];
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

/** [start, end] as epoch millis, or `null` if [startAt] doesn't parse — a candidate with an unparseable date can never be verified to overlap the trip, so it's rejected upstream rather than defaulting to "assume it overlaps". */
function parseInstant(value: string | null): number | null {
  if (!value) return null;
  const ms = Date.parse(value);
  return Number.isNaN(ms) ? null : ms;
}

function tripRangeMillis(request: DiscoverExternalEventsRequest): { start: number; end: number } {
  // Inclusive of the entire end date, in the destination's own calendar terms
  // is unnecessary precision here — a generous UTC day-boundary compare is
  // enough to decide "roughly overlaps the trip", never used to schedule
  // anything itself (that's the Android client's job once a candidate is
  // saved, using its own real startAt/timezone).
  const start = Date.parse(`${request.startDate}T00:00:00Z`);
  const end = Date.parse(`${request.endDate}T23:59:59Z`);
  return { start, end };
}

function normalizeForDedup(value: string | null): string {
  return (value ?? "").toLowerCase().replace(/[^a-z0-9]+/g, " ").trim();
}

function dedupeKey(raw: RawExtractedEvent, startAtMs: number): string {
  const day = new Date(startAtMs).toISOString().slice(0, 10);
  return [normalizeForDedup(raw.title), day, normalizeForDedup(raw.venueName)].join("|");
}

function deriveVerificationStatus(raw: RawExtractedEvent): "source_confirmed" | "partial_information" | "low_confidence" {
  if (raw.confidence < LOW_CONFIDENCE_THRESHOLD) return "low_confidence";
  const hasCoreFacts = Boolean(raw.venueName) && Boolean(raw.address || (raw.latitude !== null && raw.longitude !== null));
  if (raw.confidence >= CONFIRMED_CONFIDENCE_THRESHOLD && hasCoreFacts) return "source_confirmed";
  return "partial_information";
}

function deriveDisplayCost(raw: RawExtractedEvent): string | null {
  if (raw.displayCost) return raw.displayCost;
  if (raw.costType === "free") return "Free";
  if (raw.costType === "fixed" && raw.minimumCost !== null) {
    return `${raw.currency ?? "$"}${raw.minimumCost}`;
  }
  if (raw.costType === "range" && raw.minimumCost !== null && raw.maximumCost !== null) {
    return `${raw.currency ?? "$"}${raw.minimumCost}–${raw.currency ?? "$"}${raw.maximumCost}`;
  }
  return null;
}

/** A short, stable-within-one-response id — never a database key, just enough for the client to reference "Save"/"Detail" against this exact response. */
function buildCandidateId(index: number, raw: RawExtractedEvent): string {
  const basis = `${normalizeForDedup(raw.title)}:${normalizeForDedup(raw.venueName)}:${raw.startAt ?? ""}`;
  let hash = 0;
  for (let i = 0; i < basis.length; i += 1) {
    hash = (hash * 31 + basis.charCodeAt(i)) >>> 0;
  }
  return `cand_${index}_${hash.toString(36)}`;
}

/**
 * Validates, filters, and deduplicates raw extracted events into the
 * client-facing candidate list. Every rejection reason in this function
 * corresponds directly to a bullet in the brief's "Factuality requirements"
 * section — nothing here is a style preference.
 */
export function validateExtractedCandidates(
  rawEvents: RawExtractedEvent[],
  request: DiscoverExternalEventsRequest,
  now: Date = new Date(),
): CandidateValidationOutcome {
  const { start, end } = tripRangeMillis(request);
  const seen = new Set<string>();
  const candidates: ExternalEventCandidate[] = [];
  let rejectedCount = 0;
  const nowIso = now.toISOString();

  rawEvents.forEach((raw, index) => {
    // No source URL, or not http/https -> reject outright (brief: "Every result must have a source URL", "Only HTTP or HTTPS URLs").
    if (!raw.sourceUrl || !isValidUrl(raw.sourceUrl)) {
      rejectedCount += 1;
      return;
    }
    if (!raw.sourceName.trim()) {
      rejectedCount += 1;
      return;
    }
    // No invented date -> a candidate with no parseable start time can't be scheduled, so it's rejected rather than guessed.
    const startAtMs = parseInstant(raw.startAt);
    if (startAtMs === null) {
      rejectedCount += 1;
      return;
    }
    // Date must overlap the requested trip range.
    if (startAtMs < start || startAtMs > end) {
      rejectedCount += 1;
      return;
    }
    // Cancelled or clearly stale events must be rejected.
    if (raw.cancelled === true) {
      rejectedCount += 1;
      return;
    }
    // Coordinates must be geographically reasonable (best-effort — only checked when both are present, never invented when absent).
    if (raw.latitude !== null && raw.longitude !== null) {
      const distance = haversineMiles(request.destinationLatitude, request.destinationLongitude, raw.latitude, raw.longitude);
      if (!Number.isFinite(distance) || distance > MAX_PLAUSIBLE_DISTANCE_MILES) {
        rejectedCount += 1;
        return;
      }
    }
    // ticketUrl, when present, must also be a safe scheme -- never invented, but never left unsafe either.
    const ticketUrl = raw.ticketUrl && isValidUrl(raw.ticketUrl) ? raw.ticketUrl : null;

    const key = dedupeKey(raw, startAtMs);
    if (seen.has(key)) {
      rejectedCount += 1;
      return;
    }
    seen.add(key);

    const endAtMs = parseInstant(raw.endAt);

    candidates.push({
      candidateId: buildCandidateId(index, raw),
      title: raw.title,
      description: raw.description,
      category: raw.category,
      organizerName: raw.organizerName,
      venueName: raw.venueName,
      address: raw.address,
      latitude: raw.latitude,
      longitude: raw.longitude,
      startAt: new Date(startAtMs).toISOString(),
      endAt: endAtMs !== null ? new Date(endAtMs).toISOString() : null,
      timezone: raw.timezone ?? request.destinationTimezone,
      costType: raw.costType,
      minimumCost: raw.minimumCost,
      maximumCost: raw.maximumCost,
      currency: raw.currency,
      displayCost: deriveDisplayCost(raw),
      ticketUrl,
      sourceUrl: raw.sourceUrl,
      sourceName: raw.sourceName,
      sourceRetrievedAt: nowIso,
      confidence: raw.confidence,
      verificationStatus: deriveVerificationStatus(raw),
      familyFriendly: raw.familyFriendly,
      ageRestriction: raw.ageRestriction,
    });
  });

  // Optional filters the model isn't trusted to have already applied perfectly -- re-checked server-side.
  const filtered = candidates.filter((c) => {
    if (request.freeOnly && c.costType !== "free") return false;
    if (request.familyFriendly && c.familyFriendly === false) return false;
    if (request.categories.length > 0 && c.category !== null && !request.categories.includes(c.category)) return false;
    return true;
  });
  rejectedCount += candidates.length - filtered.length;

  return { candidates: filtered.slice(0, 50), rejectedCount };
}
