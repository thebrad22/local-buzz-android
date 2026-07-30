/**
 * Drops any discovered candidate that actually matches a business already
 * registered on LocalBuzz — without this, "discover unregistered
 * businesses" would just re-list existing listings. No event-discovery
 * equivalent exists because events aren't deduped against a registry the
 * same way.
 *
 * Deliberately simplified relative to a true geohash-radius query
 * (`DATA_MODEL.md`'s documented `Geohash.queryBounds()` neighbor-cell
 * approach, Kotlin-only today): this fetches every `active` business within
 * a generous `radiusMiles + BUFFER_MILES` straight-line bound by scanning
 * active businesses and filtering with Haversine distance in memory, the
 * same kind of documented simplification `sendWeekendRecommendations.ts`
 * already uses elsewhere in this codebase rather than porting the geohash
 * bounding-box algorithm to TypeScript for one Function. Acceptable at this
 * project's current data scale; revisit if the `businesses` collection ever
 * grows large enough for a full collection scan per search to matter.
 */
import { firestore } from "../../config/firebaseAdmin";
import type { BusinessDiscoveryCandidate } from "../../contracts/businessDiscovery/businessDiscoveryContracts";

const EARTH_RADIUS_MILES = 3958.8;
/** How close (miles) a candidate's coordinates must be to an existing business before it's treated as the same place, when both have coordinates. */
const SAME_PLACE_DISTANCE_MILES = 0.25;
/** How much wider than the search radius to fetch existing businesses from, so a candidate near the edge of the search radius still gets compared against a nearby registered business just outside it. */
const FETCH_BUFFER_MILES = 5;
const MAX_ACTIVE_BUSINESSES_SCANNED = 500;

function haversineMiles(lat1: number, lon1: number, lat2: number, lon2: number): number {
  const toRad = (deg: number) => (deg * Math.PI) / 180;
  const dLat = toRad(lat2 - lat1);
  const dLon = toRad(lon2 - lon1);
  const a =
    Math.sin(dLat / 2) ** 2 + Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLon / 2) ** 2;
  return 2 * EARTH_RADIUS_MILES * Math.asin(Math.sqrt(a));
}

function normalizeName(value: string): string {
  return value.toLowerCase().replace(/[^a-z0-9]+/g, " ").trim();
}

interface RegisteredBusinessSummary {
  readonly normalizedName: string;
  readonly latitude: number | null;
  readonly longitude: number | null;
}

async function fetchNearbyActiveBusinesses(
  destinationLatitude: number,
  destinationLongitude: number,
  radiusMiles: number,
): Promise<RegisteredBusinessSummary[]> {
  const snap = await firestore
    .collection("businesses")
    .where("status", "==", "active")
    .limit(MAX_ACTIVE_BUSINESSES_SCANNED)
    .get();

  const maxDistance = radiusMiles + FETCH_BUFFER_MILES;
  const results: RegisteredBusinessSummary[] = [];
  snap.forEach((doc) => {
    const data = doc.data();
    const geo = data.geo as { latitude?: number; longitude?: number } | undefined;
    const latitude = typeof geo?.latitude === "number" ? geo.latitude : null;
    const longitude = typeof geo?.longitude === "number" ? geo.longitude : null;
    const normalizedName = typeof data.normalizedName === "string" ? data.normalizedName : normalizeName((data.name as string) ?? "");
    if (latitude !== null && longitude !== null) {
      const distance = haversineMiles(destinationLatitude, destinationLongitude, latitude, longitude);
      if (distance > maxDistance) return;
    }
    results.push({ normalizedName, latitude, longitude });
  });
  return results;
}

/**
 * Removes candidates whose normalized name matches a registered business
 * within [SAME_PLACE_DISTANCE_MILES] (or an exact normalized-name match when
 * either side is missing coordinates — a coarser but still meaningful check).
 */
export async function excludeRegisteredBusinesses(
  candidates: BusinessDiscoveryCandidate[],
  destinationLatitude: number,
  destinationLongitude: number,
  radiusMiles: number,
): Promise<BusinessDiscoveryCandidate[]> {
  if (candidates.length === 0) return candidates;
  const registered = await fetchNearbyActiveBusinesses(destinationLatitude, destinationLongitude, radiusMiles);
  if (registered.length === 0) return candidates;

  return candidates.filter((candidate) => {
    const candidateName = normalizeName(candidate.name);
    return !registered.some((business) => {
      if (business.normalizedName !== candidateName) return false;
      if (candidate.latitude !== null && candidate.longitude !== null && business.latitude !== null && business.longitude !== null) {
        return haversineMiles(candidate.latitude, candidate.longitude, business.latitude, business.longitude) <= SAME_PLACE_DISTANCE_MILES;
      }
      // Coordinates missing on one side -- a matching name is still a meaningful signal, so treat it as the same place.
      return true;
    });
  });
}
