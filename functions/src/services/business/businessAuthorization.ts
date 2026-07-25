/**
 * Server-side "does this uid control this business" check — reused by every
 * business-management callable that needs it (analytics reads, and any
 * future manager-only backend action). Mirrors `firestore.rules`'
 * `controlsBusiness()` helper, but on the Admin SDK side (which bypasses
 * rules entirely, so this check is the only enforcement for these callables).
 */
import { firestore } from "../../config/firebaseAdmin";

export class BusinessNotFoundError extends Error {}
export class BusinessAuthorizationError extends Error {}

export async function assertControlsBusiness(uid: string, businessId: string): Promise<void> {
  const snapshot = await firestore.collection("businesses").doc(businessId).get();
  if (!snapshot.exists) {
    throw new BusinessNotFoundError(`Business ${businessId} does not exist`);
  }
  const data = snapshot.data() ?? {};
  const ownerUid = data.ownerUid as string | undefined;
  const managerUids = (data.managerUids as string[] | undefined) ?? [];
  if (ownerUid !== uid && !managerUids.includes(uid)) {
    throw new BusinessAuthorizationError(`${uid} does not control business ${businessId}`);
  }
}
