/**
 * `assertControlsBusiness` runs on the real Admin SDK (bypasses rules by
 * design, like `recordEngagementHandler`) — only needs the Firestore
 * emulator running, not a `RulesTestEnvironment`.
 */
import { firestore } from "../../../src/config/firebaseAdmin";
import { assertControlsBusiness, BusinessAuthorizationError, BusinessNotFoundError } from "../../../src/services/business/businessAuthorization";

const BUSINESS_ID = "auth-test-business";

async function seedBusiness(ownerUid: string, managerUids: string[] = []) {
  await firestore.collection("businesses").doc(BUSINESS_ID).set({ ownerUid, managerUids, name: "Test Biz" });
}

describe("assertControlsBusiness", () => {
  afterEach(async () => {
    await firestore.collection("businesses").doc(BUSINESS_ID).delete();
  });

  it("resolves for the owner", async () => {
    await seedBusiness("owner-uid");
    await expect(assertControlsBusiness("owner-uid", BUSINESS_ID)).resolves.toBeUndefined();
  });

  it("resolves for a manager", async () => {
    await seedBusiness("owner-uid", ["manager-uid"]);
    await expect(assertControlsBusiness("manager-uid", BUSINESS_ID)).resolves.toBeUndefined();
  });

  it("rejects an unrelated uid", async () => {
    await seedBusiness("owner-uid", ["manager-uid"]);
    await expect(assertControlsBusiness("stranger-uid", BUSINESS_ID)).rejects.toBeInstanceOf(BusinessAuthorizationError);
  });

  it("rejects a non-existent business", async () => {
    await expect(assertControlsBusiness("any-uid", "does-not-exist")).rejects.toBeInstanceOf(BusinessNotFoundError);
  });
});
