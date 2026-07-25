import {
  AnalyticsSummaryRequestSchema,
  ReviewVerificationRequestSchema,
  ValidateVerificationDocumentSchema,
} from "../../src/contracts/business/schemas";

describe("ReviewVerificationRequestSchema", () => {
  it("accepts a minimal valid approval", () => {
    const result = ReviewVerificationRequestSchema.safeParse({ requestId: "req-1", decision: "approved" });
    expect(result.success).toBe(true);
  });

  it("accepts a rejection with a reason", () => {
    const result = ReviewVerificationRequestSchema.safeParse({ requestId: "req-1", decision: "rejected", reviewReason: "Document unreadable" });
    expect(result.success).toBe(true);
  });

  it("rejects an invalid decision value", () => {
    const result = ReviewVerificationRequestSchema.safeParse({ requestId: "req-1", decision: "verified" });
    expect(result.success).toBe(false);
  });

  it("rejects a missing requestId", () => {
    const result = ReviewVerificationRequestSchema.safeParse({ decision: "approved" });
    expect(result.success).toBe(false);
  });

  it("rejects a reviewReason over 1000 characters", () => {
    const result = ReviewVerificationRequestSchema.safeParse({ requestId: "req-1", decision: "rejected", reviewReason: "a".repeat(1001) });
    expect(result.success).toBe(false);
  });
});

describe("AnalyticsSummaryRequestSchema", () => {
  it("accepts a minimal valid request", () => {
    const result = AnalyticsSummaryRequestSchema.safeParse({ entityType: "event", entityId: "event-1" });
    expect(result.success).toBe(true);
  });

  it("rejects an unsupported entityType", () => {
    const result = AnalyticsSummaryRequestSchema.safeParse({ entityType: "business", entityId: "biz-1" });
    expect(result.success).toBe(false);
  });

  it("rejects a days value over the 90-day cap", () => {
    const result = AnalyticsSummaryRequestSchema.safeParse({ entityType: "special", entityId: "special-1", days: 91 });
    expect(result.success).toBe(false);
  });

  it("accepts a days value at the boundary", () => {
    const result = AnalyticsSummaryRequestSchema.safeParse({ entityType: "special", entityId: "special-1", days: 90 });
    expect(result.success).toBe(true);
  });
});

describe("ValidateVerificationDocumentSchema", () => {
  it("accepts a valid content type and size", () => {
    const result = ValidateVerificationDocumentSchema.safeParse({ contentType: "application/pdf", sizeBytes: 1024 });
    expect(result.success).toBe(true);
  });

  it("rejects a negative size", () => {
    const result = ValidateVerificationDocumentSchema.safeParse({ contentType: "application/pdf", sizeBytes: -1 });
    expect(result.success).toBe(false);
  });
});
