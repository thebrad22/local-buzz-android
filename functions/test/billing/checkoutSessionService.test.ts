import { createCheckoutSession } from "../../src/services/stripe/checkoutSessionService";
import { InvalidPriceKeyError } from "../../src/services/stripe/priceAllowlist";
import { UnsafeRedirectUrlError } from "../../src/services/stripe/redirectUrlValidation";
import { StripeApiError } from "../../src/services/stripe/stripeRestClient";

const ALLOWLIST = { localbuzz_pro_monthly_web: "price_monthly_123" };

describe("createCheckoutSession", () => {
  const originalFetch = global.fetch;

  afterEach(() => {
    global.fetch = originalFetch;
  });

  it("calls Stripe's Checkout Sessions endpoint with the resolved price id and returns the hosted URL", async () => {
    const fetchMock = jest.fn().mockResolvedValue({
      ok: true,
      json: () => Promise.resolve({ id: "cs_test_123", url: "https://checkout.stripe.com/pay/cs_test_123" }),
    });
    global.fetch = fetchMock;

    const result = await createCheckoutSession({
      secretKey: "sk_test_123",
      priceAllowlist: ALLOWLIST,
      allowedPriceKey: "localbuzz_pro_monthly_web",
      successUrl: "https://localbuzz.app/success",
      cancelUrl: "https://localbuzz.app/cancel",
      firebaseUid: "uid-1",
      idempotencyKey: "idem-1",
    });

    expect(result).toEqual({ sessionId: "cs_test_123", checkoutUrl: "https://checkout.stripe.com/pay/cs_test_123" });

    const [url, options] = fetchMock.mock.calls[0] as [string, { headers: Record<string, string>; body: string }];
    expect(url).toBe("https://api.stripe.com/v1/checkout/sessions");
    expect(options.headers.Authorization).toBe("Bearer sk_test_123");
    expect(options.headers["Idempotency-Key"]).toBe("idem-1");
    expect(options.body).toContain("price_monthly_123");
    expect(options.body).toContain("client_reference_id=uid-1");
    expect(options.body).not.toContain("evil");
  });

  it("rejects an unknown price key before ever calling Stripe", async () => {
    const fetchMock = jest.fn();
    global.fetch = fetchMock;

    await expect(
      createCheckoutSession({
        secretKey: "sk_test_123",
        priceAllowlist: ALLOWLIST,
        allowedPriceKey: "price_evil_client_supplied",
        successUrl: "https://localbuzz.app/success",
        cancelUrl: "https://localbuzz.app/cancel",
        firebaseUid: "uid-1",
        idempotencyKey: "idem-1",
      }),
    ).rejects.toBeInstanceOf(InvalidPriceKeyError);
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it("rejects an unsafe redirect URL before ever calling Stripe", async () => {
    const fetchMock = jest.fn();
    global.fetch = fetchMock;

    await expect(
      createCheckoutSession({
        secretKey: "sk_test_123",
        priceAllowlist: ALLOWLIST,
        allowedPriceKey: "localbuzz_pro_monthly_web",
        successUrl: "https://evil.example.com/success",
        cancelUrl: "https://localbuzz.app/cancel",
        firebaseUid: "uid-1",
        idempotencyKey: "idem-1",
      }),
    ).rejects.toBeInstanceOf(UnsafeRedirectUrlError);
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it("wraps a Stripe API error response in StripeApiError", async () => {
    const fetchMock = jest.fn().mockResolvedValue({
      ok: false,
      status: 402,
      json: () => Promise.resolve({ error: { message: "Your card was declined.", type: "card_error" } }),
    });
    global.fetch = fetchMock;

    await expect(
      createCheckoutSession({
        secretKey: "sk_test_123",
        priceAllowlist: ALLOWLIST,
        allowedPriceKey: "localbuzz_pro_monthly_web",
        successUrl: "https://localbuzz.app/success",
        cancelUrl: "https://localbuzz.app/cancel",
        firebaseUid: "uid-1",
        idempotencyKey: "idem-1",
      }),
    ).rejects.toBeInstanceOf(StripeApiError);
  });
});
