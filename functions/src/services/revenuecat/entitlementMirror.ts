/**
 * Firestore side of the RevenueCat webhook: idempotent, ordering-aware
 * writes to `entitlements/{firebaseUid}` (and `billingWebhookEvents/{eventId}`
 * for idempotency), mirroring `recordEngagement.ts`'s transaction pattern
 * (Chunk 6) — read the dedup doc and the current entitlement doc together in
 * one transaction, decide, write both together.
 */
import { FieldValue, Timestamp } from "firebase-admin/firestore";
import { firestore } from "../../config/firebaseAdmin";
import { logger } from "firebase-functions/v2";
import {
  ENTITLEMENT_SCHEMA_VERSION,
  type EntitlementMirrorDoc,
} from "../../contracts/billing/entitlementMirrorContracts";
import {
  RC_ANONYMOUS_ID_PREFIX,
  type RevenueCatWebhookEvent,
} from "../../contracts/billing/revenueCatWebhookContracts";
import {
  computeEntitlementUpdate,
  EMPTY_ENTITLEMENT_SNAPSHOT,
  type EntitlementSnapshot,
} from "./revenueCatEventClassification";

export type RevenueCatWebhookOutcome =
  | { status: "applied"; firebaseUid: string }
  | { status: "duplicate"; firebaseUid: string }
  | { status: "stale"; firebaseUid: string }
  | { status: "ignored_anonymous_user" }
  | { status: "ignored_transfer_without_uid" };

function docToSnapshot(data: FirebaseFirestore.DocumentData | undefined): EntitlementSnapshot {
  if (!data) return EMPTY_ENTITLEMENT_SNAPSHOT;
  const expirationDatesMs: Record<string, number> = {};
  const rawExpirations = (data.expirationDates as Record<string, Timestamp> | undefined) ?? {};
  for (const [key, value] of Object.entries(rawExpirations)) {
    expirationDatesMs[key] = value.toMillis();
  }
  return {
    activeEntitlements: (data.activeEntitlements as string[] | undefined) ?? [],
    productIds: (data.productIds as string[] | undefined) ?? [],
    expirationDatesMs,
    willRenew: (data.willRenew as boolean | undefined) ?? false,
    billingIssueDetectedAtMs: (data.billingIssueDetectedAt as Timestamp | null | undefined)?.toMillis() ?? null,
    purchaseSource: (data.purchaseSource as EntitlementSnapshot["purchaseSource"]) ?? null,
    store: (data.store as string | null | undefined) ?? null,
    environment: (data.environment as EntitlementSnapshot["environment"]) ?? null,
    latestEventType: (data.latestEventType as string | null | undefined) ?? null,
    latestEventAtMs: (data.latestEventAt as Timestamp | null | undefined)?.toMillis() ?? null,
  };
}

function snapshotToDoc(uid: string, snapshot: EntitlementSnapshot): EntitlementMirrorDoc {
  const expirationDates: Record<string, Timestamp> = {};
  for (const [key, ms] of Object.entries(snapshot.expirationDatesMs)) {
    expirationDates[key] = Timestamp.fromMillis(ms);
  }
  return {
    schemaVersion: ENTITLEMENT_SCHEMA_VERSION,
    revenueCatAppUserId: uid,
    activeEntitlements: snapshot.activeEntitlements,
    productIds: snapshot.productIds,
    purchaseSource: snapshot.purchaseSource,
    latestEventType: snapshot.latestEventType,
    expirationDates,
    willRenew: snapshot.willRenew,
    billingIssueDetectedAt: snapshot.billingIssueDetectedAtMs !== null ? Timestamp.fromMillis(snapshot.billingIssueDetectedAtMs) : null,
    lastSyncedAt: Timestamp.now(),
    store: snapshot.store,
    environment: snapshot.environment,
    latestEventAt: snapshot.latestEventAtMs !== null ? Timestamp.fromMillis(snapshot.latestEventAtMs) : null,
  };
}

/**
 * Applies one already-validated RevenueCat webhook event. Idempotent
 * (re-delivering the exact same `event.id` is a no-op) and ordering-aware
 * (an event older than the entitlement doc's current `latestEventAt` is
 * recorded for idempotency but does not overwrite newer state — protects
 * against RevenueCat's at-least-once, not-necessarily-in-order delivery).
 *
 * `TRANSFER` is handled separately by the caller (`applyTransferEvent`
 * below) since it touches two documents; every other event type maps to
 * exactly one `firebaseUid` (`event.app_user_id`, which **is** the Firebase
 * UID by construction — Android's `RevenueCatIdentityCoordinator` always
 * configures RevenueCat with the Firebase UID as App User ID, never email).
 */
