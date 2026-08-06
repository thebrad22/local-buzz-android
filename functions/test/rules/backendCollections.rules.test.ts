import { assertFails, assertSucceeds, type RulesTestEnvironment } from "@firebase/rules-unit-testing";
import { createRulesTestEnv } from "./testEnvSetup";

let testEnv: RulesTestEnvironment;

beforeAll(async () => {
  testEnv = await createRulesTestEnv("demo-localbuzz-backend-collections");
});

afterAll(async () => {
  await testEnv.cleanup();
});

afterEach(async () => {
  await testEnv.clearFirestore();
});

describe("aiUsage/{uid}/days/{yyyyMMdd}", () => {
  it("ordinary users cannot write their own AI usage counters", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(
      db.collection("aiUsage").doc("user-1").collection("days").doc("2026-07-20").set({ searchCount: 999 }),
    );
  });

  it("owner can read their own AI usage counters", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("aiUsage").doc("user-1").collection("days").doc("2026-07-20")
        .set({ searchCount: 1 });
    });

    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertSucceeds(db.collection("aiUsage").doc("user-1").collection("days").doc("2026-07-20").get());
  });

  it("ordinary users cannot write their own businessSearchCount either", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(
      db.collection("aiUsage").doc("user-1").collection("days").doc("2026-07-20").set({ businessSearchCount: 999 }),
    );
  });

  it("owner can read businessSearchCount alongside the other counters", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("aiUsage").doc("user-1").collection("days").doc("2026-07-20")
        .set({ searchCount: 1, businessSearchCount: 2 });
    });

    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertSucceeds(db.collection("aiUsage").doc("user-1").collection("days").doc("2026-07-20").get());
  });
});

describe("moderationQueue/{itemId}", () => {
  it("ordinary users cannot read the moderation queue", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("moderationQueue").doc("item-1").set({ entityType: "buzz_message" });
    });

    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(db.collection("moderationQueue").doc("item-1").get());
  });

  it("a moderator can read the moderation queue", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("moderationQueue").doc("item-1").set({ entityType: "buzz_message" });
    });

    const db = testEnv.authenticatedContext("mod-1", { moderator: true }).firestore();
    await assertSucceeds(db.collection("moderationQueue").doc("item-1").get());
  });
});

describe("analyticsDaily/{documentId}", () => {
  it("ordinary users cannot write analytics aggregates", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(db.collection("analyticsDaily").doc("2026-07-20").set({ views: 100 }));
  });

  it("ordinary users cannot read analytics aggregates", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("analyticsDaily").doc("2026-07-20").set({ views: 100 });
    });

    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(db.collection("analyticsDaily").doc("2026-07-20").get());
  });
});

describe("adminAuditLogs/{logId}", () => {
  it("ordinary users cannot write audit logs", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(db.collection("adminAuditLogs").doc("log-1").set({ action: "fake" }));
  });

  it("ordinary users cannot read audit logs", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("adminAuditLogs").doc("log-1").set({ action: "real" });
    });

    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(db.collection("adminAuditLogs").doc("log-1").get());
  });
});

describe("feedback/{feedbackId}", () => {
  it("feedback creation succeeds with restricted fields", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertSucceeds(
      db.collection("feedback").doc("fb-1").set({ uid: "user-1", message: "Love the app!" }),
    );
  });

  it("a user cannot submit feedback as another uid", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(db.collection("feedback").doc("fb-1").set({ uid: "user-2", message: "spoofed" }));
  });
});

describe("dataExportRequests/{requestId}", () => {
  it("owner can create their own export request", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertSucceeds(
      db.collection("dataExportRequests").doc("req-1").set({ uid: "user-1", status: "pending" }),
    );
  });

  it("processing fields remain server-only — owner cannot mark it complete", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("dataExportRequests").doc("req-1").set({ uid: "user-1", status: "pending" });
    });

    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(db.collection("dataExportRequests").doc("req-1").update({ status: "complete" }));
  });
});

describe("accountDeletionRequests/{requestId}", () => {
  it("owner can create their own deletion request", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertSucceeds(
      db.collection("accountDeletionRequests").doc("req-1").set({ uid: "user-1", status: "pending" }),
    );
  });

  it("processing fields remain server-only — owner cannot mark it complete", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("accountDeletionRequests").doc("req-1").set({ uid: "user-1", status: "pending" });
    });

    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(db.collection("accountDeletionRequests").doc("req-1").update({ status: "complete" }));
  });
});

describe("externalSearchCache/{cacheId}", () => {
  it("ordinary users cannot read or write the external search cache", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(db.collection("externalSearchCache").doc("cache-1").set({ queryHash: "abc" }));
    await assertFails(db.collection("externalSearchCache").doc("cache-1").get());
  });
});

describe("externalBusinessSearchCache/{cacheId}", () => {
  it("ordinary users cannot read or write the external business search cache", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(db.collection("externalBusinessSearchCache").doc("cache-1").set({ queryHash: "abc" }));
    await assertFails(db.collection("externalBusinessSearchCache").doc("cache-1").get());
  });
});
