import {
  actorRolesFromClaims,
  actorRoleLabels,
  assertIsAdmin,
  assertIsModerator,
  AdminAuthorizationError,
} from "../../src/services/admin/roleChecks";

describe("actorRolesFromClaims", () => {
  it("is admin+moderator when the admin claim is true", () => {
    expect(actorRolesFromClaims({ admin: true })).toEqual({ isAdmin: true, isModerator: true });
  });

  it("is moderator only when the moderator claim is true", () => {
    expect(actorRolesFromClaims({ moderator: true })).toEqual({ isAdmin: false, isModerator: true });
  });

  it("is neither when no claim is present", () => {
    expect(actorRolesFromClaims(undefined)).toEqual({ isAdmin: false, isModerator: false });
    expect(actorRolesFromClaims({})).toEqual({ isAdmin: false, isModerator: false });
  });

  it("treats a truthy-but-not-strictly-true claim as false (never a loose truthy check)", () => {
    expect(actorRolesFromClaims({ admin: "true" })).toEqual({ isAdmin: false, isModerator: false });
    expect(actorRolesFromClaims({ admin: 1 })).toEqual({ isAdmin: false, isModerator: false });
  });
});

describe("actorRoleLabels", () => {
  it("returns admin only when both claims are true (never duplicated)", () => {
    expect(actorRoleLabels({ isAdmin: true, isModerator: true })).toEqual(["admin"]);
  });

  it("returns moderator when only moderator is true", () => {
    expect(actorRoleLabels({ isAdmin: false, isModerator: true })).toEqual(["moderator"]);
  });

  it("never returns an empty array", () => {
    expect(actorRoleLabels({ isAdmin: false, isModerator: false })).toEqual(["user"]);
  });
});

describe("assertIsAdmin / assertIsModerator", () => {
  it("assertIsAdmin passes for an admin", () => {
    expect(() => assertIsAdmin({ isAdmin: true, isModerator: true })).not.toThrow();
  });

  it("assertIsAdmin throws AdminAuthorizationError for a moderator-only actor", () => {
    expect(() => assertIsAdmin({ isAdmin: false, isModerator: true })).toThrow(AdminAuthorizationError);
  });

  it("assertIsModerator passes for a moderator-only actor", () => {
    expect(() => assertIsModerator({ isAdmin: false, isModerator: true })).not.toThrow();
  });

  it("assertIsModerator throws for a plain user", () => {
    expect(() => assertIsModerator({ isAdmin: false, isModerator: false })).toThrow(AdminAuthorizationError);
  });
});
