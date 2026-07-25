import { firestore } from "../../src/config/firebaseAdmin";
import { sendBuzzReplyNotificationHandler } from "../../src/functions/notifications/sendBuzzReplyNotification";

const CHANNEL_ID = "reply-test-channel";
const PARENT_ID = "parent-msg-1";
const AUTHOR_UID = "reply-parent-author";
const REPLIER_UID = "reply-sender";

async function cleanup() {
  await firestore.collection("buzzChannels").doc(CHANNEL_ID).collection("messages").doc(PARENT_ID).delete();
  await firestore.doc(`blocks/${AUTHOR_UID}/blockedUsers/${REPLIER_UID}`).delete();
  const snap = await firestore.collection("notifications").doc(AUTHOR_UID).collection("items").get();
  await Promise.all(snap.docs.map((doc) => doc.ref.delete()));
}

describe("sendBuzzReplyNotificationHandler", () => {
  afterEach(cleanup);

  it("notifies the parent message's author on a reply", async () => {
    await firestore.collection("buzzChannels").doc(CHANNEL_ID).collection("messages").doc(PARENT_ID).set({
      authorUid: AUTHOR_UID,
      text: "Original",
    });
    const result = await sendBuzzReplyNotificationHandler(CHANNEL_ID, "reply-msg-1", {
      authorUid: REPLIER_UID,
      text: "A reply",
      replyToMessageId: PARENT_ID,
      moderationStatus: "approved",
    });
    expect(result.notified).toBe(true);
  });

  it("does not notify on a self-reply", async () => {
    await firestore.collection("buzzChannels").doc(CHANNEL_ID).collection("messages").doc(PARENT_ID).set({
      authorUid: AUTHOR_UID,
      text: "Original",
    });
    const result = await sendBuzzReplyNotificationHandler(CHANNEL_ID, "reply-msg-2", {
      authorUid: AUTHOR_UID,
      text: "Replying to myself",
      replyToMessageId: PARENT_ID,
      moderationStatus: "approved",
    });
    expect(result.notified).toBe(false);
    expect(result.reason).toBe("self_reply");
  });

  it("does not notify when the recipient has blocked the sender", async () => {
    await firestore.collection("buzzChannels").doc(CHANNEL_ID).collection("messages").doc(PARENT_ID).set({
      authorUid: AUTHOR_UID,
      text: "Original",
    });
    await firestore.doc(`blocks/${AUTHOR_UID}/blockedUsers/${REPLIER_UID}`).set({ createdAt: new Date() });
    const result = await sendBuzzReplyNotificationHandler(CHANNEL_ID, "reply-msg-3", {
      authorUid: REPLIER_UID,
      text: "A reply",
      replyToMessageId: PARENT_ID,
      moderationStatus: "approved",
    });
    expect(result.notified).toBe(false);
    expect(result.reason).toBe("blocked");
  });

  it("does nothing for a top-level (non-reply) message", async () => {
    const result = await sendBuzzReplyNotificationHandler(CHANNEL_ID, "top-level-1", {
      authorUid: REPLIER_UID,
      text: "Not a reply",
    });
    expect(result.notified).toBe(false);
    expect(result.reason).toBe("not_a_reply");
  });

  it("does nothing when the parent message was soft-deleted", async () => {
    await firestore.collection("buzzChannels").doc(CHANNEL_ID).collection("messages").doc(PARENT_ID).set({
      authorUid: AUTHOR_UID,
      text: "Original",
      deletedAt: new Date(),
    });
    const result = await sendBuzzReplyNotificationHandler(CHANNEL_ID, "reply-msg-4", {
      authorUid: REPLIER_UID,
      text: "A reply",
      replyToMessageId: PARENT_ID,
      moderationStatus: "approved",
    });
    expect(result.notified).toBe(false);
    expect(result.reason).toBe("parent_deleted");
  });
});
