/**
 * Pure unit tests — no emulator needed (`npm test`, matching
 * `healthCheck.test.ts`'s precedent for non-Firestore-dependent logic).
 * Covers the provider layer directly: the fake provider's classification
 * rules, the Gemini provider's safe-fallback behavior, and the shared
 * schema/contract validation.
 */
import { FakeModerationProvider } from "../src/services/moderation/fakeModerationProvider";
import { GeminiModerationProvider } from "../src/services/moderation/geminiModerationProvider";
import {
  GeminiModerationOutputSchema,
  ModerateBuzzMessageRequestSchema,
  MODERATION_LABELS,
} from "../src/contracts/moderation/moderationContracts";

describe("FakeModerationProvider", () => {
  const provider = new FakeModerationProvider();

  it("classifies ordinary text as safe", async () => {
    const result = await provider.moderate({ text: "Anyone know a good taco spot downtown?", imageUrl: null });
    expect(result.label).toBe("safe");
  });

  it("classifies spam keywords", async () => {
    const result = await provider.moderate({ text: "FREE MONEY click here now", imageUrl: null });
    expect(result.label).toBe("spam");
  });

  it("classifies harassment keywords", async () => {
    const result = await provider.moderate({ text: "go harass someone else", imageUrl: null });
    expect(result.label).toBe("harassment");
  });

  it("classifies personal-information-shaped text", async () => {
    const result = await provider.moderate({ text: "my ssn is 123-45-6789", imageUrl: null });
    expect(result.label).toBe("personal_information");
  });

  it("classifies null text as safe (no keywords to match)", async () => {
    const result = await provider.moderate({ text: null, imageUrl: "https://example.com/x.jpg" });
    expect(result.label).toBe("safe");
  });

  it("always returns a label from the approved set", async () => {
    const result = await provider.moderate({ text: "unrelated topic here", imageUrl: null });
    expect(MODERATION_LABELS).toContain(result.label);
  });
});

describe("GeminiModerationProvider — safe fallback", () => {
  it("falls back to uncertain when no API key is configured", async () => {
    const provider = new GeminiModerationProvider(undefined);
    const result = await provider.moderate({ text: "hello", imageUrl: null });
    expect(result).toEqual({ label: "uncertain", confidence: 0 });
  });

  it("falls back to uncertain when there is nothing to classify", async () => {
    const provider = new GeminiModerationProvider("fake-key-for-test");
    const result = await provider.moderate({ text: null, imageUrl: null });
    expect(result).toEqual({ label: "uncertain", confidence: 0 });
  });

  it("falls back to uncertain when the request throws (e.g. unreachable network)", async () => {
    const provider = new GeminiModerationProvider("fake-key-for-test");
    const originalFetch = global.fetch;
    global.fetch = jest.fn().mockRejectedValue(new Error("network down"));
    try {
      const result = await provider.moderate({ text: "hello", imageUrl: null });
      expect(result).toEqual({ label: "uncertain", confidence: 0 });
    } finally {
      global.fetch = originalFetch;
    }
  });

  it("falls back to uncertain on a non-2xx response", async () => {
    const provider = new GeminiModerationProvider("fake-key-for-test");
    const originalFetch = global.fetch;
    global.fetch = jest.fn().mockResolvedValue({ ok: false, status: 500 });
    try {
      const result = await provider.moderate({ text: "hello", imageUrl: null });
      expect(result).toEqual({ label: "uncertain", confidence: 0 });
    } finally {
      global.fetch = originalFetch;
    }
  });

  it("falls back to uncertain when the response body fails schema validation", async () => {
    const provider = new GeminiModerationProvider("fake-key-for-test");
    const originalFetch = global.fetch;
    global.fetch = jest.fn().mockResolvedValue({
      ok: true,
      json: () => ({
        candidates: [{ content: { parts: [{ text: JSON.stringify({ label: "not-a-real-label", confidence: 2 }) }] } }],
      }),
    });
    try {
      const result = await provider.moderate({ text: "hello", imageUrl: null });
      expect(result).toEqual({ label: "uncertain", confidence: 0 });
    } finally {
      global.fetch = originalFetch;
    }
  });

  it("returns the parsed label on a well-formed response", async () => {
    const provider = new GeminiModerationProvider("fake-key-for-test");
    const originalFetch = global.fetch;
    global.fetch = jest.fn().mockResolvedValue({
      ok: true,
      json: () => ({
        candidates: [{ content: { parts: [{ text: JSON.stringify({ label: "spam", confidence: 0.87 }) }] } }],
      }),
    });
    try {
      const result = await provider.moderate({ text: "buy now", imageUrl: null });
      expect(result).toEqual({ label: "spam", confidence: 0.87 });
    } finally {
      global.fetch = originalFetch;
    }
  });
});

describe("GeminiModerationOutputSchema", () => {
  it("accepts a well-formed output", () => {
    expect(GeminiModerationOutputSchema.safeParse({ label: "safe", confidence: 0.5 }).success).toBe(true);
  });

  it("rejects a label outside the approved set", () => {
    expect(GeminiModerationOutputSchema.safeParse({ label: "made_up_label", confidence: 0.5 }).success).toBe(false);
  });

  it("rejects a confidence outside 0..1", () => {
    expect(GeminiModerationOutputSchema.safeParse({ label: "safe", confidence: 1.5 }).success).toBe(false);
  });
});

describe("ModerateBuzzMessageRequestSchema", () => {
  it("accepts a well-formed request", () => {
    expect(ModerateBuzzMessageRequestSchema.safeParse({ channelId: "chan-1", messageId: "msg-1" }).success).toBe(true);
  });

  it("rejects a missing messageId", () => {
    expect(ModerateBuzzMessageRequestSchema.safeParse({ channelId: "chan-1" }).success).toBe(false);
  });

  it("rejects a non-string channelId", () => {
    expect(ModerateBuzzMessageRequestSchema.safeParse({ channelId: 123, messageId: "msg-1" }).success).toBe(false);
  });
});
