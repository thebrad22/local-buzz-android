import { buildAuditLogDoc } from "../../src/services/admin/auditLog";

describe("buildAuditLogDoc", () => {
  it("fills in every AdminAuditLogDoc field, defaulting optionals to null", () => {
    const doc = buildAuditLogDoc({
      actorUid: "admin-1",
      actorRoles: ["admin"],
      actionType: "content_hidden",
      entityType: "event",
      entityId: "e1",
    });

    expect(doc.schemaVersion).toBe(1);
    expect(doc.actorUid).toBe("admin-1");
    expect(doc.actorRoles).toEqual(["admin"]);
    expect(doc.actionType).toBe("content_hidden");
    expect(doc.entityType).toBe("event");
    expect(doc.entityId).toBe("e1");
    expect(doc.beforeSummary).toBeNull();
    expect(doc.afterSummary).toBeNull();
    expect(doc.reason).toBeNull();
    expect(doc.requestId).toBeNull();
    expect(doc.createdAt).toBeDefined();
  });

  it("preserves provided optional fields rather than overwriting them with null", () => {
    const doc = buildAuditLogDoc({
      actorUid: "admin-1",
      actorRoles: ["admin"],
      actionType: "account_suspended",
      entityType: "user",
      entityId: "u1",
      beforeSummary: "accountStatus=active",
      afterSummary: "accountStatus=suspended",
      reason: "spam reports",
      requestId: "req-123",
    });

    expect(doc.beforeSummary).toBe("accountStatus=active");
    expect(doc.afterSummary).toBe("accountStatus=suspended");
    expect(doc.reason).toBe("spam reports");
    expect(doc.requestId).toBe("req-123");
  });

  it("never includes a raw verification document, password, token, or full payment data — only summary strings", () => {
    const doc = buildAuditLogDoc({
      actorUid: "admin-1",
      actorRoles: ["admin"],
      actionType: "verification_reviewed",
      entityType: "business",
      entityId: "b1",
      beforeSummary: "verificationStatus=pending",
      afterSummary: "verificationStatus=verified",
    });

    const keys = Object.keys(doc);
    expect(keys).toEqual(
      expect.arrayContaining([
        "schemaVersion",
        "actorUid",
        "actorRoles",
        "actionType",
        "entityType",
        "entityId",
        "beforeSummary",
        "afterSummary",
        "reason",
        "requestId",
        "createdAt",
      ]),
    );
    expect(keys).toHaveLength(11);
  });
});
