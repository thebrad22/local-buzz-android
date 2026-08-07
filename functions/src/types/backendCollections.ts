/**
 * TypeScript shapes for the Firestore collections that are entirely
 * server/admin-controlled (see `firestore.rules` — every one of these
 * denies client writes outright, and most deny client reads too). No
 * client-facing Kotlin repository exists for any of these; Functions read
 * and write them directly through the Admin SDK.
 *
 * These are structural types only, not runtime validators — a runtime
 * validator (Zod or equivalent) is introduced once a real Cloud Function
 * actually accepts external input against one of these shapes (webhooks,
 * Gemini responses), per PROJECT_STATE.md. Do not hand-roll a parallel
 * Kotlin model for any of these; there is intentionally no client analog.
 */
import type { Timestamp } from "firebase-admin/firestore";

/** `externalSearchCache/{cacheId}` — server-only read/write. */
export interface ExternalSearchCacheDoc {
  queryHash: string;
  destination: string;
  dateRange: { start: string; end: string } | null;
  filters: Record<string, unknown>;
  results: unknown[];
  provider: string;
  model: string | null;
  createdAt: Timestamp;
  expiresAt: Timestamp;
}

/** `aiUsage/{uid}/days/{yyyyMMdd}` — owner may read, server-only write. */
export interface AiUsageDayDoc {
  searchCount: number;
  optimizationCount: number;
  businessCopyCount: number;
  /** `discoverExternalBusinesses` daily quota (`BUSINESS_DISCOVERY.md`) — a
   * separate counter from `searchCount` (event discovery's own quota) on
   * this same per-day doc, not a new collection. */
  businessSearchCount: number;
  tokenEstimate: number;
  updatedAt: Timestamp;
}

/** `externalBusinessSearchCache/{queryHash}` — server-only read/write, mirrors `ExternalSearchCacheDoc`. */
export interface ExternalBusinessSearchCacheDoc {
  queryHash: string;
  center: { latitude: number; longitude: number };
  radiusMiles: number;
  category: string | null;
  results: unknown[];
  provider: string;
  model: string | null;
  createdAt: Timestamp;
  expiresAt: Timestamp;
}

/** `moderationQueue/{itemId}` — moderator/admin read, server-only write. */
export interface ModerationQueueItemDoc {
  entityType: "event" | "special" | "business" | "buzz_message" | "user";
  entityId: string;
  reason: string;
  flaggedBy: "user_report" | "automated" | "admin";
  status: "pending" | "in_review" | "resolved" | "dismissed";
  createdAt: Timestamp;
  updatedAt: Timestamp;
}

/**
 * `analyticsDaily/{entityType}_{entityId}_{yyyyMMdd}` — admin read
 * (business-owner read arrives later), server-only write. Written
 * exclusively by `recordEngagement` (`ENGAGEMENT_ANALYTICS.md`) — every
 * counter is a per-UTC-day aggregate, never a per-event log (no UID lists,
 * no raw event stream). Chunk 6 redefined this from Chunk 3's placeholder
 * `{businessId, date, views, saves, clicksToDirections}` shape to the full
 * per-entity-type field list below — safe since nothing had ever written to
 * this collection yet (`recordEngagement` is its first producer).
 */
export interface AnalyticsDailyDoc {
  entityType: "event" | "special" | "business";
  entityId: string;
  /** Present for events/specials (their owning business); equals
   * `entityId` for a business's own aggregate. */
  businessId: string | null;
  date: string; // ISO local date (yyyy-MM-dd), UTC calendar day
  detailViews: number;
  saves: number;
  unsaves: number;
  shares: number;
  directions: number;
  calendarOpens: number;
  ticketOpens: number;
  sourceOpens: number;
  offerOpens: number;
  couponCopies: number;
  phoneOpens: number;
  websiteOpens: number;
  socialOpens: number;
  reports: number;
  updatedAt: Timestamp;
}

/** `adminAuditLogs/{logId}` — admin read, server-only (immutable) write. */
export interface AdminAuditLogDoc {
  adminUid: string;
  action: string;
  targetType: string;
  targetId: string;
  details: Record<string, unknown>;
  createdAt: Timestamp;
}

/**
 * `appConfig/{documentId}` — publicly readable ONLY when `isPublic` is
 * `true` (see `firestore.rules`); server-write only either way. `values`
 * is a flexible bag rather than a fixed shape — see the Kotlin
 * `AppConfig` domain model's doc comment for the same design decision.
 */
export interface AppConfigDoc {
  schemaVersion: number;
  isPublic: boolean;
  updatedAt: Timestamp;
  [key: string]: unknown;
}

/** `feedback/{feedbackId}` — owner create/read, admin read, immutable. */
export interface FeedbackDoc {
  uid: string;
  message: string;
  category: string | null;
  createdAt: Timestamp;
}

/** `dataExportRequests/{requestId}` — owner create/read; processing fields are server-only. */
export interface DataExportRequestDoc {
  uid: string;
  status: "pending" | "processing" | "complete" | "failed";
  downloadUrl: string | null;
  requestedAt: Timestamp;
  completedAt: Timestamp | null;
}

/** `accountDeletionRequests/{requestId}` — owner create/read; processing fields are server-only. */
export interface AccountDeletionRequestDoc {
  uid: string;
  status: "pending" | "processing" | "complete" | "failed";
  reason: string | null;
  requestedAt: Timestamp;
  processedAt: Timestamp | null;
}
