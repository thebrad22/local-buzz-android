import {
  ResolveReportRequestSchema,
  ModerateContentRequestSchema,
  SuspendAccountRequestSchema,
  ReactivateAccountRequestSchema,
  FeatureContentRequestSchema,
  RecordAdminAuditLogRequestSchema,
  AppConfigUpdateSchema,
  OperationalMetricsRequestSchema,
} from "../../src/contracts/admin/schemas";

describe("ResolveReportRequestSchema", () => {
  it("accepts a minimal dismiss request", () => {
    expect(ResolveReportRequestSchema.safeParse({ reportId: "r1", action: "dismiss" }).success).toBe(true);
  });

  it("rejects an unknown action", () => {
    expect(ResolveReportRequestSchema.safeParse({ reportId: "r1", action: "delete_forever" }).success).toBe(false);
  });

  it("rejects a missing reportId", () => {
    expect(ResolveReportRequestSchema.safeParse({ action: "dismiss" }).success).toBe(false);
  });
});

describe("ModerateContentRequestSchema", () => {
  it("accepts a valid event hide request", () => {
    expect(
      ModerateContentRequestSchema.safeParse({ entityType: "event", entityId: "e1", action: "hide" }).success,
    ).toBe(true);
  });

  it("requires channelId when entityType is buzz_message", () => {
    const result = ModerateContentRequestSchema.safeParse({ entityType: "buzz_message", entityId: "m1", action: "hide" });
    expect(result.success).toBe(false);
  });

  it("accepts a buzz_message request with channelId", () => {
    const result = ModerateContentRequestSchema.safeParse({
      entityType: "buzz_message",
      entityId: "m1",
      channelId: "c1",
      action: "remove",
    });
    expect(result.success).toBe(true);
  });

  it("rejects an unknown entity type", () => {
    expect(ModerateContentRequestSchema.safeParse({ entityType: "comment", entityId: "x", action: "hide" }).success).toBe(
      false,
    );
  });
});

describe("SuspendAccountRequestSchema", () => {
  it("accepts a minimal valid request", () => {
    expect(SuspendAccountRequestSchema.safeParse({ targetUid: "u1", reason: "spam" }).success).toBe(true);
  });

  it("rejects an empty reason", () => {
    expect(SuspendAccountRequestSchema.safeParse({ targetUid: "u1", reason: "" }).success).toBe(false);
  });

  it("rejects a malformed expiresAt", () => {
    expect(SuspendAccountRequestSchema.safeParse({ targetUid: "u1", reason: "spam", expiresAt: "not-a-date" }).success).toBe(
      false,
    );
  });
});

describe("ReactivateAccountRequestSchema", () => {
  it("accepts a request with only targetUid", () => {
    expect(ReactivateAccountRequestSchema.safeParse({ targetUid: "u1" }).success).toBe(true);
  });
});

describe("FeatureContentRequestSchema", () => {
  it("accepts event/special/business entity types", () => {
    for (const entityType of ["event", "special", "business"]) {
      expect(FeatureContentRequestSchema.safeParse({ entityType, entityId: "x1" }).success).toBe(true);
    }
  });

  it("rejects buzz_message (not featurable)", () => {
    expect(FeatureContentRequestSchema.safeParse({ entityType: "buzz_message", entityId: "m1" }).success).toBe(false);
  });
});

describe("RecordAdminAuditLogRequestSchema", () => {
  it("accepts a minimal valid entry", () => {
    expect(
      RecordAdminAuditLogRequestSchema.safeParse({
        actionType: "verification_reviewed",
        entityType: "business",
        entityId: "b1",
      }).success,
    ).toBe(true);
  });

  it("rejects an unknown actionType", () => {
    expect(
      RecordAdminAuditLogRequestSchema.safeParse({ actionType: "nonsense", entityType: "business", entityId: "b1" }).success,
    ).toBe(false);
  });
});

describe("AppConfigUpdateSchema", () => {
  it("accepts a non-empty values map", () => {
    expect(AppConfigUpdateSchema.safeParse({ values: { maintenanceEnabled: true } }).success).toBe(true);
  });

  it("rejects an empty values map", () => {
    expect(AppConfigUpdateSchema.safeParse({ values: {} }).success).toBe(false);
  });
});

describe("OperationalMetricsRequestSchema", () => {
  it("accepts an empty request (defaults apply downstream)", () => {
    expect(OperationalMetricsRequestSchema.safeParse({}).success).toBe(true);
  });

  it("rejects a days value above the 30-day bound", () => {
    expect(OperationalMetricsRequestSchema.safeParse({ days: 90 }).success).toBe(false);
  });

  it("rejects a days value below 1", () => {
    expect(OperationalMetricsRequestSchema.safeParse({ days: 0 }).success).toBe(false);
  });
});
