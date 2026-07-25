/**
 * Shared Zod schemas + inferred types for the business-management backend
 * modules (`functions/src/functions/business/`, `functions/src/services/business/`).
 * Kept in a dedicated `contracts/` package (this chunk's own, per the spec)
 * separate from the handler/service implementations so the request/response
 * shapes are easy to locate and reuse across multiple callables.
 */
import { z } from "zod";

export const VerificationReviewDecisionSchema = z.enum(["approved", "rejected"]);
export type VerificationReviewDecision = z.infer<typeof VerificationReviewDecisionSchema>;

export const ReviewVerificationRequestSchema = z.object({
  requestId: z.string().min(1).max(200),
  decision: VerificationReviewDecisionSchema,
  reviewReason: z.string().max(1000).optional(),
});
export type ReviewVerificationRequestInput = z.infer<typeof ReviewVerificationRequestSchema>;

export interface ReviewVerificationRequestResponse {
  readonly requestId: string;
  readonly businessId: string;
  readonly decision: VerificationReviewDecision;
}

export const ANALYTICS_ENTITY_TYPES = ["event", "special"] as const;
export type AnalyticsEntityType = (typeof ANALYTICS_ENTITY_TYPES)[number];

export const AnalyticsSummaryRequestSchema = z.object({
  entityType: z.enum(ANALYTICS_ENTITY_TYPES),
  entityId: z.string().min(1).max(200),
  days: z.number().int().min(1).max(90).optional(),
});
export type AnalyticsSummaryRequestInput = z.infer<typeof AnalyticsSummaryRequestSchema>;

export interface AnalyticsSummaryResponse {
  readonly entityType: AnalyticsEntityType;
  readonly entityId: string;
  readonly detailViews: number;
  readonly saves: number;
  readonly unsaves: number;
  readonly shares: number;
  readonly directions: number;
  readonly calendarOpens: number;
  readonly ticketOpens: number;
  readonly sourceOpens: number;
  readonly offerOpens: number;
  readonly couponCopies: number;
  readonly phoneOpens: number;
  readonly websiteOpens: number;
  readonly socialOpens: number;
  readonly reports: number;
  readonly daysWithData: number;
}

export const PERMITTED_VERIFICATION_DOCUMENT_TYPES = ["application/pdf", "image/jpeg", "image/png"] as const;
export const MAX_VERIFICATION_DOCUMENT_BYTES = 15 * 1024 * 1024;

export const ValidateVerificationDocumentSchema = z.object({
  contentType: z.string().min(1).max(100),
  sizeBytes: z.number().int().nonnegative(),
});
export type ValidateVerificationDocumentInput = z.infer<typeof ValidateVerificationDocumentSchema>;

export interface DocumentValidationResult {
  readonly valid: boolean;
  readonly reason?: string;
}
