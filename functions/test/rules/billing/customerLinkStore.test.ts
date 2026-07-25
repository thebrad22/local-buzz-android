import { firestore } from "../../../src/config/firebaseAdmin";
import { getStripeCustomerId, linkStripeCustomer } from "../../../src/services/stripe/customerLinkStore";

const UID = "customer-link-uid";

async function cleanup() {
  await firestore.collection("billingCustomers").doc(UID).delete();
}

describe("customerLinkStore", () => {
  afterEach(cleanup);

  it("returns null for a user with no linked Stripe customer", async () => {
    expect(await getStripeCustomerId(UID)).toBeNull();
  });

  it("links and then reads back a Stripe customer id", async () => {
    await linkStripeCustomer(UID, "cus_abc123");
    expect(await getStripeCustomerId(UID)).toBe("cus_abc123");
  });

  it("overwrites a previously linked customer id (re-linking)", async () => {
    await linkStripeCustomer(UID, "cus_old");
    await linkStripeCustomer(UID, "cus_new");
    expect(await getStripeCustomerId(UID)).toBe("cus_new");
  });
});
