/**
 * `billingCustomers/{firebaseUid}` — server-only mapping from a Firebase
 * user to their Stripe Customer ID, written only by the Stripe webhook
 * (`checkout.session.completed`) once a real Checkout Session completes.
 * `createStripeCustomerPortalSession` reads this for the *calling* user's
 * own uid only — it never trusts a client-supplied customer ID (chunk
 * spec's explicit requirement).
 */
import { FieldValue } from "firebase-admin/firestore";
import { firestore } from "../../config/firebaseAdmin";

export async function getStripeCustomerId(firebaseUid: string): Promise<string | null> {
  const snap = await firestore.collection("billingCustomers").doc(firebaseUid).get();
  return (snap.data()?.stripeCustomerId as string | undefined) ?? null;
}

export async function linkStripeCustomer(firebaseUid: string, stripeCustomerId: string): Promise<void> {
  await firestore
    .collection("billingCustomers")
    .doc(firebaseUid)
    .set(
      {
        stripeCustomerId,
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true },
    );
}
