/**
 * Preference + block-relationship checks every notification-sending
 * Function must run BEFORE writing/pushing (`NOTIFICATIONS.md`
 * §"Preference enforcement" — the backend enforces preferences, never
 * relies on Android alone to decide whether to display something).
 */
import { firestore } from "../../config/firebaseAdmin";
import { CATEGORY_DEFAULTS, type NotificationCategory } from "../../contracts/notifications/notificationContracts";

interface PrivateProfileSnapshotShape {
  readonly notificationPreferences?: Record<string, boolean>;
}

export async function isCategoryEnabled(uid: string, category: NotificationCategory): Promise<boolean> {
  const snap = await firestore.doc(`users/${uid}/private/profile`).get();
  if (!snap.exists) {
    return CATEGORY_DEFAULTS[category];
  }
  const prefs = (snap.data() as PrivateProfileSnapshotShape | undefined)?.notificationPreferences ?? {};

  if (category === "buzzReactions" && !("buzzReactions" in prefs)) {
    // `buzzReactions` doesn't exist as its own field on the Android
    // `NotificationPreferences` model yet (NOTIFICATIONS.md) — fall back to
    // `buzzReplies` rather than defaulting to "always on" so this stays
    // correctly gated the moment the Android field lands, with no backend
    // change required then.
    return typeof prefs.buzzReplies === "boolean" ? prefs.buzzReplies : CATEGORY_DEFAULTS.buzzReplies;
  }

  const value = prefs[category];
  return typeof value === "boolean" ? value : CATEGORY_DEFAULTS[category];
}

/** `true` when [blockerUid] has blocked [blockedUid] — i.e. [blockedUid]'s
 * activity should never generate a notification for [blockerUid]. Mirrors
 * `blocks/{uid}/blockedUsers/{blockedUid}` (SECURITY.md/firestore.rules). */
export async function isBlocked(blockerUid: string, blockedUid: string): Promise<boolean> {
  if (blockerUid === blockedUid) return false;
  const snap = await firestore.doc(`blocks/${blockerUid}/blockedUsers/${blockedUid}`).get();
  return snap.exists;
}
