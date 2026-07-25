/**
 * `moderateBuzzMessageHandler` runs on the real Admin SDK (bypasses rules
 * by design), so — like `recordEngagement.test.ts` — this only needs the
 * Firestore emulator running, not a `RulesTestEnvironment`. Uses
 * `FakeModerationProvider` throughout; no Gemini key needed.
 */
import { firestore } from "../../src/config/firebaseAdmin";
import { FakeModerationProvider } from "../../src/services/moderation/fakeModerationProvider";
import type { ModerationProvider } from "../../src/contracts/moderation/moderationContracts";
import {
  moderateBuzzMessageHandler,
  ModerateBuzzMessageForbiddenError,
  ModerateBuzzMessageNotFoundError,
  ModerateBuzzMessageValidationError,
  ModerateBuzzMessageRateLimitError,
} from "../../src/functions/moderation/moderateBuzzMessage";

const AUTHOR_UID = "author-uid";
const CHANNEL_ID = "chan-mod-test";

async function seedMessage(messageId: string, text: string | null, authorUid = AUTHOR_UID) {
  await firestore
    .collection("buzzChannels")
    .doc(CHANNEL_ID)
    .collection("messages")
    .doc(messageId)
    .set({
      authorUid,
      text,
      imageUrl: null,
      moderationStatus: "approved",
      moderationLabels: [],
      createdAt: new Date(),
    });
}

async function getMessage(messageId: string) {
  const snap = await firestore.collection("buzzChannels").doc(CHANNEL_ID).collection("messages").doc(messageId).get();
  return snap.data();
}

async function cleanupMessage(messageId: string) {
  await firestore.collection("buzzChannels").doc(CHANNEL_ID).collection("messages").doc(messageId).delete();
}

const fakeProvider: ModerationProvider = new FakeModerationProvider();

