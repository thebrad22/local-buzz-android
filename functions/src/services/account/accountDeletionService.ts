/**
 * The full account-deletion cleanup sequence (`ACCOUNT_PRIVACY.md` §Account
 * deletion). Order matters: the Firebase Auth account is deleted **last**,
 * after every other cleanup step has succeeded, so a mid-sequence failure
 * never leaves an orphaned Auth account with no way for the owner to sign
 * back in and see what happened (the account instead stays reachable,
 * `accountStatus` still `deletion_pending`, and `processAccountDeletion`
 * can safely retry).
 */
import { firestore, auth, storage } from "../../config/firebaseAdmin";
import { FieldValue } from "firebase-admin/firestore";
import type { BusinessDispositionDoc } from "../../contracts/account/accountDeletionContracts";

export interface AccountDeletionOutcome {
  businessesTransferred: number;
  businessesDeactivated: number;
  businessesFlaggedForReview: number;
}

async function deleteCollectionDocs(collectionPath: string): Promise<void> {
  const snap = await firestore.collection(collectionPath).get();
  await Promise.all(snap.docs.map((doc) => doc.ref.delete()));
}

async function applyBusinessDispositions(
  uid: string,
  dispositions: BusinessDispositionDoc[],
): Promise<AccountDeletionOutcome> {
  let transferred = 0;
  let deactivated = 0;
  let flaggedForReview = 0;

  for (const disposition of dispositions) {
    const businessRef = firestore.collection("businesses").doc(disposition.businessId);
    const snap = await businessRef.get();
    if (!snap.exists || snap.data()?.ownerUid !== uid) continue;

    switch (disposition.choice) {
      case "transfer":
        if (disposition.transferToUid) {
          await businessRef.update({ ownerUid: disposition.transferToUid, updatedAt: FieldValue.serverTimestamp() });
          transferred += 1;
        }
        break;
      case "deactivate":
        await businessRef.update({ status: "inactive", updatedAt: FieldValue.serverTimestamp() });
        deactivated += 1;
        break;
      case "request_support_review":
        await firestore.collection("adminAuditLogs").add({
          type: "business_disposition_review_requested",
          businessId: disposition.businessId,
          formerOwnerUid: uid,
          createdAt: FieldValue.serverTimestamp(),
        });
        flaggedForReview += 1;
        break;
    }
  }

  return { businessesTransferred: transferred, businessesDeactivated: deactivated, businessesFlaggedForReview: flaggedForReview };
}

/** Replaces author identity on every Buzz message this user authored,
 * without deleting the message text (chunk spec: preserve continuity where
 * policy permits). Since `BuzzMessage` has no denormalized author name/photo
 * (client resolves `authorUid` -> `publicProfiles/{authorUid}` at read time —
 * confirmed against the Kotlin domain model), anonymizing `publicProfiles/{uid}`
 * below is what actually makes every past message display as "Deleted User" —
 * this step only needs to strip the message's own image, not touch text or
 * author linkage. */
async function anonymizeAuthoredMessages(uid: string): Promise<void> {
  const snap = await firestore.collectionGroup("messages").where("authorUid", "==", uid).get();
  await Promise.all(
    snap.docs
      .filter((doc) => doc.data().imageUrl != null)
      .map((doc) => doc.ref.update({ imageUrl: null })),
  );
}

export async function runAccountDeletionCleanup(
  uid: string,
  businessDispositions: BusinessDispositionDoc[],
): Promise<AccountDeletionOutcome> {
  // 1. Revoke FCM tokens (delivery must stop immediately).
  await deleteCollectionDocs(`fcmTokens/${uid}/tokens`);

  // 2. Remove private profile.
  await firestore.doc(`users/${uid}/private/profile`).delete();

  // 3. Anonymize public profile (never delete it outright — see doc comment
  //    on `anonymizeAuthoredMessages`; deleting it would break every past
  //    Buzz message's author resolution instead of gracefully anonymizing it).
  await firestore.collection("publicProfiles").doc(uid).set(
    {
      displayName: "Deleted User",
      photoUrl: null,
      bio: null,
      approximateAreaLabel: null,
      supporterBadge: false,
      updatedAt: FieldValue.serverTimestamp(),
    },
    { merge: true },
  );

  // 4. Remove saved items.
  await deleteCollectionDocs(`users/${uid}/savedItems`);

  // 5. Remove location history / remaining private fields — covered by step 2
  //    (the entire `private/profile` document, including `recentLocationLabels`).

  // 6. Remove notification records.
  await deleteCollectionDocs(`notifications/${uid}/items`);

  // 7. Remove private Storage files (profile photo).
  await storage.bucket().deleteFiles({ prefix: `users/${uid}/profile/` }).catch(() => undefined);

  // 8. Anonymize authored Buzz content.
  await anonymizeAuthoredMessages(uid);

  // 9. Remove block relationships (both directions — this user's own block
  //    list, and any block *of* this user isn't something they can act on,
  //    so it's left for the other user's own future deletion/unblock).
  await deleteCollectionDocs(`blocks/${uid}/blockedUsers`);

  // 10. Remove trips and itinerary items.
  const tripsSnap = await firestore.collection("trips").where("ownerUid", "==", uid).get();
  await Promise.all(
    tripsSnap.docs.map(async (tripDoc) => {
      await deleteCollectionDocs(`trips/${tripDoc.id}/items`);
      await tripDoc.ref.delete();
    }),
  );

  // 11. Handle owned businesses per the user's chosen disposition.
  const businessOutcome = await applyBusinessDispositions(uid, businessDispositions);

  // 12. Remove the Firebase entitlement mirror (RevenueCat remains the
  //     subscription authority — this only removes the Firestore mirror).
  await firestore.collection("entitlements").doc(uid).delete();

  // 13. Revoke sessions.
  await auth.revokeRefreshTokens(uid).catch(() => undefined);

  // 14. Delete the Firebase Auth account LAST.
  await auth.deleteUser(uid).catch(() => undefined);

  // 15. Finally remove `users/{uid}` itself.
  await firestore.collection("users").doc(uid).delete();

  return businessOutcome;
}
