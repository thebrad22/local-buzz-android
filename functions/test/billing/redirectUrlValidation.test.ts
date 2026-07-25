import { assertSafeRedirectUrl, UnsafeRedirectUrlError } from "../../src/services/stripe/redirectUrlValidation";

describe("assertSafeRedirectUrl", () => {
  it("accepts an https URL on the allowed host", () => {
    expect(() => assertSafeRedirectUrl("https://localbuzz.app/checkout/success")).not.toThrow();
  });

  it("accepts an https URL on an allowed subdomain", () => {
    expect(() => assertSafeRedirectUrl("https://billing.localbuzz.app/success")).not.toThrow();
  });

  it("accepts http on localhost for local development", () => {
    expect(() => assertSafeRedirectUrl("http://localhost:5000/success")).not.toThrow();
  });

  it("rejects an arbitrary external host (open-redirect attempt)", () => {
    expect(() => assertSafeRedirectUrl("https://evil.example.com/phish")).toThrow(UnsafeRedirectUrlError);
  });

  it("rejects a host that merely contains the allowed domain as a substring", () => {
    expect(() => assertSafeRedirectUrl("https://localbuzz.app.evil.com/phish")).toThrow(UnsafeRedirectUrlError);
  });

  it("rejects plain http on a non-localhost host", () => {
    expect(() => assertSafeRedirectUrl("http://localbuzz.app/success")).toThrow(UnsafeRedirectUrlError);
  });

  it("rejects a malformed URL", () => {
    expect(() => assertSafeRedirectUrl("not a url")).toThrow(UnsafeRedirectUrlError);
  });
});
