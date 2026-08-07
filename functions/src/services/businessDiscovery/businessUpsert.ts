/**
 * Writes validated [ExternalBusinessCandidate]s into the `businesses`
 * collection via the Admin SDK (bypasses `firestore.rules` by design, same
 * as every other Admin-SDK collection write in this repo) — the one piece
 * of behavior that goes beyond `discoverExternalEvents`'s "return
 * candidates to the client" model. Every field written here matches the
 * exact Firestore shape `BusinessDto`/`BusinessMapper.kt` expect to read on
 * the Android side (`BUSINESS_DISCOVERY.md`).
 *
 * Dedup, not just "insert": re-running a search over the same area must
 * never create a duplicate `unclaimed` doc, and must never clobber a
 * business that's since been claimed (now owned, `status != 'unclaimed'`).
 * Two independent signals decide "this is the same real-world business":
 * normalized-name equality *and* being within [DEDUP_DISTANCE_MILES] of
 * each other (name alone is too weak — "Main Street Cafe" is a common
 * name; distance alone is too weak — two different businesses can share a
 * strip mall).
 */
import { FieldValue, GeoPoint, Timestamp } from "firebase-admin/firestore";
import { firestore } from "../../config/firebaseAdmin";
import type { ExternalBusinessCandidate } from "../../contracts/businessDiscovery/businessDiscoveryContracts";
import { encodeGeohash } from "./geohash";

const DEDUP_DISTANCE_MILES = 0.25;
const EARTH_RADIUS_MILES = 3958.8;
const CURRENT_SCHEMA_VERSION = 1;

export interface BusinessUpsertOutcome {
  readonly upsertedCount: number;
  readonly newCount: number;
}

function haversineMiles(lat1: number, lon1: number, lat2: number, lon2: number): number {
  const toRad = (deg: number) => (deg * Math.PI) / 180;
  const dLat = toRad(lat2 - lat1);
  const dLon = toRad(lon2 - lon1);
  const a = Math.sin(dLat / 2) ** 2 + Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLon / 2) ** 2;
  return 2 * EARTH_RADIUS_MILES * Math.asin(Math.sqrt(a));
}

interface ExistingBusinessDoc {
  id: string;
  normalizedName: string;
  geo: GeoPoint | null;
}

/**
 * Loads every existing business whose `normalizedName` matches a candidate
 * in this batch — a cheap `in` query (candidates are capped at 50, and
 * Firestore's `in` operator supports up to 30 values per query, so this
 * chunks if needed) rather than scanning the whole collection.
 */
async function loadExistingByNormalizedName(normalizedNames: string[]): Promise<ExistingBusinessDoc[]> {
  const unique = Array.from(new Set(normalizedNames)).filter(Boolean);
  if (unique.length === 0) return [];

  const CHUNK_SIZE = 30; // Firestore `in` query limit.
  const results: ExistingBusinessDoc[] = [];
  for (let i = 0; i < unique.length; i += CHUNK_SIZE) {
    const chunk = unique.slice(i, i + CHUNK_SIZE);
    const snap = await firestore.collection("businesses").where("normalizedName", "in", chunk).get();
    snap.docs.forEach((doc) => {
      const data = doc.data();
      results.push({ id: doc.id, normalizedName: (data.normalizedName as string | undefined) ?? "", geo: (data.geo as GeoPoint | undefined) ?? null });
    });
  }
  return results;
}

function findExistingMatch(
  candidate: ExternalBusinessCandidate,
  existing: ExistingBusinessDoc[],
): ExistingBusinessDoc | null {
  const sameName = existing.filter((doc) => doc.normalizedName === candidate.normalizedName);
  if (sameName.length === 0) return null;
  if (candidate.latitude === null || candidate.longitude === null) {
    // No coordinates to disambiguate -- a normalized-name match alone is
    // treated as the same business (conservative: prefer not creating a
    // near-duplicate over the small risk of two same-named, coordinate-less
    // candidates rarely colliding).
    return sameName[0] ?? null;
  }
  for (const doc of sameName) {
    if (!doc.geo) continue;
    const distance = haversineMiles(candidate.latitude, candidate.longitude, doc.geo.latitude, doc.geo.longitude);
    if (distance <= DEDUP_DISTANCE_MILES) return doc;
  }
  return null;
}

