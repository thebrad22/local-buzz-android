/**
 * Writes `notifications/{uid}/items/{notificationId}` documents
 * (`NOTIFICATIONS.md`). The only writer — `firestore.rules` denies client
 * `create`/`delete` on this collection entirely, matching the existing
 * `AppNotification.kt` doc comment ("server-created only").
 *
 * Deduplication is deliberately NOT a separate "dedup record" collection
 * (unlike `recordEngagement.ts`'s `analyticsDedup`) — the notification
 * document's own ID IS the dedup key (`{uid}_{type}_{entityId}_{scheduledWindow}`,
 * see `notificationContracts.ts`), created with the Admin SDK's `.create()`
 * (not `.set()`), which throws `ALREADY_EXISTS` if the ID is already taken.
 * That failure is caught and treated as "already sent" rather than an
 * error, so a second delivery attempt (scheduler retry, at-least-once
 * Firestore trigger redelivery) is a safe no-op with one fewer Firestore
 * read per attempt than a separate dedup lookup would need.
 */
import { FieldValue } from "firebase-admin/firestore";
import { firestore } from "../../config/firebaseAdmin";
import type { NotificationPayload } from "../../contracts/notifications/notificationContracts";

const FIRESTORE_ALREADY_EXISTS_GRPC_CODE = 6;

/** Firestore document IDs may not contain `/`, may not exceed 1500 bytes,
 * and may not be exactly `.` or `..`. Dedup keys are built from uids/entity
 * ids/labels that never contain `/`, but this is defense-in-depth. */
function sanitizeDocId(rawKey: string): string {
  const sanitized = rawKey.replace(/\//g, "_").slice(0, 300);
  return sanitized.length > 0 ? sanitized : "notification";
}

function isAlreadyExistsError(error: unknown): boolean {
  if (typeof error !== "object" || error === null) return false;
  const code = (error as { code?: unknown }).code;
  return code === FIRESTORE_ALREADY_EXISTS_GRPC_CODE || code === "already-exists";
}

export interface WriteNotificationResult {
  readonly created: boolean;
  readonly notificationId: string;
}

export async function writeNotification(payload: NotificationPayload): Promise<WriteNotificationResult> {
  const notificationId = sanitizeDocId(payload.dedupKey);
  const ref = firestore.collection("notifications").doc(payload.uid).collection("items").doc(notificationId);
  try {
    await ref.create({
      schemaVersion: 1,
      type: payload.type,
      title: payload.title,
      body: payload.body ?? null,
      imageUrl: payload.imageUrl ?? null,
      deepLink: payload.deepLink ?? null,
      data: payload.data ?? {},
      readAt: null,
      createdAt: FieldValue.serverTimestamp(),
      expiresAt: payload.expiresAt ?? null,
    });
    return { created: true, notificationId };
  } catch (error) {
    if (isAlreadyExistsError(error)) {
      return { created: false, notificationId };
    }
    throw error;
  }
}
