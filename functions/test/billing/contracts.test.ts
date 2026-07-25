import { RevenueCatWebhookPayloadSchema } from "../../src/contracts/billing/revenueCatWebhookContracts";
import {
  CreateStripeCheckoutSessionRequestSchema,
  ALLOWED_REDIRECT_HOSTS,
} from "../../src/contracts/billing/stripeContracts";

describe("RevenueCatWebhookPayloadSchema", () => {
  it("accepts a well-formed INITIAL_PURCHASE payload", () => {
    const result = RevenueCatWebhookPayloadSchema.safeParse({
      api_version: "1.0",
      event: {
        id: "evt_1",
        type: "INITIAL_PURCHASE",
        event_timestamp_ms: 1000,
        app_user_id: "uid-1",
        entitlement_ids: ["pro"],
        product_id: "localbuzz_pro_monthly",
      },
    });
    expect(result.success).toBe(true);
  });

  it("passes through unrecognized extra fields rather than rejecting them", () => {
    const result = RevenueCatWebhookPayloadSchema.safeParse({
      event: {
        id: "evt_1",
        type: "INITIAL_PURCHASE",
        event_timestamp_ms: 1000,
        app_user_id: "uid-1",
        some_future_field_rc_might_add: "value",
      },
    });
    expect(result.success).toBe(true);
  });

  it("rejects a payload missing the required event.app_user_id", () => {
    const result = RevenueCatWebhookPayloadSchema.safeParse({
      event: { id: "evt_1", type: "INITIAL_PURCHASE", event_timestamp_ms: 1000 },
    });
    expect(result.success).toBe(false);
  });

  it("rejects a payload with no event at all", () => {
    const result = RevenueCatWebhookPayloadSchema.safeParse({ api_version: "1.0" });
    expect(result.success).toBe(false);
  });
});

describe("CreateStripeCheckoutSessionRequestSchema", () => {
  it("accepts a valid request", () => {
    const result = CreateStripeCheckoutSessionRequestSchema.safeParse({
      allowedPriceKey: "localbuzz_pro_monthly_web",
      successUrl: `https://${ALLOWED_REDIRECT_HOSTS[0]}/success`,
      cancelUrl: `https://${ALLOWED_REDIRECT_HOSTS[0]}/cancel`,
      purpose: "revenuecat_web_support",
    });
    expect(result.success).toBe(true);
  });

  it("rejects an invalid purpose", () => {
    const result = CreateStripeCheckoutSessionRequestSchema.safeParse({
      allowedPriceKey: "key",
      successUrl: "https://localbuzz.app/success",
      cancelUrl: "https://localbuzz.app/cancel",
      purpose: "buy_a_yacht",
    });
    expect(result.success).toBe(false);
  });

  it("rejects a non-URL successUrl", () => {
    const result = CreateStripeCheckoutSessionRequestSchema.safeParse({
      allowedPriceKey: "key",
      successUrl: "not a url",
      cancelUrl: "https://localbuzz.app/cancel",
      purpose: "revenuecat_web_support",
    });
    expect(result.success).toBe(false);
  });
});
