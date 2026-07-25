import { assertFails, assertSucceeds, type RulesTestEnvironment } from "@firebase/rules-unit-testing";
import { createRulesTestEnv } from "./testEnvSetup";

let testEnv: RulesTestEnvironment;

beforeAll(async () => {
  testEnv = await createRulesTestEnv("demo-localbuzz-users");
});

afterAll(async () => {
  await testEnv.cleanup();
});

afterEach(async () => {
  await testEnv.clearFirestore();
});

const validAccountCreate = {
  schemaVersion: 1,
  email: "alex@example.com",
  displayName: "Alex",
  photoUrl: null,
  roles: ["user"],
  onboardingComplete: false,
  accountStatus: "active",
  isBusinessOwner: false,
  createdAt: new Date(),
  updatedAt: new Date(),
  lastActiveAt: new Date(),
};

describe("users/{uid}", () => {
  // Self-service create — see SECURITY.md §1.1 for why this project creates
  // the account document client-side (Spark plan, no Cloud Functions)
  // instead of through a trusted callable.
  it("user creates their own account document with a valid payload", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertSucceeds(db.collection("users").doc("user-1").set(validAccountCreate));
  });

  it("user cannot create an account document for another uid", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(db.collection("users").doc("user-2").set(validAccountCreate));
  });

  it("user cannot grant themselves the admin role on create", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(
      db.collection("users").doc("user-1").set({ ...validAccountCreate, roles: ["user", "admin"] }),
    );
  });

  it("user cannot set accountStatus other than active on create", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(
      db.collection("users").doc("user-1").set({ ...validAccountCreate, accountStatus: "suspended" }),
    );
  });

  it("user cannot set onboardingComplete true on create", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(
      db.collection("users").doc("user-1").set({ ...validAccountCreate, onboardingComplete: true }),
    );
  });

  it("user cannot set isBusinessOwner true on create", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(
      db.collection("users").doc("user-1").set({ ...validAccountCreate, isBusinessOwner: true }),
    );
  });

  it("user creates their own account document with a null displayName", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertSucceeds(
      db.collection("users").doc("user-1").set({ ...validAccountCreate, displayName: null }),
    );
  });

  it("user cannot alter accountStatus via update", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("users").doc("user-1").set(validAccountCreate);
    });

    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(db.collection("users").doc("user-1").update({ accountStatus: "suspended" }));
  });

  it("user cannot grant themselves a role via update", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("users").doc("user-1").set(validAccountCreate);
    });

    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(db.collection("users").doc("user-1").update({ roles: ["user", "admin"] }));
  });

  it("user updates permitted self-service fields", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("users").doc("user-1").set(validAccountCreate);
    });

    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertSucceeds(db.collection("users").doc("user-1").update({ displayName: "Alexandra" }));
  });

  it("another user cannot read a user's account document", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("users").doc("user-1").set(validAccountCreate);
    });

    const db = testEnv.authenticatedContext("user-2").firestore();
    await assertFails(db.collection("users").doc("user-1").get());
  });
});

const validPrivateProfileCreate = {
  schemaVersion: 1,
  searchRadiusMiles: 25,
  interests: [],
  notificationPreferences: {
    savedEventReminders: true,
    eventChanges: true,
    expiringSpecials: true,
    weekendRecommendations: true,
    buzzReplies: true,
    businessVerification: true,
    businessPostExpiration: true,
    tripReminders: true,
    marketing: false,
  },
  recentLocationLabels: [],
  createdAt: new Date(),
  updatedAt: new Date(),
};

describe("users/{uid}/private/profile", () => {
  it("user reads their own private profile", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("users").doc("user-1").collection("private").doc("profile")
        .set(validPrivateProfileCreate);
    });

    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertSucceeds(db.collection("users").doc("user-1").collection("private").doc("profile").get());
  });

  it("another user cannot read someone else's private profile", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("users").doc("user-1").collection("private").doc("profile")
        .set(validPrivateProfileCreate);
    });

    const db = testEnv.authenticatedContext("user-2").firestore();
    await assertFails(db.collection("users").doc("user-1").collection("private").doc("profile").get());
  });

  it("user updates permitted private profile fields within valid bounds", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("users").doc("user-1").collection("private").doc("profile")
        .set(validPrivateProfileCreate);
    });

    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertSucceeds(
      db.collection("users").doc("user-1").collection("private").doc("profile").update({
        ...validPrivateProfileCreate,
        searchRadiusMiles: 10,
        interests: ["food", "music"],
      }),
    );
  });

  it("rejects a search radius outside the valid bounds", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("users").doc("user-1").collection("private").doc("profile")
        .set(validPrivateProfileCreate);
    });

    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(
      db.collection("users").doc("user-1").collection("private").doc("profile").update({
        ...validPrivateProfileCreate,
        searchRadiusMiles: 500,
      }),
    );
  });
});
