import { assertFails, assertSucceeds, type RulesTestEnvironment } from "@firebase/rules-unit-testing";
import { createRulesTestEnv } from "./testEnvSetup";

let testEnv: RulesTestEnvironment;

beforeAll(async () => {
  testEnv = await createRulesTestEnv("demo-localbuzz-buzz");
});

afterAll(async () => {
  await testEnv.cleanup();
});

afterEach(async () => {
  await testEnv.clearFirestore();
});

async function seedActiveAccount(uid: string) {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("users").doc(uid).set({ accountStatus: "active" });
  });
}

async function seedChannel(id: string, status = "active") {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("buzzChannels").doc(id).set({ name: "Denver, CO — The Buzz", status });
  });
}

function validMessageCreate(authorUid: string) {
  return {
    schemaVersion: 1,
    authorUid,
    text: "hello",
    imageUrl: null,
    replyToMessageId: null,
    reactionCounts: {},
    moderationStatus: "approved",
    moderationLabels: [],
    createdAt: new Date(),
  };
}

describe("buzzChannels/{channelId}", () => {
  it("a signed-in user reads an active channel", async () => {
    await seedChannel("chan-1");
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertSucceeds(db.collection("buzzChannels").doc("chan-1").get());
  });

  it("a client cannot create an arbitrary channel", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(db.collection("buzzChannels").doc("chan-2").set({ name: "Fake Channel", status: "active" }));
  });
});

describe("buzzChannels/{channelId}/messages/{messageId}", () => {
  it("author creates a message as themselves", async () => {
    await seedChannel("chan-1");
    await seedActiveAccount("user-1");
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertSucceeds(
      db.collection("buzzChannels").doc("chan-1").collection("messages").doc("msg-1").set(validMessageCreate("user-1")),
    );
  });

  it("a user cannot impersonate another uid as the message author", async () => {
    await seedChannel("chan-1");
    await seedActiveAccount("user-1");
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(
      db.collection("buzzChannels").doc("chan-1").collection("messages").doc("msg-1").set(validMessageCreate("user-2")),
    );
  });

  it("another user cannot edit someone else's message", async () => {
    await seedChannel("chan-1");
    await seedActiveAccount("user-1");
    await seedActiveAccount("user-2");
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("buzzChannels").doc("chan-1").collection("messages").doc("msg-1")
        .set(validMessageCreate("user-1"));
    });

    const db = testEnv.authenticatedContext("user-2").firestore();
    await assertFails(
      db.collection("buzzChannels").doc("chan-1").collection("messages").doc("msg-1").update({ text: "hijacked" }),
    );
  });

  it("author can edit their own message text within the edit window", async () => {
    await seedChannel("chan-1");
    await seedActiveAccount("user-1");
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("buzzChannels").doc("chan-1").collection("messages").doc("msg-1")
        .set(validMessageCreate("user-1"));
    });

    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertSucceeds(
      db.collection("buzzChannels").doc("chan-1").collection("messages").doc("msg-1")
        .update({ text: "edited text", editedAt: new Date() }),
    );
  });

  it("author cannot change moderation status on their own message", async () => {
    await seedChannel("chan-1");
    await seedActiveAccount("user-1");
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("buzzChannels").doc("chan-1").collection("messages").doc("msg-1")
        .set(validMessageCreate("user-1"));
    });

    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(
      db.collection("buzzChannels").doc("chan-1").collection("messages").doc("msg-1")
        .update({ moderationStatus: "removed" }),
    );
  });

  it("a moderator can remove a message", async () => {
    await seedChannel("chan-1");
    await seedActiveAccount("user-1");
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("buzzChannels").doc("chan-1").collection("messages").doc("msg-1")
        .set(validMessageCreate("user-1"));
    });

    const db = testEnv.authenticatedContext("mod-1", { moderator: true }).firestore();
    await assertSucceeds(
      db.collection("buzzChannels").doc("chan-1").collection("messages").doc("msg-1")
        .update({ moderationStatus: "removed" }),
    );
  });

  it("rejects a reply referencing a message in a different channel", async () => {
    await seedChannel("chan-1");
    await seedChannel("chan-2");
    await seedActiveAccount("user-1");
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await context.firestore().collection("buzzChannels").doc("chan-2").collection("messages").doc("other-channel-msg")
        .set(validMessageCreate("user-1"));
    });

    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertFails(
      db.collection("buzzChannels").doc("chan-1").collection("messages").doc("msg-1")
        .set({ ...validMessageCreate("user-1"), replyToMessageId: "other-channel-msg" }),
    );
  });
});

describe("reports/{reportId} (Buzz message reporting)", () => {
  it("report creation succeeds for a buzz_message entity type", async () => {
    const db = testEnv.authenticatedContext("user-1").firestore();
    await assertSucceeds(
      db.collection("reports").doc("rep-1").set({
        schemaVersion: 1,
        reporterUid: "user-1",
        entityType: "buzz_message",
        entityId: "msg-1",
        reason: "Spam",
        status: "pending",
        createdAt: new Date(),
        updatedAt: new Date(),
      }),
    );
  });
});
