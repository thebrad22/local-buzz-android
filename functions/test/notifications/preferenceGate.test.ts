import { firestore } from "../../src/config/firebaseAdmin";
import { isCategoryEnabled, isBlocked } from "../../src/services/notifications/preferenceGate";

const UID = "pref-test-uid";

async function setPrefs(prefs: Record<string, boolean>) {
  await firestore.doc(`users/${UID}/private/profile`).set({ notificationPreferences: prefs }, { merge: true });
}

describe("isCategoryEnabled", () => {
  afterEach(async () => {
    await firestore.doc(`users/${UID}/private/profile`).delete();
  });

  it("defaults every category to true, except marketing, when the profile is missing", async () => {
    expect(await isCategoryEnabled(UID, "savedEventReminders")).toBe(true);
    expect(await isCategoryEnabled(UID, "tripReminders")).toBe(true);
    expect(await isCategoryEnabled(UID, "marketing")).toBe(false);
  });

  it("respects an explicit false preference", async () => {
    await setPrefs({ savedEventReminders: false });
    expect(await isCategoryEnabled(UID, "savedEventReminders")).toBe(false);
  });

  it("respects an explicit true marketing opt-in", async () => {
    await setPrefs({ marketing: true });
    expect(await isCategoryEnabled(UID, "marketing")).toBe(true);
  });

  it("falls back to buzzReplies for buzzReactions when that field doesn't exist yet", async () => {
    await setPrefs({ buzzReplies: false });
    expect(await isCategoryEnabled(UID, "buzzReactions")).toBe(false);
    await setPrefs({ buzzReplies: true });
    expect(await isCategoryEnabled(UID, "buzzReactions")).toBe(true);
  });

  it("uses the buzzReactions field directly once it exists", async () => {
    await setPrefs({ buzzReplies: true, buzzReactions: false });
    expect(await isCategoryEnabled(UID, "buzzReactions")).toBe(false);
  });
});

describe("isBlocked", () => {
  const BLOCKER = "blocker-uid";
  const BLOCKED = "blocked-uid";

  afterEach(async () => {
    await firestore.doc(`blocks/${BLOCKER}/blockedUsers/${BLOCKED}`).delete();
  });

  it("is false with no block record", async () => {
    expect(await isBlocked(BLOCKER, BLOCKED)).toBe(false);
  });

  it("is true once a block record exists", async () => {
    await firestore.doc(`blocks/${BLOCKER}/blockedUsers/${BLOCKED}`).set({ createdAt: new Date() });
    expect(await isBlocked(BLOCKER, BLOCKED)).toBe(true);
  });

  it("is always false for a uid checked against itself", async () => {
    expect(await isBlocked(BLOCKER, BLOCKER)).toBe(false);
  });
});
