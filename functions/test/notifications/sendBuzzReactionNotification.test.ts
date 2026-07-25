import { firestore } from "../../src/config/firebaseAdmin";
import {
  sendBuzzReactionNotificationHandler,
  detectReactionIncrease,
} from "../../src/functions/notifications/sendBuzzReactionNotification";

describe("detectReactionIncrease", () => {
  it("is true when any emoji count goes up", () => {
    expect(detectReactionIncrease({ "👍": 1 }, { "👍": 2 })).toBe(true);
  });
  it("is false when counts are unchanged", () => {
    expect(detectReactionIncrease({ "👍": 2 }, { "👍": 2 })).toBe(false);
  });
  it("is true for a brand-new emoji key", () => {
    expect(detectReactionIncrease({}, { "🎉": 1 })).toBe(true);
  });
  it("is false when a count decreases (a reaction was removed)", () => {
    expect(detectReactionIncrease({ "👍": 2 }, { "👍": 1 })).toBe(false);
  });
});

const CHANNEL_ID = "reaction-test-channel";
const MESSAGE_ID = "reaction-msg-1";
const AUTHOR_UID = "reaction-author";

async function cleanup() {
  const snap = await firestore.collection("notifications").doc(AUTHOR_UID).collection("items").get();
  await Promise.all(snap.docs.map((doc) => doc.ref.delete()));
}

describe("sendBuzzReactionNotificationHandler", () => {
  afterEach(cleanup);

  it("notifies the author when a reaction count increases", async () => {
    const before = { authorUid: AUTHOR_UID, reactionCounts: {} };
    const after = { authorUid: AUTHOR_UID, reactionCounts: { "👍": 1 } };
    const result = await sendBuzzReactionNotificationHandler(CHANNEL_ID, MESSAGE_ID, before, after);
    expect(result.notified).toBe(true);
  });

  it("does not notify when reaction counts are unchanged", async () => {
    const before = { authorUid: AUTHOR_UID, reactionCounts: { "👍": 1 } };
    const after = { authorUid: AUTHOR_UID, reactionCounts: { "👍": 1 } };
    const result = await sendBuzzReactionNotificationHandler(CHANNEL_ID, MESSAGE_ID, before, after);
    expect(result.notified).toBe(false);
    expect(result.reason).toBe("no_increase");
  });

  it("does not notify for a deleted message", async () => {
    const before = { authorUid: AUTHOR_UID, reactionCounts: {}, deletedAt: null };
    const after = { authorUid: AUTHOR_UID, reactionCounts: { "👍": 1 }, deletedAt: new Date() };
    const result = await sendBuzzReactionNotificationHandler(CHANNEL_ID, MESSAGE_ID, before, after);
    expect(result.notified).toBe(false);
    expect(result.reason).toBe("message_deleted");
  });
});
