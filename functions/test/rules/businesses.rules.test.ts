import { assertFails, assertSucceeds, type RulesTestEnvironment } from "@firebase/rules-unit-testing";
import { createRulesTestEnv } from "./testEnvSetup";

let testEnv: RulesTestEnvironment;

beforeAll(async () => {
  testEnv = await createRulesTestEnv("demo-localbuzz-businesses");
});

afterAll(async () => {
  await testEnv.cleanup();
});

afterEach(async () => {
  await testEnv.clearFirestore();
});

function validBusinessCreate(ownerUid: string) {
  return {
    schemaVersion: 1,
    ownerUid,
    managerUids: [],
    name: "Corner Cafe",
    normalizedName: "corner cafe",
    slug: "corner-cafe",
    category: "food",
    description: null,
    verificationStatus: "unverified",
    status: "draft",
    profileCompleteness: 0,
    createdAt: new Date(),
    updatedAt: new Date(),
  };
}

async function seedBusiness(id: string, data: Record<string, unknown>) {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("businesses").doc(id).set(data);
  });
}

describe("businesses/{businessId}", () => {
  it("owner creates a business with themselves as ownerUid", async () => {
    const db = testEnv.authenticatedContext("owner-1").firestore();
    await assertSucceeds(db.collection("businesses").doc("biz-1").set(validBusinessCreate("owner-1")));
  });

  it("owner cannot create a business naming another uid as owner", async () => {
    const db = testEnv.authenticatedContext("owner-1").firestore();
    await assertFails(db.collection("businesses").doc("biz-1").set(validBusinessCreate("owner-2")));
  });

  it("owner cannot self-verify on create", async () => {
    const db = testEnv.authenticatedContext("owner-1").firestore();
    await assertFails(
      db.collection("businesses").doc("biz-1").set({ ...validBusinessCreate("owner-1"), verificationStatus: "verified" }),
    );
  });

  it("an unrelated user cannot edit a business", async () => {
    await seedBusiness("biz-1", validBusinessCreate("owner-1"));
    const db = testEnv.authenticatedContext("someone-else").firestore();
    await assertFails(db.collection("businesses").doc("biz-1").update({ name: "Hijacked" }));
  });

  it("a manager can edit allowed business profile fields", async () => {
    await seedBusiness("biz-1", { ...validBusinessCreate("owner-1"), managerUids: ["manager-1"] });
    const db = testEnv.authenticatedContext("manager-1").firestore();
    await assertSucceeds(db.collection("businesses").doc("biz-1").update({ name: "New Name" }));
  });

  it("owner cannot self-verify via update", async () => {
    await seedBusiness("biz-1", validBusinessCreate("owner-1"));
    const db = testEnv.authenticatedContext("owner-1").firestore();
    await assertFails(db.collection("businesses").doc("biz-1").update({ verificationStatus: "verified" }));
  });

  it("owner cannot add themselves as a manager of another business via update", async () => {
    await seedBusiness("biz-1", validBusinessCreate("owner-1"));
    const db = testEnv.authenticatedContext("someone-else").firestore();
    await assertFails(db.collection("businesses").doc("biz-1").update({ managerUids: ["someone-else"] }));
  });

  it("admin can update verification fields", async () => {
    await seedBusiness("biz-1", validBusinessCreate("owner-1"));
    const db = testEnv.authenticatedContext("admin-1", { admin: true }).firestore();
    await assertSucceeds(db.collection("businesses").doc("biz-1").update({ verificationStatus: "verified" }));
  });

  it("a signed-in user reads an active business", async () => {
    await seedBusiness("biz-1", { ...validBusinessCreate("owner-1"), status: "active" });
    const db = testEnv.authenticatedContext("anyone").firestore();
    await assertSucceeds(db.collection("businesses").doc("biz-1").get());
  });

  it("an unrelated user cannot read a draft business", async () => {
    await seedBusiness("biz-1", validBusinessCreate("owner-1"));
    const db = testEnv.authenticatedContext("someone-else").firestore();
    await assertFails(db.collection("businesses").doc("biz-1").get());
  });

  it("an unrelated user cannot read a suspended business", async () => {
    await seedBusiness("biz-1", { ...validBusinessCreate("owner-1"), status: "suspended" });
    const db = testEnv.authenticatedContext("someone-else").firestore();
    await assertFails(db.collection("businesses").doc("biz-1").get());
  });

  it("an unrelated user cannot read an inactive business", async () => {
    await seedBusiness("biz-1", { ...validBusinessCreate("owner-1"), status: "inactive" });
    const db = testEnv.authenticatedContext("someone-else").firestore();
    await assertFails(db.collection("businesses").doc("biz-1").get());
  });

  it("an unauthenticated (public) user can read an active business", async () => {
    await seedBusiness("biz-1", { ...validBusinessCreate("owner-1"), status: "active" });
    const db = testEnv.unauthenticatedContext().firestore();
    await assertSucceeds(db.collection("businesses").doc("biz-1").get());
  });

  it("an unauthenticated (public) user can read an unclaimed business", async () => {
    await seedBusiness("biz-1", { ...validBusinessCreate(""), status: "unclaimed", sourceType: "external_discovered" });
    const db = testEnv.unauthenticatedContext().firestore();
    await assertSucceeds(db.collection("businesses").doc("biz-1").get());
  });

  it("a client cannot directly create a business with status unclaimed", async () => {
    const db = testEnv.authenticatedContext("owner-1").firestore();
    await assertFails(
      db.collection("businesses").doc("biz-1").set({ ...validBusinessCreate(""), status: "unclaimed", sourceType: "external_discovered" }),
    );
  });

  it("a signed-in user can claim an unclaimed business", async () => {
    await seedBusiness("biz-1", { ...validBusinessCreate(""), status: "unclaimed", sourceType: "external_discovered" });
    const db = testEnv.authenticatedContext("claimer-1").firestore();
    await assertSucceeds(
      db.collection("businesses").doc("biz-1").update({ ownerUid: "claimer-1", status: "draft", updatedAt: new Date() }),
    );
  });

  it("claiming cannot also change unrelated fields in the same update", async () => {
    await seedBusiness("biz-1", { ...validBusinessCreate(""), status: "unclaimed", sourceType: "external_discovered" });
    const db = testEnv.authenticatedContext("claimer-1").firestore();
    await assertFails(
      db.collection("businesses").doc("biz-1").update({ ownerUid: "claimer-1", status: "draft", name: "Hijacked", updatedAt: new Date() }),
    );
  });

  it("a signed-in user cannot claim an already-claimed business", async () => {
    await seedBusiness("biz-1", { ...validBusinessCreate("owner-1"), status: "draft", sourceType: "external_discovered" });
    const db = testEnv.authenticatedContext("claimer-1").firestore();
    await assertFails(
      db.collection("businesses").doc("biz-1").update({ ownerUid: "claimer-1", status: "draft", updatedAt: new Date() }),
    );
  });

  it("claiming cannot set ownerUid to someone other than the caller", async () => {
    await seedBusiness("biz-1", { ...validBusinessCreate(""), status: "unclaimed", sourceType: "external_discovered" });
    const db = testEnv.authenticatedContext("claimer-1").firestore();
    await assertFails(
      db.collection("businesses").doc("biz-1").update({ ownerUid: "someone-else", status: "draft", updatedAt: new Date() }),
    );
  });
});

