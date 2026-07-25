/**
 * Stripe webhook signature verification, reimplemented against Stripe's
 * publicly documented algorithm (https://stripe.com/docs/webhooks#verify-manually)
 * since this chunk doesn't add the `stripe` npm package (which normally
 * provides `stripe.webhooks.constructEvent`) — see `stripeRestClient.ts`'s
 * doc comment for why.
 *
 * Algorithm: the `Stripe-Signature` header is `t=<unix seconds>,v1=<hex hmac>[,v1=<hex hmac>...]`.
 * The expected signature is `HMAC-SHA256(secret, "${t}.${rawBody}")`, hex-encoded,
 * compared against every `v1` value (Stripe rotates signing secrets by
 * sending multiple `v1` values during rotation) using a constant-time
 * comparison. A request outside [toleranceSeconds] of "now" is rejected
 * even with a matching signature, to bound replay-attack exposure.
 */
import { createHmac, timingSafeEqual } from "crypto";

export class StripeSignatureVerificationError extends Error {}

interface ParsedSignatureHeader {
  timestamp: number;
  v1Signatures: string[];
}

function parseSignatureHeader(header: string): ParsedSignatureHeader {
  const parts = header.split(",").map((part) => part.trim());
  let timestamp: number | null = null;
  const v1Signatures: string[] = [];
  for (const part of parts) {
    const [key, value] = part.split("=");
    if (key === "t") timestamp = Number(value);
    if (key === "v1" && value) v1Signatures.push(value);
  }
  if (timestamp === null || Number.isNaN(timestamp) || v1Signatures.length === 0) {
    throw new StripeSignatureVerificationError("Malformed Stripe-Signature header");
  }
  return { timestamp, v1Signatures };
}

function safeEqualHex(a: string, b: string): boolean {
  const bufA = Buffer.from(a, "hex");
  const bufB = Buffer.from(b, "hex");
  if (bufA.length !== bufB.length) return false;
  return timingSafeEqual(bufA, bufB);
}

export function verifyStripeWebhookSignature(
  rawBody: Buffer | string,
  signatureHeader: string | string[] | undefined,
  signingSecret: string,
  options: { toleranceSeconds?: number; nowMs?: number } = {},
): void {
  if (typeof signatureHeader !== "string" || signatureHeader.length === 0) {
    throw new StripeSignatureVerificationError("Missing Stripe-Signature header");
  }
  const { timestamp, v1Signatures } = parseSignatureHeader(signatureHeader);

  const toleranceSeconds = options.toleranceSeconds ?? 300;
  const nowSeconds = Math.floor((options.nowMs ?? Date.now()) / 1000);
  if (Math.abs(nowSeconds - timestamp) > toleranceSeconds) {
    throw new StripeSignatureVerificationError("Stripe-Signature timestamp outside tolerance window");
  }

  const payload = `${timestamp}.${typeof rawBody === "string" ? rawBody : rawBody.toString("utf8")}`;
  const expected = createHmac("sha256", signingSecret).update(payload, "utf8").digest("hex");

  const matches = v1Signatures.some((candidate) => safeEqualHex(candidate, expected));
  if (!matches) {
    throw new StripeSignatureVerificationError("Stripe-Signature does not match computed signature");
  }
}
