import { validateVerificationDocument } from "../../src/services/business/documentValidation";

describe("validateVerificationDocument", () => {
  it("accepts a valid PDF within the size cap", () => {
    const result = validateVerificationDocument({ contentType: "application/pdf", sizeBytes: 1024 * 1024 });
    expect(result.valid).toBe(true);
  });

  it("accepts a valid JPEG within the size cap", () => {
    const result = validateVerificationDocument({ contentType: "image/jpeg", sizeBytes: 1024 });
    expect(result.valid).toBe(true);
  });

  it("rejects an unsupported content type", () => {
    const result = validateVerificationDocument({ contentType: "application/zip", sizeBytes: 1024 });
    expect(result.valid).toBe(false);
    expect(result.reason).toMatch(/Unsupported content type/);
  });

  it("rejects a file over the 15MB cap", () => {
    const result = validateVerificationDocument({ contentType: "application/pdf", sizeBytes: 16 * 1024 * 1024 });
    expect(result.valid).toBe(false);
    expect(result.reason).toMatch(/too large/);
  });

  it("rejects an empty file", () => {
    const result = validateVerificationDocument({ contentType: "image/png", sizeBytes: 0 });
    expect(result.valid).toBe(false);
    expect(result.reason).toMatch(/empty/);
  });

  it("accepts exactly the max size boundary", () => {
    const result = validateVerificationDocument({ contentType: "image/png", sizeBytes: 15 * 1024 * 1024 });
    expect(result.valid).toBe(true);
  });
});
