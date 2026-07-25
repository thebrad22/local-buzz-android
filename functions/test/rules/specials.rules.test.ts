import { assertFails, assertSucceeds, type RulesTestEnvironment } from "@firebase/rules-unit-testing";
import { createRulesTestEnv } from "./testEnvSetup";

let testEnv: RulesTestEnvironment;

beforeAll(async () => {
  testEnv = await createRulesTestEnv("demo-localbuzz-specials");
});

afterAll(async () => {
  await testEnv.cleanup();
});

afterEach(async () => {
  await testEnv.clearFirestore();
});

async function seedBusiness(id: string, ownerUid: string) {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("businesses").doc(id).set({ ownerUid, managerUids: [], status: "active" });
  });
}

function validSpecialCreate(ownerUid: string, businessId: string) {
  const now = new Date();
  const tomorrow = new Date(now.getTime() + 24 * 60 * 60 * 1000);
  return {
    schemaVersion: 1,
    ownerUid,
    businessId,
    title: "Happy Hour",
    normalizedTitle: "happy hour",
    startsAt: now,
    expiresAt: tomorrow,
    inStore: true,
    online: false,
    status: "draft",
    sponsored: false,
    popularityScore: 0,
    createdAt: now,
    updatedAt: now,
  };
}

describe("specials/{specialId}", () => {
  it("owned-business special create succeeds", async () => {
    await seedBusiness("biz-1", "owner-1");
    const db = testEnv.authenticatedContext("owner-1").firestore();
    await assertSucceeds(db.collection("specials").doc("spc-1").set(validSpecialCreate("owner-1", "biz-1")));
  });

  it("an unrelated user's create fails", async () => {
    await seedBusiness("biz-1", "owner-1");
    const db = testEnv.authenticatedContext("someone-else").firestore();
    await assertFails(db.collection("specials").doc("spc-1").set(validSpecialCreate("someone-else", "biz-1")));
  });

  it("invalid expiration (before start) fails", async () => {
    await seedBusiness("biz-1", "owner-1");
    const invalid = validSpecialCreate("owner-1", "biz-1");
    invalid.expiresAt = new Date(invalid.startsAt.getTime() - 1000);
    const db = testEnv.authenticatedContext("owner-1").firestore();
    await assertFails(db.collection("specials").doc("spc-1").set(invalid));
  });

  it("invalid (negative) price fails", async () => {
    await seedBusiness("biz-1", "owner-1");
    const db = testEnv.authenticatedContext("owner-1").firestore();
    await assertFails(
      db.collection("specials").doc("spc-1").set({ ...validSpecialCreate("owner-1", "biz-1"), originalPrice: -5 }),
    );
  });

  it("a draft special is not publicly readable", async () => {
    await seedBusiness("biz-1", "owner-1");
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("specials").doc("spc-1").set(validSpecialCreate("owner-1", "biz-1"));
    });

    const db = testEnv.unauthenticatedContext().firestore();
    await assertFails(db.collection("specials").doc("spc-1").get());
  });

  it("a published special is readable", async () => {
    await seedBusiness("biz-1", "owner-1");
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("specials").doc("spc-1").set({
        ...validSpecialCreate("owner-1", "biz-1"),
        status: "published",
      });
    });

    const db = testEnv.unauthenticatedContext().firestore();
    await assertSucceeds(db.collection("specials").doc("spc-1").get());
  });

  it("a removed special is not publicly readable", async () => {
    await seedBusiness("biz-1", "owner-1");
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("specials").doc("spc-1").set({
        ...validSpecialCreate("owner-1", "biz-1"),
        status: "removed",
      });
    });

    const db = testEnv.unauthenticatedContext().firestore();
    await assertFails(db.collection("specials").doc("spc-1").get());
  });

  it("an expired special remains publicly readable (Chunk 6 — saved expired specials must stay reachable)", async () => {
    await seedBusiness("biz-1", "owner-1");
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("specials").doc("spc-1").set({
        ...validSpecialCreate("owner-1", "biz-1"),
        status: "expired",
      });
    });

    const db = testEnv.unauthenticatedContext().firestore();
    await assertSucceeds(db.collection("specials").doc("spc-1").get());
  });

  it("an unpublished special is still not publicly readable (only published/expired are)", async () => {
    await seedBusiness("biz-1", "owner-1");
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("specials").doc("spc-1").set({
        ...validSpecialCreate("owner-1", "biz-1"),
        status: "unpublished",
      });
    });

    const db = testEnv.unauthenticatedContext().firestore();
    await assertFails(db.collection("specials").doc("spc-1").get());
  });

  it("rejects creating a special with sponsored=true", async () => {
    await seedBusiness("biz-1", "owner-1");
    const db = testEnv.authenticatedContext("owner-1").firestore();
    await assertFails(
      db.collection("specials").doc("spc-1").set({ ...validSpecialCreate("owner-1", "biz-1"), sponsored: true }),
    );
  });
});
