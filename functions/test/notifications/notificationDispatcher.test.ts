/**
 * Exercises `dispatchNotification` end-to-end against the real Firestore
 * emulator with an injected fake push service — `FcmPushDeliveryService`
 * itself is never invoked here (there is no FCM/Messaging emulator; a real
 * send would hit production FCM with no valid credentials in this
 * environment — see `feature/notifications/FEATURE_STATUS.md` "Known
 * gaps").
 */
import { firestore } from "../../src/config/firebaseAdmin";
import { dispatchNotification } from "../../src/services/notifications/notificationDispatcher";
import type { PushDeliveryService, PushNotificationContent } from "../../src/services/notifications/pushDeliveryService";
import type { NotificationPayload } from "../../src/contracts/notifications/notificationContracts";

const UID = "dispatch-test-uid";

class FakePushDeliveryService implements PushDeliveryService {
  calls: Array<{ uid: string; content: PushNotificationContent; data: Record<string, string> }> = [];

  sendToUser(uid: string, content: PushNotificationContent, data: Record<string, string>) {
    this.calls.push({ uid, content, data });
    return Promise.resolve({ attempted: 1, succeeded: 1, staleTokensRemoved: 0 });
  }
}

async function cleanup() {
  await firestore.doc(`users/${UID}/private/profile`).delete();
  const snap = await firestore.collection("notifications").doc(UID).collection("items").get();
  await Promise.all(snap.docs.map((doc) => doc.ref.delete()));
}

describe("dispatchNotification", () => {
  afterEach(cleanup);

  it("writes the notification and sends a push when the category is enabled (default)", async () => {
    const fake = new FakePushDeliveryService();
    const payload: NotificationPayload = { uid: UID, type: "event_reminder", title: "T", dedupKey: `${UID}_dispatch_1` };
    const outcome = await dispatchNotification(payload, fake);
    expect(outcome.status).toBe("sent");
    expect(fake.calls).toHaveLength(1);

    const snap = await firestore.collection("notifications").doc(UID).collection("items").doc(payload.dedupKey).get();
    expect(snap.exists).toBe(true);
  });

  it("skips (no write, no push) when the category preference is disabled", async () => {
    await firestore.doc(`users/${UID}/private/profile`).set({ notificationPreferences: { savedEventReminders: false } });
    const fake = new FakePushDeliveryService();
    const payload: NotificationPayload = { uid: UID, type: "event_reminder", title: "T", dedupKey: `${UID}_dispatch_2` };
    const outcome = await dispatchNotification(payload, fake);
    expect(outcome.status).toBe("skipped_preference");
    expect(fake.calls).toHaveLength(0);

    const snap = await firestore.collection("notifications").doc(UID).collection("items").doc(payload.dedupKey).get();
    expect(snap.exists).toBe(false);
  });

  it("does not send twice for the same dedup key (scheduler-retry-safe)", async () => {
    const fake = new FakePushDeliveryService();
    const payload: NotificationPayload = { uid: UID, type: "event_reminder", title: "T", dedupKey: `${UID}_dispatch_3` };
    const first = await dispatchNotification(payload, fake);
    const second = await dispatchNotification(payload, fake);
    expect(first.status).toBe("sent");
    expect(second.status).toBe("skipped_duplicate");
    expect(fake.calls).toHaveLength(1);
  });

  it("never gates a mandatory (unmapped) category behind a preference", async () => {
    // data_export_ready / account_deletion_update map to `null` in
    // TYPE_TO_CATEGORY — always sent regardless of any preference doc.
    await firestore.doc(`users/${UID}/private/profile`).set({ notificationPreferences: {} });
    const fake = new FakePushDeliveryService();
    const payload: NotificationPayload = { uid: UID, type: "account_deletion_update", title: "T", dedupKey: `${UID}_dispatch_4` };
    const outcome = await dispatchNotification(payload, fake);
    expect(outcome.status).toBe("sent");
  });
});
