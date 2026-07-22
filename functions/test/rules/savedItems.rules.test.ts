import { assertFails, assertSucceeds, type RulesTestEnvironment } from "@firebase/rules-unit-testing";
import { createRulesTestEnv } from "./testEnvSetup";

let testEnv: RulesTestEnvironment;

beforeAll(async () => {
  testEnv = await createRulesTestEnv("demo-localbuzz-saved-items");
});

afterAll(async () => {
  await testEnv.cleanup();
});

afterEach(async () => {
  await testEnv.clearFirestore();
});

function validSavedItem() {
  return { schemaVersion: 1, entityType: "event", entityId: "evt-1", createdAt: new Date() };
}

describe("users/{uid}/savedItems/{savedItemId}", () => {
  it("owner creates a save", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertSucceeds(
      db.collection("users").doc("user-1").collection("savedItems").doc("event_evt-1").set(validSavedItem()),
    );
  });

  it("re-saving the same deterministic ID succeeds (idempotent)", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    const ref = db.collection("users").doc("user-1").collection("savedItems").doc("event_evt-1");
    await assertSucceeds(ref.set(validSavedItem()));
    await assertSucceeds(ref.set(validSavedItem()));
  });

  it("rejects an entity type outside the allowlist", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(
      db.collection("users").doc("user-1").collection("savedItems").doc("weird_1").set({
        ...validSavedItem(),
        entityType: "weird",
      }),
    );
  });

  it("another user cannot read someone else's saved items", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("users").doc("user-1").collection("savedItems").doc("event_evt-1")
        .set(validSavedItem());
    });

    const db = testEnv.authenticatedContext("user-2").firestore();
    await assertFails(db.collection("users").doc("user-1").collection("savedItems").doc("event_evt-1").get());
  });

  it("another user cannot create a saved item under someone else's uid", async () => {
    const db = testEnv.authenticatedContext("user-2").firestore();
    await assertFails(
      db.collection("users").doc("user-1").collection("savedItems").doc("event_evt-1").set(validSavedItem()),
    );
  });
});
