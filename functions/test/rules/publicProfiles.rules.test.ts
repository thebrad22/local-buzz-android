import { assertFails, assertSucceeds, type RulesTestEnvironment } from "@firebase/rules-unit-testing";
import { createRulesTestEnv } from "./testEnvSetup";

let testEnv: RulesTestEnvironment;

beforeAll(async () => {
  testEnv = await createRulesTestEnv("demo-localbuzz-public-profiles");
});

afterAll(async () => {
  await testEnv.cleanup();
});

afterEach(async () => {
  await testEnv.clearFirestore();
});

const validCreate = {
  schemaVersion: 1,
  displayName: "Alex",
  photoUrl: null,
  bio: null,
  approximateAreaLabel: null,
  supporterBadge: false,
  createdAt: new Date(),
  updatedAt: new Date(),
};

describe("publicProfiles/{uid}", () => {
  it("an authenticated user reads any public profile", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("publicProfiles").doc("user-1").set(validCreate);
    });

    const db = testEnv.authenticatedContext("user-2").firestore();
    await assertSucceeds(db.collection("publicProfiles").doc("user-1").get());
  });

  // Chunk 4: creation moved to the trusted `provisionUserProfile` callable
  // (Admin SDK) — clients can no longer create this document themselves,
  // even with an otherwise-valid, supporterBadge-false payload.
  it("owner cannot create their own public profile", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(db.collection("publicProfiles").doc("user-1").set(validCreate));
  });

  it("owner cannot create their public profile with supporterBadge true", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(db.collection("publicProfiles").doc("user-1").set({ ...validCreate, supporterBadge: true }));
  });

  it("owner updates safe fields", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("publicProfiles").doc("user-1").set(validCreate);
    });

    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertSucceeds(db.collection("publicProfiles").doc("user-1").update({ bio: "Hi there" }));
  });

  it("owner cannot grant themselves the supporter badge via update", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("publicProfiles").doc("user-1").set(validCreate);
    });

    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(db.collection("publicProfiles").doc("user-1").update({ supporterBadge: true }));
  });

  it("another user cannot edit someone else's public profile", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("publicProfiles").doc("user-1").set(validCreate);
    });

    const db = testEnv.authenticatedContext("user-2").firestore();
    await assertFails(db.collection("publicProfiles").doc("user-1").update({ bio: "hijacked" }));
  });
});
