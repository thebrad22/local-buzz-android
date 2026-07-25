import { firestore } from "../../src/config/firebaseAdmin";
import { writeNotification } from "../../src/services/notifications/notificationWriter";
import type { NotificationPayload } from "../../src/contracts/notifications/notificationContracts";

const UID = "writer-test-uid";

async function cleanup() {
  const snap = await firestore.collection("notifications").doc(UID).collection("items").get();
  await Promise.all(snap.docs.map((doc) => doc.ref.delete()));
}

describe("writeNotification", () => {
  afterEach(cleanup);

  it("creates a notification document with the dedup key as its ID", async () => {
    const payload: NotificationPayload = {
      uid: UID,
      type: "event_reminder",
      title: "Test",
      body: "Body",
      deepLink: "localbuzz://events/e1",
      data: { eventId: "e1" },
      dedupKey: `${UID}_event_reminder_e1_24h`,
    };
    const result = await writeNotification(payload);
    expect(result.created).toBe(true);
    expect(result.notificationId).toBe(payload.dedupKey);

    const snap = await firestore.collection("notifications").doc(UID).collection("items").doc(payload.dedupKey).get();
    expect(snap.exists).toBe(true);
    expect(snap.data()).toMatchObject({ type: "event_reminder", title: "Test", readAt: null });
  });

  it("returns created: false on a duplicate dedup key, without overwriting", async () => {
    const payload: NotificationPayload = { uid: UID, type: "event_reminder", title: "First", dedupKey: `${UID}_dup_test` };
    const first = await writeNotification(payload);
    const second = await writeNotification({ ...payload, title: "Second (should not land)" });
    expect(first.created).toBe(true);
    expect(second.created).toBe(false);

    const snap = await firestore.collection("notifications").doc(UID).collection("items").doc(payload.dedupKey).get();
    expect(snap.data()?.title).toBe("First");
  });

  it("sanitizes a dedup key that contains a slash", async () => {
    const payload: NotificationPayload = { uid: UID, type: "buzz_reply", title: "T", dedupKey: `${UID}/weird/key` };
    const result = await writeNotification(payload);
    expect(result.notificationId).not.toContain("/");
  });
});
