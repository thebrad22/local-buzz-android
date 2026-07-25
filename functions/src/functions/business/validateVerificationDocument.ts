/**
 * Pre-upload server-side check of a verification document's declared
 * content-type/size, mirroring `storage.rules`' write-time checks
 * (`documentValidation.ts`). The Android app already validates client-side
 * before uploading (`BusinessMediaDataSource.uploadVerificationDocument`)
 * and `storage.rules` is the actual enforcement boundary — this callable
 * exists so a client can get a clear, structured rejection reason *before*
 * spending upload bandwidth, per this chunk's "Document validation" backend
 * requirement. **Not exported from `functions/src/index.ts`** and **not
 * deployed** in this environment (Spark plan — see sibling callables' doc
 * comments for the same constraint).
 */
import { onCall, HttpsError, type CallableRequest } from "firebase-functions/v2/https";
import { logger } from "firebase-functions/v2";
import { environment } from "../../config/environment";
import { ValidateVerificationDocumentSchema, type DocumentValidationResult } from "../../contracts/business/schemas";
import { validateVerificationDocument } from "../../services/business/documentValidation";

export class ValidateVerificationDocumentValidationError extends Error {}

export function validateVerificationDocumentCallableHandler(rawInput: unknown): DocumentValidationResult {
  const parsed = ValidateVerificationDocumentSchema.safeParse(rawInput);
  if (!parsed.success) {
    throw new ValidateVerificationDocumentValidationError(parsed.error.issues.map((issue) => issue.message).join("; "));
  }
  return validateVerificationDocument(parsed.data);
}

export const validateVerificationDocumentCallable = onCall(
  { enforceAppCheck: environment.enforceAppCheck },
  (request: CallableRequest<unknown>): DocumentValidationResult => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Sign in required.");
    }
    try {
      return validateVerificationDocumentCallableHandler(request.data);
    } catch (error) {
      if (error instanceof ValidateVerificationDocumentValidationError) {
        throw new HttpsError("invalid-argument", error.message);
      }
      logger.error("validateVerificationDocument failed", {
        message: error instanceof Error ? error.message : "unknown error",
      });
      throw new HttpsError("internal", "Couldn't validate that document.");
    }
  },
);
