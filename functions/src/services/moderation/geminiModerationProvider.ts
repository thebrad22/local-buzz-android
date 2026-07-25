/**
 * Real `ModerationProvider` backed by the Gemini API — a plain `fetch` call
 * to the REST `generateContent` endpoint (no `@google/generative-ai` SDK
 * dependency added; this chunk owns `functions/src/services/moderation/`
 * only, and Node 22 already has a built-in `fetch`). Requests structured
 * JSON output constrained to `GeminiModerationOutputSchema`.
 *
 * **Never throws.** Every failure mode — missing API key, network error,
 * non-2xx response, malformed/unparseable JSON, a label outside the
 * approved set — degrades to `{ label: "uncertain", confidence: 0 }`, the
 * brief's mandated "safe fallback when Gemini is unavailable." Callers
 * never need a try/catch around `moderate()`.
 */
import { logger } from "firebase-functions/v2";
import {
  GeminiModerationOutputSchema,
  MODERATION_LABELS,
  type ModerationInput,
  type ModerationProvider,
  type ModerationResult,
} from "../../contracts/moderation/moderationContracts";

const GEMINI_MODEL = "gemini-2.0-flash";
const GEMINI_ENDPOINT_BASE = "https://generativelanguage.googleapis.com/v1beta/models";
const REQUEST_TIMEOUT_MS = 8_000;

const UNCERTAIN_FALLBACK: ModerationResult = { label: "uncertain", confidence: 0 };

function buildPrompt(input: ModerationInput): string {
  return [
    "You are a content moderation classifier for a hyper-local community chat app.",
    `Classify the following message text into exactly one of: ${MODERATION_LABELS.join(", ")}.`,
    "Respond with strict JSON only, matching: { \"label\": string, \"confidence\": number between 0 and 1 }.",
    input.imageUrl ? "The message also includes an attached image (URL not analyzed by this prompt)." : "",
    "Message text:",
    JSON.stringify(input.text ?? ""),
  ]
    .filter(Boolean)
    .join("\n");
}

export class GeminiModerationProvider implements ModerationProvider {
  constructor(private readonly apiKey: string | undefined) {}

  async moderate(input: ModerationInput): Promise<ModerationResult> {
    if (!this.apiKey) {
      logger.warn("GeminiModerationProvider: no API key configured, falling back to uncertain");
      return UNCERTAIN_FALLBACK;
    }
    // Nothing to classify (image-only messages aren't analyzed by this text prompt) — safe fallback, not a guess.
    if (!input.text && !input.imageUrl) {
      return UNCERTAIN_FALLBACK;
    }

    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS);
    try {
      const response = await fetch(`${GEMINI_ENDPOINT_BASE}/${GEMINI_MODEL}:generateContent?key=${this.apiKey}`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        signal: controller.signal,
        body: JSON.stringify({
          contents: [{ parts: [{ text: buildPrompt(input) }] }],
          generationConfig: { responseMimeType: "application/json", temperature: 0 },
        }),
      });

      if (!response.ok) {
        logger.error("GeminiModerationProvider: non-2xx response", { status: response.status });
        return UNCERTAIN_FALLBACK;
      }

      const payload = (await response.json()) as {
        candidates?: Array<{ content?: { parts?: Array<{ text?: string }> } }>;
      };
      const rawText = payload.candidates?.[0]?.content?.parts?.[0]?.text;
      if (!rawText) {
        logger.error("GeminiModerationProvider: no text in response");
        return UNCERTAIN_FALLBACK;
      }

      const parsedJson: unknown = JSON.parse(rawText);
      const parsed = GeminiModerationOutputSchema.safeParse(parsedJson);
      if (!parsed.success) {
        logger.error("GeminiModerationProvider: response failed schema validation", { issues: parsed.error.issues });
        return UNCERTAIN_FALLBACK;
      }
      return parsed.data;
    } catch (error) {
      logger.error("GeminiModerationProvider: request failed", {
        message: error instanceof Error ? error.message : "unknown error",
      });
      return UNCERTAIN_FALLBACK;
    } finally {
      clearTimeout(timeout);
    }
  }
}
