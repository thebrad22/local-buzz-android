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

  it("accepts a valid searchRadiusOptions array, deduplicated and sorted", () => {
    const result = clampAndValidateConfigValues({ searchRadiusOptions: [25, 5, 5, 10] });
    expect(result.accepted.searchRadiusOptions).toEqual([5, 10, 25]);
    expect(result.rejectedKeys).toEqual([]);
  });

  it("clamps out-of-bounds entries in searchRadiusOptions rather than rejecting the whole key", () => {
    const result = clampAndValidateConfigValues({ searchRadiusOptions: [-5, 500] });
    expect(result.accepted.searchRadiusOptions).toEqual([
      CONFIG_KEY_SPECS.searchRadiusOptions!.min,
      CONFIG_KEY_SPECS.searchRadiusOptions!.max,
    ]);
  });

  it("rejects searchRadiusOptions given a non-array value", () => {
    const result = clampAndValidateConfigValues({ searchRadiusOptions: 25 });
    expect(result.rejectedKeys).toContain("searchRadiusOptions");
    expect(result.accepted.searchRadiusOptions).toBeUndefined();
  });

  it("rejects searchRadiusOptions given an empty array", () => {
    const result = clampAndValidateConfigValues({ searchRadiusOptions: [] });
    expect(result.rejectedKeys).toContain("searchRadiusOptions");
  });

  it("rejects searchRadiusOptions given an array with a non-numeric entry", () => {
    const result = clampAndValidateConfigValues({ searchRadiusOptions: [5, "ten" as unknown as number] });
    expect(result.rejectedKeys).toContain("searchRadiusOptions");
  });

  it("rejects searchRadiusOptions given more entries than maxItems allows", () => {
    const tooMany = Array.from({ length: (CONFIG_KEY_SPECS.searchRadiusOptions!.maxItems ?? 10) + 1 }, (_, i) => i + 1);
    const result = clampAndValidateConfigValues({ searchRadiusOptions: tooMany });
    expect(result.rejectedKeys).toContain("searchRadiusOptions");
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
