import { assertFails, assertSucceeds, type RulesTestEnvironment } from "@firebase/rules-unit-testing";
import { createRulesTestEnv } from "./testEnvSetup";

let testEnv: RulesTestEnvironment;

beforeAll(async () => {
  testEnv = await createRulesTestEnv("demo-localbuzz-events");
});

afterAll(async () => {
  await testEnv.cleanup();
});

afterEach(async () => {
  await testEnv.clearFirestore();
});

async function seedBusiness(id: string, ownerUid: string) {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("businesses").doc(id).set({
      ownerUid,
      managerUids: [],
      status: "active",
    });
  });
}

function validEventCreate(ownerUid: string, businessId: string | null) {
  return {
    schemaVersion: 1,
    ownerUid,
    businessId,
    title: "Food Truck Friday",
    normalizedTitle: "food truck friday",
    category: "food",
    startAt: new Date(),
    sourceType: "business",
    verificationStatus: "unverified",
    status: "draft",
    sponsored: false,
    popularityScore: 0,
    createdAt: new Date(),
    updatedAt: new Date(),
  };
}

describe("events/{eventId}", () => {
  it("owner creates a draft event for their owned business", async () => {
    await seedBusiness("biz-1", "owner-1");
    const db = testEnv.authenticatedContext("owner-1").firestore();
    await assertSucceeds(db.collection("events").doc("evt-1").set(validEventCreate("owner-1", "biz-1")));
  });

  it("an unrelated user cannot create an event for a business they don't control", async () => {
    await seedBusiness("biz-1", "owner-1");
    const db = testEnv.authenticatedContext("someone-else").firestore();
    await assertFails(db.collection("events").doc("evt-1").set(validEventCreate("someone-else", "biz-1")));
  });

  it("owner updates permitted event fields", async () => {
    await seedBusiness("biz-1", "owner-1");
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("events").doc("evt-1").set(validEventCreate("owner-1", "biz-1"));
    });

    const db = testEnv.authenticatedContext("owner-1").firestore();
    await assertSucceeds(db.collection("events").doc("evt-1").update({ title: "Updated Title" }));
  });

  it("owner cannot alter source confidence", async () => {
    await seedBusiness("biz-1", "owner-1");
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("events").doc("evt-1").set(validEventCreate("owner-1", "biz-1"));
    });

    const db = testEnv.authenticatedContext("owner-1").firestore();
    await assertFails(db.collection("events").doc("evt-1").update({ sourceConfidence: 0.99 }));
  });

  it("owner cannot mark an external event as verified", async () => {
    await seedBusiness("biz-1", "owner-1");
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("events").doc("evt-1").set({
        ...validEventCreate("owner-1", "biz-1"),
        sourceType: "external",
      });
    });

    const db = testEnv.authenticatedContext("owner-1").firestore();
    await assertFails(db.collection("events").doc("evt-1").update({ verificationStatus: "admin_verified" }));
  });

  it("a public (unauthenticated) user reads a published event", async () => {
    await seedBusiness("biz-1", "owner-1");
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("events").doc("evt-1").set({
        ...validEventCreate("owner-1", "biz-1"),
        status: "published",
      });
    });

    const db = testEnv.unauthenticatedContext().firestore();
    await assertSucceeds(db.collection("events").doc("evt-1").get());
  });

  it("a draft event is not readable by an unrelated user", async () => {
    await seedBusiness("biz-1", "owner-1");
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("events").doc("evt-1").set(validEventCreate("owner-1", "biz-1"));
    });

    const db = testEnv.authenticatedContext("someone-else").firestore();
    await assertFails(db.collection("events").doc("evt-1").get());
  });

  it("rejects creating an event with sponsored=true", async () => {
    await seedBusiness("biz-1", "owner-1");
    const db = testEnv.authenticatedContext("owner-1").firestore();
    await assertFails(
      db.collection("events").doc("evt-1").set({ ...validEventCreate("owner-1", "biz-1"), sponsored: true }),
    );
  });

  it("a removed event is not publicly readable", async () => {
    await seedBusiness("biz-1", "owner-1");
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("events").doc("evt-1").set({
        ...validEventCreate("owner-1", "biz-1"),
        status: "removed",
      });
    });

    const db = testEnv.unauthenticatedContext().firestore();
    await assertFails(db.collection("events").doc("evt-1").get());
  });

  it("a cancelled event remains publicly readable (Chunk 6 — saved cancelled events must stay reachable)", async () => {
    await seedBusiness("biz-1", "owner-1");
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("events").doc("evt-1").set({
        ...validEventCreate("owner-1", "biz-1"),
        status: "cancelled",
      });
    });

    const db = testEnv.unauthenticatedContext().firestore();
    await assertSucceeds(db.collection("events").doc("evt-1").get());
  });

  it("an expired event remains publicly readable (Chunk 6 — same reasoning as cancelled)", async () => {
    await seedBusiness("biz-1", "owner-1");
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("events").doc("evt-1").set({
        ...validEventCreate("owner-1", "biz-1"),
        status: "expired",
      });
    });

    const db = testEnv.unauthenticatedContext().firestore();
    await assertSucceeds(db.collection("events").doc("evt-1").get());
  });

  it("an unpublished event is still not publicly readable (only published/cancelled/expired are)", async () => {
    await seedBusiness("biz-1", "owner-1");
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("events").doc("evt-1").set({
        ...validEventCreate("owner-1", "biz-1"),
        status: "unpublished",
      });
    });

    const db = testEnv.unauthenticatedContext().firestore();
    await assertFails(db.collection("events").doc("evt-1").get());
  });

  it("the owning business's controller can still read a removed event", async () => {
    await seedBusiness("biz-1", "owner-1");
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("events").doc("evt-1").set({
        ...validEventCreate("owner-1", "biz-1"),
        status: "removed",
      });
    });

    const db = testEnv.authenticatedContext("owner-1").firestore();
    await assertSucceeds(db.collection("events").doc("evt-1").get());
  });
});
