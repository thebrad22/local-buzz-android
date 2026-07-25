/**
 * Server-side re-check of a verification-document upload, mirroring
 * `storage.rules`' `isPermittedDocumentType()`/`isUnderMaxSize()` for the
 * `businesses/{businessId}/verification/{requestId}/{fileName}` path. Storage
 * rules are the actual write-time enforcement; this exists so a callable
 * (or a future Storage-triggered function) can give a clearer, structured
 * rejection reason than a bare rules-denied error, per this chunk's
 * "Document validation" backend requirement.
 */
import {
  MAX_VERIFICATION_DOCUMENT_BYTES,
  PERMITTED_VERIFICATION_DOCUMENT_TYPES,
  type DocumentValidationResult,
  type ValidateVerificationDocumentInput,
} from "../../contracts/business/schemas";

export function validateVerificationDocument(input: ValidateVerificationDocumentInput): DocumentValidationResult {
  if (!PERMITTED_VERIFICATION_DOCUMENT_TYPES.includes(input.contentType as never)) {
    return { valid: false, reason: `Unsupported content type: ${input.contentType}. Use PDF, JPEG, or PNG.` };
  }
  if (input.sizeBytes > MAX_VERIFICATION_DOCUMENT_BYTES) {
    return { valid: false, reason: `File is too large (max ${MAX_VERIFICATION_DOCUMENT_BYTES / (1024 * 1024)} MB).` };
  }
  if (input.sizeBytes <= 0) {
    return { valid: false, reason: "File is empty." };
  }
  return { valid: true };
}
