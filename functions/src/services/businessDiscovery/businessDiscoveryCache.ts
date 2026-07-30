/**
 * `externalBusinessSearchCache/{queryHash}` — the business-discovery
 * counterpart to `eventDiscovery/eventDiscoveryCache.ts`. Server-controlled
 * only (`firestore.rules`: `allow read, write: if false`) — every access
 * here goes through the Admin SDK, never a client write.
 */
import { createHash } from "crypto";
import { Timestamp } from "firebase-admin/firestore";
import { firestore } from "../../config/firebaseAdmin";
import type {
  BusinessDiscoveryCache,
  BusinessDiscoveryCacheEntry,
  DiscoverExternalBusinessesRequest,
} from "../../contracts/businessDiscovery/businessDiscoveryContracts";

/** Deliberately excludes `cacheCursor` -- an expensive grounded search is shared across any caller searching the same destination/radius/categories. */
const CACHE_TTL_MS = 6 * 60 * 60 * 1000; // 6 hours -- grounded search results are expensive; a short TTL still keeps them reasonably fresh.

export function computeQueryHash(request: DiscoverExternalBusinessesRequest): string {
  const normalized = {
    destinationLabel: request.destinationLabel.trim().toLowerCase(),
    destinationLatitude: Math.round(request.destinationLatitude * 1000) / 1000,
    destinationLongitude: Math.round(request.destinationLongitude * 1000) / 1000,
    categories: [...request.categories].sort(),
    radiusMiles: request.radiusMiles,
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
        destination: request.destinationLabel,
        filters: {
          categories: request.categories,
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
