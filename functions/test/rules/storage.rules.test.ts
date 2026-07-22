/**
 * Storage rules tests. Business-path rules use Firebase's cross-service
 * `firestore.get()` to check business ownership — seeding a business doc in
 * the *same* test environment's Firestore emulator makes those reads
 * resolve correctly (see storage.rules `controlsBusiness`/`businessIsActive`).
 */
import { assertFails, assertSucceeds, type RulesTestEnvironment } from "@firebase/rules-unit-testing";
import { createRulesTestEnv } from "./testEnvSetup";

let testEnv: RulesTestEnvironment;

beforeAll(async () => {
  testEnv = await createRulesTestEnv("demo-localbuzz-storage");
});

afterAll(async () => {
  await testEnv.cleanup();
});

afterEach(async () => {
  await testEnv.clearFirestore();
});

async function seedBusiness(id: string, ownerUid: string, status = "active") {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("businesses").doc(id).set({ ownerUid, managerUids: [], status });
  });
}

const validImage = { contentType: "image/jpeg" };
const smallJpeg = Buffer.alloc(1024, 1); // 1 KB — well under every size cap
const oversizedForProfile = Buffer.alloc(6 * 1024 * 1024, 1); // 6 MB > 5 MB profile cap

describe("users/{uid}/profile/{fileName}", () => {
  it("owner uploads a valid profile image", async () => {
    const storage = testEnv.authenticatedContext("user-1").storage();
    await assertSucceeds(
      Promise.resolve(storage.ref("users/user-1/profile/photo.jpg").put(smallJpeg, validImage)),
    );
  });

  it("another user cannot overwrite someone else's profile image", async () => {
    const storage = testEnv.authenticatedContext("user-2").storage();
    await assertFails(
      Promise.resolve(storage.ref("users/user-1/profile/photo.jpg").put(smallJpeg, validImage)),
    );
  });

  it("an oversized image is rejected", async () => {
    const storage = testEnv.authenticatedContext("user-1").storage();
    await assertFails(
      Promise.resolve(storage.ref("users/user-1/profile/photo.jpg").put(oversizedForProfile, validImage)),
    );
  });

  it("an invalid MIME type is rejected", async () => {
    const storage = testEnv.authenticatedContext("user-1").storage();
    await assertFails(
      Promise.resolve(
        storage.ref("users/user-1/profile/file.txt").put(smallJpeg, { contentType: "text/plain" }),
      ),
    );
  });
});

// Business-asset write authorization is admin-only for now — see
// storage.rules' comment on why the cross-service ownership check
// (firestore.get()) was replaced with this conservative restriction.
describe("businesses/{businessId}/logo/{fileName}", () => {
  it("business owner upload is rejected (conservative interim restriction)", async () => {
    await seedBusiness("biz-1", "owner-1");
    const storage = testEnv.authenticatedContext("owner-1").storage();
    await assertFails(
      Promise.resolve(storage.ref("businesses/biz-1/logo/logo.jpg").put(smallJpeg, validImage)),
    );
  });

  it("an unrelated user's business upload is rejected", async () => {
    await seedBusiness("biz-1", "owner-1");
    const storage = testEnv.authenticatedContext("someone-else").storage();
    await assertFails(
      Promise.resolve(storage.ref("businesses/biz-1/logo/logo.jpg").put(smallJpeg, validImage)),
    );
  });

  it("an admin can upload a business logo", async () => {
    const storage = testEnv.authenticatedContext("admin-1", { admin: true }).storage();
    await assertSucceeds(
      Promise.resolve(storage.ref("businesses/biz-1/logo/logo.jpg").put(smallJpeg, validImage)),
    );
  });

  it("an authenticated user reads a business logo", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await Promise.resolve(context.storage().ref("businesses/biz-1/logo/logo.jpg").put(smallJpeg, validImage));
    });

    const storage = testEnv.authenticatedContext("anyone").storage();
    await assertSucceeds(storage.ref("businesses/biz-1/logo/logo.jpg").getDownloadURL());
  });
});

describe("businesses/{businessId}/verification/{requestId}/{fileName}", () => {
  it("business owner upload is rejected (conservative interim restriction)", async () => {
    await seedBusiness("biz-1", "owner-1");
    const storage = testEnv.authenticatedContext("owner-1").storage();
    await assertFails(
      Promise.resolve(
        storage.ref("businesses/biz-1/verification/req-1/license.pdf").put(smallJpeg, { contentType: "application/pdf" }),
      ),
    );
  });

  it("a verification file is not publicly readable", async () => {
    await seedBusiness("biz-1", "owner-1");
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await Promise.resolve(
        context.storage().ref("businesses/biz-1/verification/req-1/license.pdf")
          .put(smallJpeg, { contentType: "application/pdf" }),
      );
    });

    const storage = testEnv.authenticatedContext("owner-1").storage();
    await assertFails(storage.ref("businesses/biz-1/verification/req-1/license.pdf").getDownloadURL());
  });
});

describe("buzz/{channelId}/{uid}/{messageId}/{fileName}", () => {
  it("buzz author uploads a valid image to their own path", async () => {
    const storage = testEnv.authenticatedContext("user-1").storage();
    await assertSucceeds(
      Promise.resolve(storage.ref("buzz/chan-1/user-1/msg-1/photo.jpg").put(smallJpeg, validImage)),
    );
  });

  it("another user cannot upload to someone else's message path", async () => {
    const storage = testEnv.authenticatedContext("user-2").storage();
    await assertFails(
      Promise.resolve(storage.ref("buzz/chan-1/user-1/msg-1/photo.jpg").put(smallJpeg, validImage)),
    );
  });
});

describe("exports/{uid}/{requestId}/{fileName}", () => {
  it("export files cannot be written by clients", async () => {
    const storage = testEnv.authenticatedContext("user-1").storage();
    await assertFails(
      Promise.resolve(storage.ref("exports/user-1/req-1/data.json").put(smallJpeg, { contentType: "application/json" })),
    );
  });

  it("owner can read their own export file once it exists", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await Promise.resolve(
        context.storage().ref("exports/user-1/req-1/data.json").put(smallJpeg, { contentType: "application/json" }),
      );
    });

    const storage = testEnv.authenticatedContext("user-1").storage();
    await assertSucceeds(storage.ref("exports/user-1/req-1/data.json").getDownloadURL());
  });
});

describe("arbitrary/unmatched paths", () => {
  it("an arbitrary root-level upload fails", async () => {
    const storage = testEnv.authenticatedContext("user-1").storage();
    await assertFails(Promise.resolve(storage.ref("random-file.jpg").put(smallJpeg, validImage)));
  });
});
