/**
 * RevenueCat webhook — the only entry point that mirrors RevenueCat
 * `CustomerInfo` state into `entitlements/{firebaseUid}`. Raw HTTP
 * (`onRequest`), not `onCall`: RevenueCat POSTs a plain JSON body with a
 * shared-secret `Authorization` header, not Firebase's callable protocol —
 * the first `onRequest` function in this codebase (every other function
 * here is `onCall`).
 *
 * **Not exported from `functions/src/index.ts`** (this chunk's explicit
 * ownership boundary) and **not deployed in this environment** — Spark
 * plan, same constraint as every other function in this repo. Built and
 * tested against the Firestore emulator; see `FEATURE_STATUS.md`.
 */
import { onRequest } from "firebase-functions/v2/https";
import { defineSecret } from "firebase-functions/params";
import { logger } from "firebase-functions/v2";
import { RevenueCatWebhookPayloadSchema } from "../../contracts/billing/revenueCatWebhookContracts";
import { isAuthorizedRevenueCatWebhook } from "../../services/revenuecat/webhookAuth";
import { applyRevenueCatWebhookEvent } from "../../services/revenuecat/entitlementMirror";

/** Firebase Secret Manager-backed — set via `firebase functions:secrets:set REVENUECAT_WEBHOOK_SECRET`,
 * matching the exact value configured in RevenueCat's dashboard webhook settings. */
export const revenueCatWebhookSecret = defineSecret("REVENUECAT_WEBHOOK_SECRET");

export const revenueCatWebhook = onRequest(
  { secrets: [revenueCatWebhookSecret] },
  async (req, res) => {
    if (req.method !== "POST") {
      res.status(405).send("Method not allowed");
      return;
    }

    if (!isAuthorizedRevenueCatWebhook(req.headers.authorization, revenueCatWebhookSecret.value())) {
      logger.warn("revenueCatWebhook: rejected — missing or invalid Authorization header");
      res.status(401).send("Unauthorized");
      return;
    }

    const parsed = RevenueCatWebhookPayloadSchema.safeParse(req.body);
    if (!parsed.success) {
      logger.warn("revenueCatWebhook: rejected — malformed payload", {
        issues: parsed.error.issues.map((issue) => issue.message),
      });
      res.status(400).send("Malformed payload");
      return;
    }

    try {
      const outcome = await applyRevenueCatWebhookEvent(parsed.data.event);
      // Always 2xx for a structurally valid, successfully processed event —
      // "duplicate"/"stale"/"ignored_*" are all legitimate non-error
      // outcomes (see `entitlementMirror.ts`), not something RevenueCat
      // should retry over.
      res.status(200).json({ status: outcome.status });
    } catch (error) {
      logger.error("revenueCatWebhook: handler failed", {
        eventId: parsed.data.event.id,
        message: error instanceof Error ? error.message : "unknown error",
      });
      // 500 (not 200) for a genuine internal error — RevenueCat retries on
      // non-2xx, and retries are safe here (idempotent via
      // `billingWebhookEvents/{eventId}`), so let a possibly-transient
      // failure (e.g. a Firestore blip) get another attempt rather than
      // silently swallowing it.
      res.status(500).send("Internal error");
    }
  },
);
