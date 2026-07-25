import { parsePriceAllowlist, resolveAllowedPriceId, InvalidPriceKeyError } from "../../src/services/stripe/priceAllowlist";

describe("parsePriceAllowlist", () => {
  it("parses a valid JSON map of key to Stripe price id", () => {
    const allowlist = parsePriceAllowlist(JSON.stringify({ localbuzz_pro_monthly_web: "price_abc123" }));
    expect(allowlist.localbuzz_pro_monthly_web).toBe("price_abc123");
  });

  it("returns an empty map for an empty string", () => {
    expect(parsePriceAllowlist("")).toEqual({});
  });

  it("throws on invalid JSON", () => {
    expect(() => parsePriceAllowlist("{not json")).toThrow();
  });

  it("throws when a value is not a Stripe price id", () => {
    expect(() => parsePriceAllowlist(JSON.stringify({ key: "not-a-price-id" }))).toThrow();
  });

  it("throws when the top level is an array, not an object", () => {
    expect(() => parsePriceAllowlist(JSON.stringify(["price_abc123"]))).toThrow();
  });
});

describe("resolveAllowedPriceId", () => {
  const allowlist = { localbuzz_pro_monthly_web: "price_abc123" };

  it("resolves an allowed key to its real price id", () => {
    expect(resolveAllowedPriceId(allowlist, "localbuzz_pro_monthly_web")).toBe("price_abc123");
  });

  it("rejects an arbitrary client-supplied price id disguised as a key", () => {
    expect(() => resolveAllowedPriceId(allowlist, "price_evil_override")).toThrow(InvalidPriceKeyError);
  });

  it("rejects an unknown key", () => {
    expect(() => resolveAllowedPriceId(allowlist, "unknown_key")).toThrow(InvalidPriceKeyError);
  });
});
