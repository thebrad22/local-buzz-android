/**
 * `externalBusinessSearchCache/{queryHash}` (`DATA_MODEL.md`,
 * `ExternalBusinessSearchCacheDoc` in `types/backendCollections.ts`) — the
 * first real reader/writer of that collection. Server-controlled only
 * (`firestore.rules`: `allow read, write: if false`) — every access here
 * goes through the Admin SDK, never a client write. Mirrors
 * `eventDiscovery/eventDiscoveryCache.ts` exactly (same 6h TTL, same
 * rounded-coordinate hashing approach).
 */
import { createHash } from "crypto";
import { Timestamp } from "firebase-admin/firestore";
import { firestore } from "../../config/firebaseAdmin";
import type {
  BusinessDiscoveryCache,
  BusinessDiscoveryCacheEntry,
  DiscoverExternalBusinessesRequest,
} from "../../contracts/businessDiscovery/businessDiscoveryContracts";

const CACHE_TTL_MS = 6 * 60 * 60 * 1000; // 6 hours -- grounded search results are expensive; a short TTL still keeps them reasonably fresh.

export function computeQueryHash(request: DiscoverExternalBusinessesRequest): string {
  const normalized = {
    centerLat: Math.round(request.centerLat * 1000) / 1000,
    centerLng: Math.round(request.centerLng * 1000) / 1000,
    radiusMiles: request.radiusMiles,
    category: request.category ?? null,
  };
  return createHash("sha256").update(JSON.stringify(normalized)).digest("hex");
}

export class FirestoreBusinessDiscoveryCache implements BusinessDiscoveryCache {
  async get(queryHash: string): Promise<BusinessDiscoveryCacheEntry | null> {
    const snap = await firestore.collection("externalBusinessSearchCache").doc(queryHash).get();
    if (!snap.exists) return null;
    const data = snap.data();
    if (!data) return null;
    const expiresAt = data.expiresAt as Timestamp | undefined;
    if (!expiresAt || expiresAt.toMillis() <= Date.now()) {
      return null;
    }
    return {
      candidates: (data.results as BusinessDiscoveryCacheEntry["candidates"]) ?? [],
      provider: (data.provider as string) ?? "unknown",
      model: (data.model as string | null) ?? null,
    };
  }

  async set(queryHash: string, request: DiscoverExternalBusinessesRequest, entry: BusinessDiscoveryCacheEntry): Promise<void> {
    const now = Timestamp.now();
    await firestore
      .collection("externalBusinessSearchCache")
      .doc(queryHash)
      .set({
        queryHash,
        center: { latitude: request.centerLat, longitude: request.centerLng },
        radiusMiles: request.radiusMiles,
        category: request.category ?? null,
        results: entry.candidates,
        provider: entry.provider,
        model: entry.model,
        createdAt: now,
        expiresAt: Timestamp.fromMillis(now.toMillis() + CACHE_TTL_MS),
        schemaVersion: 1,
      });
  }
}
