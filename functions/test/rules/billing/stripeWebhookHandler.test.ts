import { firestore } from "../../../src/config/firebaseAdmin";
import { processStripeWebhookEvent } from "../../../src/services/stripe/stripeWebhookHandler";
import { getStripeCustomerId } from "../../../src/services/stripe/customerLinkStore";

const UID = "stripe-webhook-uid";

async function cleanup() {
  await firestore.collection("billingCustomers").doc(UID).delete();
}

describe("processStripeWebhookEvent", () => {
  afterEach(cleanup);

  it("links the Stripe customer to the Firebase user on checkout.session.completed", async () => {
    const outcome = await processStripeWebhookEvent({
      id: "evt_stripe_1",
      type: "checkout.session.completed",
      data: { object: { client_reference_id: UID, customer: "cus_xyz" } },
    });
    expect(outcome).toEqual({ status: "processed", type: "checkout.session.completed" });
    expect(await getStripeCustomerId(UID)).toBe("cus_xyz");
  });

  it("does not link anything when client_reference_id is missing", async () => {
    await processStripeWebhookEvent({
      id: "evt_stripe_2",
      type: "checkout.session.completed",
      data: { object: { customer: "cus_xyz" } },
    });
    expect(await getStripeCustomerId(UID)).toBeNull();
  });

  it("ignores an unsupported event type without throwing", async () => {
    const outcome = await processStripeWebhookEvent({
      id: "evt_stripe_3",
      type: "some.unsupported.event",
      data: { object: {} },
    });
    expect(outcome).toEqual({ status: "ignored_unsupported_event", type: "some.unsupported.event" });
  });

  it("processes customer.subscription.deleted without writing entitlements (RevenueCat remains authoritative)", async () => {
    const outcome = await processStripeWebhookEvent({
      id: "evt_stripe_4",
      type: "customer.subscription.deleted",
      data: { object: {} },
    });
    expect(outcome).toEqual({ status: "processed", type: "customer.subscription.deleted" });
  });
});
