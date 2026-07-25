import { createHmac } from "crypto";
import { verifyStripeWebhookSignature, StripeSignatureVerificationError } from "../../src/services/stripe/webhookSignature";

const SECRET = "whsec_test_secret";

function signPayload(payload: string, timestampSeconds: number, secret = SECRET): string {
  const signed = `${timestampSeconds}.${payload}`;
  const signature = createHmac("sha256", secret).update(signed, "utf8").digest("hex");
  return `t=${timestampSeconds},v1=${signature}`;
}

describe("verifyStripeWebhookSignature", () => {
  const payload = JSON.stringify({ id: "evt_1", type: "checkout.session.completed" });

  it("accepts a correctly signed, fresh payload", () => {
    const nowMs = 1_700_000_000_000;
    const header = signPayload(payload, Math.floor(nowMs / 1000));
    expect(() => verifyStripeWebhookSignature(payload, header, SECRET, { nowMs })).not.toThrow();
  });

  it("rejects a missing signature header", () => {
    expect(() => verifyStripeWebhookSignature(payload, undefined, SECRET)).toThrow(StripeSignatureVerificationError);
  });

  it("rejects a malformed signature header", () => {
    expect(() => verifyStripeWebhookSignature(payload, "not-a-valid-header", SECRET)).toThrow(StripeSignatureVerificationError);
  });

  it("rejects a signature computed with the wrong secret", () => {
    const nowMs = 1_700_000_000_000;
    const header = signPayload(payload, Math.floor(nowMs / 1000), "wrong_secret");
    expect(() => verifyStripeWebhookSignature(payload, header, SECRET, { nowMs })).toThrow(StripeSignatureVerificationError);
  });

  it("rejects a signature for a different payload (tampered body)", () => {
    const nowMs = 1_700_000_000_000;
    const header = signPayload(payload, Math.floor(nowMs / 1000));
    const tamperedPayload = JSON.stringify({ id: "evt_1", type: "checkout.session.completed", amount: 999999 });
    expect(() => verifyStripeWebhookSignature(tamperedPayload, header, SECRET, { nowMs })).toThrow(
      StripeSignatureVerificationError,
    );
  });

  it("rejects a timestamp outside the tolerance window (replay protection)", () => {
    const nowMs = 1_700_000_000_000;
    const staleTimestampSeconds = Math.floor(nowMs / 1000) - 10_000; // ~2.7 hours old
    const header = signPayload(payload, staleTimestampSeconds);
    expect(() => verifyStripeWebhookSignature(payload, header, SECRET, { nowMs })).toThrow(StripeSignatureVerificationError);
  });

  it("accepts any of multiple v1 signatures during secret rotation", () => {
    const nowMs = 1_700_000_000_000;
    const timestampSeconds = Math.floor(nowMs / 1000);
    const correctSig = createHmac("sha256", SECRET).update(`${timestampSeconds}.${payload}`, "utf8").digest("hex");
    const header = `t=${timestampSeconds},v1=deadbeef,v1=${correctSig}`;
    expect(() => verifyStripeWebhookSignature(payload, header, SECRET, { nowMs })).not.toThrow();
  });
});
