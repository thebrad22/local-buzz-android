import { assertFails, assertSucceeds, type RulesTestEnvironment } from "@firebase/rules-unit-testing";
import { createRulesTestEnv } from "./testEnvSetup";

let testEnv: RulesTestEnvironment;

beforeAll(async () => {
  testEnv = await createRulesTestEnv("demo-localbuzz-misc-collections");
});

afterAll(async () => {
  await testEnv.cleanup();
});

afterEach(async () => {
  await testEnv.clearFirestore();
});

describe("blocks/{uid}/blockedUsers/{blockedUid}", () => {
  it("owner creates a block record", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertSucceeds(
      db.collection("blocks").doc("user-1").collection("blockedUsers").doc("user-2").set({ createdAt: new Date() }),
    );
  });

  it("a user cannot create a block record under another owner", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(
      db.collection("blocks").doc("user-2").collection("blockedUsers").doc("user-3").set({ createdAt: new Date() }),
    );
  });

  it("block relationships are not publicly readable", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("blocks").doc("user-1").collection("blockedUsers").doc("user-2")
        .set({ createdAt: new Date() });
    });

    const db = testEnv.authenticatedContext("user-3").firestore();
    await assertFails(db.collection("blocks").doc("user-1").collection("blockedUsers").doc("user-2").get());
  });
});

describe("notifications/{uid}/items/{notificationId}", () => {
  it("owner may read their own notification", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("notifications").doc("user-1").collection("items").doc("notif-1")
        .set({ type: "saved_event_reminder", title: "Starting soon" });
    });

    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertSucceeds(db.collection("notifications").doc("user-1").collection("items").doc("notif-1").get());
  });

  it("owner may mark their own notification read", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("notifications").doc("user-1").collection("items").doc("notif-1")
        .set({ type: "saved_event_reminder", title: "Starting soon" });
    });

    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertSucceeds(
      db.collection("notifications").doc("user-1").collection("items").doc("notif-1").update({ readAt: new Date() }),
    );
  });

  it("a client cannot create an arbitrary notification for themselves", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(
      db.collection("notifications").doc("user-1").collection("items").doc("notif-1")
        .set({ type: "fake", title: "Free money" }),
    );
  });
});

describe("fcmTokens/{uid}/tokens/{tokenId}", () => {
  it("owner registers their own FCM token", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertSucceeds(
      db.collection("fcmTokens").doc("user-1").collection("tokens").doc("tok-1").set({ token: "abc123" }),
    );
  });

  it("tokens are never publicly readable", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("fcmTokens").doc("user-1").collection("tokens").doc("tok-1")
        .set({ token: "abc123" });
    });

    const db = testEnv.authenticatedContext("user-2").firestore();
    await assertFails(db.collection("fcmTokens").doc("user-1").collection("tokens").doc("tok-1").get());
  });
});

describe("appConfig/{documentId}", () => {
  it("a document explicitly marked public is readable by anyone", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("appConfig").doc("categories").set({ isPublic: true, categories: ["food"] });
    });

    const db = testEnv.unauthenticatedContext().firestore();
    await assertSucceeds(db.collection("appConfig").doc("categories").get());
  });

  it("a document not marked public is denied", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("appConfig").doc("internal").set({ secretFlag: true });
    });

    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(db.collection("appConfig").doc("internal").get());
  });

  it("clients cannot write appConfig documents", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(db.collection("appConfig").doc("categories").set({ isPublic: true }));
  });
});