describe("moderateBuzzMessageHandler", () => {
  afterEach(async () => {
    const queued = await firestore.collection("moderationQueue").where("channelId", "==", CHANNEL_ID).get();
    await Promise.all(queued.docs.map((doc) => doc.ref.delete()));
  });

  it("rejects a malformed request", async () => {
    await expect(
      moderateBuzzMessageHandler(AUTHOR_UID, { channelId: "chan-1" }, fakeProvider),
    ).rejects.toBeInstanceOf(ModerateBuzzMessageValidationError);
  });

  it("rejects a request for a message that doesn't exist", async () => {
    await expect(
      moderateBuzzMessageHandler(AUTHOR_UID, { channelId: CHANNEL_ID, messageId: "does-not-exist" }, fakeProvider),
    ).rejects.toBeInstanceOf(ModerateBuzzMessageNotFoundError);
  });

  it("rejects a caller who is neither the author nor a moderator", async () => {
    await seedMessage("msg-forbidden", "hello");
    try {
      await expect(
        moderateBuzzMessageHandler("someone-else-uid", { channelId: CHANNEL_ID, messageId: "msg-forbidden" }, fakeProvider),
      ).rejects.toBeInstanceOf(ModerateBuzzMessageForbiddenError);
    } finally {
      await cleanupMessage("msg-forbidden");
    }
  });

  it("allows a moderator to check a message they don't author", async () => {
    await seedMessage("msg-mod-check", "hello");
    try {
      const result = await moderateBuzzMessageHandler(
        "some-moderator-uid",
        { channelId: CHANNEL_ID, messageId: "msg-mod-check" },
        fakeProvider,
        true,
      );
      expect(result.status).toBe("approved");
    } finally {
      await cleanupMessage("msg-mod-check");
    }
  });

  it("leaves a safe message approved with no labels", async () => {
    await seedMessage("msg-safe", "just chatting about the weather");
    try {
      const result = await moderateBuzzMessageHandler(AUTHOR_UID, { channelId: CHANNEL_ID, messageId: "msg-safe" }, fakeProvider);
      expect(result).toEqual({ status: "approved", labels: [], rejectionReason: null });
      expect((await getMessage("msg-safe"))?.moderationStatus).toBe("approved");
    } finally {
      await cleanupMessage("msg-safe");
    }
  });

  it("hides a message classified as spam and returns a concise rejection reason", async () => {
    await seedMessage("msg-spam", "FREE MONEY click here now");
    try {
      const result = await moderateBuzzMessageHandler(AUTHOR_UID, { channelId: CHANNEL_ID, messageId: "msg-spam" }, fakeProvider);
      expect(result.status).toBe("hidden");
      expect(result.labels).toEqual(["spam"]);
      expect(result.rejectionReason).toBeTruthy();

      const stored = await getMessage("msg-spam");
      expect(stored?.moderationStatus).toBe("hidden");
      expect(stored?.moderationLabels).toContain("spam");
    } finally {
      await cleanupMessage("msg-spam");
    }
  });

  it("never sets moderationStatus to removed — only approved or hidden", async () => {
    await seedMessage("msg-harassment", "go harass someone else");
    try {
      const result = await moderateBuzzMessageHandler(AUTHOR_UID, { channelId: CHANNEL_ID, messageId: "msg-harassment" }, fakeProvider);
      expect(["approved", "hidden"]).toContain(result.status);
    } finally {
      await cleanupMessage("msg-harassment");
    }
  });

  it("soft-flags off-topic content without hiding it", async () => {
    await seedMessage("msg-offtopic", "unrelated topic here, ignore this");
    try {
      const result = await moderateBuzzMessageHandler(AUTHOR_UID, { channelId: CHANNEL_ID, messageId: "msg-offtopic" }, fakeProvider);
      expect(result.status).toBe("approved");
      expect(result.labels).toEqual(["off_topic"]);
      expect((await getMessage("msg-offtopic"))?.moderationLabels).toContain("off_topic");
    } finally {
      await cleanupMessage("msg-offtopic");
    }
  });

  it("queues uncertain content for human review instead of hiding it", async () => {
    await seedMessage("msg-uncertain", "this is maybe unsafe content, not sure");
    try {
      const result = await moderateBuzzMessageHandler(AUTHOR_UID, { channelId: CHANNEL_ID, messageId: "msg-uncertain" }, fakeProvider);
      expect(result.status).toBe("approved");

      const queued = await firestore
        .collection("moderationQueue")
        .where("channelId", "==", CHANNEL_ID)
        .where("messageId", "==", "msg-uncertain")
        .get();
      expect(queued.empty).toBe(false);
    } finally {
      await cleanupMessage("msg-uncertain");
    }
  });

  it("degrades a Gemini-unavailable provider to the uncertain/queued path, never a thrown error", async () => {
    await seedMessage("msg-gemini-down", "some ordinary text");
    const alwaysUnavailable: ModerationProvider = { moderate: () => Promise.resolve({ label: "uncertain", confidence: 0 }) };
    try {
      const result = await moderateBuzzMessageHandler(AUTHOR_UID, { channelId: CHANNEL_ID, messageId: "msg-gemini-down" }, alwaysUnavailable);
      expect(result.status).toBe("approved");
    } finally {
      await cleanupMessage("msg-gemini-down");
    }
  });

  it("enforces a per-minute rate limit per uid", async () => {
    const rateLimitUid = "rate-limit-moderation-uid";
    await seedMessage("msg-rate-limit", "hello", rateLimitUid);
    try {
      for (let i = 0; i < 20; i += 1) {
        await moderateBuzzMessageHandler(rateLimitUid, { channelId: CHANNEL_ID, messageId: "msg-rate-limit" }, fakeProvider);
      }
      await expect(
        moderateBuzzMessageHandler(rateLimitUid, { channelId: CHANNEL_ID, messageId: "msg-rate-limit" }, fakeProvider),
      ).rejects.toBeInstanceOf(ModerateBuzzMessageRateLimitError);

      const now = new Date();
      const bucket = `${rateLimitUid}_${now.toISOString().slice(0, 10).replace(/-/g, "")}${String(now.getUTCHours()).padStart(2, "0")}${String(now.getUTCMinutes()).padStart(2, "0")}`;
      await firestore.collection("moderationRateLimits").doc(bucket).delete();
    } finally {
      await cleanupMessage("msg-rate-limit");
    }
  }, 30000);
});