/**
 * Upserts every candidate: creates a new `unclaimed` doc unless an existing
 * document (by normalized-name + geo proximity) already represents the
 * same real-world business, in which case the existing doc is left
 * untouched entirely — including one that's since been claimed (now
 * owned), which must never be silently reset back to `unclaimed`.
 */
export async function upsertDiscoveredBusinesses(candidates: ExternalBusinessCandidate[]): Promise<BusinessUpsertOutcome> {
  if (candidates.length === 0) return { upsertedCount: 0, newCount: 0 };

  const existing = await loadExistingByNormalizedName(candidates.map((c) => c.normalizedName));
  let upsertedCount = 0;
  let newCount = 0;

  for (const candidate of candidates) {
    const match = findExistingMatch(candidate, existing);
    if (match) {
      // Already known (whether still unclaimed or since claimed) -- never
      // clobber it. Counted as "upserted" (it's still a live, correctly
      // represented listing) but not "new".
      upsertedCount += 1;
      continue;
    }

    const hasGeo = candidate.latitude !== null && candidate.longitude !== null;
    const now = Timestamp.now();
    const doc = {
      schemaVersion: CURRENT_SCHEMA_VERSION,
      ownerUid: "",
      managerUids: [],
      sourceType: "external_discovered",
      name: candidate.name,
      normalizedName: candidate.normalizedName,
      slug: "",
      category: candidate.category ?? "other",
      description: candidate.description,
      email: null,
      phone: candidate.phone,
      websiteUrl: candidate.websiteUrl,
      socialLinks: {},
      // Never split into structured `AddressDto` components (line1/city/
      // state/postalCode/country) -- doing so would mean guessing a split
      // point in a single free-text string, which the same factuality
      // reasoning `GEMINI_EVENT_DISCOVERY.md` §7 documents for events'
      // `address` forbids here too. The raw text is preserved for
      // debugging/manual cleanup as `discoveryRawAddress`, never read by
      // the Android client's `Business` domain model. A documented,
      // known limitation (`BUSINESS_DISCOVERY.md`): a discovered
      // business's structured address/city/state fields are empty until
      // its owner claims it and fills them in via the registration wizard.
      address: null,
      geo: hasGeo ? new GeoPoint(candidate.latitude as number, candidate.longitude as number) : null,
      geohash: hasGeo ? encodeGeohash(candidate.latitude as number, candidate.longitude as number) : null,
      city: null,
      state: null,
      country: null,
      timezone: null,
      hours: null,
      logoUrl: null,
      coverImageUrl: null,
      verificationStatus: "unverified",
      verificationMethod: null,
      status: "unclaimed",
      profileCompleteness: 0,
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
      publishedAt: null,
      // Provenance, never read by the Android client's `Business` domain
      // model -- kept for debugging/audit only (mirrors `Event`'s
      // sourceUrl/sourceName precedent for external-source provenance).
      discoverySourceUrl: candidate.sourceUrl,
      discoverySourceName: candidate.sourceName,
      discoveryConfidence: candidate.confidence,
      discoveryConfidenceTier: candidate.confidenceTier,
      discoveryRawAddress: candidate.address,
      discoveredAt: now,
    };

    const ref = firestore.collection("businesses").doc();
    await ref.set(doc);
    upsertedCount += 1;
    newCount += 1;

    // So a second candidate in this same batch that happens to name-match
    // this brand-new doc dedupes against it too, not just pre-existing docs.
    existing.push({ id: ref.id, normalizedName: candidate.normalizedName, geo: hasGeo ? new GeoPoint(candidate.latitude as number, candidate.longitude as number) : null });
  }

  return { upsertedCount, newCount };
}
