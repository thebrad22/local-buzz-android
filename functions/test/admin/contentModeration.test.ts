import { planContentModerationStatus } from "../../src/services/admin/contentModeration";

describe("planContentModerationStatus", () => {
  it.each([
    ["event", "hide", "unpublished"],
    ["event", "remove", "removed"],
    ["event", "restore", "published"],
    ["special", "hide", "unpublished"],
    ["special", "remove", "removed"],
    ["special", "restore", "published"],
    ["business", "hide", "inactive"],
    ["business", "remove", "suspended"],
    ["business", "restore", "active"],
    ["buzz_message", "hide", "hidden"],
    ["buzz_message", "remove", "removed"],
    ["buzz_message", "restore", "approved"],
  ] as const)("%s + %s -> %s", (entityType, action, expected) => {
    expect(planContentModerationStatus(entityType, action)).toBe(expected);
  });

  it("restoring any entity type always lands on its normal publicly-visible status", () => {
    expect(planContentModerationStatus("event", "restore")).toBe("published");
    expect(planContentModerationStatus("special", "restore")).toBe("published");
    expect(planContentModerationStatus("business", "restore")).toBe("active");
    expect(planContentModerationStatus("buzz_message", "restore")).toBe("approved");
  });

  it("hide and remove always resolve to distinct statuses (never collapse to the same value)", () => {
    for (const entityType of ["event", "special", "business", "buzz_message"] as const) {
      expect(planContentModerationStatus(entityType, "hide")).not.toBe(planContentModerationStatus(entityType, "remove"));
    }
  });
});
