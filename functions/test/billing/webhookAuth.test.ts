import { isAuthorizedRevenueCatWebhook } from "../../src/services/revenuecat/webhookAuth";

describe("isAuthorizedRevenueCatWebhook", () => {
  it("accepts a header that exactly matches the configured secret", () => {
    expect(isAuthorizedRevenueCatWebhook("Bearer my-secret", "Bearer my-secret")).toBe(true);
  });

  it("rejects a missing header", () => {
    expect(isAuthorizedRevenueCatWebhook(undefined, "Bearer my-secret")).toBe(false);
  });

  it("rejects an empty header", () => {
    expect(isAuthorizedRevenueCatWebhook("", "Bearer my-secret")).toBe(false);
  });

  it("rejects a mismatched header", () => {
    expect(isAuthorizedRevenueCatWebhook("Bearer wrong-secret", "Bearer my-secret")).toBe(false);
  });

  it("rejects an array header value (never comparable, always invalid)", () => {
    expect(isAuthorizedRevenueCatWebhook(["Bearer my-secret"], "Bearer my-secret")).toBe(false);
  });

  it("fails closed when no secret is configured, even against an empty header", () => {
    expect(isAuthorizedRevenueCatWebhook("", "")).toBe(false);
    expect(isAuthorizedRevenueCatWebhook("anything", "")).toBe(false);
  });

  it("rejects a header that differs only in length", () => {
    expect(isAuthorizedRevenueCatWebhook("Bearer my-secre", "Bearer my-secret")).toBe(false);
  });
});
