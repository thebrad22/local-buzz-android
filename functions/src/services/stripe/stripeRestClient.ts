/**
 * Minimal Stripe REST client using Node 22's built-in `fetch` — this chunk
 * does **not** add the `stripe` npm package (`functions/package.json` is
 * outside this chunk's file ownership), so it calls Stripe's plain REST API
 * directly instead of using the official SDK. See `STRIPE_SETUP.md` for the
 * trivial follow-up (`npm install stripe`, swap these calls for SDK calls)
 * once a chunk owns `package.json`.
 *
 * Stripe's API accepts `application/x-www-form-urlencoded` bodies with
 * bracket-notation for nested/array fields (e.g. `line_items[0][price]`) —
 * [toStripeFormBody] implements that encoding for the flat shapes this
 * chunk needs (no deep nesting beyond one array level).
 */
const STRIPE_API_BASE = "https://api.stripe.com/v1";

export class StripeApiError extends Error {
  constructor(
    message: string,
    readonly status: number,
    readonly stripeErrorType?: string,
  ) {
    super(message);
  }
}

type StripeFormValue = string | number | boolean | undefined | null | Record<string, string | number | boolean>;

export function toStripeFormBody(fields: Record<string, StripeFormValue | StripeFormValue[]>): URLSearchParams {
  const params = new URLSearchParams();
  for (const [key, value] of Object.entries(fields)) {
    if (value === undefined || value === null) continue;
    if (Array.isArray(value)) {
      value.forEach((item, index) => {
        if (item === undefined || item === null) return;
        if (typeof item === "object") {
          for (const [nestedKey, nestedValue] of Object.entries(item)) {
            if (nestedValue === undefined || nestedValue === null) continue;
            params.set(`${key}[${index}][${nestedKey}]`, String(nestedValue));
          }
        } else {
          params.set(`${key}[${index}]`, String(item));
        }
      });
      continue;
    }
    if (typeof value === "object") {
      for (const [nestedKey, nestedValue] of Object.entries(value)) {
        if (nestedValue === undefined || nestedValue === null) continue;
        params.set(`${key}[${nestedKey}]`, String(nestedValue));
      }
      continue;
    }
    params.set(key, String(value));
  }
  return params;
}

export async function stripePost<T>(
  secretKey: string,
  path: string,
  fields: Record<string, StripeFormValue | StripeFormValue[]>,
  idempotencyKey?: string,
): Promise<T> {
  const response = await fetch(`${STRIPE_API_BASE}${path}`, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${secretKey}`,
      "Content-Type": "application/x-www-form-urlencoded",
      ...(idempotencyKey ? { "Idempotency-Key": idempotencyKey } : {}),
    },
    body: toStripeFormBody(fields).toString(),
  });

  const json = (await response.json()) as { error?: { message?: string; type?: string } } & T;
  if (!response.ok) {
    throw new StripeApiError(json.error?.message ?? `Stripe API error (${response.status})`, response.status, json.error?.type);
  }
  return json;
}

export async function stripeGet<T>(secretKey: string, path: string): Promise<T> {
  const response = await fetch(`${STRIPE_API_BASE}${path}`, {
    method: "GET",
    headers: { Authorization: `Bearer ${secretKey}` },
  });
  const json = (await response.json()) as { error?: { message?: string; type?: string } } & T;
  if (!response.ok) {
    throw new StripeApiError(json.error?.message ?? `Stripe API error (${response.status})`, response.status, json.error?.type);
  }
  return json;
}
