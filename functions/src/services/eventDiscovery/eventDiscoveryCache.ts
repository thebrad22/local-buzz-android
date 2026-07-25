/**
 * `externalSearchCache/{queryHash}` (`DATA_MODEL.md`, `ExternalSearchCacheDoc`
 * in `types/backendCollections.ts`) — the first real reader/writer of that
 * collection. Server-controlled only (`firestore.rules`: `allow read, write:
 * if false`) — every access here goes through the Admin SDK, never a client
 * write.
 */
import { createHash } from "crypto";
import { Timestamp } from "firebase-admin/firestore";
import { firestore } from "../../config/firebaseAdmin";
import type {
  DiscoverExternalEventsRequest,
  EventDiscoveryCache,
  EventDiscoveryCacheEntry,
} from "../../contracts/eventDiscovery/eventDiscoveryContracts";

/** Deliberately excludes `tripId`/`cacheCursor` — an expensive grounded search is shared across any trip searching the same destination/dates/filters, not scoped to one trip or one user. */
const CACHE_TTL_MS = 6 * 60 * 60 * 1000; // 6 hours -- grounded search results are expensive; a short TTL still keeps them reasonably fresh.

export function computeQueryHash(request: DiscoverExternalEventsRequest): string {
  const normalized = {
    destinationLabel: request.destinationLabel.trim().toLowerCase(),
    destinationLatitude: Math.round(request.destinationLatitude * 1000) / 1000,
    destinationLongitude: Math.round(request.destinationLongitude * 1000) / 1000,
    startDate: request.startDate,
    endDate: request.endDate,
    categories: [...request.categories].sort(),
    freeOnly: request.freeOnly,
    familyFriendly: request.familyFriendly,
    radiusMiles: request.radiusMiles,
  };
  return createHash("sha256").update(JSON.stringify(normalized)).digest("hex");
}

export class FirestoreEventDiscoveryCache implements EventDiscoveryCache {
  async get(queryHash: string): Promise<EventDiscoveryCacheEntry | null> {
    const snap = await firestore.collection("externalSearchCache").doc(queryHash).get();
    if (!snap.exists) return null;
    const data = snap.data();
    if (!data) return null;
    const expiresAt = data.expiresAt as Timestamp | undefined;
    if (!expiresAt || expiresAt.toMillis() <= Date.now()) {
      return null;
    }
    return {
      candidates: (data.results as EventDiscoveryCacheEntry["candidates"]) ?? [],
      provider: (data.provider as string) ?? "unknown",
      model: (data.model as string | null) ?? null,
    };
  }

  async set(queryHash: string, request: DiscoverExternalEventsRequest, entry: EventDiscoveryCacheEntry): Promise<void> {
    const now = Timestamp.now();
    await firestore
      .collection("externalSearchCache")
      .doc(queryHash)
      .set({
        queryHash,
        destination: request.destinationLabel,
        dateRange: { start: request.startDate, end: request.endDate },
        filters: {
          categories: request.categories,
          freeOnly: request.freeOnly,
          familyFriendly: request.familyFriendly,
          radiusMiles: request.radiusMiles,
        },
        results: entry.candidates,
        provider: entry.provider,
        model: entry.model,
        createdAt: now,
        expiresAt: Timestamp.fromMillis(now.toMillis() + CACHE_TTL_MS),
        schemaVersion: 1,
      });
  }
}