export async function applyRevenueCatWebhookEvent(event: RevenueCatWebhookEvent): Promise<RevenueCatWebhookOutcome> {
  if (event.type === "TRANSFER") {
    return applyTransferEvent(event);
  }

  const firebaseUid = event.app_user_id;
  if (firebaseUid.startsWith(RC_ANONYMOUS_ID_PREFIX)) {
    logger.warn("revenueCatWebhook: ignoring event for an anonymous RevenueCat user (no Firebase UID mapping)", {
      eventId: event.id,
      eventType: event.type,
    });
    return { status: "ignored_anonymous_user" };
  }

  const eventDocRef = firestore.collection("billingWebhookEvents").doc(event.id);
  const entitlementRef = firestore.collection("entitlements").doc(firebaseUid);

  const outcome = await firestore.runTransaction(async (tx) => {
    const [eventSnap, entitlementSnap] = await Promise.all([tx.get(eventDocRef), tx.get(entitlementRef)]);

    if (eventSnap.exists) {
      return "duplicate" as const;
    }

    const existingSnapshot = docToSnapshot(entitlementSnap.data());
    if (existingSnapshot.latestEventAtMs !== null && event.event_timestamp_ms < existingSnapshot.latestEventAtMs) {
      // Out-of-order delivery: record the event id (so a retry of this same
      // stale event is also a no-op) but never regress entitlement state.
      tx.set(eventDocRef, {
        source: "revenuecat",
        eventType: event.type,
        firebaseUid,
        eventTimestampMs: event.event_timestamp_ms,
        processedAt: FieldValue.serverTimestamp(),
      });
      return "stale" as const;
    }

    const updatedSnapshot = computeEntitlementUpdate(existingSnapshot, event);
    tx.set(entitlementRef, snapshotToDoc(firebaseUid, updatedSnapshot), { merge: true });
    tx.set(eventDocRef, {
      source: "revenuecat",
      eventType: event.type,
      firebaseUid,
      eventTimestampMs: event.event_timestamp_ms,
      processedAt: FieldValue.serverTimestamp(),
    });
    return "applied" as const;
  });

  logger.info("revenueCatWebhook event processed", { eventId: event.id, eventType: event.type, firebaseUid, outcome });
  return { status: outcome, firebaseUid };
}

/**
 * `TRANSFER` moves entitlements from one RevenueCat customer to another —
 * modeled here as: remove the transferred entitlement IDs from every
 * `transferred_from` uid's doc, and grant them (using this event's
 * `product_id`/`expiration_at_ms`) on every `transferred_to` uid's doc.
 * Anonymous-prefixed uids on either side are skipped (never create a
 * `entitlements/$RCAnonymousID:...` document).
 */
async function applyTransferEvent(event: RevenueCatWebhookEvent): Promise<RevenueCatWebhookOutcome> {
  const fromUids = (event.transferred_from ?? []).filter((uid) => !uid.startsWith(RC_ANONYMOUS_ID_PREFIX));
  const toUids = (event.transferred_to ?? []).filter((uid) => !uid.startsWith(RC_ANONYMOUS_ID_PREFIX));
  const primaryToUid = toUids[0];

  if (!primaryToUid) {
    logger.warn("revenueCatWebhook: TRANSFER event with no resolvable destination Firebase UID", { eventId: event.id });
    return { status: "ignored_transfer_without_uid" };
  }

  const eventDocRef = firestore.collection("billingWebhookEvents").doc(event.id);
  const fromRefs = fromUids.map((uid) => firestore.collection("entitlements").doc(uid));
  const toRefs = toUids.map((uid) => firestore.collection("entitlements").doc(uid));

  await firestore.runTransaction(async (tx) => {
    // Firestore transactions require every read to happen before any write —
    // read the dedup doc and every affected entitlement doc up front, then
    // compute and write, rather than interleaving get()/set() per uid.
    const [eventSnap, fromSnaps, toSnaps] = await Promise.all([
      tx.get(eventDocRef),
      Promise.all(fromRefs.map((ref) => tx.get(ref))),
      Promise.all(toRefs.map((ref) => tx.get(ref))),
    ]);
    if (eventSnap.exists) return;

    const entitlementIds = event.entitlement_ids ?? [];

    fromRefs.forEach((ref, index) => {
      const snapshot = docToSnapshot(fromSnaps[index]?.data());
      const updated: EntitlementSnapshot = {
        ...snapshot,
        activeEntitlements: snapshot.activeEntitlements.filter((id) => !entitlementIds.includes(id)),
        latestEventType: event.type,
        latestEventAtMs: event.event_timestamp_ms,
      };
      tx.set(ref, snapshotToDoc(fromUids[index]!, updated), { merge: true });
    });

    toRefs.forEach((ref, index) => {
      const snapshot = docToSnapshot(toSnaps[index]?.data());
      const updated = computeEntitlementUpdate(snapshot, event);
      tx.set(ref, snapshotToDoc(toUids[index]!, updated), { merge: true });
    });

    tx.set(eventDocRef, {
      source: "revenuecat",
      eventType: event.type,
      firebaseUid: primaryToUid,
      eventTimestampMs: event.event_timestamp_ms,
      processedAt: FieldValue.serverTimestamp(),
    });
  });

  logger.info("revenueCatWebhook TRANSFER processed", { eventId: event.id, fromUids, toUids });
  return { status: "applied", firebaseUid: primaryToUid };
}
