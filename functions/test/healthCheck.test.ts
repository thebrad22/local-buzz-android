import { buildHealthCheckResponse, type HealthCheckResponse } from "../src/functions/healthCheck";

describe("buildHealthCheckResponse", () => {
  let response: HealthCheckResponse;

  beforeEach(() => {
    response = buildHealthCheckResponse();
  });

  it("returns ok: true", () => {
    expect(response.ok).toBe(true);
  });

  it("identifies the service as localbuzz-backend", () => {
    expect(response.service).toBe("localbuzz-backend");
  });

  it("returns a valid ISO-8601 serverTime timestamp", () => {
    expect(() => new Date(response.serverTime)).not.toThrow();
    expect(new Date(response.serverTime).toISOString()).toBe(response.serverTime);
    expect(Number.isNaN(new Date(response.serverTime).getTime())).toBe(false);
  });

  it("maps environment to a known LocalBuzz environment name", () => {
    expect(["development", "test", "production"]).toContain(response.environment);
  });

  it("returns a non-empty backend version string", () => {
    expect(typeof response.version).toBe("string");
    expect(response.version.length).toBeGreaterThan(0);
  });

  it("never includes secret-shaped fields", () => {
    const keys = Object.keys(response);
    const forbidden = ["apiKey", "secret", "token", "credential", "password", "key"];
    for (const key of keys) {
      const lowerKey = key.toLowerCase();
      for (const bad of forbidden) {
        expect(lowerKey).not.toContain(bad);
      }
    }
  });

  it("only returns the exact documented response shape", () => {
    expect(Object.keys(response).sort()).toEqual(
      ["environment", "ok", "serverTime", "service", "version"].sort(),
    );
  });
});
