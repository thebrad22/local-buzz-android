import { ALLOWED_REDIRECT_HOSTS } from "../../contracts/billing/stripeContracts";

export class UnsafeRedirectUrlError extends Error {}

/** Rejects any success/cancel/return URL whose host isn't in the
 * allowlist — a client-controlled redirect target is a classic
 * open-redirect vector once it's echoed into a Stripe-hosted flow. */
export function assertSafeRedirectUrl(url: string): void {
  let parsed: URL;
  try {
    parsed = new URL(url);
  } catch {
    throw new UnsafeRedirectUrlError(`"${url}" is not a valid URL`);
  }
  if (parsed.protocol !== "https:" && !(parsed.protocol === "http:" && parsed.hostname === "localhost")) {
    throw new UnsafeRedirectUrlError("Redirect URL must use https (or http on localhost for local development)");
  }
  const isAllowed = ALLOWED_REDIRECT_HOSTS.some(
    (host) => parsed.hostname === host || parsed.hostname.endsWith(`.${host}`),
  );
  if (!isAllowed) {
    throw new UnsafeRedirectUrlError(`"${parsed.hostname}" is not an allowed redirect host`);
  }
}
