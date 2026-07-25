/**
 * Stripe webhook — raw HTTP (`onRequest`), signature-verified via
 * `Stripe-Signature` (see `services/stripe/webhookSignature.ts`'s doc
 * comment for why this is hand-rolled rather than `stripe.webhooks.constructEvent`).
 * Uses `req.rawBody` (populated by the Functions Framework before any body
 * parsing) — never `JSON.stringify(req.body)`, which could re-serialize
 * differently than the exact bytes Stripe signed.
 *
 * **Not exported from `functions/src/index.ts`** and **not deployed** —
 * same Spark-plan constraint as every function in this repo.
 */
import { onRequest } from "firebase-functions/v2/https";
import { defineSecret } from "firebase-functions/params";
import { logger } from "firebase-functions/v2";
import { FieldValue } from "firebase-admin/firestore";
import { firestore } from "../../config/firebaseAdmin";
import { verifyStripeWebhookSignature, StripeSignatureVerificationError } from "../../services/stripe/webhookSignature";
import { processStripeWebhookEvent } from "../../services/stripe/stripeWebhookHandler";
import { StripeWebhookEventEnvelopeSchema, type StripeWebhookEventEnvelope } from "../../contracts/billing/stripeContracts";

export const stripeWebhookSigningSecret = defineSecret("STRIPE_WEBHOOK_SECRET");

export const stripeWebhook = onRequest(
  { secrets: [stripeWebhookSigningSecret] },
  async (req, res) => {
    if (req.method !== "POST") {
      res.status(405).send("Method not allowed");
      return;
    }

    try {
      verifyStripeWebhookSignature(req.rawBody, req.headers["stripe-signature"], stripeWebhookSigningSecret.value());
    } catch (error) {
      if (error instanceof StripeSignatureVerificationError) {
        logger.warn("stripeWebhook: rejected — signature verification failed", { message: error.message });
        res.status(401).send("Unauthorized");
        return;
      }
      throw error;
    }

    let event: StripeWebhookEventEnvelope;
    try {
      event = StripeWebhookEventEnvelopeSchema.parse(JSON.parse(req.rawBody.toString("utf8")));
    } catch {
      logger.warn("stripeWebhook: rejected — malformed JSON body");
      res.status(400).send("Malformed payload");
      return;
    }

    const eventDocRef = firestore.collection("billingWebhookEvents").doc(event.id);

    try {
      const alreadyProcessed = await firestore.runTransaction(async (tx) => {
        const snap = await tx.get(eventDocRef);
        if (snap.exists) return true;
        tx.set(eventDocRef, {
          source: "stripe",
          eventType: event.type,
          firebaseUid: null,
          eventTimestampMs: Date.now(),
          processedAt: FieldValue.serverTimestamp(),
        });
        return false;
      });

      if (alreadyProcessed) {
        res.status(200).json({ status: "duplicate" });
        return;
      }

      const outcome = await processStripeWebhookEvent(event);
      res.status(200).json(outcome);
    } catch (error) {
      logger.error("stripeWebhook: handler failed", {
        eventId: event.id,
        message: error instanceof Error ? error.message : "unknown error",
      });
      res.status(500).send("Internal error");
    }
  },
);
