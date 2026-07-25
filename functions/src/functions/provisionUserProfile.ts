/**
 * Trusted server-side account provisioning. Currently NOT called by the
 * Android app — this project runs on the Spark plan, which can't deploy
 * Cloud Functions at all, so `UserRepositoryImpl.provisionUserIfMissing`
 * creates `users/{uid}` and `publicProfiles/{uid}` directly, validated by
 * `firestore.rules` instead (see SECURITY.md §1.1). Kept here, unused, as
 * the drop-in replacement for that client-side path once the project
 * upgrades to Blaze and a trusted server-side provisioning step is wanted
 * again — swap the rules' `create` condition back to `if false` and point
 * the Android call site back at this callable.
 *
 * Idempotent by design: re-invoking after the documents already exist is a
 * safe no-op (checked via a transaction so two near-simultaneous calls for
 * the same uid can't both decide to create). The caller's uid always comes
 * from `request.auth.uid` (verified server-side by the callable framework)
 * — the request payload has no uid field at all, so there is no path for a
 * caller to provision an account for anyone but themselves.
 */
import { onCall, HttpsError, type CallableRequest } from "firebase-functions/v2/https";
import { logger } from "firebase-functions/v2";
import { FieldValue } from "firebase-admin/firestore";
import { environment } from "../config/environment";
import { firestore } from "../config/firebaseAdmin";

const MAX_DISPLAY_NAME_LENGTH = 60;

export interface ProvisionUserProfileRequest {
  displayName?: string | null;
}

export interface ProvisionUserProfileResponse {
  /** True if this call actually created one or both documents; false when
   * they already existed (the common, idempotent-retry case). */
  readonly provisioned: boolean;
}

/** Mirrors the Kotlin `PublicProfile.MAX_DISPLAY_NAME_LENGTH` /
 * display-name validation rules — trims, drops empty strings to null,
 * and hard-caps length so a malicious/buggy caller can't write an
 * oversized field (the Firestore rule allowlist for self-service updates
 * doesn't check this collection's `create`, since clients can no longer
 * create it at all — this function is the actual enforcement point now). */
function sanitizeDisplayName(raw: unknown): string | null {
  if (typeof raw !== "string") return null;
  const trimmed = raw.trim();
  if (trimmed.length === 0) return null;
  return trimmed.slice(0, MAX_DISPLAY_NAME_LENGTH);
}

/**
 * Exported separately from the callable wrapper (matching `healthCheck`'s
 * `buildHealthCheckResponse` pattern) so it's directly unit-testable against
 * the Firestore emulator without needing the Functions emulator too.
 */
export async function provisionUserProfileHandler(
  uid: string,
  email: string | null,
  rawDisplayName: unknown,
): Promise<ProvisionUserProfileResponse> {
  const displayName = sanitizeDisplayName(rawDisplayName);
  const userRef = firestore.collection("users").doc(uid);
  const publicProfileRef = firestore.collection("publicProfiles").doc(uid);

  const provisioned = await firestore.runTransaction(async (tx) => {
    const [userSnap, publicSnap] = await Promise.all([tx.get(userRef), tx.get(publicProfileRef)]);
    let didProvision = false;

    if (!userSnap.exists) {
      tx.set(userRef, {
        schemaVersion: 1,
        email,
        displayName,
        photoUrl: null,
        roles: ["user"],
        onboardingComplete: false,
        accountStatus: "active",
        isBusinessOwner: false,
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
        lastActiveAt: FieldValue.serverTimestamp(),
      });
      didProvision = true;
    }

    if (!publicSnap.exists) {
      tx.set(publicProfileRef, {
        schemaVersion: 1,
        displayName,
        photoUrl: null,
        bio: null,
        approximateAreaLabel: null,
        // supporterBadge is never client-settable, even here — always
        // starts false (SECURITY.md).
        supporterBadge: false,
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      });
      didProvision = true;
    }

    return didProvision;
  });

  return { provisioned };
}

export const provisionUserProfile = onCall(
  {
    enforceAppCheck: environment.enforceAppCheck,
  },
  async (request: CallableRequest<ProvisionUserProfileRequest>): Promise<ProvisionUserProfileResponse> => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Sign in required.");
    }

    try {
      const result = await provisionUserProfileHandler(
        request.auth.uid,
        request.auth.token.email ?? null,
        request.data?.displayName,
      );
      logger.info("provisionUserProfile invoked", { provisioned: result.provisioned });
      return result;
    } catch (error) {
      logger.error("provisionUserProfile failed", {
        message: error instanceof Error ? error.message : "unknown error",
      });
      throw new HttpsError("internal", "Account provisioning failed.");
    }
  },
);
