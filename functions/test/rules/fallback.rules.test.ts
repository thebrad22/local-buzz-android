/**
 * Verifies the deny-by-default fallback (`match /{document=**}`) still
 * denies everything for any collection path not explicitly matched by one
 * of the named collection rules — see the other `*.rules.test.ts` files for
 * collection-specific coverage (users, businesses, events, etc.).
 */
import * as fs from "fs";
import * as path from "path";
import {
  initializeTestEnvironment,
  assertFails,
  type RulesTestEnvironment,
} from "@firebase/rules-unit-testing";

let testEnv: RulesTestEnvironment;

beforeAll(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: "demo-localbuzz",
    firestore: {
      rules: fs.readFileSync(path.resolve(__dirname, "../../../firestore.rules"), "utf8"),
      host: "localhost",
      port: 8080,
    },
  });
});

afterAll(async () => {
  await testEnv.cleanup();
});

afterEach(async () => {
  await testEnv.clearFirestore();
});

describe("firestore.rules — deny by default", () => {
  it("denies unauthenticated read of any document", async () => {
    const db = testEnv.unauthenticatedContext().firestore();
    await assertFails(db.collection("anything").doc("doc1").get());
  });

  it("denies unauthenticated write of any document", async () => {
    const db = testEnv.unauthenticatedContext().firestore();
    await assertFails(db.collection("anything").doc("doc1").set({ foo: "bar" }));
  });

  it("denies authenticated read even without an explicit collection rule", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(db.collection("anything").doc("doc1").get());
  });

  it("denies authenticated write even without an explicit collection rule", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(db.collection("anything").doc("doc1").set({ foo: "bar" }));
  });
});
