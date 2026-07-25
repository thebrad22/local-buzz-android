import { clampAndValidateConfigValues, CONFIG_KEY_SPECS } from "../../src/services/config/remoteConfigValidation";

describe("clampAndValidateConfigValues", () => {
  it("accepts a valid boolean flag", () => {
    const result = clampAndValidateConfigValues({ maintenanceEnabled: true });
    expect(result.accepted).toEqual({ maintenanceEnabled: true });
    expect(result.rejectedKeys).toEqual([]);
  });

  it("silently ignores an unknown key rather than rejecting it", () => {
    const result = clampAndValidateConfigValues({ someRandomFutureFlag: 42 });
    expect(result.accepted).toEqual({});
    expect(result.rejectedKeys).toEqual([]);
  });

  it("clamps a numeric value above its max", () => {
    const result = clampAndValidateConfigValues({ freeDiscoveryQuota: 99999 });
    expect(result.accepted.freeDiscoveryQuota).toBe(CONFIG_KEY_SPECS.freeDiscoveryQuota!.max);
  });

  it("clamps a numeric value below its min", () => {
    const result = clampAndValidateConfigValues({ buzzSlowModeSeconds: -50 });
    expect(result.accepted.buzzSlowModeSeconds).toBe(CONFIG_KEY_SPECS.buzzSlowModeSeconds!.min);
  });

  it("passes a numeric value within bounds through unchanged", () => {
    const result = clampAndValidateConfigValues({ maximumSearchRadius: 25 });
    expect(result.accepted.maximumSearchRadius).toBe(25);
  });

  it("rejects a known numeric key given a non-numeric value", () => {
    const result = clampAndValidateConfigValues({ freeDiscoveryQuota: "unlimited" });
    expect(result.rejectedKeys).toContain("freeDiscoveryQuota");
    expect(result.accepted.freeDiscoveryQuota).toBeUndefined();
  });

  it("rejects a known boolean key given a non-boolean value", () => {
    const result = clampAndValidateConfigValues({ maintenanceEnabled: "yes" });
    expect(result.rejectedKeys).toContain("maintenanceEnabled");
  });

  it("rejects an empty string for a known string key", () => {
    const result = clampAndValidateConfigValues({ maintenanceMessage: "" });
    expect(result.rejectedKeys).toContain("maintenanceMessage");
  });

  it("accepts a valid string key", () => {
    const result = clampAndValidateConfigValues({ geminiDiscoveryModel: "gemini-2.5-flash" });
    expect(result.accepted.geminiDiscoveryModel).toBe("gemini-2.5-flash");
  });

  it("processes a mixed batch of accepted/rejected/ignored keys independently", () => {
    const result = clampAndValidateConfigValues({
      maintenanceEnabled: true,
      unknownFlag: "x",
      freeDiscoveryQuota: -5,
      buzzMessageLength: "not a number",
    });
    expect(result.accepted.maintenanceEnabled).toBe(true);
    expect(result.accepted.freeDiscoveryQuota).toBe(CONFIG_KEY_SPECS.freeDiscoveryQuota!.min);
    expect(result.accepted.unknownFlag).toBeUndefined();
    expect(result.rejectedKeys).toEqual(["buzzMessageLength"]);
  });
});
