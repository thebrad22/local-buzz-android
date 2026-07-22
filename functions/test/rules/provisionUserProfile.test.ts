/**
 * `provisionUserProfileHandler` runs on the real Admin SDK (bypasses rules
 * by design), so this doesn't need `RulesTestEnvironment` — it only needs
 * the Firestore emulator running, which `test:rules`'s
 * `firebase emulators:exec --only firestore,storage` already provides via
 * `FIRESTORE_EMULATOR_HOST` (auto-detected by `firebase-admin`, same
 * mechanism every other file in this directory relies on). Lives alongside
 * the rules tests rather than under the default `npm test` config because
 * it genuinely needs a running Firestore instance, not a rules-simulation
 * environment.
 */
import { firestore } from "../../src/config/firebaseAdmin";
import { provisionUserProfileHandler } from "../../src/functions/provisionUserProfile";

async function clearUser(uid: string) {
  await firestore.collection("users").doc(uid).delete();
  await firestore.collection("publicProfiles").doc(uid).delete();
}

describe("provisionUserProfileHandler", () => {
  afterEach(async () => {
    await clearUser("user-1");
    await clearUser("user-2");
  });

  it("creates both users/{uid} and publicProfiles/{uid} with safe defaults", async () => {
    const result = await provisionUserProfileHandler("user-1", "alex@example.com", "Alex");
    expect(result.provisioned).toBe(true);

    const userSnap = await firestore.collection("users").doc("user-1").get();
    expect(userSnap.exists).toBe(true);
    const user = userSnap.data();
    expect(user).toMatchObject({
      schemaVersion: 1,
      email: "alex@example.com",
      displayName: "Alex",
      photoUrl: null,
      roles: ["user"],
      onboardingComplete: false,
      accountStatus: "active",
      isBusinessOwner: false,
    });
    expect(user?.createdAt).toBeDefined();
    expect(user?.updatedAt).toBeDefined();
    expect(user?.lastActiveAt).toBeDefined();

    const publicSnap = await firestore.collection("publicProfiles").doc("user-1").get();
    expect(publicSnap.exists).toBe(true);
    expect(publicSnap.data()).toMatchObject({
      schemaVersion: 1,
      displayName: "Alex",
      photoUrl: null,
      bio: null,
      approximateAreaLabel: null,
      supporterBadge: false,
    });
  });

  it("is idempotent — a second call for the same uid does not overwrite existing data", async () => {
    await provisionUserProfileHandler("user-1", "alex@example.com", "Alex");
    // Simulate the account having since been edited (e.g. onboarding
    // completed, display name changed) — a naive re-provision would clobber this.
    await firestore.collection("users").doc("user-1").update({ onboardingComplete: true, displayName: "Alexandra" });

    const result = await provisionUserProfileHandler("user-1", "alex@example.com", "Someone Else");
    expect(result.provisioned).toBe(false);

    const userSnap = await firestore.collection("users").doc("user-1").get();
    expect(userSnap.data()).toMatchObject({ onboardingComplete: true, displayName: "Alexandra" });
  });

  it("provisions each uid independently — one call never touches another uid's documents", async () => {
    await provisionUserProfileHandler("user-1", "alex@example.com", "Alex");
    await provisionUserProfileHandler("user-2", "sam@example.com", "Sam");

    const user1 = await firestore.collection("users").doc("user-1").get();
    const user2 = await firestore.collection("users").doc("user-2").get();
    expect(user1.data()?.displayName).toBe("Alex");
    expect(user2.data()?.displayName).toBe("Sam");
  });

  it("sanitizes a blank display name to null instead of storing whitespace", async () => {
    await provisionUserProfileHandler("user-1", "alex@example.com", "   ");
    const userSnap = await firestore.collection("users").doc("user-1").get();
    expect(userSnap.data()?.displayName).toBeNull();
  });

  it("truncates an oversized display name rather than storing it in full", async () => {
    const oversized = "x".repeat(200);
    await provisionUserProfileHandler("user-1", "alex@example.com", oversized);
    const userSnap = await firestore.collection("users").doc("user-1").get();
    expect((userSnap.data()?.displayName as string).length).toBe(60);
  });

  it("ignores a non-string displayName payload instead of throwing", async () => {
    const result = await provisionUserProfileHandler("user-1", "alex@example.com", { malicious: true });
    expect(result.provisioned).toBe(true);
    const userSnap = await firestore.collection("users").doc("user-1").get();
    expect(userSnap.data()?.displayName).toBeNull();
  });

  it("stores a null email when the Auth token has none", async () => {
    await provisionUserProfileHandler("user-1", null, "Alex");
    const userSnap = await firestore.collection("users").doc("user-1").get();
    expect(userSnap.data()?.email).toBeNull();
  });
});
