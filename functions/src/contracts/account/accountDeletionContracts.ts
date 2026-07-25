/**
 * `accountDeletionRequests/{requestId}` document shape and request/response
 * contracts. Mirrors `app/src/main/java/com/localbuzz/app/data/dto/AccountDeletionRequestDto.kt`.
 */
import type { Timestamp } from "firebase-admin/firestore";

export const ACCOUNT_DELETION_SCHEMA_VERSION = 1;

export const ACCOUNT_DELETION_STATUSES = [
  "requested",
  "scheduled",
  "processing",
  "blocked",
  "completed",
  "failed",
  "cancelled",
] as const;
export type AccountDeletionStatus = (typeof ACCOUNT_DELETION_STATUSES)[number];

export const BUSINESS_DISPOSITION_CHOICES = ["transfer", "deactivate", "request_support_review"] as const;
export type BusinessDispositionChoice = (typeof BUSINESS_DISPOSITION_CHOICES)[number];

export interface BusinessDispositionDoc {
  businessId: string;
  choice: BusinessDispositionChoice;
  transferToUid: string | null;
}

export interface AccountDeletionRequestDoc {
  uid: string;
  schemaVersion: number;
  status: AccountDeletionStatus;
  businessDispositions: BusinessDispositionDoc[];
  acknowledgedSubscriptionWarning: boolean;
  failureReason: string | null;
  requestedAt: Timestamp;
  processedAt: Timestamp | null;
  /** When `processAccountDeletion` is allowed to actually start — gives the
   * user a cancellation window after requesting (chunk spec implies a
   * `scheduled` status distinct from `requested`, which only makes sense if
   * there's a gap between the two). Not part of the Android-side domain
   * model (server-internal scheduling detail). */
  scheduledProcessingAt: Timestamp | null;
}

/** Grace period between a deletion request and the point `processAccountDeletion`
 * is allowed to actually start — the user's last chance to cancel. */
export const ACCOUNT_DELETION_GRACE_PERIOD_HOURS = 72;

export interface RequestAccountDeletionRequest {
  businessDispositions: BusinessDispositionDoc[];
  acknowledgedSubscriptionWarning: boolean;
}

export interface RequestAccountDeletionResponse {
  readonly requestId: string;
  readonly scheduledProcessingAt: string;
}

export interface CancelAccountDeletionRequest {
  requestId: string;
}

/** Minimized, PII-free completion record — the chunk spec's "write a
 * minimized completion audit record" step. Never includes email, display
 * name, or any other personal field — only enough to prove the workflow ran. */
export interface AccountDeletionAuditRecord {
  uid: string;
  requestId: string;
  completedAt: Timestamp;
  businessesTransferred: number;
  businessesDeactivated: number;
}
