/**
 * RevenueCat webhooks authenticate via a plain shared-secret `Authorization`
 * header value you configure once in the RevenueCat dashboard (Project →
 * Integrations → Webhooks) — RevenueCat echoes that exact value back on
 * every delivery. This is a constant-time string compare, not HMAC (there
 * is no request-signing scheme for RevenueCat webhooks, unlike Stripe's).
 */
import { timingSafeEqual } from "crypto";

export function isAuthorizedRevenueCatWebhook(
  authorizationHeader: string | string[] | undefined,
  expectedSecret: string,
): boolean {
  if (!expectedSecret) return false;
  if (typeof authorizationHeader !== "string" || authorizationHeader.length === 0) return false;

  const provided = Buffer.from(authorizationHeader, "utf8");
  const expected = Buffer.from(expectedSecret, "utf8");
  if (provided.length !== expected.length) return false;
  return timingSafeEqual(provided, expected);
}
