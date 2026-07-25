import { firestore } from "../../../src/config/firebaseAdmin";
import {
  reviewVerificationRequestHandler,
  VerificationRequestNotFoundError,
  VerificationRequestAlreadyResolvedError,
} from "../../../src/services/business/verificationReview";

const BUSINESS_ID = "vr-test-business";
const REQUEST_ID = "vr-test-request";

async function seedBusiness(verificationStatus = "pending") {
  await firestore.collection("businesses").doc(BUSINESS_ID).set({ ownerUid: "owner-uid", verificationStatus, name: "Test Biz" });
}

async function seedRequest(status = "pending") {
  await firestore.collection("businessVerificationRequests").doc(REQUEST_ID).set({
    businessId: BUSINESS_ID, requesterUid: "owner-uid", method: "manual", status,
  });
}

async function cleanup() {
  await firestore.collection("businesses").doc(BUSINESS_ID).delete();
  await firestore.collection("businessVerificationRequests").doc(REQUEST_ID).delete();
}

describe("reviewVerificationRequestHandler", () => {
  afterEach(cleanup);

  it("approves a pending request and marks the business verified", async () => {
    await seedBusiness();
    await seedRequest();

    const result = await reviewVerificationRequestHandler("admin-uid", { requestId: REQUEST_ID, decision: "approved" });
    expect(result).toEqual({ requestId: REQUEST_ID, businessId: BUSINESS_ID, decision: "approved" });

    const requestSnap = await firestore.collection("businessVerificationRequests").doc(REQUEST_ID).get();
    expect(requestSnap.data()).toMatchObject({ status: "approved", reviewerUid: "admin-uid" });

    const businessSnap = await firestore.collection("businesses").doc(BUSINESS_ID).get();
    expect(businessSnap.data()).toMatchObject({ verificationStatus: "verified" });
  });

  it("rejects a pending request and marks the business rejected", async () => {
    await seedBusiness();
    await seedRequest();

    await reviewVerificationRequestHandler("admin-uid", { requestId: REQUEST_ID, decision: "rejected", reviewReason: "Document unreadable" });

    const requestSnap = await firestore.collection("businessVerificationRequests").doc(REQUEST_ID).get();
    expect(requestSnap.data()).toMatchObject({ status: "rejected", reviewReason: "Document unreadable" });

    const businessSnap = await firestore.collection("businesses").doc(BUSINESS_ID).get();
    expect(businessSnap.data()).toMatchObject({ verificationStatus: "rejected" });
  });

  it("throws for a non-existent request", async () => {
    await expect(
      reviewVerificationRequestHandler("admin-uid", { requestId: "does-not-exist", decision: "approved" }),
    ).rejects.toBeInstanceOf(VerificationRequestNotFoundError);
  });

  it("throws when the request is already resolved", async () => {
    await seedBusiness();
    await seedRequest("approved");
    await expect(
      reviewVerificationRequestHandler("admin-uid", { requestId: REQUEST_ID, decision: "rejected" }),
    ).rejects.toBeInstanceOf(VerificationRequestAlreadyResolvedError);
  });
});