describe("businessVerificationRequests/{requestId}", () => {
  it("business owner can create a verification request for their own business", async () => {
    await seedBusiness("biz-1", validBusinessCreate("owner-1"));
    const db = testEnv.authenticatedContext("owner-1").firestore();
    await assertSucceeds(
      db.collection("businessVerificationRequests").doc("req-1").set({
        schemaVersion: 1,
        businessId: "biz-1",
        requesterUid: "owner-1",
        method: "manual",
        status: "pending",
        createdAt: new Date(),
        updatedAt: new Date(),
      }),
    );
  });

  it("an unrelated user cannot create a verification request for a business they don't control", async () => {
    await seedBusiness("biz-1", validBusinessCreate("owner-1"));
    const db = testEnv.authenticatedContext("someone-else").firestore();
    await assertFails(
      db.collection("businessVerificationRequests").doc("req-1").set({
        schemaVersion: 1,
        businessId: "biz-1",
        requesterUid: "someone-else",
        method: "manual",
        status: "pending",
        createdAt: new Date(),
        updatedAt: new Date(),
      }),
    );
  });

  it("requester can read their own request", async () => {
    await seedBusiness("biz-1", validBusinessCreate("owner-1"));
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("businessVerificationRequests").doc("req-1").set({
        businessId: "biz-1",
        requesterUid: "owner-1",
        method: "manual",
        status: "pending",
      });
    });

    const db = testEnv.authenticatedContext("owner-1").firestore();
    await assertSucceeds(db.collection("businessVerificationRequests").doc("req-1").get());
  });

  it("requester cannot approve their own request", async () => {
    await seedBusiness("biz-1", validBusinessCreate("owner-1"));
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("businessVerificationRequests").doc("req-1").set({
        businessId: "biz-1",
        requesterUid: "owner-1",
        method: "manual",
        status: "pending",
      });
    });

    const db = testEnv.authenticatedContext("owner-1").firestore();
    await assertFails(db.collection("businessVerificationRequests").doc("req-1").update({ status: "approved" }));
  });
});
