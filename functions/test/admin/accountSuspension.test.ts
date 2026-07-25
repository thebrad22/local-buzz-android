import {
  assertNotSelfSuspensionWithoutConfirmation,
  SelfSuspensionConfirmationRequiredError,
} from "../../src/services/admin/accountSuspension";

describe("assertNotSelfSuspensionWithoutConfirmation", () => {
  it("allows suspending a different account with no confirmation needed", () => {
    expect(() => assertNotSelfSuspensionWithoutConfirmation("admin-1", "other-uid", undefined)).not.toThrow();
  });

  it("blocks self-suspension when unconfirmed", () => {
    expect(() => assertNotSelfSuspensionWithoutConfirmation("admin-1", "admin-1", undefined)).toThrow(
      SelfSuspensionConfirmationRequiredError,
    );
  });

  it("blocks self-suspension when explicitly confirmed as false", () => {
    expect(() => assertNotSelfSuspensionWithoutConfirmation("admin-1", "admin-1", false)).toThrow(
      SelfSuspensionConfirmationRequiredError,
    );
  });

  it("allows self-suspension when explicitly confirmed as true", () => {
    expect(() => assertNotSelfSuspensionWithoutConfirmation("admin-1", "admin-1", true)).not.toThrow();
  });
});
