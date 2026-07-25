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

  // Self-service create — see SECURITY.md §1.1 for why this project creates
  // the public profile client-side (Spark plan, no Cloud Functions) instead
  // of through a trusted callable.
  it("owner creates their own public profile with a valid payload", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertSucceeds(db.collection("publicProfiles").doc("user-1").set(validCreate));
  });

  it("owner cannot create their public profile with supporterBadge true", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(db.collection("publicProfiles").doc("user-1").set({ ...validCreate, supporterBadge: true }));
  });

  it("owner cannot create their public profile with a non-null bio", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(db.collection("publicProfiles").doc("user-1").set({ ...validCreate, bio: "Hi there" }));
  });

  it("another user cannot create a public profile for someone else", async () => {
    const db = testEnv.authenticatedContext("user-2").firestore();
    await assertFails(db.collection("publicProfiles").doc("user-1").set(validCreate));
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
