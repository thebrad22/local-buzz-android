import { assertFails, assertSucceeds, type RulesTestEnvironment } from "@firebase/rules-unit-testing";
import { createRulesTestEnv } from "./testEnvSetup";

let testEnv: RulesTestEnvironment;

beforeAll(async () => {
  testEnv = await createRulesTestEnv("demo-localbuzz-reports");
});

afterAll(async () => {
  await testEnv.cleanup();
});

afterEach(async () => {
  await testEnv.clearFirestore();
});

function validReportCreate(reporterUid: string) {
  return {
    schemaVersion: 1,
    reporterUid,
    entityType: "event",
    entityId: "evt-1",
    reason: "Incorrect information",
    details: null,
    status: "pending",
    createdAt: new Date(),
    updatedAt: new Date(),
  };
}

describe("reports/{reportId}", () => {
  it("an authenticated user can create a report for themselves with safe fields", async () => {
    const db = testEnv.authenticatedContext("reporter-1").firestore();
    await assertSucceeds(db.collection("reports").doc("rpt-1").set(validReportCreate("reporter-1")));
  });

  it("an unauthenticated user cannot create a report", async () => {
    const db = testEnv.unauthenticatedContext().firestore();
    await assertFails(db.collection("reports").doc("rpt-1").set(validReportCreate("reporter-1")));
  });

  it("a user cannot create a report claiming to be a different reporter", async () => {
    const db = testEnv.authenticatedContext("reporter-1").firestore();
    await assertFails(db.collection("reports").doc("rpt-1").set(validReportCreate("someone-else")));
  });

  it("rejects an entityType outside the allowed set", async () => {
    const db = testEnv.authenticatedContext("reporter-1").firestore();
    await assertFails(
      db.collection("reports").doc("rpt-1").set({ ...validReportCreate("reporter-1"), entityType: "not-a-type" }),
    );
  });

  it("rejects a blank reason", async () => {
    const db = testEnv.authenticatedContext("reporter-1").firestore();
    await assertFails(db.collection("reports").doc("rpt-1").set({ ...validReportCreate("reporter-1"), reason: "" }));
  });

  it("rejects a reason over 200 characters", async () => {
    const db = testEnv.authenticatedContext("reporter-1").firestore();
    await assertFails(
      db.collection("reports").doc("rpt-1").set({ ...validReportCreate("reporter-1"), reason: "x".repeat(201) }),
    );
  });

  it("rejects a status other than pending on create", async () => {
    const db = testEnv.authenticatedContext("reporter-1").firestore();
    await assertFails(
      db.collection("reports").doc("rpt-1").set({ ...validReportCreate("reporter-1"), status: "resolved" }),
    );
  });

  it("rejects pre-filling assignedModeratorUid on create", async () => {
    const db = testEnv.authenticatedContext("reporter-1").firestore();
    await assertFails(
      db.collection("reports").doc("rpt-1").set({ ...validReportCreate("reporter-1"), assignedModeratorUid: "mod-1" }),
    );
  });

  it("rejects pre-filling resolution on create", async () => {
    const db = testEnv.authenticatedContext("reporter-1").firestore();
    await assertFails(
      db.collection("reports").doc("rpt-1").set({ ...validReportCreate("reporter-1"), resolution: "no action needed" }),
    );
  });

  it("the reporter can read their own report", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("reports").doc("rpt-1").set(validReportCreate("reporter-1"));
    });
    const db = testEnv.authenticatedContext("reporter-1").firestore();
    await assertSucceeds(db.collection("reports").doc("rpt-1").get());
  });

  it("an unrelated signed-in user cannot read someone else's report", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("reports").doc("rpt-1").set(validReportCreate("reporter-1"));
    });
    const db = testEnv.authenticatedContext("someone-else").firestore();
    await assertFails(db.collection("reports").doc("rpt-1").get());
  });

  it("a moderator can read any report", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("reports").doc("rpt-1").set(validReportCreate("reporter-1"));
    });
    const db = testEnv.authenticatedContext("mod-1", { moderator: true }).firestore();
    await assertSucceeds(db.collection("reports").doc("rpt-1").get());
  });

  it("the reporter cannot triage (update) their own report", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("reports").doc("rpt-1").set(validReportCreate("reporter-1"));
    });
    const db = testEnv.authenticatedContext("reporter-1").firestore();
    await assertFails(db.collection("reports").doc("rpt-1").update({ status: "resolved" }));
  });

  it("a moderator can triage (update) a report", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("reports").doc("rpt-1").set(validReportCreate("reporter-1"));
    });
    const db = testEnv.authenticatedContext("mod-1", { moderator: true }).firestore();
    await assertSucceeds(db.collection("reports").doc("rpt-1").update({ status: "resolved", resolution: "handled" }));
  });

  it("reports cannot be deleted, even by a moderator", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("reports").doc("rpt-1").set(validReportCreate("reporter-1"));
    });
    const db = testEnv.authenticatedContext("mod-1", { moderator: true }).firestore();
    await assertFails(db.collection("reports").doc("rpt-1").delete());
  });
});
