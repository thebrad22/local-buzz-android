/**
 * Server-side price allowlist — `createStripeCheckoutSession` never accepts
 * a raw Stripe price ID from the client (chunk spec: "never trust arbitrary
 * client Stripe price IDs"). The client sends a short, stable *key*
 * (`localbuzz_pro_monthly_web`, `localbuzz_pro_yearly_web`, ...); this maps
 * it to the real `price_...` ID, which lives in `STRIPE_ALLOWED_PRICE_MAP`
 * (a Secret Manager secret, JSON-encoded `Record<string, string>`) rather
 * than committed source, since price IDs differ between Stripe test/live
 * mode and shouldn't be a code change to rotate.
 */
export class InvalidPriceKeyError extends Error {}

export function parsePriceAllowlist(rawJson: string): Record<string, string> {
  if (!rawJson) return {};
  let parsed: unknown;
  try {
    parsed = JSON.parse(rawJson);
  } catch {
    throw new Error("STRIPE_ALLOWED_PRICE_MAP is not valid JSON");
  }
  if (typeof parsed !== "object" || parsed === null || Array.isArray(parsed)) {
    throw new Error("STRIPE_ALLOWED_PRICE_MAP must be a JSON object of { allowedPriceKey: stripePriceId }");
  }
  const result: Record<string, string> = {};
  for (const [key, value] of Object.entries(parsed as Record<string, unknown>)) {
    if (typeof value !== "string" || !value.startsWith("price_")) {
      throw new Error(`STRIPE_ALLOWED_PRICE_MAP entry "${key}" must map to a Stripe price ID (starting "price_")`);
    }
    result[key] = value;
  }
  return result;
}

export function resolveAllowedPriceId(allowlist: Record<string, string>, allowedPriceKey: string): string {
  const priceId = allowlist[allowedPriceKey];
  if (!priceId) {
    throw new InvalidPriceKeyError(`"${allowedPriceKey}" is not an allowed price key`);
  }
  return priceId;
}
