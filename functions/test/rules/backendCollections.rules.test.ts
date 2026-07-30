import { assertFails, assertSucceeds, type RulesTestEnvironment } from "@firebase/rules-unit-testing";
import firebase from "firebase/compat/app";
import "firebase/compat/firestore";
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

  // businessDiscoverySearchCount/updatedAt are the one client-writable
  // exception -- see BusinessDiscoveryQuotaClient.kt / firestore.rules'
  // own doc comment on this collection.
  describe("businessDiscoverySearchCount (client-enforced quota)", () => {
    it("owner can create the day doc with an initial count of exactly 1", async () => {
      const db = testEnv.authenticatedContext("user-1").firestore();
      await assertSucceeds(
        db.collection("aiUsage").doc("user-1").collection("days").doc("2026-08-07")
          .set({ businessDiscoverySearchCount: 1, updatedAt: new Date() }),
      );
    });

    it("cannot create the day doc with an initial count other than 1", async () => {
      const db = testEnv.authenticatedContext("user-1").firestore();
      await assertFails(
        db.collection("aiUsage").doc("user-1").collection("days").doc("2026-08-07")
          .set({ businessDiscoverySearchCount: 5, updatedAt: new Date() }),
      );
    });

    it("cannot create the day doc with an extra field alongside the count", async () => {
      const db = testEnv.authenticatedContext("user-1").firestore();
      await assertFails(
        db.collection("aiUsage").doc("user-1").collection("days").doc("2026-08-07")
          .set({ businessDiscoverySearchCount: 1, updatedAt: new Date(), searchCount: 999 }),
      );
    });

    it("owner can increment the count by exactly 1", async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection("aiUsage").doc("user-1").collection("days").doc("2026-08-07")
          .set({ businessDiscoverySearchCount: 3, updatedAt: new Date() });
      });

      const db = testEnv.authenticatedContext("user-1").firestore();
      await assertSucceeds(
        db.collection("aiUsage").doc("user-1").collection("days").doc("2026-08-07")
          .set({ businessDiscoverySearchCount: 4, updatedAt: new Date() }, { merge: true }),
      );
    });

    it("cannot skip ahead by more than 1", async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection("aiUsage").doc("user-1").collection("days").doc("2026-08-07")
          .set({ businessDiscoverySearchCount: 3, updatedAt: new Date() });
      });

      const db = testEnv.authenticatedContext("user-1").firestore();
      await assertFails(
        db.collection("aiUsage").doc("user-1").collection("days").doc("2026-08-07")
          .set({ businessDiscoverySearchCount: 6, updatedAt: new Date() }, { merge: true }),
      );
    });

    it("cannot decrement the count", async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection("aiUsage").doc("user-1").collection("days").doc("2026-08-07")
          .set({ businessDiscoverySearchCount: 3, updatedAt: new Date() });
      });

      const db = testEnv.authenticatedContext("user-1").firestore();
      await assertFails(
        db.collection("aiUsage").doc("user-1").collection("days").doc("2026-08-07")
          .set({ businessDiscoverySearchCount: 2, updatedAt: new Date() }, { merge: true }),
      );
    });

    it("cannot push the count above the Pro daily limit (25)", async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection("aiUsage").doc("user-1").collection("days").doc("2026-08-07")
          .set({ businessDiscoverySearchCount: 25, updatedAt: new Date() });
      });

      const db = testEnv.authenticatedContext("user-1").firestore();
      await assertFails(
        db.collection("aiUsage").doc("user-1").collection("days").doc("2026-08-07")
          .set({ businessDiscoverySearchCount: 26, updatedAt: new Date() }, { merge: true }),
      );
    });

    it("cannot change an unrelated field alongside the increment", async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection("aiUsage").doc("user-1").collection("days").doc("2026-08-07")
          .set({ businessDiscoverySearchCount: 3, updatedAt: new Date(), searchCount: 1 });
      });

      const db = testEnv.authenticatedContext("user-1").firestore();
      await assertFails(
        db.collection("aiUsage").doc("user-1").collection("days").doc("2026-08-07")
          .set({ businessDiscoverySearchCount: 4, updatedAt: new Date(), searchCount: 2 }, { merge: true }),
      );
    });

    it("cannot write another user's quota counter", async () => {
      const db = testEnv.authenticatedContext("user-2").firestore();
      await assertFails(
        db.collection("aiUsage").doc("user-1").collection("days").doc("2026-08-07")
          .set({ businessDiscoverySearchCount: 1, updatedAt: new Date() }),
      );
    });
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

describe("discoveryRuns/{locationKey}", () => {
  it("signed-in user can claim a missing location bucket with a server timestamp", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertSucceeds(
      db.collection("discoveryRuns").doc("bucket-1").set({
        lastRunAt: firebase.firestore.FieldValue.serverTimestamp(),
        locationLabel: "Ithaca, NY",
      }),
    );
  });

  it("any signed-in user can read a location bucket", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("discoveryRuns").doc("bucket-1")
        .set({ lastRunAt: new Date(), locationLabel: "Ithaca, NY" });
    });

    const db = testEnv.authenticatedContext("user-2").firestore();
    await assertSucceeds(db.collection("discoveryRuns").doc("bucket-1").get());
  });

  it("signed-out users cannot read or write a location bucket", async () => {
    const db = testEnv.unauthenticatedContext().firestore();
    await assertFails(db.collection("discoveryRuns").doc("bucket-1").get());
    await assertFails(
      db.collection("discoveryRuns").doc("bucket-1").set({
        lastRunAt: firebase.firestore.FieldValue.serverTimestamp(),
        locationLabel: "Ithaca, NY",
      }),
    );
  });

  it("cannot claim with a client-supplied timestamp instead of a server timestamp", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(
      db.collection("discoveryRuns").doc("bucket-1").set({ lastRunAt: new Date(), locationLabel: "Ithaca, NY" }),
    );
  });

  it("cannot claim with an extra field alongside lastRunAt/locationLabel", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(
      db.collection("discoveryRuns").doc("bucket-1").set({
        lastRunAt: firebase.firestore.FieldValue.serverTimestamp(),
        locationLabel: "Ithaca, NY",
        extra: "nope",
      }),
    );
  });

  it("cannot re-claim a bucket refreshed less than 7 days ago", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("discoveryRuns").doc("bucket-1")
        .set({ lastRunAt: new Date(), locationLabel: "Ithaca, NY" });
    });

    const db = testEnv.authenticatedContext("user-2").firestore();
    await assertFails(
      db.collection("discoveryRuns").doc("bucket-1").set({
        lastRunAt: firebase.firestore.FieldValue.serverTimestamp(),
        locationLabel: "Ithaca, NY",
      }),
    );
  });

  it("can reclaim a bucket that went stale more than 7 days ago", async () => {
    const eightDaysAgo = new Date(Date.now() - 8 * 24 * 60 * 60 * 1000);
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("discoveryRuns").doc("bucket-1")
        .set({ lastRunAt: eightDaysAgo, locationLabel: "Ithaca, NY" });
    });

    const db = testEnv.authenticatedContext("user-2").firestore();
    await assertSucceeds(
      db.collection("discoveryRuns").doc("bucket-1").set({
        lastRunAt: firebase.firestore.FieldValue.serverTimestamp(),
        locationLabel: "Ithaca, NY",
      }),
    );
  });

  it("cannot ever delete a location bucket", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("discoveryRuns").doc("bucket-1")
        .set({ lastRunAt: new Date(), locationLabel: "Ithaca, NY" });
    });

    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(db.collection("discoveryRuns").doc("bucket-1").delete());
  });
});
