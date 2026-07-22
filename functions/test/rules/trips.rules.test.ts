import { assertFails, assertSucceeds, type RulesTestEnvironment } from "@firebase/rules-unit-testing";
import { createRulesTestEnv } from "./testEnvSetup";

let testEnv: RulesTestEnvironment;

beforeAll(async () => {
  testEnv = await createRulesTestEnv("demo-localbuzz-trips");
});

afterAll(async () => {
  await testEnv.cleanup();
});

afterEach(async () => {
  await testEnv.clearFirestore();
});

function validTripCreate(ownerUid: string) {
  return {
    schemaVersion: 1,
    ownerUid,
    name: "Denver Weekend",
    startDate: "2026-08-01",
    endDate: "2026-08-05",
    interests: [],
    pace: "balanced",
    transportMode: "mixed",
    status: "active",
    createdAt: new Date(),
    updatedAt: new Date(),
  };
}

async function seedTrip(id: string, ownerUid: string) {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("trips").doc(id).set(validTripCreate(ownerUid));
  });
}

describe("trips/{tripId}", () => {
  it("owner creates a trip", async () => {
    const db = testEnv.authenticatedContext("owner-1").firestore();
    await assertSucceeds(db.collection("trips").doc("trip-1").set(validTripCreate("owner-1")));
  });

  it("a user cannot create a trip naming another uid as owner", async () => {
    const db = testEnv.authenticatedContext("owner-1").firestore();
    await assertFails(db.collection("trips").doc("trip-1").set(validTripCreate("owner-2")));
  });

  it("rejects an end date before the start date", async () => {
    const db = testEnv.authenticatedContext("owner-1").firestore();
    await assertFails(
      db.collection("trips").doc("trip-1").set({ ...validTripCreate("owner-1"), startDate: "2026-08-05", endDate: "2026-08-01" }),
    );
  });

  it("another user cannot read someone else's trip", async () => {
    await seedTrip("trip-1", "owner-1");
    const db = testEnv.authenticatedContext("owner-2").firestore();
    await assertFails(db.collection("trips").doc("trip-1").get());
  });
});

describe("trips/{tripId}/items/{itemId}", () => {
  function validItemCreate() {
    return {
      schemaVersion: 1,
      type: "custom",
      title: "Dinner",
      verificationStatus: "unverified",
      sortOrder: 0,
      isFixed: false,
      createdAt: new Date(),
      updatedAt: new Date(),
    };
  }

  it("trip owner creates a trip item", async () => {
    await seedTrip("trip-1", "owner-1");
    const db = testEnv.authenticatedContext("owner-1").firestore();
    await assertSucceeds(
      db.collection("trips").doc("trip-1").collection("items").doc("item-1").set(validItemCreate()),
    );
  });

  it("another user cannot create an item in someone else's trip", async () => {
    await seedTrip("trip-1", "owner-1");
    const db = testEnv.authenticatedContext("owner-2").firestore();
    await assertFails(
      db.collection("trips").doc("trip-1").collection("items").doc("item-1").set(validItemCreate()),
    );
  });

  it("rejects a sortOrder outside the allowed range", async () => {
    await seedTrip("trip-1", "owner-1");
    const db = testEnv.authenticatedContext("owner-1").firestore();
    await assertFails(
      db.collection("trips").doc("trip-1").collection("items").doc("item-1").set({ ...validItemCreate(), sortOrder: -1 }),
    );
  });
});
