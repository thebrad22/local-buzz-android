import { assertFails, assertSucceeds, type RulesTestEnvironment } from "@firebase/rules-unit-testing";
import { createRulesTestEnv } from "./testEnvSetup";

let testEnv: RulesTestEnvironment;

beforeAll(async () => {
  testEnv = await createRulesTestEnv("demo-localbuzz-entitlements");
});

afterAll(async () => {
  await testEnv.cleanup();
});

afterEach(async () => {
  await testEnv.clearFirestore();
});

describe("entitlements/{uid}", () => {
  it("user reads their own entitlement", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("entitlements").doc("user-1").set({ activeEntitlements: [] });
    });

    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertSucceeds(db.collection("entitlements").doc("user-1").get());
  });

  it("user cannot write their own entitlement", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(db.collection("entitlements").doc("user-1").set({ activeEntitlements: ["pro"] }));
  });

  it("user cannot read another user's entitlement", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("entitlements").doc("user-1").set({ activeEntitlements: [] });
    });

    const db = testEnv.authenticatedContext("user-2").firestore();
    await assertFails(db.collection("entitlements").doc("user-1").get());
  });
});
