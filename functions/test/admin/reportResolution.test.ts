import { planReportResolution, ReportResolutionValidationError } from "../../src/services/admin/reportResolution";

describe("planReportResolution", () => {
  it("dismiss sets status=dismissed with no entity/account side effect", () => {
    const plan = planReportResolution("event", "dismiss", "not a real violation", undefined);
    expect(plan).toEqual({ reportStatus: "dismissed", resolution: "not a real violation" });
  });

  it("escalate sets status=in_review with no entity/account side effect", () => {
    const plan = planReportResolution("business", "escalate", undefined, undefined);
    expect(plan.reportStatus).toBe("in_review");
    expect(plan.entityStatusUpdate).toBeUndefined();
    expect(plan.accountStatusUpdate).toBeUndefined();
  });

  it("add_note leaves status pending and stores the note as the (non-private) resolution", () => {
    const plan = planReportResolution("event", "add_note", "internal context", undefined);
    expect(plan.reportStatus).toBe("pending");
    expect(plan.resolution).toBe("internal context");
  });

  it("mark_duplicate requires duplicateOfReportId", () => {
    expect(() => planReportResolution("event", "mark_duplicate", "dup", undefined)).toThrow(
      ReportResolutionValidationError,
    );
  });

  it("mark_duplicate dismisses and references the original report", () => {
    const plan = planReportResolution("event", "mark_duplicate", "same issue", "report-xyz");
    expect(plan.reportStatus).toBe("dismissed");
    expect(plan.resolution).toContain("report-xyz");
    expect(plan.resolution).toContain("same issue");
  });

  it.each(["hide", "remove", "restore"] as const)("%s on an event report plans an entity status update", (action) => {
    const plan = planReportResolution("event", action, undefined, undefined);
    expect(plan.reportStatus).toBe("resolved");
    expect(plan.entityStatusUpdate?.collection).toBe("events");
    expect(plan.entityStatusUpdate?.field).toBe("status");
    expect(typeof plan.entityStatusUpdate?.value).toBe("string");
  });

  it.each(["hide", "remove", "restore"] as const)("%s is rejected for a user report", (action) => {
    expect(() => planReportResolution("user", action, undefined, undefined)).toThrow(ReportResolutionValidationError);
  });

  it.each(["hide", "remove", "restore"] as const)("%s is rejected for a buzz_message report (needs channelId)", (action) => {
    expect(() => planReportResolution("buzz_message", action, undefined, undefined)).toThrow(
      ReportResolutionValidationError,
    );
  });

  it("suspend_user is only valid for a user report", () => {
    expect(() => planReportResolution("event", "suspend_user", undefined, undefined)).toThrow(
      ReportResolutionValidationError,
    );
    const plan = planReportResolution("user", "suspend_user", "repeat offender", undefined);
    expect(plan.reportStatus).toBe("resolved");
    expect(plan.accountStatusUpdate).toBe("suspended");
  });

  it("reactivate_user is only valid for a user report", () => {
    expect(() => planReportResolution("business", "reactivate_user", undefined, undefined)).toThrow(
      ReportResolutionValidationError,
    );
    const plan = planReportResolution("user", "reactivate_user", undefined, undefined);
    expect(plan.accountStatusUpdate).toBe("active");
  });

  it("suspend_user with a suspensionExpiresAt plans a temporary suspension, not a permanent one", () => {
    const plan = planReportResolution("user", "suspend_user", "repeat offender", undefined, "2030-01-01T00:00:00.000Z");
    expect(plan.accountStatusUpdate).toBe("suspended");
    expect(plan.suspensionExpiresAt?.toDate().toISOString()).toBe("2030-01-01T00:00:00.000Z");
  });

  it("suspend_user without a suspensionExpiresAt plans an indefinite suspension (explicit null, not omitted)", () => {
    const plan = planReportResolution("user", "suspend_user", "repeat offender", undefined);
    expect(plan.suspensionExpiresAt).toBeNull();
  });

  it("reactivate_user never carries a suspensionExpiresAt (field is entirely absent, not null)", () => {
    const plan = planReportResolution("user", "reactivate_user", undefined, undefined);
    expect(plan.suspensionExpiresAt).toBeUndefined();
  });

  it("non-account actions never carry a suspensionExpiresAt", () => {
    const plan = planReportResolution("event", "dismiss", undefined, undefined);
    expect(plan.suspensionExpiresAt).toBeUndefined();
  });

  it("rejects an unknown reportable entityType for hide/remove/restore", () => {
    expect(() => planReportResolution("comment", "hide", undefined, undefined)).toThrow(ReportResolutionValidationError);
  });
});
